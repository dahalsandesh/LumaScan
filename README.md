# LumaScan

Fast, offline-first 1D barcode and 2D QR scanner for Android (`Android 8.0+` / API 26+), engineered like a dedicated wireless handheld retail/warehouse scanner.

Built to scan glossy, curved, distant, or poorly lit product barcodes quickly with low battery drain, simple everyday controls, and clean separation between operator usage and developer configuration.

---

## Install on Android

1. Download **`LumaScan-v0.6.0.apk`** from **[Releases](https://github.com/dahalsandesh/LumaScan/releases/tag/v0.6.0)**.
2. Open the `.apk` on your phone (allow **Install unknown apps** if Android asks).
3. Grant Camera permission and scan — decoding runs 100% offline on the device.

---

## Everyday Workflow (Simple Operator UI)

- **Hold Trigger Mode (Default):** Point at a barcode -> multi-frame verified scan -> locks in `HOLD` with beep, vibration, and `+1` quick-count button while pausing camera analysis & reticle animations to save battery. Tap anywhere on the screen, tap **Scan Next**, or press **Volume Up/Down** to scan the next item.
- **Anti-Partial & Catalog Mode:** Built-in 2-frame consensus (`3-frame` for warehouse cartons) + crop-border quiet-zone guard rejects cropped half-barcodes. Enable **Catalog Mode (Mapped Items Only)** in Settings so staff only accept known saved products.
- **Map Item Names, Bulk Import & Download CSV:** Tap **Map Item** (or **Import** in History to load a SKU CSV sheet) to store **Item Name**, **SKU / Category**, **Unit / Price**, and **Notes** locally, then tap **Download CSV** to save directly to **`Downloads/LumaScan/`**.

---

## Where LumaScan Fits Best

- **Retail Counters & Wireless POS:** Pair a phone to your laptop over local Wi-Fi in one scan (`Settings -> Scan Pairing QR`) and stream scans live via HTTP/WebSocket.
- **Warehouse & Stock Count:** Tally unique SKUs (`×1`, `×2`, `×3`...), label custom items offline, and download inventory **CSV** reports directly to phone storage.
- **Receiving Docks & Field Delivery:** Auto-zoom steps in on distant boxes and resets cleanly back to `1.5x` on the next item so subsequent close-range scans never stay zoomed in.

---

## Architecture & Two-Part Reuse Boundary

LumaScan is designed as a **100% self-contained scanner device app** that an external Inventory Management app can build on without modifying this repo:

```mermaid
flowchart LR
    Cam["CameraX <=720p YUV_420_888"] --> Gate["clearAnalyzer on Hold / unbindAll on Idle"]
    Gate --> YPlane["Adaptive Throttle + Raw Y-Plane (+ Contrast Rescue)"]
    YPlane --> MLKit["Bundled ML Kit Offline (1D-Priority + 2D)"]
    MLKit --> Reset["Auto-Reset Zoom & EV Per Item + Scene-Clear Dedup"]
    Reset --> Out["CSV/JSON Downloads · Wi-Fi POS Bridge · ACTION_SCAN Intent"]
```

- **Clone / Embed Core:** Copy or extend `engine/` (Y-plane, adaptive optical controllers, deduplicator), `model/`, `contract/`, and `data/` directly inside a dedicated inventory repository.
- **Invoke Directly via Android Intent (`LumaScanContract`):** Any separate Android inventory app can launch `com.lumascan.scanner.ACTION_SCAN` with `startActivityForResult` / `ActivityResultContracts` and receive:
  - `barcode_code` (`String`)
  - `barcode_format` (`String`)
  - `decode_latency_ms` (`Long`)
  - `timestamp_ms` (`Long`)
  - `item_name` / `item_category` (if mapped locally)

---

## Developer & Advanced Settings

Open **Settings -> Enable Developer Mode** to unlock low-level hardware controls (hidden from normal operators):

- **Scanner Power Profile:** `Battery Saver (~9–18 FPS)` vs `High Speed (~14–26 FPS)` adaptive analyzer cadence (`clearAnalyzer()` when Hold-locked, `unbindAll()` on idle).
- **Decoder Priority:** `Auto (1D Priority)`, `1D Fast`, or `1D + 2D`.
- **Contrast Pipeline:** `Auto Rescue` (raw first, stretch only when stubborn), `High Contrast (+ Monochrome Preview)`, or `Raw Y-Plane`.
- **Exposure (EV) Engine & Default Launch Zoom:** Override anti-glare EV or set launch magnification (`1.0x–2.0x`).
- **Duplicate Gate:** Switch Continuous mode between `Leave View Gate` and `Timed Cooldown (400–4000ms)`.
- **Hardware LED Strobe & Live Telemetry Overlay:** Optional 55ms LED confirmation flash and real-time FPS/Luma/DR/Edges readout.

---

## Live Desktop POS Receiver (`tools/desktop-receiver`)

No extra packages needed — uses standard Python 3:

```bash
# HTTP POST mode (default)
python3 tools/desktop-receiver/receiver.py --port 8080

# Or WebSocket mode
python3 tools/desktop-receiver/receiver.py --port 8080 --ws
```

Keep your phone and laptop on the same Wi-Fi, open **Settings -> Scan Pairing QR**, and point at the terminal QR.
Once paired, open **`http://localhost:8080`** in your laptop browser for the live auto-updating **Web POS Dashboard** (item names, SKU counts, audio beep toggle, CSV download, and real-time stream).

---

## Build from Source

Requires JDK 17+, Android SDK Platform `36` (`targetSdk 35`, `minSdk 26`), and Build-Tools `35.0.0`+.

```bash
./gradlew testDebugUnitTest   # Run JVM unit tests
./gradlew assembleRelease     # Build minified APK
```
