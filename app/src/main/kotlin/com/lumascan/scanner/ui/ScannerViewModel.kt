package com.lumascan.scanner.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.lumascan.scanner.data.ExportedDownloadResult
import com.lumascan.scanner.data.MappedItemRepository
import com.lumascan.scanner.data.ScanHistoryRepository
import com.lumascan.scanner.data.ScanHistorySerializer
import com.lumascan.scanner.data.ScannerPreferencesRepository
import com.lumascan.scanner.engine.BarcodeAnalyzer
import com.lumascan.scanner.engine.DetectedBarcode
import com.lumascan.scanner.engine.PairingQrParser
import com.lumascan.scanner.engine.ScanDeduplicator
import com.lumascan.scanner.feedback.ScanFeedbackManager
import com.lumascan.scanner.model.AggregatedScanItem
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.CameraCapabilities
import com.lumascan.scanner.model.CameraPowerProfile
import com.lumascan.scanner.model.ContrastMode
import com.lumascan.scanner.model.DuplicateGateMode
import com.lumascan.scanner.model.EvMode
import com.lumascan.scanner.model.FlashMode
import com.lumascan.scanner.model.FocusRingState
import com.lumascan.scanner.model.MappedItem
import com.lumascan.scanner.model.ScanCaptureMode
import com.lumascan.scanner.model.ScanRecord
import com.lumascan.scanner.model.ScannerPreferences
import com.lumascan.scanner.model.TelemetryState
import com.lumascan.scanner.model.WebhookDeliveryState
import com.lumascan.scanner.network.ScanWebhookClient
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

class ScannerViewModel(application: Application) : AndroidViewModel(application) {
  private val preferencesRepository = ScannerPreferencesRepository(application)
  private val historyRepository = ScanHistoryRepository(application)
  private val mappedItemRepository = MappedItemRepository(application)
  private val feedbackManager = ScanFeedbackManager(application)
  private val webhookClient = ScanWebhookClient()
  private val deduplicator = ScanDeduplicator()

  private val galleryScanner by lazy {
    BarcodeScanning.getClient(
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
    )
  }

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

  val mappedItems: StateFlow<Map<String, MappedItem>> = mappedItemRepository.items

  private val _telemetry = MutableStateFlow(TelemetryState())
  val telemetry: StateFlow<TelemetryState> = _telemetry.asStateFlow()

  private val _cameraCapabilities = MutableStateFlow(CameraCapabilities())
  val cameraCapabilities: StateFlow<CameraCapabilities> = _cameraCapabilities.asStateFlow()

  private val _desiredZoomRatio = MutableStateFlow(1.5f)
  val desiredZoomRatio: StateFlow<Float> = _desiredZoomRatio.asStateFlow()

  private val _manualZoomNonce = MutableStateFlow(0L)
  val manualZoomNonce: StateFlow<Long> = _manualZoomNonce.asStateFlow()

  private val _adaptiveEvSteps = MutableStateFlow(0)
  val adaptiveEvSteps: StateFlow<Int> = _adaptiveEvSteps.asStateFlow()

  private val _latestScan = MutableStateFlow<ScanRecord?>(null)
  val latestScan: StateFlow<ScanRecord?> = _latestScan.asStateFlow()

  private val _scanPulseTimestampMs = MutableStateFlow(0L)
  val scanPulseTimestampMs: StateFlow<Long> = _scanPulseTimestampMs.asStateFlow()

  private val _scannerFlashPulseNonce = MutableStateFlow(0L)
  val scannerFlashPulseNonce: StateFlow<Long> = _scannerFlashPulseNonce.asStateFlow()

  private val _isHoldLocked = MutableStateFlow(false)
  val isHoldLocked: StateFlow<Boolean> = _isHoldLocked.asStateFlow()

  private val _isIdlePaused = MutableStateFlow(false)
  val isIdlePaused: StateFlow<Boolean> = _isIdlePaused.asStateFlow()

  private val _isPairingQrMode = MutableStateFlow(false)
  val isPairingQrMode: StateFlow<Boolean> = _isPairingQrMode.asStateFlow()

  private val _focusRing = MutableStateFlow<FocusRingState?>(null)
  val focusRing: StateFlow<FocusRingState?> = _focusRing.asStateFlow()

  private val _focusTriggerNonce = MutableStateFlow(0L)
  val focusTriggerNonce: StateFlow<Long> = _focusTriggerNonce.asStateFlow()

  private val _resetItemNonce = MutableStateFlow(0L)
  val resetItemNonce: StateFlow<Long> = _resetItemNonce.asStateFlow()

  private val _isTorchCurrentlyActive = MutableStateFlow(false)
  val isTorchCurrentlyActive: StateFlow<Boolean> = _isTorchCurrentlyActive.asStateFlow()

  private val _scanQualityHint = MutableStateFlow<String?>(null)
  val scanQualityHint: StateFlow<String?> = _scanQualityHint.asStateFlow()

  private val _externalResultScan = MutableSharedFlow<ScanRecord>(extraBufferCapacity = 1)
  val externalResultScan: SharedFlow<ScanRecord> = _externalResultScan.asSharedFlow()

  private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

  val webhookState: StateFlow<WebhookDeliveryState> = webhookClient.deliveryState

  private var autoDismissPillJob: Job? = null
  private var clearHintJob: Job? = null
  private var lastActivityElapsedMs: Long = SystemClock.elapsedRealtime()
  private var anySheetOpen: Boolean = false
  private var externalCallerMode: Boolean = false

  init {
    viewModelScope.launch {
      val initialPrefs = preferencesRepository.preferencesFlow.first()
      _desiredZoomRatio.value = initialPrefs.defaultZoomRatio
      deduplicator.updateConfig(initialPrefs.duplicateCooldownMs, initialPrefs.duplicateGateMode)
      historyRepository.load()
      mappedItemRepository.load()
      _isInitialReady.value = true
    }

    viewModelScope.launch {
      preferences.collect { prefs ->
        deduplicator.updateConfig(prefs.duplicateCooldownMs, prefs.duplicateGateMode)
        if (prefs.alwaysOnMode && _isIdlePaused.value) {
          _isIdlePaused.value = false
        }
      }
    }

    // Auto-idle standby watcher: unbinds camera completely to preserve battery when unattended
    viewModelScope.launch {
      while (true) {
        delay(1_000L)
        val prefs = preferences.value
        if (!prefs.alwaysOnMode &&
          !_isIdlePaused.value &&
          !anySheetOpen &&
          !_isPairingQrMode.value
        ) {
          val idleMs = SystemClock.elapsedRealtime() - lastActivityElapsedMs
          // Hold locks longer before unbinding preview completely so user can map/check result comfortably
          val timeoutMs = if (_isHoldLocked.value) {
            maxOf(prefs.idleTimeoutSeconds, 60) * 1_000L
          } else {
            prefs.idleTimeoutSeconds * 1_000L
          }
          if (idleMs >= timeoutMs) {
            _isIdlePaused.value = true
          }
        }
      }
    }
  }

  fun setExternalCallerMode(enabled: Boolean) {
    externalCallerMode = enabled
  }

  fun notifyUserActivity() {
    lastActivityElapsedMs = SystemClock.elapsedRealtime()
    if (_isIdlePaused.value) {
      _isIdlePaused.value = false
    }
  }

  fun resumeFromIdle() {
    lastActivityElapsedMs = SystemClock.elapsedRealtime()
    _isIdlePaused.value = false
    resetBaselineOptics()
    _focusTriggerNonce.value += 1L
  }

  fun setSheetOpen(open: Boolean) {
    anySheetOpen = open
    if (!open) {
      lastActivityElapsedMs = SystemClock.elapsedRealtime()
    }
  }

  fun onVolumeTriggerPressed() {
    notifyUserActivity()
    if (_isHoldLocked.value) {
      resumeFromHold()
      return
    }
    deduplicator.reset()
    resetBaselineOptics()
    _focusTriggerNonce.value += 1L
  }

  fun startPairingQrScan() {
    notifyUserActivity()
    _isPairingQrMode.value = true
    _isHoldLocked.value = false
    deduplicator.reset()
    resetBaselineOptics()
  }

  fun cancelPairingQrScan() {
    _isPairingQrMode.value = false
  }

  fun onFrameBarcodesObserved(observed: Set<Pair<String, String>>, nowMs: Long) {
    deduplicator.notifyFrameBarcodes(observed, nowMs)
  }

  fun onBarcodeDetected(detected: DetectedBarcode) {
    val prefs = preferences.value
    if (_isIdlePaused.value) return

    if (_isPairingQrMode.value) {
      val parsedUrl = PairingQrParser.parseEndpoint(detected.code)
      if (parsedUrl != null) {
        feedbackManager.triggerScanFeedback(beep = prefs.beepEnabled, vibrate = prefs.vibrateEnabled)
        _isPairingQrMode.value = false
        updateWebhookConfig(enabled = true, url = parsedUrl)
        _uiMessages.tryEmit("Paired desktop endpoint: $parsedUrl")
      }
      return
    }

    if (_isHoldLocked.value) return

    if (prefs.onlyMappedItems &&
      mappedItems.value.isNotEmpty() &&
      !mappedItems.value.containsKey(detected.code)
    ) {
      showTransientQualityHint("Unmapped ignored: ${detected.code}")
      return
    }

    val nowElapsed = SystemClock.elapsedRealtime()
    if (!deduplicator.shouldAccept(detected.code, detected.format, nowElapsed)) {
      return
    }

    clearHintJob?.cancel()
    _scanQualityHint.value = null
    lastActivityElapsedMs = nowElapsed
    acceptBarcodeInternal(detected, prefs)
  }

  fun scanFromImageUri(uri: Uri) {
    notifyUserActivity()
    viewModelScope.launch {
      val startMs = SystemClock.elapsedRealtime()
      val detected = withContext(Dispatchers.IO) {
        runCatching {
          val image = InputImage.fromFilePath(getApplication(), uri)
          val barcodes = awaitMlKitBarcodes(image)
          val first = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() } ?: return@withContext null
          val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
          DetectedBarcode(
            code = first.rawValue!!,
            format = BarcodeAnalyzer.formatLabel(first.format),
            decodeLatencyMs = elapsed,
          )
        }.getOrNull()
      }

      if (detected == null) {
        _uiMessages.tryEmit("No barcode or QR code found in selected image")
        return@launch
      }

      if (_isPairingQrMode.value) {
        val parsed = PairingQrParser.parseEndpoint(detected.code)
        if (parsed != null) {
          val prefs = preferences.value
          feedbackManager.triggerScanFeedback(beep = prefs.beepEnabled, vibrate = prefs.vibrateEnabled)
          _isPairingQrMode.value = false
          updateWebhookConfig(enabled = true, url = parsed)
          _uiMessages.tryEmit("Paired desktop endpoint: $parsed")
          return@launch
        }
      }

      deduplicator.reset()
      acceptBarcodeInternal(detected, preferences.value)
    }
  }

  private fun acceptBarcodeInternal(detected: DetectedBarcode, prefs: ScannerPreferences) {
    feedbackManager.triggerScanFeedback(
      beep = prefs.beepEnabled,
      vibrate = prefs.vibrateEnabled,
    )

    val nowWall = System.currentTimeMillis()
    _scanPulseTimestampMs.value = nowWall

    if (prefs.developerModeEnabled && prefs.scannerFlashSensationEnabled) {
      _scannerFlashPulseNonce.value += 1L
    }

    if (prefs.scanCaptureMode == ScanCaptureMode.SINGLE_HOLD && !externalCallerMode) {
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

      if (externalCallerMode) {
        _externalResultScan.tryEmit(saved)
        return@launch
      }

      if (prefs.webhookEnabled) {
        webhookClient.forwardScan(
          enabled = true,
          rawUrl = prefs.webhookUrl,
          record = saved,
          mappedItem = mappedItems.value[saved.code],
        )
      }

      autoDismissPillJob?.cancel()
      if (prefs.scanCaptureMode == ScanCaptureMode.CONTINUOUS) {
        autoDismissPillJob = viewModelScope.launch {
          delay(5_500L)
          if (_latestScan.value?.id == saved.id && !_isHoldLocked.value && !anySheetOpen) {
            _latestScan.value = null
          }
        }
      }
    }
  }

  private suspend fun awaitMlKitBarcodes(image: InputImage): List<Barcode> =
    suspendCancellableCoroutine { cont ->
      galleryScanner.process(image)
        .addOnSuccessListener { list ->
          if (cont.isActive) cont.resume(list)
        }
        .addOnFailureListener {
          if (cont.isActive) cont.resume(emptyList())
        }
    }

  private fun resetBaselineOptics() {
    val caps = _cameraCapabilities.value
    val baselineZoom = preferences.value.defaultZoomRatio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
    _desiredZoomRatio.value = baselineZoom
    _adaptiveEvSteps.value = 0
    _resetItemNonce.value += 1L
  }

  fun resumeFromHold() {
    notifyUserActivity()
    _isHoldLocked.value = false
    _latestScan.value = null
    clearHintJob?.cancel()
    _scanQualityHint.value = null
    deduplicator.reset()
    resetBaselineOptics()
  }

  fun dismissLatestScanPill() {
    if (_isHoldLocked.value) {
      resumeFromHold()
    } else {
      _latestScan.value = null
    }
  }

  fun updateScanQualityHint(hint: String?) {
    if (clearHintJob?.isActive == true && hint == null) return
    _scanQualityHint.value = hint
  }

  private fun showTransientQualityHint(message: String) {
    clearHintJob?.cancel()
    _scanQualityHint.value = message
    clearHintJob = viewModelScope.launch {
      delay(1_600L)
      if (_scanQualityHint.value == message) {
        _scanQualityHint.value = null
      }
    }
  }

  fun flushHistoryToDisk() {
    historyRepository.flushAsync()
  }

  fun incrementLatestScan() {
    val latest = _latestScan.value ?: return
    val prefs = preferences.value
    notifyUserActivity()
    feedbackManager.triggerScanFeedback(beep = false, vibrate = prefs.vibrateEnabled)
    val nowWall = System.currentTimeMillis()
    _scanPulseTimestampMs.value = nowWall
    viewModelScope.launch {
      val saved = historyRepository.addScan(
        code = latest.code,
        format = latest.format,
        decodeLatencyMs = 0L,
        timestampMs = nowWall,
      )
      _latestScan.value = saved
      if (prefs.webhookEnabled) {
        webhookClient.forwardScan(
          enabled = true,
          rawUrl = prefs.webhookUrl,
          record = saved,
          mappedItem = mappedItems.value[saved.code],
        )
      }
    }
  }

  fun importCatalogCsv(csvText: String) {
    notifyUserActivity()
    viewModelScope.launch {
      val count = mappedItemRepository.importFromCsv(csvText)
      _uiMessages.tryEmit(
        if (count > 0) "Imported $count mapped catalog items" else "No valid barcode/item rows found in CSV",
      )
    }
  }

  fun saveMappedItem(
    code: String,
    name: String,
    categoryOrSku: String,
    unitOrPrice: String,
    notes: String,
  ) {
    notifyUserActivity()
    viewModelScope.launch {
      val saved = mappedItemRepository.saveMapping(
        code = code,
        name = name,
        categoryOrSku = categoryOrSku,
        unitOrPrice = unitOrPrice,
        notes = notes,
      )
      _uiMessages.tryEmit(
        if (saved != null) "Saved mapping: ${saved.name}" else "Removed empty mapping",
      )
    }
  }

  fun deleteMappedItem(code: String) {
    notifyUserActivity()
    viewModelScope.launch {
      mappedItemRepository.deleteMapping(code)
      _uiMessages.tryEmit("Cleared item mapping")
    }
  }

  fun updateTelemetry(next: TelemetryState) {
    _telemetry.value = next
  }

  fun updateTorchActive(active: Boolean) {
    _isTorchCurrentlyActive.value = active
  }

  fun updateAdaptiveEvSteps(steps: Int) {
    _adaptiveEvSteps.value = steps
  }

  fun updateCameraCapabilities(capabilities: CameraCapabilities) {
    _cameraCapabilities.value = capabilities
    val clamped = _desiredZoomRatio.value.coerceIn(capabilities.minZoomRatio, capabilities.maxZoomRatio)
    if (clamped != _desiredZoomRatio.value) {
      _desiredZoomRatio.value = clamped
    }
  }

  fun onManualZoomSelected(zoomRatio: Float) {
    notifyUserActivity()
    val caps = _cameraCapabilities.value
    _desiredZoomRatio.value = zoomRatio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
    _manualZoomNonce.value += 1L
  }

  fun onAutoZoomRequested(zoomRatio: Float) {
    val caps = _cameraCapabilities.value
    _desiredZoomRatio.value = zoomRatio.coerceIn(caps.minZoomRatio, caps.maxZoomRatio)
  }

  fun triggerFocusRing(x: Float, y: Float) {
    notifyUserActivity()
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
    notifyUserActivity()
    val next = when (preferences.value.flashMode) {
      FlashMode.AUTO -> FlashMode.ON
      FlashMode.ON -> FlashMode.OFF
      FlashMode.OFF -> FlashMode.AUTO
    }
    updatePrefs { it.copy(flashMode = next) }
  }

  fun setDeveloperModeEnabled(enabled: Boolean) {
    updatePrefs {
      if (enabled) {
        it.copy(developerModeEnabled = true)
      } else {
        it.copy(
          developerModeEnabled = false,
          contrastMode = ContrastMode.AUTO,
          evMode = EvMode.AUTO,
          autoZoomEnabled = true,
          cameraPowerProfile = CameraPowerProfile.BATTERY_SAVER,
          duplicateGateMode = DuplicateGateMode.SCENE_CLEAR,
          barcodeFormatMode = BarcodeFormatMode.AUTO_1D_PRIORITY,
          allowUnchecked1DFormats = false,
          monochromePreviewInHighContrast = false,
          showTelemetryOverlay = false,
          scannerFlashSensationEnabled = false,
        )
      }
    }
  }

  fun setOnlyMappedItems(enabled: Boolean) {
    notifyUserActivity()
    if (enabled && mappedItems.value.isEmpty()) {
      _uiMessages.tryEmit("Map or import at least 1 item first so Catalog Mode can filter unknown scans")
    }
    updatePrefs { it.copy(onlyMappedItems = enabled) }
  }

  fun setAllowUnchecked1DFormats(enabled: Boolean) {
    notifyUserActivity()
    updatePrefs { it.copy(allowUnchecked1DFormats = enabled) }
  }

  fun cycleContrastMode() {
    notifyUserActivity()
    val next = when (preferences.value.contrastMode) {
      ContrastMode.AUTO -> ContrastMode.FORCE_HIGH
      ContrastMode.FORCE_HIGH -> ContrastMode.OFF
      ContrastMode.OFF -> ContrastMode.AUTO
    }
    updatePrefs {
      it.copy(
        contrastMode = next,
        highContrastMode = next == ContrastMode.FORCE_HIGH,
      )
    }
  }

  fun setContrastMode(mode: ContrastMode) {
    notifyUserActivity()
    updatePrefs {
      it.copy(
        contrastMode = mode,
        highContrastMode = mode == ContrastMode.FORCE_HIGH,
      )
    }
  }

  fun toggleMonochromePreviewInHighContrast(enabled: Boolean) {
    updatePrefs { it.copy(monochromePreviewInHighContrast = enabled) }
  }

  fun setEvMode(mode: EvMode) {
    notifyUserActivity()
    updatePrefs { it.copy(evMode = mode) }
  }

  fun setActiveEvSteps(steps: Int) {
    notifyUserActivity()
    val caps = _cameraCapabilities.value
    val clamped = steps.coerceIn(caps.evMinIndex, caps.evMaxIndex)
    updatePrefs { it.copy(evMode = EvMode.MANUAL, manualEvSteps = clamped) }
  }

  fun toggleBeep() {
    notifyUserActivity()
    updatePrefs { it.copy(beepEnabled = !it.beepEnabled) }
  }

  fun toggleVibrate() {
    notifyUserActivity()
    updatePrefs { it.copy(vibrateEnabled = !it.vibrateEnabled) }
  }

  fun cycleBarcodeFormatMode() {
    notifyUserActivity()
    val next = when (preferences.value.barcodeFormatMode) {
      BarcodeFormatMode.AUTO_1D_PRIORITY -> BarcodeFormatMode.ONE_D_FAST
      BarcodeFormatMode.ONE_D_FAST -> BarcodeFormatMode.ONE_D_AND_2D
      BarcodeFormatMode.ONE_D_AND_2D -> BarcodeFormatMode.AUTO_1D_PRIORITY
    }
    updatePrefs { it.copy(barcodeFormatMode = next) }
  }

  fun setBarcodeFormatMode(mode: BarcodeFormatMode) {
    notifyUserActivity()
    updatePrefs { it.copy(barcodeFormatMode = mode) }
  }

  fun toggleScanCaptureMode() {
    notifyUserActivity()
    val next = when (preferences.value.scanCaptureMode) {
      ScanCaptureMode.SINGLE_HOLD -> ScanCaptureMode.CONTINUOUS
      ScanCaptureMode.CONTINUOUS -> ScanCaptureMode.SINGLE_HOLD
    }
    if (next == ScanCaptureMode.CONTINUOUS) {
      _isHoldLocked.value = false
    }
    updatePrefs { it.copy(scanCaptureMode = next) }
  }

  fun setScanCaptureMode(mode: ScanCaptureMode) {
    notifyUserActivity()
    if (mode == ScanCaptureMode.CONTINUOUS) {
      _isHoldLocked.value = false
    }
    updatePrefs { it.copy(scanCaptureMode = mode) }
  }

  fun setDefaultLaunchZoom(zoom: Float) {
    updatePrefs { it.copy(defaultZoomRatio = zoom) }
  }

  fun setAutoZoomEnabled(enabled: Boolean) {
    updatePrefs { it.copy(autoZoomEnabled = enabled) }
  }

  fun setCameraPowerProfile(profile: CameraPowerProfile) {
    updatePrefs { it.copy(cameraPowerProfile = profile) }
  }

  fun setDuplicateGateMode(mode: DuplicateGateMode) {
    updatePrefs { it.copy(duplicateGateMode = mode) }
  }

  fun setScannerFlashSensationEnabled(enabled: Boolean) {
    updatePrefs { it.copy(scannerFlashSensationEnabled = enabled) }
  }

  fun setDuplicateCooldownMs(cooldownMs: Long) {
    updatePrefs { it.copy(duplicateCooldownMs = cooldownMs) }
  }

  fun setIdleTimeoutSeconds(seconds: Int) {
    updatePrefs { it.copy(idleTimeoutSeconds = seconds) }
    lastActivityElapsedMs = SystemClock.elapsedRealtime()
  }

  fun setAlwaysOnMode(alwaysOn: Boolean) {
    updatePrefs { it.copy(alwaysOnMode = alwaysOn) }
    if (alwaysOn) _isIdlePaused.value = false
  }

  fun setVolumeButtonTrigger(enabled: Boolean) {
    updatePrefs { it.copy(volumeButtonTrigger = enabled) }
  }

  fun setShowTelemetryOverlay(show: Boolean) {
    updatePrefs { it.copy(showTelemetryOverlay = show) }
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

  suspend fun saveToPublicDownloads(isCsv: Boolean, grouped: Boolean): ExportedDownloadResult? =
    historyRepository.saveToPublicDownloads(isCsv, grouped, mappedItems.value)

  fun buildExportPayload(isCsv: Boolean, grouped: Boolean): Pair<String, String>? =
    historyRepository.buildExportPayload(isCsv, grouped, mappedItems.value)

  suspend fun exportCsvUri(grouped: Boolean): Uri? =
    historyRepository.exportCsvUri(grouped, mappedItems.value)

  suspend fun exportJsonUri(grouped: Boolean): Uri? =
    historyRepository.exportJsonUri(grouped, mappedItems.value)

  fun effectiveEvSteps(): Int {
    val prefs = preferences.value
    val caps = _cameraCapabilities.value
    if (!caps.evSupported) return 0
    val desired = when (prefs.evMode) {
      EvMode.AUTO -> _adaptiveEvSteps.value
      EvMode.MANUAL -> if (_isTorchCurrentlyActive.value && prefs.antiGlareAutoEv) {
        prefs.torchEvSteps
      } else {
        prefs.manualEvSteps
      }
    }
    return desired.coerceIn(caps.evMinIndex, caps.evMaxIndex)
  }

  private fun updatePrefs(transform: (ScannerPreferences) -> ScannerPreferences) {
    viewModelScope.launch {
      preferencesRepository.update(transform)
    }
  }

  override fun onCleared() {
    historyRepository.flushAsync()
    runCatching { galleryScanner.close() }
    feedbackManager.release()
    webhookClient.shutdown()
    super.onCleared()
  }
}
