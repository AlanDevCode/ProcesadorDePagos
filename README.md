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

- **JDK 21.** Por ejemplo Eclipse Temurin 21.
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

## Documentación

- **[GUIA_EJECUCION.md](GUIA_EJECUCION.md):** instalación, ejecución paso a paso, códigos de salida, DBeaver y solución de problemas.
- **[ARQUITECTURA_Y_BASE_DE_DATOS.md](ARQUITECTURA_Y_BASE_DE_DATOS.md):** arquitectura, flujo, tecnologías, transacciones y modelo de datos.

## Limitaciones conocidas

- **No es idempotente.** Procesar dos veces el mismo archivo duplica los pagos. Está documentado junto con las alternativas para resolverlo.
- **El formato de fecha es un supuesto.** Por defecto se lee mes/día/año (`M/d/uuuu`) y es configurable.
- **La notificación por defecto es simulada.** Existe una implementación SMTP que se activa por configuración, pero no está probada contra un servidor real.
