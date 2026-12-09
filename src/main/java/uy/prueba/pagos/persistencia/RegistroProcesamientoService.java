package uy.prueba.pagos.persistencia;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import uy.prueba.pagos.dominio.ErrorValidacion;
import uy.prueba.pagos.dominio.Pago;

/**
 * Límite transaccional del sistema: guarda un lote completo (procesamiento + pagos + errores) o nada.
 *
 * DENTRO de la transacción: INSERT del procesamiento, batch de pagos válidos, batch de errores.
 * FUERA de la transacción: lectura del CSV, validación, armado del resumen y notificación.
 *
 * Está en una clase separada del orquestador a propósito: @Transactional funciona mediante un proxy
 * de Spring, y el proxy solo intercepta llamadas que vienen desde OTRO bean. Si el orquestador
 * llamara a un método @Transactional propio (this.metodo()), la transacción no se abriría.
 */
@Service
public class RegistroProcesamientoService {

    private final ProcesamientoRepository procesamientoRepository;
    private final PagoRepository pagoRepository;
    private final ErrorProcesamientoRepository errorRepository;

    public RegistroProcesamientoService(ProcesamientoRepository procesamientoRepository,
                                        PagoRepository pagoRepository,
                                        ErrorProcesamientoRepository errorRepository) {
        this.procesamientoRepository = procesamientoRepository;
        this.pagoRepository = pagoRepository;
        this.errorRepository = errorRepository;
    }

    /**
     * Si cualquier INSERT falla (DataAccessException, que es RuntimeException), Spring hace rollback
     * de todo lo insertado en esta llamada. Si termina bien, hace commit al salir del método.
     */
    @Transactional
    public LoteRegistrado registrar(String nombreArchivo, LocalDateTime fechaProcesamiento,
                                    List<Pago> pagos, List<ErrorValidacion> errores) {
        long procesamientoId = procesamientoRepository.insertar(nombreArchivo, fechaProcesamiento);
        int pagosPersistidos = pagoRepository.insertarTodos(procesamientoId, pagos);
        errorRepository.insertarTodos(procesamientoId, errores);
        return new LoteRegistrado(procesamientoId, pagosPersistidos);
    }

    /** Lo que devuelve la base tras el commit. */
    public record LoteRegistrado(long procesamientoId, int pagosPersistidos) {
    }
}
