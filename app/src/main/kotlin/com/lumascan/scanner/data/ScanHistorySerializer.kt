package com.lumascan.scanner.data

import com.lumascan.scanner.model.AggregatedScanItem
import com.lumascan.scanner.model.ExportedBatchItem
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
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String {
    val sb = StringBuilder()
    sb.appendLine("timestamp_iso,timestamp_ms,format,code,decode_latency_ms")
    for (record in records) {
      val iso = isoFormatter.format(Instant.ofEpochMilli(record.timestampMs).atZone(zoneId))
      sb.append(escapeCsv(iso)).append(',')
      sb.append(record.timestampMs).append(',')
      sb.append(escapeCsv(record.format)).append(',')
      sb.append(escapeCsv(record.code)).append(',')
      sb.append(record.decodeLatencyMs).append('\n')
    }
    return sb.toString()
  }

  fun toAggregatedCsv(
    items: List<AggregatedScanItem>,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): String {
    val sb = StringBuilder()
    sb.appendLine("latest_timestamp_iso,format,code,quantity,last_decode_latency_ms")
    for (item in items) {
      val iso = isoFormatter.format(Instant.ofEpochMilli(item.latestTimestampMs).atZone(zoneId))
      sb.append(escapeCsv(iso)).append(',')
      sb.append(escapeCsv(item.format)).append(',')
      sb.append(escapeCsv(item.code)).append(',')
      sb.append(item.quantity).append(',')
      sb.append(item.lastDecodeLatencyMs).append('\n')
    }
    return sb.toString()
  }

  fun toBatchJson(items: List<AggregatedScanItem>): String {
    val exported = items.map { item ->
      ExportedBatchItem(
        code = item.code,
        format = item.format,
        quantity = item.quantity,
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
