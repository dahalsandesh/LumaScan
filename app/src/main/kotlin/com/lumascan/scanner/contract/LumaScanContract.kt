package com.lumascan.scanner.contract

/**
 * Stable external contract for launching LumaScan as a standalone scanner component
 * from an independent inventory, warehouse, or POS application (or when cloning
 * this repository as the scanner foundation).
 *
 * External Intent usage:
 * - Action: [ACTION_SCAN] (`com.lumascan.scanner.ACTION_SCAN`)
 * - Result OK extras:
 *   - [EXTRA_BARCODE_CODE] (String)
 *   - [EXTRA_BARCODE_FORMAT] (String)
 *   - [EXTRA_DECODE_LATENCY_MS] (Long)
 *   - [EXTRA_TIMESTAMP_MS] (Long)
 *   - [EXTRA_ITEM_NAME] (String, optional mapped name if saved locally)
 */
object LumaScanContract {
  const val ACTION_SCAN = "com.lumascan.scanner.ACTION_SCAN"
  const val EXTRA_BARCODE_CODE = "barcode_code"
  const val EXTRA_BARCODE_FORMAT = "barcode_format"
  const val EXTRA_DECODE_LATENCY_MS = "decode_latency_ms"
  const val EXTRA_TIMESTAMP_MS = "timestamp_ms"
  const val EXTRA_ITEM_NAME = "item_name"
  const val EXTRA_ITEM_CATEGORY = "item_category"
}
