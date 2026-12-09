package uy.prueba.pagos.notificacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import uy.prueba.pagos.config.ProcesadorProperties;
import uy.prueba.pagos.error.NotificacionException;
import uy.prueba.pagos.resumen.FormateadorResumen;
import uy.prueba.pagos.resumen.ResumenProcesamiento;

class NotificadorMockTest {

    @TempDir
    Path tmp;

    private final ResumenProcesamiento resumen = new ResumenProcesamiento(42L, "pagos.csv",
            LocalDateTime.of(2026, 12, 8, 9, 0), 10, 5, 5, 5, new BigDecimal("13450"), List.of());

    @Test
    void escribeElCorreoEnUnArchivoPorProcesamiento() throws IOException {
        Path directorio = tmp.resolve("notificaciones");

        notificador(directorio).notificar(resumen);

        Path archivo = directorio.resolve("notificacion-procesamiento-42.txt");
        assertThat(archivo).exists();
        String contenido = Files.readString(archivo, StandardCharsets.UTF_8);
        assertThat(contenido)
                .contains("Para: ops@test.com")
                .contains("Asunto: Procesamiento de pagos pagos.csv finalizado con rechazos (5 válidos, 5 rechazados)")
                .containsPattern("Importe total válidos\s+: 13450");
    }

    @Test
    void siNoPuedeEscribir_lanzaNotificacionException() throws IOException {
        // Un ARCHIVO en el lugar donde debería crear el directorio provoca un IOException real.
        Path bloqueo = Files.writeString(tmp.resolve("no-es-directorio"), "x");

        assertThatThrownBy(() -> notificador(bloqueo).notificar(resumen))
                .isInstanceOf(NotificacionException.class)
                .hasMessageContaining("No se pudo escribir la notificación");
    }

    private NotificadorMock notificador(Path directorio) {
        ProcesadorProperties propiedades = new ProcesadorProperties("M/d/uuuu",
                new ProcesadorProperties.Notificacion("mock", List.of("ops@test.com"), "app@test.com", directorio));
        return new NotificadorMock(propiedades, new FormateadorResumen());
    }
}
