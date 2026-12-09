package uy.prueba.pagos.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Pago ya convertido y validado: solo se construye cuando la fila del CSV pasó todas las reglas.
 *
 * Es un record (inmutable): una vez validado, nadie puede modificarlo por accidente
 * entre la validación y la persistencia.
 *
 * @param numeroLinea   línea física del CSV de la que proviene (la línea 1 es el encabezado).
 * @param observaciones opcional: null si la columna vino vacía.
 */
public record Pago(
        int numeroLinea,
        String documentoCliente,
        LocalDate fechaPago,
        BigDecimal monto,
        String medioPago,
        String observaciones) {

    public Pago {
        Objects.requireNonNull(documentoCliente, "documentoCliente");
        Objects.requireNonNull(fechaPago, "fechaPago");
        Objects.requireNonNull(monto, "monto");
        Objects.requireNonNull(medioPago, "medioPago");
    }
}
