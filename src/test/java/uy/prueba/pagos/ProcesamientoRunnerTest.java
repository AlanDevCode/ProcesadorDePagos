package uy.prueba.pagos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import uy.prueba.pagos.dominio.ErrorValidacion;
import uy.prueba.pagos.error.ArchivoPagosException;
import uy.prueba.pagos.error.PersistenciaPagosException;
import uy.prueba.pagos.procesamiento.ProcesadorPagosService;
import uy.prueba.pagos.procesamiento.ResultadoProcesamiento;
import uy.prueba.pagos.resumen.FormateadorResumen;
import uy.prueba.pagos.resumen.ResumenProcesamiento;

/**
 * Test unitario del adaptador de consola: el servicio es un mock; se verifica la traducción
 * de cada situación a su código de salida y que el resumen se imprime.
 * DefaultApplicationArguments simula lo que el usuario escribe en la terminal.
 */
class ProcesamientoRunnerTest {

    private final ProcesadorPagosService servicio = mock(ProcesadorPagosService.class);
    private final ByteArrayOutputStream salida = new ByteArrayOutputStream();
    private final ProcesamientoRunner runner = new ProcesamientoRunner(servicio, new FormateadorResumen(),
            new PrintStream(salida, true, StandardCharsets.UTF_8));

    @Test
    void sinParametroArchivo_terminaConCodigoParametrosInvalidos() {
        runner.run(new DefaultApplicationArguments());

        assertThat(runner.codigoSalida()).isEqualTo(CodigoSalida.PARAMETROS_INVALIDOS);
        assertThat(runner.getExitCode()).isEqualTo(2);
        verifyNoInteractions(servicio);
    }

    @Test
    void conArchivoEnBlanco_terminaConCodigoParametrosInvalidos() {
        runner.run(new DefaultApplicationArguments("--archivo="));

        assertThat(runner.codigoSalida()).isEqualTo(CodigoSalida.PARAMETROS_INVALIDOS);
        verifyNoInteractions(servicio);
    }

    @Test
    void todoCorrecto_imprimeResumenYTerminaOk() {
        when(servicio.procesar(Path.of("data/pagos.csv"))).thenReturn(new ResultadoProcesamiento(resumen(0), null));

        runner.run(new DefaultApplicationArguments("--archivo=data/pagos.csv"));

        assertThat(runner.getExitCode()).isZero();
        assertThat(salida.toString(StandardCharsets.UTF_8)).contains("RESUMEN DEL PROCESAMIENTO DE PAGOS");
    }

    @Test
    void conRechazos_terminaConCodigoOkConRechazos() {
        when(servicio.procesar(any())).thenReturn(new ResultadoProcesamiento(resumen(1), null));

        runner.run(new DefaultApplicationArguments("--archivo=x.csv"));

        assertThat(runner.codigoSalida()).isEqualTo(CodigoSalida.OK_CON_RECHAZOS);
        assertThat(runner.getExitCode()).isEqualTo(5);
    }

    @Test
    void falloDeNotificacion_tienePrioridadSobreRechazos_yAunAsiImprimeElResumen() {
        when(servicio.procesar(any())).thenReturn(new ResultadoProcesamiento(resumen(1), "SMTP caído"));

        runner.run(new DefaultApplicationArguments("--archivo=x.csv"));

        assertThat(runner.codigoSalida()).isEqualTo(CodigoSalida.ERROR_NOTIFICACION);
        assertThat(runner.getExitCode()).isEqualTo(6);
        assertThat(salida.toString(StandardCharsets.UTF_8)).contains("Pagos persistidos");
    }

    @Test
    void errorDeArchivo_terminaConCodigo3() {
        when(servicio.procesar(any())).thenThrow(new ArchivoPagosException("El archivo no existe"));

        runner.run(new DefaultApplicationArguments("--archivo=no-existe.csv"));

        assertThat(runner.codigoSalida()).isEqualTo(CodigoSalida.ERROR_ARCHIVO);
        assertThat(runner.getExitCode()).isEqualTo(3);
        assertThat(salida.size()).isZero();
    }

    @Test
    void errorDePersistencia_terminaConCodigo4() {
        when(servicio.procesar(any())).thenThrow(new PersistenciaPagosException("BD caída", null));

        runner.run(new DefaultApplicationArguments("--archivo=x.csv"));

        assertThat(runner.codigoSalida()).isEqualTo(CodigoSalida.ERROR_PERSISTENCIA);
        assertThat(runner.getExitCode()).isEqualTo(4);
    }

    private ResumenProcesamiento resumen(int rechazados) {
        List<ErrorValidacion> errores = rechazados == 0 ? List.of()
                : List.of(new ErrorValidacion(4, "monto", "abc", "El monto no es numérico."));
        return new ResumenProcesamiento(1L, "x.csv", LocalDateTime.of(2026, 1, 1, 0, 0),
                1 + rechazados, 1, rechazados, 1, BigDecimal.TEN, errores);
    }
}
