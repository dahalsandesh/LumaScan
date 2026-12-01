package com.lumascan.scanner.engine

import com.lumascan.scanner.model.ContrastMode
import java.nio.ByteBuffer
import java.util.Arrays
import kotlin.math.abs
import kotlin.math.max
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

    // Wide centered box for 1D-Priority & 1D+2D (preserves quiet zones for wide retail barcodes)
    val ONE_D_2D_ROI = NormalizedRect(left = 0.07f, top = 0.24f, right = 0.93f, bottom = 0.76f)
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
  val dynamicRange: Int,
  val clippedHighlightRatio: Double,
  val centerEdgeEnergy: Int,
  val contrastApplied: Boolean,
  val contrastGain: Float,
)

/**
 * Extracts and crops raw Y (luminance) planes into grayscale NV21 buffers with v0.1.0-speed
 * unaltered raw luminance on crisp scenes, escalating cleanly to percentile contrast rescue
 * only for dim/faded/blue-on-black barcodes. Zero per-frame heap allocations in steady state.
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
    contrastMode: ContrastMode = ContrastMode.AUTO,
    rescueContrastActive: Boolean = false,
    invertLuminance: Boolean = false,
  ): ProcessedFrame {
    val cropW = crop.width
    val cropH = crop.height
    val ySize = cropW * cropH
    val totalSize = ySize + (ySize / 2)

    if (nv21Buffer.size != totalSize) {
      nv21Buffer = ByteArray(totalSize)
    }
    Arrays.fill(nv21Buffer, ySize, totalSize, NEUTRAL_CHROMA)
    Arrays.fill(histogram, 0)

    var luminanceSum = 0L
    var sampleCount = 0
    var clippedCount = 0
    var outIdx = 0

    if (pixelStride == 1) {
      for (row in 0 until cropH) {
        val srcRowOffset = (crop.top + row) * rowStride + crop.left
        val sampleRow = (row and 1) == 0

        for (col in 0 until cropW) {
          val yUnsigned = yBuffer.get(srcRowOffset + col).toInt() and 0xFF
          nv21Buffer[outIdx++] = yUnsigned.toByte()

          if (sampleRow && (col and 1) == 0) {
            histogram[yUnsigned]++
            luminanceSum += yUnsigned
            sampleCount++
            if (yUnsigned >= HIGHLIGHT_CLIP_THRESHOLD) {
              clippedCount++
            }
          }
        }
      }
    } else {
      for (row in 0 until cropH) {
        val srcRowStart = (crop.top + row) * rowStride + crop.left * pixelStride
        val sampleRow = (row and 1) == 0

        for (col in 0 until cropW) {
          val yUnsigned = yBuffer.get(srcRowStart + col * pixelStride).toInt() and 0xFF
          nv21Buffer[outIdx++] = yUnsigned.toByte()

          if (sampleRow && (col and 1) == 0) {
            histogram[yUnsigned]++
            luminanceSum += yUnsigned
            sampleCount++
            if (yUnsigned >= HIGHLIGHT_CLIP_THRESHOLD) {
              clippedCount++
            }
          }
        }
      }
    }

    val meanLuminance = if (sampleCount > 0) {
      luminanceSum.toDouble() / sampleCount.toDouble()
    } else {
      128.0
    }
    val clippedRatio = if (sampleCount > 0) {
      clippedCount.toDouble() / sampleCount.toDouble()
    } else {
      0.0
    }

    var p02 = 0
    var p05 = 0
    var p95 = 255
    var p98 = 255
    if (sampleCount > 0) {
      val t02 = (sampleCount * 0.02).toInt()
      val t05 = (sampleCount * 0.05).toInt()
      val t95 = (sampleCount * 0.95).toInt()
      val t98 = (sampleCount * 0.98).toInt()
      var cumulative = 0
      var got02 = false
      var got05 = false
      var got95 = false

      for (bin in 0..255) {
        cumulative += histogram[bin]
        if (!got02 && cumulative >= t02) {
          p02 = bin; got02 = true
        }
        if (!got05 && cumulative >= t05) {
          p05 = bin; got05 = true
        }
        if (!got95 && cumulative >= t95) {
          p95 = bin; got95 = true
        }
        if (cumulative >= t98) {
          p98 = bin
          break
        }
      }
    }

    val dynamicRange = (p95 - p05).coerceAtLeast(0)

    // Keep raw Y-plane fast path untouched on normal frames; rescue only flat dark prints or failing scenes
    val stretchGain = when (contrastMode) {
      ContrastMode.OFF -> 0f
      ContrastMode.FORCE_HIGH -> 1.25f
      ContrastMode.AUTO -> when {
        dynamicRange < 50 && meanLuminance < 85.0 -> 1.32f
        rescueContrastActive && (dynamicRange < 88 || meanLuminance < 72.0) -> 1.20f
        else -> 0f
      }
    }

    var contrastApplied = false
    if (stretchGain > 0f) {
      contrastApplied = applyContrastStretch(
        ySize = ySize,
        lowClip = p02,
        highClip = p98,
        boostGain = stretchGain,
        invertOutput = invertLuminance,
      )
    } else if (invertLuminance) {
      for (i in 0 until ySize) {
        nv21Buffer[i] = (255 - (nv21Buffer[i].toInt() and 0xFF)).toByte()
      }
      contrastApplied = true
    }

    val centerEdgeEnergy = measureCenterEdgeEnergy(cropW, cropH)

    return ProcessedFrame(
      nv21 = nv21Buffer,
      width = cropW,
      height = cropH,
      meanLuminance = meanLuminance,
      dynamicRange = dynamicRange,
      clippedHighlightRatio = clippedRatio,
      centerEdgeEnergy = centerEdgeEnergy,
      contrastApplied = contrastApplied,
      contrastGain = if (contrastApplied) stretchGain else 1.0f,
    )
  }

  private fun applyContrastStretch(
    ySize: Int,
    lowClip: Int,
    highClip: Int,
    boostGain: Float,
    invertOutput: Boolean = false,
  ): Boolean {
    val span = highClip - lowClip
    if (span < MIN_STRETCH_SPAN) {
      return false
    }

    val invSpan = 255.0f / span.toFloat()
    for (v in 0..255) {
      val linear = ((v - lowClip) * invSpan).coerceIn(0f, 255f)
      val boosted = (128f + (linear - 128f) * boostGain).roundToInt().coerceIn(0, 255)
      lut[v] = (if (invertOutput) 255 - boosted else boosted).toByte()
    }

    for (i in 0 until ySize) {
      nv21Buffer[i] = lut[nv21Buffer[i].toInt() and 0xFF]
    }
    return true
  }

  private fun measureCenterEdgeEnergy(width: Int, height: Int): Int {
    if (width < 12 || height < 12) return 0
    var maxHorizEdges = 0
    for (rowIdx in intArrayOf(height / 3, height / 2, (height * 2) / 3)) {
      var horizEdges = 0
      val rowBase = rowIdx * width
      var c = 2
      while (c < width) {
        val a = nv21Buffer[rowBase + c].toInt() and 0xFF
        val b = nv21Buffer[rowBase + c - 2].toInt() and 0xFF
        if (abs(a - b) >= EDGE_DELTA_THRESHOLD) {
          horizEdges++
        }
        c += 2
      }
      if (horizEdges > maxHorizEdges) {
        maxHorizEdges = horizEdges
      }
    }

    var vertEdges = 0
    val midCol = width / 2
    var r = 2
    while (r < height) {
      val a = nv21Buffer[r * width + midCol].toInt() and 0xFF
      val b = nv21Buffer[(r - 2) * width + midCol].toInt() and 0xFF
      if (abs(a - b) >= EDGE_DELTA_THRESHOLD) {
        vertEdges++
      }
      r += 2
    }

    return max(maxHorizEdges, vertEdges)
  }

  companion object {
    private const val NEUTRAL_CHROMA = 0x80.toByte()
    private const val MIN_STRETCH_SPAN = 18
    private const val HIGHLIGHT_CLIP_THRESHOLD = 245
    private const val EDGE_DELTA_THRESHOLD = 26
  }
}
