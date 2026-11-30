# LumaScan

Fast, offline-first 1D barcode and QR scanner for Android (`Android 8.0+` / API 26+).

Built to make ordinary budget and mid-range phones scan glossy, curved, distant, or poorly lit product barcodes without cloud delays or clunky UI.

---

## Install on Android

1. Download **`LumaScan-v0.3.0.apk`** from **[Releases](https://github.com/dahalsandesh/LumaScan/releases/tag/v0.3.0)**.
2. Open the `.apk` on your phone (allow **Install unknown apps** if Android asks).
3. Grant Camera permission and start scanning — the barcode model runs 100% offline on the device.

---

## Where LumaScan Fits Best

- **Retail Billing & POS Counters:** Pair a phone over local Wi-Fi in one scan (`Settings -> Scan Pairing QR`) and stream scanned barcodes straight into your billing terminal.
- **Warehouse & Stock Inventory:** Switch History to **Batch / Inventory Count** to tally quantities (`×1`, `×2`, `×3`...) and export `CSV` or `JSON` into Excel or your ERP.
- **Grocery, Pharmacy & Small Shops:** Offline GS1 prefix lookup identifies country of origin immediately; unknown local SKUs can be saved once with name, category, and price/shelf note for instant offline lookup next time.
- **Bookstores & Libraries:** `978` / `979` ISBN-13 barcodes automatically resolve book title, publisher, and page count via Open Library.
- **Receiving Docks & Field Delivery:** Auto-zoom helps read labels further away, auto-contrast handles faded thermal stickers, and physical Volume buttons work as a quick scan trigger in Hold mode.

---

## How It Works Under the Hood

Most phone scanners stall because they convert full 4K camera frames to color Bitmaps every frame. LumaScan reads only the grayscale luminance channel (`Y` plane), adapts automatically to lighting and label distance, and keeps battery draw low:

```mermaid
flowchart LR
    Cam["CameraX <=720p YUV_420_888"] --> Throttle["100ms Throttle (<=10 FPS)"]
    Throttle --> YPlane["Y-Plane ROI Crop + Edge & Luma Metrics"]
    YPlane --> Adapt["Auto-Contrast / Auto-EV / Auto-Flash / Auto-Zoom"]
    Adapt --> MLKit["Bundled ML Kit (2:1 1D-Priority / 2D)"]
    MLKit --> Cache["0ms GS1 Origin + Room Cache (+ Free API Fallback)"]
    MLKit --> Out["History Batch Count / CSV & JSON / Wi-Fi POS Push"]
```

### Automatic by Default, Developer Controls When Needed

By default, normal users only see what they need on screen: **Light (`Auto / On / Off`)**, **Zoom presets (`1.0x / 1.5x / 2.5x`)**, **Continuous vs Hold**, **Beep**, and **Vibrate**. Everything else adapts automatically:

- **Auto Contrast:** Measures dynamic range in the scan box and stretches faint, shadowed, or dark blue-on-black prints before decoding—without distorting crisp labels.
- **Auto Anti-Glare EV:** Drops exposure slightly when glossy packaging or the LED flash clips highlights.
- **Auto Distant Zoom:** If dense barcode bars are visible in the center but haven't decoded yet, zoom gently steps up toward `2.0x–3.0x` and resets once clear.
- **Auto 1D-Priority:** Checks fast 1D retail formats (`EAN-13`, `UPC-A`, `Code-128`, etc.) twice as often and favors them over nearby marketing QR tags, while still catching QR codes automatically.
- **Auto Standby:** Pauses the camera and kills the LED torch after 60 seconds of inactivity (or whenever you open History/Settings).

Need manual overrides? Turn on **Developer & Advanced Settings** in Settings to unlock manual contrast/monochrome preview, manual EV steps, decoder priority, live telemetry overlay, and the trial **Laser-Flash Sensation** confirmation pulse.

---

## Live Desktop POS Receiver (`tools/desktop-receiver`)

No extra packages needed—uses standard Python 3:

```bash
# HTTP POST mode (default)
python3 tools/desktop-receiver/receiver.py --port 8080

# Or WebSocket mode
python3 tools/desktop-receiver/receiver.py --port 8080 --ws
```

1. Keep your phone and computer on the same Wi-Fi.
2. Open **Settings -> Scan Pairing QR** in LumaScan and point at the QR printed in your terminal.
3. Scanned items appear live as JSON:
   ```json
   {"code": "4902430840200", "format": "EAN-13", "timestamp": 1732980000000, "latencyMs": 14}
   ```

---

## Build from Source

Requires JDK 17+, Android SDK Platform `36` (`targetSdk 35`, `minSdk 26`), and Build-Tools `35.0.0`+.

```bash
./gradlew testDebugUnitTest   # Run JVM unit tests
./gradlew assembleRelease     # Build minified APK
```
