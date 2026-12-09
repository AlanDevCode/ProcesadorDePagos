package uy.prueba.pagos.persistencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import uy.prueba.pagos.dominio.ErrorValidacion;
import uy.prueba.pagos.dominio.Pago;
import uy.prueba.pagos.persistencia.RegistroProcesamientoService.LoteRegistrado;

/**
 * Prueba de integración de la capa de persistencia contra una base H2 real (en memoria),
 * con el schema.sql de producción y el proxy transaccional de Spring.
 */
@SpringBootTest
@ActiveProfiles("test")
class RegistroProcesamientoServiceIntegracionTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 8, 10, 0, 0);

    @Autowired
    RegistroProcesamientoService registro;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void limpiarTablas() {
        jdbc.update("DELETE FROM errores_procesamiento");
        jdbc.update("DELETE FROM pagos");
        jdbc.update("DELETE FROM procesamientos");
    }

    @Test
    void guardaProcesamientoPagosYErroresConLosTiposCorrectos() {
        Pago pago = new Pago(2, "45678901", LocalDate.of(2026, 4, 10), new BigDecimal("1500.50"), "transferencia", null);
        ErrorValidacion error = new ErrorValidacion(3, "monto", "abc", "El monto no es numérico.");

        LoteRegistrado lote = registro.registrar("pagos.csv", AHORA, List.of(pago), List.of(error));

        assertThat(lote.pagosPersistidos()).isEqualTo(1);

        Map<String, Object> procesamiento = jdbc.queryForMap("SELECT * FROM procesamientos WHERE id = ?", lote.procesamientoId());
        assertThat(procesamiento.get("NOMBRE_ARCHIVO")).isEqualTo("pagos.csv");

        Map<String, Object> fila = jdbc.queryForMap("SELECT * FROM pagos WHERE procesamiento_id = ?", lote.procesamientoId());
        assertThat(fila.get("NUMERO_LINEA")).isEqualTo(2);
        assertThat(fila.get("DOCUMENTO_CLIENTE")).isEqualTo("45678901");
        assertThat(((java.sql.Date) fila.get("FECHA_PAGO")).toLocalDate()).isEqualTo(LocalDate.of(2026, 4, 10));
        assertThat((BigDecimal) fila.get("MONTO")).isEqualByComparingTo("1500.50");
        assertThat(fila.get("OBSERVACIONES")).isNull();

        Map<String, Object> filaError = jdbc.queryForMap("SELECT * FROM errores_procesamiento WHERE procesamiento_id = ?",
                lote.procesamientoId());
        assertThat(filaError.get("CAMPO")).isEqualTo("monto");
        assertThat(filaError.get("VALOR_RECIBIDO")).isEqualTo("abc");
    }

    @Test
    void siFallaUnInsert_seRevierteTodoElLote_inclusoLoYaInsertado() {
        // Dos pagos con la misma línea violan UNIQUE(procesamiento_id, numero_linea) en el SEGUNDO insert.
        // Antes de fallar ya se insertaron el procesamiento y (dentro del batch) el primer pago.
        Pago pago = new Pago(2, "1", LocalDate.of(2026, 4, 1), BigDecimal.TEN, "efectivo", null);

        assertThatThrownBy(() -> registro.registrar("pagos.csv", AHORA, List.of(pago, pago), List.of()))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(contar("procesamientos")).isZero();
        assertThat(contar("pagos")).isZero();
    }

    @Test
    void laBaseRechazaMontosNoPositivos_comoDefensaEnProfundidad() {
        Pago invalido = new Pago(2, "1", LocalDate.of(2026, 4, 1), new BigDecimal("-1"), "efectivo", null);

        assertThatThrownBy(() -> registro.registrar("x.csv", AHORA, List.of(invalido), List.of()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(contar("procesamientos")).isZero();
    }

    @Test
    void valorRecibidoMuyLargo_seRecortaYNoRompeElGuardado() {
        ErrorValidacion error = new ErrorValidacion(2, "observaciones", "x".repeat(400), "Demasiado largo.");

        LoteRegistrado lote = registro.registrar("x.csv", AHORA, List.of(), List.of(error));

        String guardado = jdbc.queryForObject(
                "SELECT valor_recibido FROM errores_procesamiento WHERE procesamiento_id = ?", String.class,
                lote.procesamientoId());
        assertThat(guardado).hasSize(ErrorProcesamientoRepository.MAX_VALOR_RECIBIDO);
    }

    @Test
    void valorRecibidoVacio_seGuardaComoNull() {
        LoteRegistrado lote = registro.registrar("x.csv", AHORA, List.of(),
                List.of(new ErrorValidacion(2, "documento_cliente", "", "El documento del cliente es obligatorio.")));

        assertThat(jdbc.queryForObject("SELECT valor_recibido FROM errores_procesamiento WHERE procesamiento_id = ?",
                String.class, lote.procesamientoId())).isNull();
    }

    @Test
    void loteSinPagosValidos_registraIgualElProcesamientoYSusErrores() {
        LoteRegistrado lote = registro.registrar("x.csv", AHORA, List.of(),
                List.of(new ErrorValidacion(2, null, null, "La fila tiene 3 columnas; se esperaban 5.")));

        assertThat(lote.pagosPersistidos()).isZero();
        assertThat(contar("procesamientos")).isEqualTo(1);
        assertThat(contar("errores_procesamiento")).isEqualTo(1);
    }

    private int contar(String tabla) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla, Integer.class);
    }
}
