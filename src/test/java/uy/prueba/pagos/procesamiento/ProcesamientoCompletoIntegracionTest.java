package uy.prueba.pagos.procesamiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import uy.prueba.pagos.error.NotificacionException;
import uy.prueba.pagos.error.PersistenciaPagosException;
import uy.prueba.pagos.notificacion.NotificadorProcesamiento;
import uy.prueba.pagos.persistencia.ErrorProcesamientoRepository;

/**
 * Prueba de integración de punta a punta: contexto de Spring real, CSV de ejemplo real y base H2 en memoria.
 *
 * - El notificador se reemplaza por un mock (@MockitoBean) para poder simular su falla.
 * - El repositorio de errores es un "spy" (@MockitoSpyBean): se comporta como el real, salvo cuando
 *   la prueba le indica fallar. Así se simula un error de base de datos DESPUÉS de haber insertado los pagos.
 */
@SpringBootTest
@ActiveProfiles("test")
class ProcesamientoCompletoIntegracionTest {

    private static final Path EJEMPLO = Path.of("data/pagos.csv");

    @Autowired
    ProcesadorPagosService servicio;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    NotificadorProcesamiento notificador;

    @MockitoSpyBean
    ErrorProcesamientoRepository errorRepository;

    @BeforeEach
    void limpiarTablas() {
        jdbc.update("DELETE FROM errores_procesamiento");
        jdbc.update("DELETE FROM pagos");
        jdbc.update("DELETE FROM procesamientos");
    }

    @AfterEach
    void restaurarSpy() {
        reset(errorRepository);
    }

    @Test
    void procesaElCsvDeEjemplo_yGuardaCincoPagosYLosErroresDeLasOtrasCinco() {
        ResultadoProcesamiento resultado = servicio.procesar(EJEMPLO);

        assertThat(resultado.resumen().pagosValidos()).isEqualTo(5);
        assertThat(resultado.resumen().pagosRechazados()).isEqualTo(5);
        assertThat(resultado.resumen().pagosPersistidos()).isEqualTo(5);

        List<Integer> lineasGuardadas = jdbc.queryForList(
                "SELECT numero_linea FROM pagos ORDER BY numero_linea", Integer.class);
        assertThat(lineasGuardadas).containsExactly(2, 3, 9, 10, 11);

        BigDecimal total = jdbc.queryForObject("SELECT SUM(monto) FROM pagos", BigDecimal.class);
        assertThat(total).isEqualByComparingTo("12450");

        List<String> errores = jdbc.queryForList(
                "SELECT numero_linea || ':' || COALESCE(campo, '-') FROM errores_procesamiento ORDER BY numero_linea",
                String.class);
        assertThat(errores).containsExactly(
                "4:documento_cliente", "5:fecha_pago", "6:monto", "7:monto", "8:medio_pago");

        // Todos los registros cuelgan del mismo procesamiento, con el nombre del archivo de origen.
        assertThat(jdbc.queryForObject("SELECT nombre_archivo FROM procesamientos", String.class)).isEqualTo("pagos.csv");
    }

    @Test
    void siFallaLaNotificacion_losPagosQuedanGuardados() {
        doThrow(new NotificacionException("SMTP no disponible", null)).when(notificador).notificar(any());

        ResultadoProcesamiento resultado = servicio.procesar(EJEMPLO);

        assertThat(resultado.notificacionEnviada()).isFalse();
        // Se consulta la base DESPUÉS de la falla: la transacción ya había hecho commit.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pagos", Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM procesamientos", Integer.class)).isEqualTo(1);
    }

    @Test
    void siFallaLaBaseDespuesDeInsertarLosPagos_seRevierteTodo_yNoSeNotifica() {
        doThrow(new DataAccessResourceFailureException("Disco lleno (simulado)"))
                .when(errorRepository).insertarTodos(anyLong(), anyList());

        assertThatThrownBy(() -> servicio.procesar(EJEMPLO))
                .isInstanceOf(PersistenciaPagosException.class)
                .hasMessageContaining("Disco lleno (simulado)");

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pagos", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM procesamientos", Integer.class)).isZero();
        org.mockito.Mockito.verifyNoInteractions(notificador);
    }

    @Test
    void cadaEjecucionGeneraUnProcesamientoNuevo() {
        servicio.procesar(EJEMPLO);
        servicio.procesar(EJEMPLO);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM procesamientos", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pagos", Integer.class)).isEqualTo(10);
    }
}
