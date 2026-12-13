# dev-watch.ps1
# Watches src/ and pom.xml; when a Java/source file changes it rebuilds the jar and
# restarts the app automatically. Run with:  powershell -File dev-watch.ps1
# Stop with Ctrl+C.

$ErrorActionPreference = "Continue"
$root = $PSScriptRoot
if (-not $root) { $root = (Get-Location).Path }

# Resolve Java 17+
$javaHome = $env:JAVA_HOME
if (-not $javaHome -or -not (Test-Path "$javaHome\bin\java.exe")) {
    try {
        $javaHome = & "$root\installer\find-java.ps1" -JdkHome 2>$null
    } catch { $javaHome = $null }
}
if (-not $javaHome -or -not (Test-Path "$javaHome\bin\java.exe")) {
    Write-Host "Java 17+ not found. Install from https://adoptium.net" -ForegroundColor Red
    exit 1
}
$javaExe = "$javaHome\bin\javaw.exe"
$mvn = "$env:USERPROFILE\.m2\wrapper\dists\apache-maven-3.9.16\0daed3be3ebd1c706f0e69e8b07c6b73f5cc4ea3dfce72a8d0ec2e849ca2ddb0\bin\mvn.cmd"
if (-not (Test-Path $mvn)) {
    # fall back to any mvn on PATH
    $mvn = (Get-Command mvn -ErrorAction SilentlyContinue).Source
}
if (-not $mvn) { Write-Host "Maven not found." -ForegroundColor Red; exit 1 }

$config = "$root\src\main\resources\db.properties"
$jar = "$root\target\sergis-resort.jar"

function Start-App {
    if (-not (Test-Path $config)) { Write-Host "Missing db.properties" -ForegroundColor Red; return }
    Write-Host "Starting app..." -ForegroundColor Cyan
    Start-Process -FilePath $javaExe -ArgumentList "-Dresort.config=$config","-jar",$jar | Out-Null
}

function Stop-App {
    Get-Process javaw -ErrorAction SilentlyContinue | Where-Object {
        try { $_.MainModule.FileName -eq $javaExe } catch { $false }
    } | Stop-Process -Force -ErrorAction SilentlyContinue
    # fallback: kill any javaw whose command line contains our jar
    Get-CimInstance Win32_Process -Filter "Name='javaw.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -like "*sergis-resort.jar*" } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
}

function Rebuild {
    Write-Host "`n=== Rebuilding ===" -ForegroundColor Yellow
    Push-Location $root
    & $mvn -o -Dmaven.test.skip=true package 2>&1 | Tee-Object -FilePath "$root\logs\dev-build.log" | Select-Object -Last 20
    $ok = ($LASTEXITCODE -eq 0)
    Pop-Location
    if (-not $ok) { Write-Host "BUILD FAILED - app not restarted." -ForegroundColor Red; return $false }
    Write-Host "BUILD OK" -ForegroundColor Green
    return $true
}

# Initial build + start
if (-not (Test-Path $jar)) { if (-not (Rebuild)) { exit 1 } }
Start-App

# Watcher
$watcher = New-Object System.IO.FileSystemWatcher
$watcher.Path = "$root\src"
$watcher.IncludeSubdirectories = $true
$watcher.NotifyFilter = [System.IO.NotifyFilters]::LastWrite -bor [System.IO.NotifyFilters]::FileName -bor [System.IO.NotifyFilters]::DirectoryName
$watcher.EnableRaisingEvents = $true

$pomWatcher = New-Object System.IO.FileSystemWatcher
$pomWatcher.Path = $root
$pomWatcher.Filter = "pom.xml"
$pomWatcher.NotifyFilter = [System.IO.NotifyFilters]::LastWrite
$pomWatcher.EnableRaisingEvents = $true

$script:lastBuild = [DateTime]::MinValue
$debounceMs = 2000

$action = {
    $now = Get-Date
    if (($now - $script:lastBuild).TotalMilliseconds -lt $debounceMs) { return }
    $script:lastBuild = $now
    Start-Sleep -Milliseconds $debounceMs
    if (Rebuild) { Stop-App; Start-Sleep -Milliseconds 1000; Start-App }
}

Register-ObjectEvent $watcher "Changed" -Action $action | Out-Null
Register-ObjectEvent $watcher "Created" -Action $action | Out-Null
Register-ObjectEvent $watcher "Renamed" -Action $action | Out-Null
Register-ObjectEvent $pomWatcher "Changed" -Action $action | Out-Null

Write-Host "Watching for changes in src/ and pom.xml ... (Ctrl+C to stop)" -ForegroundColor Green
try {
    while ($true) { Start-Sleep -Seconds 1 }
} finally {
    $watcher.EnableRaisingEvents = $false
    $pomWatcher.EnableRaisingEvents = $false
}