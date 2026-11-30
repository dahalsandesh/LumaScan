package com.lumascan.scanner.engine

import com.lumascan.scanner.model.EvMode

/**
 * Adaptive Exposure Compensation controller that prevents white/glossy retail wrappers
 * from blowing out under LED torch or bright store spotlights, and gently lifts EV
 * in dim scenes when torch is disabled.
 */
class AutoExposureController(
  private val adjustCooldownMs: Long = 900L,
) {
  var currentEvSteps: Int = 0
    private set

  private var lastAdjustMs: Long = -1L

  fun evaluate(
    evMode: EvMode,
    manualEvSteps: Int,
    meanLuminance: Double,
    clippedHighlightRatio: Double,
    isTorchActive: Boolean,
    minEv: Int,
    maxEv: Int,
    nowMs: Long,
  ): Int {
    if (minEv >= maxEv) {
      currentEvSteps = 0
      return 0
    }

    if (evMode == EvMode.MANUAL) {
      currentEvSteps = manualEvSteps.coerceIn(minEv, maxEv)
      return currentEvSteps
    }

    if (lastAdjustMs >= 0L && (nowMs - lastAdjustMs) < adjustCooldownMs) {
      return currentEvSteps.coerceIn(minEv, maxEv)
    }

    val safeMin = maxOf(minEv, -3)
    val safeMax = minOf(maxEv, 2)
    var nextEv = currentEvSteps.coerceIn(safeMin, safeMax)

    val glareOrOverexposed =
      clippedHighlightRatio >= 0.12 ||
        (isTorchActive && meanLuminance > 152.0) ||
        meanLuminance > 188.0

    val tooDimWithoutTorch =
      !isTorchActive && meanLuminance < 46.0 && clippedHighlightRatio < 0.03

    val healthyBalance =
      meanLuminance in 68.0..140.0 && clippedHighlightRatio < 0.06

    when {
      glareOrOverexposed && nextEv > safeMin -> {
        nextEv -= 1
        lastAdjustMs = nowMs
      }

      tooDimWithoutTorch && nextEv < safeMax -> {
        nextEv += 1
        lastAdjustMs = nowMs
      }

      healthyBalance -> {
        val baseline = (if (isTorchActive) -1 else 0).coerceIn(safeMin, safeMax)
        if (nextEv < baseline) {
          nextEv += 1
          lastAdjustMs = nowMs
        } else if (nextEv > baseline) {
          nextEv -= 1
          lastAdjustMs = nowMs
        }
      }
    }

    currentEvSteps = nextEv
    return currentEvSteps
  }

  fun reset() {
    currentEvSteps = 0
    lastAdjustMs = -1L
  }
}
