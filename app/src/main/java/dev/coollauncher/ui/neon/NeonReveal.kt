package dev.coollauncher.ui.neon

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * The Neon version of the sideways-swipe reveal: a "jack-in" link to the app at that edge.
 *
 *  - The screen edge lights up as a laser line, brightest where your finger is.
 *  - Data rails stream out of the edge and a cut-corner chip carrying the app's icon slides
 *    in on them, with a segmented SYNC meter filling below it.
 *  - Past the trigger point the chip locks to the accent colour, splits into colour ghosts
 *    and jitters, and a "RELEASE // JACK IN" tag appears.
 *  - When it launches, horizontal slabs tear across the screen from that edge until it's
 *    covered, like the feed is being pulled in over the home screen.
 *
 * [progress] follows [dev.coollauncher.ui.home.SwipeReveal]: 0 at rest, 1 at the trigger,
 * up to about 1.6 while launching.
 */
@Composable
fun BoxScope.NeonSwipeReveal(
    progress: Float,
    fromLeft: Boolean,
    anchorY: Float,
    label: String,
    icon: ImageBitmap?,
    fallbackIcon: ImageVector,
) {
    val p = abs(progress)
    if (p < 0.02f) return
    val c = LocalNeon.current
    val armed = p >= 1f
    val lock by animateFloatAsState(if (armed) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 700f), label = "lock")
    val tick by rememberInfiniteTransition(label = "jitter").animateFloat(
        0f, 1f, infiniteRepeatable(tween(90, easing = LinearEasing), RepeatMode.Restart), label = "tick",
    )
    val flow by rememberInfiniteTransition(label = "flow").animateFloat(
        0f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Restart), label = "flow",
    )
    val measurer = rememberTextMeasurer()
    val name = remember(label, measurer, c) {
        measurer.measure(label.uppercase(), TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 2.sp, color = c.text))
    }
    val tag = remember(measurer, c) { measurer.measure("RELEASE // JACK IN", NeonType.readout.copy(color = c.onAccent)) }
    val link = remember(measurer, c) { measurer.measure("LINK", NeonType.readout.copy(color = c.dim)) }
    val pct = (p.coerceAtMost(1f) * 100).roundToInt()
    val sync = remember(pct, measurer, c) { measurer.measure("SYNC ${pct.toString().padStart(3, '0')}%", NeonType.readout.copy(color = c.accent)) }
    val vector = rememberVectorPainter(fallbackIcon)

    Canvas(Modifier.fillMaxSize()) {
        val q = p.coerceAtMost(1f)
        val w = size.width
        val r = Random((tick * 1000).toInt())
        // x measured from the swipe's edge, toward the middle of the screen.
        fun ex(d: Float) = if (fromLeft) d else w - d

        // ---- 1. Edge laser. ----
        val beam = 3.dp.toPx() + 2.dp.toPx() * lock
        drawRect(c.accent.copy(alpha = 0.18f + 0.3f * q), Offset(if (fromLeft) 0f else w - 1.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
        val hot = 90.dp.toPx() + 230.dp.toPx() * q
        drawRect(c.accent.copy(alpha = 0.5f + 0.5f * q), Offset(if (fromLeft) 0f else w - beam, anchorY - hot / 2), Size(beam, hot))
        for (i in 0..12) {
            val y = anchorY - hot / 2 + hot * i / 12f
            val len = (if (i % 4 == 0) 12.dp.toPx() else 5.dp.toPx()) * q
            drawLine(c.accent.copy(alpha = 0.7f), Offset(ex(beam), y), Offset(ex(beam + len), y), 1.dp.toPx())
        }

        // ---- 2. Data rails streaming out of the edge. ----
        val chip = 68.dp.toPx()
        val chipX = -chip + q * (chip + 30.dp.toPx()) // near edge of the chip, from the screen edge
        val railEnd = (chipX + chip).coerceAtLeast(0f)
        val dash = 10.dp.toPx()
        listOf(-46f, -38f, 38f, 46f).forEachIndexed { i, off ->
            val y = anchorY + off.dp.toPx()
            val col = if (i % 2 == 0) c.accent else c.signal
            var d = -dash * 2 + (flow * dash * 2)
            while (d < railEnd) {
                val a = d.coerceAtLeast(0f)
                val b = (d + dash).coerceAtMost(railEnd)
                if (b > a) drawLine(col.copy(alpha = 0.55f * q), Offset(ex(a), y), Offset(ex(b), y), 1.5.dp.toPx())
                d += dash * 2
            }
        }

        // ---- 3. The chip. ----
        val top = anchorY - chip / 2
        val cut = 14.dp.toPx()
        val left = if (fromLeft) chipX else w - chipX - chip
        fun chipPath(dx: Float = 0f) = Path().apply {
            val l = left + dx
            // Cut corners on the top-outer and bottom-inner corners, mirrored per side.
            if (fromLeft) {
                moveTo(l, top); lineTo(l + chip - cut, top); lineTo(l + chip, top + cut)
                lineTo(l + chip, top + chip); lineTo(l + cut, top + chip); lineTo(l, top + chip - cut); close()
            } else {
                moveTo(l + cut, top); lineTo(l + chip, top); lineTo(l + chip, top + chip - cut)
                lineTo(l + chip - cut, top + chip); lineTo(l, top + chip); lineTo(l, top + cut); close()
            }
        }
        val body = chipPath()
        if (armed) {
            // Colour-split ghosts of the frame.
            drawPath(chipPath(-4.dp.toPx() + r.nextInt(-2, 3).dp.toPx()), c.signal.copy(alpha = 0.8f), style = Stroke(2.dp.toPx()))
            drawPath(chipPath(4.dp.toPx() + r.nextInt(-2, 3).dp.toPx()), c.alert.copy(alpha = 0.8f), style = Stroke(2.dp.toPx()))
        }
        val slices = if (armed) 4 else 1
        val sh = chip / slices
        for (s in 0 until slices) {
            val dx = if (armed && r.nextFloat() < 0.3f) r.nextInt(-6, 7).dp.toPx() * (1f - lock * 0.4f) else 0f
            clipRect(top = top + s * sh, bottom = top + (s + 1) * sh) {
                translate(left = dx) {
                    drawPath(body, if (armed) lerp(c.panel, c.accent, lock * 0.9f) else c.panel.copy(alpha = 0.95f))
                    clipPath(body) {
                        var y = top
                        while (y < top + chip) {
                            drawLine(Color.White.copy(alpha = 0.05f), Offset(left, y), Offset(left + chip, y), 1f)
                            y += 3.dp.toPx()
                        }
                        val inset = 12.dp.toPx()
                        val iconSize = chip - inset * 2
                        if (icon != null) {
                            drawImage(
                                icon,
                                dstOffset = IntOffset((left + inset).roundToInt(), (top + inset).roundToInt()),
                                dstSize = IntSize(iconSize.roundToInt(), iconSize.roundToInt()),
                            )
                        } else {
                            translate(left + inset, top + inset) {
                                with(vector) { draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(if (armed) c.onAccent else c.accent)) }
                            }
                        }
                    }
                    drawPath(body, if (armed) c.accent else c.line, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Miter))
                }
            }
        }
        // Brackets off the chip's outer corners.
        val b = 10.dp.toPx()
        val outer = if (fromLeft) left + chip + 6.dp.toPx() else left - 6.dp.toPx()
        val inward = if (fromLeft) -b else b
        drawLine(c.accent, Offset(outer, top - 6.dp.toPx()), Offset(outer + inward, top - 6.dp.toPx()), 2.dp.toPx())
        drawLine(c.accent, Offset(outer, top - 6.dp.toPx()), Offset(outer, top - 6.dp.toPx() + b), 2.dp.toPx())
        drawLine(c.accent, Offset(outer, top + chip + 6.dp.toPx()), Offset(outer + inward, top + chip + 6.dp.toPx()), 2.dp.toPx())
        drawLine(c.accent, Offset(outer, top + chip + 6.dp.toPx()), Offset(outer, top + chip + 6.dp.toPx() - b), 2.dp.toPx())

        // ---- 4. Readouts beside the chip: name, SYNC meter, and the release tag. ----
        val textA = ((q - 0.25f) / 0.35f).coerceIn(0f, 1f)
        if (textA > 0f && p <= 1.08f) {
            val gap = 22.dp.toPx()
            fun tx(width: Float) = if (fromLeft) left + chip + gap else left - gap - width
            drawText(link, topLeft = Offset(tx(link.size.width.toFloat()), top - 6.dp.toPx()), alpha = textA)
            drawText(name, topLeft = Offset(tx(name.size.width.toFloat()), top + 6.dp.toPx()), alpha = textA)
            // Segmented meter.
            val cells = 10
            val cw = 9.dp.toPx()
            val cg = 3.dp.toPx()
            val meterW = cells * cw + (cells - 1) * cg
            val mx = tx(meterW)
            val my = top + chip - 14.dp.toPx()
            for (i in 0 until cells) {
                val lit = q * cells > i + 0.5f
                // Fill from the edge outward.
                val idx = if (fromLeft) i else cells - 1 - i
                drawRect(
                    if (lit) (if (armed) c.accent else c.accent.copy(alpha = 0.85f)) else c.line,
                    Offset(mx + idx * (cw + cg), my), Size(cw, 6.dp.toPx()), alpha = textA,
                )
            }
            drawText(sync, topLeft = Offset(tx(sync.size.width.toFloat()), my + 10.dp.toPx()), alpha = textA)
            if (armed) {
                val tw = tag.size.width + 12.dp.toPx()
                val ty = top + chip + 34.dp.toPx()
                val tagX = tx(tw) + r.nextInt(-1, 2).dp.toPx() * (1f - lock)
                drawRect(c.accent, Offset(tagX, ty), Size(tw, tag.size.height + 6.dp.toPx()), alpha = lock.coerceIn(0f, 1f))
                drawText(tag, topLeft = Offset(tagX + 6.dp.toPx(), ty + 3.dp.toPx()), alpha = lock.coerceIn(0f, 1f))
            }
        }

        // ---- 5. Launch: slabs tear across the screen from this edge. ----
        if (p > 1.02f) drawTear(((p - 1f) / 0.55f).coerceIn(0f, 1f), fromLeft, c, r)
    }
}

private fun DrawScope.drawTear(t: Float, fromLeft: Boolean, c: NeonColors, jitter: Random) {
    val w = size.width
    val rows = 16
    val rh = size.height / rows
    val order = Random(7) // fixed per-row delays so the tear has the same shape every time
    for (i in 0 until rows) {
        val delay = order.nextFloat() * 0.45f
        val k = ((t - delay) / (1f - 0.45f)).coerceIn(0f, 1f)
        if (k <= 0f) continue
        val eased = 1f - (1f - k) * (1f - k) * (1f - k)
        val len = w * eased
        val y = i * rh
        val x = if (fromLeft) 0f else w - len
        drawRect(c.bg, Offset(x, y), Size(len, rh + 1f))
        // A hot leading edge that fades out once the row has landed.
        if (k < 1f) {
            val lead = 3.dp.toPx() + jitter.nextInt(0, 18).dp.toPx() * (1f - k)
            val col = when (i % 5) { 1 -> c.signal; 3 -> c.alert; else -> c.accent }
            val lx = if (fromLeft) len - lead else w - len
            drawRect(col, Offset(lx, y), Size(lead, rh * (if (i % 3 == 0) 0.4f else 1f)))
        }
    }
    // Once covered, a scan line and the accent rule.
    if (t > 0.75f) {
        val a = (t - 0.75f) / 0.25f
        drawRect(c.accent.copy(alpha = a), Offset(0f, size.height / 2 - 1.dp.toPx()), Size(w, 2.dp.toPx()))
    }
}

private fun lerp(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))
