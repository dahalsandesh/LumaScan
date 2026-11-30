# LumaScan — High-Speed 1D & 2D Optical Barcode Scanner (v0.1.0)

**LumaScan** (`com.lumascan.scanner`) is an offline-first, industrial-grade Android barcode and QR scanner engineered to deliver dedicated hardware-scanner responsiveness on budget and mid-range Android phones.

---

## Download & Install APK

1. Download the pre-built APK directly from **[GitHub Releases](https://github.com/dahalsandesh/LumaScan/releases/tag/v0.1.0)** (`lumascan-v0.1.0-debug.apk` for direct CI-built installation, or the signed `lumascan-v0.1.0.apk` release build at `dist/lumascan-v0.1.0.apk`).
2. Transfer or download the `.apk` onto your Android device (**Android 8.0 / API 26+**).
3. Tap the downloaded APK file. If prompted, enable **Install unknown apps** for your browser or file manager (`Settings -> Apps -> Special app access -> Install unknown apps`).
4. Launch **LumaScan** and grant **Camera** permission when prompted.

> **100% Offline Ready:** LumaScan bundles the Google ML Kit barcode model directly inside the APK (`com.google.mlkit:barcode-scanning:17.3.0`), so scanning works immediately on first launch with zero Play Services download delay and zero internet requirement.

---

## Architecture & Retail-Grade Vision Pipeline

Budget smartphone cameras often struggle with glossy retail wrappers, curved cans/bottles, poor minimum focus distance, and slow full-frame RGB conversions. LumaScan addresses every bottleneck directly inside `com.lumascan.scanner.engine`:

### 1. Zero-Copy Y-Plane Luminance & Center-Strip ROI Cropping (`YPlaneProcessor`)
- CameraX `ImageAnalysis` streams raw `OUTPUT_IMAGE_FORMAT_YUV_420_888` frames with `STRATEGY_KEEP_ONLY_LATEST`.
- Instead of converting full-frame YUV to ARGB Bitmaps, `YPlaneProcessor` crops **only the active viewfinder ROI** directly from `planes[0]` (Y luminance) into a pre-allocated grayscale `NV21` buffer (`0x80` neutral chroma) with **zero per-frame heap allocations**:
  - **`1D-FAST` mode**: Crops the central ~38% horizontal strip (`[0.06, 0.31, 0.94, 0.69]`) and configures ML Kit strictly for 1D retail symbologies (`EAN-13`, `EAN-8`, `UPC-A`, `UPC-E`, `Code-128`, `Code-39`, `Code-93`, `ITF`, `Codabar`).
  - **`1D+2D` mode**: Crops the central square window (`[0.14, 0.25, 0.86, 0.75]`) and adds `QR Code`, `Data Matrix`, `PDF417`, and `Aztec`.
- Rotation-aware ROI mapping (`0°`, `90°`, `180°`, `270°`) keeps the cropped sensor window aligned with the on-screen reticle across device orientations.

### 2. High-Contrast Grayscale Mode (`HI-CON`) & Live Monochrome Viewfinder
- Toggling **`HI-CON`** runs a fast 2nd–98th percentile luminance histogram stretch (with a gentle S-boost and a flat-frame safety guard) on the cropped Y-plane buffer before ML Kit decoding.
- Simultaneously applies a hardware-layer `ColorMatrixColorFilter` (`saturation = 0`, contrast `1.65x`) onto the CameraX `PreviewView` so operators visually see crisp black-and-white bar separation in real time.

### 3. Minimum Focus Distance Fix (`1.5x` Launch Zoom + Center AF Lock)
- Launches at **`1.5x` zoom** by default (configurable in Settings: `1.0x`, `1.2x`, `1.5x`, `2.0x`) so operators can hold phones 20–25 cm away from tiny retail barcodes while keeping thin bars sharp and within optimal focus distance.
- Supports **pinch-to-zoom**, an on-screen **zoom slider**, and **quick-tap zoom presets** (`1.0x`, `1.5x`, `2.0x`, `3.0x`), safely clamped to the hardware `ZoomState.minZoomRatio..maxZoomRatio`.
- Automatically locks `CameraControl.startFocusAndMetering()` onto the center reticle on launch and after zoom changes, plus **tap-to-focus** anywhere on the preview with an animated focus ring.

### 4. Hysteresis Auto-Flash & Anti-Glare Exposure Compensation (`AutoFlashController`)
- **3-State Torch (`AUTO` / `ON` / `OFF`)**: In `AUTO`, samples mean ROI luminance every ~500ms using EMA smoothing (`alpha = 0.35`), asymmetric hysteresis thresholds (`ON <= 55`, `OFF >= 148`), and an `1800ms` switch cooldown so reflected LED light off white labels never causes strobe flicker.
- **Anti-Glare Negative EV**: Automatically applies `-2` EV steps (configurable) whenever the torch activates to prevent glossy packaging from washing out under LED glare, plus a live EV slider in the bottom deck.

### 5. Hardware Feedback, Deduplication & Persistence
- **Audio + Haptics**: Pre-synthesized 68ms dual-tone PCM hardware scanner chirp played via `AudioTrack` (`MODE_STATIC`) paired with `VibrationEffect.createOneShot` (independently toggleable).
- **Duplicate Cooldown (`ScanDeduplicator`)**: Suppresses repeated triggers of the same barcode within a configurable cooldown (default `1200ms`), while immediately accepting distinct adjacent barcodes.
- **Scan Modes**: Toggle between **Continuous Mode** (rapid multi-item checkout) and **Single-Scan Hold Mode** (freezes detection on hit until copied/shared/resumed).
- **Local History & CSV Export**: Persisted offline in app storage (`scan_history.json`) with **Grouped Quantity** (`×N` stepper) or **Chronological** views, one-tap Copy, Share, and RFC-4180 CSV export.

---

## Testing Optional Desktop Billing Push (HTTP / WebSocket)

LumaScan stays **100% offline by default**. To test real-time scan forwarding to a desktop POS terminal on the same Wi-Fi/LAN:

1. Start a local test receiver on your computer (example Python HTTP server):
   ```python
   # save as mock_pos_receiver.py and run: python3 mock_pos_receiver.py
   from http.server import BaseHTTPRequestHandler, HTTPServer

   class Handler(BaseHTTPRequestHandler):
       def do_POST(self):
           length = int(self.headers.get("Content-Length", 0))
           payload = self.rfile.read(length).decode("utf-8")
           print("SCANNED:", payload)
           self.send_response(200)
           self.end_headers()
           self.wfile.write(b'{"ok":true}')

   HTTPServer(("0.0.0.0", 8080), Handler).serve_forever()
   ```
2. Open **Settings** (gear icon) in LumaScan -> **Desktop Billing Push**.
3. Toggle **Forward Scans in Real Time** ON and enter `http://<YOUR_PC_LAN_IP>:8080/scan` (or `ws://<YOUR_PC_LAN_IP>:8080/ws` for WebSocket).
4. Tap **Test Push** or scan any barcode; LumaScan sends:
   ```json
   {"code": "4902430840200", "format": "EAN-13", "timestamp": 1732980000000, "latencyMs": 14}
   ```

---

## Building Locally

### Prerequisites
- JDK 17+ (or Android Studio JBR)
- Android SDK Platform `36` (`compileSdk 36` required by CameraX `1.7.0`, with `targetSdk 35` & `minSdk 26`) & Build-Tools `35.0.0`+

### Gradle CLI Commands
```bash
# Run JVM unit tests (YPlaneProcessor, AutoFlashController, ScanDeduplicator, CSV/JSON serialization)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build signed release APK (with keystore.properties or LUMASCAN_KEYSTORE_* env vars)
./gradlew assembleRelease
```

Or open the repository root directly in **Android Studio** and run/build the `:app` configuration.
