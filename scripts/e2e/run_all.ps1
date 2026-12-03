$ErrorActionPreference = 'Stop'
$e2eDir = Split-Path -Parent $MyInvocation.MyCommand.Path

$scripts = @(
    'live_e2e.ps1',
    'module1_live_security_e2e.ps1',
    'module2_live_masterdata_e2e.ps1',
    'module3_live_orders_e2e.ps1',
    'module4_live_inventory_e2e.ps1',
    'module5_live_reporting_ai_e2e.ps1'
)

$totalStart = Get-Date
$results = @()

foreach ($scriptName in $scripts) {
    $scriptPath = Join-Path $e2eDir $scriptName
    Write-Host "`n=================================================================" -ForegroundColor Cyan
    Write-Host "RUNNING: $scriptName" -ForegroundColor Cyan
    Write-Host "=================================================================" -ForegroundColor Cyan
    $stepStart = Get-Date
    powershell -NoProfile -ExecutionPolicy Bypass -File $scriptPath
    $exitCode = $LASTEXITCODE
    $elapsed = [math]::Round(((Get-Date) - $stepStart).TotalSeconds, 2)
    if ($exitCode -ne 0) {
        throw "E2E suite '$scriptName' failed with exit code $exitCode after ${elapsed}s"
    }
    $results += [pscustomobject]@{ Script = $scriptName; Status = 'PASS'; DurationSec = $elapsed }
}

$totalElapsed = [math]::Round(((Get-Date) - $totalStart).TotalSeconds, 2)
Write-Host "`n==================== E2E SUMMARY (${totalElapsed}s) ====================" -ForegroundColor Green
$results | Format-Table -AutoSize

