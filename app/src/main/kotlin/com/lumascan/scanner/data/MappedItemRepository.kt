package com.lumascan.scanner.data

import android.content.Context
import com.lumascan.scanner.model.MappedItem
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Lightweight offline storage for user-defined barcode -> item metadata mappings
 * (product name, SKU/category, unit/price, notes), persisted in app-private JSON
 * without database runtime or compile overhead.
 */
class MappedItemRepository(
  private val context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val itemsFile = File(context.filesDir, "mapped_items.json")
  private val writeMutex = Mutex()
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = false
  }

  private val _items = MutableStateFlow<Map<String, MappedItem>>(emptyMap())
  val items: StateFlow<Map<String, MappedItem>> = _items.asStateFlow()

  suspend fun load() {
    val loaded = withContext(ioDispatcher) {
      if (!itemsFile.exists()) {
        emptyMap()
      } else {
        runCatching {
          val list = json.decodeFromString<List<MappedItem>>(itemsFile.readText())
          list.associateBy { it.code }
        }.getOrDefault(emptyMap())
      }
    }
    _items.value = loaded
  }

  suspend fun saveMapping(
    code: String,
    name: String,
    categoryOrSku: String = "",
    unitOrPrice: String = "",
    notes: String = "",
  ): MappedItem? {
    val trimmedCode = code.trim()
    val trimmedName = name.trim()
    val trimmedCat = categoryOrSku.trim()
    val trimmedUnit = unitOrPrice.trim()
    val trimmedNotes = notes.trim()

    if (trimmedCode.isBlank()) return null

    if (trimmedName.isBlank() && trimmedCat.isBlank() && trimmedUnit.isBlank() && trimmedNotes.isBlank()) {
      deleteMapping(trimmedCode)
      return null
    }

    val entry = MappedItem(
      code = trimmedCode,
      name = trimmedName,
      categoryOrSku = trimmedCat,
      unitOrPrice = trimmedUnit,
      notes = trimmedNotes,
      updatedAtMs = System.currentTimeMillis(),
    )
    updateAndPersist { current ->
      current + (trimmedCode to entry)
    }
    return entry
  }

  suspend fun deleteMapping(code: String) {
    updateAndPersist { current -> current - code }
  }

  suspend fun importFromCsv(csvText: String): Int {
    val parsed = MappedItemCsvSerializer.parseCatalog(csvText)
    if (parsed.isEmpty()) return 0
    updateAndPersist { current ->
      val next = current.toMutableMap()
      for (entry in parsed) {
        next[entry.code] = entry
      }
      next
    }
    return parsed.size
  }

  private suspend fun updateAndPersist(transform: (Map<String, MappedItem>) -> Map<String, MappedItem>) {
    writeMutex.withLock {
      val updated = transform(_items.value)
      _items.value = updated
      withContext(ioDispatcher) {
        val tempFile = File(context.filesDir, "mapped_items.json.tmp")
        val ordered = updated.values.sortedByDescending { it.updatedAtMs }
        tempFile.writeText(json.encodeToString(ordered))
        if (!tempFile.renameTo(itemsFile)) {
          tempFile.copyTo(itemsFile, overwrite = true)
          tempFile.delete()
        }
      }
    }
  }
}
