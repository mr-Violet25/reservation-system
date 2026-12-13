# Shared MySQL and Apache helpers for install.ps1 and uninstall.ps1.
# Both scripts dot-source this file, so a copy travels with the installed program.
#
# Nothing here needs administrator rights: MySQL and Apache are expected to come from a
# normal per-user XAMPP install, and the scripts fall back to a MySQL client on PATH.

function Resolve-XamppRoot {
    $candidates = @()
    if ($env:XAMPP) { $candidates += $env:XAMPP }
    $candidates += 'C:\xampp', 'D:\xampp', 'E:\xampp'
    foreach ($base in @($env:ProgramFiles, ${env:ProgramFiles(x86)})) {
        if (-not [string]::IsNullOrWhiteSpace($base)) { $candidates += (Join-Path $base 'xampp') }
    }
    foreach ($candidate in $candidates) {
        if ([string]::IsNullOrWhiteSpace($candidate)) { continue }
        if (Test-Path -LiteralPath $candidate) { return $candidate }
    }
    return $null
}

function Resolve-MySqlExe {
    $candidates = @()
    $xampp = Resolve-XamppRoot
    if ($xampp) { $candidates += (Join-Path $xampp 'mysql\bin\mysql.exe') }
    $command = Get-Command mysql.exe -ErrorAction SilentlyContinue
    if ($command) { $candidates += $command.Source }
    if (-not [string]::IsNullOrWhiteSpace($env:ProgramFiles)) {
        $base = Join-Path $env:ProgramFiles 'MySQL'
        if (Test-Path -LiteralPath $base) {
            $candidates += @(Get-ChildItem -LiteralPath $base -Directory -Filter 'MySQL Server *' -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending |
                ForEach-Object { Join-Path $_.FullName 'bin\mysql.exe' })
        }
    }
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) { return $candidate }
    }
    return $null
}

function Resolve-MySqlServerExe {
    $candidates = @()
    $xampp = Resolve-XamppRoot
    if ($xampp) { $candidates += (Join-Path $xampp 'mysql\bin\mysqld.exe') }
    $command = Get-Command mysqld.exe -ErrorAction SilentlyContinue
    if ($command) { $candidates += $command.Source }
    if (-not [string]::IsNullOrWhiteSpace($env:ProgramFiles)) {
        $base = Join-Path $env:ProgramFiles 'MySQL'
        if (Test-Path -LiteralPath $base) {
            $candidates += @(Get-ChildItem -LiteralPath $base -Directory -Filter 'MySQL Server *' -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending |
                ForEach-Object { Join-Path $_.FullName 'bin\mysqld.exe' })
        }
    }
    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) { return $candidate }
    }
    return $null
}

function Resolve-ApacheExe {
    $xampp = Resolve-XamppRoot
    if ($xampp) {
        $httpd = Join-Path $xampp 'apache\bin\httpd.exe'
        if (Test-Path -LiteralPath $httpd) { return $httpd }
    }
    return $null
}

function Test-PortOpen {
    param([string]$ServerHost = '127.0.0.1', [int]$Port = 3306, [int]$TimeoutMs = 700)

    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect($ServerHost, $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) { return $false }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

# Returns running, started, missing or timeout.
function Start-MySqlServer {
    param([string]$ServerHost = '127.0.0.1', [int]$Port = 3306, [int]$TimeoutSeconds = 60)

    if (Test-PortOpen $ServerHost $Port) { return 'running' }
    $mysqld = Resolve-MySqlServerExe
    if (-not $mysqld) { return 'missing' }

    $arguments = @()
    $ini = Join-Path (Split-Path -Parent $mysqld) 'my.ini'
    if (Test-Path -LiteralPath $ini) { $arguments += ('--defaults-file=' + $ini) }
    $arguments += '--standalone'
    Start-Process -FilePath $mysqld -ArgumentList $arguments -WindowStyle Hidden | Out-Null

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-PortOpen $ServerHost $Port) { return 'started' }
        Start-Sleep -Milliseconds 500
    }
    return 'timeout'
}

# Returns running, started, missing or timeout. Only XAMPP's Apache is managed.
function Start-ApacheServer {
    param([int]$TimeoutSeconds = 30)

    if ((Test-PortOpen '127.0.0.1' 80) -or (Test-PortOpen '127.0.0.1' 443)) { return 'running' }
    $httpd = Resolve-ApacheExe
    if (-not $httpd) { return 'missing' }

    Start-Process -FilePath $httpd -WorkingDirectory (Split-Path -Parent $httpd) -WindowStyle Hidden | Out-Null

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-PortOpen '127.0.0.1' 80) { return 'started' }
        Start-Sleep -Milliseconds 500
    }
    return 'timeout'
}

# Runs mysql.exe with the password in MYSQL_PWD, so it never shows in the process list.
# SQL comes from -SqlFile (byte-for-byte, UTF-8) or -Query (written to a temp file).
# Returns @{ ExitCode; Output; Error }.
function Invoke-MySql {
    param(
        [Parameter(Mandatory = $true)][string]$User,
        [string]$Password = '',
        [string]$ServerHost = '127.0.0.1',
        [int]$Port = 3306,
        [string]$Database = '',
        [string]$SqlFile,
        [string]$Query,
        [switch]$SkipColumnNames
    )

    $client = Resolve-MySqlExe
    if (-not $client) {
        return @{ ExitCode = 127; Output = ''; Error = 'mysql.exe was not found (XAMPP or MySQL client).' }
    }

    $temporary = $false
    if (-not $SqlFile) {
        if (-not $Query) {
            return @{ ExitCode = 2; Output = ''; Error = 'No SQL was supplied.' }
        }
        $SqlFile = Join-Path $env:TEMP ('sergis-query-' + [guid]::NewGuid().ToString('N') + '.sql')
        [System.IO.File]::WriteAllText($SqlFile, $Query, (New-Object System.Text.UTF8Encoding($false)))
        $temporary = $true
    }

    $outputFile = Join-Path $env:TEMP ('sergis-out-' + [guid]::NewGuid().ToString('N') + '.txt')
    $errorFile = Join-Path $env:TEMP ('sergis-err-' + [guid]::NewGuid().ToString('N') + '.txt')
    $arguments = @(
        ('--host=' + $ServerHost),
        ('--port=' + $Port),
        '--protocol=TCP',
        ('--user=' + $User),
        '--default-character-set=utf8mb4',
        '--batch',
        '--connect-timeout=10'
    )
    if ($SkipColumnNames) { $arguments += '--skip-column-names' }
    if ($Database) { $arguments += $Database }

    $previousPassword = $env:MYSQL_PWD
    $env:MYSQL_PWD = $Password
    try {
        $process = Start-Process -FilePath $client -ArgumentList $arguments -NoNewWindow -Wait -PassThru `
            -RedirectStandardInput $SqlFile -RedirectStandardOutput $outputFile -RedirectStandardError $errorFile
        $result = @{
            ExitCode = $process.ExitCode
            Output   = (Get-Content -LiteralPath $outputFile -Raw -ErrorAction SilentlyContinue)
            Error    = (Get-Content -LiteralPath $errorFile -Raw -ErrorAction SilentlyContinue)
        }
    } finally {
        if ($null -eq $previousPassword) {
            Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
        } else {
            $env:MYSQL_PWD = $previousPassword
        }
        Remove-Item -LiteralPath $outputFile, $errorFile -Force -ErrorAction SilentlyContinue
        if ($temporary) { Remove-Item -LiteralPath $SqlFile -Force -ErrorAction SilentlyContinue }
    }
    return $result
}

# Quotes a string for a MySQL string literal (backslashes and quotes escaped).
function Format-SqlLiteral {
    param([string]$Value)
    if ($null -eq $Value) { $Value = '' }
    return "'" + $Value.Replace('\', '\\').Replace("'", "''") + "'"
}
