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
import com.lumascan.scanner.model.CameraPowerProfile
import com.lumascan.scanner.model.ContrastMode
import com.lumascan.scanner.model.EvMode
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
  private val onFrameBarcodesObserved: (Set<Pair<String, String>>, Long) -> Unit,
  private val onTelemetryUpdated: (TelemetryState) -> Unit,
  private val onAutoTorchChanged: (Boolean) -> Unit,
  private val onAdaptiveEvChanged: (Int) -> Unit,
  private val onAutoZoomRequested: (Float) -> Unit,
  private val onScanQualityHint: (String?) -> Unit = {},
) : ImageAnalysis.Analyzer {

  private val yPlaneProcessor = YPlaneProcessor()
  private val autoFlashController = AutoFlashController()
  private val autoExposureController = AutoExposureController()
  private val autoZoomController = AutoZoomController()
  private val frameThrottle = FrameThrottle()
  private val consensusGate = BarcodeConsensusGate()
  private val scannerLock = Any()

  @Volatile
  var formatMode: BarcodeFormatMode = BarcodeFormatMode.AUTO_1D_PRIORITY

  @Volatile
  var allowUnchecked1DFormats: Boolean = false

  @Volatile
  var bypassConsensus: Boolean = false

  @Volatile
  var contrastMode: ContrastMode = ContrastMode.AUTO

  @Volatile
  var flashMode: FlashMode = FlashMode.AUTO

  @Volatile
  var evMode: EvMode = EvMode.AUTO

  @Volatile
  var manualEvSteps: Int = 0

  @Volatile
  var evMinIndex: Int = 0

  @Volatile
  var evMaxIndex: Int = 0

  @Volatile
  var autoZoomEnabled: Boolean = true

  @Volatile
  var currentZoomRatio: Float = 1.5f

  @Volatile
  var minZoomRatio: Float = 1.0f

  @Volatile
  var maxZoomRatio: Float = 4.0f

  @Volatile
  var defaultLaunchZoom: Float = 1.5f

  @Volatile
  var cameraPowerProfile: CameraPowerProfile = CameraPowerProfile.BATTERY_SAVER
    set(value) {
      field = value
      frameThrottle.updateIntervals(value.idleIntervalMs, value.burstIntervalMs)
    }

  @Volatile
  var isPaused: Boolean = false

  // Reuse single BarcodeScanner instances per mode to eliminate native re-init churn
  private var oneDFastScanner: BarcodeScanner? = null
  private var cachedAllowUnchecked1D: Boolean? = null
  private var oneDAnd2DScanner: BarcodeScanner? = null

  private var analyzedFrameCount: Long = 0L
  private var struggleContrastFrames: Int = 0
  private var edgeClippedStreak: Int = 0
  private var lastQualityHint: String? = null
  private var lastAnalyzedTimestampNs: Long = 0L
  private var smoothedFps: Float = 0f
  private var lastTelemetryPublishMs: Long = 0L
  private var lastKnownTorchState: Boolean? = null
  private var lastKnownEvSteps: Int? = null

  fun notifyManualZoom() {
    autoZoomController.onManualZoom(SystemClock.elapsedRealtime())
  }

  fun resetForNextItem() {
    autoZoomController.reset()
    autoExposureController.resetToBaseline(
      isTorchActive = autoFlashController.isTorchActive,
      minEv = evMinIndex,
      maxEv = evMaxIndex,
    )
    consensusGate.reset()
    struggleContrastFrames = 0
    edgeClippedStreak = 0
    publishQualityHint(null)
    frameThrottle.reset()
    lastKnownEvSteps = null
  }

  fun resetControllers() {
    autoFlashController.reset()
    autoExposureController.reset()
    autoZoomController.reset()
    consensusGate.reset()
    frameThrottle.reset()
    struggleContrastFrames = 0
    edgeClippedStreak = 0
    publishQualityHint(null)
    lastKnownTorchState = null
    lastKnownEvSteps = null
  }

  fun close() {
    synchronized(scannerLock) {
      runCatching { oneDFastScanner?.close() }
      runCatching { oneDAnd2DScanner?.close() }
      oneDFastScanner = null
      cachedAllowUnchecked1D = null
      oneDAnd2DScanner = null
    }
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

    val frameIdx = analyzedFrameCount++
    val configuredMode = formatMode
    val includeUnchecked1D = allowUnchecked1DFormats
    val passUses2D = when (configuredMode) {
      BarcodeFormatMode.ONE_D_FAST -> false
      BarcodeFormatMode.ONE_D_AND_2D -> true
      BarcodeFormatMode.AUTO_1D_PRIORITY -> (frameIdx % 3L) == 2L
    }

    val activeScanner = if (passUses2D) getOrCreate2DScanner() else getOrCreate1DScanner(includeUnchecked1D)
    // Keep AUTO_1D_PRIORITY on ONE_D_2D_ROI so tall/skewed 1D labels never get cropped out
    val displayRoi = if (configuredMode == BarcodeFormatMode.ONE_D_FAST) {
      NormalizedRect.ONE_D_FAST_ROI
    } else {
      NormalizedRect.ONE_D_2D_ROI
    }
    val rotationDegrees = imageProxy.imageInfo.rotationDegrees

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

    // Alternate raw Y-plane -> contrast rescue -> occasional inverted rescue only when struggling
    val useRescueContrast = struggleContrastFrames >= 3 && (frameIdx % 2L == 0L)
    val useInvertedContrast = struggleContrastFrames >= 5 && (frameIdx % 4L == 3L)

    val processed = yPlaneProcessor.processYPlane(
      yBuffer = yPlane.buffer,
      rowStride = yPlane.rowStride,
      pixelStride = yPlane.pixelStride,
      crop = cropRect,
      contrastMode = contrastMode,
      rescueContrastActive = useRescueContrast,
      invertLuminance = useInvertedContrast,
    )

    frameThrottle.notifyBarcodeSignal(
      hasBarcodeEdges = processed.centerEdgeEnergy >= 12,
      nowMs = nowMs,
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

    val desiredEv = autoExposureController.evaluate(
      evMode = evMode,
      manualEvSteps = manualEvSteps,
      meanLuminance = processed.meanLuminance,
      clippedHighlightRatio = processed.clippedHighlightRatio,
      isTorchActive = desiredTorch,
      minEv = evMinIndex,
      maxEv = evMaxIndex,
      nowMs = nowMs,
    )
    if (lastKnownEvSteps != desiredEv) {
      lastKnownEvSteps = desiredEv
      onAdaptiveEvChanged(desiredEv)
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

    val orientedWidth = if (rotationDegrees == 90 || rotationDegrees == 270) {
      processed.height
    } else {
      processed.width
    }
    val orientedHeight = if (rotationDegrees == 90 || rotationDegrees == 270) {
      processed.width
    } else {
      processed.height
    }
    val orientedCenterX = orientedWidth / 2.0
    val orientedCenterY = orientedHeight / 2.0

    var candidateDecodedInPass = false
    var edgeClippedInPass = false
    var observedInFrame: Set<Pair<String, String>> = emptySet()

    activeScanner.process(inputImage)
      .addOnSuccessListener { barcodes ->
        val decodeLatencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val decodedNowMs = SystemClock.elapsedRealtime()
        observedInFrame = barcodes
          .mapNotNull { bc ->
            val raw = bc.rawValue?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            raw to formatLabel(bc.format)
          }
          .toSet()

        val selection = selectBestBarcode(
          barcodes = barcodes,
          centerX = orientedCenterX,
          centerY = orientedCenterY,
          orientedWidth = orientedWidth,
          orientedHeight = orientedHeight,
          prefer1D = configuredMode != BarcodeFormatMode.ONE_D_AND_2D,
        )
        edgeClippedInPass = selection.hadEdgeClipped1D
        val bestBarcode = selection.barcode
        val rawValue = bestBarcode?.rawValue?.takeIf { it.isNotBlank() }
        if (bestBarcode != null && rawValue != null) {
          candidateDecodedInPass = true
          struggleContrastFrames = 0
          edgeClippedStreak = 0
          val formatStr = formatLabel(bestBarcode.format)
          val consensus = consensusGate.submit(
            code = rawValue,
            format = formatStr,
            nowMs = decodedNowMs,
            bypass = bypassConsensus,
          )
          if (consensus.accepted) {
            publishQualityHint(null)
            frameThrottle.clearBurst()
            onBarcodeDetected(
              DetectedBarcode(
                code = rawValue,
                format = formatStr,
                decodeLatencyMs = decodeLatencyMs,
              ),
            )
          } else if (consensus.rejectedTooShort) {
            publishQualityHint("Hold steady · partial barcode too short")
          }
        }
      }
      .addOnCompleteListener {
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        val completeNow = SystemClock.elapsedRealtime()

        onFrameBarcodesObserved(observedInFrame, completeNow)

        if (!candidateDecodedInPass && edgeClippedInPass) {
          edgeClippedStreak++
          if (edgeClippedStreak >= 2) {
            publishQualityHint("Center full barcode inside brackets")
          }
        } else if (!candidateDecodedInPass && processed.centerEdgeEnergy < 10) {
          edgeClippedStreak = 0
          publishQualityHint(null)
        }

        if (!candidateDecodedInPass && processed.centerEdgeEnergy >= 14) {
          struggleContrastFrames = (struggleContrastFrames + 1).coerceAtMost(20)
        } else {
          struggleContrastFrames = 0
        }

        val nextZoom = autoZoomController.evaluate(
          enabled = autoZoomEnabled,
          currentZoom = currentZoomRatio,
          minDeviceZoom = minZoomRatio,
          maxDeviceZoom = maxZoomRatio,
          defaultLaunchZoom = defaultLaunchZoom,
          edgeEnergy = processed.centerEdgeEnergy,
          decodedSuccessfully = candidateDecodedInPass,
          nowMs = completeNow,
        )
        if (nextZoom != null) {
          onAutoZoomRequested(nextZoom)
        }

        if (completeNow - lastTelemetryPublishMs >= 160L) {
          lastTelemetryPublishMs = completeNow
          onTelemetryUpdated(
            TelemetryState(
              decodeLatencyMs = elapsedMs,
              fps = smoothedFps,
              meanLuminance = autoFlashController.smoothedLuminance.toFloat(),
              dynamicRange = processed.dynamicRange,
              edgeEnergyCount = processed.centerEdgeEnergy,
              autoTorchActive = desiredTorch,
              autoContrastActive = processed.contrastApplied,
              autoContrastGain = processed.contrastGain,
              adaptiveEvSteps = desiredEv,
              autoZoomActive = autoZoomEnabled && currentZoomRatio > defaultLaunchZoom + 0.15f,
              burstModeActive = frameThrottle.isBurstActive(completeNow),
            ),
          )
        }
        imageProxy.close()
      }
  }

  private fun publishQualityHint(hint: String?) {
    if (lastQualityHint != hint) {
      lastQualityHint = hint
      onScanQualityHint(hint)
    }
  }

  private fun getOrCreate1DScanner(includeUnchecked: Boolean): BarcodeScanner =
    synchronized(scannerLock) {
      if (oneDFastScanner != null && cachedAllowUnchecked1D == includeUnchecked) {
        return oneDFastScanner!!
      }
      runCatching { oneDFastScanner?.close() }
      val options = BarcodeScannerOptions.Builder().apply {
        if (includeUnchecked) {
          setBarcodeFormats(
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_128,
            Barcode.FORMAT_CODE_39,
            Barcode.FORMAT_CODE_93,
            Barcode.FORMAT_ITF,
            Barcode.FORMAT_CODABAR,
          )
        } else {
          setBarcodeFormats(
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_UPC_E,
            Barcode.FORMAT_CODE_128,
          )
        }
      }.build()
      cachedAllowUnchecked1D = includeUnchecked
      return BarcodeScanning.getClient(options).also { oneDFastScanner = it }
    }

  private fun getOrCreate2DScanner(): BarcodeScanner =
    synchronized(scannerLock) {
      oneDAnd2DScanner ?: BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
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
          .build(),
      ).also { oneDAnd2DScanner = it }
    }

  private data class BarcodeSelection(
    val barcode: Barcode?,
    val hadEdgeClipped1D: Boolean,
  )

  private fun selectBestBarcode(
    barcodes: List<Barcode>,
    centerX: Double,
    centerY: Double,
    orientedWidth: Int,
    orientedHeight: Int,
    prefer1D: Boolean,
  ): BarcodeSelection {
    val nonBlank = barcodes.filter { !it.rawValue.isNullOrBlank() }
    if (nonBlank.isEmpty()) return BarcodeSelection(null, hadEdgeClipped1D = false)

    var clipped1D = false
    val unclipped = nonBlank.filter { barcode ->
      if (!is1DRetailFormat(barcode.format)) return@filter true
      val safe = isInsideSafe1DBounds(barcode, orientedWidth, orientedHeight)
      if (!safe) clipped1D = true
      safe
    }
    if (unclipped.isEmpty()) return BarcodeSelection(null, hadEdgeClipped1D = clipped1D)
    if (unclipped.size == 1) return BarcodeSelection(unclipped.first(), hadEdgeClipped1D = false)

    val best = unclipped.minByOrNull { barcode ->
      val box = barcode.boundingBox ?: return@minByOrNull Double.MAX_VALUE
      val dist = hypot(box.exactCenterX() - centerX, box.exactCenterY() - centerY)
      if (prefer1D && is1DRetailFormat(barcode.format)) dist * 0.28 else dist
    }
    return BarcodeSelection(best, hadEdgeClipped1D = false)
  }

  private fun isInsideSafe1DBounds(
    barcode: Barcode,
    orientedWidth: Int,
    orientedHeight: Int,
  ): Boolean {
    val box = barcode.boundingBox ?: return true
    if (box.width() < 20 && box.height() < 20) return false
    val marginX = maxOf(6, (orientedWidth * 0.025f).toInt())
    val marginY = maxOf(6, (orientedHeight * 0.025f).toInt())
    return if (box.width() >= box.height()) {
      box.left >= marginX && box.right <= orientedWidth - marginX
    } else {
      box.top >= marginY && box.bottom <= orientedHeight - marginY
    }
  }

  private fun is1DRetailFormat(mlKitFormat: Int): Boolean = when (mlKitFormat) {
    Barcode.FORMAT_EAN_13,
    Barcode.FORMAT_EAN_8,
    Barcode.FORMAT_UPC_A,
    Barcode.FORMAT_UPC_E,
    Barcode.FORMAT_CODE_128,
    Barcode.FORMAT_CODE_39,
    Barcode.FORMAT_CODE_93,
    Barcode.FORMAT_ITF,
    Barcode.FORMAT_CODABAR -> true
    else -> false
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
