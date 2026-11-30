package com.lumascan.scanner.engine

import com.lumascan.scanner.model.FlashMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoFlashControllerTest {

  @Test
  fun `auto flash turns on in dark scene and resists flicker inside hysteresis band`() {
    val controller = AutoFlashController(
      darkThreshold = 55.0,
      brightThreshold = 148.0,
      sampleIntervalMs = 500L,
      switchCooldownMs = 1800L,
      emaAlpha = 0.5,
    )

    // First sample in bright environment -> torch stays OFF
    assertFalse(controller.evaluate(FlashMode.AUTO, rawLuminance = 160.0, nowMs = 1000L))

    // Drop into dark scene over several 500ms intervals until EMA falls <= 55
    var t = 1500L
    var torchOn = false
    repeat(6) {
      torchOn = controller.evaluate(FlashMode.AUTO, rawLuminance = 25.0, nowMs = t)
      t += 500L
    }
    assertTrue("Torch should turn ON in dark lighting", torchOn)

    // Reflected LED raises scene brightness to 112 (above darkThreshold 55, below brightThreshold 148)
    // Torch MUST remain ON with zero flicker
    repeat(8) {
      val active = controller.evaluate(FlashMode.AUTO, rawLuminance = 112.0, nowMs = t)
      assertTrue("Torch should not flicker off inside hysteresis band", active)
      t += 500L
    }

    // Move into strong ambient daylight (luminance 200) -> torch turns OFF once EMA >= 148
    var turnedOff = false
    repeat(8) {
      if (!controller.evaluate(FlashMode.AUTO, rawLuminance = 200.0, nowMs = t)) {
        turnedOff = true
      }
      t += 500L
    }
    assertTrue("Torch should turn OFF in bright daylight", turnedOff)
  }

  @Test
  fun `switch cooldown blocks rapid toggling even on sudden luminance spikes`() {
    val controller = AutoFlashController(
      darkThreshold = 55.0,
      brightThreshold = 148.0,
      sampleIntervalMs = 500L,
      switchCooldownMs = 1800L,
      emaAlpha = 1.0,
    )

    // Turns ON at t = 1000
    assertTrue(controller.evaluate(FlashMode.AUTO, rawLuminance = 30.0, nowMs = 1000L))

    // Sudden bright reflection at t = 1600 (600ms later < 1800ms cooldown) -> stays ON
    assertTrue(controller.evaluate(FlashMode.AUTO, rawLuminance = 220.0, nowMs = 1600L))

    // After cooldown expires at t = 2900ms -> turns OFF
    assertFalse(controller.evaluate(FlashMode.AUTO, rawLuminance = 220.0, nowMs = 2900L))
  }

  @Test
  fun `manual ON and OFF override auto luminance logic`() {
    val controller = AutoFlashController()
    assertTrue(controller.evaluate(FlashMode.ON, rawLuminance = 240.0, nowMs = 100L))
    assertFalse(controller.evaluate(FlashMode.OFF, rawLuminance = 10.0, nowMs = 200L))
  }
}
