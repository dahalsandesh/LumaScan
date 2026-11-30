package com.lumascan.scanner.engine

/**
 * Prevents rapid duplicate triggers when holding the same barcode in front of the lens,
 * while immediately accepting distinct adjacent barcodes at checkout speed.
 */
class ScanDeduplicator(
  initialCooldownMs: Long = 1200L,
) {
  @Volatile
  var cooldownMs: Long = initialCooldownMs.coerceAtLeast(0L)
    private set

  private var lastCode: String? = null
  private var lastFormat: String? = null
  private var lastAcceptedAtMs: Long = -1L

  @Synchronized
  fun updateCooldown(newCooldownMs: Long) {
    cooldownMs = newCooldownMs.coerceAtLeast(0L)
  }

  @Synchronized
  fun shouldAccept(code: String, format: String, nowMs: Long): Boolean {
    if (code.isBlank()) return false

    val isSameBarcode = code == lastCode && format == lastFormat
    if (isSameBarcode && lastAcceptedAtMs >= 0L && (nowMs - lastAcceptedAtMs) < cooldownMs) {
      return false
    }

    lastCode = code
    lastFormat = format
    lastAcceptedAtMs = nowMs
    return true
  }

  @Synchronized
  fun reset() {
    lastCode = null
    lastFormat = null
    lastAcceptedAtMs = -1L
  }
}
