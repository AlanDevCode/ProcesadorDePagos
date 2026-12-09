# Guía de ejecución — Procesador de Pagos

Esta guía permite ejecutar el proyecto sin conocerlo de antes. Todas las rutas son relativas a la carpeta raíz del proyecto (`ProcesadorPagos`).

Los comandos se muestran para **CMD**. Cuando en **PowerShell** cambia algo, también se muestra la variante. La diferencia principal: en PowerShell, los programas de la carpeta actual se ejecutan con `.\` adelante (`.\mvnw.cmd`, `.\ejecutar.bat`), y el código de salida se consulta con `$LASTEXITCODE` en lugar de `%ERRORLEVEL%`.

---

## 1. Descargar y descomprimir

1. Descomprimí `ProcesadorPagos.zip` en una carpeta en la que tengas permisos de escritura, por ejemplo dentro de *Documentos*. Evitá `C:\Program Files`.
   Si en lugar del ZIP clonaste el repositorio de Git, ese es tu punto de partida: tené en cuenta que no incluye el JAR (ver sección 6).
2. Abrí una terminal en la carpeta `ProcesadorPagos`, que es la que contiene `pom.xml`:
   - **Explorador de Windows:** abrí la carpeta, escribí `cmd` en la barra de direcciones y presioná Enter.
   - **Terminal ya abierta:**
     ```
     cd ruta\donde\descomprimiste\ProcesadorPagos
     ```

El ZIP no incluye base de datos ni notificaciones previas: la primera ejecución arranca con una base vacía.

## 2. Instalar Java 21 (si no lo tenés)

El proyecto requiere un **JDK 21**.

- Con winget (Windows 10/11):
  ```
  winget install EclipseAdoptium.Temurin.21.JDK
  ```
- O descargalo desde adoptium.net (Temurin 21, Windows x64, `.msi`). En el instalador, activá **"Set JAVA_HOME variable"**.

Después de instalar, **cerrá la terminal y abrí una nueva**.

## 3. Comprobar la versión de Java

```
java -version
```

Tiene que mostrar `version "21..."` o superior.

Opcionalmente, verificá también `JAVA_HOME`:

| Terminal | Comando |
|---|---|
| CMD | `echo %JAVA_HOME%` |
| PowerShell | `echo $env:JAVA_HOME` |

Si `java -version` muestra `1.8` u otra versión anterior, ver "Java no encontrado o versión incorrecta" en la sección 13.

`mvnw.cmd` usa la variable `JAVA_HOME`. Si no está definida o apunta a una carpeta que no existe, ver la sección 13.1.

## 4. Maven Wrapper: no hace falta instalar Maven

El proyecto trae el **Maven Wrapper**: `mvnw.cmd` para Windows, `mvnw` para Linux y macOS, y la carpeta `.mvn/`. La primera vez que se ejecuta descarga Maven 3.9.11 en la carpeta del usuario (`%USERPROFILE%\.m2`) y después lo reutiliza.

Así todos compilan con la misma versión de Maven sin instalar nada. La primera ejecución necesita internet y tarda unos minutos.

## 5. Ejecutar los tests

| Terminal | Comando |
|---|---|
| CMD | `mvnw.cmd test` |
| PowerShell | `.\mvnw.cmd test` |

Resultado esperado al final:

```
Tests run: 79, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

Los tests usan una base H2 **en memoria**, así que no crean ni modifican `data/db`.

Para ejecutar una sola clase de tests:

| Terminal | Comando |
|---|---|
| CMD | `mvnw.cmd test -Dtest=ValidadorPagosTest` |
| PowerShell | `.\mvnw.cmd test "-Dtest=ValidadorPagosTest"` (las comillas evitan que PowerShell interprete el argumento) |

Los reportes quedan en `target\surefire-reports\`.

## 6. Compilar el proyecto

El ZIP ya incluye el JAR compilado en `target\procesador-pagos-0.0.1.jar`, así que podés pasar directo a la sección 7.

Si clonaste el repositorio de Git, el JAR **no** viene incluido (`target/` no se versiona): generalo con el comando de abajo antes de ejecutar.

Para recompilar desde el código fuente:

| Terminal | Comando |
|---|---|
| CMD | `mvnw.cmd clean package` |
| PowerShell | `.\mvnw.cmd clean package` |

Este comando borra `target`, compila, ejecuta los 79 tests y genera de nuevo `target\procesador-pagos-0.0.1.jar`. Resultado esperado: `BUILD SUCCESS`.

Para compilar sin correr los tests:

| Terminal | Comando |
|---|---|
| CMD | `mvnw.cmd clean package -DskipTests` |
| PowerShell | `.\mvnw.cmd clean package "-DskipTests"` |

## 7. Ejecutar el procesador

**Importante:** ejecutá siempre desde la raíz del proyecto. La base de datos (`data\db`) y las notificaciones (`output\notificaciones`) usan rutas relativas a la carpeta desde donde se ejecuta.

### Opción A: con el lanzador `ejecutar.bat` (recomendada en Windows)

| Forma | Cómo |
|---|---|
| Doble clic sobre `ejecutar.bat` | Procesa `data\pagos.csv` |
| CMD | `ejecutar.bat` |
| PowerShell | `.\ejecutar.bat` |
| Con otro archivo | `ejecutar.bat ruta\archivo.csv` (en PowerShell: `.\ejecutar.bat ruta\archivo.csv`) |
| Arrastrar un `.csv` sobre `ejecutar.bat` | Procesa ese archivo |

El lanzador hace lo siguiente:

1. Busca Java 21 o superior, en este orden: `JAVA_HOME`, una instalación de Temurin 21 y el `java` del PATH.
2. Verifica que exista el JAR.
3. Verifica que exista el CSV.
4. Se ubica en la raíz del proyecto, aunque lo ejecutes desde otra carpeta.
5. Ejecuta el procesador.
6. Muestra el código de salida con su significado y espera una tecla antes de cerrar la ventana.

El lanzador termina con el **mismo código de salida** que el procesador. Si lo usás desde otro script y no querés la pausa final, definí antes la variable `SIN_PAUSA`:

| Terminal | Comando |
|---|---|
| CMD | `set SIN_PAUSA=1` |
| PowerShell | `$env:SIN_PAUSA=1` |

### Opción B: directamente con Java

| Terminal | Comandos |
|---|---|
| CMD | `java -jar target\procesador-pagos-0.0.1.jar --archivo=data\pagos.csv`<br>`echo %ERRORLEVEL%` |
| PowerShell | `java -jar target\procesador-pagos-0.0.1.jar --archivo=data\pagos.csv`<br>`$LASTEXITCODE` |

Si las tildes se ven mal en la consola, ejecutá `chcp 65001` antes y agregá `-Dstdout.encoding=UTF-8` después de `java`. El lanzador ya lo hace.

## 8. Cambiar el CSV de entrada

El archivo se indica con el parámetro `--archivo`, o como primer argumento de `ejecutar.bat`. Puede ser una ruta relativa o absoluta:

```
ejecutar.bat C:\carpeta\pagos_diciembre.csv
java -jar target\procesador-pagos-0.0.1.jar --archivo=otra_carpeta\pagos.csv
```

Formato que tiene que cumplir el CSV:

- Codificación **UTF-8** (se acepta con o sin BOM) y separador **coma**.
- Primera línea, exactamente: `documento_cliente,fecha_pago,monto,medio_pago,observaciones`
- Reglas por campo:

  | Campo | Regla |
  |---|---|
  | `fecha_pago` | Formato **mes/día/año**, por ejemplo `4/10/2026` (10 de abril). Es un supuesto configurable: para día/mes/año, agregá `--procesador.formato-fecha=d/M/uuuu` al comando `java` |
  | `monto` | Punto decimal, sin separador de miles, mayor que 0, hasta 2 decimales. Por ejemplo `1500` o `1500.50` |
  | `documento_cliente` y `medio_pago` | Obligatorios |
  | `observaciones` | Opcional |

## 9. Resultados esperados

Con `data\pagos.csv`, la consola muestra los logs de cada etapa y el resumen:

```
INFO  ProcesamientoRunner - === Inicio del procesamiento de pagos ===
INFO  ProcesadorPagosService - [1/4 Lectura] Lectura finalizada: 10 filas de datos leídas
INFO  ProcesadorPagosService - [2/4 Validación] Validación finalizada: 5 pagos válidos, 5 rechazados (5 errores de validación)
INFO  ProcesadorPagosService - [3/4 Persistencia] Transacción confirmada (COMMIT): procesamiento 1 con 5 pagos guardados
INFO  ProcesadorPagosService - [4/4 Notificación] Notificación completada correctamente
============================================================
RESUMEN DEL PROCESAMIENTO DE PAGOS
============================================================
Archivo procesado       : pagos.csv
Id de procesamiento     : 1
Total de filas leídas   : 10
Pagos válidos           : 5
Pagos rechazados        : 5
Pagos persistidos       : 5
Importe total válidos   : 12450

Detalle de errores (5):
  Línea 4:  [documento_cliente] El documento del cliente es obligatorio.
  Línea 5:  [fecha_pago] Fecha inválida. ... Valor recibido: '2026-14-01'
  Línea 6:  [monto] El monto debe ser mayor que cero. Valor recibido: '-500'
  Línea 7:  [monto] El monto no es numérico. ... Valor recibido: 'abc'
  Línea 8:  [medio_pago] El medio de pago es obligatorio.
============================================================
INFO  ProcesamientoRunner - === Proceso finalizado con código de salida 5 (OK_CON_RECHAZOS) ===
```

El ejemplo está resumido: en la consola real, cada línea de log empieza con la hora y hay algunas líneas intermedias más. Los números de línea cuentan el encabezado como línea 1.

| Etiqueta del resumen | Significado |
|---|---|
| Total de filas leídas | Filas de datos, sin el encabezado ni las líneas en blanco |
| Pagos rechazados | **Filas** con al menos un error. Una fila con 3 errores cuenta como 1 |
| Pagos persistidos | Pagos que la base confirmó haber guardado |

**No hay idempotencia:** cada ejecución crea un procesamiento nuevo. Si procesás el mismo archivo dos veces, los pagos se duplican (id 1, id 2, …). Para empezar de cero, ver la sección 12.4.

## 10. Códigos de salida

| Código | Nombre | Significado | ¿Se guardaron datos? | ¿Se notificó? |
|---|---|---|---|---|
| 0 | `OK` | Todas las filas válidas, guardadas y notificadas | Sí | Sí |
| 5 | `OK_CON_RECHAZOS` | Hubo filas rechazadas. Los válidos y los errores se guardaron | Sí | Sí |
| 6 | `ERROR_NOTIFICACION` | Se guardó todo, pero falló la notificación. Tiene prioridad sobre el 5 | Sí | No |
| 2 | `PARAMETROS_INVALIDOS` | Falta `--archivo` o vino vacío | No | No |
| 3 | `ERROR_ARCHIVO` | El archivo no existe, no se puede leer, está vacío, no es UTF-8 o el encabezado es incorrecto | No | No |
| 4 | `ERROR_PERSISTENCIA` | Falló la base durante la transacción: se revirtió todo | No | No |
| 1 | — | Error no controlado. Incluye que la base no se pueda abrir al arrancar (sección 13) | No | No |
| 9 | — | Solo lo devuelve `ejecutar.bat`: no encontró Java 21 o el JAR. La aplicación no se ejecutó | No | No |

## 11. Notificaciones

Por defecto, la notificación es **simulada**: no se envía ningún correo. Se escribe un archivo por procesamiento:

```
output\notificaciones\notificacion-procesamiento-<id>.txt
```

Contiene remitente, destinatario, asunto y el mismo resumen de la consola. La carpeta se crea sola.

Para verla:

| Terminal | Comando |
|---|---|
| CMD | `type output\notificaciones\notificacion-procesamiento-1.txt` |
| PowerShell | `Get-Content output\notificaciones\notificacion-procesamiento-1.txt` |

Existe también una implementación SMTP real. Se activa con la variable de entorno `PAGOS_NOTIFICACION_TIPO=smtp`, más `SMTP_HOST`, `SMTP_PORT`, `SMTP_USUARIO` y `SMTP_PASSWORD`. No está probada contra un servidor real.

## 12. Acceder a la base H2 con DBeaver

### 12.1 Datos de la base

Verificados en `src/main/resources/application.properties`:

| Dato | Valor |
|---|---|
| URL JDBC de la aplicación | `jdbc:h2:file:./data/db/pagos;AUTO_SERVER=TRUE` |
| Usuario | `sa` |
| Contraseña | vacía |
| Archivo | `data\db\pagos.mv.db`, relativo a la carpeta desde donde se ejecuta la aplicación |
| Versión de H2 | 2.4.240 |

La aplicación permite cambiar la URL, el usuario y la contraseña con las variables de entorno `PAGOS_DB_URL`, `PAGOS_DB_USUARIO` y `PAGOS_DB_PASSWORD`. Si no están definidas, se usan los valores de la tabla.

**El archivo de la base no existe hasta la primera ejecución del procesador.** Ejecutalo al menos una vez antes de conectarte.

### 12.2 Configurar la conexión

1. **Crear la conexión:** en DBeaver, *Base de datos → Nueva conexión* → **H2 Embedded V.2** → *Siguiente*.
2. **Elegir el modo:** en *Connect by*, elegí **URL**.
3. **Completar la URL.** Reemplazá `<RUTA_DEL_PROYECTO>` por la ruta absoluta de tu carpeta `ProcesadorPagos`, usando barras `/`:
   ```
   jdbc:h2:file:<RUTA_DEL_PROYECTO>/data/db/pagos;AUTO_SERVER=TRUE;IFEXISTS=TRUE
   ```
   Ejemplo de forma: `jdbc:h2:file:C:/Users/<usuario>/Documents/ProcesadorPagos/data/db/pagos;AUTO_SERVER=TRUE;IFEXISTS=TRUE`
4. **Credenciales:** usuario `sa`, contraseña vacía.
5. **Driver (recomendado):** *Editar configuración del driver → Bibliotecas* → quitá las que haya → *Agregar archivo* →
   `%USERPROFILE%\.m2\repository\com\h2database\h2\2.4.240\h2-2.4.240.jar`
   Ese archivo existe después de ejecutar `mvnw.cmd test` o `package` al menos una vez. Usar la misma versión que la aplicación evita incompatibilidades de formato.
6. **Probar y guardar:** *Probar conexión* → *Finalizar*.

Por qué la URL de DBeaver es distinta de la de la aplicación:

- **Ruta absoluta:** una ruta relativa se resolvería desde la carpeta de DBeaver y crearía otra base, vacía.
- **`AUTO_SERVER=TRUE`:** permite que DBeaver y el procesador usen la base al mismo tiempo (sección 13).
- **`IFEXISTS=TRUE`:** si la ruta está mal, da un error en lugar de crear una base nueva sin tablas.

### 12.3 Ver y consultar

- **Tablas:** *Navegador* → la conexión → `PUBLIC` → *Tablas* (`PROCESAMIENTOS`, `PAGOS`, `ERRORES_PROCESAMIENTO`). Doble clic en una tabla → pestaña *Datos*.
- **Consultas:** *Archivo → Abrir archivo* → `sql\consultas.sql`. Elegí la conexión arriba del editor, ubicá el cursor sobre una consulta y presioná **Ctrl+Enter**.
- **Verificación rápida:** después de una ejecución con `data\pagos.csv` sobre una base limpia, la consulta 2 de `consultas.sql` debe mostrar 5 pagos persistidos, importe 12450.00, 5 filas rechazadas y 5 errores.

### 12.4 Empezar de nuevo con una base limpia

- **Opción 1 (recomendada):** desconectá DBeaver, verificá que el procesador no esté corriendo y borrá la base y las notificaciones:

  | Terminal | Comandos |
  |---|---|
  | CMD | `del data\db\pagos.mv.db`<br>`rmdir /s /q output\notificaciones` |
  | PowerShell | `Remove-Item data\db\pagos.mv.db`<br>`Remove-Item -Recurse output\notificaciones` |

  En la próxima ejecución, las tablas se crean solas y los ids arrancan en 1.

- **Opción 2:** desde DBeaver, ejecutá la sección 8 de `sql\operaciones.sql`. Borra los datos de las tres tablas en una transacción, respetando las claves foráneas, y conserva la estructura.

## 13. Solución de problemas frecuentes

| Problema | Síntoma | Causa y solución |
|---|---|---|
| **Java no encontrado o versión incorrecta** | `'java' no se reconoce...`; `release version 21 not supported` al compilar; o `ejecutar.bat` termina con código 9 | No hay JDK 21, o hay un Java más viejo primero en el PATH. Instalá Temurin 21 (sección 2), abrí una terminal **nueva** y verificá con `java -version`. Para compilar, `JAVA_HOME` tiene que apuntar al JDK 21; si no, mové su carpeta `bin` al principio de la variable *Path* |
| **`mvnw.cmd` no encuentra Java** | `The JAVA_HOME environment variable is not defined correctly, this environment variable is needed to run this program.` | `JAVA_HOME` no está definida o apunta a una carpeta que no existe (por ejemplo, una instalación anterior de Java). Ver la sección 13.1 |
| **Error al compilar** | `BUILD FAILURE` | Si falla la descarga en la primera compilación, revisá la conexión a internet o el proxy. Si falla un test, el detalle está en `target\surefire-reports\<clase>.txt`. Si dice `release version 21`, es el problema anterior |
| **No existe el JAR** | `ejecutar.bat` dice "No existe el archivo target\procesador-pagos-0.0.1.jar" | Se ejecutó `mvnw.cmd clean` sin `package`. Ejecutá `mvnw.cmd clean package` |
| **Archivo CSV inexistente** | `[ERROR] No existe el archivo CSV` (lanzador) o `Error de archivo: El archivo no existe` (aplicación); código 3 | Revisá la ruta. Una ruta relativa se interpreta desde la carpeta actual de la terminal |
| **Encabezado incorrecto o archivo vacío** | `Encabezado incorrecto. Se esperaba: ... \| Se recibió: ...`; código 3 | El CSV debe tener exactamente las 5 columnas, en el orden de la sección 8 |
| **Base H2 bloqueada** | `Database may be already in use` / `The file is locked`; código 1, sin la línea `=== Inicio ...` | Otro proceso tiene abierto `data\db\pagos.mv.db` sin `AUTO_SERVER`: DBeaver mal configurado, otra herramienta, o un procesador anterior colgado. Cerrá esa conexión, o agregá `;AUTO_SERVER=TRUE` a la URL de DBeaver |
| **DBeaver conectado mientras se ejecuta la aplicación** | Bloqueo como el anterior, o DBeaver no muestra datos nuevos | Con `AUTO_SERVER=TRUE` en las dos URLs pueden convivir. Para ver datos nuevos, refrescá con F5. Si DBeaver está en modo de commit manual con una transacción abierta, confirmá o cancelá antes de ejecutar |
| **Problemas de permisos** | `AccessDeniedException`, o no se puede crear `data\db` u `output\notificaciones` | El proyecto está en una carpeta sin permisos de escritura (por ejemplo `C:\Program Files`) o sincronizada con bloqueo. Movelo a una carpeta del usuario. Si el error es al escribir la notificación, el código es 6 y los datos ya quedaron guardados |
| **Error de persistencia** | `[3/4 Persistencia] Transacción revertida (ROLLBACK)` y `Error de persistencia: ...`; código 4 | Falló la base durante el guardado (disco lleno, archivo dañado, restricción violada). **No se guardó nada de ese archivo**, así que se puede reprocesar sin duplicar. Revisá la causa en el log |
| **Tildes mal mostradas** | `Ã¡` en lugar de `á` | Es la codificación de la consola, no afecta los datos. Ejecutá `chcp 65001` o usá `ejecutar.bat` |
| **Se creó otra base vacía** | Las consultas no muestran datos, o la tabla no existe | El procesador se ejecutó desde otra carpeta (la ruta de la base es relativa), o DBeaver apunta a otra ruta. Ejecutá desde la raíz del proyecto o con `ejecutar.bat`, y usá `IFEXISTS=TRUE` en DBeaver |

### 13.1 Definir JAVA_HOME

`mvnw.cmd` necesita que `JAVA_HOME` apunte a la carpeta del JDK 21: la que contiene `bin\java.exe`, no la carpeta `bin`.

**Solución rápida, válida solo para la terminal abierta.** Estos comandos buscan automáticamente un Temurin 21 instalado en la ruta por defecto:

PowerShell:
```powershell
$env:JAVA_HOME = (Get-ChildItem "C:\Program Files\Eclipse Adoptium\jdk-21*" | Select-Object -Last 1).FullName
```

CMD:
```
for /d %D in ("C:\Program Files\Eclipse Adoptium\jdk-21*") do set "JAVA_HOME=%D"
```

Para comprobarlo:

| Terminal | Comando | Resultado esperado |
|---|---|---|
| PowerShell | `Test-Path "$env:JAVA_HOME\bin\java.exe"` | `True` |
| CMD | `dir "%JAVA_HOME%\bin\java.exe"` | Muestra el archivo |

Después de definirla, volvé a ejecutar `.\mvnw.cmd test` (PowerShell) o `mvnw.cmd test` (CMD).

**Si el JDK está en otra carpeta** (otro proveedor u otra ruta de instalación), indicá la ruta a mano:

| Terminal | Comando |
|---|---|
| PowerShell | `$env:JAVA_HOME = "C:\ruta\al\jdk-21"` |
| CMD | `set "JAVA_HOME=C:\ruta\al\jdk-21"` |

**Solución permanente:** en Windows, *Editar las variables de entorno del sistema → Variables de entorno*. Creá o corregí `JAVA_HOME` con la ruta del JDK 21 y abrí una terminal nueva. También se puede reinstalar Temurin 21 marcando la opción **"Set JAVA_HOME variable"**.

`ejecutar.bat` no depende de este paso: busca Java 21 por su cuenta para ejecutar el JAR. `JAVA_HOME` solo hace falta para compilar o correr los tests con `mvnw.cmd`.
