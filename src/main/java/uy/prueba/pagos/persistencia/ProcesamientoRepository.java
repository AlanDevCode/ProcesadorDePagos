package uy.prueba.pagos.persistencia;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * Acceso a la tabla PROCESAMIENTOS (una fila por ejecución del programa).
 */
@Repository
public class ProcesamientoRepository {

    private static final String SQL_INSERTAR =
            "INSERT INTO procesamientos (nombre_archivo, fecha_procesamiento) VALUES (?, ?)";

    private final JdbcTemplate jdbcTemplate;

    public ProcesamientoRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Inserta el procesamiento y devuelve el id generado por la base (columna IDENTITY).
     * KeyHolder recoge la clave autogenerada que devuelve el driver JDBC.
     */
    public long insertar(String nombreArchivo, LocalDateTime fechaProcesamiento) {
        KeyHolder claves = new GeneratedKeyHolder();
        jdbcTemplate.update(conexion -> {
            PreparedStatement ps = conexion.prepareStatement(SQL_INSERTAR, new String[] {"id"});
            ps.setString(1, nombreArchivo);
            ps.setTimestamp(2, Timestamp.valueOf(fechaProcesamiento));
            return ps;
        }, claves);
        return Objects.requireNonNull(claves.getKey(), "La base no devolvió el id generado").longValue();
    }
}
