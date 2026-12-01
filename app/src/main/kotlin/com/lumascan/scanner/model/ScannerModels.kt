package com.lumascan.scanner.model

import kotlinx.serialization.Serializable

enum class BarcodeFormatMode(val label: String, val shortLabel: String) {
  AUTO_1D_PRIORITY(label = "Auto (1D Priority)", shortLabel = "AUTO"),
  ONE_D_FAST(label = "1D Fast", shortLabel = "1D-FAST"),
  ONE_D_AND_2D(label = "1D + 2D", shortLabel = "1D+2D"),
}

enum class ContrastMode(val label: String, val shortLabel: String) {
  AUTO(label = "Auto Rescue", shortLabel = "AUTO"),
  FORCE_HIGH(label = "High Contrast", shortLabel = "HI-CON"),
  OFF(label = "Raw Y-Plane", shortLabel = "RAW"),
}

enum class EvMode(val label: String) {
  AUTO("Auto Anti-Glare"),
  MANUAL("Manual EV"),
}

enum class ScanCaptureMode(val label: String, val shortLabel: String) {
  SINGLE_HOLD(label = "Hold (Recommended)", shortLabel = "HOLD"),
  CONTINUOUS(label = "Continuous", shortLabel = "CONT"),
}

enum class DuplicateGateMode(val label: String, val shortLabel: String) {
  SCENE_CLEAR(label = "Leave View Gate", shortLabel = "CLEAR"),
  TIMED_COOLDOWN(label = "Timed Cooldown", shortLabel = "TIMER"),
}

enum class CameraPowerProfile(val label: String, val idleIntervalMs: Long, val burstIntervalMs: Long) {
  BATTERY_SAVER(label = "Battery Saver (~9–18 FPS)", idleIntervalMs = 115L, burstIntervalMs = 55L),
  HIGH_SPEED(label = "High Speed (~14–26 FPS)", idleIntervalMs = 70L, burstIntervalMs = 38L),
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
data class MappedItem(
  val code: String,
  val name: String,
  val categoryOrSku: String = "",
  val unitOrPrice: String = "",
  val notes: String = "",
  val updatedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class WebhookPayload(
  val code: String,
  val format: String,
  val timestamp: Long,
  val latencyMs: Long,
  val itemName: String = "",
  val categoryOrSku: String = "",
  val unitOrPrice: String = "",
)

data class AggregatedScanItem(
  val key: String,
  val code: String,
  val format: String,
  val quantity: Int,
  val latestTimestampMs: Long,
  val lastDecodeLatencyMs: Long,
)

@Serializable
data class ExportedBatchItem(
  val code: String,
  val format: String,
  val quantity: Int,
  val itemName: String = "",
  val categoryOrSku: String = "",
  val unitOrPrice: String = "",
  val notes: String = "",
  val latestTimestampMs: Long,
  val lastDecodeLatencyMs: Long,
)

data class ScannerPreferences(
  val developerModeEnabled: Boolean = false,
  val defaultZoomRatio: Float = 1.5f,
  val autoZoomEnabled: Boolean = true,
  val duplicateGateMode: DuplicateGateMode = DuplicateGateMode.SCENE_CLEAR,
  val duplicateCooldownMs: Long = 1800L,
  val onlyMappedItems: Boolean = false,
  val allowUnchecked1DFormats: Boolean = false,
  val cameraPowerProfile: CameraPowerProfile = CameraPowerProfile.BATTERY_SAVER,
  val flashMode: FlashMode = FlashMode.AUTO,
  val contrastMode: ContrastMode = ContrastMode.AUTO,
  val highContrastMode: Boolean = false,
  val monochromePreviewInHighContrast: Boolean = false,
  val evMode: EvMode = EvMode.AUTO,
  val antiGlareAutoEv: Boolean = true,
  val torchEvSteps: Int = -2,
  val manualEvSteps: Int = 0,
  val beepEnabled: Boolean = true,
  val vibrateEnabled: Boolean = true,
  val scannerFlashSensationEnabled: Boolean = false,
  val barcodeFormatMode: BarcodeFormatMode = BarcodeFormatMode.AUTO_1D_PRIORITY,
  val scanCaptureMode: ScanCaptureMode = ScanCaptureMode.SINGLE_HOLD,
  val webhookEnabled: Boolean = false,
  val webhookUrl: String = "",
  val idleTimeoutSeconds: Int = 45,
  val alwaysOnMode: Boolean = false,
  val volumeButtonTrigger: Boolean = true,
  val showTelemetryOverlay: Boolean = false,
)

data class TelemetryState(
  val decodeLatencyMs: Long = 0L,
  val fps: Float = 0f,
  val meanLuminance: Float = 128f,
  val dynamicRange: Int = 0,
  val edgeEnergyCount: Int = 0,
  val autoTorchActive: Boolean = false,
  val autoContrastActive: Boolean = false,
  val autoContrastGain: Float = 1.0f,
  val adaptiveEvSteps: Int = 0,
  val autoZoomActive: Boolean = false,
  val burstModeActive: Boolean = false,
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
