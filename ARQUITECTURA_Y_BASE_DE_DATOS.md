# Arquitectura y base de datos — Procesador de Pagos

Documento técnico del sistema. Todo lo descrito corresponde al código del proyecto. Las mejoras que no están implementadas se indican como tales en la sección 6.

---

## 1. Tipo de aplicación

Es una **aplicación batch de consola** hecha con Spring Boot, **sin módulo web**. Recibe la ruta de un CSV en el parámetro `--archivo`, procesa el archivo completo y termina con un **código de salida** que resume el resultado. No expone endpoints ni requiere usuarios ni autenticación.

Se eligió este modelo porque el problema es procesar un lote y terminar. Un proceso de consola con código de salida se integra con cualquier planificador de tareas sin necesidad de un servidor en ejecución permanente.

---

## 2. Arquitectura

### 2.1 Componentes y responsabilidades

Todo el código está en `src/main/java/uy/prueba/pagos/`.

| Paquete | Componente | Responsabilidad |
|---|---|---|
| (raíz) | `ProcesadorPagosApplication` | `main`: arranca Spring y termina con `System.exit(SpringApplication.exit(contexto))` |
| (raíz) | `ProcesamientoRunner` | Punto de entrada (`ApplicationRunner`). Lee `--archivo`, invoca el procesamiento, imprime el resumen y traduce el resultado o la excepción a un código de salida (`ExitCodeGenerator`) |
| (raíz) | `CodigoSalida` | Enum con los códigos: 0 `OK`, 2 `PARAMETROS_INVALIDOS`, 3 `ERROR_ARCHIVO`, 4 `ERROR_PERSISTENCIA`, 5 `OK_CON_RECHAZOS`, 6 `ERROR_NOTIFICACION` |
| `config` | `AplicacionConfig` | Declara el bean `Clock` (reloj inyectable) y habilita `ProcesadorProperties` |
| `config` | `ProcesadorProperties` | Configuración tipada con prefijo `procesador`: formato de fecha y notificación (tipo, destinatarios, remitente, directorio del mock) |
| `csv` | `LectorCsvPagos` | Lee el archivo, verifica que se pueda acceder a él, descarta el BOM y valida el encabezado. Devuelve las filas como texto. No aplica reglas de negocio |
| `csv` | `RegistroCsv` | Fila "cruda": todos los valores como `String`, con número de línea y cantidad de columnas |
| `validacion` | `ConversorCampos` | Convierte texto a `LocalDate` (modo STRICT) y a `BigDecimal`. Devuelve `Optional` vacío si el texto no se puede interpretar |
| `validacion` | `ValidadorPagos` | Aplica las reglas de negocio a cada fila y **acumula todos los errores** |
| `validacion` | `ResultadoValidacion` | Interfaz *sealed*: `Valido(Pago)` o `Invalido(List<ErrorValidacion>)` |
| `dominio` | `Pago`, `ErrorValidacion` | Records inmutables: un pago validado y un error de una fila |
| `procesamiento` | `ProcesadorPagosService` | **Orquestador** del caso de uso: lee, valida, persiste, arma el resumen y notifica. **No es transaccional** |
| `procesamiento` | `ResultadoProcesamiento` | Resumen más el error de notificación (o `null`) |
| `persistencia` | `RegistroProcesamientoService` | **Límite transaccional** (`@Transactional`): guarda el procesamiento, los pagos y los errores, o nada |
| `persistencia` | `ProcesamientoRepository`, `PagoRepository`, `ErrorProcesamientoRepository` | Acceso a cada tabla con `JdbcTemplate` y SQL parametrizado |
| `resumen` | `ResumenProcesamiento`, `FormateadorResumen` | Datos del resultado y su versión en texto, compartida por la consola y la notificación |
| `notificacion` | `NotificadorProcesamiento` | Interfaz de notificación |
| `notificacion` | `NotificadorMock` | Implementación por defecto: escribe `output/notificaciones/notificacion-procesamiento-<id>.txt` |
| `notificacion` | `NotificadorSmtp` | Envío real con `JavaMailSender`. Solo se activa con `procesador.notificacion.tipo=smtp` |
| `error` | `ArchivoPagosException`, `PersistenciaPagosException`, `NotificacionException` | Una excepción propia por cada tipo de falla técnica |

### 2.2 Relación entre clases

```mermaid
flowchart TD
    A[ProcesadorPagosApplication<br/>main] --> B[ProcesamientoRunner<br/>ApplicationRunner + ExitCodeGenerator]
    B --> C[ProcesadorPagosService<br/>orquestador]
    B --> F[FormateadorResumen]
    C --> L[LectorCsvPagos]
    C --> V[ValidadorPagos]
    V --> K[ConversorCampos]
    C --> R["RegistroProcesamientoService<br/>@Transactional"]
    R --> R1[ProcesamientoRepository]
    R --> R2[PagoRepository]
    R --> R3[ErrorProcesamientoRepository]
    R1 & R2 & R3 --> J[JdbcTemplate] --> DB[(H2<br/>data/db/pagos.mv.db)]
    C --> N[[NotificadorProcesamiento]]
    N -.mock por defecto.-> NM[NotificadorMock]
    N -.tipo=smtp.-> NS[NotificadorSmtp]
    NM --> F
```

### 2.3 Inyección de dependencias

- **Spring crea y conecta los componentes.** Están anotados con `@Component`, `@Service` o `@Repository`, más el bean `Clock` de `AplicacionConfig`.
- **Inyección por constructor.** Por ejemplo, `ProcesadorPagosService` recibe `LectorCsvPagos`, `ValidadorPagos`, `RegistroProcesamientoService`, `NotificadorProcesamiento` y `Clock`. Esto permite construir cada clase con `new` en los tests, pasando dobles de prueba.
- **Dependencia de la interfaz, no de la implementación.** El orquestador conoce `NotificadorProcesamiento`. Spring inyecta `NotificadorMock` o `NotificadorSmtp` según la propiedad `procesador.notificacion.tipo`, mediante `@ConditionalOnProperty`.
- **Runner desactivable.** `ProcesamientoRunner` también es condicional: con `procesador.ejecutar-al-iniciar=false`, que usan los tests, no se crea.

### 2.4 Flujo de ejecución

1. **Arranque.**
   - Spring Boot lee `application.properties`.
   - Crea el `DataSource` (pool HikariCP) con la URL de H2.
   - Ejecuta `schema.sql` (`spring.sql.init.mode=always`; usa `CREATE TABLE IF NOT EXISTS`, así que no borra datos).
   - Registra los beans.
   - **Falla posible:** si la base no se puede abrir, el proceso termina con código **1**.
2. **Parámetros.**
   - `ProcesamientoRunner.run` obtiene `--archivo`.
   - **Falla posible:** si falta o viene vacío, código **2**.
3. **Lectura.**
   - `LectorCsvPagos.leer` verifica que el archivo exista, sea un archivo regular y se pueda leer.
   - Lo lee como UTF-8, descarta el BOM y lo parsea con Commons CSV.
   - Valida que el encabezado sea exactamente `documento_cliente,fecha_pago,monto,medio_pago,observaciones`.
   - Convierte cada fila de datos en un `RegistroCsv`, conservando el número de línea física. Las líneas en blanco se ignoran sin alterar la numeración.
   - **Falla posible:** si el archivo no se puede procesar, se lanza `ArchivoPagosException`, termina con código **3** y la base no se toca.
4. **Validación.**
   - `ValidadorPagos.validar` se aplica a cada fila.
   - Las válidas se convierten en `Pago` y las inválidas aportan sus `ErrorValidacion`.
   - Una fila inválida **no detiene** el procesamiento.
5. **Persistencia.**
   - `RegistroProcesamientoService.registrar` guarda en **una transacción**: el procesamiento, los pagos (batch) y los errores (batch).
   - **Falla posible:** cualquier `DataAccessException` provoca **rollback** de todo; se convierte en `PersistenciaPagosException` y termina con código **4**.
6. **Resumen.**
   - Con los datos confirmados se arma `ResumenProcesamiento`: totales, importe (suma `BigDecimal`) y errores.
7. **Notificación.**
   - `NotificadorProcesamiento.notificar`, **fuera de la transacción**.
   - **Falla posible:** si falla, se informa en el resultado, no se revierte nada y termina con código **6**.
8. **Salida.**
   - El runner imprime el resumen y determina el código: **6** si falló la notificación; si no, **5** si hubo rechazos; si no, **0**.

### 2.5 Lectura del CSV

Se usa `CSVFormat.DEFAULT` con:

- **`setIgnoreEmptyLines(false)`:** para que el número de registro coincida con la línea física del archivo.
- **`setIgnoreSurroundingSpaces(true)`:** `" 1500 "` se lee como `"1500"`.

El encabezado **no** se mapea con `setHeader()`: se lee como primera fila y se compara manualmente, para dar un mensaje claro ("Se esperaba… | Se recibió…"). Una fila con menos columnas entrega `null` en los campos faltantes. El lector no la rechaza: eso lo decide el validador.

### 2.6 Validaciones (`ValidadorPagos`)

| Campo | Regla |
|---|---|
| Estructura | Si la fila no tiene exactamente 5 columnas, se registra **un único error** de fila (campo `NULL`) y no se validan los campos, porque podrían estar corridos |
| `documento_cliente` | Obligatorio; máximo 20 caracteres |
| `fecha_pago` | Obligatoria; válida según `procesador.formato-fecha` (por defecto `M/d/uuuu`, mes/día/año) en modo STRICT, que no "corrige" fechas imposibles como 2/30 |
| `monto` | Obligatorio; numérico con punto decimal (expresión regular `-?\d+(\.\d+)?`, que rechaza `1E3`, `+5`, `1,500`); mayor que 0 (con `compareTo`); máximo 2 decimales, sin redondeo; máximo 13 dígitos enteros |
| `medio_pago` | Obligatorio; máximo 30 caracteres; sin lista cerrada de valores (supuesto) |
| `observaciones` | Opcional; máximo 255 caracteres |

- **Errores acumulados:** se validan todos los campos y se acumulan todos los errores de la fila, para que el operador vea en una sola pasada todo lo que debe corregir.
- **Longitudes alineadas con la base:** los máximos coinciden con el tamaño de las columnas. Así, un dato demasiado largo se rechaza como error de fila y no provoca un error de base que revertiría todo el lote.

### 2.7 Persistencia

- **Tres repositorios, uno por tabla,** con `JdbcTemplate` y SQL parametrizado (`?`), lo que evita la inyección SQL.
- **`ProcesamientoRepository.insertar`** recupera el `id` generado por la base con `GeneratedKeyHolder`. Ese id es la clave foránea de los pagos y errores.
- **`PagoRepository.insertarTodos` y `ErrorProcesamientoRepository.insertarTodos`** usan `batchUpdate`, que manda todos los INSERT juntos.
- **Recorte de `valor_recibido`:** se recorta a 255 caracteres, y un valor vacío se guarda como `NULL`.

### 2.8 Transacciones

- **Límite transaccional:** `RegistroProcesamientoService.registrar` tiene `@Transactional`. Spring lo envuelve en un **proxy** que hace lo siguiente:
  1. Abre la transacción (conexión con auto-commit desactivado, asociada al hilo).
  2. Ejecuta los tres INSERT con esa misma conexión.
  3. Al terminar, hace **COMMIT**; si sale una `RuntimeException`, como `DataAccessException`, hace **ROLLBACK**.
- **Atomicidad por archivo:** si falla un INSERT posterior, también se deshacen los ya ejecutados. Nunca queda un procesamiento a medias.
- **Clase separada del orquestador:** el proxy solo intercepta llamadas desde otro bean. Una llamada interna (`this.metodo()`) no abriría la transacción. Además, así la notificación queda **fuera** de la transacción.
- **Validación antes de la transacción:** se valida en memoria antes de abrirla, así la conexión permanece abierta solo para escribir.

### 2.9 Notificaciones

- **Interfaz** `NotificadorProcesamiento`, con dos implementaciones:
  - **`NotificadorMock`** (por defecto): escribe remitente, destinatarios, asunto y el resumen en `output/notificaciones/notificacion-procesamiento-<id>.txt`. Crea la carpeta si no existe. **No envía correos.**
  - **`NotificadorSmtp`:** envío real con `JavaMailSender`, configurable por variables de entorno (`SMTP_HOST`, `SMTP_PORT`, `SMTP_USUARIO`, `SMTP_PASSWORD`). No tiene tests y no fue probado contra un servidor real.
- **Momento de la notificación:** se notifica **después del commit**. Un fallo de notificación no revierte datos válidos.
- **Fallos sin notificación:** los errores de archivo (código 3) y de base (código 4) **no se notifican**; quedan en el log y en el código de salida.

---

## 3. Tecnologías y su función en el proyecto

| Tecnología | Por qué se usa aquí |
|---|---|
| **Java 21** (LTS) | Records para datos inmutables (`Pago`, `ErrorValidacion`, `ResumenProcesamiento`, `ProcesadorProperties`); interfaz *sealed* y *pattern matching* en `switch` para el resultado de la validación (el compilador verifica que se traten todas las variantes); text blocks para el SQL. Spring Boot 4 requiere Java 17 o superior |
| **Spring Boot 4.1.2** | Inyección de dependencias por constructor, configuración externa (`application.properties`, `@ConfigurationProperties`, variables de entorno), autoconfiguración del `DataSource` HikariCP y del gestor de transacciones, ejecución de `schema.sql`, `ApplicationRunner` como punto de entrada y `ExitCodeGenerator` para el código de salida. No se incluye el módulo web |
| **Maven + Maven Wrapper** | Gestiona las dependencias (padre `spring-boot-starter-parent`), compila, ejecuta los tests y el `spring-boot-maven-plugin` genera el JAR ejecutable. El wrapper fija Maven 3.9.11 y evita instalarlo |
| **JDBC / JdbcTemplate** | Tres tablas e inserts simples: SQL explícito, parametrizado, en batch y con participación automática en la transacción. Se descartó JPA/Hibernate por agregar un ORM sin necesidad |
| **H2 2.4.240** | Base relacional **embebida y persistente en archivo**: corre dentro del proceso, no requiere servidor y los datos sobreviven entre ejecuciones. En los tests se usa en memoria |
| **Apache Commons CSV 1.14.0** | Parseo correcto de comillas, comas dentro de campos y errores de formato, que un `split(",")` no maneja |
| **BigDecimal** | Montos exactos en base 10. Se construye desde el texto (nunca desde `double`), se compara con `compareTo`, no se redondea en silencio y se guarda como `DECIMAL(15,2)` |
| **JUnit 6** | Ejecución de los 79 tests: unitarios, parametrizados y de integración con `@SpringBootTest` |
| **Mockito** | Simula dependencias para probar reacciones ante fallas: un servicio que falla (`ProcesamientoRunnerTest`); registro y notificador simulados (`ProcesadorPagosServiceTest`); notificador reemplazado (`@MockitoBean`) y repositorio real envuelto para forzar una falla después de insertar los pagos (`@MockitoSpyBean`, en `ProcesamientoCompletoIntegracionTest`) |

### Tests (79)

| Clase | Tipo | Tests |
|---|---|---|
| `ConversorCamposTest` | Unitario | 22 |
| `ValidadorPagosTest` | Unitario | 16 |
| `LectorCsvPagosTest` | Unitario, con archivos temporales | 14 |
| `ProcesamientoRunnerTest` | Unitario + Mockito | 7 |
| `ProcesadorPagosServiceTest` | Unitario + Mockito, con lector, validador y CSV reales | 5 |
| `FormateadorResumenTest` | Unitario | 2 |
| `NotificadorMockTest` | Unitario | 2 |
| `DatabaseScriptTest` | Integración con H2 en memoria, sin Spring | 1 |
| `RegistroProcesamientoServiceIntegracionTest` | Integración (`@SpringBootTest`): tipos guardados, **rollback**, CHECK de monto, recortes | 6 |
| `ProcesamientoCompletoIntegracionTest` | Integración + Mockito: flujo completo, **rollback**, falla de notificación, reprocesamiento | 4 |

**Los tests no usan la base de la aplicación.** Los de Spring activan el perfil `test` (`src/test/resources/application-test.properties`): base `jdbc:h2:mem:pagos-test`, runner desactivado y notificaciones en `target/test-notificaciones`.

---

## 4. Base de datos

### 4.1 H2 embebida y persistente

H2 se ejecuta **dentro del mismo proceso** que la aplicación y guarda los datos en un archivo, así que no hay servidor que instalar ni levantar.

| Aspecto | Detalle |
|---|---|
| URL JDBC de la aplicación | `jdbc:h2:file:./data/db/pagos;AUTO_SERVER=TRUE` (reemplazable con la variable `PAGOS_DB_URL`) |
| Usuario / contraseña | `sa` / vacía (reemplazables con `PAGOS_DB_USUARIO` y `PAGOS_DB_PASSWORD`) |
| Archivo | `data/db/pagos.mv.db`, relativo a la carpeta de ejecución. H2 crea la carpeta y el archivo en la primera ejecución |
| Creación de tablas | `src/main/resources/schema.sql` se ejecuta en cada arranque (`spring.sql.init.mode=always`). Usa `IF NOT EXISTS`, así que una base existente conserva sus datos |
| `AUTO_SERVER=TRUE` | Permite que otra herramienta (por ejemplo DBeaver) abra la misma base mientras la aplicación la usa: el primer proceso levanta un servidor TCP interno y los demás se conectan a él |

**Acceso con DBeaver:**

- Conexión **H2 Embedded V.2**, por URL: `jdbc:h2:file:<RUTA_DEL_PROYECTO>/data/db/pagos;AUTO_SERVER=TRUE;IFEXISTS=TRUE`
- Usuario `sa`, contraseña vacía.
- Driver recomendado: `h2-2.4.240.jar` (el paso a paso está en `GUIA_EJECUCION.md`, sección 12).

### 4.2 Diagrama entidad-relación

```mermaid
erDiagram
    PROCESAMIENTOS ||--o{ PAGOS : "tiene"
    PROCESAMIENTOS ||--o{ ERRORES_PROCESAMIENTO : "registra"

    PROCESAMIENTOS {
        BIGINT id PK "IDENTITY"
        VARCHAR_255 nombre_archivo "NOT NULL"
        TIMESTAMP fecha_procesamiento "NOT NULL"
    }
    PAGOS {
        BIGINT id PK "IDENTITY"
        BIGINT procesamiento_id FK "NOT NULL"
        INT numero_linea "NOT NULL, mayor que 1"
        VARCHAR_20 documento_cliente "NOT NULL, indexado"
        DATE fecha_pago "NOT NULL"
        DECIMAL_15_2 monto "NOT NULL, mayor que 0"
        VARCHAR_30 medio_pago "NOT NULL"
        VARCHAR_255 observaciones "opcional"
    }
    ERRORES_PROCESAMIENTO {
        BIGINT id PK "IDENTITY"
        BIGINT procesamiento_id FK "NOT NULL"
        INT numero_linea "NOT NULL, mayor que 1"
        VARCHAR_50 campo "NULL si es error de fila"
        VARCHAR_255 valor_recibido "NULL si vino vacío"
        VARCHAR_500 descripcion "NOT NULL"
    }
```

Mermaid no admite paréntesis en los tipos: `VARCHAR_255` representa `VARCHAR(255)` y `DECIMAL_15_2` representa `DECIMAL(15,2)`.

### 4.3 Tabla `procesamientos`

**Propósito:** una fila por cada ejecución del procesador que llegó a guardarse. Agrupa los pagos y errores de esa ejecución y guarda una sola vez el nombre del archivo y la fecha.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id` | `BIGINT GENERATED BY DEFAULT AS IDENTITY` | **PK** `pk_procesamientos` |
| `nombre_archivo` | `VARCHAR(255)` | `NOT NULL` |
| `fecha_procesamiento` | `TIMESTAMP` | `NOT NULL`, truncada a segundos |

**Relaciones:** tabla padre de `pagos` y `errores_procesamiento` (uno a muchos con cada una).

### 4.4 Tabla `pagos`

**Propósito:** los pagos que pasaron todas las validaciones.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id` | `BIGINT GENERATED BY DEFAULT AS IDENTITY` | **PK** `pk_pagos` |
| `procesamiento_id` | `BIGINT` | `NOT NULL`, **FK** `fk_pagos_procesamiento` → `procesamientos(id)` |
| `numero_linea` | `INT` | `NOT NULL`, `CHECK ck_pagos_numero_linea (numero_linea > 1)` (la línea 1 es el encabezado) |
| `documento_cliente` | `VARCHAR(20)` | `NOT NULL`, índice `ix_pagos_documento_cliente` |
| `fecha_pago` | `DATE` | `NOT NULL` |
| `monto` | `DECIMAL(15,2)` | `NOT NULL`, `CHECK ck_pagos_monto_positivo (monto > 0)` |
| `medio_pago` | `VARCHAR(30)` | `NOT NULL` |
| `observaciones` | `VARCHAR(255)` | Opcional |

- **Restricción adicional:** `UNIQUE uq_pagos_procesamiento_linea (procesamiento_id, numero_linea)`. Dentro de un procesamiento, una línea del archivo genera como máximo un pago. **No** impide duplicados entre procesamientos distintos.
- **Relaciones:** cada pago pertenece a un único procesamiento.

### 4.5 Tabla `errores_procesamiento`

**Propósito:** los errores de validación de las filas rechazadas. Una fila puede tener varios errores.

| Columna | Tipo | Restricciones |
|---|---|---|
| `id` | `BIGINT GENERATED BY DEFAULT AS IDENTITY` | **PK** `pk_errores_procesamiento` |
| `procesamiento_id` | `BIGINT` | `NOT NULL`, **FK** `fk_errores_procesamiento` → `procesamientos(id)` |
| `numero_linea` | `INT` | `NOT NULL`, `CHECK ck_errores_numero_linea (numero_linea > 1)` |
| `campo` | `VARCHAR(50)` | `NULL` si el error afecta a la fila completa |
| `valor_recibido` | `VARCHAR(255)` | `NULL` si vino vacío; se recorta a 255 caracteres |
| `descripcion` | `VARCHAR(500)` | `NOT NULL` |

**Relaciones:** cada error pertenece a un único procesamiento.

### 4.6 Qué sucede en la base durante una ejecución

| Caso | Efecto en las tablas |
|---|---|
| Ejecución que llega a la persistencia, con `data/pagos.csv` sobre una base limpia | Se inserta **1** fila en `procesamientos` (id 1), **5** en `pagos` (líneas 2, 3, 9, 10 y 11; importe 12450.00) y **5** en `errores_procesamiento` (líneas 4 a 8). Todo en una transacción |
| Archivo con todas las filas inválidas | Se inserta igualmente el procesamiento y sus errores, sin pagos |
| Error de archivo (código 3) | No se toca la base |
| Error de base durante el guardado (código 4) | Rollback: no queda ninguna fila de esa ejecución. Es posible que el id generado quede consumido |
| El mismo archivo procesado otra vez | Se crea un procesamiento nuevo y **se duplican** pagos y errores: no hay idempotencia |

**Integridad referencial:** las FK impiden que haya pagos o errores huérfanos y que se borre un procesamiento con hijos. Para limpiar, hay que borrar primero `errores_procesamiento` y `pagos`, y después `procesamientos` (`sql/operaciones.sql`, sección 8).

### 4.7 Consultas y multiplicación de filas

`pagos` y `errores_procesamiento` son tablas hermanas: se relacionan con `procesamientos`, pero no entre sí. Un JOIN de las tres tablas a la vez combina cada pago con cada error del mismo procesamiento: con 5 pagos y 5 errores devuelve **25 filas**, y `SUM(monto)` da 62250.00 en lugar de 12450.00.

La solución es **agregar cada tabla hija por separado**, con subconsultas o tablas derivadas, y después combinar los totales.

`sql/consultas.sql` contiene las consultas correctas y una demostración del problema (consultas 11 y 12). Todas fueron ejecutadas contra H2 2.4.240.

---

## 5. Supuestos

- **Formato de fecha:** mes/día/año (`M/d/uuuu`), configurable con `procesador.formato-fecha`. `4/10/2026` se interpreta como 10 de abril.
- **Montos:** punto decimal y sin separador de miles. Una única moneda (el CSV no la informa).
- **Medio de pago:** obligatorio, sin lista cerrada de valores.
- **Documento:** obligatorio. No se valida el formato ni el dígito verificador.
- **CSV:** codificación UTF-8 y separador coma.

---

## 6. Limitaciones y mejoras posibles (no implementadas)

| Tema | Situación actual | Mejora posible |
|---|---|---|
| Idempotencia | Reprocesar duplica los pagos | Por registro: identificador de pago del sistema de origen con `UNIQUE`. Por archivo: un hash SHA-256 sirve como primera barrera, pero solo cubre archivos idénticos |
| Base de datos | H2 embebida | PostgreSQL con migraciones versionadas (Flyway) y tests con Testcontainers |
| Notificación de fallos | Solo se notifican los procesamientos guardados | Notificar también los errores de archivo y de base, con reintentos |
| Entrega garantizada de la notificación | Si el proceso se cae entre el commit y la notificación, esta se pierde | *Outbox Pattern* |
| Archivos grandes | Se leen completos en memoria y se guardan en una transacción | Lectura en streaming e inserción por bloques, o Spring Batch |
| Observabilidad | Logs de texto por etapa | Logs estructurados y métricas |
| SMTP | Implementado, sin tests | Probar contra un servidor real o un servidor SMTP de pruebas |
| Base bloqueada al arrancar | Código 1 | Distinguirla como error de persistencia |
| Mensaje de fecha inválida | Dice siempre "(mes/día/año)", aunque se configure otro formato | Derivar el texto del patrón configurado |
