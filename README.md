# Aether

Wink-style Android photo enhancer and iPhone-look color editor powered by a native Rust image engine (`cdylib` via JNI).

Instead of replacing the device's stock multi-frame camera ISP, Aether lets you capture with your default camera (or pick photos from WhatsApp and social apps), then enhances clarity, cleans indoor color noise, and applies calibrated 33x33x33 3D LUT styles locally in Rust.

## Architecture

```mermaid
flowchart LR
    A[Android Photo Picker] --> B[Temp File + EXIF]
    B --> C[JNI File-Path Handoff]
    C --> D[Rust Photo Engine]
    D --> E[YCbCr Denoise + Multi-Scale Clarity]
    E --> F[33x33x33 LUT + Light/Warmth]
    F --> G[Preview Split Slider / Full-Res Save]
    G --> H[DCIM/AetherCam + Share]
```

## Features

- **Rust Image Engine (`aether_photo_engine`):**
  - Parallel YCbCr chroma denoise (5-tap separable blur on `Cb`/`Cr`) and edge-preserving 3x3 bilateral luma denoise.
  - Multi-scale detail enhancement (fine unsharp mask with deadzone coring + subtle mid-scale clarity).
  - Optional `HD` mode with 1.5x CatmullRom upscaling for low-resolution images (`< 1800px`, capped at `2400px`).
  - 4 calibrated 33x33x33 3D LUT styles with tetrahedral interpolation: `Natural`, `Glow`, `Rich`, and `Cool` (plus `Original`).
  - Fine-tune sliders for `Strength`, `Clarity`, `Light`, and `Warmth`.
- **Clean Flat UI (No Gradients):**
  - Inspired by `MyGolas` light neutral palette (`#F3F6FB` canvas, `#FFFFFF` cards, `#E2E8F0` borders, `#18202C` ink, `#7C6EE6` lavender, `#2EB086` mint).
  - Home screen with auto-cycling recent photo showcase, 3-column thumbnail grid, and single `Pick Photo` CTA.
  - Interactive Before / After split slider in the editor, `HD` toggle, `Share`, and full-resolution EXIF-preserving `Save` to `DCIM/AetherCam`.
- **Zero Camera / ML Bloat:** Uses Android Photo Picker (`PickVisualMedia`), `ExifInterface`, and `MediaStore` with no runtime camera or storage permissions required.

## Tech Stack

- **Android:** Kotlin 2.2.10, Jetpack Compose (Material 3), Photo Picker, ExifInterface, MediaStore, Coroutines
- **Rust Engine:** `image` 0.25 (JPEG/PNG/WebP), `rayon` 1.12, `jni` 0.21
- **Build Toolchain:** Gradle 9.9.2, AGP 9.5.2, NDK 28.2 (`aarch64-linux-android24-clang`, 16KB page-size aligned)

## Project Structure

```text
AetherCam/
  rust-color-engine/     # Rust cdylib crate (LUT, styles, YCbCr enhance, pipeline, JNI)
  android/               # Native Android app (Kotlin, Jetpack Compose)
  scripts/               # PowerShell build, cross-compile, and ADB install scripts
  progress.txt           # Development log
```

## Build and Install

Run Rust unit tests on desktop:

```powershell
cd C:\AetherCam\rust-color-engine
cargo test
```

Cross-compile `libaether_photo_engine.so`, build `app-debug.apk`, and install via ADB:

```powershell
powershell -ExecutionPolicy Bypass -File C:\AetherCam\scripts\build-and-install.ps1 -RebuildRust -Install
```

## Verified Results (Xiaomi POCO F5, Android 15)

- Rust unit tests (`cargo test`): 6/6 passed (`0.12s`)
- Native library (`libaether_photo_engine.so`, `arm64-v8a`, 16KB aligned): `1312.4 KB`
- Debug APK (`app-debug.apk`): `16.71 MB`
- Live runtime logcat: `Engine initialized: aether-photo-engine 1.0.0` (zero crashes)
