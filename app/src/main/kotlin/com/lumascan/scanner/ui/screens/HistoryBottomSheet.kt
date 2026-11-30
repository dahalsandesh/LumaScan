package com.lumascan.scanner.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumascan.scanner.engine.Gs1CountryDecoder
import com.lumascan.scanner.model.AggregatedScanItem
import com.lumascan.scanner.model.ProductInfo
import com.lumascan.scanner.model.ScanRecord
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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryBottomSheet(
  records: List<ScanRecord>,
  aggregatedItems: List<AggregatedScanItem>,
  cachedProducts: Map<String, ProductInfo>,
  onDismiss: () -> Unit,
  onCopyCode: (String) -> Unit,
  onShareCode: (String, String) -> Unit,
  onExportCsv: (grouped: Boolean) -> Unit,
  onExportJson: (grouped: Boolean) -> Unit,
  onDeleteRecord: (String) -> Unit,
  onDeleteGroup: (String, String) -> Unit,
  onIncrementGroup: (String, String) -> Unit,
  onDecrementGroup: (String, String) -> Unit,
  onClearAll: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var batchCountMode by remember { mutableStateOf(true) }
  var searchQuery by remember { mutableStateOf("") }
  var confirmClearOpen by remember { mutableStateOf(false) }

  val timeFormatter = remember {
    DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
  }

  val filteredRecords = remember(records, searchQuery, cachedProducts) {
    if (searchQuery.isBlank()) records
    else records.filter { rec ->
      val product = cachedProducts[rec.code]
      rec.code.contains(searchQuery, ignoreCase = true) ||
        rec.format.contains(searchQuery, ignoreCase = true) ||
        (product?.name?.contains(searchQuery, ignoreCase = true) == true)
    }
  }

  val filteredGroups = remember(aggregatedItems, searchQuery, cachedProducts) {
    if (searchQuery.isBlank()) aggregatedItems
    else aggregatedItems.filter { item ->
      val product = cachedProducts[item.code]
      item.code.contains(searchQuery, ignoreCase = true) ||
        item.format.contains(searchQuery, ignoreCase = true) ||
        (product?.name?.contains(searchQuery, ignoreCase = true) == true)
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = CharcoalSurface,
    contentColor = TextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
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
            text = "Scan History & Batch Count",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
          )
          Text(
            text = "${records.size} total items · ${aggregatedItems.size} unique SKUs",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(
            onClick = { onExportCsv(batchCountMode) },
            enabled = records.isNotEmpty(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SlateBorder),
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Download,
              contentDescription = null,
              modifier = Modifier.size(15.dp),
              tint = if (records.isNotEmpty()) EmeraldLaser else TextMuted,
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "CSV",
              style = MaterialTheme.typography.labelMedium,
              color = if (records.isNotEmpty()) EmeraldLaser else TextMuted,
            )
          }

          OutlinedButton(
            onClick = { onExportJson(batchCountMode) },
            enabled = records.isNotEmpty(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SlateBorder),
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Code,
              contentDescription = null,
              modifier = Modifier.size(15.dp),
              tint = if (records.isNotEmpty()) CyanInfo else TextMuted,
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
              text = "JSON",
              style = MaterialTheme.typography.labelMedium,
              color = if (records.isNotEmpty()) CyanInfo else TextMuted,
            )
          }

          OutlinedButton(
            onClick = { confirmClearOpen = true },
            enabled = records.isNotEmpty(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SlateBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonAlert),
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = "Clear All",
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = batchCountMode,
          onClick = { batchCountMode = true },
          label = { Text("Batch / Inventory Count") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = EmeraldDim,
            selectedLabelColor = EmeraldLaser,
            containerColor = SlateCard,
            labelColor = TextSecondary,
          ),
        )
        FilterChip(
          selected = !batchCountMode,
          onClick = { batchCountMode = false },
          label = { Text("Timeline") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = EmeraldDim,
            selectedLabelColor = EmeraldLaser,
            containerColor = SlateCard,
            labelColor = TextSecondary,
          ),
        )
      }

      if (records.size > 2) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          placeholder = { Text("Filter code, format, or product name...", color = TextMuted) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Search,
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
          ),
        )
      }

      if (records.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(160.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "No barcodes scanned yet.\nPoint the reticle at any 1D barcode or 2D QR code.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (batchCountMode) {
            items(filteredGroups, key = { it.key }) { item ->
              AggregatedHistoryCard(
                item = item,
                product = cachedProducts[item.code],
                formattedTime = timeFormatter.format(Instant.ofEpochMilli(item.latestTimestampMs)),
                onCopy = { onCopyCode(item.code) },
                onShare = { onShareCode(item.code, item.format) },
                onIncrement = { onIncrementGroup(item.code, item.format) },
                onDecrement = { onDecrementGroup(item.code, item.format) },
                onDelete = { onDeleteGroup(item.code, item.format) },
              )
            }
          } else {
            items(filteredRecords, key = { it.id }) { record ->
              TimelineHistoryCard(
                record = record,
                product = cachedProducts[record.code],
                formattedTime = timeFormatter.format(Instant.ofEpochMilli(record.timestampMs)),
                onCopy = { onCopyCode(record.code) },
                onShare = { onShareCode(record.code, record.format) },
                onDelete = { onDeleteRecord(record.id) },
              )
            }
          }
        }
      }
    }
  }

  if (confirmClearOpen) {
    AlertDialog(
      onDismissRequest = { confirmClearOpen = false },
      containerColor = SlateCard,
      title = { Text("Clear Scan History?", color = TextPrimary) },
      text = {
        Text(
          text = "This removes all ${records.size} locally stored scans (cached product names stay saved).",
          color = TextSecondary,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            confirmClearOpen = false
            onClearAll()
          },
        ) {
          Text("Clear All", color = CrimsonAlert, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmClearOpen = false }) {
          Text("Cancel", color = TextSecondary)
        }
      },
    )
  }
}

@Composable
private fun AggregatedHistoryCard(
  item: AggregatedScanItem,
  product: ProductInfo?,
  formattedTime: String,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
  onDelete: () -> Unit,
) {
  val origin = remember(item.code, item.format) { Gs1CountryDecoder.decode(item.code, item.format) }

  Surface(
    color = SlateCard,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, SlateBorder),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FormatBadge(item.format)
          if (origin != null) {
            Text(
              text = origin.flagEmoji,
              style = MaterialTheme.typography.labelMedium,
            )
          }
          Text(
            text = formattedTime,
            style = MonoCodeStyle.copy(fontSize = 11.sp),
            color = TextMuted,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          IconButton(onClick = onDecrement, modifier = Modifier.size(28.dp)) {
            Icon(
              imageVector = Icons.Rounded.Remove,
              contentDescription = "Decrease quantity",
              tint = TextSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
          Surface(
            color = EmeraldDim,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = "×${item.quantity}",
              style = MonoCodeStyle.copy(fontSize = 12.sp),
              color = EmeraldLaser,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
          IconButton(onClick = onIncrement, modifier = Modifier.size(28.dp)) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = "Increase quantity",
              tint = EmeraldLaser,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }

      if (product != null && product.name.isNotBlank()) {
        Text(
          text = product.name,
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val sub = listOfNotNull(
          product.brand.takeIf { it.isNotBlank() },
          product.quantity.takeIf { it.isNotBlank() },
          product.customNoteOrPrice.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (sub.isNotBlank()) {
          Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall,
            color = CyanInfo,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = item.code,
          style = MonoCodeStyle.copy(fontSize = 14.sp),
          color = if (product != null) TextSecondary else TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Row {
          IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = "Copy",
              tint = TextSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
          IconButton(onClick = onShare, modifier = Modifier.size(30.dp)) {
            Icon(
              imageVector = Icons.Rounded.Share,
              contentDescription = "Share",
              tint = TextSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
          IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = "Delete",
              tint = CrimsonAlert.copy(alpha = 0.85f),
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TimelineHistoryCard(
  record: ScanRecord,
  product: ProductInfo?,
  formattedTime: String,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    color = SlateCard,
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, SlateBorder),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FormatBadge(record.format)
          Text(
            text = formattedTime,
            style = MonoCodeStyle.copy(fontSize = 11.sp),
            color = TextMuted,
          )
          if (record.decodeLatencyMs > 0L) {
            Text(
              text = "${record.decodeLatencyMs} ms",
              style = MonoCodeStyle.copy(fontSize = 11.sp),
              color = TextSecondary,
            )
          }
        }
        Row {
          IconButton(onClick = onCopy, modifier = Modifier.size(30.dp)) {
            Icon(
              imageVector = Icons.Rounded.ContentCopy,
              contentDescription = "Copy",
              tint = TextSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
          IconButton(onClick = onShare, modifier = Modifier.size(30.dp)) {
            Icon(
              imageVector = Icons.Rounded.Share,
              contentDescription = "Share",
              tint = TextSecondary,
              modifier = Modifier.size(16.dp),
            )
          }
          IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = "Delete",
              tint = CrimsonAlert.copy(alpha = 0.85f),
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }

      if (product != null && product.name.isNotBlank()) {
        Text(
          text = product.name,
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Text(
        text = record.code,
        style = MonoCodeStyle.copy(fontSize = 14.sp),
        color = if (product != null) TextSecondary else TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun FormatBadge(format: String) {
  Surface(
    color = EmeraldDim,
    shape = RoundedCornerShape(6.dp),
  ) {
    Text(
      text = format,
      style = MonoCodeStyle.copy(fontSize = 10.sp),
      color = EmeraldLaser,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
    )
  }
}
