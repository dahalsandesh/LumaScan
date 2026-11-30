package com.lumascan.scanner.engine

/**
 * Throttles ML Kit inference passes to ~8-10 FPS (minimum [minIntervalMs] between passes)
 * to minimize CPU/thermal load and preserve battery while keeping real-time responsiveness.
 */
class FrameThrottle(
  private val minIntervalMs: Long = 100L,
) {
  private var lastAcceptedMs: Long = -1L

  fun shouldAnalyze(nowMs: Long): Boolean {
    if (lastAcceptedMs < 0L || (nowMs - lastAcceptedMs) >= minIntervalMs) {
      lastAcceptedMs = nowMs
      return true
    }
    return false
  }

  fun reset() {
    lastAcceptedMs = -1L
  }
}
