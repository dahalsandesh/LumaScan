package com.lumascan.scanner.engine

/**
 * Adaptive frame throttle balancing ultra-low idle power (~8 FPS when no barcode bars
 * are visible) with instant high-speed burst lock-on (~20 FPS for 1.5s) as soon as
 * barcode edge energy is detected in the reticle.
 */
class FrameThrottle(
  private val idleIntervalMs: Long = 125L,
  private val burstIntervalMs: Long = 48L,
  private val burstDurationMs: Long = 1500L,
) {
  private var lastAcceptedMs: Long = -1L
  private var burstUntilMs: Long = -1L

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
