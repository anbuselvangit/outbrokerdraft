<#
.SYNOPSIS
    Starts the OUTBROKER Spring Boot Backend (connected to local PostgreSQL 'outbroker3')
    and React Admin Web Dashboard locally on Windows without Docker or manual Gradle commands.
.PARAMETER DbProfile
    Database profile: postgres-local (default, vanilla local PostgreSQL 'outbroker3'),
    default (PostgreSQL + PostGIS), mysql, or sqlserver.
.EXAMPLE
    .\scripts\start-local.ps1 -DbProfile postgres-local
#>
param(
    [ValidateSet("postgres-local", "default", "mysql", "sqlserver")]
    [string]$DbProfile = "postgres-local"
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$BackendDir = Join-Path $RepoRoot "outbroker-backend"
$WebDir = Join-Path $RepoRoot "outbroker-admin-web"
$EnvFile = Join-Path $BackendDir ".env"
$DefaultDbName = "outbroker3"
$DefaultJdbcUrl = "jdbc:postgresql://localhost:5432/$DefaultDbName"
$LogDir = Join-Path $env:TEMP "outbroker-local-logs"
New-Item -ItemType Directory -Path $LogDir -Force | Out-Null
$BackendLog = Join-Path $LogDir "backend.log"
$WebLog = Join-Path $LogDir "admin-web.log"

function Write-Section([string]$Title) {
    Write-Host ""
    Write-Host "=== $Title ===" -ForegroundColor Cyan
}

function Write-Ok([string]$Message) {
    Write-Host "[OK] $Message" -ForegroundColor Green
}

function Write-Warn([string]$Message) {
    Write-Host "[WARN] $Message" -ForegroundColor Yellow
}

function Write-Fail([string]$Message) {
    Write-Host "[ERROR] $Message" -ForegroundColor Red
}

function Read-PlainSecret([string]$Prompt) {
    $secure = Read-Host -Prompt $Prompt -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}

function New-RandomHexSecret([int]$ByteLength = 32) {
    $bytes = New-Object byte[] $ByteLength
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
    } finally {
        $rng.Dispose()
    }
    return ([System.BitConverter]::ToString($bytes) -replace "-", "").ToLowerInvariant()
}

function Test-TcpPort([string]$HostName, [int]$Port, [int]$TimeoutMs = 2500) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect($HostName, $Port, $null, $null)
        if (-not $async.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) {
            return $false
        }
        $client.EndConnect($async)
        return $true
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Find-PsqlExecutable {
    $cmd = Get-Command "psql" -ErrorAction SilentlyContinue
    if ($cmd -and $cmd.Source) {
        return $cmd.Source
    }
    $pgBase = Join-Path $env:ProgramFiles "PostgreSQL"
    if (Test-Path $pgBase) {
        $candidates = Get-ChildItem -Path $pgBase -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            ForEach-Object { Join-Path $_.FullName "bin\psql.exe" } |
            Where-Object { Test-Path $_ }
        if ($candidates) {
            return @($candidates)[0]
        }
    }
    return $null
}

function Stop-ProcessTree([System.Diagnostics.Process]$Proc, [string]$Label) {
    if ($null -eq $Proc) { return }
    try {
        if (-not $Proc.HasExited) {
            Write-Host "Stopping $Label (PID $($Proc.Id))..." -ForegroundColor Yellow
            & cmd.exe /c "taskkill /PID $($Proc.Id) /T /F >nul 2>&1"
        }
    } catch {
        # Ignore cleanup errors if process already exited
    }
}

function Show-LogTail([string]$Path, [string]$Label, [int]$Lines = 35) {
    if (Test-Path $Path) {
        Write-Host ""
        Write-Host "--- Last $Lines lines of $Label ($Path) ---" -ForegroundColor Yellow
        Get-Content -Path $Path -Tail $Lines -ErrorAction SilentlyContinue | ForEach-Object {
            Write-Host "  $_"
        }
        Write-Host "--- End of $Label ---" -ForegroundColor Yellow
    }
}

Write-Host "============================================================" -ForegroundColor Red
Write-Host "   OUTBROKER3 Local Full-Stack Launcher (No Docker)" -ForegroundColor Red
Write-Host "   Target Profile : $DbProfile" -ForegroundColor White
Write-Host "   Target Database: $DefaultDbName" -ForegroundColor White
Write-Host "============================================================" -ForegroundColor Red

# ---------------------------------------------------------------------------
# 1. Prerequisite Tool Checks (Java 21+, Maven, Node.js, npm)
# ---------------------------------------------------------------------------
Write-Section "1. Checking Prerequisites (Java 21+, Maven, Node.js, npm)"

foreach ($tool in @("java", "mvn", "node", "npm")) {
    $resolved = Get-Command $tool -ErrorAction SilentlyContinue
    if (-not $resolved) {
        Write-Fail "Required tool '$tool' was not found on PATH."
        Write-Host "  Install Java 21 (JDK), Apache Maven 3.9+, and Node.js 20+, then reopen this launcher." -ForegroundColor Yellow
        exit 1
    }
}

$javaVersionRaw = (& cmd.exe /c "java -version 2>&1") -join "`n"
$javaMajor = 0
if ($javaVersionRaw -match 'version\s+"(\d+)(?:\.(\d+))?') {
    $first = [int]$Matches[1]
    $second = if ($Matches[2]) { [int]$Matches[2] } else { 0 }
    $javaMajor = if ($first -eq 1) { $second } else { $first }
}
if ($javaMajor -lt 21) {
    Write-Fail "Java 21 or newer is required, but detected Java version was: $javaVersionRaw"
    Write-Host "  Fix: Install JDK 21 (Eclipse Temurin) and set JAVA_HOME + PATH to JDK 21." -ForegroundColor Yellow
    exit 1
}
Write-Ok "Java $javaMajor detected."

$mvnVersionLine = ((& cmd.exe /c "mvn -version 2>&1") | Select-Object -First 1)
$nodeVersionLine = (& cmd.exe /c "node -v 2>&1")
$npmVersionLine = (& cmd.exe /c "npm -v 2>&1")
Write-Ok "Maven detected ($mvnVersionLine)."
Write-Ok "Node.js $nodeVersionLine / npm $npmVersionLine detected."

# ---------------------------------------------------------------------------
# 2. Guided First-Run Setup for outbroker-backend\.env (Zero Secret Leaks)
# ---------------------------------------------------------------------------
Write-Section "2. Checking Backend Environment (outbroker-backend\.env)"

if (-not (Test-Path $EnvFile)) {
    Write-Warn "outbroker-backend\.env not found. Starting guided one-time setup."
    Write-Host "  Secrets are stored ONLY in outbroker-backend\.env (gitignored & never bundled into Android/Web)." -ForegroundColor Gray
    Write-Host "  Target database: $DefaultDbName ($DefaultJdbcUrl)" -ForegroundColor Gray
    Write-Host ""

    $inputDbUser = Read-Host -Prompt "PostgreSQL username [press Enter for 'postgres']"
    if ([string]::IsNullOrWhiteSpace($inputDbUser)) { $inputDbUser = "postgres" }

    $inputDbPass = Read-PlainSecret "PostgreSQL password for '$DefaultDbName' (hidden)"
    if ([string]::IsNullOrWhiteSpace($inputDbPass)) {
        Write-Fail "PostgreSQL password cannot be empty."
        exit 1
    }

    $inputAdminEmail = Read-Host -Prompt "Initial Admin email [press Enter for 'admin@outbroker.local']"
    if ([string]::IsNullOrWhiteSpace($inputAdminEmail)) { $inputAdminEmail = "admin@outbroker.local" }

    $inputAdminPass = Read-PlainSecret "Initial Admin password (min 12 chars recommended, hidden)"
    if ([string]::IsNullOrWhiteSpace($inputAdminPass) -or $inputAdminPass.Length -lt 8) {
        Write-Fail "Initial Admin password must be at least 8 characters (12+ recommended)."
        exit 1
    }

    $generatedJwt = New-RandomHexSecret -ByteLength 32

    $envLines = @(
        "# OUTBROKER3 Local Backend Environment (Generated by start-local.ps1)",
        "# Never commit this file. Never copy backend secrets to root .env or frontend env files.",
        "SPRING_PROFILES_ACTIVE=postgres-local",
        "DATABASE_URL=$DefaultJdbcUrl",
        "DB_USERNAME=$inputDbUser",
        "DB_PASSWORD=$inputDbPass",
        "JWT_SECRET=$generatedJwt",
        "ALLOWED_ORIGINS=http://localhost:5173,http://localhost:3000",
        "OUTBROKER_ADMIN_EMAIL=$inputAdminEmail",
        "OUTBROKER_ADMIN_PASSWORD=$inputAdminPass",
        "OUTBROKER_ADMIN_NAME=OUTBROKER Platform Admin",
        "OUTBROKER_ADMIN_PHONE=+910000000001",
        "OUTBROKER_ADMIN_PASSWORD_RESET=false",
        "CLOUDFLARE_ACCESS_ENABLED=false",
        "OUTBROKER_LOCAL_PRIVATE_STORAGE_DIR=./.outbroker-private-storage"
    )
    Set-Content -Path $EnvFile -Value $envLines -Encoding UTF8
    Write-Ok "Created outbroker-backend\.env targeting database '$DefaultDbName' with a secure 64-char JWT_SECRET."
} else {
    Write-Ok "Found existing outbroker-backend\.env."
}

# Load environment variables from outbroker-backend\.env without logging secret values
Get-Content $EnvFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
        $parts = $line.Split("=", 2)
        $key = $parts[0].Trim()
        $val = $parts[1].Trim()
        if ($val.Length -ge 2 -and (($val.StartsWith('"') -and $val.EndsWith('"')) -or ($val.StartsWith("'") -and $val.EndsWith("'")))) {
            $val = $val.Substring(1, $val.Length - 2)
        }
        if ($key) {
            [Environment]::SetEnvironmentVariable($key, $val, "Process")
        }
    }
}

if ($DbProfile -eq "default") {
    $env:SPRING_PROFILES_ACTIVE = "dev"
} else {
    $env:SPRING_PROFILES_ACTIVE = $DbProfile
}

if ([string]::IsNullOrWhiteSpace($env:DATABASE_URL) -and ($DbProfile -eq "postgres-local" -or $DbProfile -eq "default")) {
    $env:DATABASE_URL = $DefaultJdbcUrl
}
if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME)) {
    $env:DB_USERNAME = "postgres"
}

# Validate required variables without printing secrets
$requiredVars = @("DATABASE_URL", "DB_USERNAME", "DB_PASSWORD", "JWT_SECRET", "OUTBROKER_ADMIN_EMAIL", "OUTBROKER_ADMIN_PASSWORD")
foreach ($varName in $requiredVars) {
    $currentVal = [Environment]::GetEnvironmentVariable($varName, "Process")
    if ([string]::IsNullOrWhiteSpace($currentVal)) {
        Write-Fail "Required variable '$varName' is missing or empty in outbroker-backend\.env."
        Write-Host "  Edit outbroker-backend\.env and set '$varName' before running again." -ForegroundColor Yellow
        exit 1
    }
}

if ($env:JWT_SECRET.Length -lt 32) {
    Write-Fail "JWT_SECRET in outbroker-backend\.env must be at least 32 characters long."
    exit 1
}
if ($env:OUTBROKER_ADMIN_PASSWORD.Length -lt 8) {
    Write-Fail "OUTBROKER_ADMIN_PASSWORD in outbroker-backend\.env must be at least 8 characters long."
    exit 1
} elseif ($env:OUTBROKER_ADMIN_PASSWORD.Length -lt 12) {
    Write-Warn "OUTBROKER_ADMIN_PASSWORD is shorter than 12 characters. Consider using 12+ characters with mixed case, digits, and symbols."
}

if ($env:DATABASE_URL -match '/outbroker(\?|$)') {
    Write-Fail "DATABASE_URL in outbroker-backend\.env still points to '/outbroker' instead of '/$DefaultDbName'."
    Write-Host "  Update DATABASE_URL in outbroker-backend\.env to: $DefaultJdbcUrl" -ForegroundColor Yellow
    exit 1
}

Write-Ok "Environment variables validated (secrets kept hidden)."
Write-Host "  Active Spring Profile : $($env:SPRING_PROFILES_ACTIVE)" -ForegroundColor Gray
Write-Host "  Database URL          : $($env:DATABASE_URL)" -ForegroundColor Gray

# ---------------------------------------------------------------------------
# 3. Non-Destructive PostgreSQL Port, Database ('outbroker3') & Flyway Check
# ---------------------------------------------------------------------------
if ($DbProfile -eq "postgres-local" -or $DbProfile -eq "default") {
    Write-Section "3. Verifying Local PostgreSQL & Database '$DefaultDbName' (Read-Only)"

    $pgHost = "localhost"
    $pgPort = 5432
    $pgDb = $DefaultDbName
    if ($env:DATABASE_URL -match '^jdbc:postgresql://([^:/]+)(?::(\d+))?/([^?]+)') {
        $pgHost = $Matches[1]
        if ($Matches[2]) { $pgPort = [int]$Matches[2] }
        $pgDb = $Matches[3]
    }

    if (-not (Test-TcpPort -HostName $pgHost -Port $pgPort)) {
        Write-Fail "PostgreSQL is NOT reachable on ${pgHost}:${pgPort}."
        Write-Host "  Troubleshooting:" -ForegroundColor Yellow
        Write-Host "  1. Press Win + R, type services.msc, and press Enter." -ForegroundColor Yellow
        Write-Host "  2. Find 'postgresql-x64-...' and make sure Status is 'Running' (right-click -> Start)." -ForegroundColor Yellow
        exit 1
    }
    Write-Ok "PostgreSQL TCP port ${pgHost}:${pgPort} is reachable."

    $psqlExe = Find-PsqlExecutable
    if ($psqlExe) {
        $prevPgPassword = $env:PGPASSWORD
        try {
            $env:PGPASSWORD = $env:DB_PASSWORD
            $dbCheckOut = & $psqlExe -h $pgHost -p $pgPort -U $env:DB_USERNAME -d $pgDb -t -A -v ON_ERROR_STOP=1 -c "SELECT current_database();" 2>&1
            if ($LASTEXITCODE -ne 0) {
                Write-Fail "Could not connect to PostgreSQL database '$pgDb' as user '$($env:DB_USERNAME)'."
                Write-Host "  psql output: $($dbCheckOut -join ' ')" -ForegroundColor Yellow
                Write-Host "  Troubleshooting:" -ForegroundColor Yellow
                Write-Host "  1. Verify database '$pgDb' exists in pgAdmin / psql (this launcher never creates or drops databases)." -ForegroundColor Yellow
                Write-Host "  2. Verify DB_USERNAME and DB_PASSWORD in outbroker-backend\.env." -ForegroundColor Yellow
                exit 1
            }
            Write-Ok "Connected (read-only check) to PostgreSQL database '$pgDb'."

            $flywayTable = (& $psqlExe -h $pgHost -p $pgPort -U $env:DB_USERNAME -d $pgDb -t -A -c "SELECT COALESCE(to_regclass('public.flyway_schema_history')::text, '');" 2>&1) -join ""
            if ([string]::IsNullOrWhiteSpace($flywayTable)) {
                Write-Ok "No flyway_schema_history table yet in '$pgDb' (fresh database; Flyway '$($env:SPRING_PROFILES_ACTIVE)' migrations will run cleanly)."
            } else {
                $historyRows = & $psqlExe -h $pgHost -p $pgPort -U $env:DB_USERNAME -d $pgDb -t -A -F "|" -c "SELECT COALESCE(version,'baseline'), description, success FROM flyway_schema_history ORDER BY installed_rank;" 2>&1
                Write-Ok "Existing flyway_schema_history detected in '$pgDb' (preserved untouched):"
                $hasFailedRow = $false
                $hasPostgisVersion = $false
                foreach ($row in $historyRows) {
                    if ([string]::IsNullOrWhiteSpace($row)) { continue }
                    $cols = $row.Split("|")
                    if ($cols.Count -ge 3) {
                        $ver = $cols[0]
                        $desc = $cols[1]
                        $ok = $cols[2]
                        Write-Host "    - V$ver : $desc (success=$ok)" -ForegroundColor Gray
                        if ($ok -eq "f") { $hasFailedRow = $true }
                        if ($DbProfile -eq "postgres-local" -and ($ver -in @("2", "3", "4"))) { $hasPostgisVersion = $true }
                    }
                }
                if ($hasFailedRow) {
                    Write-Fail "A failed migration row exists in '$pgDb'.flyway_schema_history. Resolve it before starting the backend."
                    exit 1
                }
                if ($hasPostgisVersion) {
                    Write-Warn "Database '$pgDb' contains Flyway versions V2/V3/V4 from the PostGIS migration track. Running under 'postgres-local' may trigger Flyway validation warnings."
                }
            }
        } finally {
            $env:PGPASSWORD = $prevPgPassword
        }
    } else {
        Write-Warn "psql.exe not found on PATH or in Program Files\PostgreSQL. Skipping pre-flight SQL check; Spring Boot/Flyway will validate '$pgDb' on startup."
    }
}

# ---------------------------------------------------------------------------
# 4. Safe 3-Tier Android Debug Signing Check (Never Overwrites Existing Key)
# ---------------------------------------------------------------------------
Write-Section "4. Checking Android Debug Signing Compatibility"

$ProjectKeystore = Join-Path $RepoRoot "debug.keystore"
$Base64Keystore = Join-Path $RepoRoot "debug.keystore.base64"
$AndroidDefaultKeystore = Join-Path $env:USERPROFILE ".android\debug.keystore"

if (Test-Path $ProjectKeystore) {
    Write-Ok "Existing project debug.keystore found (preserved untouched)."
} elseif (Test-Path $Base64Keystore) {
    try {
        [IO.File]::WriteAllBytes($ProjectKeystore, [Convert]::FromBase64String((Get-Content -Raw $Base64Keystore)))
        Write-Ok "Prepared project debug.keystore from debug.keystore.base64 for Android Studio."
    } catch {
        Write-Warn "Could not decode debug.keystore.base64 ($($_.Exception.Message)). Continuing backend/dashboard startup."
    }
} elseif (Test-Path $AndroidDefaultKeystore) {
    try {
        Copy-Item -Path $AndroidDefaultKeystore -Destination $ProjectKeystore -Force:$false
        Write-Ok "Prepared project debug.keystore from Android Studio's standard debug keystore (~/.android/debug.keystore)."
    } catch {
        Write-Warn "Could not copy ~/.android/debug.keystore ($($_.Exception.Message)). Continuing backend/dashboard startup."
    }
} else {
    Write-Warn "No debug.keystore found yet in the project root or ~/.android/debug.keystore."
    Write-Host "  When you open the project in Android Studio, Android Studio uses its standard debug keystore; if Gradle asks for root debug.keystore, copy %USERPROFILE%\.android\debug.keystore into the project folder." -ForegroundColor Gray
}

# ---------------------------------------------------------------------------
# 5. Port Availability Check & Admin Web Dependencies
# ---------------------------------------------------------------------------
Write-Section "5. Checking Ports (8080, 5173) & Admin Web Dependencies"

if (Test-TcpPort -HostName "127.0.0.1" -Port 8080 -TimeoutMs 600) {
    Write-Fail "Port 8080 is already in use by another process."
    Write-Host "  Run 'netstat -ano | findstr :8080' to find and close the conflicting process, then retry." -ForegroundColor Yellow
    exit 1
}
if (Test-TcpPort -HostName "127.0.0.1" -Port 5173 -TimeoutMs 600) {
    Write-Fail "Port 5173 is already in use by another process."
    Write-Host "  Run 'netstat -ano | findstr :5173' to find and close the conflicting process, then retry." -ForegroundColor Yellow
    exit 1
}
Write-Ok "Ports 8080 (Backend API) and 5173 (Admin Web) are available."

if (-not (Test-Path (Join-Path $WebDir "node_modules"))) {
    Write-Host "Installing React Admin Web dependencies (first run)..." -ForegroundColor Yellow
    Push-Location $WebDir
    try {
        if (Test-Path (Join-Path $WebDir "package-lock.json")) {
            & cmd.exe /c "npm ci"
        } else {
            & cmd.exe /c "npm install"
        }
        if ($LASTEXITCODE -ne 0) {
            Write-Fail "npm dependency installation failed with exit code $LASTEXITCODE."
            exit 1
        }
        Write-Ok "Admin Web dependencies installed."
    } finally {
        Pop-Location
    }
} else {
    Write-Ok "Admin Web node_modules already installed."
}

# ---------------------------------------------------------------------------
# 6. Start Backend & Admin Web + Wait for Real Health Endpoint Before READY
# ---------------------------------------------------------------------------
Write-Section "6. Starting Spring Boot Backend & Admin Web Dashboard"

if (Test-Path $BackendLog) { Remove-Item $BackendLog -Force -ErrorAction SilentlyContinue }
if (Test-Path $WebLog) { Remove-Item $WebLog -Force -ErrorAction SilentlyContinue }

$backendProc = $null
$webProc = $null

try {
    Write-Host "Starting Spring Boot Backend (SPRING_PROFILES_ACTIVE=$($env:SPRING_PROFILES_ACTIVE))..." -ForegroundColor Gray
    $backendProc = Start-Process -FilePath "cmd.exe" `
        -ArgumentList "/c", "mvn spring-boot:run > `"$BackendLog`" 2>&1" `
        -WorkingDirectory $BackendDir `
        -NoNewWindow `
        -PassThru

    Write-Host "Starting React Admin Web Dashboard (Vite on :5173)..." -ForegroundColor Gray
    $webProc = Start-Process -FilePath "cmd.exe" `
        -ArgumentList "/c", "npm run dev > `"$WebLog`" 2>&1" `
        -WorkingDirectory $WebDir `
        -NoNewWindow `
        -PassThru

    Write-Host "Waiting for backend health check (GET http://localhost:8080/api/v1/health)..." -ForegroundColor Yellow
    $maxWaitSeconds = 180
    $backendHealthy = $false
    $webHealthy = $false
    $startTime = Get-Date

    while (((Get-Date) - $startTime).TotalSeconds -lt $maxWaitSeconds) {
        if ($backendProc.HasExited) {
            Write-Fail "Spring Boot Backend exited prematurely (exit code $($backendProc.ExitCode))."
            Show-LogTail -Path $BackendLog -Label "Backend Log"
            Write-Host "  Troubleshooting: Check DB_PASSWORD, verify database '$DefaultDbName' exists, and review the error above." -ForegroundColor Yellow
            exit 1
        }
        if ($webProc.HasExited) {
            Write-Fail "React Admin Web exited prematurely (exit code $($webProc.ExitCode))."
            Show-LogTail -Path $WebLog -Label "Admin Web Log"
            exit 1
        }

        if (-not $backendHealthy) {
            try {
                $resp = Invoke-RestMethod -Uri "http://localhost:8080/api/v1/health" -Method Get -TimeoutSec 2 -ErrorAction Stop
                if ($resp -and $resp.data -and $resp.data.status -eq "UP") {
                    $backendHealthy = $true
                    Write-Ok "Backend health endpoint responded UP (service: $($resp.data.service))."
                }
            } catch {
                # Still booting
            }
        }

        if (-not $webHealthy) {
            try {
                $webResp = Invoke-WebRequest -Uri "http://localhost:5173" -UseBasicParsing -TimeoutSec 2 -ErrorAction Stop
                if ($webResp.StatusCode -ge 200 -and $webResp.StatusCode -lt 400) {
                    $webHealthy = $true
                    Write-Ok "React Admin Web Dashboard is responding on http://localhost:5173."
                }
            } catch {
                # Still booting
            }
        }

        if ($backendHealthy -and $webHealthy) {
            break
        }

        Start-Sleep -Seconds 2
    }

    if (-not ($backendHealthy -and $webHealthy)) {
        Write-Fail "Timed out after $maxWaitSeconds seconds waiting for services to become healthy."
        if (-not $backendHealthy) { Show-LogTail -Path $BackendLog -Label "Backend Log" }
        if (-not $webHealthy) { Show-LogTail -Path $WebLog -Label "Admin Web Log" }
        exit 1
    }

    Write-Host ""
    Write-Host "============================================================" -ForegroundColor Green
    Write-Host "   READY — OUTBROKER3 Backend & Admin Web Are Running!" -ForegroundColor Green
    Write-Host "============================================================" -ForegroundColor Green
    Write-Host "   Backend Health      : http://localhost:8080/api/v1/health  [UP]" -ForegroundColor Cyan
    Write-Host "   Admin Web Dashboard : http://localhost:5173                [UP]" -ForegroundColor Cyan
    Write-Host "   Database            : $($env:DATABASE_URL) (profile: $($env:SPRING_PROFILES_ACTIVE))" -ForegroundColor White
    Write-Host "   Android Emulator URL: http://10.0.2.2:8080/api/v1/" -ForegroundColor White
    Write-Host ""
    Write-Host "   Next Step (Android App — Zero Manual Gradle):" -ForegroundColor Yellow
    Write-Host "   1. Open this folder in Android Studio & wait for automatic Gradle Sync." -ForegroundColor White
    Write-Host "   2. Select 'app' and your Android Emulator in the top toolbar." -ForegroundColor White
    Write-Host "   3. Click the green Play button." -ForegroundColor White
    Write-Host ""
    Write-Host "   Logs: $LogDir" -ForegroundColor Gray
    Write-Host "   Keep this window open. Press Ctrl+C to stop both services cleanly." -ForegroundColor Yellow

    while ($true) {
        if ($backendProc.HasExited) {
            Write-Fail "Backend process stopped unexpectedly (exit code $($backendProc.ExitCode))."
            Show-LogTail -Path $BackendLog -Label "Backend Log"
            exit 1
        }
        if ($webProc.HasExited) {
            Write-Fail "Admin Web process stopped unexpectedly (exit code $($webProc.ExitCode))."
            Show-LogTail -Path $WebLog -Label "Admin Web Log"
            exit 1
        }
        Start-Sleep -Seconds 2
    }
} finally {
    Write-Host ""
    Write-Host "Shutting down OUTBROKER3 local services..." -ForegroundColor Yellow
    Stop-ProcessTree -Proc $backendProc -Label "Spring Boot Backend"
    Stop-ProcessTree -Proc $webProc -Label "React Admin Web"
    Write-Ok "Both services stopped."
}
