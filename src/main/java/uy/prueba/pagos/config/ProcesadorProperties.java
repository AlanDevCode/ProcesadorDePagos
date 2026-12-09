package uy.prueba.pagos.config;

import java.nio.file.Path;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración propia de la aplicación (prefijo "procesador" en application.properties).
 *
 * Centraliza los supuestos que podrían cambiar sin tocar código, en particular el formato de fecha.
 * Cualquier valor puede sobreescribirse al ejecutar, por ejemplo:
 * java -jar app.jar --archivo=x.csv --procesador.formato-fecha=d/M/uuuu
 *
 * @param formatoFecha patrón de DateTimeFormatter para fecha_pago. Se usa "uuuu" (año proleptico)
 *                     y no "yyyy" (año de la era) porque el parseo es STRICT: con "yyyy" en modo
 *                     estricto Java exige también la era (AD/BC) y rechazaría todas las fechas.
 */
@ConfigurationProperties(prefix = "procesador")
public record ProcesadorProperties(
        @DefaultValue("M/d/uuuu") String formatoFecha,
        @DefaultValue Notificacion notificacion) {

    /**
     * @param tipo          "mock" (por defecto) o "smtp".
     * @param destinatarios direcciones que reciben el resumen.
     * @param remitente     dirección "From" del correo.
     * @param directorioMock carpeta donde la implementación mock deja cada correo como archivo .txt.
     */
    public record Notificacion(
            @DefaultValue("mock") String tipo,
            @DefaultValue("operaciones@example.com") List<String> destinatarios,
            @DefaultValue("procesador-pagos@example.com") String remitente,
            @DefaultValue("output/notificaciones") Path directorioMock) {
    }
}
