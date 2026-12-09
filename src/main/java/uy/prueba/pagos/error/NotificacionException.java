package uy.prueba.pagos.error;

/**
 * Error técnico al enviar la notificación del resumen (SMTP caído, directorio no escribible, etc.).
 *
 * Se lanza siempre después de confirmada la transacción, por lo que nunca revierte pagos.
 * El servicio de procesamiento la captura y la informa en el resultado.
 */
public class NotificacionException extends RuntimeException {

    public NotificacionException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
