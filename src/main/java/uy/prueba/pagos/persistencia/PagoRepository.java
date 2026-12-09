package uy.prueba.pagos.persistencia;

import java.sql.Date;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import uy.prueba.pagos.dominio.Pago;

/**
 * Acceso a la tabla PAGOS mediante JdbcTemplate con SQL parametrizado (?), lo que evita inyección SQL:
 * los valores viajan separados de la sentencia y el driver nunca los interpreta como SQL.
 */
@Repository
public class PagoRepository {

    private static final String SQL_INSERTAR = """
            INSERT INTO pagos (procesamiento_id, numero_linea, documento_cliente, fecha_pago,
                               monto, medio_pago, observaciones)
            VALUES (?, ?, ?, ?, ?, ?, ?)""";

    private final JdbcTemplate jdbcTemplate;

    public PagoRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Inserta todos los pagos en un único batch JDBC (menos idas y vueltas a la base que un INSERT por pago).
     * No abre transacción propia: participa de la transacción de quien la llama.
     *
     * @return cantidad de filas insertadas, según lo informado por el driver.
     */
    public int insertarTodos(long procesamientoId, List<Pago> pagos) {
        if (pagos.isEmpty()) {
            return 0;
        }
        int[][] resultados = jdbcTemplate.batchUpdate(SQL_INSERTAR, pagos, pagos.size(), (ps, pago) -> {
            ps.setLong(1, procesamientoId);
            ps.setInt(2, pago.numeroLinea());
            ps.setString(3, pago.documentoCliente());
            ps.setDate(4, Date.valueOf(pago.fechaPago()));
            ps.setBigDecimal(5, pago.monto());
            ps.setString(6, pago.medioPago());
            ps.setString(7, pago.observaciones());
        });
        return contarInsertadas(resultados);
    }

    /** SUCCESS_NO_INFO: el driver confirma que ejecutó la sentencia, pero no cuántas filas afectó. */
    private int contarInsertadas(int[][] resultados) {
        return (int) Arrays.stream(resultados)
                .flatMapToInt(Arrays::stream)
                .filter(filas -> filas > 0 || filas == Statement.SUCCESS_NO_INFO)
                .count();
    }
}
