# AetherCam

Hybrid Android camera built around native ISP capture (Kotlin + Jetpack Compose + CameraX) and a Rust 3D LUT color grading engine (`cdylib` via JNI).

AetherCam keeps hardware ISP benefits such as multi-frame denoising and night/HDR extensions while applying custom tone mapping, highlight roll-off, and tetrahedral 3D LUT interpolation in Rust for calmer, more natural skin tones and softer highlights.

## Architecture

```mermaid
flowchart LR
    A[CameraX ISP Capture] --> B[Temp JPEG + EXIF]
    B --> C[JNI File-Path Handoff]
    C --> D[Rust Color Engine]
    D --> E[Highlight Roll-off + 3D LUT]
    E --> F[Rayon Parallel Grading]
    F --> G[EXIF Copy + Graded JPEG]
    G --> H[MediaStore Gallery]
```

Passing file paths instead of raw `ByteArray` buffers over JNI avoids duplicating full-resolution bitmaps on the JVM heap and prevents OOM crashes on high-megapixel captures.

## Key Features

- **Native ISP Capture:** CameraX `CAPTURE_MODE_MAXIMIZE_QUALITY` with dynamic `ExtensionsManager` probing (`AUTO`, `HDR`, `NIGHT`) and safe fallback to standard CameraX.
- **Viewfinder Controls:** Tap-to-focus with animated ring, pinch-to-zoom, flash toggle (`Off` / `Auto` / `On`), front/rear camera switching, and exposure compensation slider in real EV stops.
- **Rust Color Engine:** Highlight shoulder roll-off in linear RGB, Adobe `.cube` 3D LUT parser, exact 6-tetrahedra interpolation, and parallel row processing via `rayon`.
- **Interactive Review:** Press-and-hold preview to compare **Original ISP** vs **Rust Graded** instantaneously, live preset and LUT strength re-grading from the raw capture, processing time telemetry in `ms`, and EXIF metadata preservation (`TAG_ORIENTATION` normalized upright).
- **Local Gallery Export:** Zero legacy storage permissions via `MediaStore` (`DCIM/AetherCam`, `IS_PENDING` on Android 10+).
- **Android 15 Ready:** Built with 16KB page-size linker alignment (`-Wl,-z,max-page-size=16384`) and `useLegacyPackaging = false`.

## Tech Stack

- **Android Layer:** Kotlin 2.2.10, Jetpack Compose (Material 3), CameraX 1.4.2, CameraX Extensions, ExifInterface, MediaStore, Coroutines
- **Color Engine:** Rust (`aether_color_engine`), `image` 0.25 (JPEG/PNG), `rayon` 1.12, `jni` 0.21
- **Build Toolchain:** Gradle 9.9.2, AGP 9.5.2, NDK 28.2 (`aarch64-linux-android24-clang`)
- **Verified Target:** Xiaomi POCO F5 (`23049PCD8G`, Android 15 / API 35, `arm64-v8a`)

## Project Structure

```text
AetherCam/
  rust-color-engine/     # Rust cdylib crate (LUT parser, presets, pipeline, JNI bridge)
  android/               # Native Android app (Kotlin, Jetpack Compose, CameraX)
  scripts/               # PowerShell build, cross-compile, and ADB install scripts
  progress.txt           # Session-by-session development log
```

## Build and Install

Run Rust unit tests on desktop:

```powershell
cd C:\AetherCam\rust-color-engine
cargo test
```

Cross-compile `libaether_color_engine.so` for Android `arm64-v8a`:

```powershell
powershell -ExecutionPolicy Bypass -File C:\AetherCam\scripts\build-rust-android.ps1
```

Build the debug APK (and optionally install onto a connected device via ADB):

```powershell
powershell -ExecutionPolicy Bypass -File C:\AetherCam\scripts\build-and-install.ps1 -Install
```

Pass `-RebuildRust` to force recompiling the native library, or `-DeviceSerial <serial>` when multiple ADB devices are attached.

## Presets

| ID | Preset | Character |
|---|---|---|
| `-1` | Original | Direct ISP output without Rust grading |
| `0` | Natural | Soft highlight shoulder, mild shadow lift, neutral-warm skin bias, tamed excess saturation |
| `1` | Warm Film | Golden midtones and highlights, lifted blacks, muted cool tones |
| `2` | Clean Neutral | Gentle highlight protection, near-neutral white balance, calm contrast |

Custom `.cube` files (such as exports from Lightroom or DaVinci Resolve) can be loaded directly with `Lut3D::from_cube_str` and processed via `pipeline::process_image_file_with_lut`.

## Verified Results

- Desktop unit tests (`cargo test`): 6/6 passed in 0.03s
- Native library (`libaether_color_engine.so`, release, `arm64-v8a`): 1030.4 KB
- Debug APK (`app-debug.apk`): 18.53 MB
- Runtime JNI handshake on Xiaomi POCO F5 (Android 15): `Engine initialized: aether-color-engine 0.1.0`

## Roadmap

- [x] Phase 1: Repository setup, Rust 3D LUT color engine, unit tests, and ARM64 `.so` cross-compile script
- [x] Phase 2: Android Kotlin + Jetpack Compose scaffold and JNI handshake verification
- [x] Phase 3: CameraX viewfinder, tap-to-focus, pinch-to-zoom, exposure slider, `CAPTURE_MODE_MAXIMIZE_QUALITY`, and Extensions check
- [x] Phase 4: End-to-end capture to Rust grading, before/after preview compare, live re-grading, EXIF copy, and MediaStore save
- [x] Phase 5: Debug APK build, physical device install, and runtime JNI verification on POCO F5
