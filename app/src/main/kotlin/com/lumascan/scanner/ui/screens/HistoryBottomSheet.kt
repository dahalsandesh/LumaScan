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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.lumascan.scanner.model.AggregatedScanItem
import com.lumascan.scanner.model.MappedItem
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
  mappedItems: Map<String, MappedItem>,
  developerModeEnabled: Boolean,
  onDismiss: () -> Unit,
  onCopyCode: (String) -> Unit,
  onShareCode: (String, String) -> Unit,
  onEditMapping: (code: String, format: String) -> Unit,
  onImportCatalogCsv: () -> Unit,
  onDownloadCsv: (grouped: Boolean) -> Unit,
  onDownloadJson: (grouped: Boolean) -> Unit,
  onShareCsv: (grouped: Boolean) -> Unit,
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

  val filteredRecords = remember(records, searchQuery, mappedItems) {
    if (searchQuery.isBlank()) records
    else records.filter { rec ->
      val mapped = mappedItems[rec.code]
      rec.code.contains(searchQuery, ignoreCase = true) ||
        rec.format.contains(searchQuery, ignoreCase = true) ||
        (mapped?.name?.contains(searchQuery, ignoreCase = true) == true) ||
        (mapped?.categoryOrSku?.contains(searchQuery, ignoreCase = true) == true)
    }
  }

  val filteredGroups = remember(aggregatedItems, searchQuery, mappedItems) {
    if (searchQuery.isBlank()) aggregatedItems
    else aggregatedItems.filter { item ->
      val mapped = mappedItems[item.code]
      item.code.contains(searchQuery, ignoreCase = true) ||
        item.format.contains(searchQuery, ignoreCase = true) ||
        (mapped?.name?.contains(searchQuery, ignoreCase = true) == true) ||
        (mapped?.categoryOrSku?.contains(searchQuery, ignoreCase = true) == true)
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
            text = "Scan List & Export",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
          )
          Text(
            text = "${records.size} scans · ${aggregatedItems.size} unique items · ${mappedItems.size} mapped",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(
            onClick = onImportCatalogCsv,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SlateBorder),
            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.UploadFile,
              contentDescription = "Import CSV Catalog",
              tint = CyanInfo,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Import", style = MaterialTheme.typography.labelMedium, color = CyanInfo)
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
            Spacer(modifier = Modifier.width(4.dp))
            Text("Clear", style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      // Primary CSV Download button + JSON/Share actions
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { onDownloadCsv(batchCountMode) },
          enabled = records.isNotEmpty(),
          modifier = Modifier.weight(1.35f),
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = EmeraldLaser,
            contentColor = ObsidianBg,
            disabledContainerColor = SlateCard,
            disabledContentColor = TextMuted,
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(5.dp))
          Text("Download CSV", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }

        OutlinedButton(
          onClick = { onShareCsv(batchCountMode) },
          enabled = records.isNotEmpty(),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, SlateBorder),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = "Share CSV",
            modifier = Modifier.size(15.dp),
            tint = if (records.isNotEmpty()) TextPrimary else TextMuted,
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = "Share",
            style = MaterialTheme.typography.labelMedium,
            color = if (records.isNotEmpty()) TextPrimary else TextMuted,
          )
        }

        if (developerModeEnabled) {
          OutlinedButton(
            onClick = { onDownloadJson(batchCountMode) },
            enabled = records.isNotEmpty(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SlateBorder),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
          ) {
            Text(
              text = "JSON",
              style = MaterialTheme.typography.labelMedium,
              color = if (records.isNotEmpty()) CyanInfo else TextMuted,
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
          label = { Text("Item Counts") },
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
          placeholder = { Text("Filter code or mapped item name...", color = TextMuted) },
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
            .heightIn(max = 400.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (batchCountMode) {
            items(filteredGroups, key = { it.key }) { item ->
              AggregatedHistoryCard(
                item = item,
                mappedItem = mappedItems[item.code],
                formattedTime = timeFormatter.format(Instant.ofEpochMilli(item.latestTimestampMs)),
                onEditMapping = { onEditMapping(item.code, item.format) },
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
                mappedItem = mappedItems[record.code],
                formattedTime = timeFormatter.format(Instant.ofEpochMilli(record.timestampMs)),
                onEditMapping = { onEditMapping(record.code, record.format) },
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
          text = "Removes all ${records.size} scans. Saved barcode-to-item mappings remain stored.",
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
  mappedItem: MappedItem?,
  formattedTime: String,
  onEditMapping: () -> Unit,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  onIncrement: () -> Unit,
  onDecrement: () -> Unit,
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

      if (mappedItem != null && mappedItem.name.isNotBlank()) {
        Text(
          text = mappedItem.name,
          style = MaterialTheme.typography.titleMedium,
          color = EmeraldLaser,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val details = listOfNotNull(
          mappedItem.categoryOrSku.takeIf { it.isNotBlank() },
          mappedItem.unitOrPrice.takeIf { it.isNotBlank() },
          mappedItem.notes.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (details.isNotBlank()) {
          Text(
            text = details,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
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
          color = if (mappedItem != null) TextSecondary else TextPrimary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Row {
          IconButton(onClick = onEditMapping, modifier = Modifier.size(30.dp)) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Map Item",
              tint = EmeraldLaser,
              modifier = Modifier.size(16.dp),
            )
          }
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
  mappedItem: MappedItem?,
  formattedTime: String,
  onEditMapping: () -> Unit,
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
          IconButton(onClick = onEditMapping, modifier = Modifier.size(30.dp)) {
            Icon(
              imageVector = Icons.Rounded.Edit,
              contentDescription = "Map Item",
              tint = EmeraldLaser,
              modifier = Modifier.size(16.dp),
            )
          }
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

      if (mappedItem != null && mappedItem.name.isNotBlank()) {
        Text(
          text = mappedItem.name,
          style = MaterialTheme.typography.titleMedium,
          color = EmeraldLaser,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Text(
        text = record.code,
        style = MonoCodeStyle.copy(fontSize = 14.sp),
        color = if (mappedItem != null) TextSecondary else TextPrimary,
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
