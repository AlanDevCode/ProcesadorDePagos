package uy.prueba.pagos;

/**
 * Códigos de salida del proceso. Permiten que un scheduler o script (cron, Control-M, un .bat)
 * decida qué hacer sin tener que leer el log.
 *
 * Criterio: 0 = todo bien; 5 = terminó bien pero con rechazos de datos;
 * 2, 3, 4 y 6 = problemas técnicos o de uso. El 1 queda reservado para errores no controlados:
 * es el código que devuelve la JVM cuando una excepción inesperada aborta el programa.
 */
public enum CodigoSalida {

    /** Archivo procesado, todas las filas válidas, guardadas y notificadas. */
    OK(0),
    /** Uso incorrecto: falta el parámetro --archivo o vino vacío. */
    PARAMETROS_INVALIDOS(2),
    /** El archivo no existe, no se puede leer, está vacío o su encabezado es incorrecto. Nada se guardó. */
    ERROR_ARCHIVO(3),
    /** Falló la base de datos; la transacción se revirtió y no se guardó nada del lote. */
    ERROR_PERSISTENCIA(4),
    /** Procesado y guardado, pero hubo filas rechazadas por errores de datos. */
    OK_CON_RECHAZOS(5),
    /** Procesado y guardado, pero la notificación falló. Tiene prioridad sobre OK_CON_RECHAZOS. */
    ERROR_NOTIFICACION(6);

    private final int valor;

    CodigoSalida(int valor) {
        this.valor = valor;
    }

    public int valor() {
        return valor;
    }
}
