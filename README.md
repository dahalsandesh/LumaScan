# LumaScan — High-Speed 1D & 2D Optical Barcode Scanner (v0.2.0)

**LumaScan** (`com.lumascan.scanner`) is an offline-first, industrial-grade Android barcode and QR scanner engineered to deliver dedicated hardware-scanner responsiveness on budget and mid-range Android phones.

---

## Download & Install APK

1. Download **`lumascan-v0.2.0.apk`** directly from **[GitHub Releases](https://github.com/dahalsandesh/LumaScan/releases/tag/v0.2.0)** (also built locally at `dist/lumascan-v0.2.0.apk`).
2. Transfer or download the `.apk` onto your Android device (**Android 8.0 / API 26+**).
3. Tap the downloaded APK file. If prompted, enable **Install unknown apps** for your browser or file manager (`Settings -> Apps -> Special app access -> Install unknown apps`).
4. Launch **LumaScan** and grant **Camera** permission when prompted.

> **100% Offline Ready:** LumaScan bundles Google ML Kit (`com.google.mlkit:barcode-scanning:17.3.0`), an offline GS1 country-prefix decoder, and a local Room product cache directly inside the APK.

---

## What's New in v0.2.0

### Battery, Thermal & Lightweight Optimizations
- **720p Analysis Cap:** `ImageAnalysis` uses `ResolutionSelector` targeting `1280x720` (`FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER`) with `STRATEGY_KEEP_ONLY_LATEST`.
- **8–10 FPS Inference Throttling (`FrameThrottle`):** Enforces a minimum `100ms` interval between ML Kit inference passes while immediately closing skipped frames so camera buffers never stall.
- **Zero-Allocation Reuse & Pruned 1D Formats:** Reuses pre-allocated `YPlaneProcessor` buffers and caches one `BarcodeScanner` instance per mode; `1D-FAST` restricts decoding solely to `EAN-13`, `EAN-8`, `UPC-A`, `UPC-E`, `CODE-128`, `CODE-39`, and `ITF`.
- **Auto-Idle Standby & Sheet Pause:** Automatically turns OFF the LED torch, pauses `ImageAnalysis`, and displays a dark **"Scanner Paused — Tap anywhere to resume"** overlay after 60s of inactivity (configurable `30s`/`60s`/`120s` + **Always-On** counter mode in Settings), as well as whenever History, Settings, or Product Editor sheets open.

### Offline GS1 Origin & Free Multi-API Product Lookup
- **0ms GS1 Country-Prefix Decoder (`Gs1CountryDecoder`):** Instantly displays origin country + flag emoji (`🇮🇳 India`, `🇨🇳 China`, `🇹🇭 Thailand`, `🇻🇳 Vietnam`, `🇰🇷 South Korea`, `🇯🇵 Japan`, `🇺🇸 USA / Canada`, `🇬🇧 UK`, `🇩🇪 Germany`, `🏪 In-Store / Internal`, etc.) offline on every retail scan.
- **Room Local Product Cache (`LumaScanDatabase`):** Caches resolved and custom products locally for `0ms` offline repeat scans.
- **Zero-Key API Fallback Chain (with Offline-Only toggle):**
  - **ISBN-13 (`978`/`979`):** `openlibrary.org`
  - **Retail Barcodes:** `OpenFoodFacts` -> `OpenProductsFacts` -> `OpenBeautyFacts` -> `UPCitemdb` (`3.5s` timeout, `LumaScan/0.2.0 (Android)` User-Agent, graceful HTTP `429` handling).
- **1-Tap Custom Local Product Save:** Inline **"Add Product Name"** / Edit sheet to save Name, Brand, Pack Size, Category, and Price/Note directly into Room.

### Retail & ERP Upgrades
- **Volume-Button Physical Trigger:** Intercepts `Volume Up / Down` to trigger or resume scans in `Hold` mode.
- **Batch / Inventory Count Mode:** Aggregates scans with `×N` quantity steppers, resolved product names, and one-tap **CSV** & **JSON** Share Sheet exports.
- **Scan from Gallery:** Photo Picker (`PickVisualMedia`) button on the top HUD decodes barcodes/QR codes from saved photos or screenshots.
- **1-Tap QR Desktop Pairing + Telemetry Overlay:** Scan `lumascan://pair?url=...` from Settings -> **Scan Pairing QR**, and toggle the **Developer Telemetry Overlay** for analyzed FPS, Y-plane brightness, decode ms, zoom ratio, and cache/API lookup timings.

---

## Testing Desktop Billing Push (`tools/desktop-receiver/`)

LumaScan includes a zero-dependency Python 3 test receiver that listens for **both HTTP POST (`/scan`) and WebSocket (`/ws`)** on the same port and prints a scannable pairing QR directly in your terminal:

```bash
# HTTP POST mode (default)
python3 tools/desktop-receiver/receiver.py --port 8080

# Or WebSocket mode
python3 tools/desktop-receiver/receiver.py --port 8080 --ws
```

1. Ensure your Android phone and computer are on the same Wi-Fi/LAN.
2. In LumaScan, open **Settings -> Scan Pairing QR** and point the camera at the QR printed in your terminal.
3. Scan any barcode; the desktop terminal logs incoming JSON payloads live:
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
# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build signed release APK (with keystore.properties or LUMASCAN_KEYSTORE_* env vars)
./gradlew assembleRelease
```
