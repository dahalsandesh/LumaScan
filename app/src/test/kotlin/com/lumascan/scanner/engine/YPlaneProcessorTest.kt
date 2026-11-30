package com.lumascan.scanner.engine

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YPlaneProcessorTest {

  @Test
  fun `computeSensorCropRect produces even dimensions and maps 90deg strip correctly`() {
    val processor = YPlaneProcessor()
    // Typical 1280x720 landscape sensor rotated 90 degrees for portrait screen
    val crop = processor.computeSensorCropRect(
      frameWidth = 1280,
      frameHeight = 720,
      rotationDegrees = 90,
      displayRoi = NormalizedRect.ONE_D_FAST_ROI,
    )

    assertEquals(0, crop.width % 2)
    assertEquals(0, crop.height % 2)
    assertEquals(0, crop.left % 2)
    assertEquals(0, crop.top % 2)
    // Display height strip (31%..69% = 38%) maps along sensor X (1280)
    assertTrue("Expected sensor crop width ~38% of 1280, got ${crop.width}", crop.width in 470..500)
    // Display width (6%..94% = 88%) maps along sensor Y (720)
    assertTrue("Expected sensor crop height ~88% of 720, got ${crop.height}", crop.height in 620..650)
  }

  @Test
  fun `computeSensorCropRect handles all standard rotations within frame bounds`() {
    val processor = YPlaneProcessor()
    for (rot in listOf(0, 90, 180, 270)) {
      val crop = processor.computeSensorCropRect(1280, 720, rot, NormalizedRect.ONE_D_2D_ROI)
      assertTrue(crop.left >= 0 && crop.top >= 0)
      assertTrue(crop.left + crop.width <= 1280)
      assertTrue(crop.top + crop.height <= 720)
      assertEquals(0, crop.width % 2)
      assertEquals(0, crop.height % 2)
    }
  }

  @Test
  fun `processYPlane handles padded rowStride and computes luminance and neutral NV21 chroma`() {
    val processor = YPlaneProcessor()
    val width = 64
    val height = 40
    val rowStride = 80 // padded stride > width
    val buffer = ByteBuffer.allocate(rowStride * height)

    // Fill ROI region with uniform luminance 100
    for (r in 0 until height) {
      for (c in 0 until width) {
        buffer.put(r * rowStride + c, 100.toByte())
      }
    }

    val crop = SensorCropRect(left = 8, top = 4, width = 32, height = 24)
    val result = processor.processYPlane(
      yBuffer = buffer,
      rowStride = rowStride,
      pixelStride = 1,
      crop = crop,
      enhanceContrast = false,
    )

    assertEquals(32, result.width)
    assertEquals(24, result.height)
    val ySize = 32 * 24
    assertEquals(ySize + ySize / 2, result.nv21.size)
    assertEquals(100.0, result.meanLuminance, 0.5)

    // Verify neutral UV chroma bytes (0x80)
    for (i in ySize until result.nv21.size) {
      assertEquals(0x80.toByte(), result.nv21[i])
    }
  }

  @Test
  fun `processYPlane high contrast stretches washed-out barcode luminance while preserving neutral flat frames`() {
    val processor = YPlaneProcessor()
    val width = 64
    val height = 32
    val washedOutBuffer = ByteBuffer.allocate(width * height)

    // Alternating low-contrast gray bars (90) and off-white paper (140)
    for (r in 0 until height) {
      for (c in 0 until width) {
        val valByte = if ((c / 4) % 2 == 0) 90 else 140
        washedOutBuffer.put(r * width + c, valByte.toByte())
      }
    }

    val crop = SensorCropRect(0, 0, width, height)
    val stretched = processor.processYPlane(
      yBuffer = washedOutBuffer,
      rowStride = width,
      pixelStride = 1,
      crop = crop,
      enhanceContrast = true,
    )

    val darkBar = stretched.nv21[0].toInt() and 0xFF
    val lightSpace = stretched.nv21[4].toInt() and 0xFF
    assertTrue("Expected dark bar stretched near 0, got $darkBar", darkBar < 15)
    assertTrue("Expected light paper stretched near 255, got $lightSpace", lightSpace > 240)

    // Flat blank frame should NOT be stretched into noise
    val flatBuffer = ByteBuffer.allocate(width * height)
    for (i in 0 until width * height) {
      flatBuffer.put(i, 120.toByte())
    }
    val flatResult = processor.processYPlane(
      yBuffer = flatBuffer,
      rowStride = width,
      pixelStride = 1,
      crop = crop,
      enhanceContrast = true,
    )
    assertEquals(120, flatResult.nv21[0].toInt() and 0xFF)
  }
}
