package uy.prueba.pagos.csv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import uy.prueba.pagos.error.ArchivoPagosException;

/**
 * Pruebas unitarias del lector: usa archivos reales (el de ejemplo y otros creados en un directorio temporal).
 */
class LectorCsvPagosTest {

    private static final String ENCABEZADO = "documento_cliente,fecha_pago,monto,medio_pago,observaciones\n";

    private final LectorCsvPagos lector = new LectorCsvPagos();

    @TempDir
    Path tmp;

    @Test
    void leeElArchivoDeEjemplo_conDiezFilasYNumerosDeLineaReales() {
        List<RegistroCsv> filas = lector.leer(Path.of("data/pagos.csv"));

        assertThat(filas).hasSize(10);
        assertThat(filas).extracting(RegistroCsv::numeroLinea).containsExactly(2, 3, 4, 5, 6, 7, 8, 9, 10, 11);

        RegistroCsv primera = filas.get(0);
        assertThat(primera.documentoCliente()).isEqualTo("45678901");
        assertThat(primera.fechaPago()).isEqualTo("4/10/2026");
        assertThat(primera.monto()).isEqualTo("1500");
        assertThat(primera.medioPago()).isEqualTo("transferencia");
        assertThat(primera.observaciones()).isEqualTo("Pago en fecha");
        assertThat(primera.cantidadColumnas()).isEqualTo(5);
    }

    @Test
    void conservaLosValoresSinInterpretar_incluidosLosInvalidos() {
        List<RegistroCsv> filas = lector.leer(Path.of("data/pagos.csv"));

        assertThat(filas.get(1).observaciones()).isEmpty();        // línea 3: observaciones vacías
        assertThat(filas.get(2).documentoCliente()).isEmpty();     // línea 4: documento faltante
        assertThat(filas.get(3).fechaPago()).isEqualTo("2026-14-01");
        assertThat(filas.get(5).monto()).isEqualTo("abc");
        assertThat(filas.get(3).observaciones()).isEqualTo("Fecha inválida"); // UTF-8 leído correctamente
    }

    @Test
    void lineasEnBlanco_seIgnoranPeroNoCorrenLaNumeracion() throws IOException {
        Path archivo = escribir(ENCABEZADO + "1,4/1/2026,10,efectivo,\n\n2,4/2/2026,20,efectivo,\n");

        List<RegistroCsv> filas = lector.leer(archivo);

        assertThat(filas).extracting(RegistroCsv::numeroLinea).containsExactly(2, 4);
    }

    @Test
    void respetaCamposEntreComillasConComas() throws IOException {
        Path archivo = escribir(ENCABEZADO + "1,4/1/2026,10,efectivo,\"Pago parcial, cuota 1\"\n");

        assertThat(lector.leer(archivo).get(0).observaciones()).isEqualTo("Pago parcial, cuota 1");
    }

    @Test
    void filaConColumnasDeMenos_seEntregaConCamposNullParaQueLaRechaceElValidador() throws IOException {
        Path archivo = escribir(ENCABEZADO + "1,4/1/2026,10\n");

        RegistroCsv fila = lector.leer(archivo).get(0);

        assertThat(fila.cantidadColumnas()).isEqualTo(3);
        assertThat(fila.medioPago()).isNull();
        assertThat(fila.observaciones()).isNull();
    }

    @Test
    void descartaElBomUtf8() throws IOException {
        Path archivo = escribir("﻿" + ENCABEZADO + "1,4/1/2026,10,efectivo,\n");

        assertThat(lector.leer(archivo)).hasSize(1);
    }

    @Test
    void archivoInexistente_lanzaErrorDeArchivo() {
        assertThatThrownBy(() -> lector.leer(tmp.resolve("no-existe.csv")))
                .isInstanceOf(ArchivoPagosException.class)
                .hasMessageContaining("no existe");
    }

    @Test
    void rutaQueEsUnDirectorio_lanzaErrorDeArchivo() {
        assertThatThrownBy(() -> lector.leer(tmp))
                .isInstanceOf(ArchivoPagosException.class)
                .hasMessageContaining("no es un archivo");
    }

    @Test
    void archivoVacio_lanzaErrorDeArchivo() throws IOException {
        Path archivo = escribir("");

        assertThatThrownBy(() -> lector.leer(archivo))
                .isInstanceOf(ArchivoPagosException.class)
                .hasMessageContaining("vacío");
    }

    @Test
    void archivoSoloConEncabezado_lanzaErrorDeArchivo() throws IOException {
        Path archivo = escribir(ENCABEZADO);

        assertThatThrownBy(() -> lector.leer(archivo))
                .isInstanceOf(ArchivoPagosException.class)
                .hasMessageContaining("solo contiene el encabezado");
    }

    @Test
    void encabezadoConColumnasIncorrectas_lanzaErrorDeArchivo() throws IOException {
        Path archivo = escribir("documento,fecha,importe,medio_pago,observaciones\n1,4/1/2026,10,efectivo,\n");

        assertThatThrownBy(() -> lector.leer(archivo))
                .isInstanceOf(ArchivoPagosException.class)
                .hasMessageContaining("Encabezado incorrecto")
                .hasMessageContaining("documento,fecha,importe");
    }

    @Test
    void encabezadoConColumnaFaltante_lanzaErrorDeArchivo() throws IOException {
        Path archivo = escribir("documento_cliente,fecha_pago,monto,medio_pago\n1,4/1/2026,10,efectivo\n");

        assertThatThrownBy(() -> lector.leer(archivo)).isInstanceOf(ArchivoPagosException.class);
    }

    @Test
    void csvMalFormado_lanzaErrorDeArchivo() throws IOException {
        Path archivo = escribir(ENCABEZADO + "1,4/1/2026,10,efectivo,\"comilla sin cerrar\n");

        assertThatThrownBy(() -> lector.leer(archivo))
                .isInstanceOf(ArchivoPagosException.class)
                .hasMessageContaining("No se pudo leer");
    }

    @Test
    void archivoQueNoEsUtf8_lanzaErrorDeArchivo() throws IOException {
        Path archivo = tmp.resolve("latin1.csv");
        Files.write(archivo, (ENCABEZADO + "1,4/1/2026,10,efectivo,Pagó\n").getBytes(StandardCharsets.ISO_8859_1));

        assertThatThrownBy(() -> lector.leer(archivo))
                .isInstanceOf(ArchivoPagosException.class)
                .hasMessageContaining("UTF-8");
    }

    private Path escribir(String contenido) throws IOException {
        Path archivo = tmp.resolve("pagos-test.csv");
        Files.writeString(archivo, contenido, StandardCharsets.UTF_8);
        return archivo;
    }
}
