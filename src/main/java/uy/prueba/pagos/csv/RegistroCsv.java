package uy.prueba.pagos.csv;

/**
 * Una fila del CSV tal como vino: todos los valores son texto, sin convertir ni validar.
 *
 * Separar este "registro crudo" del Pago validado permite que el lector no sepa nada de reglas
 * de negocio y que el validador pueda informar exactamente el valor recibido.
 *
 * @param numeroLinea      línea física del archivo (1 = encabezado, 2 = primer dato).
 * @param cantidadColumnas columnas que tenía la fila; si difiere de la esperada, la fila se rechaza.
 *                         Los campos ausentes llegan como null.
 */
public record RegistroCsv(
        int numeroLinea,
        int cantidadColumnas,
        String documentoCliente,
        String fechaPago,
        String monto,
        String medioPago,
        String observaciones) {
}
