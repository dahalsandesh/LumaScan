package com.lumascan.scanner.engine

import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.FlashMode
import com.lumascan.scanner.model.TelemetryState
import kotlin.math.hypot

data class DetectedBarcode(
  val code: String,
  val format: String,
  val decodeLatencyMs: Long,
)

class BarcodeAnalyzer(
  private val onBarcodeDetected: (DetectedBarcode) -> Unit,
  private val onTelemetryUpdated: (TelemetryState) -> Unit,
  private val onAutoTorchChanged: (Boolean) -> Unit,
) : ImageAnalysis.Analyzer {

  private val yPlaneProcessor = YPlaneProcessor()
  private val autoFlashController = AutoFlashController()
  private val frameThrottle = FrameThrottle(minIntervalMs = 100L)

  @Volatile
  var formatMode: BarcodeFormatMode = BarcodeFormatMode.ONE_D_AND_2D

  @Volatile
  var highContrastMode: Boolean = false

  @Volatile
  var flashMode: FlashMode = FlashMode.AUTO

  @Volatile
  var isPaused: Boolean = false

  // Reuse a single BarcodeScanner instance per mode so switching 1D-FAST <-> 1D+2D avoids re-init churn
  private var oneDFastScanner: BarcodeScanner? = null
  private var oneDAnd2DScanner: BarcodeScanner? = null

  private var lastAnalyzedTimestampNs: Long = 0L
  private var smoothedFps: Float = 0f
  private var lastTelemetryPublishMs: Long = 0L
  private var lastKnownTorchState: Boolean? = null

  fun resetAutoFlash() {
    autoFlashController.reset()
    frameThrottle.reset()
    lastKnownTorchState = null
  }

  fun close() {
    runCatching { oneDFastScanner?.close() }
    runCatching { oneDAnd2DScanner?.close() }
    oneDFastScanner = null
    oneDAnd2DScanner = null
  }

  override fun analyze(imageProxy: ImageProxy) {
    val nowMs = SystemClock.elapsedRealtime()
    if (isPaused || !frameThrottle.shouldAnalyze(nowMs)) {
      imageProxy.close()
      return
    }

    val startNs = System.nanoTime()
    if (lastAnalyzedTimestampNs > 0L) {
      val deltaSec = (startNs - lastAnalyzedTimestampNs) / 1_000_000_000f
      if (deltaSec > 0.001f) {
        val instantFps = (1f / deltaSec).coerceIn(0f, 30f)
        smoothedFps = if (smoothedFps == 0f) instantFps else 0.30f * instantFps + 0.70f * smoothedFps
      }
    }
    lastAnalyzedTimestampNs = startNs

    val yPlane = imageProxy.planes.firstOrNull()
    if (yPlane == null) {
      imageProxy.close()
      return
    }

    val currentMode = formatMode
    val activeScanner = getOrCreateScanner(currentMode)
    val rotationDegrees = imageProxy.imageInfo.rotationDegrees
    val displayRoi = when (currentMode) {
      BarcodeFormatMode.ONE_D_FAST -> NormalizedRect.ONE_D_FAST_ROI
      BarcodeFormatMode.ONE_D_AND_2D -> NormalizedRect.ONE_D_2D_ROI
    }

    val cropRect = try {
      yPlaneProcessor.computeSensorCropRect(
        frameWidth = imageProxy.width,
        frameHeight = imageProxy.height,
        rotationDegrees = rotationDegrees,
        displayRoi = displayRoi,
      )
    } catch (_: IllegalArgumentException) {
      imageProxy.close()
      return
    }

    val processed = yPlaneProcessor.processYPlane(
      yBuffer = yPlane.buffer,
      rowStride = yPlane.rowStride,
      pixelStride = yPlane.pixelStride,
      crop = cropRect,
      enhanceContrast = highContrastMode,
    )

    val desiredTorch = autoFlashController.evaluate(
      flashMode = flashMode,
      rawLuminance = processed.meanLuminance,
      nowMs = nowMs,
    )
    if (lastKnownTorchState != desiredTorch) {
      lastKnownTorchState = desiredTorch
      onAutoTorchChanged(desiredTorch)
    }

    val inputImage = try {
      InputImage.fromByteArray(
        processed.nv21,
        processed.width,
        processed.height,
        rotationDegrees,
        InputImage.IMAGE_FORMAT_NV21,
      )
    } catch (_: Throwable) {
      imageProxy.close()
      return
    }

    val orientedCenterX = if (rotationDegrees == 90 || rotationDegrees == 270) {
      processed.height / 2.0
    } else {
      processed.width / 2.0
    }
    val orientedCenterY = if (rotationDegrees == 90 || rotationDegrees == 270) {
      processed.width / 2.0
    } else {
      processed.height / 2.0
    }

    activeScanner.process(inputImage)
      .addOnSuccessListener { barcodes ->
        val decodeLatencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val bestBarcode = selectCenterMostBarcode(barcodes, orientedCenterX, orientedCenterY)
        val rawValue = bestBarcode?.rawValue?.takeIf { it.isNotBlank() }
        if (bestBarcode != null && rawValue != null) {
          onBarcodeDetected(
            DetectedBarcode(
              code = rawValue,
              format = formatLabel(bestBarcode.format),
              decodeLatencyMs = decodeLatencyMs,
            ),
          )
        }
      }
      .addOnCompleteListener {
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val publishNow = SystemClock.elapsedRealtime()
        if (publishNow - lastTelemetryPublishMs >= 160L) {
          lastTelemetryPublishMs = publishNow
          onTelemetryUpdated(
            TelemetryState(
              decodeLatencyMs = elapsedMs,
              fps = smoothedFps,
              meanLuminance = autoFlashController.smoothedLuminance.toFloat(),
              autoTorchActive = desiredTorch,
            ),
          )
        }
        imageProxy.close()
      }
  }

  private fun getOrCreateScanner(mode: BarcodeFormatMode): BarcodeScanner = when (mode) {
    BarcodeFormatMode.ONE_D_FAST -> oneDFastScanner ?: buildScanner(mode).also { oneDFastScanner = it }
    BarcodeFormatMode.ONE_D_AND_2D -> oneDAnd2DScanner ?: buildScanner(mode).also { oneDAnd2DScanner = it }
  }

  private fun selectCenterMostBarcode(
    barcodes: List<Barcode>,
    centerX: Double,
    centerY: Double,
  ): Barcode? {
    if (barcodes.isEmpty()) return null
    if (barcodes.size == 1) return barcodes.first()

    return barcodes
      .filter { !it.rawValue.isNullOrBlank() }
      .minByOrNull { barcode ->
        val box = barcode.boundingBox ?: return@minByOrNull Double.MAX_VALUE
        hypot(box.exactCenterX() - centerX, box.exactCenterY() - centerY)
      }
  }

  private fun buildScanner(mode: BarcodeFormatMode): BarcodeScanner {
    val options = when (mode) {
      // Strictly pruned to core 1D retail formats for maximum speed & thermal efficiency
      BarcodeFormatMode.ONE_D_FAST -> BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
          Barcode.FORMAT_EAN_13,
          Barcode.FORMAT_EAN_8,
          Barcode.FORMAT_UPC_A,
          Barcode.FORMAT_UPC_E,
          Barcode.FORMAT_CODE_128,
          Barcode.FORMAT_CODE_39,
          Barcode.FORMAT_ITF,
        )
        .build()

      BarcodeFormatMode.ONE_D_AND_2D -> BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
          Barcode.FORMAT_EAN_13,
          Barcode.FORMAT_EAN_8,
          Barcode.FORMAT_UPC_A,
          Barcode.FORMAT_UPC_E,
          Barcode.FORMAT_CODE_128,
          Barcode.FORMAT_CODE_39,
          Barcode.FORMAT_CODE_93,
          Barcode.FORMAT_ITF,
          Barcode.FORMAT_CODABAR,
          Barcode.FORMAT_QR_CODE,
          Barcode.FORMAT_DATA_MATRIX,
          Barcode.FORMAT_PDF417,
          Barcode.FORMAT_AZTEC,
        )
        .build()
    }
    return BarcodeScanning.getClient(options)
  }

  companion object {
    fun formatLabel(mlKitFormat: Int): String = when (mlKitFormat) {
      Barcode.FORMAT_EAN_13 -> "EAN-13"
      Barcode.FORMAT_EAN_8 -> "EAN-8"
      Barcode.FORMAT_UPC_A -> "UPC-A"
      Barcode.FORMAT_UPC_E -> "UPC-E"
      Barcode.FORMAT_CODE_128 -> "CODE-128"
      Barcode.FORMAT_CODE_39 -> "CODE-39"
      Barcode.FORMAT_CODE_93 -> "CODE-93"
      Barcode.FORMAT_ITF -> "ITF"
      Barcode.FORMAT_CODABAR -> "CODABAR"
      Barcode.FORMAT_QR_CODE -> "QR"
      Barcode.FORMAT_DATA_MATRIX -> "DATA MATRIX"
      Barcode.FORMAT_PDF417 -> "PDF417"
      Barcode.FORMAT_AZTEC -> "AZTEC"
      else -> "BARCODE"
    }
  }
}
