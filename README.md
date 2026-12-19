# AetherCam

Minimalist Android hybrid camera combining native hardware ISP capture (Kotlin + Jetpack Compose + CameraX + Camera2Interop) with a Rust 33x33x33 3D LUT color grading engine (`cdylib` via JNI).

AetherCam unlocks full native 4:3 resolution (16MP on POCO F5) with hardware OIS and calmer ISP edge sharpening, then grades every capture locally in Rust toward an iPhone 13/14 Standard color profile (clean neutral grays, soft highlight roll-off, specular desaturation, natural skin tones, and restrained greens/blues) while auto-saving directly to `DCIM/AetherCam`.

## Architecture

```mermaid
flowchart LR
    A[CameraX 16MP + OIS] --> B[Temp JPEG q97 + EXIF]
    B --> C[JNI File-Path Handoff]
    C --> D[Rust 33x33x33 LUT + HSL]
    D --> E[Rayon Parallel Grading]
    E --> F[EXIF Copy + Auto-Save]
    F --> G[DCIM/AetherCam + Thumbnail]
```

Passing file paths instead of raw `ByteArray` buffers over JNI avoids duplicating full-resolution bitmaps on the JVM heap and prevents OOM crashes on high-megapixel captures.

## Key Features (v0.2)

- **Native High-Res ISP Capture:** Full native 4:3 `ResolutionSelector` (`4624x3472`, 16MP on POCO F5 rear sensor), `CAPTURE_MODE_MAXIMIZE_QUALITY`, JPEG quality 97, and `Camera2Interop` enabling hardware OIS, high-quality noise reduction, chromatic aberration correction, and calmer edge sharpening (`EDGE_MODE_FAST`).
- **iPhone 13/14 Standard Inspired Color Profile:** 33x33x33 3D LUT generated in Rust with tetrahedral interpolation, linear-space highlight shoulder roll-off, specular highlight desaturation, clean blacks, near-neutral gray anchor, and selective per-hue HSL adjustments (skin, yellows, foliage greens, sky blues, reds).
- **Minimalist Spacious UI:** Clean warm-neutral canvas with generous negative space, icon-only top bar (Flash + collapsible EV slider), 4:3 viewfinder with tap-to-focus, pinch-to-zoom, `1x`/`2x` zoom pills, tiny `PHOTO` label, iPhone-style shutter button, and live thumbnail viewer.
- **Uninterrupted Auto-Save Flow:** Every capture grades in Rust on `Dispatchers.IO`, preserves EXIF metadata (`TAG_ORIENTATION` normalized upright), and auto-saves via `MediaStore` (`DCIM/AetherCam`). Tapping the bottom-left thumbnail opens a clean viewer with press-and-hold `ORIGINAL` comparison and one-tap delete.
- **Android 15 Ready:** Built with 16KB page-size linker alignment (`-Wl,-z,max-page-size=16384`) and `useLegacyPackaging = false`.

## Tech Stack

- **Android Layer:** Kotlin 2.2.10, Jetpack Compose (Material 3), CameraX 1.4.2 (`camera2-interop`, `extensions`), ExifInterface, MediaStore, Coroutines
- **Color Engine:** Rust (`aether_color_engine`), `image` 0.25 (JPEG/PNG), `rayon` 1.12, `jni` 0.21
- **Build Toolchain:** Gradle 9.9.2, AGP 9.5.2, NDK 28.2 (`aarch64-linux-android24-clang`)
- **Verified Target:** Xiaomi POCO F5 (`23049PCD8G`, OmniVision OV64B, Android 15 / API 35, `arm64-v8a`)

## Project Structure

```text
AetherCam/
  rust-color-engine/     # Rust cdylib crate (LUT parser, selective-HSL presets, pipeline, JNI)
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

Cross-compile `libaether_color_engine.so`, build `app-debug.apk`, and install on a connected device via ADB:

```powershell
powershell -ExecutionPolicy Bypass -File C:\AetherCam\scripts\build-and-install.ps1 -RebuildRust -Install
```

## Verified Results

- Desktop unit tests (`cargo test`): 6/6 passed in 0.04s (including neutral gray balance and neon green calming checks on the 33x33x33 LUT)
- Native library (`libaether_color_engine.so`, release, `arm64-v8a`): 1032.7 KB
- Debug APK (`app-debug.apk`): 19.54 MB
- Xiaomi POCO F5 runtime benchmark (v0.1, 4MP): `1728x2304` graded in `169ms` to `193ms`
- Xiaomi POCO F5 live camera bind (v0.2, 16MP 4:3 + OIS): `Engine initialized: aether-color-engine 0.1.0`, `Camera bound: lens=1, ext=STD, supported=STD` (zero crashes, ~0.6s bind time)
