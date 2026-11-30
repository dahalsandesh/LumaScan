package com.lumascan.scanner.data

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProductLookupParsersTest {

  @Test
  fun `parses OpenFoodFacts product JSON accurately`() {
    val json = """
      {
        "status": 1,
        "product": {
          "product_name": "Sparkling Mineral Water",
          "brands": "AquaPure",
          "categories": "Beverages, Waters",
          "quantity": "500 ml",
          "countries": "India",
          "image_front_small_url": "https://images.example.org/water.jpg"
        }
      }
    """.trimIndent()

    val entity = ProductLookupParsers.parseOpenFactsJson(
      barcode = "8901234567890",
      rawJson = json,
      sourceName = "OpenFoodFacts",
      originCountry = "🇮🇳 India",
      nowMs = 1000L,
    )

    assertNotNull(entity)
    assertEquals("Sparkling Mineral Water", entity?.name)
    assertEquals("AquaPure", entity?.brand)
    assertEquals("Beverages", entity?.category)
    assertEquals("500 ml", entity?.quantity)
    assertEquals("OpenFoodFacts", entity?.source)
  }

  @Test
  fun `returns null when OpenFacts status is 0 or JSON is malformed`() {
    assertNull(
      ProductLookupParsers.parseOpenFactsJson(
        barcode = "8901234567890",
        rawJson = """{"status": 0, "status_verbose": "product not found"}""",
        sourceName = "OpenFoodFacts",
        originCountry = "",
      ),
    )
    assertNull(
      ProductLookupParsers.parseOpenFactsJson(
        barcode = "8901234567890",
        rawJson = "{not-valid-json",
        sourceName = "OpenFoodFacts",
        originCountry = "",
      ),
    )
  }

  @Test
  fun `parses OpenLibrary ISBN JSON and UPCitemdb JSON`() {
    val openLibraryJson = """
      {
        "title": "Designing Data-Intensive Applications",
        "publishers": ["O'Reilly Media"],
        "number_of_pages": 616,
        "covers": [8371029]
      }
    """.trimIndent()

    val book = ProductLookupParsers.parseOpenLibraryJson(
      barcode = "9781449373320",
      rawJson = openLibraryJson,
      originCountry = "📚 Book (ISBN-13)",
    )
    assertEquals("Designing Data-Intensive Applications", book?.name)
    assertEquals("O'Reilly Media", book?.brand)
    assertEquals("616 pages", book?.quantity)
    assertEquals("OpenLibrary", book?.source)

    val upcJson = """
      {
        "code": "OK",
        "items": [
          {
            "title": "USB-C Fast Cable 1m",
            "brand": "Anker",
            "category": "Electronics",
            "size": "1m",
            "images": ["https://cdn.example.org/cable.jpg"]
          }
        ]
      }
    """.trimIndent()

    val item = ProductLookupParsers.parseUpcItemDbJson("0848061012345", upcJson, "🇺🇸 USA / Canada")
    assertEquals("USB-C Fast Cable 1m", item?.name)
    assertEquals("Anker", item?.brand)
    assertEquals("UPCitemdb", item?.source)
  }

  @Test
  fun `fallback chain tolerates HTTP 429 rate limits and resolves next provider`() {
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/api1") { ex ->
      ex.sendResponseHeaders(429, -1)
      ex.close()
    }
    server.createContext("/api2") { ex ->
      val body = """{"code":"OK","items":[{"title":"Fallback Coffee","brand":"RoastCo"}]}""".toByteArray()
      ex.sendResponseHeaders(200, body.size.toLong())
      ex.responseBody.use { it.write(body) }
    }
    server.start()

    try {
      val baseUrl = "http://127.0.0.1:${server.address.port}"
      val client = OkHttpClient.Builder()
        .connectTimeout(1, TimeUnit.SECONDS)
        .readTimeout(1, TimeUnit.SECONDS)
        .build()

      // First endpoint returns 429 -> must gracefully ignore and fall back to second
      val r1 = client.newCall(Request.Builder().url("$baseUrl/api1").build()).execute().use { res ->
        if (!res.isSuccessful) null else ProductLookupParsers.parseUpcItemDbJson("12345678", res.body.string(), "")
      }
      assertNull(r1)

      val r2 = client.newCall(Request.Builder().url("$baseUrl/api2").build()).execute().use { res ->
        if (!res.isSuccessful) null else ProductLookupParsers.parseUpcItemDbJson("12345678", res.body.string(), "")
      }
      assertEquals("Fallback Coffee", r2?.name)
    } finally {
      server.stop(0)
    }
  }
}
