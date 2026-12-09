package uy.prueba.pagos.validacion;

import java.util.List;

import uy.prueba.pagos.dominio.ErrorValidacion;
import uy.prueba.pagos.dominio.Pago;

/**
 * Resultado de validar una fila: o es un Pago válido, o es una lista de errores. Nunca ambas cosas.
 *
 * Interfaz "sealed": el compilador conoce todas las variantes, así que un switch sobre ella
 * no necesita rama default y avisa si en el futuro se agrega una variante sin tratarla.
 */
public sealed interface ResultadoValidacion {

    record Valido(Pago pago) implements ResultadoValidacion {
    }

    record Invalido(List<ErrorValidacion> errores) implements ResultadoValidacion {
        public Invalido {
            if (errores.isEmpty()) {
                throw new IllegalArgumentException("Un resultado inválido debe tener al menos un error");
            }
            errores = List.copyOf(errores);
        }
    }
}
