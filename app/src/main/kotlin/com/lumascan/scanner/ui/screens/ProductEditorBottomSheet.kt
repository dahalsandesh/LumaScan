package com.lumascan.scanner.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.lumascan.scanner.model.Gs1Origin
import com.lumascan.scanner.model.ProductInfo
import com.lumascan.scanner.ui.theme.CharcoalSurface
import com.lumascan.scanner.ui.theme.EmeraldDim
import com.lumascan.scanner.ui.theme.EmeraldLaser
import com.lumascan.scanner.ui.theme.MonoCodeStyle
import com.lumascan.scanner.ui.theme.ObsidianBg
import com.lumascan.scanner.ui.theme.SlateBorder
import com.lumascan.scanner.ui.theme.TextMuted
import com.lumascan.scanner.ui.theme.TextPrimary
import com.lumascan.scanner.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductEditorBottomSheet(
  barcode: String,
  gs1Origin: Gs1Origin?,
  existingProduct: ProductInfo?,
  onDismiss: () -> Unit,
  onSave: (name: String, brand: String, category: String, quantity: String, noteOrPrice: String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var name by remember(barcode, existingProduct) { mutableStateOf(existingProduct?.name.orEmpty()) }
  var brand by remember(barcode, existingProduct) { mutableStateOf(existingProduct?.brand.orEmpty()) }
  var category by remember(barcode, existingProduct) { mutableStateOf(existingProduct?.category.orEmpty()) }
  var quantity by remember(barcode, existingProduct) { mutableStateOf(existingProduct?.quantity.orEmpty()) }
  var noteOrPrice by remember(barcode, existingProduct) {
    mutableStateOf(existingProduct?.customNoteOrPrice.orEmpty())
  }

  val textFieldColors = OutlinedTextFieldDefaults.colors(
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
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = if (existingProduct == null) "Add Offline Product" else "Edit Local Product",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
          )
          Text(
            text = barcode,
            style = MonoCodeStyle.copy(fontSize = 13.sp),
            color = EmeraldLaser,
          )
        }
        if (gs1Origin != null) {
          Surface(
            color = EmeraldDim,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "${gs1Origin.flagEmoji} ${gs1Origin.countryName}",
              style = MaterialTheme.typography.labelSmall,
              color = EmeraldLaser,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Product Name *") },
        placeholder = { Text("e.g., Basmati Rice 1kg", color = TextMuted) },
        shape = RoundedCornerShape(12.dp),
        colors = textFieldColors,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = brand,
          onValueChange = { brand = it },
          modifier = Modifier.weight(1f),
          singleLine = true,
          label = { Text("Brand") },
          placeholder = { Text("Brand", color = TextMuted) },
          shape = RoundedCornerShape(12.dp),
          colors = textFieldColors,
        )
        OutlinedTextField(
          value = quantity,
          onValueChange = { quantity = it },
          modifier = Modifier.weight(1f),
          singleLine = true,
          label = { Text("Pack Size") },
          placeholder = { Text("500g / 1L", color = TextMuted) },
          shape = RoundedCornerShape(12.dp),
          colors = textFieldColors,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = category,
          onValueChange = { category = it },
          modifier = Modifier.weight(1f),
          singleLine = true,
          label = { Text("Category") },
          placeholder = { Text("Grocery / Beverage", color = TextMuted) },
          shape = RoundedCornerShape(12.dp),
          colors = textFieldColors,
        )
        OutlinedTextField(
          value = noteOrPrice,
          onValueChange = { noteOrPrice = it },
          modifier = Modifier.weight(1f),
          singleLine = true,
          label = { Text("Price / Note") },
          placeholder = { Text("Rs. 180 / Aisle 3", color = TextMuted) },
          shape = RoundedCornerShape(12.dp),
          colors = textFieldColors,
        )
      }

      Spacer(modifier = Modifier.height(4.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier
            .weight(1f)
            .height(48.dp),
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, SlateBorder),
        ) {
          Text("Cancel", color = TextSecondary)
        }

        Button(
          onClick = {
            if (name.isNotBlank()) {
              onSave(name, brand, category, quantity, noteOrPrice)
            }
          },
          enabled = name.isNotBlank(),
          modifier = Modifier
            .weight(1.4f)
            .height(48.dp),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = EmeraldLaser,
            contentColor = ObsidianBg,
          ),
        ) {
          Icon(imageVector = Icons.Rounded.Save, contentDescription = null)
          Text(
            text = "  Save Offline",
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }
  }
}
