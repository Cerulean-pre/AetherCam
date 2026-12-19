# AetherCam

Hybrid Android camera built around native ISP capture (Kotlin + CameraX) and a Rust 3D LUT color grading engine (`cdylib` via JNI).

AetherCam keeps hardware ISP benefits such as multi-frame denoising and night/HDR extensions while applying custom tone mapping, highlight roll-off, and tetrahedral 3D LUT interpolation in Rust for calmer, more natural skin tones and softer highlights.

## Architecture

```mermaid
flowchart LR
    A[CameraX ISP Capture] --> B[Temp JPEG + EXIF]
    B --> C[JNI File-Path Handoff]
    C --> D[Rust Color Engine]
    D --> E[Highlight Roll-off + 3D LUT]
    E --> F[Rayon Parallel Grading]
    F --> G[Graded JPEG]
    G --> H[MediaStore Gallery]
```

Passing file paths instead of raw `ByteArray` buffers over JNI avoids duplicating full-resolution bitmaps on the JVM heap and prevents OOM crashes on high-megapixel captures.

## Tech Stack

- **Android Layer:** Kotlin, Jetpack Compose, Material 3, CameraX (`CAPTURE_MODE_MAXIMIZE_QUALITY`), CameraX Extensions, ExifInterface, MediaStore
- **Color Engine:** Rust (`aether_color_engine`), `image` (JPEG/PNG codec), `rayon` (parallel row processing), `jni` (Android bridge)
- **Color Science:** sRGB/linear conversion, luminance-preserving highlight shoulder roll-off, Adobe `.cube` 3D LUT parser, 6-tetrahedra interpolation
- **Target Device:** Android `arm64-v8a` (tested against Xiaomi POCO F5, Android 15 / API 35, 16KB page-size linker alignment)

## Project Structure

```text
AetherCam/
  rust-color-engine/     # Rust cdylib crate (LUT parser, presets, pipeline, JNI bridge)
  scripts/               # PowerShell build scripts (Android NDK cross-compile)
  android/               # Native Android app (planned in Phase 2+)
  progress.txt           # Session-by-session development log
```

## Build and Test

Run Rust unit tests on desktop:

```powershell
cd C:\AetherCam\rust-color-engine
cargo test
```

Cross-compile `libaether_color_engine.so` for Android `arm64-v8a` (auto-detects NDK and places the library under `android/app/src/main/jniLibs/arm64-v8a/`):

```powershell
powershell -ExecutionPolicy Bypass -File C:\AetherCam\scripts\build-rust-android.ps1
```

## Presets

| ID | Preset | Character |
|---|---|---|
| `0` | Natural | Soft highlight shoulder, mild shadow lift, neutral-warm skin bias, tamed excess saturation |
| `1` | Warm Film | Golden midtones and highlights, lifted blacks, muted cool tones |
| `2` | Clean Neutral | Gentle highlight protection, near-neutral white balance, calm contrast |

Custom `.cube` files (such as exports from Lightroom or DaVinci Resolve) can be loaded directly with `Lut3D::from_cube_str` and processed via `pipeline::process_image_file_with_lut`.

## Roadmap

- [x] Phase 1: Repository setup, Rust 3D LUT color engine, unit tests, and ARM64 `.so` cross-compile script
- [ ] Phase 2: Android Kotlin + Jetpack Compose scaffold and JNI handshake verification
- [ ] Phase 3: CameraX viewfinder, tap-to-focus, exposure slider, `CAPTURE_MODE_MAXIMIZE_QUALITY`, and Extensions check
- [ ] Phase 4: End-to-end capture to Rust grading, before/after preview compare, EXIF copy, and MediaStore save
- [ ] Phase 5: APK build, physical device install, and runtime benchmark on POCO F5
