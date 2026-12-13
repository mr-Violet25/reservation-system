# Removes the per-user installation: shortcuts, the Apps & features entry, the database
# with all of its data, and the folder.
# Run from Settings > Apps > Installed apps, or from an installed copy:
#   powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%LOCALAPPDATA%\Programs\Sergi Resort\uninstall.ps1"
# To target a specific folder: uninstall.ps1 -InstallDir "C:\Apps\Sergi Resort"
# To keep the database: uninstall.ps1 -KeepDatabase
#
# The database is dropped with the credentials in db.properties. The installer grants that
# account every privilege on its own database, so no root password is needed. If it cannot
# be dropped (MySQL not running, missing account), -DbAdminUser and -DbAdminPassword retry
# as the MySQL administrator instead.

[CmdletBinding()]
param(
    [string]$InstallDir,
    [switch]$Quiet,
    [switch]$KeepDatabase,
    [string]$DbAdminUser,
    [string]$DbAdminPassword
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

# db.properties holds ISO-8859-1 backslash escapes, so a doubled backslash is one backslash
# and \uXXXX is a character.
function ConvertFrom-PropertyValue([string]$Value) {
    if ($null -eq $Value) { return '' }
    $builder = New-Object System.Text.StringBuilder
    $index = 0
    while ($index -lt $Value.Length) {
        $character = $Value[$index]
        if ($character -ne '\' -or ($index + 1) -ge $Value.Length) {
            [void]$builder.Append($character)
            $index++
            continue
        }
        $next = $Value[$index + 1]
        if ($next -eq 'u' -and ($index + 6) -le $Value.Length) {
            $code = 0
            $hex = $Value.Substring($index + 2, 4)
            if ([int]::TryParse($hex, [System.Globalization.NumberStyles]::HexNumber, $null, [ref]$code)) {
                [void]$builder.Append([char]$code)
                $index += 6
                continue
            }
        }
        [void]$builder.Append($next)
        $index += 2
    }
    return $builder.ToString()
}

# Reads host, port, name, user and password back out of the installed db.properties.
function Get-DatabaseSettings([string]$ConfigPath) {
    $values = @{}
    foreach ($line in Get-Content -LiteralPath $ConfigPath -ErrorAction SilentlyContinue) {
        if ($line -match '^\s*db\.(url|username|password)\s*=\s*(.*?)\s*$') {
            $values[$Matches[1]] = ConvertFrom-PropertyValue $Matches[2]
        }
    }
    if ([string]::IsNullOrWhiteSpace($values['url'])) { return $null }
    if ($values['url'] -notmatch '^jdbc:mysql://(?<host>[^:/?]+)(?::(?<port>\d+))?/(?<db>[^?;]+)') { return $null }

    $port = 3306
    if ($Matches['port']) { $port = [int]$Matches['port'] }
    return [pscustomobject]@{
        Host     = $Matches['host']
        Port     = $port
        Name     = [Uri]::UnescapeDataString($Matches['db'])
        User     = $values['username']
        Password = $values['password']
    }
}

$configPath = Join-Path $InstallDir 'db.properties'
$database = $null
if (Test-Path -LiteralPath $configPath) {
    $database = Get-DatabaseSettings $configPath
}

$detail = ''
if ($database -and -not $KeepDatabase) {
    $detail = "`n`nThe database '$($database.Name)' and all of its data will be deleted too."
} elseif ($database) {
    $detail = "`n`nThe database '$($database.Name)' will be kept."
}

if (-not $Quiet) {
    $confirmed = $true
    try {
        Add-Type -AssemblyName PresentationFramework -ErrorAction Stop
        $answer = [System.Windows.MessageBox]::Show(
            "Remove $appName from this computer?$detail",
            'Uninstall', 'YesNo', 'Question')
        $confirmed = ($answer -eq 'Yes')
    } catch {
        # No GUI framework available (or no interactive desktop): fall back to a
        # WScript popup, and if that also fails, proceed without prompting so the
        # uninstaller never blocks waiting on a hidden console.
        try {
            $shell = New-Object -ComObject WScript.Shell
            $answer = $shell.Popup("Remove $appName from this computer?$detail", 0, 'Uninstall', 36)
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

# --- Database ---------------------------------------------------------------
if ($database -and -not $KeepDatabase) {
    $helper = Join-Path $PSScriptRoot 'mysql.ps1'
    $reserved = @('mysql', 'information_schema', 'performance_schema', 'sys')
    if (-not (Test-Path -LiteralPath $helper)) {
        Write-Host "The database '$($database.Name)' was not removed: mysql.ps1 is missing from this install." -ForegroundColor Yellow
        Write-Host "Drop it by hand: mysql -u root -p -e `"DROP DATABASE $($database.Name)`""
    } elseif ($reserved -contains $database.Name.ToLowerInvariant()) {
        Write-Host "Refusing to drop the MySQL system database '$($database.Name)'." -ForegroundColor Yellow
    } else {
        . $helper
        $local = @('127.0.0.1', 'localhost', '::1') -contains $database.Host
        if ($local -and -not (Test-PortOpen '127.0.0.1' $database.Port)) {
            switch (Start-MySqlServer -ServerHost '127.0.0.1' -Port $database.Port) {
                'started' { Write-Host '  mysql:  started (XAMPP)' }
                'missing' { Write-Host '  mysql:  not running and XAMPP MySQL was not found' -ForegroundColor Yellow }
                'timeout' { Write-Host '  mysql:  did not start within 60 seconds' -ForegroundColor Yellow }
            }
        }

        $identifier = '`' + $database.Name.Replace('`', '``') + '`'
        $drop = 'DROP DATABASE IF EXISTS {0};' -f $identifier
        $result = Invoke-MySql -User $database.User -Password $database.Password `
            -ServerHost $database.Host -Port $database.Port -Query $drop

        if ($result.ExitCode -ne 0 -and $DbAdminUser) {
            $result = Invoke-MySql -User $DbAdminUser -Password $DbAdminPassword `
                -ServerHost $database.Host -Port $database.Port -Query $drop
        }

        if ($result.ExitCode -eq 0) {
            Write-Host "  database: $($database.Name) and all of its data were deleted"
        } else {
            Write-Host "  database: '$($database.Name)' was NOT deleted: $(($result.Error + ' ' + $result.Output).Trim())" -ForegroundColor Yellow
            Write-Host "            drop it with: mysql -u root -p -e `"DROP DATABASE $($database.Name)`""
        }
    }
} elseif ($database) {
    Write-Host "  database: $($database.Name) kept (-KeepDatabase)"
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
$command = 'timeout /t 2 >nul & for /l %i in (1,1,10) do (rmdir /s /q "' + $InstallDir + '" && exit /b 0) & timeout /t 1 >nul'
Start-Process -FilePath 'cmd.exe' -ArgumentList '/c', $command -WindowStyle Hidden
if ($database -and -not $KeepDatabase) {
    Write-Host "$appName was removed, with its database and all of its data."
} else {
    Write-Host "$appName was removed. The database was kept."
}
