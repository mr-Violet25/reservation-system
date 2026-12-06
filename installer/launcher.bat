@echo off
setlocal EnableExtensions
title Sergi's Beach Resort
rem Installed launcher: finds a JDK 17 and starts the console without a console window.
pushd "%~dp0"

if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" goto launch
for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-17*") do set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME for /d %%D in ("%ProgramFiles%\Java\jdk-17*") do set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME for /d %%D in ("%ProgramFiles%\Microsoft\jdk-17*") do set "JAVA_HOME=%%~fD"
if not defined JAVA_HOME for /d %%D in ("%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-17*") do set "JAVA_HOME=%%~fD"

if not defined JAVA_HOME (
  echo Java 17 was not found. Install it from https://adoptium.net.
  powershell -NoProfile -Command "Add-Type -AssemblyName PresentationFramework; [System.Windows.MessageBox]::Show('Java 17 was not found. Install Temurin 17 from https://adoptium.net, then open the console again.','Sergi''s Beach Resort')" >nul 2>&1
  popd
  exit /b 1
)

:launch
start "" "%JAVA_HOME%\bin\javaw.exe" -jar "%~dp0sergis-resort.jar"
popd
exit /b 0
