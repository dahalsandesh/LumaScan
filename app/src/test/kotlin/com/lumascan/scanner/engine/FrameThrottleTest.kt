package com.lumascan.scanner.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameThrottleTest {

  @Test
  fun `enforces idle interval when no barcode signal burst is active`() {
    val throttle = FrameThrottle(idleIntervalMs = 125L, burstIntervalMs = 48L, burstDurationMs = 1500L)

    assertTrue(throttle.shouldAnalyze(1000L))
    assertFalse(throttle.shouldAnalyze(1040L))
    assertFalse(throttle.shouldAnalyze(1124L))
    assertTrue(throttle.shouldAnalyze(1125L))
    assertFalse(throttle.shouldAnalyze(1190L))
    assertTrue(throttle.shouldAnalyze(1260L))
  }

  @Test
  fun `switches to fast burst interval on barcode edge signal and expires after duration`() {
    val throttle = FrameThrottle(idleIntervalMs = 125L, burstIntervalMs = 48L, burstDurationMs = 1500L)

    assertTrue(throttle.shouldAnalyze(1000L))
    throttle.notifyBarcodeSignal(hasBarcodeEdges = true, nowMs = 1000L)
    assertTrue(throttle.isBurstActive(1020L))

    assertFalse(throttle.shouldAnalyze(1040L))
    assertTrue(throttle.shouldAnalyze(1048L))
    assertTrue(throttle.shouldAnalyze(1096L))
    assertTrue(throttle.shouldAnalyze(2490L))

    assertFalse(throttle.isBurstActive(2501L))
    assertFalse(throttle.shouldAnalyze(2540L))
    assertTrue(throttle.shouldAnalyze(2615L))
  }

  @Test
  fun `clearBurst and reset work deterministically`() {
    val throttle = FrameThrottle(idleIntervalMs = 125L, burstIntervalMs = 48L, burstDurationMs = 1500L)
    assertTrue(throttle.shouldAnalyze(500L))
    throttle.notifyBarcodeSignal(hasBarcodeEdges = true, nowMs = 500L)
    assertTrue(throttle.isBurstActive(510L))

    throttle.clearBurst()
    assertFalse(throttle.isBurstActive(510L))
    assertFalse(throttle.shouldAnalyze(560L))

    throttle.reset()
    assertTrue(throttle.shouldAnalyze(565L))
  }
}
