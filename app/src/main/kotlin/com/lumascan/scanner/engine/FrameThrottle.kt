package com.lumascan.scanner.engine

/**
 * Adaptive frame throttle configurable by [CameraPowerProfile]: stays ultra-light
 * when no barcode edges are present and accelerates cleanly into a burst lock-on
 * window as soon as barcode bars enter the center reticle.
 */
class FrameThrottle(
  private var idleIntervalMs: Long = 115L,
  private var burstIntervalMs: Long = 55L,
  private val burstDurationMs: Long = 1400L,
) {
  private var lastAcceptedMs: Long = -1L
  private var burstUntilMs: Long = -1L

  fun updateIntervals(idleMs: Long, burstMs: Long) {
    idleIntervalMs = idleMs.coerceAtLeast(30L)
    burstIntervalMs = burstMs.coerceAtLeast(25L)
  }

  fun isBurstActive(nowMs: Long): Boolean = burstUntilMs > nowMs

  fun notifyBarcodeSignal(hasBarcodeEdges: Boolean, nowMs: Long) {
    if (hasBarcodeEdges) {
      burstUntilMs = nowMs + burstDurationMs
    }
  }

  fun clearBurst() {
    burstUntilMs = -1L
  }

  fun shouldAnalyze(nowMs: Long): Boolean {
    val requiredInterval = if (isBurstActive(nowMs)) burstIntervalMs else idleIntervalMs
    if (lastAcceptedMs < 0L || (nowMs - lastAcceptedMs) >= requiredInterval) {
      lastAcceptedMs = nowMs
      return true
    }
    return false
  }

  fun reset() {
    lastAcceptedMs = -1L
    burstUntilMs = -1L
  }
}
