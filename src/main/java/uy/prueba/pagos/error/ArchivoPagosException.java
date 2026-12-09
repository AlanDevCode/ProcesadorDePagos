package uy.prueba.pagos.error;

/**
 * Error que impide procesar el archivo completo: no existe, está vacío, no se puede leer
 * o su encabezado no es el esperado.
 *
 * Se diferencia de un error de fila (ErrorValidacion): con un error de archivo no hay
 * filas confiables que procesar, por lo que el proceso termina sin tocar la base de datos.
 */
public class ArchivoPagosException extends RuntimeException {

    public ArchivoPagosException(String mensaje) {
        super(mensaje);
    }

    public ArchivoPagosException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
