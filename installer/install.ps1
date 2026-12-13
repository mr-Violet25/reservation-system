# Installs Sergi's Beach Resort for the current Windows user. No administrator rights needed.
#
#   installer\install.bat
#   installer\install.bat -InstallDir "D:\Apps\Sergi Resort"
#   installer\install.bat -NoDatabasePrompt -DbPassword "..." -DbAdminPassword "..."
#
# Everything goes into %LOCALAPPDATA%\Programs\Sergi Resort. Running it again updates in
# place and keeps the existing db.properties.
#
# The installer brings the stack up: it starts XAMPP's MySQL when nothing is listening,
# creates the database and the application account as the MySQL administrator, applies
# sql\V1..V10 in order on a new database (rooms, settings, gallery and site content are
# seeded by those files), and starts XAMPP's Apache when it is installed.
# -NoDatabaseProvision and -NoApache skip the database and web server work.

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
    [switch]$ConfigureDatabase,
    [string]$DbAdminUser = 'root',
    [string]$DbAdminPassword,
    [switch]$NoDatabaseProvision,
    [switch]$NoApache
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

$mysqlHelper = Join-Path $PSScriptRoot 'mysql.ps1'
if (-not (Test-Path -LiteralPath $mysqlHelper)) {
    Stop-Install 'installer\mysql.ps1 is missing. Run the installer from a full copy of the project.'
}
. $mysqlHelper

# Creates the database and its application account as the MySQL administrator, then applies
# every migration once when the database is new. Returns ready, existing or skipped.
function Initialize-ResortDatabase {
    param(
        [string]$ServerHost,
        [int]$Port,
        [string]$Name,
        [string]$User,
        [string]$Password,
        [string]$AdminUser,
        [string]$AdminPassword
    )

    if (-not (Resolve-MySqlExe)) {
        Write-Host '  sql:    mysql.exe was not found (XAMPP or MySQL client), so the database was not created' -ForegroundColor Yellow
        Write-Host "          apply $InstallDir\sql\V1..V10 by hand once MySQL is available"
        return 'skipped'
    }

    if (@('127.0.0.1', 'localhost', '::1') -contains $ServerHost) {
        switch (Start-MySqlServer -ServerHost '127.0.0.1' -Port $Port) {
            'running' { Write-Host '  mysql:  already running' }
            'started' { Write-Host '  mysql:  started (XAMPP)' }
            'missing' {
                Stop-Install ("Nothing is listening on port {0} and XAMPP's mysqld.exe was not found. Start MySQL from the XAMPP Control Panel, then run the installer again." -f $Port)
            }
            default {
                Stop-Install ("MySQL did not open port {0} within 60 seconds. Start it from the XAMPP Control Panel, check its log, then run the installer again." -f $Port)
            }
        }
    }

    $identifier = '`' + $Name.Replace('`', '``') + '`'
    $accountHosts = @(@($ServerHost, 'localhost', '127.0.0.1') |
        Where-Object { -not [string]::IsNullOrWhiteSpace($_) } |
        Sort-Object -Unique)

    $statements = @(
        'SET NAMES utf8mb4;',
        ("CREATE DATABASE IF NOT EXISTS {0} CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;" -f $identifier)
    )
    foreach ($accountHost in $accountHosts) {
        $account = '{0}@{1}' -f (Format-SqlLiteral $User), (Format-SqlLiteral $accountHost)
        $statements += ('CREATE USER IF NOT EXISTS {0} IDENTIFIED BY {1};' -f $account, (Format-SqlLiteral $Password))
        $statements += ('ALTER USER {0} IDENTIFIED BY {1};' -f $account, (Format-SqlLiteral $Password))
        # The console needs data rights, not schema rights: migrations are applied with the
        # administrator credentials, so this account never needs DROP or ALTER. Keeping DDL
        # out of it means a mistake (or a stolen password) cannot erase the database.
        $statements += ('GRANT SELECT, INSERT, UPDATE, DELETE ON {0}.* TO {1};' -f $identifier, $account)
    }
    $statements += 'FLUSH PRIVILEGES;'

    $created = Invoke-MySql -User $AdminUser -Password $AdminPassword -ServerHost $ServerHost -Port $Port `
        -Query ($statements -join "`r`n")
    if ($created.ExitCode -ne 0) {
        Stop-Install ("Could not create the database as MySQL user '{0}'. {1} Pass -DbAdminUser/-DbAdminPassword, or create the database and account by hand." -f
            $AdminUser, (($created.Error + ' ' + $created.Output).Trim()))
    }
    Write-Host ("  sql:    database {0} and account {1} ready" -f $Name, $User)

    $tableQuery = 'SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = {0};' -f (Format-SqlLiteral $Name)
    $tableCount = 0
    $countText = (Invoke-MySql -User $AdminUser -Password $AdminPassword -ServerHost $ServerHost -Port $Port `
            -Query $tableQuery -SkipColumnNames).Output
    if ($countText) { [void][int]::TryParse($countText.Trim(), [ref]$tableCount) }
    if ($tableCount -gt 0) {
        Write-Host '  sql:    existing tables found, schema and seed data were left unchanged'
        return 'existing'
    }

    $sqlDir = Join-Path $InstallDir 'sql'
    $migrations = @(Get-ChildItem -LiteralPath $sqlDir -Filter 'V*.sql' -File -ErrorAction SilentlyContinue |
        Sort-Object { [int]($_.BaseName -replace '^V(\d+).*$', '$1') })
    if ($migrations.Count -eq 0) {
        Write-Host "  sql:    no migration files in $sqlDir, nothing was applied" -ForegroundColor Yellow
        return 'skipped'
    }

    $schemaQuery = 'SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = {0} AND TABLE_NAME = {1} AND COLUMN_NAME = {2} AND COLUMN_TYPE LIKE {3};'
    $schemaHas = {
        param([string]$Table, [string]$Column, [string]$Like)
        $query = $schemaQuery -f (Format-SqlLiteral $Name), (Format-SqlLiteral $Table),
            (Format-SqlLiteral $Column), (Format-SqlLiteral $Like)
        $count = (Invoke-MySql -User $AdminUser -Password $AdminPassword -ServerHost $ServerHost -Port $Port `
                -Query $query -SkipColumnNames).Output
        return [bool]($count -and $count.Trim() -ne '0')
    }

    foreach ($migration in $migrations) {
        $prefix = $migration.BaseName -replace '__.*$', ''
        # V8 and V9 repair databases created before PENDING reservations and the removal of
        # the ADMIN role. V1 already declares both, so their ALTERs collide on a new database:
        # skip each one while the schema already shows the change it makes.
        if ($prefix -eq 'V8' -and (& $schemaHas 'reservations' 'status' '%PENDING%')) {
            Write-Host ("  sql:    skipped {0} (reservations already allow PENDING)" -f $migration.Name)
            continue
        }
        if ($prefix -eq 'V9' -and -not (& $schemaHas 'users' 'role' '%ADMIN%')) {
            Write-Host ("  sql:    skipped {0} (users already use the merged role enum)" -f $migration.Name)
            continue
        }
        $text = [System.IO.File]::ReadAllText($migration.FullName)
        # The files name sergis_resort explicitly; follow -DbName when it differs.
        if ($Name -ne 'sergis_resort') { $text = $text.Replace('sergis_resort', $Name) }
        $tempFile = Join-Path $env:TEMP ('sergis-' + $migration.BaseName + '.sql')
        [System.IO.File]::WriteAllText($tempFile, $text, (New-Object System.Text.UTF8Encoding($false)))
        try {
            $applied = Invoke-MySql -User $AdminUser -Password $AdminPassword -ServerHost $ServerHost -Port $Port `
                -Database $Name -SqlFile $tempFile
        } finally {
            Remove-Item -LiteralPath $tempFile -Force -ErrorAction SilentlyContinue
        }
        if ($applied.ExitCode -ne 0) {
            Stop-Install ("Applying {0} failed. {1}" -f $migration.Name, (($applied.Error + ' ' + $applied.Output).Trim()))
        }
        Write-Host ("  sql:    applied {0}" -f $migration.Name)
    }
    Write-Host '  seed:   rooms, settings, gallery and site content loaded'
    return 'ready'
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
foreach ($file in @('launcher.bat', 'launcher.vbs', 'find-java.ps1', 'mysql.ps1', 'uninstall.ps1', 'uninstall.bat')) {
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

$databaseStatus = 'kept'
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

        if (-not $NoDatabaseProvision) {
            Write-Host ''
            Write-Host 'MySQL administrator (creates the database and its account)'
            $answer = Read-Host "  admin user [$DbAdminUser]"
            if (-not [string]::IsNullOrWhiteSpace($answer)) { $DbAdminUser = $answer.Trim() }
            $secure = Read-Host "  admin password (blank for XAMPP's default root)" -AsSecureString
            $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
            try {
                $DbAdminPassword = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
            } finally {
                [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
            }
        }
    } elseif ([string]::IsNullOrWhiteSpace($DbPassword)) {
        Stop-Install 'No db.properties exists yet, so -DbPassword is required with -NoDatabasePrompt.'
    }

    if ($DbPort -lt 1 -or $DbPort -gt 65535) {
        Stop-Install 'The database port must be between 1 and 65535.'
    }

    # --- Database and seed data ---------------------------------------------
    if (-not $NoDatabaseProvision) {
        $databaseStatus = Initialize-ResortDatabase -ServerHost $DbHost -Port $DbPort -Name $DbName `
            -User $DbUser -Password $DbPassword -AdminUser $DbAdminUser -AdminPassword $DbAdminPassword
    } else {
        $databaseStatus = 'manual'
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

    if (-not $NoDatabaseCheck -and $databaseStatus -eq 'manual') {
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

# --- Apache -----------------------------------------------------------------
if (-not $NoApache) {
    switch (Start-ApacheServer) {
        'running' { Write-Host '  apache: already running' }
        'started' { Write-Host '  apache: started (XAMPP)' }
        'missing' { Write-Host '  apache: XAMPP Apache was not found, left alone' }
        default { Write-Host '  warn:   Apache did not answer on port 80 within 30 seconds' -ForegroundColor Yellow }
    }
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
    # The uninstaller drops the database, so it needs a working MySQL server and the
    # credentials in db.properties.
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
if ($databaseStatus -eq 'ready') {
    $services = 'MySQL is running'
    if (-not $NoApache) { $services = 'MySQL and Apache are running' }
    Write-Host "The database $DbName, its account and the seeded data are ready; $services."
} elseif ($databaseStatus -eq 'existing') {
    Write-Host "The existing database $DbName was kept; its schema and data were not changed."
} elseif ($databaseStatus -eq 'skipped') {
    Write-Host 'The database was not created. Apply the files when MySQL is available:'
    Write-Host "  mysql -u root -p < `"$InstallDir\sql\V1__schema.sql`""
    Write-Host '  (then V2 to V10 once each, in order)'
} elseif ($databaseStatus -eq 'manual') {
    Write-Host 'The database was not touched (-NoDatabaseProvision); apply the schema by hand:'
    Write-Host "  mysql -u root -p < `"$InstallDir\sql\V1__schema.sql`""
    Write-Host '  (then V2 to V10 once each, in order)'
} else {
    Write-Host 'The existing database and its data were left as they are.'
}
