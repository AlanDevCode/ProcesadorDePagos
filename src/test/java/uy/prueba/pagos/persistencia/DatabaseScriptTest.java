package uy.prueba.pagos.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * Verifica que el script manual sql/database.sql es ejecutable y crea la misma estructura que schema.sql.
 * Usa una base H2 en memoria propia, sin Spring Boot.
 */
class DatabaseScriptTest {

    @Test
    void elScriptManualCreaLasTresTablas_yEsReejecutable() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:mem:script-manual;DB_CLOSE_DELAY=-1", "sa", "");
        ResourceDatabasePopulator script = new ResourceDatabasePopulator(new FileSystemResource("sql/database.sql"));

        script.execute(dataSource);
        script.execute(dataSource); // segunda vez: los DROP IF EXISTS lo hacen repetible

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<String> tablas = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'PUBLIC' ORDER BY table_name",
                String.class);
        assertThat(tablas).containsExactly("ERRORES_PROCESAMIENTO", "PAGOS", "PROCESAMIENTOS");

        List<String> columnasManual = columnas(jdbc);

        DriverManagerDataSource otra = new DriverManagerDataSource("jdbc:h2:mem:schema-auto;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new FileSystemResource("src/main/resources/schema.sql")).execute(otra);
        assertThat(columnas(new JdbcTemplate(otra))).isEqualTo(columnasManual);
    }

    private List<String> columnas(JdbcTemplate jdbc) {
        return jdbc.queryForList("""
                SELECT table_name || '.' || column_name || ':' || data_type || ':' || is_nullable
                FROM information_schema.columns WHERE table_schema = 'PUBLIC'
                ORDER BY table_name, ordinal_position""", String.class);
    }
}
