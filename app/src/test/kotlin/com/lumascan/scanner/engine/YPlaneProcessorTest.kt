package com.lumascan.scanner.engine

import com.lumascan.scanner.model.ContrastMode
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YPlaneProcessorTest {

  @Test
  fun `computeSensorCropRect produces even dimensions and maps 90deg strip correctly`() {
    val processor = YPlaneProcessor()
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
    assertTrue("Expected sensor crop width ~38% of 1280, got ${crop.width}", crop.width in 470..500)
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
    val rowStride = 80
    val buffer = ByteBuffer.allocate(rowStride * height)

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
      contrastMode = ContrastMode.OFF,
    )

    assertEquals(32, result.width)
    assertEquals(24, result.height)
    val ySize = 32 * 24
    assertEquals(ySize + ySize / 2, result.nv21.size)
    assertEquals(100.0, result.meanLuminance, 0.5)
    assertFalse(result.contrastApplied)

    for (i in ySize until result.nv21.size) {
      assertEquals(0x80.toByte(), result.nv21[i])
    }
  }

  @Test
  fun `auto contrast stretches dim blue-on-black barcode and bypasses already crisp scenes`() {
    val processor = YPlaneProcessor()
    val width = 64
    val height = 32

    // Simulate very low-contrast dark blue-on-black bars (Y=25 vs Y=62 -> dynamic range 37)
    val dimBlueBlack = ByteBuffer.allocate(width * height)
    for (r in 0 until height) {
      for (c in 0 until width) {
        val valByte = if ((c / 2) % 2 == 0) 25 else 62
        dimBlueBlack.put(r * width + c, valByte.toByte())
      }
    }

    val crop = SensorCropRect(0, 0, width, height)
    val autoStretched = processor.processYPlane(
      yBuffer = dimBlueBlack,
      rowStride = width,
      pixelStride = 1,
      crop = crop,
      contrastMode = ContrastMode.AUTO,
    )

    assertTrue("Auto mode must stretch low-DR dim barcode", autoStretched.contrastApplied)
    assertTrue("Strong gain expected for DR<65", autoStretched.contrastGain >= 1.30f)
    val darkBar = autoStretched.nv21[0].toInt() and 0xFF
    val lightSpace = autoStretched.nv21[2].toInt() and 0xFF
    assertTrue("Expected dark bar near 0, got $darkBar", darkBar < 15)
    assertTrue("Expected light bar near 255, got $lightSpace", lightSpace > 240)
    assertTrue("Expected high center edge energy on bars, got ${autoStretched.centerEdgeEnergy}", autoStretched.centerEdgeEnergy >= 14)

    // Crisp black-on-white scene (Y=15 vs Y=230 -> DR 215): AUTO skips extra stretch to save CPU
    val crispBars = ByteBuffer.allocate(width * height)
    for (r in 0 until height) {
      for (c in 0 until width) {
        val valByte = if ((c / 4) % 2 == 0) 15 else 230
        crispBars.put(r * width + c, valByte.toByte())
      }
    }
    val crispResult = processor.processYPlane(
      yBuffer = crispBars,
      rowStride = width,
      pixelStride = 1,
      crop = crop,
      contrastMode = ContrastMode.AUTO,
    )
    assertFalse("AUTO should skip stretching already crisp high-DR frame", crispResult.contrastApplied)

    // Indoor matte label (Y=70 vs Y=148 -> DR=78, mean=109): normal pass stays raw, rescue pass stretches
    val matteBars = ByteBuffer.allocate(width * height)
    for (r in 0 until height) {
      for (c in 0 until width) {
        val valByte = if ((c / 4) % 2 == 0) 70 else 148
        matteBars.put(r * width + c, valByte.toByte())
      }
    }
    val normalMatte = processor.processYPlane(
      yBuffer = matteBars,
      rowStride = width,
      pixelStride = 1,
      crop = crop,
      contrastMode = ContrastMode.AUTO,
      rescueContrastActive = false,
    )
    assertFalse("Normal pass must preserve raw luminance for crisp ML Kit decode", normalMatte.contrastApplied)

    val rescueMatte = processor.processYPlane(
      yBuffer = matteBars,
      rowStride = width,
      pixelStride = 1,
      crop = crop,
      contrastMode = ContrastMode.AUTO,
      rescueContrastActive = true,
    )
    assertTrue("Rescue pass should enhance stubborn matte label", rescueMatte.contrastApplied)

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
      contrastMode = ContrastMode.FORCE_HIGH,
    )
    assertFalse(flatResult.contrastApplied)
    assertEquals(120, flatResult.nv21[0].toInt() and 0xFF)
  }

  @Test
  fun `processYPlane supports inverted luminance rescue and detects off-center 3-band barcode edges`() {
    val processor = YPlaneProcessor()
    val width = 64
    val height = 48
    val buf = ByteBuffer.allocate(width * height)
    for (r in 0 until height) {
      for (c in 0 until width) {
        // Place bars only in bottom third band (~2/3 height); middle row stays blank 180
        val valByte = if (r >= (height * 2) / 3 - 2 && (c / 2) % 2 == 0) 20 else 210
        buf.put(r * width + c, valByte.toByte())
      }
    }
    val crop = SensorCropRect(0, 0, width, height)
    val normal = processor.processYPlane(buf, width, 1, crop, contrastMode = ContrastMode.AUTO)
    assertTrue("Expected bottom-band edge energy >= 14, got ${normal.centerEdgeEnergy}", normal.centerEdgeEnergy >= 14)

    val inverted = processor.processYPlane(
      buf,
      width,
      1,
      crop,
      contrastMode = ContrastMode.AUTO,
      invertLuminance = true,
    )
    assertTrue(inverted.contrastApplied)
    // Light background (210) becomes dark (~45) for inverted white-on-black barcode reads
    assertTrue((inverted.nv21[0].toInt() and 0xFF) < 60)
  }
}
