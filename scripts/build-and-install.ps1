param(
    [switch]$RebuildRust,
    [switch]$Install,
    [string]$DeviceSerial = ""
)

$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$AndroidDir = Join-Path $RepoRoot "android"
$SoPath = Join-Path $AndroidDir "app\src\main\jniLibs\arm64-v8a\libaether_color_engine.so"

if ($RebuildRust -or -not (Test-Path $SoPath)) {
    Write-Host "Building Rust color engine..."
    & (Join-Path $PSScriptRoot "build-rust-android.ps1")
    if ($LASTEXITCODE -ne 0) {
        throw "Rust build failed"
    }
}

Push-Location $AndroidDir
try {
    & .\gradlew.bat assembleDebug
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle assembleDebug failed with exit code $LASTEXITCODE"
    }
} finally {
    Pop-Location
}

$ApkPath = Join-Path $AndroidDir "app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $ApkPath)) {
    throw "Expected APK not found at: $ApkPath"
}

$SizeMB = [math]::Round((Get-Item $ApkPath).Length / 1MB, 2)
Write-Host "APK built: $ApkPath ($SizeMB MB)"

if ($Install) {
    $Adb = if ($env:ANDROID_HOME -and (Test-Path "$env:ANDROID_HOME\platform-tools\adb.exe")) {
        "$env:ANDROID_HOME\platform-tools\adb.exe"
    } else {
        "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    }

    if (-not (Test-Path $Adb)) {
        throw "adb not found at: $Adb"
    }

    $argsList = @()
    if ($DeviceSerial) {
        $argsList += @("-s", $DeviceSerial)
    }
    $argsList += @("install", "-r", $ApkPath)

    & $Adb @argsList
    if ($LASTEXITCODE -ne 0) {
        throw "adb install failed with exit code $LASTEXITCODE"
    }
    Write-Host "Installed on device successfully."
}
