# Prints the path to a javaw.exe from Java 17 or newer, or exits 1.
# Shared by install.ps1, launcher.bat and run.bat so all agree on "Java installed".
# With -JdkHome, prints the JDK folder instead (run.bat needs JAVA_HOME for Maven).

param([switch]$JdkHome)

$ErrorActionPreference = 'Continue'

$candidates = @()
if ($env:JAVA_HOME) {
    $candidates += (Join-Path $env:JAVA_HOME 'bin\javaw.exe')
}

foreach ($base in @(
        (Join-Path $env:ProgramFiles 'Eclipse Adoptium'),
        (Join-Path $env:ProgramFiles 'Java'),
        (Join-Path $env:ProgramFiles 'Microsoft'),
        (Join-Path $env:LOCALAPPDATA 'Programs\Eclipse Adoptium'))) {
    if (Test-Path -LiteralPath $base) {
        $candidates += @(Get-ChildItem -LiteralPath $base -Directory -Filter 'jdk-*' -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            ForEach-Object { Join-Path $_.FullName 'bin\javaw.exe' })
    }
}

$command = Get-Command javaw.exe -ErrorAction SilentlyContinue
if ($command) { $candidates += $command.Source }
$command = Get-Command java.exe -ErrorAction SilentlyContinue
if ($command) { $candidates += ($command.Source -replace 'java\.exe$', 'javaw.exe') }

foreach ($candidate in $candidates) {
    if (-not (Test-Path -LiteralPath $candidate)) { continue }
    $javaExe = $candidate -replace 'javaw\.exe$', 'java.exe'

    # Windows PowerShell turns a native program's stderr banner into an error record.
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $versionText = (& $javaExe -version 2>&1 | Out-String)
    $ErrorActionPreference = $previousPreference

    if ($versionText -match 'version "(?<major>\d+)') {
        if ([int]$Matches['major'] -ge 17) {
            if ($JdkHome) {
                Write-Output (Split-Path (Split-Path $candidate -Parent) -Parent)
            } else {
                Write-Output $candidate
            }
            exit 0
        }
    }
}

exit 1
