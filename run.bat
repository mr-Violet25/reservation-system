@echo off
setlocal EnableExtensions
rem Launches Sergi's Beach Resort from target\sergis-resort.jar.
rem If src\main or pom.xml changed after the last build it rebuilds first, so the app
rem never runs code older than what is on disk.
rem Finds a JDK 17 even when JAVA_HOME and PATH are not configured.

set "ROOT=%~dp0"
set "JAR=%ROOT%target\sergis-resort.jar"
set "CONFIG=%ROOT%src\main\resources\db.properties"

if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" goto check

set "JAVA_HOME="
for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-17*") do set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME for /d %%D in ("C:\Program Files\Java\jdk-17*") do set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME for /d %%D in ("C:\Program Files\Microsoft\jdk-17*") do set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME for /d %%D in ("%USERPROFILE%\tools\jdk-17*") do set "JAVA_HOME=%%~fD"

if not defined JAVA_HOME (
  echo No JDK 17 found.
  echo Install one from https://adoptium.net, then run this file again.
  pause
  exit /b 1
)

:check
call :needs_build
if not defined STALE goto launch
call :build
if errorlevel 1 exit /b 1

:launch
if not exist "%CONFIG%" (
  echo Missing src\main\resources\db.properties.
  echo Copy db.properties.example to that path and fill in the database password.
  pause
  exit /b 1
)
echo Starting with %JAVA_HOME%
start "" "%JAVA_HOME%\bin\javaw.exe" "-Dresort.config=%CONFIG%" -jar "%JAR%"
exit /b 0

rem --- Staleness check -------------------------------------------------------
rem Sets STALE to a reason when the jar needs rebuilding, leaves it empty otherwise.
rem The PowerShell exit codes are 0 = stale, 1 = up to date, 2 = check failed;
rem a failed check rebuilds rather than risk starting old code.

:needs_build
set "STALE="
if not exist "%JAR%" (
  set "STALE=target\sergis-resort.jar has not been built yet."
  exit /b 0
)
powershell -NoProfile -ExecutionPolicy Bypass -Command "try { $root = '%ROOT%'; $jar = Get-Item -LiteralPath (Join-Path $root 'target\sergis-resort.jar'); $newer = Get-ChildItem -LiteralPath (Join-Path $root 'src\main') -Recurse -File | Where-Object { $_.LastWriteTimeUtc -gt $jar.LastWriteTimeUtc } | Select-Object -First 1; if (-not $newer -and (Get-Item -LiteralPath (Join-Path $root 'pom.xml')).LastWriteTimeUtc -gt $jar.LastWriteTimeUtc) { $newer = $true }; if ($newer) { exit 0 } else { exit 1 } } catch { exit 2 }"
if errorlevel 2 (
  set "STALE=Could not compare the sources with the jar."
  exit /b 0
)
if not errorlevel 1 set "STALE=Sources changed since the last build."
exit /b 0

rem --- Build -----------------------------------------------------------------

:build
echo %STALE%
echo Rebuilding target\sergis-resort.jar. Tests are skipped for a fast start.
pushd "%ROOT%"
call mvnw.cmd -Dmaven.test.skip=true package
if errorlevel 1 goto build_failed
popd
echo Build finished.
exit /b 0

:build_failed
popd
echo.
echo The build failed, so the old jar was not started.
echo Read the Maven output above for the cause. If the app is already running,
echo close it first: Windows locks target\sergis-resort.jar while it is open.
pause
exit /b 1
