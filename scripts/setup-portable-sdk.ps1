# scripts/setup-portable-sdk.ps1
# Thiet lap tu dong Portable OpenJDK 17 + Android Command-Line Tools (adb, sdkmanager, android-34/35)
$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$ToolsDir    = Join-Path $ProjectRoot ".portable-toolchain"
$JdkDir      = Join-Path $ToolsDir "jdk-17"
$SdkDir      = Join-Path $ToolsDir "android-sdk"
$CmdToolsDir = Join-Path $SdkDir "cmdline-tools\latest"

New-Item -ItemType Directory -Force -Path $ToolsDir, $SdkDir | Out-Null

# 1. Tai Eclipse Temurin OpenJDK 17 Portable (Windows x64) neu chua co
if (-not (Test-Path (Join-Path $JdkDir "bin\java.exe"))) {
    Write-Host "[1/4] Downloading Portable OpenJDK 17 (Temurin x64)..." -ForegroundColor Cyan
    $JdkZip = Join-Path $ToolsDir "openjdk17.zip"
    $JdkUrl = "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse"
    Invoke-WebRequest -Uri $JdkUrl -OutFile $JdkZip
    $ExtractTmp = Join-Path $ToolsDir "jdk-tmp"
    if (Test-Path $ExtractTmp) { Remove-Item $ExtractTmp -Recurse -Force }
    Expand-Archive -Path $JdkZip -DestinationPath $ExtractTmp -Force
    $InnerFolder = Get-ChildItem -Path $ExtractTmp -Directory | Select-Object -First 1
    Move-Item -Path $InnerFolder.FullName -Destination $JdkDir -Force
    Remove-Item $ExtractTmp, $JdkZip -Recurse -Force
}

# 2. Tai Android Command-Line Tools chinh thuc tu Google neu chua co
if (-not (Test-Path (Join-Path $CmdToolsDir "bin\sdkmanager.bat"))) {
    Write-Host "[2/4] Downloading Google Android Command-Line Tools..." -ForegroundColor Cyan
    $CmdZip = Join-Path $ToolsDir "commandlinetools-win.zip"
    $CmdUrl = "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
    Invoke-WebRequest -Uri $CmdUrl -OutFile $CmdZip
    $CmdTmp = Join-Path $ToolsDir "cmd-tmp"
    if (Test-Path $CmdTmp) { Remove-Item $CmdTmp -Recurse -Force }
    Expand-Archive -Path $CmdZip -DestinationPath $CmdTmp -Force
    New-Item -ItemType Directory -Force -Path (Split-Path $CmdToolsDir -Parent) | Out-Null
    Move-Item -Path (Join-Path $CmdTmp "cmdline-tools") -Destination $CmdToolsDir -Force
    Remove-Item $CmdTmp, $CmdZip -Recurse -Force
}

# 3. Xuat bien moi truong phien lam viec & cai dat packages can thiet
$env:JAVA_HOME        = $JdkDir
$env:ANDROID_HOME     = $SdkDir
$env:ANDROID_SDK_ROOT = $SdkDir
$env:PATH             = "$JdkDir\bin;$CmdToolsDir\bin;$SdkDir\platform-tools;$env:PATH"

Write-Host "[3/4] Accepting Android SDK licenses & installing platform-tools, android-34, android-35, build-tools;34.0.0..." -ForegroundColor Cyan
$YesStream = ("y`n" * 30)
$YesStream | & "$CmdToolsDir\bin\sdkmanager.bat" --sdk_root="$SdkDir" --licenses | Out-Null

& "$CmdToolsDir\bin\sdkmanager.bat" --sdk_root="$SdkDir" `
    "platform-tools" `
    "platforms;android-34" `
    "platforms;android-35" `
    "build-tools;34.0.0"

# 4. Ghi tep local.properties
$EscapedSdk = $SdkDir.Replace("\", "\\")
Set-Content -Path (Join-Path $ProjectRoot "local.properties") -Value "sdk.dir=$EscapedSdk" -Encoding UTF8

Write-Host "[4/4] Done! Tool versions:" -ForegroundColor Green
& java -version
& adb version
