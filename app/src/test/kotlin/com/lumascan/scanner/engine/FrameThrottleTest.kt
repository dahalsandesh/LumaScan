package com.lumascan.scanner.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameThrottleTest {

  @Test
  fun `enforces 100ms minimum interval for 8-10 FPS throttling`() {
    val throttle = FrameThrottle(minIntervalMs = 100L)

    assertTrue(throttle.shouldAnalyze(1000L))
    assertFalse(throttle.shouldAnalyze(1033L))
    assertFalse(throttle.shouldAnalyze(1066L))
    assertFalse(throttle.shouldAnalyze(1099L))
    assertTrue(throttle.shouldAnalyze(1100L))
    assertFalse(throttle.shouldAnalyze(1150L))
    assertTrue(throttle.shouldAnalyze(1205L))
  }

  @Test
  fun `reset allows immediate next frame`() {
    val throttle = FrameThrottle(minIntervalMs = 100L)
    assertTrue(throttle.shouldAnalyze(500L))
    assertFalse(throttle.shouldAnalyze(520L))

    throttle.reset()
    assertTrue(throttle.shouldAnalyze(530L))
  }
}
