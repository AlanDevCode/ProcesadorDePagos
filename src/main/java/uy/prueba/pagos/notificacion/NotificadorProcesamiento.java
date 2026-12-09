package uy.prueba.pagos.notificacion;

import uy.prueba.pagos.error.NotificacionException;
import uy.prueba.pagos.resumen.ResumenProcesamiento;

/**
 * Abstracción del envío de la notificación de fin de procesamiento.
 *
 * El orquestador depende de esta interfaz, no de una implementación concreta.
 * La implementación se elige por configuración (procesador.notificacion.tipo):
 * - mock (por defecto): escribe el correo en un archivo, sin necesitar servidor SMTP.
 * - smtp: envía un correo real con JavaMailSender.
 */
public interface NotificadorProcesamiento {

    /**
     * @throws NotificacionException si la notificación no pudo enviarse.
     */
    void notificar(ResumenProcesamiento resumen);
}
