@echo off
setlocal
if not defined JAVA_HOME if exist "%~dp0jdk\bin\java.exe" set "JAVA_HOME=%~dp0jdk"
set "PACKAGER="
if defined JAVA_HOME set "PACKAGER=%JAVA_HOME%\bin\jpackage.exe"
if not defined PACKAGER for %%I in (jpackage.exe) do set "PACKAGER=%%~$PATH:I"
if not exist "%PACKAGER%" (
  echo An approved Windows ARM64 or x64 OpenJDK 21 or later is required.
  if not "%~1"=="test" pause
  exit /b 1
)
if exist "%~dp0ProPlantUML" (
  echo The ProPlantUML folder already exists. Move it before building again.
  if not "%~1"=="test" pause
  exit /b 1
)
set "STAGE=%TEMP%\ProPlantUML-%RANDOM%-%RANDOM%"
mkdir "%STAGE%" || exit /b 1
copy /b "%~dp0ProPlantUML.jar" "%STAGE%\ProPlantUML.jar" || exit /b 1
"%PACKAGER%" --type app-image --dest "%~dp0." --name ProPlantUML --app-version 0.10.0 --input "%STAGE%" --main-jar ProPlantUML.jar --main-class proplantuml.Main --add-modules java.desktop --java-options "-Xmx512m"
set "RESULT=%ERRORLEVEL%"
del "%STAGE%\ProPlantUML.jar"
rmdir "%STAGE%"
if not "%RESULT%"=="0" (
  echo Build failed.
  if not "%~1"=="test" pause
  exit /b 1
)
echo Ready. Copy the entire ProPlantUML folder to the destination PC.
if not "%~1"=="test" pause
