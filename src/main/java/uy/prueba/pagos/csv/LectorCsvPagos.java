package uy.prueba.pagos.csv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import uy.prueba.pagos.error.ArchivoPagosException;

/**
 * Lee el archivo CSV y devuelve sus filas como texto (RegistroCsv). No convierte ni valida datos.
 *
 * Responsabilidades:
 * - Comprobar que el archivo existe, se puede leer y no está vacío.
 * - Comprobar que el encabezado tiene exactamente las columnas esperadas.
 * - Conservar el número de línea física de cada fila.
 *
 * Cualquier problema a nivel archivo se informa con ArchivoPagosException (error técnico/estructural
 * que impide el procesamiento completo). Los problemas de una fila puntual NO se tratan acá.
 */
@Component
public class LectorCsvPagos {

    private static final Logger log = LoggerFactory.getLogger(LectorCsvPagos.class);

    public static final String COL_DOCUMENTO = "documento_cliente";
    public static final String COL_FECHA = "fecha_pago";
    public static final String COL_MONTO = "monto";
    public static final String COL_MEDIO_PAGO = "medio_pago";
    public static final String COL_OBSERVACIONES = "observaciones";

    /** Orden y nombres exactos que debe tener el encabezado. */
    public static final List<String> COLUMNAS_ESPERADAS =
            List.of(COL_DOCUMENTO, COL_FECHA, COL_MONTO, COL_MEDIO_PAGO, COL_OBSERVACIONES);

    private static final char BOM_UTF8 = '﻿';

    /*
     * - Sin setHeader(): el encabezado se lee como un registro más y se valida manualmente,
     *   para poder dar un mensaje claro (columnas faltantes/sobrantes) y no depender del mapeo por nombre.
     * - ignoreEmptyLines(false): una línea en blanco sigue contando para el número de registro,
     *   así el número de línea informado coincide con el que ve el usuario en un editor.
     *   Esas líneas en blanco se descartan explícitamente más abajo.
     * - ignoreSurroundingSpaces: " 1500 " se lee como "1500".
     */
    private static final CSVFormat FORMATO = CSVFormat.DEFAULT.builder()
            .setIgnoreEmptyLines(false)
            .setIgnoreSurroundingSpaces(true)
            .get();

    public List<RegistroCsv> leer(Path archivo) {
        validarArchivoAccesible(archivo);

        try (BufferedReader reader = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) {
            descartarBom(reader);
            try (CSVParser parser = FORMATO.parse(reader)) {
                List<CSVRecord> registros = parser.getRecords();
                return convertir(archivo, registros);
            }
        } catch (MalformedInputException e) {
            throw new ArchivoPagosException("El archivo " + archivo + " no está codificado en UTF-8.", e);
        } catch (IOException | UncheckedIOException e) {
            // UncheckedIOException: Commons CSV la usa para errores de formato (p. ej. comillas sin cerrar).
            throw new ArchivoPagosException("No se pudo leer el archivo " + archivo + ": " + e.getMessage(), e);
        }
    }

    private void validarArchivoAccesible(Path archivo) {
        if (!Files.exists(archivo)) {
            throw new ArchivoPagosException("El archivo no existe: " + archivo.toAbsolutePath());
        }
        if (!Files.isRegularFile(archivo)) {
            throw new ArchivoPagosException("La ruta no es un archivo: " + archivo.toAbsolutePath());
        }
        if (!Files.isReadable(archivo)) {
            throw new ArchivoPagosException("El archivo no tiene permisos de lectura: " + archivo.toAbsolutePath());
        }
        log.info("Verificación de archivo: existe y es legible ({} bytes)", tamanio(archivo));
    }

    /** Solo informativo para el log: si no se puede obtener el tamaño, no se interrumpe el proceso. */
    private String tamanio(Path archivo) {
        try {
            return String.valueOf(Files.size(archivo));
        } catch (IOException e) {
            return "tamaño desconocido";
        }
    }

    /** Excel y otros editores agregan un BOM al inicio de los UTF-8; si no se quita, rompe el encabezado. */
    private void descartarBom(BufferedReader reader) throws IOException {
        reader.mark(1);
        int primerCaracter = reader.read();
        if (primerCaracter != BOM_UTF8) {
            reader.reset();
        }
    }

    private List<RegistroCsv> convertir(Path archivo, List<CSVRecord> registros) {
        if (registros.isEmpty()) {
            throw new ArchivoPagosException("El archivo está vacío: " + archivo.getFileName());
        }

        validarEncabezado(registros.get(0));
        log.info("Encabezado verificado: {}", String.join(",", COLUMNAS_ESPERADAS));

        List<RegistroCsv> filas = new ArrayList<>();
        for (CSVRecord registro : registros.subList(1, registros.size())) {
            if (esLineaEnBlanco(registro)) {
                continue;
            }
            filas.add(aRegistroCsv(registro));
        }

        if (filas.isEmpty()) {
            throw new ArchivoPagosException("El archivo " + archivo.getFileName()
                    + " solo contiene el encabezado; no hay pagos para procesar.");
        }
        return filas;
    }

    private void validarEncabezado(CSVRecord encabezado) {
        List<String> recibidas = encabezado.stream().map(String::trim).toList();
        if (!recibidas.equals(COLUMNAS_ESPERADAS)) {
            throw new ArchivoPagosException("Encabezado incorrecto. Se esperaba: "
                    + String.join(",", COLUMNAS_ESPERADAS) + " | Se recibió: " + String.join(",", recibidas));
        }
    }

    private boolean esLineaEnBlanco(CSVRecord registro) {
        return registro.size() == 1 && registro.get(0).isBlank();
    }

    /**
     * Con ignoreEmptyLines(false) y sin campos multilínea, el número de registro coincide con la línea física.
     * Si una fila trae menos columnas, los campos faltantes quedan en null; el validador rechaza la fila.
     */
    private RegistroCsv aRegistroCsv(CSVRecord registro) {
        return new RegistroCsv(
                Math.toIntExact(registro.getRecordNumber()),
                registro.size(),
                valor(registro, 0),
                valor(registro, 1),
                valor(registro, 2),
                valor(registro, 3),
                valor(registro, 4));
    }

    private String valor(CSVRecord registro, int indice) {
        return indice < registro.size() ? registro.get(indice) : null;
    }
}
