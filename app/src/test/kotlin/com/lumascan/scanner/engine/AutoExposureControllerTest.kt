package com.lumascan.scanner.engine

import com.lumascan.scanner.model.EvMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoExposureControllerTest {

  @Test
  fun `drops EV steps when glossy label causes highlight clipping or torch glare`() {
    val controller = AutoExposureController(adjustCooldownMs = 900L)

    // Highlight clipping under LED torch -> should step EV negative
    val step1 = controller.evaluate(
      evMode = EvMode.AUTO,
      manualEvSteps = 0,
      meanLuminance = 165.0,
      clippedHighlightRatio = 0.18,
      isTorchActive = true,
      minEv = -6,
      maxEv = 6,
      nowMs = 1000L,
    )
    assertEquals(-1, step1)

    // Within cooldown -> holds -1 without oscillating
    val held = controller.evaluate(
      evMode = EvMode.AUTO,
      manualEvSteps = 0,
      meanLuminance = 170.0,
      clippedHighlightRatio = 0.20,
      isTorchActive = true,
      minEv = -6,
      maxEv = 6,
      nowMs = 1400L,
    )
    assertEquals(-1, held)

    // After cooldown expires, still glaring -> drops further to -2
    val step2 = controller.evaluate(
      evMode = EvMode.AUTO,
      manualEvSteps = 0,
      meanLuminance = 160.0,
      clippedHighlightRatio = 0.15,
      isTorchActive = true,
      minEv = -6,
      maxEv = 6,
      nowMs = 2000L,
    )
    assertEquals(-2, step2)
  }

  @Test
  fun `lifts EV slightly in dim scenes when torch is off and respects manual override`() {
    val controller = AutoExposureController(adjustCooldownMs = 900L)

    val lifted = controller.evaluate(
      evMode = EvMode.AUTO,
      manualEvSteps = 0,
      meanLuminance = 35.0,
      clippedHighlightRatio = 0.0,
      isTorchActive = false,
      minEv = -4,
      maxEv = 4,
      nowMs = 1000L,
    )
    assertTrue("Expected positive EV in dim scene without torch, got $lifted", lifted > 0)

    val manual = controller.evaluate(
      evMode = EvMode.MANUAL,
      manualEvSteps = -3,
      meanLuminance = 35.0,
      clippedHighlightRatio = 0.0,
      isTorchActive = false,
      minEv = -4,
      maxEv = 4,
      nowMs = 1200L,
    )
    assertEquals(-3, manual)

    controller.resetToBaseline(isTorchActive = false, minEv = -4, maxEv = 4)
    assertEquals(0, controller.currentEvSteps)
  }
}
