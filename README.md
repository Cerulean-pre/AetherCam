# AetherCam

Minimalist Android hybrid camera combining native hardware ISP capture (Kotlin + Jetpack Compose + CameraX + Camera2Interop) with a Rust 33x33x33 3D LUT color grading engine (`cdylib` via JNI).

AetherCam pairs an iPhone-inspired dark/translucent interface with full native 4:3 capture (16MP on POCO F5), hardware OIS, calmer ISP edge sharpening, selective-HSL color grading in Rust, offline Portrait bokeh, FHD video recording, and full Camera2 manual `PRO` controls.

## Architecture

```mermaid
flowchart LR
    A[CameraX 16MP / Video / Pro] --> B[Temp JPEG q97 + EXIF]
    B --> C[JNI File-Path Handoff]
    C --> D[Rust Orient + Aspect Crop + 33x33x33 LUT]
    D --> E[Optional ML Kit Portrait Bokeh]
    E --> F[EXIF Copy + Auto-Save]
    F --> G[DCIM/AetherCam + Viewer]
```

## Key Features (v0.3.2)

- **iPhone-Inspired Dark / Translucent UI:** Pure black framing for `4:3`, `1:1`, and `9:16` ratios; edge-to-edge full-bleed viewfinder with semi-transparent dark top/bottom chrome in `Full` and `VIDEO` modes.
- **Persistent Settings:** `CameraPreferences` (`SharedPreferences`) remembers Grid, Level, Aspect Ratio, Timer, Flash, Camera Mode, Pro LUT preset, and LUT strength across app restarts.
- **Chevron Options Drawer (`v` / `^`):** Tap or swipe down the top bar to toggle Flash, Ratio (`1:1 | 4:3 | 9:16 | Full` with matching Rust center-crop), Timer (`Off / 3s / 10s`), crisp white `3x3` Grid (`1.1dp`), and Gravity Horizon Level.
- **Direct Viewfinder Exposure:** Tap anywhere to focus (yellow focus square + sun icon), then drag vertically to adjust exposure compensation live.
- **Rust Denoise + Clarity + Color Pipeline:** Parallel YCbCr chroma denoise (5-tap separable on `Cb`/`Cr`), edge-preserving 3x3 bilateral luma denoise, thresholded unsharp mask with deadzone coring (avoids sharpening flat wall noise), followed by a 33x33x33 LUT (`85%` default strength, crisp deep blacks, airy midtones, warm golden-peach tone).
- **4 Camera Modes:**
  - `VIDEO`: FHD MP4 recording with optional audio, live red duration pill, torch flash support, saved to `DCIM/AetherCam`.
  - `PHOTO`: Clean native ISP `CAPTURE_MODE_MAXIMIZE_QUALITY` graded through the Rust enhance + LUT pipeline, auto-saved to `DCIM/AetherCam`.
  - `PORTRAIT`: Auto 2x framing + offline ML Kit Selfie Segmentation background blur blended smoothly after Rust grading.
  - `PRO`: Real Camera2 manual controls (`ISO`, `Shutter`, `White Balance`, `Manual Focus`) plus `LUT` preset and strength controls.
- **Direct Native Gallery Link:** Bottom-left thumbnail automatically tracks the latest capture via `MediaStore` and opens straight into the system Gallery app (`Intent.ACTION_VIEW`), clearing temp cache files immediately after saving.

## Color Science References

The `Natural` 33x33x33 LUT profile blends natural dynamic-range control (DXOMARK/DPReview iPhone 13/14 notes) with the bright, airy, golden-peach aesthetic popularized by creator iPhone editing recipes (soft highlight compression, lifted shadows and midtones, gentle contrast, and slightly tamed neon greens with zero darkening).

## Build and Install

Run Rust unit tests on desktop:

```powershell
cd C:\AetherCam\rust-color-engine
cargo test
```

Rebuild `libaether_color_engine.so`, compile `app-debug.apk`, and install on a connected device via ADB:

```powershell
powershell -ExecutionPolicy Bypass -File C:\AetherCam\scripts\build-and-install.ps1 -RebuildRust -Install
```

## Verified Results (Xiaomi POCO F5, Android 15)

- Desktop unit tests (`cargo test`): 7/7 passed in 0.05s (including `Square` and `16:9` crop checks)
- Native library (`libaether_color_engine.so`, `arm64-v8a`, 16KB aligned): 1037.7 KB
- Debug APK (`app-debug.apk`): 30.07 MB (includes CameraX Video and offline ML Kit Selfie Segmentation)
- Live runtime logcat:
  - `Engine initialized: aether-color-engine 0.1.0`
  - `Camera bound: mode=PHOTO, lens=1, manualSensor=true, iso=50-877, expNs=73344-1000000000, mf=10.0`

## Roadmap

- [x] v0.1: Rust 3D LUT engine, JNI bridge, CameraX app, MediaStore save
- [x] v0.2: 33x33x33 selective-HSL LUT, 16MP OIS Camera2Interop capture, auto-save
- [x] v0.3: iPhone-style dark/translucent UI, chevron drawer, vertical EV drag, aspect ratio crop, grid/level, `VIDEO` / `PHOTO` / `PORTRAIT` / `PRO`
- [ ] v0.4: `PANO` multi-frame stitching mode and real-time GPU 3D LUT shader for `VIDEO`
