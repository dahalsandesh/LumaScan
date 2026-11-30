package com.lumascan.scanner.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lumascan.scanner.R
import com.lumascan.scanner.ui.theme.CharcoalSurface
import com.lumascan.scanner.ui.theme.EmeraldDim
import com.lumascan.scanner.ui.theme.EmeraldLaser
import com.lumascan.scanner.ui.theme.ObsidianBg
import com.lumascan.scanner.ui.theme.SlateBorder
import com.lumascan.scanner.ui.theme.SlateCard
import com.lumascan.scanner.ui.theme.TextPrimary
import com.lumascan.scanner.ui.theme.TextSecondary

@Composable
fun CameraPermissionScreen(
  permanentlyDenied: Boolean,
  onRequestPermission: () -> Unit,
  onOpenAppSettings: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(ObsidianBg)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(24.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.ic_lumascan_logo),
        contentDescription = "LumaScan Logo",
        modifier = Modifier.size(96.dp),
      )

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "LumaScan Optical Engine",
          style = MaterialTheme.typography.headlineMedium,
          color = TextPrimary,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "Camera access is required to decode 1D retail barcodes and 2D QR codes locally on-device with zero cloud latency.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          textAlign = TextAlign.Center,
        )
      }

      Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CharcoalSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SlateBorder),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          FeatureRow(title = "100% Offline ML Kit", detail = "Zero Play Services download or internet needed")
          FeatureRow(title = "Y-Plane Hi-Contrast", detail = "Direct luminance ROI crop for glossy 1D wraps")
          FeatureRow(title = "Smart Auto-Flash + 1.5x Zoom", detail = "Hysteresis torch with anti-glare -EV control")
        }
      }

      Spacer(modifier = Modifier.height(4.dp))

      if (permanentlyDenied) {
        Text(
          text = "Camera permission was denied. Enable Camera access in Android App Settings to start scanning.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
          textAlign = TextAlign.Center,
        )
        Button(
          onClick = onOpenAppSettings,
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = EmeraldLaser,
            contentColor = ObsidianBg,
          ),
        ) {
          Icon(imageVector = Icons.Rounded.Settings, contentDescription = null)
          Spacer(modifier = Modifier.size(8.dp))
          Text("Open App Settings", fontWeight = FontWeight.Bold)
        }
        OutlinedButton(
          onClick = onRequestPermission,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, SlateBorder),
        ) {
          Text("Try Permission Prompt Again", color = TextSecondary)
        }
      } else {
        Button(
          onClick = onRequestPermission,
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = EmeraldLaser,
            contentColor = ObsidianBg,
          ),
        ) {
          Icon(imageVector = Icons.Rounded.CameraAlt, contentDescription = null)
          Spacer(modifier = Modifier.size(8.dp))
          Text("Enable Camera Scanner", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@Composable
private fun FeatureRow(title: String, detail: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      color = EmeraldDim,
      shape = RoundedCornerShape(8.dp),
    ) {
      Box(
        modifier = Modifier
          .size(width = 8.dp, height = 28.dp)
          .background(EmeraldLaser),
      )
    }
    Column {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
      )
      Text(
        text = detail,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    }
  }
}
