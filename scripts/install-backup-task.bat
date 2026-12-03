@echo off
rem Registers a Windows scheduled task that runs scripts\backup-daily.bat every day.
rem Run once, as the Windows user that owns the project folder:
rem   scripts\install-backup-task.bat
rem Change BACKUP_TIME below if 23:30 does not suit the resort's closing time.

setlocal
set BACKUP_TIME=23:30
set TASK_NAME=Sergi's Resort daily backup
set SCRIPT=%~dp0backup-daily.bat

if not exist "%~dp0backup.env" (
  echo Create scripts\backup.env first, using scripts\backup.env.example as the template.
  exit /b 1
)

schtasks /Create /F /SC DAILY /ST %BACKUP_TIME% /TN "%TASK_NAME%" ^
  /TR "cmd /c \"\"%SCRIPT%\"\""
if errorlevel 1 (
  echo Could not register the task. Run this file by right-clicking and choosing
  echo "Run as administrator".
  exit /b 1
)

echo Scheduled "%TASK_NAME%" daily at %BACKUP_TIME%.
echo Logs go to logs\backup.log; dumps go to backups\ or BACKUP_DIR.
echo Test it now with: schtasks /Run /TN "%TASK_NAME%"
