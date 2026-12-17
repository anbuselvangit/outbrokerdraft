<#
.SYNOPSIS
    Starts the OUTBROKER Spring Boot Backend (connected to PostgreSQL 19 + PostGIS 'outbroker_db3')
    and React Admin Web Dashboard locally on Windows without Docker.
.PARAMETER DbProfile
    Database profile: default / dev (PostgreSQL 19 + PostGIS 'outbroker_db3'),
    postgres-local (explicit non-PostGIS PostgreSQL fallback), mysql, or sqlserver.
.EXAMPLE
    .\scripts\start-local.ps1
    .\scripts\start-local.ps1 -DbProfile postgres-local
#>
param(
    [ValidateSet("default", "dev", "postgres-local", "mysql", "sqlserver")]
    [string]$DbProfile = "default"
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$BackendDir = Join-Path $RepoRoot "outbroker-backend"
$WebDir = Join-Path $RepoRoot "outbroker-admin-web"
$EnvFile = Join-Path $BackendDir ".env"
$DefaultDbHost = "localhost"
$DefaultDbPort = 5432
$DefaultDbName = "outbroker_db3"
$DefaultJdbcUrl = "jdbc:postgresql://${DefaultDbHost}:${DefaultDbPort}/${DefaultDbName}"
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
Write-Host "   OUTBROKER Local Full-Stack Launcher (PostgreSQL 19 + PostGIS)" -ForegroundColor Red
Write-Host "   Target Profile : $DbProfile" -ForegroundColor White
Write-Host "   Target Database: $DefaultDbName ($DefaultDbHost`:$DefaultDbPort)" -ForegroundColor White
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

    $inputDbHost = Read-Host -Prompt "PostgreSQL host [press Enter for '$DefaultDbHost']"
    if ([string]::IsNullOrWhiteSpace($inputDbHost)) { $inputDbHost = $DefaultDbHost }

    $inputDbPort = Read-Host -Prompt "PostgreSQL port [press Enter for '$DefaultDbPort']"
    if ([string]::IsNullOrWhiteSpace($inputDbPort)) { $inputDbPort = "$DefaultDbPort" }

    $inputDbName = Read-Host -Prompt "PostgreSQL database name [press Enter for '$DefaultDbName']"
    if ([string]::IsNullOrWhiteSpace($inputDbName)) { $inputDbName = $DefaultDbName }

    $inputDbUser = Read-Host -Prompt "PostgreSQL username [press Enter for 'postgres']"
    if ([string]::IsNullOrWhiteSpace($inputDbUser)) { $inputDbUser = "postgres" }

    $inputDbPass = Read-PlainSecret "PostgreSQL password for '$inputDbName' (hidden)"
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
        "# OUTBROKER Local Backend Environment (PostgreSQL 19 + PostGIS 3.7)",
        "# Never commit this file. Never copy backend secrets to root .env or frontend env files.",
        "SPRING_PROFILES_ACTIVE=dev",
        "DB_HOST=$inputDbHost",
        "DB_PORT=$inputDbPort",
        "DB_NAME=$inputDbName",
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
    Write-Ok "Created outbroker-backend\.env targeting database '$inputDbName' with a secure 64-char JWT_SECRET."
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

if ($DbProfile -eq "default" -or $DbProfile -eq "dev") {
    $env:SPRING_PROFILES_ACTIVE = "dev"
} else {
    $env:SPRING_PROFILES_ACTIVE = $DbProfile
}

if ($env:SPRING_PROFILES_ACTIVE -eq "dev" -or $env:SPRING_PROFILES_ACTIVE -eq "postgres-local") {
    if ([string]::IsNullOrWhiteSpace($env:DB_HOST)) { $env:DB_HOST = $DefaultDbHost }
    if ([string]::IsNullOrWhiteSpace($env:DB_PORT)) { $env:DB_PORT = "$DefaultDbPort" }
    if ([string]::IsNullOrWhiteSpace($env:DB_NAME)) { $env:DB_NAME = $DefaultDbName }
    if ([string]::IsNullOrWhiteSpace($env:DATABASE_URL)) {
        [Environment]::SetEnvironmentVariable("DATABASE_URL", $null, "Process")
    }
}
if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME)) {
    $env:DB_USERNAME = "postgres"
}

$effectiveJdbcDisplay = if (-not [string]::IsNullOrWhiteSpace($env:DATABASE_URL)) {
    $env:DATABASE_URL
} else {
    "jdbc:postgresql://$($env:DB_HOST):$($env:DB_PORT)/$($env:DB_NAME)"
}

# Validate required variables without printing secrets
$requiredVars = @("DB_USERNAME", "DB_PASSWORD", "JWT_SECRET", "OUTBROKER_ADMIN_EMAIL", "OUTBROKER_ADMIN_PASSWORD")
if ($env:SPRING_PROFILES_ACTIVE -eq "dev" -or $env:SPRING_PROFILES_ACTIVE -eq "postgres-local") {
    if ([string]::IsNullOrWhiteSpace($env:DATABASE_URL)) {
        $requiredVars = @("DB_HOST", "DB_PORT", "DB_NAME") + $requiredVars
    }
} elseif ([string]::IsNullOrWhiteSpace($env:DATABASE_URL)) {
    Write-Fail "Required variable 'DATABASE_URL' is missing for profile '$($env:SPRING_PROFILES_ACTIVE)'."
    exit 1
}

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

if ($effectiveJdbcDisplay -match '/outbroker(\?|$)' -or $effectiveJdbcDisplay -match '/outbroker3(\?|$)') {
    Write-Fail "Target database points to legacy '/outbroker' or '/outbroker3' instead of '/$DefaultDbName'."
    Write-Host "  Update DB_NAME=$DefaultDbName (or remove stale DATABASE_URL) in outbroker-backend\.env." -ForegroundColor Yellow
    exit 1
}

Write-Ok "Environment variables validated (secrets kept hidden)."
Write-Host "  Active Spring Profile : $($env:SPRING_PROFILES_ACTIVE)" -ForegroundColor Gray
Write-Host "  Database Endpoint     : $effectiveJdbcDisplay (user=$($env:DB_USERNAME))" -ForegroundColor Gray

# ---------------------------------------------------------------------------
# 3. Read-Only PostgreSQL 19 + PostGIS 3.7 Preflight Check ('outbroker_db3')
# ---------------------------------------------------------------------------
if ($env:SPRING_PROFILES_ACTIVE -eq "dev" -or $env:SPRING_PROFILES_ACTIVE -eq "postgres-local") {
    Write-Section "3. Running PostgreSQL 19 + PostGIS Preflight ('$($env:DB_NAME)')"
    $preflightScript = Join-Path $PSScriptRoot "preflight-postgres19.ps1"
    if (-not (Test-Path $preflightScript)) {
        Write-Fail "Missing preflight script: $preflightScript"
        exit 1
    }
    $requirePostGis = ($env:SPRING_PROFILES_ACTIVE -eq "dev")
    & $preflightScript -RequirePostGis:$requirePostGis -EnvFile $EnvFile -NonInteractive
    if ($LASTEXITCODE -ne 0) {
        Write-Fail "PostgreSQL 19 preflight check failed (exit code $LASTEXITCODE). Backend startup aborted cleanly."
        exit $LASTEXITCODE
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
    Write-Host "   READY — OUTBROKER Backend & Admin Web Are Running!" -ForegroundColor Green
    Write-Host "============================================================" -ForegroundColor Green
    Write-Host "   Backend Health      : http://localhost:8080/api/v1/health  [UP]" -ForegroundColor Cyan
    Write-Host "   Admin Web Dashboard : http://localhost:5173                [UP]" -ForegroundColor Cyan
    Write-Host "   Database            : $effectiveJdbcDisplay (profile: $($env:SPRING_PROFILES_ACTIVE))" -ForegroundColor White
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
