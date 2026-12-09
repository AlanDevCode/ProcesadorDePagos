package uy.prueba.pagos.procesamiento;

import uy.prueba.pagos.resumen.ResumenProcesamiento;

/**
 * Resultado de un procesamiento que llegó a persistirse.
 *
 * La notificación se informa aparte porque su falla no invalida el procesamiento:
 * los pagos ya están confirmados en la base.
 *
 * @param errorNotificacion mensaje del fallo de notificación; null si se envió bien.
 */
public record ResultadoProcesamiento(ResumenProcesamiento resumen, String errorNotificacion) {

    public boolean notificacionEnviada() {
        return errorNotificacion == null;
    }
}
