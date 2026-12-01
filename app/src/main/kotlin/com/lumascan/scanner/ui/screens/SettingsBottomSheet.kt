package com.lumascan.scanner.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumascan.scanner.BuildConfig
import com.lumascan.scanner.R
import com.lumascan.scanner.model.BarcodeFormatMode
import com.lumascan.scanner.model.CameraCapabilities
import com.lumascan.scanner.model.CameraPowerProfile
import com.lumascan.scanner.model.ContrastMode
import com.lumascan.scanner.model.DuplicateGateMode
import com.lumascan.scanner.model.EvMode
import com.lumascan.scanner.model.ScanCaptureMode
import com.lumascan.scanner.model.ScannerPreferences
import com.lumascan.scanner.model.WebhookDeliveryState
import com.lumascan.scanner.model.WebhookStatus
import com.lumascan.scanner.ui.theme.AmberPulse
import com.lumascan.scanner.ui.theme.CharcoalSurface
import com.lumascan.scanner.ui.theme.CrimsonAlert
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
  preferences: ScannerPreferences,
  capabilities: CameraCapabilities,
  webhookState: WebhookDeliveryState,
  mappedItemsCount: Int,
  onDismiss: () -> Unit,
  onBeepChanged: () -> Unit,
  onVibrateChanged: () -> Unit,
  onScanCaptureModeChanged: (ScanCaptureMode) -> Unit,
  onOnlyMappedItemsChanged: (Boolean) -> Unit,
  onVolumeTriggerChanged: (Boolean) -> Unit,
  onIdleTimeoutSelected: (Int) -> Unit,
  onAlwaysOnModeChanged: (Boolean) -> Unit,
  onWebhookConfigChanged: (Boolean, String) -> Unit,
  onTestWebhook: (String) -> Unit,
  onScanPairingQr: () -> Unit,
  onDeveloperModeChanged: (Boolean) -> Unit,
  onCameraPowerProfileSelected: (CameraPowerProfile) -> Unit,
  onAutoZoomEnabledChanged: (Boolean) -> Unit,
  onDefaultZoomSelected: (Float) -> Unit,
  onContrastModeSelected: (ContrastMode) -> Unit,
  onToggleMonoPreview: (Boolean) -> Unit,
  onEvModeSelected: (EvMode) -> Unit,
  onBarcodeFormatModeSelected: (BarcodeFormatMode) -> Unit,
  onAllowUnchecked1DFormatsChanged: (Boolean) -> Unit,
  onDuplicateGateModeSelected: (DuplicateGateMode) -> Unit,
  onCooldownChanged: (Long) -> Unit,
  onScannerFlashSensationChanged: (Boolean) -> Unit,
  onTelemetryOverlayChanged: (Boolean) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var urlDraft by remember(preferences.webhookUrl) { mutableStateOf(preferences.webhookUrl) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = CharcoalSurface,
    contentColor = TextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Image(
          painter = painterResource(id = R.drawable.ic_lumascan_logo),
          contentDescription = "LumaScan Logo",
          modifier = Modifier.size(48.dp),
        )
        Column {
          Text(
            text = "LumaScan Settings",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
          )
          Text(
            text = "v${BuildConfig.VERSION_NAME} · Auto-Adaptive Optical Engine",
            style = MonoCodeStyle.copy(fontSize = 11.sp),
            color = EmeraldLaser,
          )
        }
      }

      // Clean Standard User Settings
      SectionCard(title = "General Scanning") {
        Text(
          text = "Capture Behavior",
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ScanCaptureMode.entries.forEach { mode ->
            FilterChip(
              selected = preferences.scanCaptureMode == mode,
              onClick = { onScanCaptureModeChanged(mode) },
              label = { Text(mode.label) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = EmeraldDim,
                selectedLabelColor = EmeraldLaser,
                containerColor = CharcoalSurface,
                labelColor = TextSecondary,
              ),
            )
          }
        }

        HorizontalDivider(color = SlateBorder)

        SwitchSettingRow(
          title = "Catalog Mode (Mapped Items Only)",
          subtitle = "Ignore unmapped or half-cropped stray codes · $mappedItemsCount item(s) saved",
          checked = preferences.onlyMappedItems,
          onCheckedChange = onOnlyMappedItemsChanged,
        )

        HorizontalDivider(color = SlateBorder)

        SwitchSettingRow(
          title = "Beep Sound on Scan",
          subtitle = "Instant hardware-style audio confirmation",
          checked = preferences.beepEnabled,
          onCheckedChange = { onBeepChanged() },
        )

        HorizontalDivider(color = SlateBorder)

        SwitchSettingRow(
          title = "Haptic Vibration on Scan",
          subtitle = "Short tactile pulse on barcode detection",
          checked = preferences.vibrateEnabled,
          onCheckedChange = { onVibrateChanged() },
        )

        HorizontalDivider(color = SlateBorder)

        SwitchSettingRow(
          title = "Volume-Button Trigger",
          subtitle = "Use Volume Up/Down to scan or resume in Hold mode",
          checked = preferences.volumeButtonTrigger,
          onCheckedChange = onVolumeTriggerChanged,
        )
      }

      SectionCard(title = "Power & Standby") {
        SwitchSettingRow(
          title = "Always-On Counter Mode",
          subtitle = "Keep scanner awake continuously (for plugged-in counters)",
          checked = preferences.alwaysOnMode,
          onCheckedChange = onAlwaysOnModeChanged,
        )

        if (!preferences.alwaysOnMode) {
          Text(
            text = "Pause Camera After Inactivity",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(30, 45, 60, 120).forEach { secs ->
              FilterChip(
                selected = preferences.idleTimeoutSeconds == secs,
                onClick = { onIdleTimeoutSelected(secs) },
                label = { Text("${secs}s", style = MonoCodeStyle.copy(fontSize = 12.sp)) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = EmeraldDim,
                  selectedLabelColor = EmeraldLaser,
                  containerColor = CharcoalSurface,
                  labelColor = TextSecondary,
                ),
              )
            }
          }
        }
      }

      SectionCard(title = "POS & Desktop Integration") {
        SwitchSettingRow(
          title = "Send Scans to Desktop POS",
          subtitle = "Optional local Wi-Fi HTTP or WebSocket bridge",
          checked = preferences.webhookEnabled,
          onCheckedChange = { enabled -> onWebhookConfigChanged(enabled, urlDraft) },
        )

        OutlinedTextField(
          value = urlDraft,
          onValueChange = { next ->
            urlDraft = next
            if (preferences.webhookEnabled) {
              onWebhookConfigChanged(true, next)
            }
          },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          label = { Text("HTTP or WebSocket Endpoint") },
          placeholder = { Text("http://192.168.1.50:8080/scan or ws://...", color = TextMuted) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Link,
              contentDescription = null,
              tint = TextSecondary,
            )
          },
          shape = RoundedCornerShape(12.dp),
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = EmeraldLaser,
            unfocusedBorderColor = SlateBorder,
            focusedContainerColor = ObsidianBg,
            unfocusedContainerColor = ObsidianBg,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedLabelColor = EmeraldLaser,
            unfocusedLabelColor = TextSecondary,
          ),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onScanPairingQr,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, CyanInfo.copy(alpha = 0.7f)),
          ) {
            Icon(
              imageVector = Icons.Rounded.QrCodeScanner,
              contentDescription = null,
              tint = CyanInfo,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Scan Pairing QR", color = CyanInfo, style = MaterialTheme.typography.labelMedium)
          }

          Button(
            onClick = {
              onWebhookConfigChanged(preferences.webhookEnabled, urlDraft)
              onTestWebhook(urlDraft)
            },
            enabled = urlDraft.isNotBlank(),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = EmeraldDim,
              contentColor = EmeraldLaser,
            ),
          ) {
            Text("Test Push", style = MaterialTheme.typography.labelMedium)
          }
        }

        val statusColor = when (webhookState.status) {
          WebhookStatus.SENT, WebhookStatus.CONNECTED -> EmeraldLaser
          WebhookStatus.CONNECTING -> AmberPulse
          WebhookStatus.ERROR -> CrimsonAlert
          WebhookStatus.IDLE -> TextSecondary
        }
        Text(
          text = webhookState.detail,
          style = MonoCodeStyle.copy(fontSize = 11.sp),
          color = statusColor,
        )
      }

      // Developer & Advanced Controls Gate (Hidden from standard users by default)
      SectionCard(title = "Developer & Advanced Settings") {
        SwitchSettingRow(
          title = "Enable Developer Mode",
          subtitle = "Auto-mode already handles contrast, EV, distant zoom, and 1D priority. Turn ON only for manual overrides & diagnostics.",
          checked = preferences.developerModeEnabled,
          onCheckedChange = onDeveloperModeChanged,
        )

        AnimatedVisibility(visible = preferences.developerModeEnabled) {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizontalDivider(color = SlateBorder)

            Text(
              text = "Scanner Power Profile (Frame Rate)",
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              CameraPowerProfile.entries.forEach { profile ->
                FilterChip(
                  selected = preferences.cameraPowerProfile == profile,
                  onClick = { onCameraPowerProfileSelected(profile) },
                  label = { Text(profile.label, style = MaterialTheme.typography.labelSmall) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldDim,
                    selectedLabelColor = EmeraldLaser,
                    containerColor = CharcoalSurface,
                    labelColor = TextSecondary,
                  ),
                )
              }
            }

            HorizontalDivider(color = SlateBorder)

            Text(
              text = "Decoder Priority",
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              BarcodeFormatMode.entries.forEach { mode ->
                FilterChip(
                  selected = preferences.barcodeFormatMode == mode,
                  onClick = { onBarcodeFormatModeSelected(mode) },
                  label = { Text(mode.shortLabel, style = MonoCodeStyle.copy(fontSize = 11.sp)) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldDim,
                    selectedLabelColor = EmeraldLaser,
                    containerColor = CharcoalSurface,
                    labelColor = TextSecondary,
                  ),
                )
              }
            }

            SwitchSettingRow(
              title = "Legacy Unchecked 1D (ITF / Code-39)",
              subtitle = "Keep OFF for retail barcodes (blocks partial half-number slices); ON enables warehouse cartons",
              checked = preferences.allowUnchecked1DFormats,
              onCheckedChange = onAllowUnchecked1DFormatsChanged,
            )

            HorizontalDivider(color = SlateBorder)

            Text(
              text = "Contrast Enhancement Pipeline",
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ContrastMode.entries.forEach { mode ->
                FilterChip(
                  selected = preferences.contrastMode == mode,
                  onClick = { onContrastModeSelected(mode) },
                  label = { Text(mode.shortLabel, style = MonoCodeStyle.copy(fontSize = 11.sp)) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldDim,
                    selectedLabelColor = EmeraldLaser,
                    containerColor = CharcoalSurface,
                    labelColor = TextSecondary,
                  ),
                )
              }
            }

            if (preferences.contrastMode == ContrastMode.FORCE_HIGH) {
              SwitchSettingRow(
                title = "Monochrome Preview Filter",
                subtitle = "Render live high-contrast grayscale onto viewfinder",
                checked = preferences.monochromePreviewInHighContrast,
                onCheckedChange = onToggleMonoPreview,
              )
            }

            HorizontalDivider(color = SlateBorder)

            Text(
              text = "Exposure (EV) Engine",
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              EvMode.entries.forEach { mode ->
                FilterChip(
                  selected = preferences.evMode == mode,
                  onClick = { onEvModeSelected(mode) },
                  enabled = capabilities.evSupported,
                  label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldDim,
                    selectedLabelColor = EmeraldLaser,
                    containerColor = CharcoalSurface,
                    labelColor = TextSecondary,
                  ),
                )
              }
            }

            HorizontalDivider(color = SlateBorder)

            SwitchSettingRow(
              title = "Smart Auto-Zoom (Distant Labels)",
              subtitle = "Automatically zooms in when dense small barcode edges fail to decode",
              checked = preferences.autoZoomEnabled,
              onCheckedChange = onAutoZoomEnabledChanged,
            )

            Text(
              text = "Default Launch Zoom",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(1.0f, 1.2f, 1.5f, 2.0f).forEach { z ->
                val selected = abs(preferences.defaultZoomRatio - z) < 0.05f
                FilterChip(
                  selected = selected,
                  onClick = { onDefaultZoomSelected(z) },
                  label = {
                    Text(
                      text = String.format(Locale.US, "%.1fx", z),
                      style = MonoCodeStyle.copy(fontSize = 12.sp),
                    )
                  },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldDim,
                    selectedLabelColor = EmeraldLaser,
                    containerColor = CharcoalSurface,
                    labelColor = TextSecondary,
                  ),
                )
              }
            }

            HorizontalDivider(color = SlateBorder)

            Text(
              text = "Duplicate Gate (Continuous Mode)",
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              DuplicateGateMode.entries.forEach { gate ->
                FilterChip(
                  selected = preferences.duplicateGateMode == gate,
                  onClick = { onDuplicateGateModeSelected(gate) },
                  label = { Text(gate.label, style = MaterialTheme.typography.labelSmall) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldDim,
                    selectedLabelColor = EmeraldLaser,
                    containerColor = CharcoalSurface,
                    labelColor = TextSecondary,
                  ),
                )
              }
            }

            if (preferences.duplicateGateMode == DuplicateGateMode.TIMED_COOLDOWN) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Reread Cooldown",
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextPrimary,
                )
                Text(
                  text = "${preferences.duplicateCooldownMs} ms",
                  style = MonoCodeStyle.copy(fontSize = 12.sp),
                  color = CyanInfo,
                )
              }
              Slider(
                value = preferences.duplicateCooldownMs.toFloat(),
                onValueChange = { onCooldownChanged(((it / 100f).toInt() * 100L).coerceIn(400L, 4000L)) },
                valueRange = 400f..4000f,
                steps = 35,
                colors = SliderDefaults.colors(
                  thumbColor = EmeraldLaser,
                  activeTrackColor = EmeraldLaser,
                  inactiveTrackColor = SlateBorder,
                ),
              )
            }

            HorizontalDivider(color = SlateBorder)

            SwitchSettingRow(
              title = "Laser-Flash Sensation (Trial)",
              subtitle = "Fires a brief 55ms LED strobe on decode to mimic hardware scanners (uses extra battery)",
              checked = preferences.scannerFlashSensationEnabled,
              enabled = capabilities.hasFlashUnit,
              onCheckedChange = onScannerFlashSensationChanged,
            )

            HorizontalDivider(color = SlateBorder)

            SwitchSettingRow(
              title = "Developer Telemetry Overlay",
              subtitle = "Show analyzed FPS, Y-luma, dynamic range, edge count, EV, zoom & lookup ms",
              checked = preferences.showTelemetryOverlay,
              onCheckedChange = onTelemetryOverlayChanged,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(4.dp))
    }
  }
}

@Composable
private fun SectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    color = SlateCard,
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, SlateBorder),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = title.uppercase(Locale.US),
        style = MaterialTheme.typography.labelSmall,
        color = EmeraldLaser,
        fontWeight = FontWeight.Bold,
      )
      content()
    }
  }
}

@Composable
private fun SwitchSettingRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  enabled: Boolean = true,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      modifier = Modifier
        .weight(1f)
        .padding(end = 12.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        color = if (enabled) TextPrimary else TextMuted,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled,
      colors = SwitchDefaults.colors(
        checkedThumbColor = ObsidianBg,
        checkedTrackColor = EmeraldLaser,
        uncheckedThumbColor = TextSecondary,
        uncheckedTrackColor = CharcoalSurface,
      ),
    )
  }
}
