package com.lumascan.scanner.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Low-latency hardware-style POS beep (pre-synthesized PCM via AudioTrack) + crisp haptic pulse.
 */
class ScanFeedbackManager(
  context: Context,
) {
  private val appContext = context.applicationContext
  private val audioExecutor = Executors.newSingleThreadExecutor()
  private val pcmSamples: ShortArray = synthesizeScannerBeep()

  @Volatile
  private var audioTrack: AudioTrack? = createStaticTrack(pcmSamples)

  private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
    vm?.defaultVibrator
  } else {
    @Suppress("DEPRECATION")
    appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
  }

  fun triggerScanFeedback(beep: Boolean, vibrate: Boolean) {
    if (beep) {
      audioExecutor.execute { playBeepSafe() }
    }
    if (vibrate) {
      vibrateSafe()
    }
  }

  fun release() {
    runCatching { audioTrack?.release() }
    audioTrack = null
    audioExecutor.shutdownNow()
  }

  private fun playBeepSafe() {
    runCatching {
      val track = audioTrack ?: createStaticTrack(pcmSamples)?.also { audioTrack = it } ?: return
      if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
        track.stop()
      }
      track.reloadStaticData()
      track.play()
    }
  }

  private fun vibrateSafe() {
    runCatching {
      val vib = vibrator ?: return
      if (!vib.hasVibrator()) return
      vib.vibrate(VibrationEffect.createOneShot(32L, VibrationEffect.DEFAULT_AMPLITUDE))
    }
  }

  private fun createStaticTrack(samples: ShortArray): AudioTrack? = runCatching {
    val bufferBytes = samples.size * 2
    AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build(),
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(SAMPLE_RATE_HZ)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build(),
      )
      .setBufferSizeInBytes(bufferBytes)
      .setTransferMode(AudioTrack.MODE_STATIC)
      .build()
      .apply {
        write(samples, 0, samples.size)
      }
  }.getOrNull()

  private fun synthesizeScannerBeep(): ShortArray {
    // Crisp 68ms two-step retail scanner chirp (2480 Hz -> 3120 Hz) with click-free envelope
    val totalSamples = (SAMPLE_RATE_HZ * 0.068).toInt()
    val splitSample = (SAMPLE_RATE_HZ * 0.032).toInt()
    val fadeSamples = (SAMPLE_RATE_HZ * 0.005).toInt()
    val out = ShortArray(totalSamples)
    var phase = 0.0

    for (i in 0 until totalSamples) {
      val freq = if (i < splitSample) 2480.0 else 3120.0
      phase += 2.0 * PI * freq / SAMPLE_RATE_HZ

      val env = when {
        i < fadeSamples -> i.toDouble() / fadeSamples
        i > totalSamples - fadeSamples -> (totalSamples - i).toDouble() / fadeSamples
        else -> 1.0
      }.coerceIn(0.0, 1.0)

      val sample = sin(phase) * env * 0.58 * Short.MAX_VALUE
      out[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return out
  }

  companion object {
    private const val SAMPLE_RATE_HZ = 44_100
  }
}
