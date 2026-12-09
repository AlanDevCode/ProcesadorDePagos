package uy.prueba.pagos.procesamiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import uy.prueba.pagos.csv.LectorCsvPagos;
import uy.prueba.pagos.dominio.ErrorValidacion;
import uy.prueba.pagos.dominio.Pago;
import uy.prueba.pagos.error.ArchivoPagosException;
import uy.prueba.pagos.error.NotificacionException;
import uy.prueba.pagos.error.PersistenciaPagosException;
import uy.prueba.pagos.notificacion.NotificadorProcesamiento;
import uy.prueba.pagos.persistencia.RegistroProcesamientoService;
import uy.prueba.pagos.persistencia.RegistroProcesamientoService.LoteRegistrado;
import uy.prueba.pagos.validacion.ConversorCampos;
import uy.prueba.pagos.validacion.ValidadorPagos;

/**
 * Prueba unitaria del orquestador: lector y validador son reales (lógica pura, sin I/O de red ni BD);
 * la persistencia y la notificación se reemplazan con mocks de Mockito para controlar sus fallas.
 */
@ExtendWith(MockitoExtension.class)
class ProcesadorPagosServiceTest {

    private static final Path EJEMPLO = Path.of("data/pagos.csv");
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC);

    @Mock
    RegistroProcesamientoService registro;

    @Mock
    NotificadorProcesamiento notificador;

    @Captor
    ArgumentCaptor<List<Pago>> pagosCaptor;

    @Captor
    ArgumentCaptor<List<ErrorValidacion>> erroresCaptor;

    private ProcesadorPagosService servicio;

    @BeforeEach
    void crearServicio() {
        servicio = new ProcesadorPagosService(new LectorCsvPagos(),
                new ValidadorPagos(new ConversorCampos("M/d/uuuu")), registro, notificador, RELOJ);
    }

    @Test
    void archivoDeEjemplo_separaCincoValidosYCincoRechazados() {
        when(registro.registrar(anyString(), any(), anyList(), anyList())).thenReturn(new LoteRegistrado(1L, 5));

        ResultadoProcesamiento resultado = servicio.procesar(EJEMPLO);

        verify(registro).registrar(eq("pagos.csv"), eq(LocalDateTime.of(2026, 12, 8, 12, 0)),
                pagosCaptor.capture(), erroresCaptor.capture());
        assertThat(pagosCaptor.getValue()).extracting(Pago::numeroLinea).containsExactly(2, 3, 9, 10, 11);
        assertThat(erroresCaptor.getValue()).extracting(ErrorValidacion::numeroLinea).containsExactly(4, 5, 6, 7, 8);

        var resumen = resultado.resumen();
        assertThat(resumen.totalFilas()).isEqualTo(10);
        assertThat(resumen.pagosValidos()).isEqualTo(5);
        assertThat(resumen.pagosRechazados()).isEqualTo(5);
        assertThat(resumen.pagosPersistidos()).isEqualTo(5);
        // 1500 + 3200 + 1800 + 950 + 5000
        assertThat(resumen.importeTotalValidos()).isEqualByComparingTo("12450");
        assertThat(resultado.notificacionEnviada()).isTrue();
        verify(notificador).notificar(resumen);
    }

    @Test
    void rechazadosCuentaFilas_noErrores() throws IOException {
        Path archivo = Path.of("target/test-varios-errores.csv");
        java.nio.file.Files.writeString(archivo,
                "documento_cliente,fecha_pago,monto,medio_pago,observaciones\n,mala,-1,,\n1,4/1/2026,10,efectivo,\n");
        when(registro.registrar(anyString(), any(), anyList(), anyList())).thenReturn(new LoteRegistrado(1L, 1));

        var resumen = servicio.procesar(archivo).resumen();

        assertThat(resumen.pagosRechazados()).isEqualTo(1);
        assertThat(resumen.errores()).hasSize(4);
    }

    @Test
    void falloDeNotificacion_noSePropaga_yQuedaInformadoEnElResultado() {
        when(registro.registrar(anyString(), any(), anyList(), anyList())).thenReturn(new LoteRegistrado(1L, 5));
        doThrow(new NotificacionException("SMTP caído", null)).when(notificador).notificar(any());

        ResultadoProcesamiento resultado = servicio.procesar(EJEMPLO);

        assertThat(resultado.notificacionEnviada()).isFalse();
        assertThat(resultado.errorNotificacion()).isEqualTo("SMTP caído");
        assertThat(resultado.resumen().pagosPersistidos()).isEqualTo(5);
    }

    @Test
    void falloDePersistencia_seTraduceAErrorPropio_yNoSeNotifica() {
        when(registro.registrar(anyString(), any(), anyList(), anyList()))
                .thenThrow(new DataAccessResourceFailureException("Conexión rechazada"));

        assertThatThrownBy(() -> servicio.procesar(EJEMPLO))
                .isInstanceOf(PersistenciaPagosException.class)
                .hasMessageContaining("Se revirtió la transacción")
                .hasMessageContaining("Conexión rechazada");
        verify(notificador, never()).notificar(any());
    }

    @Test
    void errorDeArchivo_noTocaLaBaseNiNotifica() {
        assertThatThrownBy(() -> servicio.procesar(Path.of("no-existe.csv")))
                .isInstanceOf(ArchivoPagosException.class);
        verifyNoInteractions(registro, notificador);
    }
}
