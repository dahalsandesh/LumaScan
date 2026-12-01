package com.lumascan.scanner.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MappedItemCsvSerializerTest {

  @Test
  fun `parseCatalog imports standard spreadsheet headers and quoted values`() {
    val csv = """
      barcode,item_name,category_or_sku,unit_or_price,notes
      6937544341594,"Wai Wai Noodles, Chicken",FOOD-01,Rs 25,Box A
      4902430840200,Head & Shoulders 180ml,CARE-09,Rs 320,
      ,Empty Barcode,SKIP,0,
    """.trimIndent()

    val parsed = MappedItemCsvSerializer.parseCatalog(csv, nowMs = 1234L)
    assertEquals(2, parsed.size)
    assertEquals("6937544341594", parsed[0].code)
    assertEquals("Wai Wai Noodles, Chicken", parsed[0].name)
    assertEquals("FOOD-01", parsed[0].categoryOrSku)
    assertEquals("Rs 25", parsed[0].unitOrPrice)
    assertEquals("Box A", parsed[0].notes)
  }

  @Test
  fun `parseCatalog re-imports exported LumaScan inventory CSV and handles headerless rows`() {
    val exported = """
      Barcode,Format,Quantity,Item Name,Category / SKU,Unit / Price,Notes,Latest Timestamp,Latest Latency (ms)
      8901234567890,EAN-13,4,"Oreo ""Family"" Pack",SNK-04,${'$'}1.99,Top shelf,2026-12-01,18
    """.trimIndent()
    val reimported = MappedItemCsvSerializer.parseCatalog(exported, nowMs = 999L)
    assertEquals(1, reimported.size)
    assertEquals("""Oreo "Family" Pack""", reimported[0].name)
    assertEquals("SNK-04", reimported[0].categoryOrSku)

    val headerless = "12345678,Water Bottle,DRK-1,Rs 20"
    val parsedHeaderless = MappedItemCsvSerializer.parseCatalog(headerless, nowMs = 555L)
    assertEquals(1, parsedHeaderless.size)
    assertTrue(parsedHeaderless[0].code == "12345678" && parsedHeaderless[0].name == "Water Bottle")
  }
}
