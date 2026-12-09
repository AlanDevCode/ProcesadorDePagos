package uy.prueba.pagos.validacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import uy.prueba.pagos.csv.LectorCsvPagos;
import uy.prueba.pagos.csv.RegistroCsv;
import uy.prueba.pagos.dominio.ErrorValidacion;
import uy.prueba.pagos.dominio.Pago;

/**
 * Único lugar donde viven las reglas de validación de una fila de pago.
 *
 * Valida TODOS los campos antes de decidir, acumulando errores, para que el operador vea
 * de una sola vez todo lo que hay que corregir en la fila.
 *
 * Reglas:
 * - documento_cliente: obligatorio, máximo 20 caracteres.
 * - fecha_pago: obligatoria y válida según el formato configurado (por defecto M/d/uuuu).
 * - monto: obligatorio, numérico, mayor que cero, máximo 2 decimales y 13 dígitos enteros.
 * - medio_pago: obligatorio, máximo 30 caracteres.
 * - observaciones: opcional, máximo 255 caracteres.
 * Los máximos coinciden con las columnas de la tabla PAGOS: un dato que no entra se rechaza
 * como error de datos, en lugar de provocar un error de base de datos que revierta todo el lote.
 */
@Component
public class ValidadorPagos {

    static final int MAX_DOCUMENTO = 20;
    static final int MAX_MEDIO_PAGO = 30;
    static final int MAX_OBSERVACIONES = 255;
    static final int MAX_DECIMALES = 2;
    static final int MAX_DIGITOS_ENTEROS = 13; // DECIMAL(15,2)

    private final ConversorCampos conversor;

    public ValidadorPagos(ConversorCampos conversor) {
        this.conversor = conversor;
    }

    public ResultadoValidacion validar(RegistroCsv fila) {
        int linea = fila.numeroLinea();

        // Si la fila no tiene la cantidad de columnas correcta, los valores pueden estar corridos:
        // validar campo por campo produciría mensajes engañosos. Se informa un único error de estructura.
        int esperadas = LectorCsvPagos.COLUMNAS_ESPERADAS.size();
        if (fila.cantidadColumnas() != esperadas) {
            return new ResultadoValidacion.Invalido(List.of(new ErrorValidacion(linea, null, null,
                    "La fila tiene " + fila.cantidadColumnas() + " columnas; se esperaban " + esperadas + ".")));
        }

        List<ErrorValidacion> errores = new ArrayList<>();
        String documento = validarTextoObligatorio(linea, LectorCsvPagos.COL_DOCUMENTO, fila.documentoCliente(),
                MAX_DOCUMENTO, "El documento del cliente es obligatorio.", errores);
        LocalDate fecha = validarFecha(linea, fila.fechaPago(), errores);
        BigDecimal monto = validarMonto(linea, fila.monto(), errores);
        String medioPago = validarTextoObligatorio(linea, LectorCsvPagos.COL_MEDIO_PAGO, fila.medioPago(),
                MAX_MEDIO_PAGO, "El medio de pago es obligatorio.", errores);
        String observaciones = validarObservaciones(linea, fila.observaciones(), errores);

        if (!errores.isEmpty()) {
            return new ResultadoValidacion.Invalido(errores);
        }
        return new ResultadoValidacion.Valido(new Pago(linea, documento, fecha, monto, medioPago, observaciones));
    }

    private String validarTextoObligatorio(int linea, String campo, String valor, int maximo,
                                           String mensajeFaltante, List<ErrorValidacion> errores) {
        if (estaVacio(valor)) {
            errores.add(new ErrorValidacion(linea, campo, valor, mensajeFaltante));
            return null;
        }
        String limpio = valor.trim();
        if (limpio.length() > maximo) {
            errores.add(new ErrorValidacion(linea, campo, valor,
                    "El campo " + campo + " supera el máximo de " + maximo + " caracteres."));
            return null;
        }
        return limpio;
    }

    private LocalDate validarFecha(int linea, String valor, List<ErrorValidacion> errores) {
        String campo = LectorCsvPagos.COL_FECHA;
        if (estaVacio(valor)) {
            errores.add(new ErrorValidacion(linea, campo, valor, "La fecha de pago es obligatoria."));
            return null;
        }
        Optional<LocalDate> fecha = conversor.aFecha(valor);
        if (fecha.isEmpty()) {
            errores.add(new ErrorValidacion(linea, campo, valor,
                    "Fecha inválida. Formato esperado: " + conversor.patronFecha() + " (mes/día/año)."));
            return null;
        }
        return fecha.get();
    }

    private BigDecimal validarMonto(int linea, String valor, List<ErrorValidacion> errores) {
        String campo = LectorCsvPagos.COL_MONTO;
        if (estaVacio(valor)) {
            errores.add(new ErrorValidacion(linea, campo, valor, "El monto es obligatorio."));
            return null;
        }
        Optional<BigDecimal> convertido = conversor.aMonto(valor);
        if (convertido.isEmpty()) {
            errores.add(new ErrorValidacion(linea, campo, valor,
                    "El monto no es numérico. Use solo dígitos y punto decimal (ej. 1500.50)."));
            return null;
        }
        BigDecimal monto = convertido.get();
        // compareTo y no equals: para BigDecimal, equals compara también la escala (0 vs 0.00).
        if (monto.compareTo(BigDecimal.ZERO) <= 0) {
            errores.add(new ErrorValidacion(linea, campo, valor, "El monto debe ser mayor que cero."));
            return null;
        }
        if (monto.scale() > MAX_DECIMALES) {
            // No se redondea en silencio: en un sistema financiero redondear es una decisión de negocio.
            errores.add(new ErrorValidacion(linea, campo, valor,
                    "El monto admite como máximo " + MAX_DECIMALES + " decimales."));
            return null;
        }
        if (monto.precision() - monto.scale() > MAX_DIGITOS_ENTEROS) {
            errores.add(new ErrorValidacion(linea, campo, valor,
                    "El monto supera el máximo permitido (" + MAX_DIGITOS_ENTEROS + " dígitos enteros)."));
            return null;
        }
        return monto;
    }

    private String validarObservaciones(int linea, String valor, List<ErrorValidacion> errores) {
        if (estaVacio(valor)) {
            return null;
        }
        String limpio = valor.trim();
        if (limpio.length() > MAX_OBSERVACIONES) {
            errores.add(new ErrorValidacion(linea, LectorCsvPagos.COL_OBSERVACIONES, valor,
                    "Las observaciones superan el máximo de " + MAX_OBSERVACIONES + " caracteres."));
            return null;
        }
        return limpio;
    }

    private boolean estaVacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
