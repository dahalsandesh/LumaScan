package com.lumascan.scanner.engine

data class ConsensusResult(
  val accepted: Boolean,
  val hits: Int,
  val requiredHits: Int,
  val rejectedTooShort: Boolean = false,
)

/**
 * Hardware-scanner-style multi-frame consensus gate:
 * - Strong checksum / ECC formats (EAN-13, EAN-8, UPC-A, UPC-E, Code-128, QR, Data Matrix, PDF417, Aztec)
 *   require 2 matching reads within [strongWindowMs] (~55ms extra in burst mode) to block 1-frame
 *   motion/glare digit swaps even when checksums accidentally collide.
 * - Unchecked variable-length 1D formats (ITF, Code-39, Code-93, Codabar) require 3 matching reads
 *   within [weakWindowMs] and reject < 4-char cropped slices.
 */
class BarcodeConsensusGate(
  private val strongRequiredHits: Int = 2,
  private val weakRequiredHits: Int = 3,
  private val strongWindowMs: Long = 650L,
  private val weakWindowMs: Long = 850L,
) {
  private data class Sample(
    val code: String,
    val format: String,
    val timestampMs: Long,
  )

  private val recentSamples = ArrayList<Sample>(8)

  @Synchronized
  fun submit(
    code: String,
    format: String,
    nowMs: Long,
    bypass: Boolean = false,
  ): ConsensusResult {
    val normalized = code.trim()
    if (normalized.isEmpty()) {
      return ConsensusResult(accepted = false, hits = 0, requiredHits = strongRequiredHits)
    }

    if (bypass) {
      reset()
      return ConsensusResult(accepted = true, hits = 1, requiredHits = 1)
    }

    val isWeakFormat = format in WEAK_1D_FORMATS
    if (isWeakFormat && normalized.length < MIN_WEAK_1D_LENGTH) {
      return ConsensusResult(
        accepted = false,
        hits = 0,
        requiredHits = weakRequiredHits,
        rejectedTooShort = true,
      )
    }

    val shortNumeric1D = format !in TWO_D_FORMATS && normalized.length < 6
    val required = if (isWeakFormat || shortNumeric1D) weakRequiredHits else strongRequiredHits
    val windowMs = if (isWeakFormat || shortNumeric1D) weakWindowMs else strongWindowMs

    pruneExpired(nowMs, maxOf(strongWindowMs, weakWindowMs))
    recentSamples.add(Sample(code = normalized, format = format, timestampMs = nowMs))
    if (recentSamples.size > MAX_RECENT_SAMPLES) {
      recentSamples.removeAt(0)
    }

    var hits = 0
    for (sample in recentSamples) {
      if ((nowMs - sample.timestampMs) <= windowMs &&
        sample.code == normalized &&
        sample.format == format
      ) {
        hits++
      }
    }

    return if (hits >= required) {
      recentSamples.clear()
      ConsensusResult(accepted = true, hits = hits, requiredHits = required)
    } else {
      ConsensusResult(accepted = false, hits = hits, requiredHits = required)
    }
  }

  @Synchronized
  fun reset() {
    recentSamples.clear()
  }

  private fun pruneExpired(nowMs: Long, maxWindowMs: Long) {
    val iter = recentSamples.iterator()
    while (iter.hasNext()) {
      val item = iter.next()
      if ((nowMs - item.timestampMs) > maxWindowMs || item.timestampMs > nowMs + 1000L) {
        iter.remove()
      }
    }
  }

  companion object {
    private const val MAX_RECENT_SAMPLES = 8
    private const val MIN_WEAK_1D_LENGTH = 4

    private val WEAK_1D_FORMATS = setOf(
      "ITF",
      "CODE-39",
      "CODE-93",
      "CODABAR",
      "BARCODE",
    )

    private val TWO_D_FORMATS = setOf(
      "QR",
      "DATA MATRIX",
      "PDF417",
      "AZTEC",
    )
  }
}
