package uy.prueba.pagos.validacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import uy.prueba.pagos.csv.RegistroCsv;
import uy.prueba.pagos.dominio.ErrorValidacion;
import uy.prueba.pagos.dominio.Pago;

class ValidadorPagosTest {

    private final ValidadorPagos validador = new ValidadorPagos(new ConversorCampos("M/d/uuuu"));

    @Test
    void filaCorrecta_produceUnPagoConTiposJava() {
        ResultadoValidacion resultado = validador.validar(fila("45678901", "4/10/2026", "1500", "transferencia", "Pago en fecha"));

        assertThat(resultado).isInstanceOf(ResultadoValidacion.Valido.class);
        Pago pago = ((ResultadoValidacion.Valido) resultado).pago();
        assertThat(pago.numeroLinea()).isEqualTo(2);
        assertThat(pago.documentoCliente()).isEqualTo("45678901");
        assertThat(pago.fechaPago()).isEqualTo(LocalDate.of(2026, 4, 10));
        assertThat(pago.monto()).isEqualByComparingTo("1500");
        assertThat(pago.medioPago()).isEqualTo("transferencia");
        assertThat(pago.observaciones()).isEqualTo("Pago en fecha");
    }

    @Test
    void observacionesVacias_sonOpcionalesYQuedanNull() {
        Pago pago = valido(fila("38945612", "4/9/2026", "3200", "tarjeta", ""));

        assertThat(pago.observaciones()).isNull();
    }

    @Test
    void espaciosAlrededor_seRecortan() {
        Pago pago = valido(fila(" 123 ", "4/9/2026", "10", " efectivo ", "  "));

        assertThat(pago.documentoCliente()).isEqualTo("123");
        assertThat(pago.medioPago()).isEqualTo("efectivo");
        assertThat(pago.observaciones()).isNull();
    }

    @Test
    void documentoFaltante_esRechazado() {
        assertThat(errores(fila("", "4/8/2026", "1800", "efectivo", "")))
                .singleElement()
                .satisfies(e -> {
                    assertThat(e.campo()).isEqualTo("documento_cliente");
                    assertThat(e.descripcion()).contains("obligatorio");
                });
    }

    @Test
    void fechaInvalida_esRechazadaInformandoElValorRecibido() {
        assertThat(errores(fila("47895632", "2026-14-01", "2400", "transferencia", "")))
                .singleElement()
                .satisfies(e -> {
                    assertThat(e.campo()).isEqualTo("fecha_pago");
                    assertThat(e.valorRecibido()).isEqualTo("2026-14-01");
                    assertThat(e.descripcion()).contains("M/d/uuuu");
                });
    }

    @Test
    void fechaFaltante_esRechazada() {
        assertThat(errores(fila("1", "", "10", "efectivo", "")))
                .singleElement()
                .extracting(ErrorValidacion::descripcion).asString().contains("obligatoria");
    }

    @Test
    void montoNegativo_esRechazado() {
        assertThat(errores(fila("51234987", "4/7/2026", "-500", "efectivo", "")))
                .singleElement()
                .extracting(ErrorValidacion::descripcion).isEqualTo("El monto debe ser mayor que cero.");
    }

    @Test
    void montoCero_esRechazado_inclusoConDecimales() {
        assertThat(errores(fila("1", "4/7/2026", "0.00", "efectivo", "")))
                .singleElement()
                .extracting(ErrorValidacion::descripcion).isEqualTo("El monto debe ser mayor que cero.");
    }

    @Test
    void montoNoNumerico_esRechazadoConMensajeDistintoAlDeNegativo() {
        assertThat(errores(fila("62345981", "4/6/2026", "abc", "tarjeta", "")))
                .singleElement()
                .extracting(ErrorValidacion::descripcion).asString().contains("no es numérico");
    }

    @Test
    void montoConMasDeDosDecimales_esRechazadoSinRedondear() {
        assertThat(errores(fila("1", "4/6/2026", "10.123", "tarjeta", "")))
                .singleElement()
                .extracting(ErrorValidacion::descripcion).asString().contains("2 decimales");
    }

    @Test
    void montoDemasiadoGrande_esRechazado() {
        assertThat(errores(fila("1", "4/6/2026", "12345678901234", "tarjeta", "")))
                .singleElement()
                .extracting(ErrorValidacion::descripcion).asString().contains("máximo permitido");
    }

    @Test
    void montoEnElLimite_esAceptado() {
        assertThat(valido(fila("1", "4/6/2026", "9999999999999.99", "tarjeta", "")).monto())
                .isEqualByComparingTo(new BigDecimal("9999999999999.99"));
    }

    @Test
    void medioDePagoFaltante_esRechazado() {
        assertThat(errores(fila("74561239", "4/5/2026", "2100", "", "Sin medio de pago")))
                .singleElement()
                .satisfies(e -> assertThat(e.campo()).isEqualTo("medio_pago"));
    }

    @Test
    void documentoDemasiadoLargo_esRechazado() {
        assertThat(errores(fila("1".repeat(21), "4/5/2026", "10", "efectivo", "")))
                .singleElement()
                .extracting(ErrorValidacion::descripcion).asString().contains("20 caracteres");
    }

    @Test
    void filaConVariosErrores_informaTodosYNoSoloElPrimero() {
        List<ErrorValidacion> errores = errores(fila("", "fecha-mala", "-1", " ", "x".repeat(300)));

        assertThat(errores).extracting(ErrorValidacion::campo)
                .containsExactly("documento_cliente", "fecha_pago", "monto", "medio_pago", "observaciones");
        assertThat(errores).allSatisfy(e -> assertThat(e.numeroLinea()).isEqualTo(2));
    }

    @Test
    void filaConCantidadDeColumnasIncorrecta_informaUnUnicoErrorDeEstructura() {
        RegistroCsv corta = new RegistroCsv(7, 3, "1", "4/1/2026", "10", null, null);

        assertThat(errores(corta)).singleElement().satisfies(e -> {
            assertThat(e.numeroLinea()).isEqualTo(7);
            assertThat(e.campo()).isNull();
            assertThat(e.descripcion()).contains("3 columnas").contains("5");
        });
    }

    private RegistroCsv fila(String documento, String fecha, String monto, String medio, String observaciones) {
        return new RegistroCsv(2, 5, documento, fecha, monto, medio, observaciones);
    }

    private Pago valido(RegistroCsv fila) {
        ResultadoValidacion resultado = validador.validar(fila);
        assertThat(resultado).isInstanceOf(ResultadoValidacion.Valido.class);
        return ((ResultadoValidacion.Valido) resultado).pago();
    }

    private List<ErrorValidacion> errores(RegistroCsv fila) {
        ResultadoValidacion resultado = validador.validar(fila);
        assertThat(resultado).isInstanceOf(ResultadoValidacion.Invalido.class);
        return ((ResultadoValidacion.Invalido) resultado).errores();
    }
}
