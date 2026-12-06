<#
.SYNOPSIS
    Starts the OUTBROKER Spring Boot Backend and React Admin Web Dashboard locally.
.PARAMETER DbProfile
    Database profile: postgres-local (default, vanilla PostgreSQL), default (PostgreSQL + PostGIS), mysql, or sqlserver.
.EXAMPLE
    .\scripts\start-local.ps1 -DbProfile postgres-local
#>
param(
    [ValidateSet("postgres-local", "default", "mysql", "sqlserver")]
    [string]$DbProfile = "postgres-local"
)

$ErrorActionPreference = "Stop"

$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$BackendDir = Join-Path $RepoRoot "outbroker-backend"
$WebDir = Join-Path $RepoRoot "outbroker-admin-web"
$EnvFile = Join-Path $BackendDir ".env"

Write-Host "=== OUTBROKER Local Full-Stack Launcher ===" -ForegroundColor Red
Write-Host "Selected DB profile: $DbProfile" -ForegroundColor Cyan

# Prerequisite checks
foreach ($cmd in @("java", "mvn", "node", "npm")) {
    if (-not (Get-Command $cmd -ErrorAction SilentlyContinue)) {
        Write-Error "Required tool '$cmd' was not found on PATH. Install JDK 21, Maven 3.9+, and Node 20+ before running this script."
        exit 1
    }
}

if (-not (Test-Path $EnvFile)) {
    Write-Error "Missing $EnvFile. Copy outbroker-backend\.env.example to outbroker-backend\.env and fill in DB_PASSWORD, JWT_SECRET, OUTBROKER_ADMIN_EMAIL, and OUTBROKER_ADMIN_PASSWORD."
    exit 1
}

# Load environment variables from outbroker-backend\.env without logging secret values
Get-Content $EnvFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
        $parts = $line.Split("=", 2)
        $key = $parts[0].Trim()
        $val = $parts[1].Trim()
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

# Verify required non-empty credentials
$requiredVars = @("DB_PASSWORD", "OUTBROKER_ADMIN_EMAIL", "OUTBROKER_ADMIN_PASSWORD")
foreach ($varName in $requiredVars) {
    $currentVal = [Environment]::GetEnvironmentVariable($varName, "Process")
    if ([string]::IsNullOrWhiteSpace($currentVal)) {
        Write-Error "Environment variable '$varName' is empty in outbroker-backend\.env. Set it before starting."
        exit 1
    }
}

# Install admin dashboard packages if missing
if (-not (Test-Path (Join-Path $WebDir "node_modules"))) {
    Write-Host "Installing React Admin Web dependencies..." -ForegroundColor Yellow
    Push-Location $WebDir
    try {
        npm ci
    } finally {
        Pop-Location
    }
}

Write-Host "Starting Spring Boot Backend (SPRING_PROFILES_ACTIVE=$($env:SPRING_PROFILES_ACTIVE)) on http://localhost:8080 ..." -ForegroundColor Green
$backendProc = Start-Process -FilePath "mvn" `
    -ArgumentList "spring-boot:run" `
    -WorkingDirectory $BackendDir `
    -PassThru

Write-Host "Starting React Admin Web Dashboard on http://localhost:5173 ..." -ForegroundColor Green
$webProc = Start-Process -FilePath "npm" `
    -ArgumentList "run", "dev" `
    -WorkingDirectory $WebDir `
    -PassThru

Write-Host ""
Write-Host "OUTBROKER local services launched:" -ForegroundColor Cyan
Write-Host "  Backend API Health : http://localhost:8080/api/v1/health"
Write-Host "  Admin Web Dashboard: http://localhost:5173"
Write-Host "  Android Emulator   : http://10.0.2.2:8080/api/v1/"
Write-Host "Press Ctrl+C to stop both services." -ForegroundColor Yellow

try {
    Wait-Process -Id $backendProc.Id, $webProc.Id
} finally {
    foreach ($p in @($backendProc, $webProc)) {
        if ($p -and -not $p.HasExited) {
            Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue
        }
    }
}
