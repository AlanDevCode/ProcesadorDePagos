package uy.prueba.pagos.validacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConversorCamposTest {

    private final ConversorCampos conversor = new ConversorCampos("M/d/uuuu");

    @Test
    void fechaMesDiaAnio_seInterpretaComoMesPrimero() {
        assertThat(conversor.aFecha("4/10/2026")).contains(LocalDate.of(2026, 4, 10));
        assertThat(conversor.aFecha("04/09/2026")).contains(LocalDate.of(2026, 4, 9));
        assertThat(conversor.aFecha(" 4/2/2026 ")).contains(LocalDate.of(2026, 4, 2));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "2026-14-01",   // formato ISO, además mes 14
            "13/1/2026",    // mes 13
            "2/30/2026",    // 30 de febrero: con resolver SMART se "corregiría" a 28/2; STRICT lo rechaza
            "2/29/2026",    // 2026 no es bisiesto
            "4/10/26",      // año de 2 dígitos
            "4-10-2026",
            "hoy",
            ""
    })
    void fechasInvalidas_noSeConvierten(String texto) {
        assertThat(conversor.aFecha(texto)).isEmpty();
    }

    @Test
    void anioBisiesto_esValido() {
        assertThat(conversor.aFecha("2/29/2028")).contains(LocalDate.of(2028, 2, 29));
    }

    @Test
    void elFormatoEsConfigurable() {
        ConversorCampos diaMes = new ConversorCampos("d/M/uuuu");

        assertThat(diaMes.aFecha("4/10/2026")).contains(LocalDate.of(2026, 10, 4));
    }

    @Test
    void montos_seConviertenABigDecimalSinPerderPrecision() {
        assertThat(conversor.aMonto("1500")).contains(new BigDecimal("1500"));
        assertThat(conversor.aMonto("0.10")).contains(new BigDecimal("0.10"));
        assertThat(conversor.aMonto(" 950.5 ")).contains(new BigDecimal("950.5"));
    }

    @Test
    void montoNegativo_seConvierte_porqueSuValidezLaDecideElValidador() {
        assertThat(conversor.aMonto("-500")).contains(new BigDecimal("-500"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1,500", "1E3", "+5", "12.", ".5", "$100", "1 500", ""})
    void montosNoNumericos_noSeConvierten(String texto) {
        assertThat(conversor.aMonto(texto)).isEmpty();
    }
}
