package uy.prueba.pagos.resumen;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import uy.prueba.pagos.dominio.ErrorValidacion;

class FormateadorResumenTest {

    private final FormateadorResumen formateador = new FormateadorResumen();

    @Test
    void incluyeTodosLosDatosDelResumenYAgrupaErroresPorLinea() {
        ResumenProcesamiento resumen = new ResumenProcesamiento(7L, "pagos.csv",
                LocalDateTime.of(2026, 12, 8, 10, 30, 0), 4, 2, 2, 2, new BigDecimal("4700.50"),
                List.of(
                        new ErrorValidacion(4, "documento_cliente", "", "El documento del cliente es obligatorio."),
                        new ErrorValidacion(4, "monto", "-1", "El monto debe ser mayor que cero."),
                        new ErrorValidacion(5, null, null, "La fila tiene 3 columnas; se esperaban 5.")));

        String texto = formateador.formatear(resumen);

        assertThat(texto)
                .containsPattern("Archivo procesado\s+: pagos.csv")
                .containsPattern("Id de procesamiento\s+: 7")
                .containsPattern("Fecha de procesamiento\s+: 2026-12-08 10:30:00")
                .containsPattern("Total de filas leídas\s+: 4")
                .containsPattern("Pagos válidos\s+: 2")
                .containsPattern("Pagos rechazados\s+: 2")
                .containsPattern("Pagos persistidos\s+: 2")
                .containsPattern("Importe total válidos\s+: 4700.50")
                .contains("Detalle de errores (3):")
                .contains("Línea 4:")
                .contains("[monto] El monto debe ser mayor que cero. Valor recibido: '-1'")
                .contains("Línea 5:")
                .contains("    - La fila tiene 3 columnas; se esperaban 5.");
        // El valor vacío no se muestra como "Valor recibido: ''"
        assertThat(texto).doesNotContain("Valor recibido: ''");
        // Los errores de una misma línea quedan agrupados bajo un único encabezado
        assertThat(texto.split("Línea 4:", -1)).hasSize(2);
    }

    @Test
    void sinErrores_loIndicaExplicitamente_yElImporteNoUsaNotacionCientifica() {
        ResumenProcesamiento resumen = new ResumenProcesamiento(1L, "ok.csv", LocalDateTime.of(2026, 1, 1, 0, 0),
                1, 1, 0, 1, new BigDecimal("1E+3"), List.of());

        assertThat(formateador.formatear(resumen))
                .contains("No se encontraron errores de validación.")
                .containsPattern("Importe total válidos\s+: 1000");
    }
}
