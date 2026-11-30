@echo off
setlocal EnableExtensions
title Sergi's Beach Resort

rem One-click start: brings XAMPP MySQL up if it is down, then opens the app.
rem Safe to run when MySQL is already running - it only checks port 3306.

set "ROOT=%~dp0"

rem Find XAMPP's MySQL server: XAMPP variable first, then the usual folders.
set "MYSQLD="
if defined XAMPP if exist "%XAMPP%\mysql\bin\mysqld.exe" set "MYSQLD=%XAMPP%\mysql\bin\mysqld.exe"
if not defined MYSQLD if exist "C:\xampp\mysql\bin\mysqld.exe" set "MYSQLD=C:\xampp\mysql\bin\mysqld.exe"
if not defined MYSQLD if exist "D:\xampp\mysql\bin\mysqld.exe" set "MYSQLD=D:\xampp\mysql\bin\mysqld.exe"
if not defined MYSQLD if exist "C:\Program Files\xampp\mysql\bin\mysqld.exe" set "MYSQLD=C:\Program Files\xampp\mysql\bin\mysqld.exe"
set "MYINI="
if defined MYSQLD set "MYINI=%MYSQLD:\bin\mysqld.exe=\bin\my.ini%"

call :port_open
if "%PORT_OPEN%"=="1" (
  echo MySQL is already running.
  goto app
)

echo MySQL is not running - starting it from XAMPP...
if not defined MYSQLD (
  echo ERROR: XAMPP MySQL was not found in the usual folders.
  echo Start MySQL yourself from the XAMPP Control Panel, then run this again.
  pause
  exit /b 1
)

start "MySQL (XAMPP)" /min "%MYSQLD%" --defaults-file="%MYINI%" --standalone

set /a tries=0
:wait
call :port_open
if "%PORT_OPEN%"=="1" goto started
set /a tries+=1
if %tries% GEQ 60 (
  echo ERROR: MySQL did not start within 60 seconds.
  echo Open the XAMPP Control Panel, start MySQL and check its log.
  pause
  exit /b 1
)
rem ping is used instead of timeout so the wait also works from Git Bash
ping -n 2 127.0.0.1 >nul
goto wait

:started
echo MySQL is accepting connections on port 3306.

:app
call "%ROOT%run.bat"
exit /b 0

:port_open
set "PORT_OPEN=0"
for /f "delims=" %%L in ('netstat -an ^| findstr /c:":3306 " ^| findstr /i "LISTENING"') do set "PORT_OPEN=1"
exit /b 0
