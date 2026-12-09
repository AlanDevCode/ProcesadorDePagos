package uy.prueba.pagos.error;

/**
 * Error técnico al guardar el lote en la base de datos (conexión, restricción violada, disco, etc.).
 *
 * Cuando se lanza, la transacción ya fue revertida: no quedó ningún pago ni error de ese lote.
 * Envuelve la DataAccessException de Spring para que la capa de consola no dependa de Spring JDBC.
 */
public class PersistenciaPagosException extends RuntimeException {

    public PersistenciaPagosException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
