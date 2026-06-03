# ─────────────────────────────────────────────────────────────────────────────
# run.ps1  —  Start the SUT via Docker Compose, then execute the test suite.
# Usage (PowerShell):
#   .\run.ps1              (starts Docker, runs tests, keeps containers up)
#   .\run.ps1 -Down        (starts Docker, runs tests, then stops containers)
# ─────────────────────────────────────────────────────────────────────────────
param(
    [switch]$Down
)

$ErrorActionPreference = "Stop"
$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host ""
Write-Host "========================================================"
Write-Host "  MEAtec API Test Runner"
Write-Host "========================================================"

Set-Location $ScriptDir

# ── Step 1: Tear down any existing containers first (clean slate) ─────────────
Write-Host ""
Write-Host "[1/4] Stopping any existing containers (clean slate)..."
# Ignore exit code — it's non-zero when there are no containers to stop
$ErrorActionPreference = "Continue"
docker compose down --volumes 2>&1 | Out-Null
$ErrorActionPreference = "Stop"
Write-Host "  Done."

# ── Step 2: Start containers fresh ───────────────────────────────────────────
Write-Host ""
Write-Host "[2/4] Starting Docker Compose services..."
docker compose up -d --build
if ($LASTEXITCODE -ne 0) {
    Write-Host "ERROR: docker compose up failed." -ForegroundColor Red
    exit 1
}

# ── Step 3: Wait for BOTH MongoDB (27017) AND API (8080) ─────────────────────
Write-Host ""
Write-Host "[3/4] Waiting for services to be ready..."

$maxRetries = 40
$retryCount = 0

# Helper: TCP port check
function Test-Port($hostname, $port) {
    try {
        $tcp = New-Object System.Net.Sockets.TcpClient
        $tcp.Connect($hostname, $port)
        $tcp.Close()
        return $true
    } catch {
        return $false
    }
}

# Wait for MongoDB port 27017
Write-Host "  Waiting for MongoDB on port 27017..."
$retryCount = 0
while (-not (Test-Port "127.0.0.1" 27017)) {
    $retryCount++
    if ($retryCount -ge $maxRetries) {
        Write-Host "ERROR: MongoDB did not become ready. Check: docker compose logs mongo" -ForegroundColor Red
        exit 1
    }
    Write-Host "  MongoDB not ready yet... ($retryCount/$maxRetries)"
    Start-Sleep -Seconds 3
}
Write-Host "  MongoDB is ready."

# Wait for API on port 8080
Write-Host "  Waiting for API on http://localhost:8080 ..."
$retryCount = 0
$apiReady = $false
while (-not $apiReady) {
    try {
        $response = Invoke-WebRequest -Uri "http://localhost:8080/" -UseBasicParsing -TimeoutSec 3
        if ($response.StatusCode -eq 200) { $apiReady = $true }
    } catch {
        $retryCount++
        if ($retryCount -ge $maxRetries) {
            Write-Host "ERROR: API did not become ready. Check: docker compose logs app" -ForegroundColor Red
            exit 1
        }
        Write-Host "  API not ready yet... ($retryCount/$maxRetries)"
        Start-Sleep -Seconds 3
    }
}
Write-Host "  API is ready."

# ── Step 4: Run Maven tests ───────────────────────────────────────────────────
Write-Host ""
Write-Host "[4/4] Running test suite..."
Write-Host ""
mvn test -f "$ScriptDir\pom.xml"
$testExitCode = $LASTEXITCODE

# ── Optional teardown ─────────────────────────────────────────────────────────
if ($Down) {
    Write-Host ""
    Write-Host "Stopping and removing containers..."
    docker compose down --volumes
}

Write-Host ""
Write-Host "========================================================"
Write-Host "  Done. Exit code: $testExitCode"
Write-Host "========================================================"
exit $testExitCode
