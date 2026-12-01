package com.lumascan.scanner.data

import com.lumascan.scanner.model.AggregatedScanItem
import com.lumascan.scanner.model.ExportedBatchItem
import com.lumascan.scanner.model.MappedItem
import com.lumascan.scanner.model.ScanRecord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ScanHistorySerializer {
  private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
  }

  private val isoFormatter: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

  fun encodeRecords(records: List<ScanRecord>): String = json.encodeToString(records)

  fun decodeRecords(rawJson: String): List<ScanRecord> {
    if (rawJson.isBlank()) return emptyList()
    return runCatching { json.decodeFromString<List<ScanRecord>>(rawJson) }.getOrDefault(emptyList())
  }

  fun aggregateByCodeAndFormat(records: List<ScanRecord>): List<AggregatedScanItem> {
    if (records.isEmpty()) return emptyList()
    val grouped = LinkedHashMap<String, MutableList<ScanRecord>>()
    for (record in records) {
      val key = "${record.format}::${record.code}"
      grouped.getOrPut(key) { mutableListOf() }.add(record)
    }
    return grouped.entries.map { (key, items) ->
      val latest = items.maxBy { it.timestampMs }
      AggregatedScanItem(
        key = key,
        code = latest.code,
        format = latest.format,
        quantity = items.size,
        latestTimestampMs = latest.timestampMs,
        lastDecodeLatencyMs = latest.decodeLatencyMs,
      )
    }.sortedByDescending { it.latestTimestampMs }
  }

  fun toCsv(
    records: List<ScanRecord>,
    mappedItems: Map<String, MappedItem> = emptyMap(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String {
    val sb = StringBuilder()
    sb.appendLine("timestamp_iso,format,code,item_name,category_or_sku,unit_or_price,notes,decode_latency_ms")
    for (record in records) {
      val item = mappedItems[record.code]
      val iso = isoFormatter.format(Instant.ofEpochMilli(record.timestampMs).atZone(zoneId))
      sb.append(escapeCsv(iso)).append(',')
      sb.append(escapeCsv(record.format)).append(',')
      sb.append(escapeCsv(record.code)).append(',')
      sb.append(escapeCsv(item?.name.orEmpty())).append(',')
      sb.append(escapeCsv(item?.categoryOrSku.orEmpty())).append(',')
      sb.append(escapeCsv(item?.unitOrPrice.orEmpty())).append(',')
      sb.append(escapeCsv(item?.notes.orEmpty())).append(',')
      sb.append(record.decodeLatencyMs).append('\n')
    }
    return sb.toString()
  }

  fun toAggregatedCsv(
    items: List<AggregatedScanItem>,
    mappedItems: Map<String, MappedItem> = emptyMap(),
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String {
    val sb = StringBuilder()
    sb.appendLine("code,format,quantity,item_name,category_or_sku,unit_or_price,notes,latest_timestamp_iso,last_decode_latency_ms")
    for (item in items) {
      val mapped = mappedItems[item.code]
      val iso = isoFormatter.format(Instant.ofEpochMilli(item.latestTimestampMs).atZone(zoneId))
      sb.append(escapeCsv(item.code)).append(',')
      sb.append(escapeCsv(item.format)).append(',')
      sb.append(item.quantity).append(',')
      sb.append(escapeCsv(mapped?.name.orEmpty())).append(',')
      sb.append(escapeCsv(mapped?.categoryOrSku.orEmpty())).append(',')
      sb.append(escapeCsv(mapped?.unitOrPrice.orEmpty())).append(',')
      sb.append(escapeCsv(mapped?.notes.orEmpty())).append(',')
      sb.append(escapeCsv(iso)).append(',')
      sb.append(item.lastDecodeLatencyMs).append('\n')
    }
    return sb.toString()
  }

  fun toBatchJson(
    items: List<AggregatedScanItem>,
    mappedItems: Map<String, MappedItem> = emptyMap(),
  ): String {
    val exported = items.map { item ->
      val mapped = mappedItems[item.code]
      ExportedBatchItem(
        code = item.code,
        format = item.format,
        quantity = item.quantity,
        itemName = mapped?.name.orEmpty(),
        categoryOrSku = mapped?.categoryOrSku.orEmpty(),
        unitOrPrice = mapped?.unitOrPrice.orEmpty(),
        notes = mapped?.notes.orEmpty(),
        latestTimestampMs = item.latestTimestampMs,
        lastDecodeLatencyMs = item.lastDecodeLatencyMs,
      )
    }
    return json.encodeToString(exported)
  }

  internal fun escapeCsv(value: String): String {
    val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    if (!needsQuotes) return value
    return buildString {
      append('"')
      for (ch in value) {
        if (ch == '"') append("\"\"") else append(ch)
      }
      append('"')
    }
  }
}
