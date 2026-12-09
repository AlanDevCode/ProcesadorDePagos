package uy.prueba.pagos.resumen;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import uy.prueba.pagos.dominio.ErrorValidacion;

/**
 * Datos del resultado de un procesamiento. Es lo que se muestra por consola y se envía por correo.
 *
 * @param totalFilas          filas de datos leídas (sin contar encabezado ni líneas en blanco).
 * @param pagosValidos        filas que pasaron todas las validaciones.
 * @param pagosRechazados     filas con al menos un error (no la cantidad de errores).
 * @param pagosPersistidos    filas efectivamente insertadas en PAGOS, según la base.
 * @param importeTotalValidos suma de montos de los pagos válidos.
 * @param errores             todos los errores, en orden de línea.
 */
public record ResumenProcesamiento(
        long procesamientoId,
        String nombreArchivo,
        LocalDateTime fechaProcesamiento,
        int totalFilas,
        int pagosValidos,
        int pagosRechazados,
        int pagosPersistidos,
        BigDecimal importeTotalValidos,
        List<ErrorValidacion> errores) {

    public ResumenProcesamiento {
        errores = List.copyOf(errores);
    }

    public boolean tieneRechazos() {
        return pagosRechazados > 0;
    }
}
