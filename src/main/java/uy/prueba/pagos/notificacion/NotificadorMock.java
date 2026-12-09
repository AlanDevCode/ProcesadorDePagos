package uy.prueba.pagos.notificacion;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import uy.prueba.pagos.config.ProcesadorProperties;
import uy.prueba.pagos.error.NotificacionException;
import uy.prueba.pagos.resumen.FormateadorResumen;
import uy.prueba.pagos.resumen.ResumenProcesamiento;

/**
 * Implementación por defecto: en lugar de enviar el correo, lo escribe en un archivo .txt
 * (un archivo por procesamiento) y deja constancia en el log.
 *
 * Permite ejecutar y verificar la prueba sin configurar una cuenta SMTP, y el archivo generado
 * sirve como evidencia de qué se habría enviado.
 */
@Component
@ConditionalOnProperty(name = "procesador.notificacion.tipo", havingValue = "mock", matchIfMissing = true)
public class NotificadorMock implements NotificadorProcesamiento {

    private static final Logger log = LoggerFactory.getLogger(NotificadorMock.class);

    private final ProcesadorProperties.Notificacion configuracion;
    private final FormateadorResumen formateador;

    public NotificadorMock(ProcesadorProperties propiedades, FormateadorResumen formateador) {
        this.configuracion = propiedades.notificacion();
        this.formateador = formateador;
    }

    @Override
    public void notificar(ResumenProcesamiento resumen) {
        Path directorio = configuracion.directorioMock();
        Path archivo = directorio.resolve("notificacion-procesamiento-" + resumen.procesamientoId() + ".txt");
        String correo = """
                De: %s
                Para: %s
                Asunto: %s

                %s""".formatted(
                configuracion.remitente(),
                String.join(", ", configuracion.destinatarios()),
                ContenidoCorreo.asunto(resumen),
                formateador.formatear(resumen));
        try {
            Files.createDirectories(directorio);
            Files.writeString(archivo, correo, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new NotificacionException("No se pudo escribir la notificación mock en " + archivo, e);
        }
        log.info("Notificación (mock) generada en {}", archivo.toAbsolutePath());
    }
}
