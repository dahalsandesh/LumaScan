package com.lumascan.scanner.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoZoomControllerTest {

  @Test
  fun `zooms in when dense barcode edges fail to decode over consecutive frames`() {
    val controller = AutoZoomController(
      minStruggleFrames = 4,
      stepCooldownMs = 1100L,
      manualHoldMs = 8000L,
      idleResetMs = 4500L,
      maxAutoZoomCap = 3.0f,
    )

    var t = 1000L
    // First 3 frames do not jump immediately (avoids jitter)
    repeat(3) {
      assertNull(
        controller.evaluate(
          enabled = true,
          currentZoom = 1.5f,
          minDeviceZoom = 1.0f,
          maxDeviceZoom = 4.0f,
          defaultLaunchZoom = 1.5f,
          edgeEnergy = 24,
          decodedSuccessfully = false,
          nowMs = t,
        ),
      )
      t += 120L
    }

    // 4th consecutive struggle frame triggers smooth auto zoom step up
    val nextZoom = controller.evaluate(
      enabled = true,
      currentZoom = 1.5f,
      minDeviceZoom = 1.0f,
      maxDeviceZoom = 4.0f,
      defaultLaunchZoom = 1.5f,
      edgeEnergy = 24,
      decodedSuccessfully = false,
      nowMs = t,
    )
    assertNotNull(nextZoom)
    assertTrue("Expected zoom > 1.8x, got $nextZoom", (nextZoom ?: 0f) > 1.8f)
  }

  @Test
  fun `respects manual zoom hold window and resets after empty idle period`() {
    val controller = AutoZoomController(
      minStruggleFrames = 3,
      stepCooldownMs = 1000L,
      manualHoldMs = 8000L,
      idleResetMs = 4500L,
    )

    controller.onManualZoom(nowMs = 1000L)
    // Even with persistent edges at 3000ms (< 8000ms hold), auto-zoom must NOT override user
    repeat(5) { idx ->
      assertNull(
        controller.evaluate(
          enabled = true,
          currentZoom = 2.4f,
          minDeviceZoom = 1.0f,
          maxDeviceZoom = 4.0f,
          defaultLaunchZoom = 1.5f,
          edgeEnergy = 30,
          decodedSuccessfully = false,
          nowMs = 2000L + idx * 150L,
        ),
      )
    }

    // After manual hold AND idleResetMs expire on flat empty scene -> resets to launch zoom 1.5x
    val resetZoom = controller.evaluate(
      enabled = true,
      currentZoom = 2.4f,
      minDeviceZoom = 1.0f,
      maxDeviceZoom = 4.0f,
      defaultLaunchZoom = 1.5f,
      edgeEnergy = 2,
      decodedSuccessfully = false,
      nowMs = 15_000L,
    )
    assertEquals(1.5f, resetZoom!!, 0.01f)
  }
}
