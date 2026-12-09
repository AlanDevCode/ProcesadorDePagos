-- =====================================================================================
-- Consultas para revisar los resultados del Procesador de Pagos (H2 2.4.240).
--
-- Tablas (ver src/main/resources/schema.sql):
--   procesamientos         una fila por cada ejecución del procesador
--   pagos                  pagos válidos              -> procesamiento_id FK a procesamientos.id
--   errores_procesamiento  errores de filas inválidas -> procesamiento_id FK a procesamientos.id
--
-- Todas las consultas son de solo lectura (SELECT). Para limpiar datos ver sql/operaciones.sql.
-- En DBeaver: ubicar el cursor sobre una consulta y ejecutar con Ctrl+Enter.
--
-- Las consultas 3, 4, 5 y 6 usan el ÚLTIMO procesamiento: (SELECT MAX(id) FROM procesamientos).
-- Para ver otro, reemplazar esa subconsulta por un id concreto, por ejemplo: = 1
--
-- ATENCIÓN — multiplicación de filas (ver consultas 11 y 12):
-- pagos y errores_procesamiento son tablas "hermanas": ambas dependen de procesamientos,
-- pero no están relacionadas entre sí. Si se unen las dos en el mismo JOIN, cada pago se
-- combina con cada error del mismo procesamiento (5 pagos x 5 errores = 25 filas) y los
-- COUNT y SUM salen inflados. Regla: agregar cada tabla hija por separado y recién después
-- combinar los resultados.
-- =====================================================================================


-- -------------------------------------------------------------------------------------
-- 1. Todos los procesamientos (ejecuciones registradas).
-- -------------------------------------------------------------------------------------
SELECT id, nombre_archivo, fecha_procesamiento
FROM procesamientos
ORDER BY id;


-- -------------------------------------------------------------------------------------
-- 2. Resumen de todos los procesamientos, sin duplicaciones.
--    Cada total se calcula con una subconsulta independiente sobre su propia tabla.
--    filas_rechazadas cuenta líneas distintas: una fila con varios errores cuenta una vez.
-- -------------------------------------------------------------------------------------
SELECT pr.id,
       pr.nombre_archivo,
       pr.fecha_procesamiento,
       (SELECT COUNT(*) FROM pagos p WHERE p.procesamiento_id = pr.id)                   AS pagos_persistidos,
       (SELECT COALESCE(SUM(p.monto), 0) FROM pagos p WHERE p.procesamiento_id = pr.id)  AS importe_total,
       (SELECT COUNT(DISTINCT e.numero_linea) FROM errores_procesamiento e
         WHERE e.procesamiento_id = pr.id)                                               AS filas_rechazadas,
       (SELECT COUNT(*) FROM errores_procesamiento e WHERE e.procesamiento_id = pr.id)   AS errores_registrados
FROM procesamientos pr
ORDER BY pr.id;


-- -------------------------------------------------------------------------------------
-- 3. Resumen de UN procesamiento (el último).
-- -------------------------------------------------------------------------------------
SELECT pr.id,
       pr.nombre_archivo,
       pr.fecha_procesamiento,
       (SELECT COUNT(*) FROM pagos p WHERE p.procesamiento_id = pr.id)                   AS pagos_persistidos,
       (SELECT COALESCE(SUM(p.monto), 0) FROM pagos p WHERE p.procesamiento_id = pr.id)  AS importe_total,
       (SELECT COUNT(DISTINCT e.numero_linea) FROM errores_procesamiento e
         WHERE e.procesamiento_id = pr.id)                                               AS filas_rechazadas,
       (SELECT COUNT(*) FROM errores_procesamiento e WHERE e.procesamiento_id = pr.id)   AS errores_registrados
FROM procesamientos pr
WHERE pr.id = (SELECT MAX(id) FROM procesamientos);


-- -------------------------------------------------------------------------------------
-- 4. Pagos de UN procesamiento (el último), en el orden del archivo.
-- -------------------------------------------------------------------------------------
SELECT numero_linea, documento_cliente, fecha_pago, monto, medio_pago, observaciones
FROM pagos
WHERE procesamiento_id = (SELECT MAX(id) FROM procesamientos)
ORDER BY numero_linea;


-- -------------------------------------------------------------------------------------
-- 5. Errores de UN procesamiento (el último).
--    campo = NULL: error de la fila completa (por ejemplo, cantidad de columnas incorrecta).
--    valor_recibido = NULL: el valor vino vacío.
-- -------------------------------------------------------------------------------------
SELECT numero_linea, campo, valor_recibido, descripcion
FROM errores_procesamiento
WHERE procesamiento_id = (SELECT MAX(id) FROM procesamientos)
ORDER BY numero_linea, id;


-- -------------------------------------------------------------------------------------
-- 6. Detalle línea por línea del último procesamiento: pagos y errores en una sola lista.
--    UNION ALL apila los resultados (no los combina), por eso no multiplica filas.
-- -------------------------------------------------------------------------------------
SELECT numero_linea, 'PAGO' AS resultado, CAST(monto AS VARCHAR) AS detalle
FROM pagos
WHERE procesamiento_id = (SELECT MAX(id) FROM procesamientos)
UNION ALL
SELECT numero_linea, 'RECHAZO', descripcion
FROM errores_procesamiento
WHERE procesamiento_id = (SELECT MAX(id) FROM procesamientos)
ORDER BY numero_linea;


-- -------------------------------------------------------------------------------------
-- 7. Cantidad de pagos persistidos: total y por procesamiento.
-- -------------------------------------------------------------------------------------
SELECT COUNT(*) AS pagos_persistidos_total
FROM pagos;

SELECT procesamiento_id, COUNT(*) AS pagos_persistidos
FROM pagos
GROUP BY procesamiento_id
ORDER BY procesamiento_id;


-- -------------------------------------------------------------------------------------
-- 8. Cantidad de errores registrados y de filas rechazadas: total y por procesamiento.
-- -------------------------------------------------------------------------------------
SELECT COUNT(*) AS errores_registrados_total
FROM errores_procesamiento;

SELECT procesamiento_id,
       COUNT(*)                     AS errores_registrados,
       COUNT(DISTINCT numero_linea) AS filas_rechazadas
FROM errores_procesamiento
GROUP BY procesamiento_id
ORDER BY procesamiento_id;


-- -------------------------------------------------------------------------------------
-- 9. Importe total de los pagos válidos: total y por procesamiento.
--    COALESCE devuelve 0 en lugar de NULL cuando no hay pagos.
-- -------------------------------------------------------------------------------------
SELECT COALESCE(SUM(monto), 0) AS importe_total
FROM pagos;

SELECT procesamiento_id, SUM(monto) AS importe_total
FROM pagos
GROUP BY procesamiento_id
ORDER BY procesamiento_id;


-- -------------------------------------------------------------------------------------
-- 10. JOIN correcto: procesamientos con UNA sola tabla hija a la vez.
--     Cada pago (o error) aparece una única vez, con el archivo del que proviene.
-- -------------------------------------------------------------------------------------
SELECT pr.id AS procesamiento_id, pr.nombre_archivo, p.numero_linea, p.documento_cliente, p.monto
FROM procesamientos pr
JOIN pagos p ON p.procesamiento_id = pr.id
ORDER BY pr.id, p.numero_linea;

SELECT pr.id AS procesamiento_id, pr.nombre_archivo, e.numero_linea, e.campo, e.descripcion
FROM procesamientos pr
JOIN errores_procesamiento e ON e.procesamiento_id = pr.id
ORDER BY pr.id, e.numero_linea, e.id;


-- -------------------------------------------------------------------------------------
-- 11. DEMOSTRACIÓN DEL PROBLEMA (consulta incorrecta a propósito, solo lectura).
--     Une las dos tablas hijas a la vez. Con 5 pagos y 5 errores en un procesamiento
--     devuelve 25 filas y un importe 5 veces mayor al real.
-- -------------------------------------------------------------------------------------
SELECT pr.id,
       COUNT(*)      AS filas_resultantes,
       SUM(p.monto)  AS importe_inflado
FROM procesamientos pr
JOIN pagos p                 ON p.procesamiento_id = pr.id
JOIN errores_procesamiento e ON e.procesamiento_id = pr.id
GROUP BY pr.id
ORDER BY pr.id;


-- -------------------------------------------------------------------------------------
-- 12. Alternativa correcta con JOIN: primero se agrega cada tabla hija por separado
--     (tablas derivadas) y después se unen los totales con LEFT JOIN.
--     LEFT JOIN conserva los procesamientos sin pagos o sin errores (aparecen con 0).
-- -------------------------------------------------------------------------------------
SELECT pr.id,
       pr.nombre_archivo,
       COALESCE(p.cantidad, 0) AS pagos_persistidos,
       COALESCE(p.importe, 0)  AS importe_total,
       COALESCE(e.cantidad, 0) AS errores_registrados
FROM procesamientos pr
LEFT JOIN (SELECT procesamiento_id, COUNT(*) AS cantidad, SUM(monto) AS importe
           FROM pagos
           GROUP BY procesamiento_id) p ON p.procesamiento_id = pr.id
LEFT JOIN (SELECT procesamiento_id, COUNT(*) AS cantidad
           FROM errores_procesamiento
           GROUP BY procesamiento_id) e ON e.procesamiento_id = pr.id
ORDER BY pr.id;
