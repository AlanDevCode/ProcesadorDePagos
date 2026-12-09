package uy.prueba.pagos.notificacion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import uy.prueba.pagos.config.ProcesadorProperties;
import uy.prueba.pagos.error.NotificacionException;
import uy.prueba.pagos.resumen.FormateadorResumen;
import uy.prueba.pagos.resumen.ResumenProcesamiento;

/**
 * Envío real por SMTP. Se activa con procesador.notificacion.tipo=smtp.
 *
 * Servidor, puerto, usuario y contraseña se configuran con las propiedades estándar spring.mail.*
 * (en application.properties están mapeadas a variables de entorno). No hay credenciales en el código.
 * Spring Boot crea el JavaMailSender solo si spring.mail.host tiene valor.
 */
@Component
@ConditionalOnProperty(name = "procesador.notificacion.tipo", havingValue = "smtp")
public class NotificadorSmtp implements NotificadorProcesamiento {

    private static final Logger log = LoggerFactory.getLogger(NotificadorSmtp.class);

    private final JavaMailSender mailSender;
    private final ProcesadorProperties.Notificacion configuracion;
    private final FormateadorResumen formateador;

    public NotificadorSmtp(JavaMailSender mailSender, ProcesadorProperties propiedades,
                           FormateadorResumen formateador) {
        this.mailSender = mailSender;
        this.configuracion = propiedades.notificacion();
        this.formateador = formateador;
    }

    @Override
    public void notificar(ResumenProcesamiento resumen) {
        SimpleMailMessage mensaje = new SimpleMailMessage();
        mensaje.setFrom(configuracion.remitente());
        mensaje.setTo(configuracion.destinatarios().toArray(String[]::new));
        mensaje.setSubject(ContenidoCorreo.asunto(resumen));
        mensaje.setText(formateador.formatear(resumen));
        try {
            mailSender.send(mensaje);
        } catch (MailException e) {
            throw new NotificacionException("No se pudo enviar el correo SMTP: " + e.getMessage(), e);
        }
        log.info("Notificación enviada por SMTP a {}", configuracion.destinatarios());
    }
}
