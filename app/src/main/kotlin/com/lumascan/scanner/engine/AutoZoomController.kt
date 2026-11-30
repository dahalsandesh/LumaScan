package com.lumascan.scanner.engine

import kotlin.math.abs

/**
 * Smart Auto-Zoom controller: detects persistent high-frequency barcode edges that fail
 * to decode (indicating a distant or tiny label) and steps zoom in smoothly, while
 * resetting back toward launch zoom after an empty scene and respecting manual zoom gestures.
 */
class AutoZoomController(
  private val minStruggleFrames: Int = 4,
  private val stepCooldownMs: Long = 1100L,
  private val manualHoldMs: Long = 8000L,
  private val idleResetMs: Long = 4500L,
  private val maxAutoZoomCap: Float = 3.0f,
) {
  private var consecutiveStruggleFrames: Int = 0
  private var lastStepMs: Long = -1L
  private var lastManualZoomMs: Long = -10_000L
  private var lastBarcodeEnergyMs: Long = 0L
  private var lastActivityMs: Long = 0L

  fun onManualZoom(nowMs: Long) {
    lastManualZoomMs = nowMs
    consecutiveStruggleFrames = 0
  }

  fun evaluate(
    enabled: Boolean,
    currentZoom: Float,
    minDeviceZoom: Float,
    maxDeviceZoom: Float,
    defaultLaunchZoom: Float,
    edgeEnergy: Int,
    decodedSuccessfully: Boolean,
    nowMs: Long,
  ): Float? {
    if (!enabled) {
      consecutiveStruggleFrames = 0
      return null
    }

    if (decodedSuccessfully) {
      consecutiveStruggleFrames = 0
      lastActivityMs = nowMs
      lastBarcodeEnergyMs = nowMs
      return null
    }

    // Respect user pinch/preset changes for manualHoldMs
    if (lastManualZoomMs >= 0L && (nowMs - lastManualZoomMs) < manualHoldMs) {
      consecutiveStruggleFrames = 0
      return null
    }

    val safeCap = minOf(maxDeviceZoom, maxAutoZoomCap).coerceAtLeast(minDeviceZoom)
    val safeDefault = defaultLaunchZoom.coerceIn(minDeviceZoom, safeCap)

    if (edgeEnergy >= STRUGGLE_EDGE_THRESHOLD) {
      consecutiveStruggleFrames++
      lastBarcodeEnergyMs = nowMs
      lastActivityMs = nowMs

      if (consecutiveStruggleFrames >= minStruggleFrames &&
        (lastStepMs < 0L || (nowMs - lastStepMs) >= stepCooldownMs) &&
        currentZoom < safeCap - 0.1f
      ) {
        val nextZoom = (currentZoom * 1.35f).coerceIn(minDeviceZoom, safeCap)
        if (abs(nextZoom - currentZoom) >= 0.12f) {
          consecutiveStruggleFrames = 0
          lastStepMs = nowMs
          return nextZoom
        }
      }
      return null
    }

    consecutiveStruggleFrames = 0
    if (edgeEnergy < EMPTY_EDGE_THRESHOLD &&
      currentZoom > safeDefault + 0.15f &&
      (nowMs - lastBarcodeEnergyMs) >= idleResetMs &&
      (nowMs - lastActivityMs) >= idleResetMs
    ) {
      lastStepMs = nowMs
      return safeDefault
    }

    return null
  }

  fun reset() {
    consecutiveStruggleFrames = 0
    lastStepMs = -1L
    lastBarcodeEnergyMs = 0L
    lastActivityMs = 0L
  }

  companion object {
    private const val STRUGGLE_EDGE_THRESHOLD = 16
    private const val EMPTY_EDGE_THRESHOLD = 6
  }
}
