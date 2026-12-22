@echo off
setlocal
if not defined JAVA_HOME if exist "%~dp0jdk\bin\java.exe" set "JAVA_HOME=%~dp0jdk"
set "APP_JAVA="
if defined JAVA_HOME set "APP_JAVA=%JAVA_HOME%\bin\javaw.exe"
if not defined APP_JAVA for %%I in (javaw.exe) do set "APP_JAVA=%%~$PATH:I"
if not exist "%APP_JAVA%" (
  echo Java 21 or later is required. See README.txt.
  pause
  exit /b 1
)
start "" "%APP_JAVA%" -Xmx512m -jar "%~dp0ProPlantUML.jar"
