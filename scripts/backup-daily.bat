@echo off
rem Unattended daily backup: dump, verify the file is not empty, delete old dumps.
rem
rem Reads scripts\backup.env when present (see scripts\backup.env.example), so the
rem password never appears on a scheduled task's command line.
rem Install the schedule with scripts\install-backup-task.bat.

setlocal EnableDelayedExpansion
set HERE=%~dp0
set ROOT=%HERE%..
set LOG=%ROOT%\logs\backup.log
if not exist "%ROOT%\logs" mkdir "%ROOT%\logs"

if exist "%HERE%backup.env" (
  for /f "usebackq eol=# tokens=1,* delims==" %%A in ("%HERE%backup.env") do (
    if not "%%A"=="" set "%%A=%%B"
  )
)

if "%DB_PASSWORD%"=="" (
  echo %DATE% %TIME% Backup skipped: DB_PASSWORD is not set in scripts\backup.env>>"%LOG%"
  exit /b 1
)
set MYSQL_PWD=%DB_PASSWORD%
if "%BACKUP_DIR%"=="" set OUT_DIR=%ROOT%\backups
if not "%BACKUP_DIR%"=="" set OUT_DIR=%BACKUP_DIR%
if "%RETENTION_DAYS%"=="" set RETENTION_DAYS=30

echo %DATE% %TIME% Starting backup>>"%LOG%"
call "%HERE%backup.bat" >>"%LOG%" 2>&1
if errorlevel 1 (
  echo %DATE% %TIME% Backup FAILED>>"%LOG%"
  exit /b 1
)

rem Newest dump: the one this run just wrote.
set NEWEST=
for /f "delims=" %%F in ('dir /b /o-d "%OUT_DIR%\%DB_NAME%-*.sql" 2^>nul') do (
  if not defined NEWEST set "NEWEST=%%F"
)
if not defined NEWEST (
  echo %DATE% %TIME% Backup FAILED: no dump was written>>"%LOG%"
  exit /b 1
)
for %%S in ("%OUT_DIR%\%NEWEST%") do set SIZE=%%~zS
if "%SIZE%"=="0" (
  echo %DATE% %TIME% Backup FAILED: %NEWEST% is empty>>"%LOG%"
  exit /b 1
)
echo %DATE% %TIME% Backup OK: %NEWEST% (%SIZE% bytes)>>"%LOG%"

rem Retention. forfiles is present on every supported Windows.
forfiles /p "%OUT_DIR%" /m "%DB_NAME%-*.sql" /d -%RETENTION_DAYS% /c "cmd /c del @path" >nul 2>&1
echo %DATE% %TIME% Removed dumps older than %RETENTION_DAYS% days>>"%LOG%"
exit /b 0
