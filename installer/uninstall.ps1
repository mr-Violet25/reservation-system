# Removes the per-user installation: shortcuts, the Apps & features entry and the folder.
# Run from Settings > Apps > Installed apps, or: installer\uninstall.ps1

[CmdletBinding()]
param(
    [switch]$Quiet
)

$ErrorActionPreference = 'Stop'
$appName = "Sergi's Beach Resort"
$installDir = $PSScriptRoot

# This script is copied into the install folder. Refuse to run anywhere that is not one,
# so running it from the project's installer folder cannot delete the project.
if (-not (Test-Path -LiteralPath (Join-Path $installDir 'sergis-resort.jar')) -or
    -not (Test-Path -LiteralPath (Join-Path $installDir 'launcher.bat'))) {
    Write-Host 'This folder is not an installed copy of the console, so nothing was removed.'
    exit 1
}

if (-not $Quiet) {
    Add-Type -AssemblyName PresentationFramework
    $answer = [System.Windows.MessageBox]::Show(
        "Remove $appName from this computer?`n`nThe database and its data are not touched.",
        'Uninstall', 'YesNo', 'Question')
    if ($answer -ne 'Yes') { exit 0 }
}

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
$command = 'timeout /t 2 >nul & rmdir /s /q "' + $installDir + '"'
Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', $command -WindowStyle Hidden
Write-Host "$appName was removed. The database and its data are unchanged."
