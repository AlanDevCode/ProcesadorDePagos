package uy.prueba.pagos.persistencia;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import uy.prueba.pagos.dominio.ErrorValidacion;

/**
 * Acceso a la tabla ERRORES_PROCESAMIENTO.
 */
@Repository
public class ErrorProcesamientoRepository {

    /** Coincide con VARCHAR(255) de valor_recibido: un valor basura muy largo no debe romper el guardado. */
    static final int MAX_VALOR_RECIBIDO = 255;

    private static final String SQL_INSERTAR = """
            INSERT INTO errores_procesamiento (procesamiento_id, numero_linea, campo, valor_recibido, descripcion)
            VALUES (?, ?, ?, ?, ?)""";

    private final JdbcTemplate jdbcTemplate;

    public ErrorProcesamientoRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insertarTodos(long procesamientoId, List<ErrorValidacion> errores) {
        if (errores.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(SQL_INSERTAR, errores, errores.size(), (ps, error) -> {
            ps.setLong(1, procesamientoId);
            ps.setInt(2, error.numeroLinea());
            ps.setString(3, error.campo());
            ps.setString(4, recortar(error.valorRecibido()));
            ps.setString(5, error.descripcion());
        });
    }

    /** Vacío se guarda como NULL ("no se recibió valor"); un valor demasiado largo se recorta. */
    private String recortar(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        if (valor.length() <= MAX_VALOR_RECIBIDO) {
            return valor;
        }
        return valor.substring(0, MAX_VALOR_RECIBIDO);
    }
}
