# Procesador de Pagos

Aplicación batch en Java 21 y Spring Boot que lee un archivo CSV de pagos de clientes, valida cada fila, guarda los pagos válidos y los errores de los inválidos en una base de datos H2, genera un resumen, notifica el resultado y termina con un código de salida.

## Qué problema resuelve

Llega un archivo con pagos y hay que cargarlo de forma confiable:

- **Una fila inválida no detiene el archivo:** se rechaza esa fila, con el detalle de cada error, y se sigue con las demás.
- **Lo inválido no se guarda como pago:** las filas rechazadas solo quedan registradas como errores.
- **La carga es atómica:** pagos y errores de un archivo se guardan en una única transacción. Si falla la base de datos, no queda nada a medias.
- **El resultado se comunica:** con un resumen, una notificación (simulada) y un código de salida que un planificador de tareas puede interpretar.

## Por qué es una aplicación batch

El problema es procesar un archivo y terminar. No hay usuarios ni sistemas consultando en tiempo real, así que no hace falta un servidor web ni una API REST. Es un proceso de consola:

```
java -jar procesador-pagos.jar --archivo=<csv>
```

El proceso arranca, procesa el archivo y devuelve un código de salida (0, 5, 6, 2, 3, 4 o 1). Así se integra con cualquier planificador: cron, el Programador de tareas de Windows, Control-M.

## Tecnologías

| Tecnología | Función en este proyecto |
|---|---|
| Java 21 | Lenguaje y plataforma. Se usan records, interfaces *sealed* y *pattern matching* en `switch` |
| Spring Boot 4.1.2 (sin módulo web) | Inyección de dependencias, configuración externa, `DataSource`, transacciones con `@Transactional` y punto de entrada con `ApplicationRunner` |
| Maven + Maven Wrapper | Compilación, tests y empaquetado del JAR ejecutable. El wrapper descarga Maven 3.9.11, así que no hace falta instalarlo |
| JdbcTemplate (Spring JDBC) | Inserts con SQL explícito y parametrizado, en batch |
| H2 2.4.240 | Base de datos embebida y persistente en un archivo (`data/db/pagos.mv.db`). No requiere servidor |
| Apache Commons CSV 1.14.0 | Lectura robusta del CSV: comillas, comas dentro de campos, encabezado |
| BigDecimal | Montos exactos, sin errores de punto flotante |
| JUnit 6 + Mockito + Spring Boot Test | 79 tests unitarios y de integración |

## Obtener el proyecto

- **Desde el ZIP de entrega:** incluye el JAR ya compilado en `target/`.
- **Desde el repositorio Git:** el JAR no se versiona (`target/` está en `.gitignore`). Se genera con `mvnw.cmd clean package`, o se descarga el ZIP completo desde la sección *Releases* del repositorio, si está publicado.

## Requisitos

- **JDK 21.** Por ejemplo Eclipse Temurin 21. Si `mvnw.cmd` responde *"The JAVA_HOME environment variable is not defined correctly"*, ver [GUIA_EJECUCION.md](GUIA_EJECUCION.md), sección 13.1.
- **Internet en la primera compilación,** para que el wrapper descargue Maven y las dependencias.
- **No hace falta instalar Maven ni una base de datos.**

## Estructura

```
ProcesadorPagos/
├── README.md                          Este archivo
├── GUIA_EJECUCION.md                  Paso a paso para ejecutar, verificar y resolver problemas
├── ARQUITECTURA_Y_BASE_DE_DATOS.md    Diseño, flujo, tecnologías y modelo de datos
├── ejecutar.bat                       Lanzador para Windows
├── pom.xml, mvnw, mvnw.cmd, .mvn/     Build con Maven Wrapper
├── data/pagos.csv                     CSV de ejemplo (10 filas: 5 válidas y 5 inválidas)
├── sql/
│   ├── consultas.sql                  Consultas para revisar resultados (solo lectura)
│   ├── operaciones.sql                Consultas operativas y limpieza de datos
│   └── database.sql                   Recrea las tablas desde cero (borra datos)
├── src/main/java/uy/prueba/pagos/     Código fuente
├── src/main/resources/                application.properties y schema.sql
├── src/test/                          Tests
└── target/procesador-pagos-0.0.1.jar  JAR ejecutable ya compilado
```

## Uso rápido

Todos los comandos se ejecutan desde la raíz del proyecto. En PowerShell, anteponé `.\` a `mvnw.cmd` y a `ejecutar.bat`.

| Acción | Comando (CMD) |
|---|---|
| Ejecutar los tests | `mvnw.cmd test` |
| Compilar y generar el JAR (incluye los tests) | `mvnw.cmd clean package` |
| Ejecutar el JAR | `java -jar target\procesador-pagos-0.0.1.jar --archivo=data\pagos.csv` |
| Ejecutar con el lanzador | `ejecutar.bat` o doble clic (usa `data\pagos.csv`); `ejecutar.bat otro.csv` para otro archivo |

Con el CSV de ejemplo, el resultado esperado es: 10 filas leídas, 5 pagos válidos guardados, 5 filas rechazadas, importe total 12450 y **código de salida 5** (procesado con rechazos).

## Resultados y archivos generados

Los dos directorios se crean solos en la primera ejecución.

| Qué | Dónde |
|---|---|
| Resumen y logs | En la consola |
| Base de datos | `data/db/pagos.mv.db`. Las tablas se crean automáticamente al arrancar (`schema.sql`) |
| Notificación simulada (no envía correos) | `output/notificaciones/notificacion-procesamiento-<id>.txt` |
| Consultas SQL | `sql/consultas.sql`. Para conectarse desde DBeaver, ver `GUIA_EJECUCION.md`, sección 12 |

## Decisiones tomadas

- **Aplicación batch de consola, no API.** El problema es procesar un archivo y terminar. El resultado se comunica con un código de salida que cualquier planificador puede interpretar.
- **Validación por fila, sin detener el archivo.** Una fila inválida se rechaza con **todos** sus errores juntos y el procesamiento sigue con las demás. Un archivo ilegible o con encabezado incorrecto, en cambio, se rechaza completo sin tocar la base.
- **Persistencia atómica por archivo.** El procesamiento, los pagos válidos y los errores se guardan en **una sola transacción** (`@Transactional`). Si falla la base, se revierte todo y no quedan cargas a medias.
- **Notificación después del commit, fuera de la transacción.** Si falla el envío, los datos válidos no se revierten; se informa con un código de salida propio (6).
- **Tres tablas en lugar de una.** `procesamientos` registra cada ejecución, `pagos` guarda los válidos y `errores_procesamiento` los motivos de rechazo. Cada dato queda trazable a su archivo y su línea, y los rechazos también quedan guardados.
- **Montos con `BigDecimal` y `DECIMAL(15,2)`.** Sin punto flotante y sin redondeos silenciosos. Además, la base tiene un `CHECK (monto > 0)` como segunda defensa.
- **JdbcTemplate en lugar de JPA.** Son tres tablas e inserts simples: SQL explícito y parametrizado, sin agregar un ORM.
- **H2 embebida en archivo.** Persistente y sin servidor que instalar. Las tablas se crean solas al arrancar.
- **Notificación simulada detrás de una interfaz.** `NotificadorMock` escribe el email en un archivo, como permite la consigna. `NotificadorSmtp` envía por SMTP real y se activa por configuración (no está probado contra un servidor real).

## Supuestos

- **Fecha:** `4/10/2026` es ambiguo (10 de abril o 4 de octubre). Se asume **mes/día/año**, por la secuencia de fechas del archivo de ejemplo. Es configurable sin recompilar (`--procesador.formato-fecha=d/M/uuuu`).
- **Monto:** obligatorio, mayor que cero, punto decimal, sin separador de miles y con 2 decimales como máximo. Se asume una única moneda, porque el archivo no la informa.
- **Documento del cliente:** obligatorio. No se valida su formato porque podría ser cédula, RUT o pasaporte.
- **Medio de pago:** obligatorio, sin una lista cerrada de valores, porque la consigna no la define.
- **Observaciones:** opcionales.
- **Archivo:** UTF-8, separado por comas, con el encabezado exacto de la consigna.

## Qué mejoraría para producción

1. **Idempotencia, por archivo y por registro.** Hoy, procesar dos veces el mismo archivo duplica los pagos. Lo resolvería en dos niveles:
   - **Por archivo:** un hash SHA-256 del contenido, con restricción única. Es una primera barrera barata, pero solo detecta archivos idénticos: si el mismo pago llega en otro archivo, o el archivo cambia en un byte, no lo frena.
   - **Por registro (la solución de fondo):** que el sistema de origen envíe un identificador de pago, controlado con `UNIQUE` en la base. Así cada pago se guarda una sola vez, venga en el archivo que venga, y el duplicado se informa como rechazo. No usaría una clave natural (documento + fecha + monto + medio), porque dos cuotas iguales el mismo día son pagos legítimos y se rechazarían por error. La restricción tiene que estar en la base y no solo en un `SELECT` previo, para que funcione también con procesos concurrentes.
2. **PostgreSQL con Flyway,** para tener concurrencia real, backups y cambios de esquema versionados. Los tests de integración correrían contra el mismo motor (Testcontainers).
3. **Notificar también los procesamientos fallidos** (archivo inválido o error de base), con reintentos y SMTP real configurado.
4. **Una API al lado del batch,** si otras áreas necesitan consultar o revisar los pagos procesados. El procesamiento seguiría siendo batch.
5. **Archivos grandes y observabilidad:** lectura en streaming con inserción por bloques, y métricas y logs estructurados.

## Documentación

- **[GUIA_EJECUCION.md](GUIA_EJECUCION.md):** instalación, ejecución paso a paso, códigos de salida, DBeaver y solución de problemas.
- **[ARQUITECTURA_Y_BASE_DE_DATOS.md](ARQUITECTURA_Y_BASE_DE_DATOS.md):** arquitectura, flujo, tecnologías, transacciones y modelo de datos.
