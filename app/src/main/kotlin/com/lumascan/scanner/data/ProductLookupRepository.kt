package com.lumascan.scanner.data

import android.content.Context
import android.os.SystemClock
import com.lumascan.scanner.BuildConfig
import com.lumascan.scanner.engine.Gs1CountryDecoder
import com.lumascan.scanner.model.Gs1Origin
import com.lumascan.scanner.model.ProductInfo
import com.lumascan.scanner.model.ProductLookupState
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class ProductLookupRepository(
  context: Context,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val productDao = LumaScanDatabase.getInstance(context).productDao()

  private val client = OkHttpClient.Builder()
    .connectTimeout(3500, TimeUnit.MILLISECONDS)
    .readTimeout(3500, TimeUnit.MILLISECONDS)
    .writeTimeout(3500, TimeUnit.MILLISECONDS)
    .callTimeout(3500, TimeUnit.MILLISECONDS)
    .addInterceptor { chain ->
      val req = chain.request().newBuilder()
        .header("User-Agent", "LumaScan/${BuildConfig.VERSION_NAME} (Android)")
        .build()
      chain.proceed(req)
    }
    .build()

  val cachedProductsMap: Flow<Map<String, ProductInfo>> = productDao.observeAll().map { list ->
    list.associate { it.barcode to it.toProductInfo() }
  }

  fun decodeOriginImmediate(barcode: String, format: String): Gs1Origin? =
    Gs1CountryDecoder.decode(barcode, format)

  suspend fun getCachedProduct(barcode: String): ProductInfo? = withContext(ioDispatcher) {
    productDao.getByBarcode(barcode)?.toProductInfo()
  }

  suspend fun lookupOnlineFallback(
    barcode: String,
    format: String,
    gs1Origin: Gs1Origin?,
  ): ProductLookupState = withContext(ioDispatcher) {
    val startMs = SystemClock.elapsedRealtime()
    val originLabel = gs1Origin?.let { "${it.flagEmoji} ${it.countryName}" }.orEmpty()

    // Re-check cache first in case a concurrent lookup populated it
    productDao.getByBarcode(barcode)?.let { cached ->
      val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
      return@withContext ProductLookupState(
        barcode = barcode,
        gs1Origin = gs1Origin,
        product = cached.toProductInfo(),
        isLoading = false,
        resolutionTimeMs = elapsed,
        fromCache = true,
      )
    }

    if (!isRetailLookupEligible(barcode, format)) {
      return@withContext ProductLookupState(
        barcode = barcode,
        gs1Origin = gs1Origin,
        product = null,
        isLoading = false,
        resolutionTimeMs = 0L,
        fromCache = false,
      )
    }

    val resolved: CachedProductEntity? = if (isIsbn13(barcode)) {
      fetchAndParse(
        url = "https://openlibrary.org/isbn/$barcode.json",
      ) { body ->
        ProductLookupParsers.parseOpenLibraryJson(barcode, body, originLabel)
      }
    } else {
      fetchFirstMatch(barcode, originLabel)
    }

    if (resolved != null) {
      productDao.upsert(resolved)
    }

    val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
    ProductLookupState(
      barcode = barcode,
      gs1Origin = gs1Origin,
      product = resolved?.toProductInfo(),
      isLoading = false,
      resolutionTimeMs = elapsed,
      fromCache = false,
    )
  }

  suspend fun saveCustomProduct(
    barcode: String,
    name: String,
    brand: String,
    category: String,
    quantity: String,
    customNoteOrPrice: String,
    originCountry: String,
  ): ProductInfo = withContext(ioDispatcher) {
    val existing = productDao.getByBarcode(barcode)
    val entity = CachedProductEntity(
      barcode = barcode,
      name = name.trim(),
      brand = brand.trim(),
      category = category.trim(),
      quantity = quantity.trim(),
      originCountry = originCountry.ifBlank { existing?.originCountry.orEmpty() },
      imageUrl = existing?.imageUrl.orEmpty(),
      customNoteOrPrice = customNoteOrPrice.trim(),
      source = "Custom",
      updatedAtMs = System.currentTimeMillis(),
    )
    productDao.upsert(entity)
    entity.toProductInfo()
  }

  private fun fetchFirstMatch(barcode: String, originLabel: String): CachedProductEntity? {
    val openFactsSources = listOf(
      "OpenFoodFacts" to "https://world.openfoodfacts.org/api/v2/product/$barcode.json?fields=$OFF_FIELDS",
      "OpenProductsFacts" to "https://world.openproductsfacts.org/api/v2/product/$barcode.json?fields=$OFF_FIELDS",
      "OpenBeautyFacts" to "https://world.openbeautyfacts.org/api/v2/product/$barcode.json?fields=$OFF_FIELDS",
    )
    for ((sourceName, url) in openFactsSources) {
      val hit = fetchAndParse(url) { body ->
        ProductLookupParsers.parseOpenFactsJson(barcode, body, sourceName, originLabel)
      }
      if (hit != null) return hit
    }

    return fetchAndParse("https://api.upcitemdb.com/prod/trial/lookup?upc=$barcode") { body ->
      ProductLookupParsers.parseUpcItemDbJson(barcode, body, originLabel)
    }
  }

  private inline fun fetchAndParse(
    url: String,
    parser: (String) -> CachedProductEntity?,
  ): CachedProductEntity? {
    val request = runCatching { Request.Builder().url(url).get().build() }.getOrNull() ?: return null
    return runCatching {
      client.newCall(request).execute().use { response ->
        // Silently ignore HTTP 429 rate limits and non-2xx responses
        if (!response.isSuccessful) return@use null
        val body = response.body.string()
        if (body.isBlank()) return@use null
        parser(body)
      }
    }.getOrNull()
  }

  companion object {
    private const val OFF_FIELDS =
      "product_name,brands,categories,quantity,countries,image_front_small_url"

    internal fun isIsbn13(barcode: String): Boolean =
      barcode.length == 13 &&
        barcode.all { it.isDigit() } &&
        (barcode.startsWith("978") || barcode.startsWith("979"))

    internal fun isRetailLookupEligible(barcode: String, format: String): Boolean {
      val digitsOnly = barcode.trim()
      if (digitsOnly.length !in 8..14 || !digitsOnly.all { it.isDigit() }) return false
      return format in setOf("EAN-13", "EAN-8", "UPC-A", "UPC-E", "CODE-128")
    }
  }
}
