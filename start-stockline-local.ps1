$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$stocklineDir = Join-Path $root "stockline"
$apiDir = Join-Path $stocklineDir "api"
$webDir = Join-Path $stocklineDir "web"
$localData = Join-Path $env:LOCALAPPDATA "StocklineLocal"
$pgliteModules = Join-Path $env:TEMP "stockline-transfer-verification\node_modules"

if (-not (Test-Path $localData)) {
    New-Item -ItemType Directory -Path $localData -Force | Out-Null
}

function Test-PortListening([int]$Port) {
    $conn = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
    return [bool]$conn
}

function Wait-Port([int]$Port, [int]$Seconds = 20) {
    for ($i = 0; $i -lt $Seconds * 2; $i++) {
        if (Test-PortListening $Port) { return $true }
        Start-Sleep -Milliseconds 500
    }
    return $false
}

Write-Host "Starting Stockline Local Services..." -ForegroundColor Cyan

# 1. Start PGlite Database (port 55432)
if (-not (Test-PortListening 55432)) {
    $dbScript = Join-Path $localData "database.cjs"
    if (-not (Test-Path $dbScript)) {
        throw "Missing database launcher at $dbScript"
    }
    $env:STOCKLINE_LOCAL_DATA = $localData
    $env:STOCKLINE_PGLITE_MODULES = $pgliteModules
    Start-Process -FilePath "node.exe" `
        -ArgumentList "`"$dbScript`"" `
        -WorkingDirectory $localData `
        -RedirectStandardOutput (Join-Path $localData "db.out.log") `
        -RedirectStandardError (Join-Path $localData "db.err.log") `
        -WindowStyle Hidden
    if (-not (Wait-Port 55432 20)) {
        throw "Database failed to start on port 55432."
    }
    Write-Host "[OK] Database listening on 127.0.0.1:55432" -ForegroundColor Green
} else {
    Write-Host "[OK] Database already running on port 55432" -ForegroundColor Green
}

# 2. Start NestJS API (port 4000 on 0.0.0.0)
if (-not (Test-PortListening 4000)) {
    if (-not (Test-Path (Join-Path $apiDir "dist\main.js"))) {
        Push-Location $apiDir
        & npm.cmd run build
        Pop-Location
    }
    $env:HOST = "0.0.0.0"
    $env:PORT = "4000"
    Start-Process -FilePath "node.exe" `
        -ArgumentList "--env-file-if-exists=.env", "dist/main.js" `
        -WorkingDirectory $apiDir `
        -RedirectStandardOutput (Join-Path $localData "api.out.log") `
        -RedirectStandardError (Join-Path $localData "api.err.log") `
        -WindowStyle Hidden
    if (-not (Wait-Port 4000 20)) {
        throw "API failed to start on port 4000."
    }
    Write-Host "[OK] API listening on 0.0.0.0:4000" -ForegroundColor Green
} else {
    Write-Host "[OK] API already running on port 4000" -ForegroundColor Green
}

# 3. Start Next.js Web Admin (port 3000 on 0.0.0.0)
if (-not (Test-PortListening 3000)) {
    if (-not (Test-Path (Join-Path $webDir ".next\BUILD_ID"))) {
        Push-Location $webDir
        & npm.cmd run build
        Pop-Location
    }
    $env:STOCKLINE_API_URL = "http://127.0.0.1:4000"
    $env:STOCKLINE_SECURE_COOKIES = "false"
    $nextCli = Join-Path $webDir "node_modules\next\dist\bin\next"
    Start-Process -FilePath "node.exe" `
        -ArgumentList "`"$nextCli`"", "start", "-H", "0.0.0.0", "-p", "3000" `
        -WorkingDirectory $webDir `
        -RedirectStandardOutput (Join-Path $localData "web.out.log") `
        -RedirectStandardError (Join-Path $localData "web.err.log") `
        -WindowStyle Hidden
    if (-not (Wait-Port 3000 20)) {
        throw "Web Admin failed to start on port 3000."
    }
    Write-Host "[OK] Web Admin listening on 0.0.0.0:3000" -ForegroundColor Green
} else {
    Write-Host "[OK] Web Admin already running on port 3000" -ForegroundColor Green
}

# 4. Forward ADB port 4000 if any Android device is connected
$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
if (Test-Path $adb) {
    $devices = & $adb devices 2>$null | Select-String "\tdevice$"
    foreach ($line in $devices) {
        $serial = ($line.ToString() -split "\s+")[0]
        if ($serial) {
            & $adb -s $serial reverse tcp:4000 tcp:4000 | Out-Null
            Write-Host "[OK] ADB reverse tcp:4000 active for $serial" -ForegroundColor Green
        }
    }
}

$lanIp = (Get-NetIPAddress -AddressFamily IPv4 | Where-Object {
    $_.InterfaceAlias -notlike "*Loopback*" -and $_.IPAddress -notlike "169.254.*"
} | Select-Object -First 1 -ExpandProperty IPAddress)

Write-Host ""
Write-Host "Stockline Local Hosting Ready:" -ForegroundColor Yellow
Write-Host "  Web Admin (PC):   http://localhost:3000"
if ($lanIp) {
    Write-Host "  Web Admin (LAN):  http://${lanIp}:3000"
    Write-Host "  Mobile API (LAN): http://${lanIp}:4000/v1"
}
Write-Host "  Mobile API (ADB): http://localhost:4000/v1"
