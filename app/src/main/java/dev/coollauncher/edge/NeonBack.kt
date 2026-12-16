package dev.coollauncher.edge

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonType
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The Neon back control: a "breach" that tears out of the screen edge as you swipe in.
 *
 *  - An accent blade runs along the edge and stretches with the pull.
 *  - A cut-corner panel slides out of it, filled with scan lines.
 *  - Three chevrons charge one by one.
 *  - Once Back will fire, the panel locks to the accent colour, the chevrons split into
 *    signal and alert ghosts that jitter, a few slices of the panel jump sideways, and a
 *    "BACK" readout appears.
 *
 * Mirrored for the left edge. Drawn entirely on a Canvas, so it costs one layer.
 */
@Composable
fun BoxScope.NeonBackBubble(progress: Float, anchorY: Float, fromLeft: Boolean) {
    val c = LocalNeon.current
    val p = progress.coerceIn(0f, 1.2f)
    val armed = p >= 0.78f
    val lock by animateFloatAsState(if (armed) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 700f), label = "lock")
    // A fast, never-ending tick that drives the jitter while armed.
    val tick by rememberInfiniteTransition(label = "jitter").animateFloat(
        0f, 1f, infiniteRepeatable(tween(90, easing = LinearEasing), RepeatMode.Restart), label = "tick",
    )
    val measurer = rememberTextMeasurer()
    val label = remember(measurer) { measurer.measure("BACK", NeonType.readout.copy(color = c.onAccent)) }
    val boxW = 170.dp
    val boxH = 170.dp
    Canvas(
        Modifier
            .align(if (fromLeft) Alignment.TopStart else Alignment.TopEnd)
            .offset { IntOffset(0, (anchorY - boxH.toPx() / 2).roundToInt()) }
            .size(boxW, boxH),
    ) {
        // Draw as if on the left edge; mirror for the right.
        val mirror = !fromLeft
        scale(if (mirror) -1f else 1f, 1f, pivot = center) {
            drawBreach(p, armed, lock, tick, c.accent, c.signal, c.alert, c.panel, c.line, c.dim, c.onAccent, label)
        }
        // The readout isn't mirrored, so it stays legible.
        if (armed) {
            val panelW = 76.dp.toPx() * p.coerceAtMost(1f)
            val x = if (fromLeft) 14.dp.toPx() + panelW + 8.dp.toPx() else size.width - 14.dp.toPx() - panelW - 8.dp.toPx() - label.size.width - 12.dp.toPx()
            val y = center.y + 30.dp.toPx() + 8.dp.toPx()
            drawRect(c.accent, Offset(x, y), Size(label.size.width + 12.dp.toPx(), label.size.height + 6.dp.toPx()), alpha = lock.coerceIn(0f, 1f))
            drawText(label, topLeft = Offset(x + 6.dp.toPx(), y + 3.dp.toPx()), alpha = lock.coerceIn(0f, 1f))
        }
    }
}

private fun DrawScope.drawBreach(
    p: Float,
    armed: Boolean,
    lock: Float,
    tick: Float,
    accent: Color,
    signal: Color,
    alert: Color,
    panel: Color,
    line: Color,
    dim: Color,
    onAccent: Color,
    @Suppress("UNUSED_PARAMETER") label: androidx.compose.ui.text.TextLayoutResult,
) {
    val cy = center.y
    val q = p.coerceAtMost(1f)
    val seed = (tick * 1000).toInt()
    val r = Random(seed)

    // 1. The edge blade.
    val bladeH = 36.dp.toPx() + 110.dp.toPx() * q
    val bladeW = 3.dp.toPx() + 2.dp.toPx() * lock
    drawRect(if (armed) accent else accent.copy(alpha = 0.55f + 0.45f * q), Offset(0f, cy - bladeH / 2), Size(bladeW, bladeH))
    // Ticks along the blade.
    val ticks = 9
    for (i in 0 until ticks) {
        val y = cy - bladeH / 2 + bladeH * (i + 0.5f) / ticks
        val len = if (i == ticks / 2) 10.dp.toPx() else 5.dp.toPx()
        drawLine(accent.copy(alpha = 0.7f), Offset(bladeW, y), Offset(bladeW + len * q, y), 1.dp.toPx())
    }

    // 2. The panel, sliding out of the blade.
    val x0 = 14.dp.toPx()
    val pw = 76.dp.toPx() * q
    val ph = 60.dp.toPx()
    if (pw < 4f) return
    val cut = 14.dp.toPx().coerceAtMost(pw / 2)
    val top = cy - ph / 2
    val panelPath = Path().apply {
        moveTo(x0, top); lineTo(x0 + pw - cut, top); lineTo(x0 + pw, top + cut)
        lineTo(x0 + pw, top + ph); lineTo(x0 + cut, top + ph); lineTo(x0, top + ph - cut); close()
    }
    // Armed: a few horizontal slices jump sideways for a frame.
    val slices = if (armed) 5 else 1
    val sh = ph / slices
    for (s in 0 until slices) {
        val dx = if (armed && r.nextFloat() < 0.35f) r.nextInt(-8, 9).dp.toPx() * (1f - lock * 0.5f) else 0f
        clipRect(top = top + s * sh, bottom = top + (s + 1) * sh) {
            translate(left = dx) {
                drawPath(panelPath, if (armed) lerpColor(panel, accent, lock) else panel.copy(alpha = 0.94f))
                // Scan lines.
                clipPath(panelPath) {
                    var y = top
                    while (y < top + ph) {
                        drawLine((if (armed) onAccent else Color.White).copy(alpha = 0.06f), Offset(x0, y), Offset(x0 + pw, y), 1f)
                        y += 3.dp.toPx()
                    }
                }
                drawPath(panelPath, if (armed) accent else line, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Miter))
            }
        }
    }
    // Corner bracket on the far top corner.
    val b = 8.dp.toPx()
    drawLine(accent, Offset(x0 + pw - cut - b, top - 4.dp.toPx()), Offset(x0 + pw - cut + 2.dp.toPx(), top - 4.dp.toPx()), 2.dp.toPx())
    drawLine(accent, Offset(x0, top + ph + 4.dp.toPx()), Offset(x0 + b, top + ph + 4.dp.toPx()), 2.dp.toPx())

    // 3. Chevrons that charge one by one (pointing away from the edge, the way you swipe).
    val chevW = 10.dp.toPx()
    val chevH = 22.dp.toPx()
    val gap = 7.dp.toPx()
    // Laid out for the fully open panel and clipped to it, so they slide into view with it.
    val startX = x0 + (76.dp.toPx() - (3 * chevW + 2 * gap)) / 2 - (76.dp.toPx() - pw) * 0.5f
    fun chevron(x: Float, color: Color, stroke: Float) {
        val path = Path().apply {
            moveTo(x, cy - chevH / 2); lineTo(x + chevW, cy); lineTo(x, cy + chevH / 2)
        }
        drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Square, join = StrokeJoin.Miter))
    }
    clipPath(panelPath) { for (i in 0 until 3) {
        val lit = p > 0.22f + i * 0.2f
        val x = startX + i * (chevW + gap)
        if (armed) {
            // Colour-split ghosts that jitter.
            chevron(x + r.nextInt(-3, 4).dp.toPx() - 2.dp.toPx(), signal.copy(alpha = 0.9f), 3.dp.toPx())
            chevron(x + r.nextInt(-3, 4).dp.toPx() + 2.dp.toPx(), alert.copy(alpha = 0.9f), 3.dp.toPx())
            chevron(x, onAccent, 3.5.dp.toPx())
        } else {
            chevron(x, if (lit) accent else dim.copy(alpha = 0.5f), 3.dp.toPx())
        }
    } }
}

private fun lerpColor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))
