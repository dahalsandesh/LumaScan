package com.lumascan.scanner.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumascan.scanner.model.MappedItem
import com.lumascan.scanner.ui.theme.CharcoalSurface
import com.lumascan.scanner.ui.theme.CrimsonAlert
import com.lumascan.scanner.ui.theme.EmeraldDim
import com.lumascan.scanner.ui.theme.EmeraldLaser
import com.lumascan.scanner.ui.theme.MonoCodeStyle
import com.lumascan.scanner.ui.theme.ObsidianBg
import com.lumascan.scanner.ui.theme.SlateBorder
import com.lumascan.scanner.ui.theme.SlateCard
import com.lumascan.scanner.ui.theme.TextMuted
import com.lumascan.scanner.ui.theme.TextPrimary
import com.lumascan.scanner.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemMappingBottomSheet(
  barcode: String,
  format: String,
  existingMapping: MappedItem?,
  onDismiss: () -> Unit,
  onSave: (name: String, categoryOrSku: String, unitOrPrice: String, notes: String) -> Unit,
  onDelete: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var name by remember(barcode, existingMapping) { mutableStateOf(existingMapping?.name.orEmpty()) }
  var categoryOrSku by remember(barcode, existingMapping) { mutableStateOf(existingMapping?.categoryOrSku.orEmpty()) }
  var unitOrPrice by remember(barcode, existingMapping) { mutableStateOf(existingMapping?.unitOrPrice.orEmpty()) }
  var notes by remember(barcode, existingMapping) { mutableStateOf(existingMapping?.notes.orEmpty()) }

  val fieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EmeraldLaser,
    unfocusedBorderColor = SlateBorder,
    focusedContainerColor = ObsidianBg,
    unfocusedContainerColor = ObsidianBg,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = EmeraldLaser,
    unfocusedLabelColor = TextSecondary,
  )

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
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (existingMapping == null) "Label / Map Barcode" else "Edit Item Details",
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
        )
        Surface(
          color = EmeraldDim,
          shape = RoundedCornerShape(8.dp),
        ) {
          Text(
            text = format,
            style = MonoCodeStyle.copy(fontSize = 11.sp),
            color = EmeraldLaser,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      Surface(
        color = SlateCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, SlateBorder),
      ) {
        Text(
          text = barcode,
          style = MonoCodeStyle.copy(fontSize = 15.sp),
          color = TextPrimary,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }

      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Item Name") },
        placeholder = { Text("e.g. Organic Green Tea 250g", color = TextMuted) },
        shape = RoundedCornerShape(12.dp),
        colors = fieldColors,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = categoryOrSku,
          onValueChange = { categoryOrSku = it },
          modifier = Modifier.weight(1f),
          singleLine = true,
          label = { Text("SKU / Category") },
          placeholder = { Text("e.g. BEV-04", color = TextMuted) },
          shape = RoundedCornerShape(12.dp),
          colors = fieldColors,
        )
        OutlinedTextField(
          value = unitOrPrice,
          onValueChange = { unitOrPrice = it },
          modifier = Modifier.weight(1f),
          singleLine = true,
          label = { Text("Unit / Price") },
          placeholder = { Text("e.g. Rs. 220", color = TextMuted) },
          shape = RoundedCornerShape(12.dp),
          colors = fieldColors,
        )
      }

      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = false,
        maxLines = 3,
        label = { Text("Shelf / Supplier Notes") },
        placeholder = { Text("Optional rack location or note...", color = TextMuted) },
        shape = RoundedCornerShape(12.dp),
        colors = fieldColors,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (existingMapping != null) {
          TextButton(onClick = {
            onDelete()
            onDismiss()
          }) {
            Text("Clear", color = CrimsonAlert)
          }
        }
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, SlateBorder),
        ) {
          Text("Cancel", color = TextSecondary)
        }
        Button(
          onClick = {
            onSave(name, categoryOrSku, unitOrPrice, notes)
            onDismiss()
          },
          modifier = Modifier.weight(1.3f),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = EmeraldLaser,
            contentColor = ObsidianBg,
          ),
        ) {
          Text("Save Mapping", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}
