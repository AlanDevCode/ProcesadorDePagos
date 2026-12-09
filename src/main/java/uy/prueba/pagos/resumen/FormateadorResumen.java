package uy.prueba.pagos.resumen;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import uy.prueba.pagos.dominio.ErrorValidacion;

/**
 * Convierte un ResumenProcesamiento en texto legible. Lo usan la consola y las notificaciones,
 * así ambos muestran exactamente el mismo contenido.
 */
@Component
public class FormateadorResumen {

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String SEPARADOR = "=".repeat(60);

    public String formatear(ResumenProcesamiento resumen) {
        StringBuilder texto = new StringBuilder();
        texto.append(SEPARADOR).append('\n')
             .append("RESUMEN DEL PROCESAMIENTO DE PAGOS\n")
             .append(SEPARADOR).append('\n')
             .append(linea("Archivo procesado", resumen.nombreArchivo()))
             .append(linea("Id de procesamiento", String.valueOf(resumen.procesamientoId())))
             .append(linea("Fecha de procesamiento", resumen.fechaProcesamiento().format(FECHA_HORA)))
             .append(linea("Total de filas leídas", String.valueOf(resumen.totalFilas())))
             .append(linea("Pagos válidos", String.valueOf(resumen.pagosValidos())))
             .append(linea("Pagos rechazados", String.valueOf(resumen.pagosRechazados())))
             .append(linea("Pagos persistidos", String.valueOf(resumen.pagosPersistidos())))
             // toPlainString: evita notación científica (1E+3) en importes.
             .append(linea("Importe total válidos", resumen.importeTotalValidos().toPlainString()));

        if (resumen.errores().isEmpty()) {
            texto.append("\nNo se encontraron errores de validación.\n");
        } else {
            texto.append("\nDetalle de errores (").append(resumen.errores().size()).append("):\n");
            erroresPorLinea(resumen.errores()).forEach((numeroLinea, errores) -> {
                texto.append("  Línea ").append(numeroLinea).append(":\n");
                errores.forEach(error -> texto.append("    - ").append(describir(error)).append('\n'));
            });
        }
        texto.append(SEPARADOR).append('\n');
        return texto.toString();
    }

    private String linea(String etiqueta, String valor) {
        return String.format("%-24s: %s%n", etiqueta, valor);
    }

    private Map<Integer, List<ErrorValidacion>> erroresPorLinea(List<ErrorValidacion> errores) {
        return errores.stream().collect(Collectors.groupingBy(
                ErrorValidacion::numeroLinea, LinkedHashMap::new, Collectors.toList()));
    }

    private String describir(ErrorValidacion error) {
        StringBuilder detalle = new StringBuilder();
        if (error.campo() != null) {
            detalle.append('[').append(error.campo()).append("] ");
        }
        detalle.append(error.descripcion());
        if (error.valorRecibido() != null && !error.valorRecibido().isBlank()) {
            detalle.append(" Valor recibido: '").append(error.valorRecibido()).append("'");
        }
        return detalle.toString();
    }
}
