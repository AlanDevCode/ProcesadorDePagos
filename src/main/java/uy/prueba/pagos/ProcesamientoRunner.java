package uy.prueba.pagos;

import java.io.PrintStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import uy.prueba.pagos.error.ArchivoPagosException;
import uy.prueba.pagos.error.PersistenciaPagosException;
import uy.prueba.pagos.procesamiento.ProcesadorPagosService;
import uy.prueba.pagos.procesamiento.ResultadoProcesamiento;
import uy.prueba.pagos.resumen.FormateadorResumen;

/**
 * Adaptador entre la línea de comandos y la lógica de negocio.
 *
 * Responsabilidades:
 * 1. Leer el parámetro --archivo.
 * 2. Invocar el procesamiento.
 * 3. Mostrar el resumen por consola.
 * 4. Traducir el resultado (o la excepción) a un código de salida (ver CodigoSalida).
 *
 * No contiene reglas de negocio. Solo captura las excepciones propias y esperadas;
 * un error no previsto se deja propagar para que se vea con su stack trace completo (código 1).
 *
 * La propiedad procesador.ejecutar-al-iniciar=false lo desactiva; la usan las pruebas de integración,
 * que levantan el contexto de Spring sin querer procesar un archivo al arrancar.
 */
@Component
@ConditionalOnProperty(name = "procesador.ejecutar-al-iniciar", havingValue = "true", matchIfMissing = true)
public class ProcesamientoRunner implements ApplicationRunner, ExitCodeGenerator {

    private static final Logger log = LoggerFactory.getLogger(ProcesamientoRunner.class);

    static final String OPCION_ARCHIVO = "archivo";

    private final ProcesadorPagosService procesador;
    private final FormateadorResumen formateador;
    private final PrintStream consola;

    private CodigoSalida codigoSalida = CodigoSalida.OK;

    @Autowired
    public ProcesamientoRunner(ProcesadorPagosService procesador, FormateadorResumen formateador) {
        this(procesador, formateador, System.out);
    }

    /** La consola es inyectable para poder verificar en pruebas qué se imprime. */
    ProcesamientoRunner(ProcesadorPagosService procesador, FormateadorResumen formateador, PrintStream consola) {
        this.procesador = procesador;
        this.formateador = formateador;
        this.consola = consola;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("=== Inicio del procesamiento de pagos ===");
        Optional<Path> archivo = obtenerArchivo(args);
        if (archivo.isEmpty()) {
            log.error("Falta el parámetro obligatorio --{}. Uso: java -jar procesador-pagos-0.0.1.jar --{}=ruta\\al\\archivo.csv",
                    OPCION_ARCHIVO, OPCION_ARCHIVO);
            codigoSalida = CodigoSalida.PARAMETROS_INVALIDOS;
            registrarFin();
            return;
        }

        log.info("Archivo recibido: {}", archivo.get().toAbsolutePath());
        try {
            ResultadoProcesamiento resultado = procesador.procesar(archivo.get());
            // El resumen funcional va por la salida estándar, separado de los logs técnicos.
            consola.print(formateador.formatear(resultado.resumen()));
            codigoSalida = determinarCodigo(resultado);
        } catch (ArchivoPagosException e) {
            log.error("Error de archivo: {}", e.getMessage());
            log.warn("No se guardó nada en la base y no se envió notificación.");
            codigoSalida = CodigoSalida.ERROR_ARCHIVO;
        } catch (PersistenciaPagosException e) {
            log.error("Error de persistencia: {}", e.getMessage(), e);
            log.warn("No se envió notificación: el lote no llegó a guardarse.");
            codigoSalida = CodigoSalida.ERROR_PERSISTENCIA;
        }
        registrarFin();
    }

    private void registrarFin() {
        log.info("=== Proceso finalizado con código de salida {} ({}) ===", codigoSalida.valor(), codigoSalida);
    }

    private CodigoSalida determinarCodigo(ResultadoProcesamiento resultado) {
        if (!resultado.notificacionEnviada()) {
            log.warn("Los pagos se guardaron, pero la notificación falló: {}", resultado.errorNotificacion());
            return CodigoSalida.ERROR_NOTIFICACION;
        }
        return resultado.resumen().tieneRechazos() ? CodigoSalida.OK_CON_RECHAZOS : CodigoSalida.OK;
    }

    /**
     * Devuelve la ruta indicada en --archivo, o vacío si no se pasó, vino en blanco o no es una ruta válida.
     */
    private Optional<Path> obtenerArchivo(ApplicationArguments args) {
        List<String> valores = args.getOptionValues(OPCION_ARCHIVO);
        if (valores == null || valores.isEmpty() || valores.get(0).isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(valores.get(0).trim()));
        } catch (InvalidPathException e) {
            log.error("La ruta indicada en --{} no es válida: {}", OPCION_ARCHIVO, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public int getExitCode() {
        return codigoSalida.valor();
    }

    CodigoSalida codigoSalida() {
        return codigoSalida;
    }
}
