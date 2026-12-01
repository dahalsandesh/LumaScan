package com.lumascan.scanner.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.lumascan.scanner.model.MappedItem
import com.lumascan.scanner.model.ScanRecord
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ExportedDownloadResult(
  val uri: Uri?,
  val fileName: String,
  val displayLocation: String,
)

class ScanHistoryRepository(
  private val context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val historyFile = File(context.filesDir, "scan_history.json")
  private val writeMutex = Mutex()
  private val persistenceScope = CoroutineScope(SupervisorJob() + ioDispatcher)
  private var pendingFlushJob: Job? = null
  @Volatile
  private var isDirty: Boolean = false
  private val fileStampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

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
    updateAndPersist(immediate = false) { current ->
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

  fun buildExportPayload(
    isCsv: Boolean,
    grouped: Boolean,
    mappedItems: Map<String, MappedItem>,
  ): Pair<String, String>? {
    val current = _records.value
    if (current.isEmpty()) return null

    val stamp = LocalDateTime.now().format(fileStampFormatter)
    val kind = if (grouped) "inventory" else "log"
    return if (isCsv) {
      val content = if (grouped) {
        ScanHistorySerializer.toAggregatedCsv(
          items = ScanHistorySerializer.aggregateByCodeAndFormat(current),
          mappedItems = mappedItems,
        )
      } else {
        ScanHistorySerializer.toCsv(current, mappedItems)
      }
      "lumascan-$kind-$stamp.csv" to content
    } else {
      val content = if (grouped) {
        ScanHistorySerializer.toBatchJson(
          items = ScanHistorySerializer.aggregateByCodeAndFormat(current),
          mappedItems = mappedItems,
        )
      } else {
        ScanHistorySerializer.encodeRecords(current)
      }
      "lumascan-$kind-$stamp.json" to content
    }
  }

  /**
   * Saves CSV or JSON directly into Android's public `Downloads/LumaScan/` folder on API 29+.
   * Returns null Uri on API < 29 so the UI can fall back to the system Save picker (`CreateDocument`).
   */
  suspend fun saveToPublicDownloads(
    isCsv: Boolean,
    grouped: Boolean,
    mappedItems: Map<String, MappedItem>,
  ): ExportedDownloadResult? = withContext(ioDispatcher) {
    val (fileName, payload) = buildExportPayload(isCsv, grouped, mappedItems) ?: return@withContext null
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return@withContext ExportedDownloadResult(uri = null, fileName = fileName, displayLocation = "")
    }

    val mimeType = if (isCsv) "text/csv" else "application/json"
    val resolver = context.contentResolver
    val values = ContentValues().apply {
      put(MediaStore.Downloads.DISPLAY_NAME, fileName)
      put(MediaStore.Downloads.MIME_TYPE, mimeType)
      put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/LumaScan")
      put(MediaStore.Downloads.IS_PENDING, 1)
    }

    val uri = runCatching {
      val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
      resolver.openOutputStream(insertedUri)?.use { out ->
        out.write(payload.toByteArray(Charsets.UTF_8))
      } ?: return@runCatching null
      val finishValues = ContentValues().apply {
        put(MediaStore.Downloads.IS_PENDING, 0)
      }
      resolver.update(insertedUri, finishValues, null, null)
      insertedUri
    }.getOrNull() ?: return@withContext null

    ExportedDownloadResult(
      uri = uri,
      fileName = fileName,
      displayLocation = "Downloads/LumaScan/$fileName",
    )
  }

  suspend fun exportCsvUri(
    grouped: Boolean,
    mappedItems: Map<String, MappedItem> = emptyMap(),
  ): Uri? = withContext(ioDispatcher) {
    val (fileName, csv) = buildExportPayload(isCsv = true, grouped = grouped, mappedItems = mappedItems)
      ?: return@withContext null
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(exportDir, fileName)
    file.writeText(csv)
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  suspend fun exportJsonUri(
    grouped: Boolean,
    mappedItems: Map<String, MappedItem> = emptyMap(),
  ): Uri? = withContext(ioDispatcher) {
    val (fileName, payload) = buildExportPayload(isCsv = false, grouped = grouped, mappedItems = mappedItems)
      ?: return@withContext null
    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(exportDir, fileName)
    file.writeText(payload)
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  fun flushAsync() {
    if (isDirty) {
      persistenceScope.launch { flush() }
    }
  }

  suspend fun flush() {
    writeMutex.withLock {
      pendingFlushJob?.cancel()
      pendingFlushJob = null
      if (isDirty) {
        persistSnapshotLocked(_records.value)
        isDirty = false
      }
    }
  }

  private suspend fun updateAndPersist(
    immediate: Boolean = true,
    transform: (List<ScanRecord>) -> List<ScanRecord>,
  ) {
    writeMutex.withLock {
      val updated = transform(_records.value)
      _records.value = updated
      if (immediate) {
        pendingFlushJob?.cancel()
        pendingFlushJob = null
        persistSnapshotLocked(updated)
        isDirty = false
      } else {
        isDirty = true
        pendingFlushJob?.cancel()
        pendingFlushJob = persistenceScope.launch {
          delay(PERSIST_DEBOUNCE_MS)
          flush()
        }
      }
    }
  }

  private suspend fun persistSnapshotLocked(records: List<ScanRecord>) {
    withContext(ioDispatcher) {
      val tempFile = File(context.filesDir, "scan_history.json.tmp")
      tempFile.writeText(ScanHistorySerializer.encodeRecords(records))
      if (!tempFile.renameTo(historyFile)) {
        tempFile.copyTo(historyFile, overwrite = true)
        tempFile.delete()
      }
    }
  }

  companion object {
    private const val PERSIST_DEBOUNCE_MS = 650L
  }
}
