package dev.coollauncher.media

import android.media.audiofx.Visualizer
import android.os.SystemClock
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow

/**
 * Turns the phone's mixed audio output into [bandCount] levels between 0 and 1.
 *
 * Uses [Visualizer] on the global output (session 0). Some phones and some DRM-protected
 * apps hand back silence; [isLive] goes false then, and the widget animates on its own.
 */
class AudioBars(val bandCount: Int) {
    private val levels = FloatArray(bandCount)
    @Volatile private var lastSignalAt = 0L
    private var visualizer: Visualizer? = null

    /** true while real audio data is arriving. */
    val isLive: Boolean get() = visualizer != null && SystemClock.elapsedRealtime() - lastSignalAt < 1200

    fun read(into: FloatArray) {
        synchronized(levels) { levels.copyInto(into, endIndex = minOf(into.size, bandCount)) }
    }

    /** Returns false when the visualizer can't be created (no permission, or the device refuses). */
    fun start(): Boolean {
        if (visualizer != null) return true
        return try {
            val v = Visualizer(0)
            v.enabled = false
            v.captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
            v.scalingMode = Visualizer.SCALING_MODE_NORMALIZED
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, rate: Int) = Unit
                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, rate: Int) {
                    if (fft != null) consume(fft)
                }
            }, Visualizer.getMaxCaptureRate(), false, true)
            v.enabled = true
            visualizer = v
            true
        } catch (_: Throwable) {
            stop()
            false
        }
    }

    fun stop() {
        visualizer?.let { v -> runCatching { v.enabled = false }; runCatching { v.release() } }
        visualizer = null
        synchronized(levels) { levels.fill(0f) }
    }

    private fun consume(fft: ByteArray) {
        val bins = fft.size / 2
        // Skip DC; music energy above ~11 kHz is thin, so use the lower 55% of bins.
        val top = (bins * 0.55f).toInt().coerceAtLeast(bandCount + 1)
        var any = false
        synchronized(levels) {
            for (b in 0 until bandCount) {
                // Log-spaced band edges so bass doesn't get one bar and treble twenty.
                val start = (1 + (top - 1) * ((b.toFloat() / bandCount).pow(2f))).toInt()
                val end = (1 + (top - 1) * (((b + 1).toFloat() / bandCount).pow(2f))).toInt().coerceAtLeast(start + 1)
                var sum = 0f
                for (k in start until end) {
                    val re = fft[2 * k].toFloat()
                    val im = fft[2 * k + 1].toFloat()
                    sum += hypot(re, im)
                }
                val mag = sum / (end - start)
                // Treble is quieter; tilt it up a little.
                val tilt = 1f + b.toFloat() / bandCount * 1.2f
                val level = (ln(1f + mag * tilt) / ln(1f + 96f)).coerceIn(0f, 1f)
                levels[b] = level
                if (mag > 0.5f) any = true
            }
        }
        if (any) lastSignalAt = SystemClock.elapsedRealtime()
    }
}
