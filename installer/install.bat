@echo off
setlocal
rem Installs Sergi's Beach Resort for the current Windows user.
rem Optional: install.bat -InstallDir "D:\Apps\Sergi Resort"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install.ps1" %*
if errorlevel 1 pause
endlocal
