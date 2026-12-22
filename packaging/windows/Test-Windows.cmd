@echo off
setlocal
pushd "%~dp0" || exit /b 1
set "ORIGIN=%CD%"
call :check > "%ORIGIN%\Windows-results.txt" 2>&1
set "RESULT=%ERRORLEVEL%"
type "%ORIGIN%\Windows-results.txt"
popd
if not "%RESULT%"=="0" pause
exit /b %RESULT%

:check
echo Windows architecture: %PROCESSOR_ARCHITECTURE%
ver
if not defined JAVA_HOME if exist "%CD%\jdk\bin\jpackage.exe" set "JAVA_HOME=%CD%\jdk"
set "JVM="
if defined JAVA_HOME set "JVM=%JAVA_HOME%\bin\java.exe"
if not defined JVM for %%I in (java.exe) do set "JVM=%%~$PATH:I"
if not exist "%JVM%" if exist "%CD%\jdk\bin\java.exe" (
  set "JAVA_HOME=%CD%\jdk"
  set "JVM=%CD%\jdk\bin\java.exe"
)
if not exist "%JVM%" (
  echo No Java on PATH or in JAVA_HOME. A desktop JDK 21 or later is required.
  exit /b 1
)
"%JVM%" -XshowSettings:properties -version 2>&1 | "%SystemRoot%\System32\findstr.exe" /C:"os.arch =" /C:"java.vendor ="
"%JVM%" -version || exit /b 1
set "WORK=%TEMP%\ProPlantUML-test-%RANDOM%-%RANDOM%"
mkdir "%WORK%" || exit /b 1
mkdir "%WORK%\build" || exit /b 1
copy /b ProPlantUML.jar "%WORK%\" >nul || exit /b 1
copy /b Build-Standalone.cmd "%WORK%\" >nul || exit /b 1
"%SystemRoot%\System32\xcopy.exe" /E /I /Q tests "%WORK%\tests" || exit /b 1
"%SystemRoot%\System32\xcopy.exe" /E /I /Q examples "%WORK%\examples" || exit /b 1
cd /d "%WORK%" || exit /b 1
"%JVM%" -Djava.awt.headless=true -cp "ProPlantUML.jar;tests" proplantuml.Checks || exit /b 1
"%JVM%" -Djava.awt.headless=true -cp "ProPlantUML.jar;tests" proplantuml.desktop.WindowChecks || exit /b 1
call Build-Standalone.cmd test || exit /b 1
echo Checking bundled runtime
"ProPlantUML\runtime\bin\java.exe" -Djava.awt.headless=true -cp "ProPlantUML\app\ProPlantUML.jar;tests" proplantuml.Checks || exit /b 1
"ProPlantUML\runtime\bin\java.exe" -Djava.awt.headless=true -cp "ProPlantUML\app\ProPlantUML.jar;tests" proplantuml.desktop.WindowChecks || exit /b 1
start "" "%WORK%\ProPlantUML\ProPlantUML.exe"
"%SystemRoot%\System32\tar.exe" -a -cf Windows.zip ProPlantUML || exit /b 1
copy /b /y Windows.zip "%ORIGIN%\Windows.zip" || exit /b 1
echo Windows tests passed.
exit /b 0
