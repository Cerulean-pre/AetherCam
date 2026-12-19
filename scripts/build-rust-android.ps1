$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$CrateDir = Join-Path $RepoRoot "rust-color-engine"
$OutputDir = Join-Path $RepoRoot "android\app\src\main\jniLibs\arm64-v8a"
$OutputSo = Join-Path $OutputDir "libaether_color_engine.so"

function Resolve-NdkRoot {
    if ($env:ANDROID_NDK_HOME -and (Test-Path $env:ANDROID_NDK_HOME)) {
        return $env:ANDROID_NDK_HOME
    }

    $sdkCandidates = @()
    if ($env:ANDROID_HOME) {
        $sdkCandidates += (Join-Path $env:ANDROID_HOME "ndk")
    }
    if ($env:LOCALAPPDATA) {
        $sdkCandidates += (Join-Path $env:LOCALAPPDATA "Android\Sdk\ndk")
    }

    foreach ($ndkContainer in $sdkCandidates) {
        if (Test-Path $ndkContainer) {
            $latest = Get-ChildItem -Path $ndkContainer -Directory | Sort-Object Name -Descending | Select-Object -First 1
            if ($latest) {
                return $latest.FullName
            }
        }
    }

    throw "Android NDK not found. Set ANDROID_NDK_HOME or install NDK under Android SDK."
}

$NdkRoot = Resolve-NdkRoot
$Linker = Join-Path $NdkRoot "toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android24-clang.cmd"

if (-not (Test-Path $Linker)) {
    throw "NDK clang linker not found at: $Linker"
}

Write-Host "Using NDK: $NdkRoot"
Write-Host "Using linker: $Linker"

$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = $Linker
$env:CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS = "-C link-arg=-Wl,-z,max-page-size=16384"

Push-Location $CrateDir
try {
    & cargo build --release --target aarch64-linux-android
    if ($LASTEXITCODE -ne 0) {
        throw "cargo build failed with exit code $LASTEXITCODE"
    }
} finally {
    Pop-Location
}

$TargetRoot = if ($env:CARGO_TARGET_DIR) { $env:CARGO_TARGET_DIR } else { Join-Path $CrateDir "target" }
$BuiltSo = Join-Path $TargetRoot "aarch64-linux-android\release\libaether_color_engine.so"
if (-not (Test-Path $BuiltSo)) {
    throw "Expected output binary not found at: $BuiltSo"
}

New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null
Copy-Item -Path $BuiltSo -Destination $OutputSo -Force

$SizeBytes = (Get-Item $OutputSo).Length
$SizeKB = [math]::Round($SizeBytes / 1KB, 1)
Write-Host "Built and copied: $OutputSo ($SizeKB KB / $SizeBytes bytes)"
