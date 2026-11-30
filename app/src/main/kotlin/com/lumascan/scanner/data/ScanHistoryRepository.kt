package com.lumascan.scanner.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.lumascan.scanner.model.ProductInfo
import com.lumascan.scanner.model.ScanRecord
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ScanHistoryRepository(
  private val context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val historyFile = File(context.filesDir, "scan_history.json")
  private val writeMutex = Mutex()

  private val _records = MutableStateFlow<List<ScanRecord>>(emptyList())
  val records: StateFlow<List<ScanRecord>> = _records.asStateFlow()

  suspend fun load() {
    val loaded = withContext(ioDispatcher) {
      if (!historyFile.exists()) {
        emptyList()
      } else {
        runCatching {
          ScanHistorySerializer.decodeRecords(historyFile.readText())
        }.getOrDefault(emptyList())
      }
    }
    _records.value = loaded
  }

  suspend fun addScan(
    code: String,
    format: String,
    decodeLatencyMs: Long,
    timestampMs: Long = System.currentTimeMillis(),
  ): ScanRecord {
    val record = ScanRecord(
      id = UUID.randomUUID().toString(),
      code = code,
      format = format,
      timestampMs = timestampMs,
      decodeLatencyMs = decodeLatencyMs,
    )
    updateAndPersist { current ->
      listOf(record) + current
    }
    return record
  }

  suspend fun decrementOrRemoveGrouped(code: String, format: String) {
    updateAndPersist { current ->
      val idx = current.indexOfFirst { it.code == code && it.format == format }
      if (idx < 0) current else current.toMutableList().apply { removeAt(idx) }
    }
  }

  suspend fun deleteRecord(id: String) {
    updateAndPersist { current ->
      current.filterNot { it.id == id }
    }
  }

  suspend fun deleteGroup(code: String, format: String) {
    updateAndPersist { current ->
      current.filterNot { it.code == code && it.format == format }
    }
  }

  suspend fun clearAll() {
    updateAndPersist { emptyList() }
  }

  suspend fun exportCsvUri(
    grouped: Boolean,
    products: Map<String, ProductInfo> = emptyMap(),
  ): Uri? = withContext(ioDispatcher) {
    val current = _records.value
    if (current.isEmpty()) return@withContext null

    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val suffix = if (grouped) "batch" else "log"
    val file = File(exportDir, "lumascan-$suffix-${System.currentTimeMillis()}.csv")
    val csv = if (grouped) {
      ScanHistorySerializer.toAggregatedCsv(
        ScanHistorySerializer.aggregateByCodeAndFormat(current),
        products,
      )
    } else {
      ScanHistorySerializer.toCsv(current, products)
    }
    file.writeText(csv)
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  suspend fun exportJsonUri(
    grouped: Boolean,
    products: Map<String, ProductInfo> = emptyMap(),
  ): Uri? = withContext(ioDispatcher) {
    val current = _records.value
    if (current.isEmpty()) return@withContext null

    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val suffix = if (grouped) "batch" else "log"
    val file = File(exportDir, "lumascan-$suffix-${System.currentTimeMillis()}.json")
    val payload = if (grouped) {
      ScanHistorySerializer.toBatchJson(
        ScanHistorySerializer.aggregateByCodeAndFormat(current),
        products,
      )
    } else {
      ScanHistorySerializer.encodeRecords(current)
    }
    file.writeText(payload)
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  private suspend fun updateAndPersist(transform: (List<ScanRecord>) -> List<ScanRecord>) {
    writeMutex.withLock {
      val updated = transform(_records.value)
      _records.value = updated
      withContext(ioDispatcher) {
        val tempFile = File(context.filesDir, "scan_history.json.tmp")
        tempFile.writeText(ScanHistorySerializer.encodeRecords(updated))
        if (!tempFile.renameTo(historyFile)) {
          historyFile.writeText(tempFile.readText())
          tempFile.delete()
        }
      }
    }
  }
}
