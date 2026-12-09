package uy.prueba.pagos.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Beans de infraestructura propios de la aplicación.
 */
@Configuration
@EnableConfigurationProperties(ProcesadorProperties.class)
public class AplicacionConfig {

    /**
     * Reloj inyectable: el código pide la hora a este bean en lugar de llamar a LocalDateTime.now() "a ciegas",
     * lo que permite fijar la hora en las pruebas.
     */
    @Bean
    public Clock reloj() {
        return Clock.systemDefaultZone();
    }
}
