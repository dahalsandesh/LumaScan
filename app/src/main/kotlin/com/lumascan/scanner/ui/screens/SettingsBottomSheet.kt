package com.lumascan.scanner.ui.screens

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import com.lumascan.scanner.model.CameraCapabilities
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
  onDismiss: () -> Unit,
  onDefaultZoomSelected: (Float) -> Unit,
  onCooldownChanged: (Long) -> Unit,
  onToggleMonoPreview: (Boolean) -> Unit,
  onToggleAntiGlareAutoEv: () -> Unit,
  onWebhookConfigChanged: (Boolean, String) -> Unit,
  onTestWebhook: (String) -> Unit,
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
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Brand Header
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
            text = "v${BuildConfig.VERSION_NAME} · Offline ML Kit + Y-Plane Pipeline",
            style = MonoCodeStyle.copy(fontSize = 11.sp),
            color = EmeraldLaser,
          )
        }
      }

      // Optics & Pipeline Settings
      SectionCard(title = "Optics & Decoding Pipeline") {
        Text(
          text = "Default Launch Zoom (Minimum Focus Distance Aid)",
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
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

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Duplicate Scan Cooldown",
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
          onValueChange = { onCooldownChanged(((it / 100f).toInt() * 100L).coerceIn(400L, 3000L)) },
          valueRange = 400f..3000f,
          steps = 25,
          colors = SliderDefaults.colors(
            thumbColor = EmeraldLaser,
            activeTrackColor = EmeraldLaser,
            inactiveTrackColor = SlateBorder,
          ),
        )

        HorizontalDivider(color = SlateBorder)

        SwitchSettingRow(
          title = "Monochrome Preview in Hi-Con Mode",
          subtitle = "Apply live high-contrast grayscale filter to camera preview",
          checked = preferences.monochromePreviewInHighContrast,
          onCheckedChange = onToggleMonoPreview,
        )

        HorizontalDivider(color = SlateBorder)

        SwitchSettingRow(
          title = "Anti-Glare Negative EV with Torch",
          subtitle = if (capabilities.evSupported) {
            "Automatically drops EV (${preferences.torchEvSteps} steps) when LED flash lights up"
          } else {
            "Exposure compensation not supported by this camera sensor"
          },
          checked = preferences.antiGlareAutoEv,
          enabled = capabilities.evSupported,
          onCheckedChange = { onToggleAntiGlareAutoEv() },
        )
      }

      // Optional Prototype Webhook / WebSocket Bridge
      SectionCard(title = "Desktop Billing Push (Optional Prototype)") {
        SwitchSettingRow(
          title = "Forward Scans in Real Time",
          subtitle = "Disabled by default. Supports local HTTP POST or WebSocket.",
          checked = preferences.webhookEnabled,
          onCheckedChange = { enabled ->
            onWebhookConfigChanged(enabled, urlDraft)
          },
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
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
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
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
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

        Surface(
          color = ObsidianBg,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, SlateBorder),
        ) {
          Text(
            text = """JSON: {"code":"4902430840200","format":"EAN-13","timestamp":1732980000,"latencyMs":12}""",
            style = MonoCodeStyle.copy(fontSize = 10.sp),
            color = TextSecondary,
            modifier = Modifier.padding(10.dp),
          )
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
