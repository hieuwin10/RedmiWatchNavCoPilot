# scripts/deploy-usb.ps1
# Build APK + Cai thang qua USB Debugging + Tu dong cap quyen Notification Listener & Battery Unrestricted
param(
    [switch]$SkipBuild,
    [switch]$TailLogs
)
$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$JdkDir      = Join-Path $ProjectRoot ".portable-toolchain\jdk-17"
$SdkDir      = Join-Path $ProjectRoot ".portable-toolchain\android-sdk"
$AppId       = "com.redmiwatch.navcopilot"
$ApkPath     = Join-Path $ProjectRoot "app\build\outputs\apk\debug\app-debug.apk"

if (Test-Path $JdkDir) { $env:JAVA_HOME = $JdkDir }
if (Test-Path $SdkDir) {
    $env:ANDROID_HOME     = $SdkDir
    $env:ANDROID_SDK_ROOT = $SdkDir
    $env:PATH             = "$JdkDir\bin;$SdkDir\platform-tools;$env:PATH"
}

Write-Host ">>> Checking ADB USB connection..." -ForegroundColor Cyan
$AdbDevices = & adb devices -l
Write-Host ($AdbDevices | Out-String)
if (-not (($AdbDevices | Select-String -Pattern "\sdevice\s"))) {
    throw "No Android device in 'device' state found. Check USB cable and accept USB Debugging prompt."
}

if (-not $SkipBuild) {
    Write-Host ">>> Building :app:assembleDebug..." -ForegroundColor Cyan
    Push-Location $ProjectRoot
    try {
        & .\gradlew.bat :app:assembleDebug --parallel --build-cache
        if ($LASTEXITCODE -ne 0) { throw "Gradle build failed with exit code $LASTEXITCODE" }
    } finally {
        Pop-Location
    }
}

Write-Host ">>> Installing APK via USB..." -ForegroundColor Cyan
& adb install -r -t "$ApkPath"
if ($LASTEXITCODE -ne 0) { throw "adb install failed!" }

Write-Host ">>> Granting runtime permissions, NotificationListener & Doze whitelist..." -ForegroundColor Cyan
$Permissions = @(
    "android.permission.BLUETOOTH_CONNECT",
    "android.permission.BLUETOOTH_SCAN",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.RECORD_AUDIO",
    "android.permission.POST_NOTIFICATIONS"
)
foreach ($Perm in $Permissions) {
    & adb shell pm grant $AppId $Perm 2>$null
}

& adb shell cmd notification allow_listener "$AppId/com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService" 2>$null
& adb shell dumpsys deviceidle whitelist "+$AppId" | Out-Null

Write-Host ">>> Launching RedmiWatchNavCoPilot HUD..." -ForegroundColor Green
& adb shell am start -n "$AppId/.MainActivity"

if ($TailLogs) {
    Write-Host ">>> Streaming Logcat (Ctrl+C to stop)..." -ForegroundColor Yellow
    & adb logcat -v time -s "Gatekeeper:V" "NavBridge:V" "NavFusion:V" "WatchRender:V" "WristSCO:V" "ZeroApiNav:V" "HudCoolwalk:V" "AndroidRuntime:E"
}
