package dev.coollauncher.ui.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.coollauncher.media.AudioBars
import dev.coollauncher.ui.neon.RETRO_FRAME_MS
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * Rounded bars that rise and fall with the music.
 * Real levels come from [source] when it's live; otherwise, while playing,
 * a beat-shaped pattern keeps the bars moving so the card never looks frozen.
 */
@Composable
fun BarVisualizer(
    source: AudioBars,
    isPlaying: Boolean,
    low: Color,
    high: Color,
    modifier: Modifier = Modifier,
    /** > 0 draws each bar as a stack of this many LED cells (the Neon look). */
    segments: Int = 0,
    /** Colour of the peak-hold cell in segmented mode. */
    peak: Color = high,
) {
    val n = source.bandCount
    val shown = remember(n) { FloatArray(n) { RESTING } }
    val target = remember(n) { FloatArray(n) }
    val peaks = remember(n) { FloatArray(n) }
    var frame by remember { mutableLongStateOf(0L) }
    val playing by rememberUpdatedState(isPlaying)

    LaunchedEffect(source) {
        val startNs = withFrameNanos { it }
        var settledFrames = 0
        while (true) {
            // 24 a second, like the city. The frame wait after it is what stops the bars behind other apps.
            delay(RETRO_FRAME_MS - 8)
            withFrameNanos { ns ->
                val t = (ns - startNs) / 1_000_000_000f
                when {
                    playing && source.isLive -> source.read(target)
                    playing -> synthetic(target, t)
                    else -> target.fill(RESTING)
                }
                var moving = false
                for (i in 0 until n) {
                    val goal = target[i].coerceIn(RESTING, 1f)
                    // Fast attack, slow release: the way level meters feel right.
                    val k = if (goal > shown[i]) 0.98f else 0.53f
                    shown[i] += (goal - shown[i]) * k
                    if (abs(goal - shown[i]) > 0.002f) moving = true
                    peaks[i] = if (shown[i] > peaks[i]) shown[i] else (peaks[i] - 0.03f).coerceAtLeast(shown[i])
                    if (peaks[i] - shown[i] > 0.002f) moving = true
                }
                settledFrames = if (moving) 0 else settledFrames + 1
                // Stop redrawing once paused bars have settled.
                if (settledFrames < 3) frame = ns
            }
            // Paused and flat: no more frames until the music starts again.
            if (settledFrames > 3 && !playing) { snapshotFlow { playing }.first { it }; settledFrames = 0 }
        }
    }

    if (segments > 0) {
        // Every cell lit, painted once; each bar then shows its share of that picture. 28 copies from
        // one image instead of some 200 separate cells, 24 times a second.
        Spacer(modifier.graphicsLayer().drawWithCache {
            val gapX = size.width / n * 0.28f
            val w = (size.width - gapX * (n - 1)) / n
            val gapY = 2.dp.toPx()
            val cellH = (size.height - gapY * (segments - 1)) / segments
            fun top(k: Int) = size.height - (k + 1) * cellH - k * gapY
            val all = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
            CanvasDrawScope().draw(this, layoutDirection, Canvas(all), size) {
                for (i in 0 until n) for (k in 0 until segments) drawRect(lerp(low, high, k.toFloat() / (segments - 1)), Offset(i * (w + gapX), top(k)), Size(w, cellH))
            }
            onDrawBehind {
                frame // read so the bars redraw every frame we publish
                for (i in 0 until n) {
                    val lit = (shown[i] * segments).roundToInt().coerceIn(1, segments)
                    val pk = (peaks[i] * segments).roundToInt().coerceIn(1, segments)
                    // Cut halfway into the gaps, so no cell loses an edge.
                    val x0 = (i * (w + gapX) - gapX / 2).toInt().coerceAtLeast(0)
                    val x1 = ((i + 1) * (w + gapX) - gapX / 2).toInt().coerceAtMost(all.width)
                    val y = (top(lit - 1) - gapY / 2).toInt().coerceAtLeast(0)
                    val at = IntOffset(x0, y)
                    val part = IntSize(x1 - x0, all.height - y)
                    drawImage(all, at, part, at, part, filterQuality = FilterQuality.None)
                    if (pk > lit) drawRect(peak, Offset(i * (w + gapX), top(pk - 1)), Size(w, cellH))
                }
            }
        })
        return
    }
    // Its own layer: only the bars redraw, not the whole music deck.
    Canvas(modifier.graphicsLayer()) {
        frame // read so the canvas redraws every frame we publish
        val gap = size.width / n * 0.32f
        val barW = (size.width - gap * (n - 1)) / n
        val radius = CornerRadius(barW / 2f, barW / 2f)
        for (i in 0 until n) {
            val level = shown[i]
            val h = (size.height * level).coerceAtLeast(barW)
            val x = i * (barW + gap)
            drawRoundRect(
                color = lerp(low, high, level.pow(1.4f)),
                topLeft = Offset(x, size.height - h),
                size = Size(barW, h),
                cornerRadius = radius,
            )
        }
    }
}

private const val RESTING = 0.06f

/** A kick on every beat at ~118 bpm that hits the low bars hardest, plus a shimmer up top. */
private fun synthetic(out: FloatArray, t: Float) {
    val n = out.size
    val beatPhase = (t * 118f / 60f) % 1f
    val kick = (1f - beatPhase).pow(3f)
    for (i in 0 until n) {
        val x = i.toFloat() / (n - 1)
        val bass = kick * (1f - x).pow(1.6f) * 0.75f
        val body = 0.22f + 0.18f * sin(t * 3.1f + i * 0.9f) * sin(t * 1.7f + i * 0.37f)
        val shimmer = 0.12f * (sin(t * 9.0f + i * 2.3f) + 1f) * x
        out[i] = (bass + body + shimmer).coerceIn(0f, 1f)
    }
}
