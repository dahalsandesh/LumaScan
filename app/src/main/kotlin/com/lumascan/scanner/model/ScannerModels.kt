package com.lumascan.scanner.model

import kotlinx.serialization.Serializable

enum class BarcodeFormatMode(val label: String, val shortLabel: String) {
  ONE_D_AND_2D(label = "1D + 2D", shortLabel = "1D+2D"),
  ONE_D_FAST(label = "1D Fast", shortLabel = "1D-FAST"),
}

enum class ScanCaptureMode(val label: String, val shortLabel: String) {
  CONTINUOUS(label = "Continuous", shortLabel = "CONT"),
  SINGLE_HOLD(label = "Single Hold", shortLabel = "HOLD"),
}

enum class FlashMode(val label: String) {
  AUTO("AUTO"),
  ON("ON"),
  OFF("OFF"),
}

@Serializable
data class ScanRecord(
  val id: String,
  val code: String,
  val format: String,
  val timestampMs: Long,
  val decodeLatencyMs: Long,
)

@Serializable
data class WebhookPayload(
  val code: String,
  val format: String,
  val timestamp: Long,
  val latencyMs: Long,
)

data class AggregatedScanItem(
  val key: String,
  val code: String,
  val format: String,
  val quantity: Int,
  val latestTimestampMs: Long,
  val lastDecodeLatencyMs: Long,
)

data class ScannerPreferences(
  val defaultZoomRatio: Float = 1.5f,
  val duplicateCooldownMs: Long = 1200L,
  val flashMode: FlashMode = FlashMode.AUTO,
  val highContrastMode: Boolean = false,
  val monochromePreviewInHighContrast: Boolean = true,
  val antiGlareAutoEv: Boolean = true,
  val torchEvSteps: Int = -2,
  val manualEvSteps: Int = 0,
  val beepEnabled: Boolean = true,
  val vibrateEnabled: Boolean = true,
  val barcodeFormatMode: BarcodeFormatMode = BarcodeFormatMode.ONE_D_AND_2D,
  val scanCaptureMode: ScanCaptureMode = ScanCaptureMode.CONTINUOUS,
  val webhookEnabled: Boolean = false,
  val webhookUrl: String = "",
)

data class TelemetryState(
  val decodeLatencyMs: Long = 0L,
  val fps: Float = 0f,
  val meanLuminance: Float = 128f,
  val autoTorchActive: Boolean = false,
)

data class CameraCapabilities(
  val minZoomRatio: Float = 1.0f,
  val maxZoomRatio: Float = 4.0f,
  val currentZoomRatio: Float = 1.5f,
  val hasFlashUnit: Boolean = true,
  val evSupported: Boolean = false,
  val evMinIndex: Int = 0,
  val evMaxIndex: Int = 0,
  val evStep: Float = 0f,
  val activeEvIndex: Int = 0,
)

data class FocusRingState(
  val x: Float,
  val y: Float,
  val timestampMs: Long,
)

enum class WebhookStatus {
  IDLE,
  CONNECTING,
  SENT,
  CONNECTED,
  ERROR,
}

data class WebhookDeliveryState(
  val status: WebhookStatus = WebhookStatus.IDLE,
  val detail: String = "Disabled",
)
