package com.lumascan.scanner.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.CameraCapabilities
import com.lumascan.scanner.model.FlashMode
import com.lumascan.scanner.model.ScanCaptureMode
import com.lumascan.scanner.model.ScanRecord
import com.lumascan.scanner.model.ScannerPreferences
import com.lumascan.scanner.model.TelemetryState
import com.lumascan.scanner.ui.theme.AmberDim
import com.lumascan.scanner.ui.theme.AmberPulse
import com.lumascan.scanner.ui.theme.CharcoalSurface
import com.lumascan.scanner.ui.theme.CyanInfo
import com.lumascan.scanner.ui.theme.EmeraldDim
import com.lumascan.scanner.ui.theme.EmeraldLaser
import com.lumascan.scanner.ui.theme.MonoCodeStyle
import com.lumascan.scanner.ui.theme.ObsidianBg
import com.lumascan.scanner.ui.theme.SlateBorder
import com.lumascan.scanner.ui.theme.SlateCard
import com.lumascan.scanner.ui.theme.TextMuted
import com.lumascan.scanner.ui.theme.TextPrimary
import com.lumascan.scanner.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs

@Composable
fun TopScannerHud(
  modifier: Modifier = Modifier,
  preferences: ScannerPreferences,
  telemetry: TelemetryState,
  currentZoomRatio: Float,
  isTorchActive: Boolean,
  isHoldLocked: Boolean,
  historyCount: Int,
  onOpenHistory: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      // Brand + Mode badge
      Surface(
        color = Color(0xCC12161D),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.8f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .size(8.dp)
              .clip(CircleShape)
              .background(if (isHoldLocked) AmberPulse else EmeraldLaser),
          )
          Text(
            text = "LumaScan",
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = if (isHoldLocked) "HOLD" else preferences.barcodeFormatMode.shortLabel,
            style = MonoCodeStyle.copy(fontSize = 11.sp),
            color = if (isHoldLocked) AmberPulse else EmeraldLaser,
          )
        }
      }

      // Live Telemetry + Optical State Chips
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StatusMicroBadge(
          text = buildString {
            if (telemetry.decodeLatencyMs > 0L) {
              append("${telemetry.decodeLatencyMs} ms")
            } else {
              append("-- ms")
            }
            if (telemetry.fps > 0f) {
              append(" · ${telemetry.fps.toInt()} fps")
            }
          },
          accentColor = TextSecondary,
        )

        StatusMicroBadge(
          text = String.format(Locale.US, "%.1fx", currentZoomRatio),
          accentColor = CyanInfo,
        )

        if (isTorchActive) {
          StatusMicroBadge(
            text = if (preferences.flashMode == FlashMode.AUTO) "AUTO LED" else "LED ON",
            accentColor = AmberPulse,
            containerColor = AmberDim.copy(alpha = 0.85f),
          )
        }

        if (preferences.highContrastMode) {
          StatusMicroBadge(
            text = "HI-CON",
            accentColor = EmeraldLaser,
            containerColor = EmeraldDim.copy(alpha = 0.85f),
          )
        }
      }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Surface(
        onClick = onOpenHistory,
        color = Color(0xCC12161D),
        shape = CircleShape,
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.8f)),
      ) {
        Box(modifier = Modifier.padding(10.dp)) {
          BadgedBox(
            badge = {
              if (historyCount > 0) {
                Badge(
                  containerColor = EmeraldLaser,
                  contentColor = ObsidianBg,
                ) {
                  Text(
                    text = if (historyCount > 99) "99+" else historyCount.toString(),
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                  )
                }
              }
            },
          ) {
            Icon(
              imageVector = Icons.Rounded.History,
              contentDescription = "Scan History",
              tint = TextPrimary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }

      Surface(
        onClick = onOpenSettings,
        color = Color(0xCC12161D),
        shape = CircleShape,
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.8f)),
      ) {
        Box(modifier = Modifier.padding(10.dp)) {
          Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "Scanner Settings",
            tint = TextPrimary,
            modifier = Modifier.size(22.dp),
          )
        }
      }
    }
  }
}

@Composable
fun FloatingScanResultCard(
  modifier: Modifier = Modifier,
  scanRecord: ScanRecord?,
  isHoldLocked: Boolean,
  onCopy: (ScanRecord) -> Unit,
  onShare: (ScanRecord) -> Unit,
  onResumeHold: () -> Unit,
  onDismiss: () -> Unit,
) {
  AnimatedVisibility(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp),
    visible = scanRecord != null,
    enter = fadeIn() + slideInVertically { it / 3 },
    exit = fadeOut() + slideOutVertically { it / 3 },
  ) {
    if (scanRecord != null) {
      Surface(
        color = Color(0xEB151A22),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
          width = 1.2.dp,
          color = if (isHoldLocked) EmeraldLaser else SlateBorder,
        ),
        shadowElevation = 10.dp,
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                color = EmeraldDim,
                shape = RoundedCornerShape(6.dp),
              ) {
                Text(
                  text = scanRecord.format,
                  style = MonoCodeStyle.copy(fontSize = 11.sp),
                  color = EmeraldLaser,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
              if (scanRecord.decodeLatencyMs > 0L) {
                Text(
                  text = "${scanRecord.decodeLatencyMs} ms",
                  style = MonoCodeStyle.copy(fontSize = 11.sp),
                  color = TextSecondary,
                )
              }
              if (isHoldLocked) {
                Text(
                  text = "HELD",
                  style = MonoCodeStyle.copy(fontSize = 11.sp),
                  color = AmberPulse,
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { onCopy(scanRecord) },
                modifier = Modifier.size(32.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ContentCopy,
                  contentDescription = "Copy Code",
                  tint = TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
              IconButton(
                onClick = { onShare(scanRecord) },
                modifier = Modifier.size(32.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Share,
                  contentDescription = "Share Code",
                  tint = TextPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
              IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(32.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Dismiss",
                  tint = TextSecondary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          Text(
            text = scanRecord.code,
            style = MonoCodeStyle.copy(fontSize = 18.sp),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          if (isHoldLocked) {
            Button(
              onClick = onResumeHold,
              modifier = Modifier
                .fillMaxWidth()
                .height(40.dp),
              shape = RoundedCornerShape(12.dp),
              colors = ButtonDefaults.buttonColors(
                containerColor = EmeraldLaser,
                contentColor = ObsidianBg,
              ),
              contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Scan Next",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun BottomControlDeck(
  modifier: Modifier = Modifier,
  preferences: ScannerPreferences,
  capabilities: CameraCapabilities,
  currentZoomRatio: Float,
  isTorchActive: Boolean,
  activeEvSteps: Int,
  onZoomSelected: (Float) -> Unit,
  onCycleFlash: () -> Unit,
  onToggleHighContrast: () -> Unit,
  onEvStepsChanged: (Int) -> Unit,
  onToggleAntiGlareAutoEv: () -> Unit,
  onToggleFormatMode: () -> Unit,
  onToggleCaptureMode: () -> Unit,
  onToggleBeep: () -> Unit,
  onToggleVibrate: () -> Unit,
) {
  var evPanelExpanded by remember { mutableStateOf(false) }

  val maxSliderZoom = capabilities.maxZoomRatio.coerceIn(capabilities.minZoomRatio, 6.0f)
  val zoomPresets = remember(capabilities.minZoomRatio, capabilities.maxZoomRatio) {
    listOf(1.0f, 1.5f, 2.0f, 3.0f).filter {
      it >= capabilities.minZoomRatio - 0.05f && it <= capabilities.maxZoomRatio + 0.05f
    }.ifEmpty { listOf(capabilities.minZoomRatio) }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    color = Color(0xE812161D),
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.75f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(top = 12.dp, bottom = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Optional expandable Anti-Glare EV compensation drawer
      AnimatedVisibility(visible = evPanelExpanded && capabilities.evSupported) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SlateCard.copy(alpha = 0.85f))
            .border(1.dp, SlateBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val evValue = activeEvSteps * capabilities.evStep
            Text(
              text = String.format(Locale.US, "Exposure Comp: %+.1f EV", evValue),
              style = MonoCodeStyle.copy(fontSize = 12.sp),
              color = if (activeEvSteps < 0) CyanInfo else TextPrimary,
            )
            FilterChip(
              selected = preferences.antiGlareAutoEv,
              onClick = onToggleAntiGlareAutoEv,
              label = {
                Text(
                  text = "Auto -EV w/ LED",
                  style = MaterialTheme.typography.labelSmall,
                )
              },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = EmeraldDim,
                selectedLabelColor = EmeraldLaser,
                containerColor = CharcoalSurface,
                labelColor = TextSecondary,
              ),
              border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = preferences.antiGlareAutoEv,
                borderColor = SlateBorder,
                selectedBorderColor = EmeraldLaser.copy(alpha = 0.6f),
              ),
            )
          }

          Slider(
            value = activeEvSteps.toFloat(),
            onValueChange = { onEvStepsChanged(it.toInt()) },
            valueRange = capabilities.evMinIndex.toFloat()..capabilities.evMaxIndex.toFloat(),
            steps = (capabilities.evMaxIndex - capabilities.evMinIndex - 1).coerceAtLeast(0),
            colors = SliderDefaults.colors(
              thumbColor = CyanInfo,
              activeTrackColor = CyanInfo,
              inactiveTrackColor = SlateBorder,
            ),
          )
        }
      }

      // Zoom Presets + Smooth Zoom Slider
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          zoomPresets.forEach { preset ->
            val clampedPreset = preset.coerceIn(capabilities.minZoomRatio, capabilities.maxZoomRatio)
            val isSelected = abs(currentZoomRatio - clampedPreset) < 0.12f
            Surface(
              onClick = { onZoomSelected(clampedPreset) },
              color = if (isSelected) EmeraldDim else SlateCard,
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(
                width = 1.dp,
                color = if (isSelected) EmeraldLaser else SlateBorder,
              ),
            ) {
              Text(
                text = String.format(Locale.US, "%.1fx", preset),
                style = MonoCodeStyle.copy(fontSize = 11.sp),
                color = if (isSelected) EmeraldLaser else TextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              )
            }
          }
        }

        Slider(
          modifier = Modifier.weight(1f),
          value = currentZoomRatio.coerceIn(capabilities.minZoomRatio, maxSliderZoom),
          onValueChange = onZoomSelected,
          valueRange = capabilities.minZoomRatio..maxSliderZoom.coerceAtLeast(capabilities.minZoomRatio + 0.1f),
          colors = SliderDefaults.colors(
            thumbColor = EmeraldLaser,
            activeTrackColor = EmeraldLaser,
            inactiveTrackColor = SlateBorder,
          ),
        )
      }

      // Ergonomic One-Thumb Control Deck
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        DeckToggleTile(
          icon = when (preferences.flashMode) {
            FlashMode.AUTO -> Icons.Rounded.FlashAuto
            FlashMode.ON -> Icons.Rounded.FlashOn
            FlashMode.OFF -> Icons.Rounded.FlashOff
          },
          label = preferences.flashMode.label,
          active = isTorchActive || preferences.flashMode == FlashMode.ON,
          activeColor = AmberPulse,
          activeContainer = AmberDim,
          enabled = capabilities.hasFlashUnit,
          onClick = onCycleFlash,
        )

        DeckToggleTile(
          icon = Icons.Rounded.Contrast,
          label = "HI-CON",
          active = preferences.highContrastMode,
          activeColor = EmeraldLaser,
          activeContainer = EmeraldDim,
          onClick = onToggleHighContrast,
        )

        DeckToggleTile(
          icon = Icons.Rounded.Exposure,
          label = if (activeEvSteps != 0) "EV ${if (activeEvSteps > 0) "+" else ""}$activeEvSteps" else "EV",
          active = evPanelExpanded || activeEvSteps < 0,
          activeColor = CyanInfo,
          activeContainer = Color(0xFF0E2C3E),
          enabled = capabilities.evSupported,
          onClick = { evPanelExpanded = !evPanelExpanded },
        )

        DeckToggleTile(
          icon = if (preferences.barcodeFormatMode == BarcodeFormatMode.ONE_D_FAST) {
            Icons.Rounded.ViewWeek
          } else {
            Icons.Rounded.QrCodeScanner
          },
          label = preferences.barcodeFormatMode.shortLabel,
          active = preferences.barcodeFormatMode == BarcodeFormatMode.ONE_D_FAST,
          activeColor = EmeraldLaser,
          activeContainer = EmeraldDim,
          onClick = onToggleFormatMode,
        )

        DeckToggleTile(
          icon = if (preferences.scanCaptureMode == ScanCaptureMode.SINGLE_HOLD) {
            Icons.Rounded.PauseCircle
          } else {
            Icons.Rounded.CropFree
          },
          label = preferences.scanCaptureMode.shortLabel,
          active = preferences.scanCaptureMode == ScanCaptureMode.SINGLE_HOLD,
          activeColor = AmberPulse,
          activeContainer = AmberDim,
          onClick = onToggleCaptureMode,
        )

        DeckToggleTile(
          icon = if (preferences.beepEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
          label = "BEEP",
          active = preferences.beepEnabled,
          activeColor = EmeraldLaser,
          activeContainer = EmeraldDim,
          onClick = onToggleBeep,
        )

        DeckToggleTile(
          icon = Icons.Rounded.Vibration,
          label = "VIB",
          active = preferences.vibrateEnabled,
          activeColor = EmeraldLaser,
          activeContainer = EmeraldDim,
          onClick = onToggleVibrate,
        )
      }
    }
  }
}

@Composable
private fun DeckToggleTile(
  icon: ImageVector,
  label: String,
  active: Boolean,
  activeColor: Color,
  activeContainer: Color,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  val bg = when {
    !enabled -> CharcoalSurface.copy(alpha = 0.5f)
    active -> activeContainer
    else -> SlateCard
  }
  val border = when {
    !enabled -> SlateBorder.copy(alpha = 0.35f)
    active -> activeColor.copy(alpha = 0.7f)
    else -> SlateBorder
  }
  val tint = when {
    !enabled -> TextMuted
    active -> activeColor
    else -> TextSecondary
  }

  Column(
    modifier = Modifier
      .width(64.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(bg)
      .border(1.dp, border, RoundedCornerShape(14.dp))
      .clickable(enabled = enabled, onClick = onClick)
      .padding(vertical = 8.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = tint,
      modifier = Modifier.size(20.dp),
    )
    Text(
      text = label,
      style = MonoCodeStyle.copy(fontSize = 10.sp),
      color = tint,
      maxLines = 1,
      overflow = TextOverflow.Clip,
    )
  }
}

@Composable
private fun StatusMicroBadge(
  text: String,
  accentColor: Color,
  containerColor: Color = Color(0xCC12161D),
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(999.dp),
    border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.7f)),
  ) {
    Text(
      text = text,
      style = MonoCodeStyle.copy(fontSize = 11.sp),
      color = accentColor,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}
