package com.lumascan.scanner.data

import com.lumascan.scanner.model.MappedItem
import com.lumascan.scanner.model.ScanRecord
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanHistorySerializerTest {

  @Test
  fun `json serialization round trips scan records accurately`() {
    val records = listOf(
      ScanRecord("id-1", "4902430840200", "EAN-13", 1732980000000L, 14L),
      ScanRecord("id-2", "https://lumascan.dev", "QR", 1732980005000L, 19L),
    )

    val encoded = ScanHistorySerializer.encodeRecords(records)
    val decoded = ScanHistorySerializer.decodeRecords(encoded)
    assertEquals(records, decoded)
  }

  @Test
  fun `aggregateByCodeAndFormat counts quantities and sorts by latest scan`() {
    val records = listOf(
      ScanRecord("1", "111222333", "EAN-13", 1000L, 10L),
      ScanRecord("2", "999888777", "UPC-A", 2000L, 12L),
      ScanRecord("3", "111222333", "EAN-13", 3000L, 11L),
    )

    val aggregated = ScanHistorySerializer.aggregateByCodeAndFormat(records)
    assertEquals(2, aggregated.size)
    assertEquals("111222333", aggregated[0].code)
    assertEquals(2, aggregated[0].quantity)
    assertEquals(3000L, aggregated[0].latestTimestampMs)
    assertEquals(1, aggregated[1].quantity)
  }

  @Test
  fun `toCsv and toBatchJson include mapped item details and escape CSV fields`() {
    val records = listOf(
      ScanRecord("1", """ITEM,"A",10""", "QR", 1732980000000L, 15L),
      ScanRecord("2", "8901234567890", "EAN-13", 1732980005000L, 12L),
      ScanRecord("3", "8901234567890", "EAN-13", 1732980009000L, 11L),
    )
    val mapped = mapOf(
      "8901234567890" to MappedItem(
        code = "8901234567890",
        name = "Green Tea, 250g",
        categoryOrSku = "TEA-01",
        unitOrPrice = "Rs. 220",
        notes = "Rack A2",
      ),
    )

    val csv = ScanHistorySerializer.toCsv(records, mapped, ZoneOffset.UTC)
    assertTrue(csv.contains(""""ITEM,""A"",10""""))
    assertTrue(csv.contains(""""Green Tea, 250g""""))
    assertTrue(csv.contains("TEA-01"))

    val aggregated = ScanHistorySerializer.aggregateByCodeAndFormat(records)
    val aggregatedCsv = ScanHistorySerializer.toAggregatedCsv(aggregated, mapped, ZoneOffset.UTC)
    assertTrue(aggregatedCsv.contains("Rack A2"))
    assertTrue(aggregatedCsv.contains("8901234567890,EAN-13,2"))

    val batchJson = ScanHistorySerializer.toBatchJson(aggregated, mapped)
    assertTrue(batchJson.contains("Green Tea, 250g"))
    assertTrue(batchJson.contains("Rs. 220"))
    assertTrue(batchJson.contains(""""quantity": 2"""))
  }
}
