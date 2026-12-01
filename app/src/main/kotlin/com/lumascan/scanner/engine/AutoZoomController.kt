package com.lumascan.scanner.engine

import kotlin.math.abs

/**
 * Non-sticky Smart Auto-Zoom controller: steps zoom smoothly ONLY when persistent dense
 * barcode bars fail to decode across [minStruggleFrames], and automatically returns zoom
 * back to [defaultLaunchZoom] right after a scan completes or when the reticle clears so
 * zoom never stays trapped at high magnification on the next item.
 */
class AutoZoomController(
  private val minStruggleFrames: Int = 4,
  private val stepCooldownMs: Long = 1000L,
  private val manualHoldMs: Long = 8000L,
  private val postDecodeResetMs: Long = 950L,
  private val idleResetMs: Long = 1100L,
  private val maxAutoZoomCap: Float = 2.8f,
) {
  private var consecutiveStruggleFrames: Int = 0
  private var lastStepMs: Long = -1L
  private var lastManualZoomMs: Long = -10_000L
  private var lastBarcodeEnergyMs: Long = 0L
  private var lastActivityMs: Long = 0L
  private var pendingPostDecodeResetAtMs: Long = -1L

  fun onManualZoom(nowMs: Long) {
    lastManualZoomMs = nowMs
    consecutiveStruggleFrames = 0
    pendingPostDecodeResetAtMs = -1L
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
      pendingPostDecodeResetAtMs = -1L
      return null
    }

    val safeCap = minOf(maxDeviceZoom, maxAutoZoomCap).coerceAtLeast(minDeviceZoom)
    val safeDefault = defaultLaunchZoom.coerceIn(minDeviceZoom, safeCap)

    if (decodedSuccessfully) {
      consecutiveStruggleFrames = 0
      lastActivityMs = nowMs
      lastBarcodeEnergyMs = nowMs
      val manualRecent = lastManualZoomMs >= 0L && (nowMs - lastManualZoomMs) < manualHoldMs
      if (!manualRecent && currentZoom > safeDefault + 0.12f) {
        pendingPostDecodeResetAtMs = nowMs
      }
      return null
    }

    // Respect user pinch/preset changes for manualHoldMs
    if (lastManualZoomMs >= 0L && (nowMs - lastManualZoomMs) < manualHoldMs) {
      consecutiveStruggleFrames = 0
      pendingPostDecodeResetAtMs = -1L
      return null
    }

    // Reset back to crisp baseline zoom after scan finishes in Continuous mode
    if (pendingPostDecodeResetAtMs >= 0L && currentZoom > safeDefault + 0.12f) {
      val sinceDecode = nowMs - pendingPostDecodeResetAtMs
      val clearedEarly = edgeEnergy < EMPTY_EDGE_THRESHOLD && sinceDecode >= 250L
      if (sinceDecode >= postDecodeResetMs || clearedEarly) {
        pendingPostDecodeResetAtMs = -1L
        consecutiveStruggleFrames = 0
        lastStepMs = nowMs
        return safeDefault
      }
      return null
    } else {
      pendingPostDecodeResetAtMs = -1L
    }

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
      currentZoom > safeDefault + 0.12f &&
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
    pendingPostDecodeResetAtMs = -1L
  }

  companion object {
    private const val STRUGGLE_EDGE_THRESHOLD = 18
    private const val EMPTY_EDGE_THRESHOLD = 8
  }
}
