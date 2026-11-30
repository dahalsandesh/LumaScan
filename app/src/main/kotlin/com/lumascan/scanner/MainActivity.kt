package com.lumascan.scanner

import android.Manifest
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
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.EvMode
import com.lumascan.scanner.model.ScanRecord
import com.lumascan.scanner.ui.ScannerViewModel
import com.lumascan.scanner.ui.components.BottomControlDeck
import com.lumascan.scanner.ui.components.CameraScannerViewport
import com.lumascan.scanner.ui.components.FloatingScanResultCard
import com.lumascan.scanner.ui.components.IdleStandbyOverlay
import com.lumascan.scanner.ui.components.ReticleOverlay
import com.lumascan.scanner.ui.components.TopScannerHud
import com.lumascan.scanner.ui.screens.CameraPermissionScreen
import com.lumascan.scanner.ui.screens.HistoryBottomSheet
import com.lumascan.scanner.ui.screens.ProductEditorBottomSheet
import com.lumascan.scanner.ui.screens.SettingsBottomSheet
import com.lumascan.scanner.ui.theme.LumaScanTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  private val viewModel: ScannerViewModel by viewModels()

  private var volumeTriggerEligible: Boolean = false

  override fun onCreate(savedInstanceState: Bundle?) {
    val splashScreen = installSplashScreen()
    super.onCreate(savedInstanceState)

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

@Composable
private fun LumaScanRoot(
  activity: ComponentActivity,
  viewModel: ScannerViewModel,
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

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
          PackageManager.PERMISSION_GRANTED
        hasCameraPermission = granted
        if (granted) {
          permanentlyDenied = false
          viewModel.notifyUserActivity()
        }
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
  val lookupState by viewModel.productLookupState.collectAsStateWithLifecycle()
  val pulseMs by viewModel.scanPulseTimestampMs.collectAsStateWithLifecycle()
  val flashPulseNonce by viewModel.scannerFlashPulseNonce.collectAsStateWithLifecycle()
  val isHoldLocked by viewModel.isHoldLocked.collectAsStateWithLifecycle()
  val isIdlePaused by viewModel.isIdlePaused.collectAsStateWithLifecycle()
  val isPairingQrMode by viewModel.isPairingQrMode.collectAsStateWithLifecycle()
  val focusRing by viewModel.focusRing.collectAsStateWithLifecycle()
  val focusTriggerNonce by viewModel.focusTriggerNonce.collectAsStateWithLifecycle()
  val isTorchActive by viewModel.isTorchCurrentlyActive.collectAsStateWithLifecycle()
  val historyRecords by viewModel.historyRecords.collectAsStateWithLifecycle()
  val aggregatedHistory by viewModel.aggregatedHistory.collectAsStateWithLifecycle()
  val cachedProducts by viewModel.cachedProducts.collectAsStateWithLifecycle()
  val webhookState by viewModel.webhookState.collectAsStateWithLifecycle()

  var showHistorySheet by remember { mutableStateOf(false) }
  var showSettingsSheet by remember { mutableStateOf(false) }
  var editingScanRecord by remember { mutableStateOf<ScanRecord?>(null) }

  val anySheetOpen = showHistorySheet || showSettingsSheet || editingScanRecord != null
  LaunchedEffect(anySheetOpen) {
    viewModel.setSheetOpen(anySheetOpen)
  }

  LaunchedEffect(preferences.volumeButtonTrigger, hasCameraPermission, anySheetOpen) {
    onVolumeTriggerEligibilityChanged(preferences.volumeButtonTrigger && hasCameraPermission && !anySheetOpen)
  }

  val activeEvSteps = viewModel.effectiveEvSteps()
  val activeFormatMode = if (isPairingQrMode) BarcodeFormatMode.ONE_D_AND_2D else preferences.barcodeFormatMode
  val isAnalysisPaused = isHoldLocked || isIdlePaused || anySheetOpen

  Box(modifier = Modifier.fillMaxSize()) {
    CameraScannerViewport(
      modifier = Modifier.fillMaxSize(),
      desiredZoomRatio = desiredZoomRatio,
      defaultLaunchZoom = preferences.defaultZoomRatio,
      autoZoomEnabled = preferences.autoZoomEnabled,
      manualZoomNonce = manualZoomNonce,
      flashMode = preferences.flashMode,
      contrastMode = preferences.contrastMode,
      monochromePreviewInHighContrast = preferences.monochromePreviewInHighContrast,
      evMode = preferences.evMode,
      manualEvSteps = preferences.manualEvSteps,
      capabilities = capabilities,
      barcodeFormatMode = activeFormatMode,
      isAnalysisPaused = isAnalysisPaused,
      focusTriggerNonce = focusTriggerNonce,
      flashPulseNonce = flashPulseNonce,
      desiredEvIndex = activeEvSteps,
      onManualZoomChanged = viewModel::onManualZoomSelected,
      onAutoZoomRequested = viewModel::onAutoZoomRequested,
      onCapabilitiesResolved = viewModel::updateCameraCapabilities,
      onBarcodeDetected = viewModel::onBarcodeDetected,
      onTelemetryUpdated = viewModel::updateTelemetry,
      onTorchActiveChanged = viewModel::updateTorchActive,
      onAdaptiveEvChanged = viewModel::updateAdaptiveEvSteps,
      onTapFocus = { offset -> viewModel.triggerFocusRing(offset.x, offset.y) },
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
      FloatingScanResultCard(
        scanRecord = latestScan,
        lookupState = lookupState,
        isHoldLocked = isHoldLocked,
        onCopy = { record -> copyToClipboard(context, record.code) },
        onShare = { record -> shareText(context, record.code, record.format) },
        onEditProduct = { record -> editingScanRecord = record },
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
      cachedProducts = cachedProducts,
      onDismiss = { showHistorySheet = false },
      onCopyCode = { code -> copyToClipboard(context, code) },
      onShareCode = { code, format -> shareText(context, code, format) },
      onExportCsv = { grouped ->
        coroutineScope.launch {
          val uri = viewModel.exportCsvUri(grouped)
          if (uri != null) {
            shareFileUri(context, uri, "text/csv", "Export LumaScan CSV")
          }
        }
      },
      onExportJson = { grouped ->
        coroutineScope.launch {
          val uri = viewModel.exportJsonUri(grouped)
          if (uri != null) {
            shareFileUri(context, uri, "application/json", "Export LumaScan JSON")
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
      onDismiss = { showSettingsSheet = false },
      onBeepChanged = viewModel::toggleBeep,
      onVibrateChanged = viewModel::toggleVibrate,
      onScanCaptureModeChanged = viewModel::setScanCaptureMode,
      onVolumeTriggerChanged = viewModel::setVolumeButtonTrigger,
      onOfflineLookupOnlyChanged = viewModel::setOfflineLookupOnly,
      onIdleTimeoutSelected = viewModel::setIdleTimeoutSeconds,
      onAlwaysOnModeChanged = viewModel::setAlwaysOnMode,
      onWebhookConfigChanged = viewModel::updateWebhookConfig,
      onTestWebhook = viewModel::testWebhook,
      onScanPairingQr = {
        showSettingsSheet = false
        viewModel.startPairingQrScan()
      },
      onDeveloperModeChanged = viewModel::setDeveloperModeEnabled,
      onAutoZoomEnabledChanged = viewModel::setAutoZoomEnabled,
      onDefaultZoomSelected = { zoom ->
        viewModel.setDefaultLaunchZoom(zoom)
        viewModel.onManualZoomSelected(zoom)
      },
      onContrastModeSelected = viewModel::setContrastMode,
      onToggleMonoPreview = viewModel::toggleMonochromePreviewInHighContrast,
      onEvModeSelected = viewModel::setEvMode,
      onBarcodeFormatModeSelected = viewModel::setBarcodeFormatMode,
      onCooldownChanged = viewModel::setDuplicateCooldownMs,
      onScannerFlashSensationChanged = viewModel::setScannerFlashSensationEnabled,
      onTelemetryOverlayChanged = viewModel::setShowTelemetryOverlay,
    )
  }

  val recordBeingEdited = editingScanRecord
  if (recordBeingEdited != null) {
    val activeLookup = lookupState?.takeIf { it.barcode == recordBeingEdited.code }
    ProductEditorBottomSheet(
      barcode = recordBeingEdited.code,
      gs1Origin = activeLookup?.gs1Origin,
      existingProduct = cachedProducts[recordBeingEdited.code] ?: activeLookup?.product,
      onDismiss = { editingScanRecord = null },
      onSave = { name, brand, category, quantity, noteOrPrice ->
        viewModel.saveCustomProduct(
          barcode = recordBeingEdited.code,
          name = name,
          brand = brand,
          category = category,
          quantity = quantity,
          noteOrPrice = noteOrPrice,
        )
        editingScanRecord = null
      },
    )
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
