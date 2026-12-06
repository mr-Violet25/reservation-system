@echo off
setlocal EnableExtensions
title Sergi's Beach Resort
rem Installed launcher: finds Java 17 or newer and starts the console without a console window.
pushd "%~dp0"

set "JAVA_EXE="
for /f "usebackq delims=" %%J in (`powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0find-java.ps1" 2^>nul`) do if not defined JAVA_EXE set "JAVA_EXE=%%J"

if not defined JAVA_EXE (
  echo Java 17 or newer was not found. Install it from https://adoptium.net.
  powershell -NoProfile -Command "Add-Type -AssemblyName PresentationFramework; [System.Windows.MessageBox]::Show('Java 17 or newer was not found. Install Temurin 17 from https://adoptium.net, then open the console again.','Sergi''s Beach Resort')" >nul 2>&1
  popd
  exit /b 1
)

start "" "%JAVA_EXE%" -jar "%~dp0sergis-resort.jar"
popd
exit /b 0
