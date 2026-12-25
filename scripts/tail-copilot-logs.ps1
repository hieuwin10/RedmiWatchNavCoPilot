# scripts/tail-copilot-logs.ps1
# Stream real-time logcat filtered for all RedmiWatchNavCoPilot modules
$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$SdkDir      = Join-Path $ProjectRoot ".portable-toolchain\android-sdk"
if (Test-Path $SdkDir) {
    $env:PATH = "$SdkDir\platform-tools;$env:PATH"
}

Write-Host ">>> Streaming RedmiWatchNavCoPilot Logcat (Ctrl+C to stop)..." -ForegroundColor Yellow
& adb logcat -v time -s `
    "Gatekeeper:V" `
    "NavBridge:V" `
    "NavFusion:V" `
    "WatchRender:V" `
    "WatchPush:V" `
    "WristSCO:V" `
    "ZeroApiNav:V" `
    "HudCoolwalk:V" `
    "MapEngine:V" `
    "AndroidRuntime:E"
