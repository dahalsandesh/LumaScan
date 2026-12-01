package com.lumascan.scanner.engine

import com.lumascan.scanner.model.DuplicateGateMode

/**
 * Hardware-scanner-grade duplicate suppression supporting:
 * 1) [DuplicateGateMode.SCENE_CLEAR]: latches an accepted barcode until it visibly leaves
 *    the viewfinder for [requiredAbsentFrames] and [minClearDurationMs], preventing accidental
 *    double-scans even if an item rests in view for several seconds.
 * 2) [DuplicateGateMode.TIMED_COOLDOWN]: classic time-based reread delay for rapid batch tallying.
 */
class ScanDeduplicator(
  initialCooldownMs: Long = 1800L,
  initialGateMode: DuplicateGateMode = DuplicateGateMode.SCENE_CLEAR,
  private val requiredAbsentFrames: Int = 4,
  private val minClearDurationMs: Long = 450L,
) {
  @Volatile
  var cooldownMs: Long = initialCooldownMs.coerceAtLeast(0L)
    private set

  @Volatile
  var gateMode: DuplicateGateMode = initialGateMode
    private set

  private var lastCode: String? = null
  private var lastFormat: String? = null
  private var lastAcceptedAtMs: Long = -1L
  private var lastSeenLatchedAtMs: Long = -1L
  private var absentFrameCount: Int = 0

  @Synchronized
  fun updateConfig(newCooldownMs: Long, newGateMode: DuplicateGateMode) {
    cooldownMs = newCooldownMs.coerceAtLeast(0L)
    if (gateMode != newGateMode) {
      gateMode = newGateMode
      absentFrameCount = 0
    }
  }

  @Synchronized
  fun updateCooldown(newCooldownMs: Long) {
    cooldownMs = newCooldownMs.coerceAtLeast(0L)
  }

  /**
   * Called once per analyzed camera frame with all decoded `(code, format)` pairs seen in that frame.
   * When [DuplicateGateMode.SCENE_CLEAR] is enabled, unlocks the latched code once it truly leaves view.
   */
  @Synchronized
  fun notifyFrameBarcodes(seenBarcodes: Set<Pair<String, String>>, nowMs: Long) {
    val activeCode = lastCode ?: return
    val activeFormat = lastFormat ?: return
    if (gateMode != DuplicateGateMode.SCENE_CLEAR) return

    if (seenBarcodes.contains(activeCode to activeFormat)) {
      absentFrameCount = 0
      lastSeenLatchedAtMs = nowMs
    } else {
      absentFrameCount++
      if (absentFrameCount >= requiredAbsentFrames &&
        lastSeenLatchedAtMs >= 0L &&
        (nowMs - lastSeenLatchedAtMs) >= minClearDurationMs
      ) {
        lastCode = null
        lastFormat = null
        lastAcceptedAtMs = -1L
        lastSeenLatchedAtMs = -1L
        absentFrameCount = 0
      }
    }
  }

  @Synchronized
  fun shouldAccept(code: String, format: String, nowMs: Long): Boolean {
    if (code.isBlank()) return false

    val isSameBarcode = code == lastCode && format == lastFormat
    if (isSameBarcode) {
      when (gateMode) {
        DuplicateGateMode.SCENE_CLEAR -> return false
        DuplicateGateMode.TIMED_COOLDOWN -> {
          if (lastAcceptedAtMs >= 0L && (nowMs - lastAcceptedAtMs) < cooldownMs) {
            return false
          }
        }
      }
    }

    lastCode = code
    lastFormat = format
    lastAcceptedAtMs = nowMs
    lastSeenLatchedAtMs = nowMs
    absentFrameCount = 0
    return true
  }

  @Synchronized
  fun reset() {
    lastCode = null
    lastFormat = null
    lastAcceptedAtMs = -1L
    lastSeenLatchedAtMs = -1L
    absentFrameCount = 0
  }
}
