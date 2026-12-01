package com.lumascan.scanner.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.SystemClock
import android.util.Size
import android.view.View
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lumascan.scanner.engine.BarcodeAnalyzer
import com.lumascan.scanner.engine.DetectedBarcode
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.CameraCapabilities
import com.lumascan.scanner.model.CameraPowerProfile
import com.lumascan.scanner.model.ContrastMode
import com.lumascan.scanner.model.EvMode
import com.lumascan.scanner.model.FlashMode
import com.lumascan.scanner.model.TelemetryState
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@Composable
fun CameraScannerViewport(
  modifier: Modifier = Modifier,
  desiredZoomRatio: Float,
  defaultLaunchZoom: Float,
  autoZoomEnabled: Boolean,
  manualZoomNonce: Long,
  cameraPowerProfile: CameraPowerProfile,
  flashMode: FlashMode,
  contrastMode: ContrastMode,
  monochromePreviewInHighContrast: Boolean,
  evMode: EvMode,
  manualEvSteps: Int,
  capabilities: CameraCapabilities,
  barcodeFormatMode: BarcodeFormatMode,
  allowUnchecked1DFormats: Boolean,
  bypassConsensus: Boolean,
  isHoldLocked: Boolean,
  isAnalysisPaused: Boolean,
  isCameraUnbound: Boolean,
  focusTriggerNonce: Long,
  resetItemNonce: Long,
  flashPulseNonce: Long,
  desiredEvIndex: Int,
  onManualZoomChanged: (Float) -> Unit,
  onAutoZoomRequested: (Float) -> Unit,
  onCapabilitiesResolved: (CameraCapabilities) -> Unit,
  onBarcodeDetected: (DetectedBarcode) -> Unit,
  onFrameBarcodesObserved: (Set<Pair<String, String>>, Long) -> Unit,
  onTelemetryUpdated: (TelemetryState) -> Unit,
  onTorchActiveChanged: (Boolean) -> Unit,
  onAdaptiveEvChanged: (Int) -> Unit,
  onScanQualityHint: (String?) -> Unit,
  onTapFocus: (Offset) -> Unit,
  onTapWhileHold: () -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val viewConfig = LocalViewConfiguration.current

  val currentOnBarcodeDetected by rememberUpdatedState(onBarcodeDetected)
  val currentOnFrameBarcodes by rememberUpdatedState(onFrameBarcodesObserved)
  val currentOnTelemetryUpdated by rememberUpdatedState(onTelemetryUpdated)
  val currentOnTorchActiveChanged by rememberUpdatedState(onTorchActiveChanged)
  val currentOnAdaptiveEvChanged by rememberUpdatedState(onAdaptiveEvChanged)
  val currentOnScanQualityHint by rememberUpdatedState(onScanQualityHint)
  val currentOnManualZoomChanged by rememberUpdatedState(onManualZoomChanged)
  val currentOnAutoZoomRequested by rememberUpdatedState(onAutoZoomRequested)
  val currentOnCapabilities by rememberUpdatedState(onCapabilitiesResolved)
  val currentOnTapFocus by rememberUpdatedState(onTapFocus)
  val currentOnTapWhileHold by rememberUpdatedState(onTapWhileHold)
  val currentDesiredZoom by rememberUpdatedState(desiredZoomRatio)
  val currentIsHoldLocked by rememberUpdatedState(isHoldLocked)
  val currentIsAnalysisPaused by rememberUpdatedState(isAnalysisPaused)

  val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
  val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

  var boundCamera by remember { mutableStateOf<Camera?>(null) }
  var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
  var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
  var imageAnalysisRef by remember { mutableStateOf<ImageAnalysis?>(null) }
  var lastFlashStrobeMs by remember { mutableLongStateOf(0L) }
  var torchRequested by remember { mutableStateOf(false) }

  val monochromeContrastPaint = remember {
    Paint().apply {
      val gray = ColorMatrix().apply { setSaturation(0f) }
      val contrast = 1.65f
      val translate = (-0.5f * contrast + 0.5f) * 255f
      val contrastBoost = ColorMatrix(
        floatArrayOf(
          contrast, 0f, 0f, 0f, translate,
          0f, contrast, 0f, 0f, translate,
          0f, 0f, contrast, 0f, translate,
          0f, 0f, 0f, 1f, 0f,
        ),
      )
      gray.postConcat(contrastBoost)
      colorFilter = ColorMatrixColorFilter(gray)
    }
  }

  val analyzer = remember {
    BarcodeAnalyzer(
      onBarcodeDetected = { detected ->
        mainExecutor.execute { currentOnBarcodeDetected(detected) }
      },
      onFrameBarcodesObserved = { observed, nowMs ->
        currentOnFrameBarcodes(observed, nowMs)
      },
      onTelemetryUpdated = { telemetry ->
        mainExecutor.execute { currentOnTelemetryUpdated(telemetry) }
      },
      onAutoTorchChanged = { active ->
        mainExecutor.execute {
          torchRequested = active
          currentOnTorchActiveChanged(active)
        }
      },
      onAdaptiveEvChanged = { steps ->
        mainExecutor.execute { currentOnAdaptiveEvChanged(steps) }
      },
      onAutoZoomRequested = { nextZoom ->
        mainExecutor.execute { currentOnAutoZoomRequested(nextZoom) }
      },
      onScanQualityHint = { hint ->
        mainExecutor.execute { currentOnScanQualityHint(hint) }
      },
    )
  }

  LaunchedEffect(barcodeFormatMode) {
    analyzer.formatMode = barcodeFormatMode
  }

  LaunchedEffect(allowUnchecked1DFormats) {
    analyzer.allowUnchecked1DFormats = allowUnchecked1DFormats
  }

  LaunchedEffect(bypassConsensus) {
    analyzer.bypassConsensus = bypassConsensus
  }

  LaunchedEffect(contrastMode) {
    analyzer.contrastMode = contrastMode
  }

  LaunchedEffect(cameraPowerProfile) {
    analyzer.cameraPowerProfile = cameraPowerProfile
  }

  LaunchedEffect(flashMode) {
    analyzer.flashMode = flashMode
  }

  LaunchedEffect(evMode, manualEvSteps, capabilities.evMinIndex, capabilities.evMaxIndex) {
    analyzer.evMode = evMode
    analyzer.manualEvSteps = manualEvSteps
    analyzer.evMinIndex = capabilities.evMinIndex
    analyzer.evMaxIndex = capabilities.evMaxIndex
  }

  LaunchedEffect(autoZoomEnabled, defaultLaunchZoom, desiredZoomRatio, capabilities.minZoomRatio, capabilities.maxZoomRatio) {
    analyzer.autoZoomEnabled = autoZoomEnabled
    analyzer.defaultLaunchZoom = defaultLaunchZoom
    analyzer.currentZoomRatio = desiredZoomRatio
    analyzer.minZoomRatio = capabilities.minZoomRatio
    analyzer.maxZoomRatio = capabilities.maxZoomRatio
  }

  LaunchedEffect(manualZoomNonce) {
    if (manualZoomNonce > 0L) {
      analyzer.notifyManualZoom()
    }
  }

  LaunchedEffect(resetItemNonce) {
    if (resetItemNonce > 0L) {
      analyzer.resetForNextItem()
    }
  }

  // Bind or completely unbind camera hardware when entering/exiting Idle Standby
  LaunchedEffect(previewViewRef, cameraProviderRef, isCameraUnbound, lifecycleOwner) {
    val provider = cameraProviderRef ?: return@LaunchedEffect
    val previewView = previewViewRef ?: return@LaunchedEffect

    if (isCameraUnbound) {
      runCatching {
        imageAnalysisRef?.clearAnalyzer()
        analyzer.isPaused = true
        analyzer.resetControllers()
        torchRequested = false
        boundCamera?.cameraControl?.enableTorch(false)
        currentOnTorchActiveChanged(false)
        provider.unbindAll()
      }
      boundCamera = null
      imageAnalysisRef = null
      return@LaunchedEffect
    }

    val session = bindCameraSession(
      cameraProvider = provider,
      lifecycleOwner = lifecycleOwner,
      previewView = previewView,
      analyzer = analyzer,
      analyzerExecutor = analyzerExecutor,
      attachAnalyzerImmediately = !currentIsAnalysisPaused,
      initialZoom = currentDesiredZoom,
      onCapabilities = currentOnCapabilities,
    )
    boundCamera = session?.camera
    imageAnalysisRef = session?.imageAnalysis
  }

  // Clear/restore analyzer dynamically when Hold-locked or modal sheet opens
  LaunchedEffect(imageAnalysisRef, isAnalysisPaused, isCameraUnbound) {
    val analysis = imageAnalysisRef ?: return@LaunchedEffect
    if (isAnalysisPaused || isCameraUnbound) {
      analyzer.isPaused = true
      analysis.clearAnalyzer()
    } else {
      analyzer.isPaused = false
      analysis.setAnalyzer(analyzerExecutor, analyzer)
    }
  }

  // Toggle monochrome preview only when Developer Force High-Contrast + Mono Preview are enabled
  LaunchedEffect(previewViewRef, contrastMode, monochromePreviewInHighContrast) {
    val pv = previewViewRef ?: return@LaunchedEffect
    if (contrastMode == ContrastMode.FORCE_HIGH && monochromePreviewInHighContrast) {
      pv.setLayerType(View.LAYER_TYPE_HARDWARE, monochromeContrastPaint)
    } else {
      pv.setLayerType(View.LAYER_TYPE_NONE, null)
    }
  }

  // Apply torch state; force OFF immediately whenever paused or unbound
  LaunchedEffect(boundCamera, torchRequested, isAnalysisPaused, isCameraUnbound) {
    val cam = boundCamera ?: return@LaunchedEffect
    val shouldEnable = torchRequested && !isAnalysisPaused && !isCameraUnbound
    if (cam.cameraInfo.hasFlashUnit()) {
      cam.cameraControl.enableTorch(shouldEnable)
    }
    currentOnTorchActiveChanged(shouldEnable)
  }

  // Developer-only LED confirmation strobe (rate-limited, off by default for battery life)
  LaunchedEffect(boundCamera, flashPulseNonce) {
    val cam = boundCamera ?: return@LaunchedEffect
    if (flashPulseNonce <= 0L || !cam.cameraInfo.hasFlashUnit()) return@LaunchedEffect
    val now = SystemClock.elapsedRealtime()
    if (torchRequested || isCameraUnbound || (now - lastFlashStrobeMs) < 600L) return@LaunchedEffect
    lastFlashStrobeMs = now
    try {
      cam.cameraControl.enableTorch(true)
      kotlinx.coroutines.delay(55L)
    } finally {
      if (!torchRequested && !isCameraUnbound) {
        cam.cameraControl.enableTorch(false)
      }
    }
  }

  LaunchedEffect(boundCamera, focusTriggerNonce) {
    val cam = boundCamera ?: return@LaunchedEffect
    if (focusTriggerNonce > 0L) {
      triggerCenterFocus(cam, previewViewRef)
    }
  }

  // Apply Exposure Compensation index dynamically
  LaunchedEffect(boundCamera, desiredEvIndex) {
    val cam = boundCamera ?: return@LaunchedEffect
    val exp = cam.cameraInfo.exposureState
    if (exp.isExposureCompensationSupported) {
      val clamped = desiredEvIndex.coerceIn(
        exp.exposureCompensationRange.lower,
        exp.exposureCompensationRange.upper,
      )
      cam.cameraControl.setExposureCompensationIndex(clamped)
    }
  }

  // Apply zoom ratio cleanly without interrupting continuous AF with forced re-metering sweeps
  LaunchedEffect(boundCamera, desiredZoomRatio) {
    val cam = boundCamera ?: return@LaunchedEffect
    val zoomState = cam.cameraInfo.zoomState.value
    val minZ = zoomState?.minZoomRatio ?: 1.0f
    val maxZ = zoomState?.maxZoomRatio ?: 4.0f
    val clamped = desiredZoomRatio.coerceIn(minZ, maxZ)
    cam.cameraControl.setZoomRatio(clamped)
  }

  // Release torch & analyzer cleanly when app goes to background
  DisposableEffect(lifecycleOwner, boundCamera) {
    var pausedByLifecycle = false
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
          pausedByLifecycle = true
          analyzer.isPaused = true
          imageAnalysisRef?.clearAnalyzer()
          analyzer.resetControllers()
          torchRequested = false
          currentOnTorchActiveChanged(false)
          boundCamera?.cameraControl?.enableTorch(false)
        }

        Lifecycle.Event.ON_RESUME -> {
          if (pausedByLifecycle) {
            pausedByLifecycle = false
            val paused = currentIsAnalysisPaused
            analyzer.isPaused = paused
            if (!paused) {
              imageAnalysisRef?.setAnalyzer(analyzerExecutor, analyzer)
              boundCamera?.let { triggerCenterFocus(it, previewViewRef) }
            }
          }
        }

        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      analyzer.close()
      analyzerExecutor.shutdown()
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .pointerInput(boundCamera, previewViewRef) {
        awaitEachGesture {
          val firstDown = awaitFirstDown(requireUnconsumed = false)
          val downPosition = firstDown.position
          val downTimeMs = SystemClock.elapsedRealtime()
          var hasPinchZoomed = false
          var maxPointerDistance = 0f

          while (true) {
            val event = awaitPointerEvent()
            val pressedPointers = event.changes.count { it.pressed }
            if (pressedPointers >= 2) {
              val zoomChange = event.calculateZoom()
              if (abs(zoomChange - 1f) > 0.004f) {
                hasPinchZoomed = true
                val cam = boundCamera
                val zoomState = cam?.cameraInfo?.zoomState?.value
                val minZ = zoomState?.minZoomRatio ?: 1.0f
                val maxZ = zoomState?.maxZoomRatio ?: 4.0f
                val nextZoom = (currentDesiredZoom * zoomChange).coerceIn(minZ, maxZ)
                analyzer.notifyManualZoom()
                currentOnManualZoomChanged(nextZoom)
              }
              event.changes.forEach { it.consume() }
            } else if (pressedPointers == 1) {
              val pos = event.changes.first().position
              val dist = (pos - downPosition).getDistance()
              if (dist > maxPointerDistance) {
                maxPointerDistance = dist
              }
            } else {
              val elapsed = SystemClock.elapsedRealtime() - downTimeMs
              if (!hasPinchZoomed && maxPointerDistance <= viewConfig.touchSlop && elapsed < 360L) {
                if (currentIsHoldLocked) {
                  currentOnTapWhileHold()
                } else {
                  val cam = boundCamera
                  val pv = previewViewRef
                  if (cam != null && pv != null) {
                    val point = pv.meteringPointFactory.createPoint(downPosition.x, downPosition.y)
                    val action = FocusMeteringAction.Builder(
                      point,
                      FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
                    )
                      .setAutoCancelDuration(4, TimeUnit.SECONDS)
                      .build()
                    cam.cameraControl.startFocusAndMetering(action)
                    currentOnTapFocus(downPosition)
                  }
                }
              }
              break
            }
          }
        }
      },
  ) {
    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { ctx ->
        PreviewView(ctx).apply {
          implementationMode = PreviewView.ImplementationMode.COMPATIBLE
          scaleType = PreviewView.ScaleType.FILL_CENTER
          post { previewViewRef = this }

          val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
          cameraProviderFuture.addListener(
            {
              cameraProviderRef = runCatching { cameraProviderFuture.get() }.getOrNull()
            },
            mainExecutor,
          )
        }
      },
      onRelease = {
        runCatching {
          cameraProviderRef?.unbindAll()
        }
      },
    )
  }
}

private data class BoundCameraSession(
  val camera: Camera,
  val imageAnalysis: ImageAnalysis,
)

private fun bindCameraSession(
  cameraProvider: ProcessCameraProvider,
  lifecycleOwner: LifecycleOwner,
  previewView: PreviewView,
  analyzer: ImageAnalysis.Analyzer,
  analyzerExecutor: java.util.concurrent.Executor,
  attachAnalyzerImmediately: Boolean,
  initialZoom: Float,
  onCapabilities: (CameraCapabilities) -> Unit,
): BoundCameraSession? {
  val analysisResolutionSelector = ResolutionSelector.Builder()
    .setResolutionStrategy(
      ResolutionStrategy(
        Size(1280, 720),
        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
      ),
    )
    .build()

  val previewResolutionSelector = ResolutionSelector.Builder()
    .setResolutionStrategy(
      ResolutionStrategy(
        Size(1280, 720),
        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
      ),
    )
    .build()

  val preview = Preview.Builder()
    .setResolutionSelector(previewResolutionSelector)
    .build()
    .also { it.surfaceProvider = previewView.surfaceProvider }

  val imageAnalysis = ImageAnalysis.Builder()
    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
    .setResolutionSelector(analysisResolutionSelector)
    .build()
    .also {
      if (attachAnalyzerImmediately) {
        it.setAnalyzer(analyzerExecutor, analyzer)
      }
    }

  return runCatching {
    cameraProvider.unbindAll()
    val viewPort = if (previewView.width > 0 && previewView.height > 0) previewView.viewPort else null
    val camera = if (viewPort != null) {
      val group = UseCaseGroup.Builder()
        .setViewPort(viewPort)
        .addUseCase(preview)
        .addUseCase(imageAnalysis)
        .build()
      cameraProvider.bindToLifecycle(
        lifecycleOwner,
        CameraSelector.DEFAULT_BACK_CAMERA,
        group,
      )
    } else {
      cameraProvider.bindToLifecycle(
        lifecycleOwner,
        CameraSelector.DEFAULT_BACK_CAMERA,
        preview,
        imageAnalysis,
      )
    }

    val expState = camera.cameraInfo.exposureState
    val zoomVal = camera.cameraInfo.zoomState.value
    val minZ = zoomVal?.minZoomRatio ?: 1.0f
    val maxZ = zoomVal?.maxZoomRatio ?: 4.0f
    val safeInitialZoom = initialZoom.coerceIn(minZ, maxZ)

    camera.cameraControl.setZoomRatio(safeInitialZoom)

    onCapabilities(
      CameraCapabilities(
        minZoomRatio = minZ,
        maxZoomRatio = maxZ,
        currentZoomRatio = safeInitialZoom,
        hasFlashUnit = camera.cameraInfo.hasFlashUnit(),
        evSupported = expState.isExposureCompensationSupported,
        evMinIndex = expState.exposureCompensationRange.lower,
        evMaxIndex = expState.exposureCompensationRange.upper,
        evStep = expState.exposureCompensationStep.toFloat(),
        activeEvIndex = expState.exposureCompensationIndex,
      ),
    )

    camera.cameraInfo.zoomState.observe(lifecycleOwner) { z ->
      if (z != null) {
        val curExp = camera.cameraInfo.exposureState
        onCapabilities(
          CameraCapabilities(
            minZoomRatio = z.minZoomRatio,
            maxZoomRatio = z.maxZoomRatio,
            currentZoomRatio = z.zoomRatio,
            hasFlashUnit = camera.cameraInfo.hasFlashUnit(),
            evSupported = curExp.isExposureCompensationSupported,
            evMinIndex = curExp.exposureCompensationRange.lower,
            evMaxIndex = curExp.exposureCompensationRange.upper,
            evStep = curExp.exposureCompensationStep.toFloat(),
            activeEvIndex = curExp.exposureCompensationIndex,
          ),
        )
      }
    }

    triggerCenterFocus(camera, previewView)
    BoundCameraSession(camera = camera, imageAnalysis = imageAnalysis)
  }.getOrNull()
}

private fun triggerCenterFocus(camera: Camera, previewView: PreviewView?) {
  val factory = if (previewView != null && previewView.width > 0 && previewView.height > 0) {
    previewView.meteringPointFactory
  } else {
    SurfaceOrientedMeteringPointFactory(1f, 1f)
  }
  val centerPoint = if (previewView != null && previewView.width > 0 && previewView.height > 0) {
    factory.createPoint(previewView.width / 2f, previewView.height / 2f)
  } else {
    factory.createPoint(0.5f, 0.5f)
  }
  val action = FocusMeteringAction.Builder(
    centerPoint,
    FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE,
  )
    .setAutoCancelDuration(3, TimeUnit.SECONDS)
    .build()
  camera.cameraControl.startFocusAndMetering(action)
}
