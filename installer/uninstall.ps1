# Removes the per-user installation: shortcuts, the Apps & features entry and the folder.
# Run from Settings > Apps > Installed apps, or from an installed copy:
#   powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%LOCALAPPDATA%\Programs\Sergi Resort\uninstall.ps1"
# To target a specific folder: uninstall.ps1 -InstallDir "C:\Apps\Sergi Resort"

[CmdletBinding()]
param(
    [string]$InstallDir,
    [switch]$Quiet
)

$ErrorActionPreference = 'Continue'

if ([string]::IsNullOrWhiteSpace($InstallDir)) {
    $InstallDir = $PSScriptRoot
}
try {
    $InstallDir = [System.IO.Path]::GetFullPath($InstallDir)
} catch {
    Write-Host "Invalid install folder: $InstallDir" -ForegroundColor Red
    exit 1
}

$appName = "Sergi's Beach Resort"

# This script is copied into the install folder. Refuse to run anywhere that is not one,
# so running it from the project's installer folder cannot delete the project.
if (-not (Test-Path -LiteralPath (Join-Path $InstallDir 'sergis-resort.jar')) -or
    -not (Test-Path -LiteralPath (Join-Path $InstallDir 'launcher.bat'))) {
    Write-Host 'This folder is not an installed copy of the console, so nothing was removed.' -ForegroundColor Yellow
    $default = Join-Path $env:LOCALAPPDATA 'Programs\Sergi Resort'
    if (Test-Path -LiteralPath (Join-Path $default 'uninstall.ps1')) {
        Write-Host ''
        Write-Host "Uninstall the installed copy instead:" -ForegroundColor Cyan
        Write-Host "  powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$default\uninstall.ps1`""
    }
    exit 1
}

if (-not $Quiet) {
    $confirmed = $true
    try {
        Add-Type -AssemblyName PresentationFramework -ErrorAction Stop
        $answer = [System.Windows.MessageBox]::Show(
            "Remove $appName from this computer?`n`nThe database and its data are not touched.",
            'Uninstall', 'YesNo', 'Question')
        $confirmed = ($answer -eq 'Yes')
    } catch {
        # No GUI framework available (or no interactive desktop): fall back to a
        # WScript popup, and if that also fails, proceed without prompting so the
        # uninstaller never blocks waiting on a hidden console.
        try {
            $shell = New-Object -ComObject WScript.Shell
            $answer = $shell.Popup("Remove $appName from this computer?`n`nThe database and its data are not touched.", 0, 'Uninstall', 36)
            $confirmed = ($answer -eq 6)
        } catch {
            $confirmed = $true
        }
    }
    if (-not $confirmed) { exit 0 }
}

# Stop any running instance that is using this install folder.
foreach ($processName in @('javaw.exe', 'java.exe', 'wscript.exe')) {
    try {
        Get-CimInstance Win32_Process -Filter "Name='$processName'" -ErrorAction SilentlyContinue |
            Where-Object { $_.CommandLine -and $_.CommandLine -like "*$InstallDir*" } |
            ForEach-Object {
                try { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue } catch { }
            }
    } catch { }
}
Start-Sleep -Milliseconds 750

$shortcuts = @(
    (Join-Path ([Environment]::GetFolderPath('Desktop')) "$appName.lnk"),
    (Join-Path ([Environment]::GetFolderPath('Programs')) "$appName.lnk")
)
foreach ($path in $shortcuts) {
    if (Test-Path -LiteralPath $path) {
        Remove-Item -LiteralPath $path -Force -ErrorAction SilentlyContinue
    }
}
Remove-Item -Path 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\SergisResort' `
    -Recurse -Force -ErrorAction SilentlyContinue

# The script lives inside the folder it removes, so let a detached process do the delete.
Set-Location $env:TEMP
$command = 'timeout /t 2 >nul & for /l %i in (1,1,10) do (rmdir /s /q "' + $InstallDir + '" && exit /b 0) & timeout /t 1 >nul'
Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', $command -WindowStyle Hidden
Write-Host "$appName was removed. The database and its data are unchanged."
