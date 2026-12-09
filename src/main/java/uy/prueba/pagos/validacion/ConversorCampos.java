package uy.prueba.pagos.validacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import uy.prueba.pagos.config.ProcesadorProperties;

/**
 * Convierte texto del CSV a tipos Java. Solo responde "¿se puede interpretar?"; no aplica reglas
 * de negocio (por ejemplo, un monto -500 se convierte bien; que sea inválido lo decide el validador).
 *
 * Devuelve Optional vacío cuando el texto no es interpretable, en lugar de lanzar excepciones:
 * un dato mal escrito es un caso esperado del negocio, no una situación excepcional.
 */
@Component
public class ConversorCampos {

    /**
     * Número decimal simple con punto como separador: "1500", "1500.5", "-500".
     * Se rechazan a propósito formatos que BigDecimal aceptaría ("1E3", "+5") o ambiguos ("1,500").
     */
    private static final Pattern NUMERO_DECIMAL = Pattern.compile("-?\\d+(\\.\\d+)?");

    private final DateTimeFormatter formatoFecha;
    private final String patronFecha;

    @Autowired
    public ConversorCampos(ProcesadorProperties propiedades) {
        this(propiedades.formatoFecha());
    }

    /** Constructor directo, útil en pruebas unitarias sin Spring. */
    public ConversorCampos(String patronFecha) {
        this.patronFecha = patronFecha;
        // STRICT: no "corrige" fechas imposibles. Con el resolver por defecto (SMART),
        // 2/30/2026 se convertiría silenciosamente en 2/28/2026.
        this.formatoFecha = DateTimeFormatter.ofPattern(patronFecha).withResolverStyle(ResolverStyle.STRICT);
    }

    public Optional<LocalDate> aFecha(String texto) {
        try {
            return Optional.of(LocalDate.parse(texto.trim(), formatoFecha));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    public Optional<BigDecimal> aMonto(String texto) {
        String limpio = texto.trim();
        if (!NUMERO_DECIMAL.matcher(limpio).matches()) {
            return Optional.empty();
        }
        // Se construye desde String: new BigDecimal(double) arrastraría errores de representación binaria.
        return Optional.of(new BigDecimal(limpio));
    }

    public String patronFecha() {
        return patronFecha;
    }
}
