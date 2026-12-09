package uy.prueba.pagos.notificacion;

import uy.prueba.pagos.resumen.ResumenProcesamiento;

/**
 * Texto común a todas las implementaciones de notificación (para que mock y SMTP no diverjan).
 */
final class ContenidoCorreo {

    private ContenidoCorreo() {
    }

    static String asunto(ResumenProcesamiento resumen) {
        String estado = resumen.tieneRechazos() ? "con rechazos" : "sin rechazos";
        return "Procesamiento de pagos " + resumen.nombreArchivo() + " finalizado " + estado
                + " (" + resumen.pagosValidos() + " válidos, " + resumen.pagosRechazados() + " rechazados)";
    }
}
