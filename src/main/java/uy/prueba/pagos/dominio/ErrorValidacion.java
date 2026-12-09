package uy.prueba.pagos.dominio;

import java.util.Objects;

/**
 * Un error de datos detectado en una fila del CSV (error funcional, no técnico).
 *
 * Una misma fila puede generar varios ErrorValidacion: se informan todos los detectables.
 *
 * @param numeroLinea   línea física del CSV.
 * @param campo         columna afectada; null si el error es de la fila completa (p. ej. cantidad de columnas).
 * @param valorRecibido texto tal como vino en el CSV; null si no aplica.
 * @param descripcion   mensaje legible para el operador.
 */
public record ErrorValidacion(int numeroLinea, String campo, String valorRecibido, String descripcion) {

    public ErrorValidacion {
        Objects.requireNonNull(descripcion, "descripcion");
    }
}
