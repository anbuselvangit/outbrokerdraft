<#
.SYNOPSIS
    Read-only PostgreSQL 19 + PostGIS 3.7 preflight verification for OUTBROKER (outbroker_db3).
    Never runs Flyway migrations, never drops databases, and never prints credentials.
.EXAMPLE
    .\scripts\preflight-postgres19.ps1
    .\scripts\preflight-postgres19.ps1 -RequirePostGis:$false
#>
param(
    [bool]$RequirePostGis = $true,
    [string]$EnvFile = "",
    [switch]$NonInteractive
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
if ([string]::IsNullOrWhiteSpace($EnvFile)) {
    $EnvFile = Join-Path $RepoRoot "outbroker-backend\.env"
}

function Write-Ok([string]$Message)   { Write-Host "[OK]   $Message" -ForegroundColor Green }
function Write-Warn([string]$Message) { Write-Host "[WARN] $Message" -ForegroundColor Yellow }
function Write-Fail([string]$Message) { Write-Host "[FAIL] $Message" -ForegroundColor Red }
function Write-Info([string]$Message) { Write-Host "       $Message" -ForegroundColor Gray }

function Read-PlainSecret([string]$Prompt) {
    $secure = Read-Host -Prompt $Prompt -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}

function Test-TcpPort([string]$HostName, [int]$Port, [int]$TimeoutMs = 2500) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect($HostName, $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) { return $false }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Find-PsqlExecutable {
    $pg19Candidate = Join-Path $env:ProgramFiles "PostgreSQL\19\bin\psql.exe"
    if (Test-Path $pg19Candidate) { return $pg19Candidate }

    $cmd = Get-Command "psql" -ErrorAction SilentlyContinue
    if ($cmd -and $cmd.Source) { return $cmd.Source }

    $pgBase = Join-Path $env:ProgramFiles "PostgreSQL"
    if (Test-Path $pgBase) {
        $candidates = Get-ChildItem -Path $pgBase -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            ForEach-Object { Join-Path $_.FullName "bin\psql.exe" } |
            Where-Object { Test-Path $_ }
        if ($candidates) { return @($candidates)[0] }
    }
    return $null
}

# Load outbroker-backend\.env only for missing process environment variables
if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
            $parts = $line.Split("=", 2)
            $key = $parts[0].Trim()
            $val = $parts[1].Trim()
            if ($val.Length -ge 2 -and (($val.StartsWith('"') -and $val.EndsWith('"')) -or ($val.StartsWith("'") -and $val.EndsWith("'")))) {
                $val = $val.Substring(1, $val.Length - 2)
            }
            if ($key -and [string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($key, "Process"))) {
                [Environment]::SetEnvironmentVariable($key, $val, "Process")
            }
        }
    }
}

$dbHost = if ([string]::IsNullOrWhiteSpace($env:DB_HOST)) { "localhost" } else { $env:DB_HOST.Trim() }
$dbPortRaw = if ([string]::IsNullOrWhiteSpace($env:DB_PORT)) { "5432" } else { $env:DB_PORT.Trim() }
$dbName = if ([string]::IsNullOrWhiteSpace($env:DB_NAME)) { "outbroker_db3" } else { $env:DB_NAME.Trim() }
$dbUser = if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME)) { "postgres" } else { $env:DB_USERNAME.Trim() }
$activeProfile = if ([string]::IsNullOrWhiteSpace($env:SPRING_PROFILES_ACTIVE)) { "dev" } else { $env:SPRING_PROFILES_ACTIVE.Trim() }

$dbPort = 5432
if (-not [int]::TryParse($dbPortRaw, [ref]$dbPort)) {
    Write-Fail "Invalid DB_PORT value '$dbPortRaw'. Expected numeric port (5432)."
    exit 1
}

if (-not [string]::IsNullOrWhiteSpace($env:DATABASE_URL) -and $env:DATABASE_URL -match '^jdbc:postgresql://([^:/]+)(?::(\d+))?/([^?]+)') {
    $dbHost = $Matches[1]
    if ($Matches[2]) { $dbPort = [int]$Matches[2] }
    $dbName = $Matches[3]
}

Write-Host ""
Write-Host "=== OUTBROKER PostgreSQL 19 + PostGIS 3.7 Read-Only Preflight ===" -ForegroundColor Cyan
Write-Info "Spring Profile : $activeProfile (RequirePostGis=$RequirePostGis)"
Write-Info "Target Endpoint: ${dbHost}:${dbPort}/${dbName} (User: $dbUser)"

if ($dbName -ne "outbroker_db3") {
    Write-Warn "Target database name is '$dbName', expected 'outbroker_db3' for local PostgreSQL 19 development."
}
if ($dbPort -ne 5432) {
    Write-Warn "Target port is $dbPort instead of standard PostgreSQL port 5432."
}

# 1. Check PostgreSQL service & TCP port
$pg19Service = Get-Service -Name "postgresql*19*" -ErrorAction SilentlyContinue | Select-Object -First 1
if ($pg19Service) {
    if ($pg19Service.Status -eq "Running") {
        Write-Ok "Windows service '$($pg19Service.Name)' is Running."
    } else {
        Write-Fail "Windows service '$($pg19Service.Name)' is $($pg19Service.Status). Start it in services.msc before continuing."
        exit 1
    }
}

if (-not (Test-TcpPort -HostName $dbHost -Port $dbPort)) {
    Write-Fail "PostgreSQL is NOT reachable on ${dbHost}:${dbPort}."
    Write-Info "Check Windows Services (services.msc -> postgresql-x64-19) and verify port $dbPort in postgresql.conf."
    exit 1
}
Write-Ok "TCP port ${dbHost}:${dbPort} is reachable."

# 2. Locate psql.exe
$psqlExe = Find-PsqlExecutable
if (-not $psqlExe) {
    Write-Fail "psql.exe was not found on PATH or under '$env:ProgramFiles\PostgreSQL\*\bin\psql.exe'."
    Write-Info "Add PostgreSQL 19 Command Line Tools (bin directory) to PATH or verify EDB PostgreSQL 19 installation."
    exit 1
}
Write-Ok "Using psql client: $psqlExe"

# 3. Read DB password securely (never printed)
$dbPassword = $env:DB_PASSWORD
if ([string]::IsNullOrWhiteSpace($dbPassword)) {
    if ($NonInteractive) {
        Write-Fail "DB_PASSWORD is missing or empty. Set DB_PASSWORD in environment or outbroker-backend\.env."
        exit 1
    }
    $dbPassword = Read-PlainSecret "Enter PostgreSQL password for user '$dbUser' (hidden)"
    if ([string]::IsNullOrWhiteSpace($dbPassword)) {
        Write-Fail "PostgreSQL password cannot be empty."
        exit 1
    }
}

$prevPgPassword = $env:PGPASSWORD
try {
    $env:PGPASSWORD = $dbPassword

    # 4. Connect to maintenance DB 'postgres' to check server major version (19) and database existence
    $verNumOut = (& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d postgres -t -A -v ON_ERROR_STOP=1 -c "SHOW server_version_num;" 2>&1)
    if ($LASTEXITCODE -ne 0) {
        Write-Fail "Authentication/connection to PostgreSQL failed on ${dbHost}:${dbPort}."
        Write-Info ($verNumOut -join " ")
        exit 1
    }

    $serverVersionNum = 0
    $verNumLine = ($verNumOut | Where-Object { $_ -match '^\d+$' } | Select-Object -First 1)
    if (-not [int]::TryParse($verNumLine, [ref]$serverVersionNum)) {
        Write-Fail "Unable to parse PostgreSQL server_version_num from output: $($verNumOut -join ' ')"
        exit 1
    }

    $serverMajor = [int][Math]::Floor($serverVersionNum / 10000)
    $serverVerStr = ((& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d postgres -t -A -c "SHOW server_version;" 2>&1) -join "").Trim()

    if ($serverMajor -ne 19) {
        Write-Fail "Expected PostgreSQL major version 19 on ${dbHost}:${dbPort}, but detected PostgreSQL $serverMajor ($serverVerStr)."
        Write-Info "Ensure you are not connecting to an older PostgreSQL 18 (or 16/17) instance on port $dbPort."
        exit 1
    }
    Write-Ok "Verified PostgreSQL server major version 19 ($serverVerStr) on port $dbPort."

    # Check if target database exists (never create automatically)
    $dbExistsOut = (& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d postgres -t -A -v ON_ERROR_STOP=1 -v target_db="$dbName" -c "SELECT 1 FROM pg_database WHERE datname = :'target_db';" 2>&1) -join ""
    if ($dbExistsOut.Trim() -ne "1") {
        Write-Fail "Target database '$dbName' does NOT exist on PostgreSQL 19 (${dbHost}:${dbPort})."
        Write-Host ""
        Write-Host "  Create '$dbName' manually (this preflight never creates or modifies databases automatically):" -ForegroundColor Yellow
        Write-Host "  Option A (pgAdmin 4): Servers -> PostgreSQL 19 -> Databases -> Create -> Database -> Name: $dbName, Owner: $dbUser" -ForegroundColor White
        Write-Host "  Option B (psql):      CREATE DATABASE $dbName OWNER $dbUser;" -ForegroundColor White
        exit 2
    }
    Write-Ok "Target database '$dbName' exists on PostgreSQL 19."

    # 5. Execute required read-only inspection queries inside target database
    $fullVersion = ((& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d $dbName -t -A -c "SELECT version();" 2>&1) -join "").Trim()
    $activePort = ((& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d $dbName -t -A -c "SHOW port;" 2>&1) -join "").Trim()
    $currentDb = ((& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d $dbName -t -A -c "SELECT current_database();" 2>&1) -join "").Trim()
    $currentUsr = ((& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d $dbName -t -A -c "SELECT current_user;" 2>&1) -join "").Trim()

    Write-Ok "SELECT version()          => $fullVersion"
    Write-Ok "SHOW port                 => $activePort"
    Write-Ok "SELECT current_database() => $currentDb"
    Write-Ok "SELECT current_user       => $currentUsr"

    if ($currentDb -ne $dbName) {
        Write-Fail "Connected database mismatch: expected '$dbName', got '$currentDb'."
        exit 1
    }

    # 6. Inspect pg_available_extensions and installed PostGIS extension
    $availPostgis = ((& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d $dbName -t -A -F "|" -c "SELECT name, COALESCE(default_version,''), COALESCE(installed_version,'') FROM pg_available_extensions WHERE name = 'postgis';" 2>&1) -join "").Trim()
    if ([string]::IsNullOrWhiteSpace($availPostgis)) {
        if ($RequirePostGis) {
            Write-Fail "PostGIS is NOT available in pg_available_extensions on PostgreSQL 19."
            Write-Info "Open Stack Builder -> PostgreSQL 19 -> Spatial Extensions -> Install PostGIS 3.7 bundle, then re-run preflight."
            exit 3
        } else {
            Write-Warn "PostGIS is not installed in pg_available_extensions (allowed only for non-PostGIS fallback profile '$activeProfile')."
        }
    } else {
        $availParts = $availPostgis.Split("|")
        $availVer = if ($availParts.Count -ge 2) { $availParts[1] } else { "" }
        $instVer = if ($availParts.Count -ge 3) { $availParts[2] } else { "" }
        Write-Ok "pg_available_extensions(postgis) => default_version=$availVer, installed_version=$(if ($instVer) { $instVer } else { '<not enabled yet>' })"
        if ($availVer -and -not $availVer.StartsWith("3.7")) {
            Write-Warn "Available PostGIS default_version is '$availVer' (target project spec expects PostGIS 3.7.x)."
        }

        if (-not [string]::IsNullOrWhiteSpace($instVer)) {
            $postgisVersion = ((& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d $dbName -t -A -c "SELECT PostGIS_Version();" 2>&1) -join "").Trim()
            Write-Ok "SELECT PostGIS_Version()  => $postgisVersion"
        } elseif ($RequirePostGis) {
            Write-Info "PostGIS extension is available on PostgreSQL 19 and ready; V1__enable_postgis.sql will execute 'CREATE EXTENSION IF NOT EXISTS postgis' on first Spring Boot startup."
        }
    }

    # 7. Inspect existing Flyway migration history (read-only)
    $flywayReg = ((& $psqlExe -h $dbHost -p $dbPort -U $dbUser -d $dbName -t -A -c "SELECT COALESCE(to_regclass('public.flyway_schema_history')::text, '');" 2>&1) -join "").Trim()
    if ([string]::IsNullOrWhiteSpace($flywayReg)) {
        Write-Ok "No flyway_schema_history table yet in '$dbName' (fresh database ready for V1-V7 on startup)."
    } else {
        Write-Ok "Existing flyway_schema_history found in '$dbName' (preserved read-only):"
        $historyRows = & $psqlExe -h $dbHost -p $dbPort -U $dbUser -d $dbName -t -A -F "|" -c "SELECT COALESCE(version,'baseline'), description, success FROM flyway_schema_history ORDER BY installed_rank;" 2>&1
        $hasFailedRow = $false
        $hasV2PostGis = $false
        foreach ($row in $historyRows) {
            if ([string]::IsNullOrWhiteSpace($row)) { continue }
            $cols = $row.Split("|")
            if ($cols.Count -ge 3) {
                $ver = $cols[0]
                $desc = $cols[1]
                $ok = $cols[2]
                Write-Info "  V$ver : $desc (success=$ok)"
                if ($ok -eq "f") { $hasFailedRow = $true }
                if ($ver -in @("2", "3", "4")) { $hasV2PostGis = $true }
            }
        }
        if ($hasFailedRow) {
            Write-Fail "A failed migration row exists in '$dbName'.flyway_schema_history. Inspect it manually before starting the backend."
            exit 1
        }
        if (-not $RequirePostGis -and $hasV2PostGis) {
            Write-Warn "Database '$dbName' contains V2/V3/V4 from the PostGIS track, while current profile is non-PostGIS ('$activeProfile')."
        }
    }

    Write-Ok "PostgreSQL 19 preflight check completed cleanly (no migrations or modifications executed)."
} finally {
    $env:PGPASSWORD = $prevPgPassword
}
