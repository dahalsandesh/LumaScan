package com.lumascan.scanner.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object ProductLookupParsers {
  private val json = Json { ignoreUnknownKeys = true }

  fun parseOpenLibraryJson(
    barcode: String,
    rawJson: String,
    originCountry: String,
    nowMs: Long = System.currentTimeMillis(),
  ): CachedProductEntity? = runCatching {
    val root = json.parseToJsonElement(rawJson).jsonObject
    val title = root.stringOrEmpty("title").ifBlank { return@runCatching null }
    val subtitle = root.stringOrEmpty("subtitle")
    val fullName = if (subtitle.isNotBlank()) "$title — $subtitle" else title

    val publishers = (root["publishers"] as? JsonArray)
      ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
      ?.take(2)
      ?.joinToString(", ")
      .orEmpty()

    val pages = (root["number_of_pages"] as? JsonPrimitive)?.intOrNull
    val qty = if (pages != null && pages > 0) "$pages pages" else ""

    val coverId = (root["covers"] as? JsonArray)
      ?.firstOrNull()
      ?.let { (it as? JsonPrimitive)?.intOrNull }
    val imageUrl = if (coverId != null && coverId > 0) {
      "https://covers.openlibrary.org/b/id/$coverId-M.jpg"
    } else {
      ""
    }

    CachedProductEntity(
      barcode = barcode,
      name = fullName,
      brand = publishers,
      category = "Book (ISBN-13)",
      quantity = qty,
      originCountry = originCountry,
      imageUrl = imageUrl,
      source = "OpenLibrary",
      updatedAtMs = nowMs,
    )
  }.getOrNull()

  fun parseOpenFactsJson(
    barcode: String,
    rawJson: String,
    sourceName: String,
    originCountry: String,
    nowMs: Long = System.currentTimeMillis(),
  ): CachedProductEntity? = runCatching {
    val root = json.parseToJsonElement(rawJson).jsonObject
    val status = (root["status"] as? JsonPrimitive)?.intOrNull
    if (status == 0) return@runCatching null

    val product = root["product"]?.jsonObject ?: return@runCatching null
    val name = product.stringOrEmpty("product_name")
      .ifBlank { product.stringOrEmpty("product_name_en") }
      .ifBlank { return@runCatching null }

    val brand = product.stringOrEmpty("brands")
    val category = product.stringOrEmpty("categories")
      .split(',')
      .firstOrNull { it.isNotBlank() }
      ?.trim()
      .orEmpty()
    val quantity = product.stringOrEmpty("quantity")
    val countries = product.stringOrEmpty("countries")
    val resolvedOrigin = originCountry.ifBlank { countries }
    val imageUrl = product.stringOrEmpty("image_front_small_url")

    CachedProductEntity(
      barcode = barcode,
      name = name,
      brand = brand,
      category = category,
      quantity = quantity,
      originCountry = resolvedOrigin,
      imageUrl = imageUrl,
      source = sourceName,
      updatedAtMs = nowMs,
    )
  }.getOrNull()

  fun parseUpcItemDbJson(
    barcode: String,
    rawJson: String,
    originCountry: String,
    nowMs: Long = System.currentTimeMillis(),
  ): CachedProductEntity? = runCatching {
    val root = json.parseToJsonElement(rawJson).jsonObject
    val items = root["items"]?.jsonArray ?: return@runCatching null
    val first = items.firstOrNull()?.jsonObject ?: return@runCatching null

    val name = first.stringOrEmpty("title").ifBlank { return@runCatching null }
    val brand = first.stringOrEmpty("brand")
    val category = first.stringOrEmpty("category")
    val quantity = first.stringOrEmpty("size").ifBlank { first.stringOrEmpty("weight") }
    val imageUrl = (first["images"] as? JsonArray)
      ?.firstOrNull()
      ?.let { (it as? JsonPrimitive)?.contentOrNull }
      .orEmpty()

    CachedProductEntity(
      barcode = barcode,
      name = name,
      brand = brand,
      category = category,
      quantity = quantity,
      originCountry = originCountry,
      imageUrl = imageUrl,
      source = "UPCitemdb",
      updatedAtMs = nowMs,
    )
  }.getOrNull()

  private fun JsonObject.stringOrEmpty(key: String): String {
    val el: JsonElement = this[key] ?: return ""
    return (el as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
  }
}
