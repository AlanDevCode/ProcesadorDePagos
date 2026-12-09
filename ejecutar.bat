@echo off
rem ==========================================================================
rem  ejecutar.bat - Ejecuta el Procesador de Pagos en Windows.
rem
rem  Uso:
rem    ejecutar.bat                      procesa data\pagos.csv (demostracion)
rem    ejecutar.bat ruta\archivo.csv     procesa el archivo indicado
rem    Doble clic                        procesa data\pagos.csv
rem    Arrastrar un .csv sobre el .bat   procesa ese archivo
rem
rem  El script termina con el MISMO codigo de salida que la aplicacion
rem  (0, 1, 2, 3, 4, 5 o 6). No convierte ningun codigo en exito.
rem  Codigo 9: error del propio script (no hay Java 21 o no existe el JAR);
rem  en ese caso la aplicacion no llego a ejecutarse.
rem  Si el CSV no existe, el script lo informa y termina con 3, el mismo codigo
rem  que devolveria la aplicacion (ERROR_ARCHIVO), sin llegar a ejecutarla.
rem
rem  Las carpetas data\db y output\notificaciones no hace falta crearlas:
rem  H2 y el notificador las crean solos en la primera ejecucion.
rem
rem  Desde PowerShell se ejecuta con:  .\ejecutar.bat  [ruta\archivo.csv]
rem
rem  Para usarlo sin la pausa final (por ejemplo desde otro script):
rem    set SIN_PAUSA=1 y luego ejecutar.bat
rem ==========================================================================
setlocal EnableExtensions

rem Consola en UTF-8 para que las tildes de los logs se vean bien.
chcp 65001 >nul

rem La ruta del CSV se resuelve ANTES de cambiar de carpeta: una ruta relativa
rem se interpreta desde la carpeta donde el usuario ejecuto el comando.
if "%~1"=="" (
    set "CSV=%~dp0data\pagos.csv"
) else (
    set "CSV=%~f1"
)

rem Trabajar desde la raiz del proyecto: la base (data\db) y las
rem notificaciones (output\notificaciones) usan rutas relativas a esta carpeta.
cd /d "%~dp0"

set "JAR=target\procesador-pagos-0.0.1.jar"
set "CODIGO=0"
set "JAVA_EXE="
set "JAVA_VER="

rem ---- 1. Buscar Java 21 o superior ----------------------------------------
rem Orden: JAVA_HOME, luego una instalacion de Eclipse Temurin 21, luego el PATH.
rem Se usa el primero que sea version 21 o superior.
call :probar_java "%JAVA_HOME%\bin\java.exe"
if not defined JAVA_EXE (
    for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-21*") do (
        if not defined JAVA_EXE call :probar_java "%%D\bin\java.exe"
    )
)
if not defined JAVA_EXE call :probar_java java

if not defined JAVA_EXE (
    echo [ERROR] No se encontro Java 21 o superior.
    echo         Instale Eclipse Temurin 21 o configure JAVA_HOME con un JDK 21.
    set "CODIGO=9"
    goto :resultado
)

rem ---- 2. Comprobar que el JAR exista ---------------------------------------
if not exist "%JAR%" (
    echo [ERROR] No existe el archivo %JAR%
    echo         Compile primero con:  mvnw.cmd clean package
    set "CODIGO=9"
    goto :resultado
)

rem ---- 3. Comprobar que el CSV exista ---------------------------------------
rem Fuera de un bloque ( ) para que una ruta con parentesis no rompa el script.
if exist "%CSV%" goto :csv_ok
echo [ERROR] No existe el archivo CSV: %CSV%
echo         Indique la ruta como argumento:  ejecutar.bat ruta\archivo.csv
set "CODIGO=3"
goto :resultado
:csv_ok

rem ---- 4. Ejecutar el batch -------------------------------------------------
echo ============================================================
echo  Procesador de Pagos
echo  Java    : %JAVA_EXE%  [version %JAVA_VER%]
echo  JAR     : %JAR%
echo  Archivo : %CSV%
echo ============================================================
echo.

"%JAVA_EXE%" -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar "%JAR%" "--archivo=%CSV%"
set "CODIGO=%ERRORLEVEL%"

rem ---- 5. Mostrar el codigo de salida (tambien para los errores del script) --
:resultado
set "DESCRIPCION=Codigo no documentado"
if "%CODIGO%"=="0" set "DESCRIPCION=OK: todas las filas validas, guardadas y notificadas"
if "%CODIGO%"=="1" set "DESCRIPCION=Error no controlado: revisar el detalle tecnico en el log"
if "%CODIGO%"=="2" set "DESCRIPCION=Parametros invalidos: falta --archivo o vino vacio"
if "%CODIGO%"=="3" set "DESCRIPCION=Error de archivo: no existe, no se puede leer, esta vacio o el encabezado es incorrecto"
if "%CODIGO%"=="4" set "DESCRIPCION=Error de base de datos: la transaccion se revirtio"
if "%CODIGO%"=="5" set "DESCRIPCION=Procesado con filas rechazadas: los validos se guardaron"
if "%CODIGO%"=="6" set "DESCRIPCION=Datos guardados, pero fallo la notificacion"
if "%CODIGO%"=="9" set "DESCRIPCION=Error del script: falta Java 21 o el JAR. La aplicacion no se ejecuto"

echo.
echo ============================================================
echo  Codigo de salida: %CODIGO%
echo  %DESCRIPCION%
echo ============================================================

:fin
echo.
if not defined SIN_PAUSA pause
endlocal & exit /b %CODIGO%


rem ==========================================================================
rem  :probar_java "ruta\java.exe"
rem  Si el ejecutable existe y es Java 21 o superior, lo deja en JAVA_EXE
rem  y su version en JAVA_VER. Si no, no modifica nada.
rem ==========================================================================
:probar_java
set "CANDIDATO=%~1"
if /i not "%CANDIDATO%"=="java" if not exist "%CANDIDATO%" exit /b 0
set "VERSION_LEIDA="
for /f "tokens=2 delims==" %%V in ('call "%CANDIDATO%" -XshowSettings:properties -version 2^>^&1 ^| findstr /c:"java.specification.version"') do set "VERSION_LEIDA=%%V"
if not defined VERSION_LEIDA exit /b 0
set "VERSION_LEIDA=%VERSION_LEIDA: =%"
rem Java 8 informa "1.8": su numero mayor es 1. Java 21 informa "21".
for /f "tokens=1 delims=." %%M in ("%VERSION_LEIDA%") do set "VERSION_MAYOR=%%M"
if %VERSION_MAYOR% GEQ 21 (
    set "JAVA_EXE=%CANDIDATO%"
    set "JAVA_VER=%VERSION_LEIDA%"
)
exit /b 0
