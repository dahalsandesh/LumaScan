package com.lumascan.scanner

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lumascan.scanner.contract.LumaScanContract
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.EvMode
import com.lumascan.scanner.ui.ScannerViewModel
import com.lumascan.scanner.ui.components.BottomControlDeck
import com.lumascan.scanner.ui.components.CameraScannerViewport
import com.lumascan.scanner.ui.components.FloatingScanResultCard
import com.lumascan.scanner.ui.components.IdleStandbyOverlay
import com.lumascan.scanner.ui.components.ReticleOverlay
import com.lumascan.scanner.ui.components.TopScannerHud
import com.lumascan.scanner.ui.screens.CameraPermissionScreen
import com.lumascan.scanner.ui.screens.HistoryBottomSheet
import com.lumascan.scanner.ui.screens.ItemMappingBottomSheet
import com.lumascan.scanner.ui.screens.SettingsBottomSheet
import com.lumascan.scanner.ui.theme.LumaScanTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val viewModel: ScannerViewModel by viewModels()

  private var volumeTriggerEligible: Boolean = false

  override fun onCreate(savedInstanceState: Bundle?) {
    val splashScreen = installSplashScreen()
    super.onCreate(savedInstanceState)

    val isExternalScanRequest = intent?.action == LumaScanContract.ACTION_SCAN
    viewModel.setExternalCallerMode(isExternalScanRequest)

    splashScreen.setKeepOnScreenCondition { !viewModel.isInitialReady.value }

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )

    setContent {
      LumaScanTheme {
        LumaScanRoot(
          activity = this,
          viewModel = viewModel,
          isExternalScanRequest = isExternalScanRequest,
          onVolumeTriggerEligibilityChanged = { eligible -> volumeTriggerEligible = eligible },
        )
      }
    }
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    if (volumeTriggerEligible &&
      (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)
    ) {
      if (event?.repeatCount == 0) {
        viewModel.onVolumeTriggerPressed()
      }
      return true
    }
    return super.onKeyDown(keyCode, event)
  }
}

private data class MappingEditTarget(
  val code: String,
  val format: String,
)

@Composable
private fun LumaScanRoot(
  activity: ComponentActivity,
  viewModel: ScannerViewModel,
  isExternalScanRequest: Boolean,
  onVolumeTriggerEligibilityChanged: (Boolean) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val coroutineScope = rememberCoroutineScope()

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }
  var permissionRequestedOnce by remember { mutableStateOf(false) }
  var permanentlyDenied by remember { mutableStateOf(false) }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasCameraPermission = granted
    permissionRequestedOnce = true
    if (!granted) {
      permanentlyDenied = !ActivityCompat.shouldShowRequestPermissionRationale(
        activity,
        Manifest.permission.CAMERA,
      )
    } else {
      permanentlyDenied = false
    }
  }

  val galleryPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      viewModel.scanFromImageUri(uri)
    }
  }

  // Fallback SAF document saver for Android 8.0–9 (API 26–28)
  var pendingSaveContent by remember { mutableStateOf<String?>(null) }
  val createCsvLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/csv"),
  ) { uri ->
    val content = pendingSaveContent
    pendingSaveContent = null
    if (uri != null && content != null) {
      writeTextToUri(context, uri, content)
    }
  }
  val createJsonLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri ->
    val content = pendingSaveContent
    pendingSaveContent = null
    if (uri != null && content != null) {
      writeTextToUri(context, uri, content)
    }
  }
  val importCatalogCsvLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      val text = readTextFromUri(context, uri)
      if (text != null) {
        viewModel.importCatalogCsv(text)
      } else {
        Toast.makeText(context, "Could not read CSV file", Toast.LENGTH_SHORT).show()
      }
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
          hasCameraPermission = granted
          if (granted) {
            permanentlyDenied = false
            viewModel.notifyUserActivity()
          }
        }
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
          viewModel.flushHistoryToDisk()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(Unit) {
    viewModel.uiMessages.collect { message ->
      Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
  }

  val mappedItems by viewModel.mappedItems.collectAsStateWithLifecycle()

  // Complete external Intent contract cleanly when invoked by another inventory app
  LaunchedEffect(isExternalScanRequest) {
    if (isExternalScanRequest) {
      viewModel.externalResultScan.collect { record ->
        val mapped = mappedItems[record.code]
        val resultIntent = Intent().apply {
          putExtra(LumaScanContract.EXTRA_BARCODE_CODE, record.code)
          putExtra(LumaScanContract.EXTRA_BARCODE_FORMAT, record.format)
          putExtra(LumaScanContract.EXTRA_DECODE_LATENCY_MS, record.decodeLatencyMs)
          putExtra(LumaScanContract.EXTRA_TIMESTAMP_MS, record.timestampMs)
          if (mapped != null) {
            putExtra(LumaScanContract.EXTRA_ITEM_NAME, mapped.name)
            putExtra(LumaScanContract.EXTRA_ITEM_CATEGORY, mapped.categoryOrSku)
          }
        }
        activity.setResult(Activity.RESULT_OK, resultIntent)
        activity.finish()
      }
    }
  }

  if (!hasCameraPermission) {
    onVolumeTriggerEligibilityChanged(false)
    CameraPermissionScreen(
      permanentlyDenied = permanentlyDenied && permissionRequestedOnce,
      onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
      onOpenAppSettings = {
        val intent = Intent(
          Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
          Uri.fromParts("package", context.packageName, null),
        )
        context.startActivity(intent)
      },
    )
    return
  }

  val preferences by viewModel.preferences.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
  val capabilities by viewModel.cameraCapabilities.collectAsStateWithLifecycle()
  val desiredZoomRatio by viewModel.desiredZoomRatio.collectAsStateWithLifecycle()
  val manualZoomNonce by viewModel.manualZoomNonce.collectAsStateWithLifecycle()
  val latestScan by viewModel.latestScan.collectAsStateWithLifecycle()
  val pulseMs by viewModel.scanPulseTimestampMs.collectAsStateWithLifecycle()
  val flashPulseNonce by viewModel.scannerFlashPulseNonce.collectAsStateWithLifecycle()
  val isHoldLocked by viewModel.isHoldLocked.collectAsStateWithLifecycle()
  val isIdlePaused by viewModel.isIdlePaused.collectAsStateWithLifecycle()
  val isPairingQrMode by viewModel.isPairingQrMode.collectAsStateWithLifecycle()
  val focusRing by viewModel.focusRing.collectAsStateWithLifecycle()
  val focusTriggerNonce by viewModel.focusTriggerNonce.collectAsStateWithLifecycle()
  val resetItemNonce by viewModel.resetItemNonce.collectAsStateWithLifecycle()
  val isTorchActive by viewModel.isTorchCurrentlyActive.collectAsStateWithLifecycle()
  val scanQualityHint by viewModel.scanQualityHint.collectAsStateWithLifecycle()
  val historyRecords by viewModel.historyRecords.collectAsStateWithLifecycle()
  val aggregatedHistory by viewModel.aggregatedHistory.collectAsStateWithLifecycle()
  val webhookState by viewModel.webhookState.collectAsStateWithLifecycle()

  var showHistorySheet by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var mappingTarget by remember { mutableStateOf<MappingEditTarget?>(null) }

  val anySheetOpen = showHistorySheet || showSettingsSheet || mappingTarget != null
  LaunchedEffect(anySheetOpen) {
    viewModel.setSheetOpen(anySheetOpen)
  }

  LaunchedEffect(preferences.volumeButtonTrigger, hasCameraPermission, anySheetOpen) {
    onVolumeTriggerEligibilityChanged(preferences.volumeButtonTrigger && hasCameraPermission && !anySheetOpen)
  }

  val activeEvSteps = viewModel.effectiveEvSteps()
  val activeFormatMode = if (isPairingQrMode) BarcodeFormatMode.ONE_D_AND_2D else preferences.barcodeFormatMode
  val isAnalysisPaused = isHoldLocked || anySheetOpen

  fun handleDirectDownload(isCsv: Boolean, grouped: Boolean) {
    coroutineScope.launch {
      val downloaded = viewModel.saveToPublicDownloads(isCsv = isCsv, grouped = grouped)
      if (downloaded == null) {
        Toast.makeText(context, "No scans to export yet", Toast.LENGTH_SHORT).show()
      } else if (downloaded.uri != null) {
        Toast.makeText(context, "Saved to ${downloaded.displayLocation}", Toast.LENGTH_LONG).show()
      } else {
        val pair = viewModel.buildExportPayload(isCsv = isCsv, grouped = grouped)
        if (pair != null) {
          pendingSaveContent = pair.second
          if (isCsv) {
            createCsvLauncher.launch(pair.first)
          } else {
            createJsonLauncher.launch(pair.first)
          }
        }
      }
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    CameraScannerViewport(
      modifier = Modifier.fillMaxSize(),
      desiredZoomRatio = desiredZoomRatio,
      defaultLaunchZoom = preferences.defaultZoomRatio,
      autoZoomEnabled = preferences.autoZoomEnabled,
      manualZoomNonce = manualZoomNonce,
      cameraPowerProfile = preferences.cameraPowerProfile,
      flashMode = preferences.flashMode,
      contrastMode = preferences.contrastMode,
      monochromePreviewInHighContrast = preferences.monochromePreviewInHighContrast,
      evMode = preferences.evMode,
      manualEvSteps = preferences.manualEvSteps,
      capabilities = capabilities,
      barcodeFormatMode = activeFormatMode,
      allowUnchecked1DFormats = preferences.allowUnchecked1DFormats,
      bypassConsensus = isPairingQrMode,
      isHoldLocked = isHoldLocked,
      isAnalysisPaused = isAnalysisPaused,
      isCameraUnbound = isIdlePaused,
      focusTriggerNonce = focusTriggerNonce,
      resetItemNonce = resetItemNonce,
      flashPulseNonce = flashPulseNonce,
      desiredEvIndex = activeEvSteps,
      onManualZoomChanged = viewModel::onManualZoomSelected,
      onAutoZoomRequested = viewModel::onAutoZoomRequested,
      onCapabilitiesResolved = viewModel::updateCameraCapabilities,
      onBarcodeDetected = viewModel::onBarcodeDetected,
      onFrameBarcodesObserved = viewModel::onFrameBarcodesObserved,
      onTelemetryUpdated = viewModel::updateTelemetry,
      onTorchActiveChanged = viewModel::updateTorchActive,
      onAdaptiveEvChanged = viewModel::updateAdaptiveEvSteps,
      onScanQualityHint = viewModel::updateScanQualityHint,
      onTapFocus = { offset -> viewModel.triggerFocusRing(offset.x, offset.y) },
      onTapWhileHold = viewModel::resumeFromHold,
    )

    ReticleOverlay(
      modifier = Modifier.fillMaxSize(),
      formatMode = activeFormatMode,
      isHoldLocked = isHoldLocked || isIdlePaused,
      scanPulseTimestampMs = pulseMs,
      focusRing = focusRing,
    )

    TopScannerHud(
      modifier = Modifier.align(Alignment.TopCenter),
      preferences = preferences,
      telemetry = telemetry,
      currentZoomRatio = desiredZoomRatio,
      isTorchActive = isTorchActive,
      isHoldLocked = isHoldLocked,
      isPairingQrMode = isPairingQrMode,
      scanQualityHint = scanQualityHint,
      historyCount = historyRecords.size,
      onPickFromGallery = {
        viewModel.notifyUserActivity()
        galleryPickerLauncher.launch(
          PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
      },
      onOpenHistory = { showHistorySheet = true },
      onOpenSettings = { showSettingsSheet = true },
      onCancelPairing = viewModel::cancelPairingQrScan,
    )

    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val currentItemCount = remember(latestScan, aggregatedHistory) {
        val latest = latestScan ?: return@remember 0
        aggregatedHistory.firstOrNull {
          it.code == latest.code && it.format == latest.format
        }?.quantity ?: 1
      }

      FloatingScanResultCard(
        scanRecord = latestScan,
        mappedItem = latestScan?.let { mappedItems[it.code] },
        currentItemCount = currentItemCount,
        isHoldLocked = isHoldLocked,
        onCopy = { record -> copyToClipboard(context, record.code) },
        onShare = { record -> shareText(context, record.code, record.format) },
        onEditMapping = { record -> mappingTarget = MappingEditTarget(record.code, record.format) },
        onIncrementCount = viewModel::incrementLatestScan,
        onResumeHold = viewModel::resumeFromHold,
        onDismiss = viewModel::dismissLatestScanPill,
      )

      BottomControlDeck(
        preferences = preferences,
        capabilities = capabilities,
        currentZoomRatio = desiredZoomRatio,
        isTorchActive = isTorchActive,
        activeEvSteps = activeEvSteps,
        onZoomSelected = viewModel::onManualZoomSelected,
        onCycleFlash = viewModel::cycleFlashMode,
        onCycleContrastMode = viewModel::cycleContrastMode,
        onEvStepsChanged = viewModel::setActiveEvSteps,
        onSetEvAutoMode = { viewModel.setEvMode(EvMode.AUTO) },
        onCycleFormatMode = viewModel::cycleBarcodeFormatMode,
        onToggleCaptureMode = viewModel::toggleScanCaptureMode,
        onToggleBeep = viewModel::toggleBeep,
        onToggleVibrate = viewModel::toggleVibrate,
      )
    }

    if (isIdlePaused && !anySheetOpen) {
      IdleStandbyOverlay(onResume = viewModel::resumeFromIdle)
    }
  }

  if (showHistorySheet) {
    HistoryBottomSheet(
      records = historyRecords,
      aggregatedItems = aggregatedHistory,
      mappedItems = mappedItems,
      developerModeEnabled = preferences.developerModeEnabled,
      onDismiss = { showHistorySheet = false },
      onCopyCode = { code -> copyToClipboard(context, code) },
      onShareCode = { code, format -> shareText(context, code, format) },
      onEditMapping = { code, format -> mappingTarget = MappingEditTarget(code, format) },
      onImportCatalogCsv = {
        importCatalogCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
      },
      onDownloadCsv = { grouped -> handleDirectDownload(isCsv = true, grouped = grouped) },
      onDownloadJson = { grouped -> handleDirectDownload(isCsv = false, grouped = grouped) },
      onShareCsv = { grouped ->
        coroutineScope.launch {
          val uri = viewModel.exportCsvUri(grouped)
          if (uri != null) {
            shareFileUri(context, uri, "text/csv", "Share LumaScan CSV")
          }
        }
      },
      onDeleteRecord = viewModel::deleteHistoryRecord,
      onDeleteGroup = viewModel::deleteHistoryGroup,
      onIncrementGroup = viewModel::incrementQuantityForGroup,
      onDecrementGroup = viewModel::decrementQuantityForGroup,
      onClearAll = viewModel::clearHistory,
    )
  }

  if (showSettingsSheet) {
    SettingsBottomSheet(
      preferences = preferences,
      capabilities = capabilities,
      webhookState = webhookState,
      mappedItemsCount = mappedItems.size,
      onDismiss = { showSettingsSheet = false },
      onBeepChanged = viewModel::toggleBeep,
      onVibrateChanged = viewModel::toggleVibrate,
      onScanCaptureModeChanged = viewModel::setScanCaptureMode,
      onOnlyMappedItemsChanged = viewModel::setOnlyMappedItems,
      onVolumeTriggerChanged = viewModel::setVolumeButtonTrigger,
      onIdleTimeoutSelected = viewModel::setIdleTimeoutSeconds,
      onAlwaysOnModeChanged = viewModel::setAlwaysOnMode,
      onWebhookConfigChanged = viewModel::updateWebhookConfig,
      onTestWebhook = viewModel::testWebhook,
      onScanPairingQr = {
        showSettingsSheet = false
        viewModel.startPairingQrScan()
      },
      onDeveloperModeChanged = viewModel::setDeveloperModeEnabled,
      onCameraPowerProfileSelected = viewModel::setCameraPowerProfile,
      onAutoZoomEnabledChanged = viewModel::setAutoZoomEnabled,
      onDefaultZoomSelected = { zoom ->
        viewModel.setDefaultLaunchZoom(zoom)
        viewModel.onManualZoomSelected(zoom)
      },
      onContrastModeSelected = viewModel::setContrastMode,
      onToggleMonoPreview = viewModel::toggleMonochromePreviewInHighContrast,
      onEvModeSelected = viewModel::setEvMode,
      onBarcodeFormatModeSelected = viewModel::setBarcodeFormatMode,
      onAllowUnchecked1DFormatsChanged = viewModel::setAllowUnchecked1DFormats,
      onDuplicateGateModeSelected = viewModel::setDuplicateGateMode,
      onCooldownChanged = viewModel::setDuplicateCooldownMs,
      onScannerFlashSensationChanged = viewModel::setScannerFlashSensationEnabled,
      onTelemetryOverlayChanged = viewModel::setShowTelemetryOverlay,
    )
  }

  val activeMapping = mappingTarget
  if (activeMapping != null) {
    ItemMappingBottomSheet(
      barcode = activeMapping.code,
      format = activeMapping.format,
      existingMapping = mappedItems[activeMapping.code],
      onDismiss = { mappingTarget = null },
      onSave = { name, categoryOrSku, unitOrPrice, notes ->
        viewModel.saveMappedItem(
          code = activeMapping.code,
          name = name,
          categoryOrSku = categoryOrSku,
          unitOrPrice = unitOrPrice,
          notes = notes,
        )
      },
      onDelete = { viewModel.deleteMappedItem(activeMapping.code) },
    )
  }
}

private fun readTextFromUri(context: Context, uri: Uri): String? =
  runCatching {
    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
  }.getOrNull()

private fun writeTextToUri(context: Context, uri: Uri, content: String) {
  runCatching {
    context.contentResolver.openOutputStream(uri)?.use { stream ->
      stream.write(content.toByteArray(Charsets.UTF_8))
    }
    Toast.makeText(context, "Saved export file", Toast.LENGTH_SHORT).show()
  }.onFailure {
    Toast.makeText(context, "Failed to save export file", Toast.LENGTH_SHORT).show()
  }
}

private fun copyToClipboard(context: Context, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  clipboard.setPrimaryClip(ClipData.newPlainText("Barcode", text))
  Toast.makeText(context, "Copied: $text", Toast.LENGTH_SHORT).show()
}

private fun shareText(context: Context, code: String, format: String) {
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_SUBJECT, "LumaScan ($format)")
    putExtra(Intent.EXTRA_TEXT, code)
  }
  context.startActivity(Intent.createChooser(intent, "Share Scanned Code"))
}

private fun shareFileUri(context: Context, uri: Uri, mimeType: String, title: String) {
  val intent = Intent(Intent.ACTION_SEND).apply {
    type = mimeType
    putExtra(Intent.EXTRA_STREAM, uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  }
  context.startActivity(Intent.createChooser(intent, title))
}
