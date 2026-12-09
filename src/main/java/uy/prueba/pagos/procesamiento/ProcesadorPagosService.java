package uy.prueba.pagos.procesamiento;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import uy.prueba.pagos.csv.LectorCsvPagos;
import uy.prueba.pagos.csv.RegistroCsv;
import uy.prueba.pagos.dominio.ErrorValidacion;
import uy.prueba.pagos.dominio.Pago;
import uy.prueba.pagos.error.ArchivoPagosException;
import uy.prueba.pagos.error.NotificacionException;
import uy.prueba.pagos.error.PersistenciaPagosException;
import uy.prueba.pagos.notificacion.NotificadorProcesamiento;
import uy.prueba.pagos.persistencia.RegistroProcesamientoService;
import uy.prueba.pagos.persistencia.RegistroProcesamientoService.LoteRegistrado;
import uy.prueba.pagos.resumen.ResumenProcesamiento;
import uy.prueba.pagos.validacion.ResultadoValidacion;
import uy.prueba.pagos.validacion.ValidadorPagos;

/**
 * Orquestador del caso de uso "procesar un archivo de pagos". Coordina; no implementa detalles.
 *
 * Flujo:
 * 1. Leer el CSV (LectorCsvPagos).                       -> error de archivo: ArchivoPagosException
 * 2. Validar cada fila y separar válidos / rechazados.   -> nunca lanza: los errores de datos se acumulan
 * 3. Persistir el lote en UNA transacción.               -> error técnico: PersistenciaPagosException (rollback)
 * 4. Armar el resumen.
 * 5. Notificar, FUERA de la transacción (ya hubo commit). -> su falla se informa, no se propaga
 *
 * Este método NO es @Transactional: si lo fuera, la notificación quedaría dentro de la transacción
 * y un correo lento o fallido mantendría abierta la conexión o podría revertir pagos ya válidos.
 */
@Service
public class ProcesadorPagosService {

    private static final Logger log = LoggerFactory.getLogger(ProcesadorPagosService.class);

    private final LectorCsvPagos lector;
    private final ValidadorPagos validador;
    private final RegistroProcesamientoService registro;
    private final NotificadorProcesamiento notificador;
    private final Clock reloj;

    public ProcesadorPagosService(LectorCsvPagos lector, ValidadorPagos validador,
                                  RegistroProcesamientoService registro, NotificadorProcesamiento notificador,
                                  Clock reloj) {
        this.lector = lector;
        this.validador = validador;
        this.registro = registro;
        this.notificador = notificador;
        this.reloj = reloj;
    }

    /**
     * @throws ArchivoPagosException      si el archivo no se puede procesar (no se tocó la base).
     * @throws PersistenciaPagosException si falló el guardado (la transacción se revirtió por completo).
     */
    public ResultadoProcesamiento procesar(Path archivo) {
        String nombreArchivo = archivo.getFileName().toString();

        // 1. Lectura
        log.info("[1/4 Lectura] Inicio de lectura del CSV {}", nombreArchivo);
        List<RegistroCsv> filas = lector.leer(archivo);
        log.info("[1/4 Lectura] Lectura finalizada: {} filas de datos leídas", filas.size());

        // 2. Validación fila por fila: una fila inválida no detiene las demás.
        log.info("[2/4 Validación] Inicio de validación de {} filas", filas.size());
        List<Pago> validos = new ArrayList<>();
        List<ErrorValidacion> errores = new ArrayList<>();
        int rechazados = 0;
        for (RegistroCsv fila : filas) {
            switch (validador.validar(fila)) {
                case ResultadoValidacion.Valido valido -> validos.add(valido.pago());
                case ResultadoValidacion.Invalido invalido -> {
                    errores.addAll(invalido.errores());
                    rechazados++;
                }
            }
        }
        log.info("[2/4 Validación] Validación finalizada: {} pagos válidos, {} rechazados ({} errores de validación)",
                validos.size(), rechazados, errores.size());

        // 3. Persistencia transaccional
        LocalDateTime fechaProcesamiento = LocalDateTime.now(reloj).truncatedTo(ChronoUnit.SECONDS);
        LoteRegistrado lote;
        log.info("[3/4 Persistencia] Inicio de persistencia en una única transacción: {} pagos y {} errores",
                validos.size(), errores.size());
        try {
            lote = registro.registrar(nombreArchivo, fechaProcesamiento, validos, errores);
        } catch (DataAccessException e) {
            log.error("[3/4 Persistencia] Transacción revertida (ROLLBACK): no se guardó ningún pago ni error de este archivo");
            throw new PersistenciaPagosException(
                    "No se pudo guardar el procesamiento de " + nombreArchivo
                            + ". Se revirtió la transacción: no se guardó ningún pago ni error. Causa: "
                            + e.getMostSpecificCause().getMessage(), e);
        }
        log.info("[3/4 Persistencia] Transacción confirmada (COMMIT): procesamiento {} con {} pagos guardados",
                lote.procesamientoId(), lote.pagosPersistidos());

        // 4. Resumen
        ResumenProcesamiento resumen = new ResumenProcesamiento(
                lote.procesamientoId(), nombreArchivo, fechaProcesamiento, filas.size(),
                validos.size(), rechazados, lote.pagosPersistidos(), sumarMontos(validos), errores);
        log.info("Resumen: procesamiento {}, {} filas leídas, {} válidas, {} rechazadas, {} persistidas",
                resumen.procesamientoId(), resumen.totalFilas(), resumen.pagosValidos(),
                resumen.pagosRechazados(), resumen.pagosPersistidos());

        // 5. Notificación (después del commit)
        return new ResultadoProcesamiento(resumen, notificar(resumen));
    }

    /** @return null si se notificó bien; el mensaje de error en caso contrario. */
    private String notificar(ResumenProcesamiento resumen) {
        log.info("[4/4 Notificación] Inicio de notificación ({})", notificador.getClass().getSimpleName());
        try {
            notificador.notificar(resumen);
            log.info("[4/4 Notificación] Notificación completada correctamente");
            return null;
        } catch (NotificacionException e) {
            log.error("[4/4 Notificación] Falló la notificación del procesamiento {}. Los pagos permanecen guardados. Causa: {}",
                    resumen.procesamientoId(), e.getMessage(), e);
            return e.getMessage();
        }
    }

    private BigDecimal sumarMontos(List<Pago> pagos) {
        return pagos.stream().map(Pago::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
