package com.lumascan.scanner.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.lumascan.scanner.engine.NormalizedRect
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.FocusRingState
import com.lumascan.scanner.ui.theme.AmberPulse
import com.lumascan.scanner.ui.theme.EmeraldLaser
import com.lumascan.scanner.ui.theme.TextPrimary
import kotlinx.coroutines.delay

@Composable
fun ReticleOverlay(
  modifier: Modifier = Modifier,
  formatMode: BarcodeFormatMode,
  isHoldLocked: Boolean,
  scanPulseTimestampMs: Long,
  focusRing: FocusRingState?,
) {
  val targetRoi = when (formatMode) {
    BarcodeFormatMode.ONE_D_FAST -> NormalizedRect.ONE_D_FAST_ROI
    BarcodeFormatMode.AUTO_1D_PRIORITY,
    BarcodeFormatMode.ONE_D_AND_2D -> NormalizedRect.ONE_D_2D_ROI
  }

  val animLeft by animateFloatAsState(targetRoi.left, tween(240), label = "roiLeft")
  val animTop by animateFloatAsState(targetRoi.top, tween(240), label = "roiTop")
  val animRight by animateFloatAsState(targetRoi.right, tween(240), label = "roiRight")
  val animBottom by animateFloatAsState(targetRoi.bottom, tween(240), label = "roiBottom")

  var isScanFlashing by remember { mutableStateOf(false) }
  LaunchedEffect(scanPulseTimestampMs) {
    if (scanPulseTimestampMs > 0L) {
      isScanFlashing = true
      delay(340L)
      isScanFlashing = false
    }
  }

  val bracketColor by animateColorAsState(
    targetValue = when {
      isScanFlashing || isHoldLocked -> EmeraldLaser
      else -> TextPrimary.copy(alpha = 0.92f)
    },
    animationSpec = tween(160),
    label = "bracketColor",
  )

  val sweepFraction = if (!isHoldLocked) {
    val infiniteTransition = rememberInfiniteTransition(label = "laserSweep")
    val animValue by infiniteTransition.animateFloat(
      initialValue = 0.08f,
      targetValue = 0.92f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1550, easing = LinearEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "sweepFraction",
    )
    animValue
  } else {
    0.5f
  }

  val focusRingScale by animateFloatAsState(
    targetValue = if (focusRing != null) 1f else 1.35f,
    animationSpec = tween(220),
    label = "focusRingScale",
  )

  Canvas(
    modifier = modifier
      .fillMaxSize()
      .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
  ) {
    val left = animLeft * size.width
    val top = animTop * size.height
    val right = animRight * size.width
    val bottom = animBottom * size.height
    val roiWidth = right - left
    val roiHeight = bottom - top
    val cornerRadiusPx = 18.dp.toPx()

    // Darkened industrial scrim outside active ROI
    drawRect(color = Color(0x9A080A0D))

    // Punch transparent window inside scrim
    drawRoundRect(
      color = Color.Transparent,
      topLeft = Offset(left, top),
      size = Size(roiWidth, roiHeight),
      cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
      blendMode = BlendMode.Clear,
    )

    // Subtle emerald glow wash on successful decode
    if (isScanFlashing) {
      drawRoundRect(
        color = EmeraldLaser.copy(alpha = 0.16f),
        topLeft = Offset(left, top),
        size = Size(roiWidth, roiHeight),
        cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
      )
    }

    // Hairline ROI frame
    drawRoundRect(
      color = if (isScanFlashing || isHoldLocked) EmeraldLaser.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.16f),
      topLeft = Offset(left, top),
      size = Size(roiWidth, roiHeight),
      cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
      style = Stroke(width = 1.dp.toPx()),
    )

    // Corner brackets
    val bracketLen = 28.dp.toPx()
    val strokePx = if (isScanFlashing) 4.dp.toPx() else 3.2.dp.toPx()
    val r = 14.dp.toPx()

    val brackets = Path().apply {
      // Top-left
      moveTo(left, top + bracketLen)
      lineTo(left, top + r)
      quadraticTo(left, top, left + r, top)
      lineTo(left + bracketLen, top)

      // Top-right
      moveTo(right - bracketLen, top)
      lineTo(right - r, top)
      quadraticTo(right, top, right, top + r)
      lineTo(right, top + bracketLen)

      // Bottom-left
      moveTo(left, bottom - bracketLen)
      lineTo(left, bottom - r)
      quadraticTo(left, bottom, left + r, bottom)
      lineTo(left + bracketLen, bottom)

      // Bottom-right
      moveTo(right - bracketLen, bottom)
      lineTo(right - r, bottom)
      quadraticTo(right, bottom, right, bottom - r)
      lineTo(right, bottom - bracketLen)
    }

    drawPath(
      path = brackets,
      color = bracketColor,
      style = Stroke(width = strokePx, cap = StrokeCap.Round),
    )

    // Animated horizontal laser line inside ROI
    if (!isHoldLocked) {
      val laserY = if (formatMode == BarcodeFormatMode.ONE_D_FAST) {
        // Center laser band with gentle oscillation in 1D-Fast strip
        top + roiHeight * (0.35f + 0.30f * sweepFraction)
      } else {
        top + roiHeight * sweepFraction
      }

      val beamInset = 14.dp.toPx()
      val beamBrush = Brush.horizontalGradient(
        colors = listOf(
          Color.Transparent,
          EmeraldLaser.copy(alpha = 0.92f),
          Color(0xFFC8FFE3),
          EmeraldLaser.copy(alpha = 0.92f),
          Color.Transparent,
        ),
        startX = left + beamInset,
        endX = right - beamInset,
      )

      drawLine(
        color = EmeraldLaser.copy(alpha = 0.22f),
        start = Offset(left + beamInset, laserY),
        end = Offset(right - beamInset, laserY),
        strokeWidth = 6.dp.toPx(),
        cap = StrokeCap.Round,
      )
      drawLine(
        brush = beamBrush,
        start = Offset(left + beamInset, laserY),
        end = Offset(right - beamInset, laserY),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }

    // Tap-to-focus ring indicator
    if (focusRing != null) {
      val radius = 26.dp.toPx() * focusRingScale
      drawCircle(
        color = AmberPulse.copy(alpha = 0.9f),
        radius = radius,
        center = Offset(focusRing.x, focusRing.y),
        style = Stroke(width = 2.dp.toPx()),
      )
      drawCircle(
        color = AmberPulse.copy(alpha = 0.55f),
        radius = 3.dp.toPx(),
        center = Offset(focusRing.x, focusRing.y),
      )
    }
  }
}
