@echo off
rem Dumps sergis_resort to backups\sergis_resort-YYYYmmdd-HHMMSS.sql.
rem
rem Settings come from the environment so nothing secret lives in the repo:
rem   DB_HOST (127.0.0.1)  DB_PORT (3306)  DB_NAME (sergis_resort)  DB_USER (sergis_app)
rem   MYSQLDUMP  full path to mysqldump.exe when it is not on PATH
rem              (XAMPP: C:\xampp\mysql\bin\mysqldump.exe)
rem   MYSQL_PWD  password for unattended runs; without it mysqldump prompts.
setlocal

if "%DB_HOST%"=="" set DB_HOST=127.0.0.1
if "%DB_PORT%"=="" set DB_PORT=3306
if "%DB_NAME%"=="" set DB_NAME=sergis_resort
if "%DB_USER%"=="" set DB_USER=sergis_app
if "%MYSQLDUMP%"=="" set MYSQLDUMP=mysqldump
if "%OUT_DIR%"=="" set OUT_DIR=backups

if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"

for /f %%I in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd-HHmmss"') do set STAMP=%%I
set TARGET=%OUT_DIR%\%DB_NAME%-%STAMP%.sql

rem -p always prompts, so only pass it when there is no MYSQL_PWD to use.
set AUTH=--user=%DB_USER%
if "%MYSQL_PWD%"=="" set AUTH=%AUTH% -p

"%MYSQLDUMP%" --host=%DB_HOST% --port=%DB_PORT% --protocol=TCP ^
  --single-transaction --routines --triggers --default-character-set=utf8mb4 ^
  --result-file="%TARGET%" %AUTH% %DB_NAME%

if errorlevel 1 (
  echo Backup FAILED.
  exit /b 1
)
echo Backup written to %TARGET%
