package com.lumascan.scanner.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lumascan.scanner.data.ScanHistoryRepository
import com.lumascan.scanner.data.ScanHistorySerializer
import com.lumascan.scanner.data.ScannerPreferencesRepository
import com.lumascan.scanner.engine.DetectedBarcode
import com.lumascan.scanner.engine.ScanDeduplicator
import com.lumascan.scanner.feedback.ScanFeedbackManager
import com.lumascan.scanner.model.AggregatedScanItem
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.CameraCapabilities
import com.lumascan.scanner.model.FlashMode
import com.lumascan.scanner.model.FocusRingState
import com.lumascan.scanner.model.ScanCaptureMode
import com.lumascan.scanner.model.ScanRecord
import com.lumascan.scanner.model.ScannerPreferences
import com.lumascan.scanner.model.TelemetryState
import com.lumascan.scanner.model.WebhookDeliveryState
import com.lumascan.scanner.network.ScanWebhookClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ScannerViewModel(application: Application) : AndroidViewModel(application) {
  private val preferencesRepository = ScannerPreferencesRepository(application)
  private val historyRepository = ScanHistoryRepository(application)
  private val feedbackManager = ScanFeedbackManager(application)
  private val webhookClient = ScanWebhookClient()
  private val deduplicator = ScanDeduplicator()

  private val _isInitialReady = MutableStateFlow(false)
  val isInitialReady: StateFlow<Boolean> = _isInitialReady.asStateFlow()

  val preferences: StateFlow<ScannerPreferences> = preferencesRepository.preferencesFlow
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = ScannerPreferences(),
    )

  val historyRecords: StateFlow<List<ScanRecord>> = historyRepository.records

  val aggregatedHistory: StateFlow<List<AggregatedScanItem>> = historyRecords
    .map { records -> ScanHistorySerializer.aggregateByCodeAndFormat(records) }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000L),
      initialValue = emptyList(),
    )

  private val _telemetry = MutableStateFlow(TelemetryState())
  val telemetry: StateFlow<TelemetryState> = _telemetry.asStateFlow()

  private val _cameraCapabilities = MutableStateFlow(CameraCapabilities())
  val cameraCapabilities: StateFlow<CameraCapabilities> = _cameraCapabilities.asStateFlow()

  private val _desiredZoomRatio = MutableStateFlow(1.5f)
  val desiredZoomRatio: StateFlow<Float> = _desiredZoomRatio.asStateFlow()

  private val _latestScan = MutableStateFlow<ScanRecord?>(null)
  val latestScan: StateFlow<ScanRecord?> = _latestScan.asStateFlow()

  private val _scanPulseTimestampMs = MutableStateFlow(0L)
  val scanPulseTimestampMs: StateFlow<Long> = _scanPulseTimestampMs.asStateFlow()

  private val _isHoldLocked = MutableStateFlow(false)
  val isHoldLocked: StateFlow<Boolean> = _isHoldLocked.asStateFlow()

  private val _focusRing = MutableStateFlow<FocusRingState?>(null)
  val focusRing: StateFlow<FocusRingState?> = _focusRing.asStateFlow()

  private val _isTorchCurrentlyActive = MutableStateFlow(false)
  val isTorchCurrentlyActive: StateFlow<Boolean> = _isTorchCurrentlyActive.asStateFlow()

  val webhookState: StateFlow<WebhookDeliveryState> = webhookClient.deliveryState

  private var autoDismissPillJob: Job? = null

  init {
    viewModelScope.launch {
      // Load persisted preferences and scan history once before dismissing native splash
      val initialPrefs = preferencesRepository.preferencesFlow.first()
      _desiredZoomRatio.value = initialPrefs.defaultZoomRatio
      deduplicator.updateCooldown(initialPrefs.duplicateCooldownMs)
      historyRepository.load()
      _isInitialReady.value = true
    }

    viewModelScope.launch {
      preferences.collect { prefs ->
        deduplicator.updateCooldown(prefs.duplicateCooldownMs)
      }
    }
  }

  fun onBarcodeDetected(detected: DetectedBarcode) {
    val prefs = preferences.value
    if (_isHoldLocked.value) return

    val nowElapsed = SystemClock.elapsedRealtime()
    if (!deduplicator.shouldAccept(detected.code, detected.format, nowElapsed)) {
      return
    }

    // Fire audio/haptic immediately on detection for zero-latency hardware feel
    feedbackManager.triggerScanFeedback(
      beep = prefs.beepEnabled,
      vibrate = prefs.vibrateEnabled,
    )

    val nowWall = System.currentTimeMillis()
    _scanPulseTimestampMs.value = nowWall

    if (prefs.scanCaptureMode == ScanCaptureMode.SINGLE_HOLD) {
      _isHoldLocked.value = true
    }

    viewModelScope.launch {
      val saved = historyRepository.addScan(
        code = detected.code,
        format = detected.format,
        decodeLatencyMs = detected.decodeLatencyMs,
        timestampMs = nowWall,
      )
      _latestScan.value = saved

      if (prefs.webhookEnabled) {
        webhookClient.forwardScan(
          enabled = true,
          rawUrl = prefs.webhookUrl,
          record = saved,
        )
      }

      autoDismissPillJob?.cancel()
      if (prefs.scanCaptureMode == ScanCaptureMode.CONTINUOUS) {
        autoDismissPillJob = viewModelScope.launch {
          delay(3_800L)
          if (_latestScan.value?.id == saved.id && !_isHoldLocked.value) {
            _latestScan.value = null
          }
        }
      }
    }
  }

  fun resumeFromHold() {
    _isHoldLocked.value = false
    _latestScan.value = null
    deduplicator.reset()
  }

  fun dismissLatestScanPill() {
    if (_isHoldLocked.value) {
      resumeFromHold()
    } else {
      _latestScan.value = null
    }
  }

  fun updateTelemetry(next: TelemetryState) {
    _telemetry.value = next
  }

  fun updateTorchActive(active: Boolean) {
    _isTorchCurrentlyActive.value = active
  }

  fun updateCameraCapabilities(capabilities: CameraCapabilities) {
    _cameraCapabilities.value = capabilities
    val clamped = _desiredZoomRatio.value.coerceIn(capabilities.minZoomRatio, capabilities.maxZoomRatio)
    if (clamped != _desiredZoomRatio.value) {
      _desiredZoomRatio.value = clamped
    }
  }

  fun updateZoomRatio(zoomRatio: Float) {
    val caps = _cameraCapabilities.value
    val clamped = zoomRatio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
    _desiredZoomRatio.value = clamped
  }

  fun triggerFocusRing(x: Float, y: Float) {
    val timestamp = SystemClock.elapsedRealtime()
    _focusRing.value = FocusRingState(x = x, y = y, timestampMs = timestamp)
    viewModelScope.launch {
      delay(950L)
      if (_focusRing.value?.timestampMs == timestamp) {
        _focusRing.value = null
      }
    }
  }

  fun cycleFlashMode() {
    val next = when (preferences.value.flashMode) {
      FlashMode.AUTO -> FlashMode.ON
      FlashMode.ON -> FlashMode.OFF
      FlashMode.OFF -> FlashMode.AUTO
    }
    updatePrefs { it.copy(flashMode = next) }
  }

  fun toggleHighContrastMode() {
    updatePrefs { it.copy(highContrastMode = !it.highContrastMode) }
  }

  fun toggleMonochromePreviewInHighContrast(enabled: Boolean) {
    updatePrefs { it.copy(monochromePreviewInHighContrast = enabled) }
  }

  fun toggleAntiGlareAutoEv() {
    updatePrefs { it.copy(antiGlareAutoEv = !it.antiGlareAutoEv) }
  }

  fun setActiveEvSteps(steps: Int) {
    val caps = _cameraCapabilities.value
    val clamped = steps.coerceIn(caps.evMinIndex, caps.evMaxIndex)
    val prefs = preferences.value
    if (_isTorchCurrentlyActive.value && prefs.antiGlareAutoEv) {
      updatePrefs { it.copy(torchEvSteps = clamped) }
    } else {
      updatePrefs { it.copy(manualEvSteps = clamped) }
    }
  }

  fun toggleBeep() {
    updatePrefs { it.copy(beepEnabled = !it.beepEnabled) }
  }

  fun toggleVibrate() {
    updatePrefs { it.copy(vibrateEnabled = !it.vibrateEnabled) }
  }

  fun toggleBarcodeFormatMode() {
    val next = when (preferences.value.barcodeFormatMode) {
      BarcodeFormatMode.ONE_D_AND_2D -> BarcodeFormatMode.ONE_D_FAST
      BarcodeFormatMode.ONE_D_FAST -> BarcodeFormatMode.ONE_D_AND_2D
    }
    updatePrefs { it.copy(barcodeFormatMode = next) }
  }

  fun toggleScanCaptureMode() {
    val next = when (preferences.value.scanCaptureMode) {
      ScanCaptureMode.CONTINUOUS -> ScanCaptureMode.SINGLE_HOLD
      ScanCaptureMode.SINGLE_HOLD -> ScanCaptureMode.CONTINUOUS
    }
    if (next == ScanCaptureMode.CONTINUOUS) {
      _isHoldLocked.value = false
    }
    updatePrefs { it.copy(scanCaptureMode = next) }
  }

  fun setDefaultLaunchZoom(zoom: Float) {
    updatePrefs { it.copy(defaultZoomRatio = zoom) }
  }

  fun setDuplicateCooldownMs(cooldownMs: Long) {
    updatePrefs { it.copy(duplicateCooldownMs = cooldownMs) }
  }

  fun updateWebhookConfig(enabled: Boolean, url: String) {
    updatePrefs { it.copy(webhookEnabled = enabled, webhookUrl = url) }
    if (!enabled) {
      webhookClient.forwardScan(
        enabled = false,
        rawUrl = url,
        record = ScanRecord("noop", "", "", 0L, 0L),
      )
    }
  }

  fun testWebhook(url: String) {
    webhookClient.sendTestPing(url)
  }

  fun deleteHistoryRecord(id: String) {
    viewModelScope.launch { historyRepository.deleteRecord(id) }
  }

  fun deleteHistoryGroup(code: String, format: String) {
    viewModelScope.launch { historyRepository.deleteGroup(code, format) }
  }

  fun incrementQuantityForGroup(code: String, format: String) {
    viewModelScope.launch {
      historyRepository.addScan(code = code, format = format, decodeLatencyMs = 0L)
    }
  }

  fun decrementQuantityForGroup(code: String, format: String) {
    viewModelScope.launch {
      historyRepository.decrementOrRemoveGrouped(code = code, format = format)
    }
  }

  fun clearHistory() {
    viewModelScope.launch {
      historyRepository.clearAll()
      _latestScan.value = null
    }
  }

  suspend fun exportCsvUri(grouped: Boolean): Uri? = historyRepository.exportCsvUri(grouped)

  fun effectiveEvSteps(): Int {
    val prefs = preferences.value
    val caps = _cameraCapabilities.value
    if (!caps.evSupported) return 0
    val desired = if (_isTorchCurrentlyActive.value && prefs.antiGlareAutoEv) {
      prefs.torchEvSteps
    } else {
      prefs.manualEvSteps
    }
    return desired.coerceIn(caps.evMinIndex, caps.evMaxIndex)
  }

  private fun updatePrefs(transform: (ScannerPreferences) -> ScannerPreferences) {
    viewModelScope.launch {
      preferencesRepository.update(transform)
    }
  }

  override fun onCleared() {
    feedbackManager.release()
    webhookClient.shutdown()
    super.onCleared()
  }
}
