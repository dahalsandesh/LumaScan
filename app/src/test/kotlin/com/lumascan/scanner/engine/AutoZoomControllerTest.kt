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
      stepCooldownMs = 1000L,
      manualHoldMs = 8000L,
      postDecodeResetMs = 950L,
      idleResetMs = 1100L,
      maxAutoZoomCap = 2.8f,
    )

    var t = 1000L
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
  fun `resets zoom back to baseline shortly after decoding while zoomed`() {
    val controller = AutoZoomController(
      minStruggleFrames = 4,
      stepCooldownMs = 1000L,
      manualHoldMs = 8000L,
      postDecodeResetMs = 950L,
      idleResetMs = 1100L,
    )

    // Barcode decoded while zoomed at 2.4x
    assertNull(
      controller.evaluate(
        enabled = true,
        currentZoom = 2.4f,
        minDeviceZoom = 1.0f,
        maxDeviceZoom = 4.0f,
        defaultLaunchZoom = 1.5f,
        edgeEnergy = 22,
        decodedSuccessfully = true,
        nowMs = 5000L,
      ),
    )

    // Within 200ms holds momentarily
    assertNull(
      controller.evaluate(
        enabled = true,
        currentZoom = 2.4f,
        minDeviceZoom = 1.0f,
        maxDeviceZoom = 4.0f,
        defaultLaunchZoom = 1.5f,
        edgeEnergy = 22,
        decodedSuccessfully = false,
        nowMs = 5200L,
      ),
    )

    // Once postDecodeResetMs elapses, resets cleanly back to 1.5x for the next product
    val resetZoom = controller.evaluate(
      enabled = true,
      currentZoom = 2.4f,
      minDeviceZoom = 1.0f,
      maxDeviceZoom = 4.0f,
      defaultLaunchZoom = 1.5f,
      edgeEnergy = 20,
      decodedSuccessfully = false,
      nowMs = 6000L,
    )
    assertEquals(1.5f, resetZoom!!, 0.01f)
  }

  @Test
  fun `respects manual zoom hold window and resets after empty idle period`() {
    val controller = AutoZoomController(
      minStruggleFrames = 3,
      stepCooldownMs = 1000L,
      manualHoldMs = 8000L,
      postDecodeResetMs = 950L,
      idleResetMs = 1100L,
    )

    controller.onManualZoom(nowMs = 1000L)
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

    val resetZoom = controller.evaluate(
      enabled = true,
      currentZoom = 2.4f,
      minDeviceZoom = 1.0f,
      maxDeviceZoom = 4.0f,
      defaultLaunchZoom = 1.5f,
      edgeEnergy = 2,
      decodedSuccessfully = false,
      nowMs = 12_000L,
    )
    assertEquals(1.5f, resetZoom!!, 0.01f)
  }
}
