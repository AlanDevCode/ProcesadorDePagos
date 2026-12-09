package uy.prueba.pagos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Punto de entrada de la aplicación.
 *
 * Es un proceso batch: arranca, procesa un archivo y termina.
 * El código de salida del proceso lo decide ProcesamientoRunner (ExitCodeGenerator).
 */
@SpringBootApplication
public class ProcesadorPagosApplication {

    public static void main(String[] args) {
        ConfigurableApplicationContext contexto = SpringApplication.run(ProcesadorPagosApplication.class, args);
        // SpringApplication.exit cierra el contexto ordenadamente y devuelve el código
        // que informan los beans ExitCodeGenerator. System.exit lo entrega al sistema operativo.
        System.exit(SpringApplication.exit(contexto));
    }
}
