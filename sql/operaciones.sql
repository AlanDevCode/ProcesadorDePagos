-- =====================================================================================
-- Consultas operativas del Procesador de Pagos (base H2 en modo archivo).
--
-- Tablas reales (ver src/main/resources/schema.sql):
--   procesamientos         (id, nombre_archivo, fecha_procesamiento)
--   pagos                  (id, procesamiento_id, numero_linea, documento_cliente, fecha_pago,
--                           monto, medio_pago, observaciones)
--   errores_procesamiento  (id, procesamiento_id, numero_linea, campo, valor_recibido, descripcion)
--   pagos.procesamiento_id               -> procesamientos.id  (FK fk_pagos_procesamiento)
--   errores_procesamiento.procesamiento_id -> procesamientos.id (FK fk_errores_procesamiento)
--
-- Cómo usarlo en DBeaver: seleccionar UNA consulta y ejecutarla con Ctrl+Enter.
-- No ejecutar el archivo completo: la sección 8 (limpieza) BORRA datos.
--
-- Verificado contra H2 2.4.240 (la versión que incluye el JAR del proyecto).
-- =====================================================================================


-- -------------------------------------------------------------------------------------
-- 1. Procesamientos: una fila por cada ejecución del batch, con sus totales.
--    Los totales se calculan a partir de pagos y errores (no se guardan duplicados).
-- -------------------------------------------------------------------------------------
SELECT pr.id,
       pr.nombre_archivo,
       pr.fecha_procesamiento,
       (SELECT COUNT(*) FROM pagos p WHERE p.procesamiento_id = pr.id)                      AS pagos_guardados,
       (SELECT COALESCE(SUM(p.monto), 0) FROM pagos p WHERE p.procesamiento_id = pr.id)     AS importe_total,
       (SELECT COUNT(DISTINCT e.numero_linea) FROM errores_procesamiento e
         WHERE e.procesamiento_id = pr.id)                                                  AS filas_rechazadas,
       (SELECT COUNT(*) FROM errores_procesamiento e WHERE e.procesamiento_id = pr.id)      AS errores
FROM procesamientos pr
ORDER BY pr.id;


-- -------------------------------------------------------------------------------------
-- 2. Pagos guardados, con el archivo y la ejecución de la que provienen.
-- -------------------------------------------------------------------------------------
SELECT p.id,
       p.procesamiento_id,
       pr.nombre_archivo,
       p.numero_linea,
       p.documento_cliente,
       p.fecha_pago,
       p.monto,
       p.medio_pago,
       p.observaciones
FROM pagos p
JOIN procesamientos pr ON pr.id = p.procesamiento_id
ORDER BY p.procesamiento_id, p.numero_linea;


-- -------------------------------------------------------------------------------------
-- 3. Errores de validación (filas rechazadas). Una fila puede tener varios errores.
--    campo = NULL indica un error de la fila completa (por ejemplo, cantidad de columnas).
-- -------------------------------------------------------------------------------------
SELECT e.id,
       e.procesamiento_id,
       pr.nombre_archivo,
       e.numero_linea,
       e.campo,
       e.valor_recibido,
       e.descripcion
FROM errores_procesamiento e
JOIN procesamientos pr ON pr.id = e.procesamiento_id
ORDER BY e.procesamiento_id, e.numero_linea, e.id;


-- -------------------------------------------------------------------------------------
-- 4. Cantidad de registros de cada tabla.
-- -------------------------------------------------------------------------------------
SELECT 'procesamientos' AS tabla, COUNT(*) AS registros FROM procesamientos
UNION ALL
SELECT 'pagos', COUNT(*) FROM pagos
UNION ALL
SELECT 'errores_procesamiento', COUNT(*) FROM errores_procesamiento;


-- -------------------------------------------------------------------------------------
-- 5. Pagos de UN procesamiento.
--    Por defecto toma el último procesamiento (MAX(id)).
--    Para ver otro, reemplazar la subconsulta por el id, por ejemplo: = 3
-- -------------------------------------------------------------------------------------
SELECT p.numero_linea,
       p.documento_cliente,
       p.fecha_pago,
       p.monto,
       p.medio_pago,
       p.observaciones
FROM pagos p
WHERE p.procesamiento_id = (SELECT MAX(id) FROM procesamientos)
ORDER BY p.numero_linea;


-- -------------------------------------------------------------------------------------
-- 6. Errores de UN procesamiento (mismo criterio que la consulta 5).
-- -------------------------------------------------------------------------------------
SELECT e.numero_linea,
       e.campo,
       e.valor_recibido,
       e.descripcion
FROM errores_procesamiento e
WHERE e.procesamiento_id = (SELECT MAX(id) FROM procesamientos)
ORDER BY e.numero_linea, e.id;


-- -------------------------------------------------------------------------------------
-- 7. Detección de reprocesamientos (el sistema NO tiene idempotencia).
--    7a. Archivos procesados más de una vez.
-- -------------------------------------------------------------------------------------
SELECT nombre_archivo,
       COUNT(*)                 AS veces_procesado,
       MIN(fecha_procesamiento) AS primera_vez,
       MAX(fecha_procesamiento) AS ultima_vez
FROM procesamientos
GROUP BY nombre_archivo
HAVING COUNT(*) > 1
ORDER BY veces_procesado DESC;

--    7b. Pagos con el mismo contenido cargados en más de un procesamiento
--        (posibles duplicados por haber reprocesado el mismo archivo).
SELECT documento_cliente,
       fecha_pago,
       monto,
       medio_pago,
       COUNT(*)                                           AS repeticiones,
       LISTAGG(CAST(procesamiento_id AS VARCHAR), ', ')
           WITHIN GROUP (ORDER BY procesamiento_id)       AS procesamientos
FROM pagos
GROUP BY documento_cliente, fecha_pago, monto, medio_pago
HAVING COUNT(*) > 1
ORDER BY documento_cliente, fecha_pago;


-- =====================================================================================
-- 8. LIMPIEZA TOTAL — ATENCIÓN: ELIMINA TODOS LOS DATOS DE LAS TRES TABLAS.
--    No se puede deshacer después del COMMIT. Las tablas y su estructura se conservan.
--
--    - El orden respeta las claves foráneas: primero las tablas hijas (pagos,
--      errores_procesamiento) y al final la tabla padre (procesamientos).
--    - Las tres sentencias van en UNA transacción: o se borra todo o no se borra nada.
--    - Ejecutar las 5 sentencias juntas (seleccionarlas y Alt+X en DBeaver).
--    - Los archivos de output\notificaciones NO se borran con esto (ver GUIA_EJECUCION.md).
-- =====================================================================================
SET AUTOCOMMIT FALSE;
DELETE FROM errores_procesamiento;
DELETE FROM pagos;
DELETE FROM procesamientos;
COMMIT;
SET AUTOCOMMIT TRUE;


-- -------------------------------------------------------------------------------------
-- 8b. OPCIONAL: reiniciar los identificadores para que el próximo procesamiento sea el 1.
--     Sintaxis verificada en H2 2.4.240. Ejecutar solo DESPUÉS de la limpieza (tablas vacías).
--     Efecto secundario: el mock escribe output\notificaciones\notificacion-procesamiento-<id>.txt,
--     así que con ids reiniciados se SOBRESCRIBEN las notificaciones viejas con el mismo número.
--     Está comentado a propósito: quitar los "--" para usarlo.
-- -------------------------------------------------------------------------------------
-- ALTER TABLE errores_procesamiento ALTER COLUMN id RESTART WITH 1;
-- ALTER TABLE pagos ALTER COLUMN id RESTART WITH 1;
-- ALTER TABLE procesamientos ALTER COLUMN id RESTART WITH 1;
