# Installs Sergi's Beach Resort for the current Windows user. No administrator rights needed.
#
#   installer\install.bat
#
# Everything goes into %LOCALAPPDATA%\Programs\Sergi Resort. Running it again updates in place.
# The database is not touched: apply sql\V1 (and the later migrations) first.

[CmdletBinding()]
param(
    [string]$InstallDir = (Join-Path $env:LOCALAPPDATA 'Programs\Sergi Resort'),
    [switch]$NoShortcuts,
    [switch]$NoRegistry
)

$ErrorActionPreference = 'Stop'
$InstallDir = [System.IO.Path]::GetFullPath($InstallDir)
$appName = "Sergi's Beach Resort"
$repoRoot = Split-Path -Parent $PSScriptRoot
$jarSource = Join-Path $repoRoot 'target\sergis-resort.jar'
$iconSource = Join-Path $repoRoot 'assets\resort.ico'

function Stop-Install([string]$Message) {
    Write-Host ''
    Write-Host "ERROR: $Message" -ForegroundColor Red
    exit 1
}

Write-Host ''
Write-Host "Installing $appName" -ForegroundColor Cyan
Write-Host "  folder: $InstallDir"

# --- Java 17 or newer -------------------------------------------------------
$candidates = @()
if ($env:JAVA_HOME) { $candidates += (Join-Path $env:JAVA_HOME 'bin\javaw.exe') }
foreach ($base in @(
        (Join-Path $env:ProgramFiles 'Eclipse Adoptium'),
        (Join-Path $env:ProgramFiles 'Java'),
        (Join-Path $env:ProgramFiles 'Microsoft'),
        (Join-Path $env:LOCALAPPDATA 'Programs\Eclipse Adoptium'))) {
    if (Test-Path -LiteralPath $base) {
        $jdk = Get-ChildItem -LiteralPath $base -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending | Select-Object -First 1
        if ($jdk) { $candidates += (Join-Path $jdk.FullName 'bin\javaw.exe') }
    }
}
$onPath = Get-Command java.exe -ErrorAction SilentlyContinue
if ($onPath) { $candidates += ($onPath.Source -replace 'java\.exe$', 'javaw.exe') }

$javaw = $null
foreach ($candidate in $candidates) {
    if (-not (Test-Path -LiteralPath $candidate)) { continue }
    $javaExe = $candidate -replace 'javaw\.exe$', 'java.exe'
    # Windows PowerShell turns a native program's stderr banner into an error record, and
    # with ErrorActionPreference = Stop that would abort a perfectly good installer.
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $versionText = (& $javaExe -version 2>&1 | Out-String)
    $ErrorActionPreference = $previousPreference
    if ($versionText -match 'version "(?<major>\d+)') {
        if ([int]$Matches['major'] -ge 17) {
            $javaw = $candidate
            Write-Host "  Java:   $candidate"
            break
        }
    }
}
if (-not $javaw) {
    Stop-Install 'Java 17 or newer was not found. Install Temurin 17 from https://adoptium.net, then run install.bat again.'
}

# --- Application jar --------------------------------------------------------
if (-not (Test-Path -LiteralPath $jarSource)) {
    $mvnw = Join-Path $repoRoot 'mvnw.cmd'
    if (Test-Path -LiteralPath $mvnw) {
        Write-Host '  building target\sergis-resort.jar first...'
        Push-Location $repoRoot
        try {
            & $mvnw -q -DskipTests package
            if ($LASTEXITCODE -ne 0) {
                Stop-Install 'The Maven build failed. Read the output above, fix it and run the installer again.'
            }
        } finally {
            Pop-Location
        }
    }
}
if (-not (Test-Path -LiteralPath $jarSource)) {
    Stop-Install 'target\sergis-resort.jar is missing. Build it with "mvnw.cmd package", then run the installer again.'
}
if (-not (Test-Path -LiteralPath $iconSource)) {
    Stop-Install 'assets\resort.ico is missing. Run the installer from a full copy of the project.'
}

$version = '1.0.0'
$pom = Join-Path $repoRoot 'pom.xml'
if (Test-Path -LiteralPath $pom) {
    $pomText = Get-Content -LiteralPath $pom -Raw
    if ($pomText -match '<version>([^<]+)</version>') { $version = $Matches[1] }
}

# --- Files ------------------------------------------------------------------
New-Item -ItemType Directory -Force -Path $InstallDir | Out-Null
$jarDest = Join-Path $InstallDir 'sergis-resort.jar'
Copy-Item -LiteralPath $jarSource -Destination $jarDest -Force
Copy-Item -LiteralPath $iconSource -Destination (Join-Path $InstallDir 'resort.ico') -Force
foreach ($file in @('launcher.bat', 'launcher.vbs')) {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot $file) -Destination (Join-Path $InstallDir $file) -Force
}
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'uninstall.ps1') -Destination (Join-Path $InstallDir 'uninstall.ps1') -Force
Set-Content -LiteralPath (Join-Path $InstallDir 'version.txt') -Value "$appName $version" -Encoding UTF8
New-Item -ItemType Directory -Force -Path (Join-Path $InstallDir 'logs') | Out-Null
Write-Host "  files:  application $version installed"

# --- Shortcuts --------------------------------------------------------------
$icon = Join-Path $InstallDir 'resort.ico'
$launcher = Join-Path $InstallDir 'launcher.vbs'
if (-not $NoShortcuts) {
    $shell = New-Object -ComObject WScript.Shell
    $shortcutPaths = @(
        (Join-Path ([Environment]::GetFolderPath('Desktop')) "$appName.lnk"),
        (Join-Path ([Environment]::GetFolderPath('Programs')) "$appName.lnk")
    )
    foreach ($path in $shortcutPaths) {
        $shortcut = $shell.CreateShortcut($path)
        $shortcut.TargetPath = (Join-Path $env:WINDIR 'System32\wscript.exe')
        $shortcut.Arguments = '"' + $launcher + '"'
        $shortcut.WorkingDirectory = $InstallDir
        $shortcut.IconLocation = "$icon,0"
        $shortcut.Description = 'Reservation console for the front desk'
        $shortcut.Save()
    }
    Write-Host '  links:  desktop and Start Menu'
}

# --- Apps & features entry --------------------------------------------------
if (-not $NoRegistry) {
    $key = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\SergisResort'
    New-Item -Path $key -Force | Out-Null
    $uninstallCommand = 'powershell.exe -NoProfile -ExecutionPolicy Bypass -File "' +
        (Join-Path $InstallDir 'uninstall.ps1') + '"'
    $sizeKb = [int]((Get-Item -LiteralPath $jarDest).Length / 1KB)
    $textValues = @{
        DisplayName     = $appName
        DisplayVersion  = $version
        Publisher       = "Sergi's Beach Resort and Hotel"
        InstallLocation = $InstallDir
        DisplayIcon     = "$icon,0"
        UninstallString = $uninstallCommand
    }
    foreach ($name in $textValues.Keys) {
        New-ItemProperty -Path $key -Name $name -Value $textValues[$name] -PropertyType String -Force | Out-Null
    }
    $numberValues = @{ NoModify = 1; NoRepair = 1; EstimatedSize = $sizeKb }
    foreach ($name in $numberValues.Keys) {
        New-ItemProperty -Path $key -Name $name -Value $numberValues[$name] -PropertyType DWord -Force | Out-Null
    }
    Write-Host '  entry:  Settings > Apps > Installed apps'
}

Write-Host ''
Write-Host "Installed. Open the console from the Start Menu shortcut." -ForegroundColor Green
Write-Host 'MySQL must be running, and the database must already have the schema'
Write-Host '(sql\V1, then the later migrations including sql\V6).'
