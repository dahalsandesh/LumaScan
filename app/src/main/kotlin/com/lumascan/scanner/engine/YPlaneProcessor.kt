package com.lumascan.scanner.engine

import java.nio.ByteBuffer
import java.util.Arrays
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Normalized display-space ROI bounds in [0f..1f].
 */
data class NormalizedRect(
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
) {
  companion object {
    // Middle ~38% horizontal strip for ultra-fast retail 1D barcode scanning
    val ONE_D_FAST_ROI = NormalizedRect(left = 0.06f, top = 0.31f, right = 0.94f, bottom = 0.69f)

    // Centered square-ish window for mixed 1D + 2D QR/DataMatrix scanning
    val ONE_D_2D_ROI = NormalizedRect(left = 0.14f, top = 0.25f, right = 0.86f, bottom = 0.75f)
  }
}

/**
 * Even-aligned sensor crop rectangle in raw YUV buffer coordinates.
 */
data class SensorCropRect(
  val left: Int,
  val top: Int,
  val width: Int,
  val height: Int,
)

data class ProcessedFrame(
  val nv21: ByteArray,
  val width: Int,
  val height: Int,
  val meanLuminance: Double,
)

/**
 * Extracts and crops raw Y (luminance) planes into grayscale NV21 buffers with optional
 * percentile histogram contrast stretching, avoiding expensive RGB conversions.
 *
 * Designed for single-thread analyzer usage with reusable scratch buffers to minimize GC churn.
 */
class YPlaneProcessor {
  private var nv21Buffer = ByteArray(0)
  private val histogram = IntArray(256)
  private val lut = ByteArray(256)

  fun computeSensorCropRect(
    frameWidth: Int,
    frameHeight: Int,
    rotationDegrees: Int,
    displayRoi: NormalizedRect,
  ): SensorCropRect {
    require(frameWidth >= 32 && frameHeight >= 32) {
      "Frame dimensions too small: ${frameWidth}x$frameHeight"
    }

    val dl = displayRoi.left.coerceIn(0f, 1f)
    val dt = displayRoi.top.coerceIn(0f, 1f)
    val dr = displayRoi.right.coerceIn(dl, 1f)
    val db = displayRoi.bottom.coerceIn(dt, 1f)

    val normRotation = ((rotationDegrees % 360) + 360) % 360
    val bl: Float
    val bt: Float
    val br: Float
    val bb: Float
    when (normRotation) {
      90 -> {
        bl = dt; bt = 1f - dr; br = db; bb = 1f - dl
      }
      180 -> {
        bl = 1f - dr; bt = 1f - db; br = 1f - dl; bb = 1f - dt
      }
      270 -> {
        bl = 1f - db; bt = dl; br = 1f - dt; bb = dr
      }
      else -> {
        bl = dl; bt = dt; br = dr; bb = db
      }
    }

    val rawLeft = (bl * frameWidth).roundToInt().coerceIn(0, frameWidth - 32) and 1.inv()
    val rawTop = (bt * frameHeight).roundToInt().coerceIn(0, frameHeight - 32) and 1.inv()
    val rawRight = (br * frameWidth).roundToInt().coerceIn(rawLeft + 32, frameWidth)
    val rawBottom = (bb * frameHeight).roundToInt().coerceIn(rawTop + 32, frameHeight)

    val cropWidth = ((rawRight - rawLeft) and 1.inv()).coerceAtLeast(32).coerceAtMost(frameWidth - rawLeft)
    val cropHeight = ((rawBottom - rawTop) and 1.inv()).coerceAtLeast(32).coerceAtMost(frameHeight - rawTop)

    return SensorCropRect(
      left = rawLeft,
      top = rawTop,
      width = cropWidth and 1.inv(),
      height = cropHeight and 1.inv(),
    )
  }

  fun processYPlane(
    yBuffer: ByteBuffer,
    rowStride: Int,
    pixelStride: Int,
    crop: SensorCropRect,
    enhanceContrast: Boolean,
  ): ProcessedFrame {
    val cropW = crop.width
    val cropH = crop.height
    val ySize = cropW * cropH
    val totalSize = ySize + (ySize / 2)

    if (nv21Buffer.size != totalSize) {
      nv21Buffer = ByteArray(totalSize)
      Arrays.fill(nv21Buffer, ySize, totalSize, NEUTRAL_CHROMA)
    } else {
      // Ensure neutral UV chroma stays 0x80
      Arrays.fill(nv21Buffer, ySize, totalSize, NEUTRAL_CHROMA)
    }

    if (enhanceContrast) {
      Arrays.fill(histogram, 0)
    }

    var luminanceSum = 0L
    var luminanceCount = 0
    var histSampleCount = 0
    var outIdx = 0

    if (pixelStride == 1) {
      for (row in 0 until cropH) {
        val srcRowOffset = (crop.top + row) * rowStride + crop.left
        val sampleRowForLuma = (row and 3) == 0
        val sampleRowForHist = enhanceContrast && (row and 1) == 0

        for (col in 0 until cropW) {
          val yUnsigned = yBuffer.get(srcRowOffset + col).toInt() and 0xFF
          nv21Buffer[outIdx++] = yUnsigned.toByte()

          if (sampleRowForLuma && (col and 3) == 0) {
            luminanceSum += yUnsigned
            luminanceCount++
          }
          if (sampleRowForHist && (col and 1) == 0) {
            histogram[yUnsigned]++
            histSampleCount++
          }
        }
      }
    } else {
      for (row in 0 until cropH) {
        val srcRowStart = (crop.top + row) * rowStride + crop.left * pixelStride
        val sampleRowForLuma = (row and 3) == 0
        val sampleRowForHist = enhanceContrast && (row and 1) == 0

        for (col in 0 until cropW) {
          val yUnsigned = yBuffer.get(srcRowStart + col * pixelStride).toInt() and 0xFF
          nv21Buffer[outIdx++] = yUnsigned.toByte()

          if (sampleRowForLuma && (col and 3) == 0) {
            luminanceSum += yUnsigned
            luminanceCount++
          }
          if (sampleRowForHist && (col and 1) == 0) {
            histogram[yUnsigned]++
            histSampleCount++
          }
        }
      }
    }

    val meanLuminance = if (luminanceCount > 0) {
      luminanceSum.toDouble() / luminanceCount.toDouble()
    } else {
      128.0
    }

    if (enhanceContrast && histSampleCount > 0) {
      applyContrastStretch(ySize = ySize, totalHistSamples = histSampleCount)
    }

    return ProcessedFrame(
      nv21 = nv21Buffer,
      width = cropW,
      height = cropH,
      meanLuminance = meanLuminance,
    )
  }

  private fun applyContrastStretch(ySize: Int, totalHistSamples: Int) {
    val lowTarget = (totalHistSamples * 0.02).toInt()
    val highTarget = (totalHistSamples * 0.98).toInt()

    var cumulative = 0
    var lowClip = 0
    var highClip = 255
    var foundLow = false

    for (bin in 0..255) {
      cumulative += histogram[bin]
      if (!foundLow && cumulative >= lowTarget) {
        lowClip = bin
        foundLow = true
      }
      if (cumulative >= highTarget) {
        highClip = bin
        break
      }
    }

    val span = highClip - lowClip
    if (span < MIN_STRETCH_SPAN) {
      return
    }

    val invSpan = 255.0f / span.toFloat()
    for (v in 0..255) {
      val linear = ((v - lowClip) * invSpan).coerceIn(0f, 255f)
      // Gentle S-boost around midpoint 128 to sharpen dark bars vs bright paper
      val boosted = (128f + (linear - 128f) * CONTRAST_BOOST).roundToInt().coerceIn(0, 255)
      lut[v] = boosted.toByte()
    }

    for (i in 0 until ySize) {
      nv21Buffer[i] = lut[nv21Buffer[i].toInt() and 0xFF]
    }
  }

  companion object {
    private const val NEUTRAL_CHROMA = 0x80.toByte()
    private const val MIN_STRETCH_SPAN = 18
    private const val CONTRAST_BOOST = 1.15f
  }
}
