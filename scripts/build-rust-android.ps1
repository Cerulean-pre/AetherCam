$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$CrateDir = Join-Path $RepoRoot "rust-color-engine"
$OutputDir = Join-Path $RepoRoot "android\app\src\main\jniLibs\arm64-v8a"
$OutputSo = Join-Path $OutputDir "libaether_photo_engine.so"

function Resolve-NdkRoot {
    if ($env:ANDROID_NDK_HOME -and (Test-Path $env:ANDROID_NDK_HOME)) {
        return $env:ANDROID_NDK_HOME
    }

    $candidates = @()
    if ($env:ANDROID_HOME) {
        $candidates += (Join-Path $env:ANDROID_HOME "ndk")
    }
    if ($env:LOCALAPPDATA) {
        $candidates += (Join-Path $env:LOCALAPPDATA "Android\Sdk\ndk")
    }

    foreach ($dir in $candidates) {
        if (Test-Path $dir) {
            $latest = Get-ChildItem -Path $dir -Directory | Sort-Object Name -Descending | Select-Object -First 1
            if ($latest) {
                return $latest.FullName
            }
        }
    }

    throw "Android NDK not found."
}

$NdkRoot = Resolve-NdkRoot
$Linker = Join-Path $NdkRoot "toolchains\llvm\prebuilt\windows-x86_64\bin\aarch64-linux-android24-clang.cmd"
if (-not (Test-Path $Linker)) {
    throw "NDK linker not found at: $Linker"
}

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
$BuiltSo = Join-Path $TargetRoot "aarch64-linux-android\release\libaether_photo_engine.so"
if (-not (Test-Path $BuiltSo)) {
    throw "Built binary not found at: $BuiltSo"
}

New-Item -ItemType Directory -Path $OutputDir -Force | Out-Null
Copy-Item -Path $BuiltSo -Destination $OutputSo -Force
$SizeKB = [math]::Round((Get-Item $OutputSo).Length / 1KB, 1)
Write-Host "Built: $OutputSo ($SizeKB KB)"
