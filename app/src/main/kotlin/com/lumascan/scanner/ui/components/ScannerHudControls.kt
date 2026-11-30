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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.CameraCapabilities
import com.lumascan.scanner.model.ContrastMode
import com.lumascan.scanner.model.EvMode
import com.lumascan.scanner.model.FlashMode
import com.lumascan.scanner.model.ProductLookupState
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
  isPairingQrMode: Boolean,
  historyCount: Int,
  onPickFromGallery: () -> Unit,
  onOpenHistory: () -> Unit,
  onOpenSettings: () -> Unit,
  onCancelPairing: () -> Unit,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .statusBarsPadding()
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                .background(
                  when {
                    isPairingQrMode -> CyanInfo
                    isHoldLocked -> AmberPulse
                    else -> EmeraldLaser
                  },
                ),
            )
            Text(
              text = "LumaScan",
              style = MaterialTheme.typography.labelMedium,
              color = TextPrimary,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = when {
                isPairingQrMode -> "PAIR QR"
                isHoldLocked -> "HOLD"
                preferences.developerModeEnabled -> preferences.barcodeFormatMode.shortLabel
                else -> "AUTO"
              },
              style = MonoCodeStyle.copy(fontSize = 11.sp),
              color = when {
                isPairingQrMode -> CyanInfo
                isHoldLocked -> AmberPulse
                else -> EmeraldLaser
              },
            )
          }
        }

        // Keep standard user view clutter-free; only show essential active cues (LED / Auto-Zoom)
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (isTorchActive) {
            StatusMicroBadge(
              text = if (preferences.flashMode == FlashMode.AUTO) "AUTO LIGHT" else "LIGHT ON",
              accentColor = AmberPulse,
              containerColor = AmberDim.copy(alpha = 0.85f),
            )
          }

          if (telemetry.autoZoomActive && !preferences.developerModeEnabled) {
            StatusMicroBadge(
              text = String.format(Locale.US, "AUTO %.1fx", currentZoomRatio),
              accentColor = CyanInfo,
            )
          }

          if (preferences.developerModeEnabled) {
            StatusMicroBadge(
              text = String.format(Locale.US, "%.1fx", currentZoomRatio),
              accentColor = CyanInfo,
            )
            if (telemetry.autoContrastActive) {
              StatusMicroBadge(
                text = String.format(Locale.US, "STRETCH %.1fx", telemetry.autoContrastGain),
                accentColor = EmeraldLaser,
                containerColor = EmeraldDim.copy(alpha = 0.85f),
              )
            }
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        HudRoundIconButton(
          icon = Icons.Rounded.PhotoLibrary,
          contentDescription = "Scan from Gallery",
          onClick = onPickFromGallery,
        )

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
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        HudRoundIconButton(
          icon = Icons.Rounded.Settings,
          contentDescription = "Scanner Settings",
          onClick = onOpenSettings,
        )
      }
    }

    if (isPairingQrMode) {
      Surface(
        color = Color(0xE60E2C3E),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CyanInfo),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Point camera at Desktop Pairing QR (lumascan://pair?url=...)",
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = onCancelPairing, modifier = Modifier.size(28.dp)) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Cancel Pairing",
              tint = CyanInfo,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }

    if (preferences.developerModeEnabled && preferences.showTelemetryOverlay) {
      Surface(
        color = Color(0xD80D1117),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.8f)),
      ) {
        Text(
          text = String.format(
            Locale.US,
            "DEV · %.1f fps · Luma %.0f · DR %d · Edges %d · EV %+d · Zoom %.1fx · %d ms%s",
            telemetry.fps,
            telemetry.meanLuminance,
            telemetry.dynamicRange,
            telemetry.edgeEnergyCount,
            telemetry.adaptiveEvSteps,
            currentZoomRatio,
            telemetry.decodeLatencyMs,
            if (telemetry.lastLookupSource.isNotBlank()) {
              " · ${telemetry.lastLookupSource} (${telemetry.lastLookupResolutionMs}ms)"
            } else {
              ""
            },
          ),
          style = MonoCodeStyle.copy(fontSize = 10.sp),
          color = CyanInfo,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
fun FloatingScanResultCard(
  modifier: Modifier = Modifier,
  scanRecord: ScanRecord?,
  lookupState: ProductLookupState?,
  isHoldLocked: Boolean,
  onCopy: (ScanRecord) -> Unit,
  onShare: (ScanRecord) -> Unit,
  onEditProduct: (ScanRecord) -> Unit,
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
      val activeLookup = lookupState?.takeIf { it.barcode == scanRecord.code }
      val product = activeLookup?.product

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
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Surface(
                color = EmeraldDim,
                shape = RoundedCornerShape(6.dp),
              ) {
                Text(
                  text = scanRecord.format,
                  style = MonoCodeStyle.copy(fontSize = 11.sp),
                  color = EmeraldLaser,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
              }

              if (activeLookup?.gs1Origin != null) {
                Surface(
                  color = SlateCard,
                  shape = RoundedCornerShape(6.dp),
                  border = BorderStroke(1.dp, SlateBorder),
                ) {
                  Text(
                    text = "${activeLookup.gs1Origin.flagEmoji} ${activeLookup.gs1Origin.countryName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                  )
                }
              }

              if (scanRecord.decodeLatencyMs > 0L) {
                Text(
                  text = "${scanRecord.decodeLatencyMs}ms",
                  style = MonoCodeStyle.copy(fontSize = 11.sp),
                  color = TextSecondary,
                )
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(
                onClick = { onCopy(scanRecord) },
                modifier = Modifier.size(30.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ContentCopy,
                  contentDescription = "Copy Code",
                  tint = TextPrimary,
                  modifier = Modifier.size(17.dp),
                )
              }
              IconButton(
                onClick = { onShare(scanRecord) },
                modifier = Modifier.size(30.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Share,
                  contentDescription = "Share Code",
                  tint = TextPrimary,
                  modifier = Modifier.size(17.dp),
                )
              }
              IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(30.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Dismiss",
                  tint = TextSecondary,
                  modifier = Modifier.size(17.dp),
                )
              }
            }
          }

          Text(
            text = scanRecord.code,
            style = MonoCodeStyle.copy(fontSize = 17.sp),
            color = TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          if (activeLookup?.isLoading == true) {
            LinearProgressIndicator(
              modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp)),
              color = EmeraldLaser,
              trackColor = SlateCard,
            )
          } else if (product != null) {
            Surface(
              color = SlateCard.copy(alpha = 0.9f),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, SlateBorder),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val meta = listOfNotNull(
                    product.brand.takeIf { it.isNotBlank() },
                    product.quantity.takeIf { it.isNotBlank() },
                    product.category.takeIf { it.isNotBlank() },
                  ).joinToString(" · ")
                  if (meta.isNotBlank()) {
                    Text(
                      text = meta,
                      style = MaterialTheme.typography.labelSmall,
                      color = TextSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    if (product.customNoteOrPrice.isNotBlank()) {
                      Text(
                        text = product.customNoteOrPrice,
                        style = MonoCodeStyle.copy(fontSize = 11.sp),
                        color = EmeraldLaser,
                      )
                    }
                    Text(
                      text = "${product.source} · ${activeLookup.resolutionTimeMs}ms",
                      style = MonoCodeStyle.copy(fontSize = 10.sp),
                      color = TextMuted,
                    )
                  }
                }
                IconButton(
                  onClick = { onEditProduct(scanRecord) },
                  modifier = Modifier.size(30.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit Product",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
          } else {
            OutlinedButton(
              onClick = { onEditProduct(scanRecord) },
              modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
              shape = RoundedCornerShape(10.dp),
              border = BorderStroke(1.dp, SlateBorder),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                tint = EmeraldLaser,
                modifier = Modifier.size(15.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Add Product Name",
                style = MaterialTheme.typography.labelMedium,
                color = EmeraldLaser,
              )
            }
          }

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
fun IdleStandbyOverlay(
  onResume: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xDC0A0C10))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onResume,
      )
      .padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = CharcoalSurface,
      shape = RoundedCornerShape(22.dp),
      border = BorderStroke(1.dp, SlateBorder),
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          color = EmeraldDim,
          shape = CircleShape,
        ) {
          Icon(
            imageVector = Icons.Rounded.PowerSettingsNew,
            contentDescription = null,
            tint = EmeraldLaser,
            modifier = Modifier
              .padding(14.dp)
              .size(28.dp),
          )
        }
        Text(
          text = "Scanner Paused",
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "Tap anywhere to resume",
          style = MaterialTheme.typography.bodyMedium,
          color = EmeraldLaser,
          fontWeight = FontWeight.SemiBold,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "LED torch & camera analysis paused automatically to conserve battery.",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          textAlign = TextAlign.Center,
        )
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
  onCycleContrastMode: () -> Unit,
  onEvStepsChanged: (Int) -> Unit,
  onSetEvAutoMode: () -> Unit,
  onCycleFormatMode: () -> Unit,
  onToggleCaptureMode: () -> Unit,
  onToggleBeep: () -> Unit,
  onToggleVibrate: () -> Unit,
) {
  var evPanelExpanded by remember { mutableStateOf(false) }

  val maxSliderZoom = capabilities.maxZoomRatio.coerceIn(capabilities.minZoomRatio, 6.0f)
  val zoomPresets = remember(capabilities.minZoomRatio, capabilities.maxZoomRatio, preferences.developerModeEnabled) {
    val raw = if (preferences.developerModeEnabled) {
      listOf(1.0f, 1.5f, 2.0f, 3.0f)
    } else {
      listOf(1.0f, 1.5f, 2.5f)
    }
    raw.filter {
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
      // Expandable Manual EV drawer (Developer Mode only)
      AnimatedVisibility(visible = preferences.developerModeEnabled && evPanelExpanded && capabilities.evSupported) {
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
              text = String.format(Locale.US, "EV: %+.1f (%s)", evValue, preferences.evMode.name),
              style = MonoCodeStyle.copy(fontSize = 12.sp),
              color = if (activeEvSteps < 0) CyanInfo else TextPrimary,
            )
            FilterChip(
              selected = preferences.evMode == EvMode.AUTO,
              onClick = onSetEvAutoMode,
              label = { Text("Auto Anti-Glare", style = MaterialTheme.typography.labelSmall) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = EmeraldDim,
                selectedLabelColor = EmeraldLaser,
                containerColor = CharcoalSurface,
                labelColor = TextSecondary,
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

      // Zoom Controls: compact presets for standard users, full slider + presets for Developer Mode
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }

        if (preferences.developerModeEnabled) {
          Spacer(modifier = Modifier.width(8.dp))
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
        } else {
          Text(
            text = String.format(Locale.US, "%.1fx", currentZoomRatio),
            style = MonoCodeStyle.copy(fontSize = 12.sp),
            color = TextSecondary,
          )
        }
      }

      if (!preferences.developerModeEnabled) {
        // Minimal, intuitive 4-action dock for everyday operators
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DeckToggleTile(
            modifier = Modifier.weight(1f),
            icon = when (preferences.flashMode) {
              FlashMode.AUTO -> Icons.Rounded.FlashAuto
              FlashMode.ON -> Icons.Rounded.FlashOn
              FlashMode.OFF -> Icons.Rounded.FlashOff
            },
            label = when (preferences.flashMode) {
              FlashMode.AUTO -> "LIGHT AUTO"
              FlashMode.ON -> "LIGHT ON"
              FlashMode.OFF -> "LIGHT OFF"
            },
            active = isTorchActive || preferences.flashMode == FlashMode.ON,
            activeColor = AmberPulse,
            activeContainer = AmberDim,
            enabled = capabilities.hasFlashUnit,
            onClick = onCycleFlash,
          )

          DeckToggleTile(
            modifier = Modifier.weight(1f),
            icon = if (preferences.scanCaptureMode == ScanCaptureMode.SINGLE_HOLD) {
              Icons.Rounded.PauseCircle
            } else {
              Icons.Rounded.CropFree
            },
            label = if (preferences.scanCaptureMode == ScanCaptureMode.SINGLE_HOLD) "HOLD" else "CONTINUOUS",
            active = preferences.scanCaptureMode == ScanCaptureMode.SINGLE_HOLD,
            activeColor = AmberPulse,
            activeContainer = AmberDim,
            onClick = onToggleCaptureMode,
          )

          DeckToggleTile(
            modifier = Modifier.weight(1f),
            icon = if (preferences.beepEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
            label = "BEEP",
            active = preferences.beepEnabled,
            activeColor = EmeraldLaser,
            activeContainer = EmeraldDim,
            onClick = onToggleBeep,
          )

          DeckToggleTile(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Vibration,
            label = "VIBRATE",
            active = preferences.vibrateEnabled,
            activeColor = EmeraldLaser,
            activeContainer = EmeraldDim,
            onClick = onToggleVibrate,
          )
        }
      } else {
        // Full Developer Control Deck
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DeckToggleTile(
            modifier = Modifier.width(66.dp),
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
            modifier = Modifier.width(66.dp),
            icon = Icons.Rounded.Contrast,
            label = "C:${preferences.contrastMode.shortLabel}",
            active = preferences.contrastMode != ContrastMode.OFF,
            activeColor = EmeraldLaser,
            activeContainer = EmeraldDim,
            onClick = onCycleContrastMode,
          )

          DeckToggleTile(
            modifier = Modifier.width(66.dp),
            icon = Icons.Rounded.Exposure,
            label = if (preferences.evMode == EvMode.AUTO) "EV:AUTO" else "EV:$activeEvSteps",
            active = evPanelExpanded || activeEvSteps != 0,
            activeColor = CyanInfo,
            activeContainer = Color(0xFF0E2C3E),
            enabled = capabilities.evSupported,
            onClick = { evPanelExpanded = !evPanelExpanded },
          )

          DeckToggleTile(
            modifier = Modifier.width(66.dp),
            icon = when (preferences.barcodeFormatMode) {
              BarcodeFormatMode.AUTO_1D_PRIORITY -> Icons.Rounded.AutoAwesome
              BarcodeFormatMode.ONE_D_FAST -> Icons.Rounded.ViewWeek
              BarcodeFormatMode.ONE_D_AND_2D -> Icons.Rounded.QrCodeScanner
            },
            label = preferences.barcodeFormatMode.shortLabel,
            active = preferences.barcodeFormatMode != BarcodeFormatMode.ONE_D_AND_2D,
            activeColor = EmeraldLaser,
            activeContainer = EmeraldDim,
            onClick = onCycleFormatMode,
          )

          DeckToggleTile(
            modifier = Modifier.width(66.dp),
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
            modifier = Modifier.width(66.dp),
            icon = if (preferences.beepEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
            label = "BEEP",
            active = preferences.beepEnabled,
            activeColor = EmeraldLaser,
            activeContainer = EmeraldDim,
            onClick = onToggleBeep,
          )

          DeckToggleTile(
            modifier = Modifier.width(66.dp),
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
}

@Composable
private fun HudRoundIconButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    color = Color(0xCC12161D),
    shape = CircleShape,
    border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.8f)),
  ) {
    Box(modifier = Modifier.padding(10.dp)) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = TextPrimary,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun DeckToggleTile(
  modifier: Modifier = Modifier,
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
    modifier = modifier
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
