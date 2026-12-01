package com.lumascan.scanner.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameThrottleTest {

  @Test
  fun `enforces idle interval when no barcode signal burst is active`() {
    val throttle = FrameThrottle(idleIntervalMs = 85L, burstIntervalMs = 45L, burstDurationMs = 1400L)

    assertTrue(throttle.shouldAnalyze(1000L))
    assertFalse(throttle.shouldAnalyze(1040L))
    assertFalse(throttle.shouldAnalyze(1084L))
    assertTrue(throttle.shouldAnalyze(1085L))
    assertFalse(throttle.shouldAnalyze(1130L))
    assertTrue(throttle.shouldAnalyze(1175L))
  }

  @Test
  fun `switches to fast burst interval on barcode edge signal and expires after duration`() {
    val throttle = FrameThrottle(idleIntervalMs = 85L, burstIntervalMs = 45L, burstDurationMs = 1400L)

    assertTrue(throttle.shouldAnalyze(1000L))
    throttle.notifyBarcodeSignal(hasBarcodeEdges = true, nowMs = 1000L)
    assertTrue(throttle.isBurstActive(1020L))

    assertFalse(throttle.shouldAnalyze(1040L))
    assertTrue(throttle.shouldAnalyze(1045L))
    assertTrue(throttle.shouldAnalyze(1090L))
    assertTrue(throttle.shouldAnalyze(2390L))

    assertFalse(throttle.isBurstActive(2401L))
    assertFalse(throttle.shouldAnalyze(2430L))
    assertTrue(throttle.shouldAnalyze(2480L))
  }

  @Test
  fun `clearBurst and reset work deterministically`() {
    val throttle = FrameThrottle(idleIntervalMs = 85L, burstIntervalMs = 45L, burstDurationMs = 1400L)
    assertTrue(throttle.shouldAnalyze(500L))
    throttle.notifyBarcodeSignal(hasBarcodeEdges = true, nowMs = 500L)
    assertTrue(throttle.isBurstActive(510L))

    throttle.clearBurst()
    assertFalse(throttle.isBurstActive(510L))
    assertFalse(throttle.shouldAnalyze(560L))

    throttle.reset()
    assertTrue(throttle.shouldAnalyze(565L))

    throttle.updateIntervals(idleMs = 115L, burstMs = 55L)
    assertFalse(throttle.shouldAnalyze(650L))
    assertTrue(throttle.shouldAnalyze(680L))
  }
}
