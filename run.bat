@echo off
setlocal
rem Launches Sergi's Beach Resort from target\sergis-resort.jar.
rem Finds a JDK 17 even when JAVA_HOME and PATH are not configured.

set "JAR=%~dp0target\sergis-resort.jar"

if not exist "%JAR%" (
  echo target\sergis-resort.jar was not found.
  echo Build it first:  mvnw.cmd package
  pause
  exit /b 1
)

if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" goto launch

set "JAVA_HOME="
for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-17*") do set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME for /d %%D in ("C:\Program Files\Java\jdk-17*") do set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME for /d %%D in ("C:\Program Files\Microsoft\jdk-17*") do set "JAVA_HOME=%%~fD"

if not defined JAVA_HOME (
  echo No JDK 17 found.
  echo Install one from https://adoptium.net, then run this file again.
  pause
  exit /b 1
)

:launch
echo Starting with %JAVA_HOME%
start "" "%JAVA_HOME%\bin\javaw.exe" -jar "%JAR%"
exit /b 0
