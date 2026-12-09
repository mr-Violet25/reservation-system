@echo off
setlocal
rem Uninstalls Sergi's Beach Resort for the current Windows user.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0uninstall.ps1" %*
if errorlevel 1 pause
endlocal
