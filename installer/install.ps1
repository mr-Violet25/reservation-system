# Installs Sergi's Beach Resort for the current Windows user. No administrator rights needed.
#
#   installer\install.bat
#   installer\install.bat -InstallDir "D:\Apps\Sergi Resort"
#   installer\install.bat -NoDatabasePrompt -DbPassword "..." -NoDatabaseCheck
#
# Everything goes into %LOCALAPPDATA%\Programs\Sergi Resort. Running it again updates in
# place and keeps the existing db.properties. The installer never touches MySQL: the schema
# is copied to <install>\sql for a MySQL administrator to apply.

[CmdletBinding()]
param(
    [string]$InstallDir = (Join-Path $env:LOCALAPPDATA 'Programs\Sergi Resort'),
    [switch]$NoShortcuts,
    [switch]$NoRegistry,
    [string]$DbHost = '127.0.0.1',
    [int]$DbPort = 3306,
    [string]$DbName = 'sergis_resort',
    [string]$DbUser = 'sergis_app',
    [string]$DbPassword,
    [switch]$NoDatabasePrompt,
    [switch]$NoDatabaseCheck,
    [switch]$ConfigureDatabase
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

# Java Properties files are ISO-8859-1 with backslash escapes, so anything outside plain
# ASCII is written as a \uXXXX escape and backslashes are doubled.
function Format-PropertyValue([string]$Value) {
    $builder = New-Object System.Text.StringBuilder
    foreach ($character in $Value.ToCharArray()) {
        $code = [int]$character
        if ($character -eq '\') {
            [void]$builder.Append('\\')
        } elseif ($code -lt 32 -or $code -gt 126) {
            [void]$builder.AppendFormat('\u{0:x4}', $code)
        } else {
            [void]$builder.Append($character)
        }
    }
    return $builder.ToString()
}

Write-Host ''
Write-Host "Installing $appName" -ForegroundColor Cyan
Write-Host "  folder: $InstallDir"

# --- Java 17 or newer -------------------------------------------------------
$findJava = Join-Path $PSScriptRoot 'find-java.ps1'
if (-not (Test-Path -LiteralPath $findJava)) {
    Stop-Install 'installer\find-java.ps1 is missing. Run the installer from a full copy of the project.'
}
$javaw = (& powershell.exe -NoProfile -ExecutionPolicy Bypass -File $findJava 2>$null |
    Select-Object -First 1)
if (-not $javaw) {
    Stop-Install 'Java 17 or newer was not found. Install Temurin 17 from https://adoptium.net, then run install.bat again.'
}
Write-Host "  Java:   $javaw"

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
foreach ($file in @('launcher.bat', 'launcher.vbs', 'find-java.ps1', 'uninstall.ps1', 'uninstall.bat')) {
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot $file) -Destination (Join-Path $InstallDir $file) -Force
}
foreach ($file in @('db.properties.example', 'README.md')) {
    $source = Join-Path $repoRoot $file
    if (Test-Path -LiteralPath $source) {
        Copy-Item -LiteralPath $source -Destination (Join-Path $InstallDir $file) -Force
    }
}
$sqlSource = Join-Path $repoRoot 'sql'
if (Test-Path -LiteralPath $sqlSource) {
    $sqlDest = Join-Path $InstallDir 'sql'
    New-Item -ItemType Directory -Force -Path $sqlDest | Out-Null
    Copy-Item -Path (Join-Path $sqlSource '*') -Destination $sqlDest -Recurse -Force
}
Set-Content -LiteralPath (Join-Path $InstallDir 'version.txt') -Value "$appName $version" -Encoding UTF8
New-Item -ItemType Directory -Force -Path (Join-Path $InstallDir 'logs') | Out-Null
Write-Host "  files:  application $version installed"

# --- Database configuration -------------------------------------------------
$configPath = Join-Path $InstallDir 'db.properties'
$writeConfig = $true
if ((Test-Path -LiteralPath $configPath) -and -not $ConfigureDatabase) {
    $writeConfig = $false
    Write-Host '  config: existing db.properties kept'
}

if ($writeConfig) {
    if (-not $NoDatabasePrompt) {
        Write-Host ''
        Write-Host 'Database connection (stored beside the application)'
        $answer = Read-Host "  host [$DbHost]"
        if (-not [string]::IsNullOrWhiteSpace($answer)) { $DbHost = $answer.Trim() }
        $answer = Read-Host "  port [$DbPort]"
        if (-not [string]::IsNullOrWhiteSpace($answer)) { $DbPort = [int]$answer }
        $answer = Read-Host "  database [$DbName]"
        if (-not [string]::IsNullOrWhiteSpace($answer)) { $DbName = $answer.Trim() }
        $answer = Read-Host "  user [$DbUser]"
        if (-not [string]::IsNullOrWhiteSpace($answer)) { $DbUser = $answer.Trim() }
        while (-not $DbPassword) {
            $secure = Read-Host "  password for $DbUser" -AsSecureString
            $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
            try {
                $DbPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
            } finally {
                [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
            }
            if (-not $DbPassword) {
                Write-Host '  a password is required for the application account' -ForegroundColor Yellow
            }
        }
    } elseif ([string]::IsNullOrWhiteSpace($DbPassword)) {
        Stop-Install 'No db.properties exists yet, so -DbPassword is required with -NoDatabasePrompt.'
    }

    if ($DbPort -lt 1 -or $DbPort -gt 65535) {
        Stop-Install 'The database port must be between 1 and 65535.'
    }

    $url = "jdbc:mysql://${DbHost}:${DbPort}/${DbName}" +
        '?useUnicode=true&characterEncoding=UTF-8&allowPublicKeyRetrieval=true' +
        '&useSSL=false&serverTimezone=Asia/Manila'
    $urlValue = Format-PropertyValue $url
    $userValue = Format-PropertyValue $DbUser
    $passwordValue = Format-PropertyValue $DbPassword
    $configText = "# Written by the installer. Do not commit this file.`r`n" +
        "db.url=$urlValue`r`ndb.username=$userValue`r`ndb.password=$passwordValue"
    Set-Content -LiteralPath $configPath -Value $configText -Encoding ASCII
    Write-Host "  config: $configPath"

    if (-not $NoDatabaseCheck) {
        try {
            $reachable = Test-NetConnection -ComputerName $DbHost -Port $DbPort `
                -InformationLevel Quiet -WarningAction SilentlyContinue
        } catch {
            $reachable = $true
        }
        if ($reachable) {
            Write-Host "  mysql:  ${DbHost}:$DbPort reachable"
        } else {
            Write-Host "  warn:   nothing is listening on ${DbHost}:$DbPort" -ForegroundColor Yellow
        }
    }
}

if (Test-Path -LiteralPath $sqlSource) {
    Write-Host '  sql:    schema and migrations copied for the MySQL administrator'
}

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
    # Point Settings > Apps at PowerShell directly: Windows cannot launch a .bat via
    # CreateProcess, so a bare uninstall.bat path fails with "file not found".
    $uninstallCommand = 'powershell.exe -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "' + (Join-Path $InstallDir 'uninstall.ps1') + '"'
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
Write-Host 'Installed. Open the console from the Start Menu shortcut.' -ForegroundColor Green
Write-Host "Database settings: $configPath"
Write-Host 'For a new database, a MySQL administrator applies the schema once:'
Write-Host "  mysql -u root -p < `"$InstallDir\sql\V1__schema.sql`""
Write-Host '  (then V3, V4, V5 and V6 once each, in order)'
