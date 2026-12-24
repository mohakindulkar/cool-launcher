package dev.coollauncher.ui.neon

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * The sideways swipe: a sign swings out from around the corner with the app it leads to.
 *
 *  - It follows your finger, unlit, with a tube along its foot that fills as you pull.
 *  - At the trigger point the whole sign switches on. Let go and you're there.
 *  - Then a roller shutter runs across the screen from that side, and the app opens behind it.
 *
 * [band] is which third of the screen the swipe started in, 0 to 2.
 * [progress] is 0 at rest, 1 at the trigger, up to about 1.6 while launching. It is read while
 * drawing, so following a finger only redraws.
 */
@Composable
fun BoxScope.NeonSwipeReveal(
    progress: () -> Float,
    fromLeft: Boolean,
    anchorY: Float,
    label: String,
    icon: ImageBitmap?,
    fallbackIcon: ImageVector,
    band: Int = -1,
) {
    val live by rememberUpdatedState(progress)
    val out by remember { derivedStateOf { live() >= 0.02f } }
    val armed by remember { derivedStateOf { live() >= 1f } }
    if (!out) return
    val c = LocalNeon.current
    val lock by animateFloatAsState(if (armed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 900f), label = "lock")
    val measurer = rememberTextMeasurer()
    val name = remember(label, measurer) {
        measurer.measure(label, NeonType.title.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = 560))
    }
    val vector = rememberVectorPainter(fallbackIcon)

    Canvas(Modifier.fillMaxSize()) {
        val p = live()
        val q = p.coerceIn(0f, 1f)
        val w = size.width
        val on = lock.coerceIn(0f, 1f)

        // Light spilling round the corner.
        val spill = w * 0.75f * q
        val origin = Offset(if (fromLeft) 0f else w, anchorY)
        drawCircle(Brush.radialGradient(listOf(c.accent.copy(alpha = (0.16f + 0.22f * on) * c.bloom), Color.Transparent), origin, spill.coerceAtLeast(1f)), spill, origin)

        // Three marks on the wall, one per band, so you can see which third you're in.
        if (band >= 0) {
            val third = size.height / 3
            val gap = 5.dp.toPx()
            for (i in 0..2) {
                val tw = (if (i == band) 5.dp else 2.dp).toPx() * q
                drawRect(if (i == band) c.accent else c.dim.copy(alpha = 0.55f * q), Offset(if (fromLeft) 0f else w - tw, third * i + gap), Size(tw, third - gap * 2))
            }
        }

        // The sign.
        val pad = 14.dp.toPx()
        val ic = 50.dp.toPx()
        val signW = pad + ic + pad + name.size.width + pad * 1.6f
        val signH = 84.dp.toPx()
        val out = (signW + 14.dp.toPx()) * (1f - (1f - q) * (1f - q)) + 8.dp.toPx() * on
        val left = if (fromLeft) out - signW else w - out
        val top = anchorY - signH / 2
        val cut = 16.dp.toPx()
        val plate = Path().apply {
            if (fromLeft) { moveTo(left, top); lineTo(left + signW - cut, top); lineTo(left + signW, top + cut); lineTo(left + signW, top + signH); lineTo(left, top + signH); close() }
            else { moveTo(left + cut, top); lineTo(left + signW, top); lineTo(left + signW, top + signH); lineTo(left, top + signH); lineTo(left, top + cut); close() }
        }
        // Two arms hold it to the wall.
        for (dy in listOf(0.26f, 0.74f)) {
            val y = top + signH * dy
            drawRect(c.accent.copy(alpha = 0.6f), Offset(if (fromLeft) 0f else left + signW, y), Size((if (fromLeft) left else w - left - signW).coerceAtLeast(0f), 3.dp.toPx()))
        }
        drawPath(plate, lerp(c.panel, c.accent, on))
        drawPath(plate, c.accent, style = Stroke(2.dp.toPx(), join = StrokeJoin.Miter))
        val ink = lerp(c.text, c.onAccent, on)
        val ix = left + pad
        val iy = top + (signH - ic) / 2 - 3.dp.toPx()
        if (icon != null) drawImage(icon, dstOffset = IntOffset(ix.roundToInt(), iy.roundToInt()), dstSize = IntSize(ic.roundToInt(), ic.roundToInt()))
        else translate(ix, iy) { with(vector) { draw(Size(ic, ic), colorFilter = ColorFilter.tint(ink)) } }
        drawText(name, color = ink, topLeft = Offset(ix + ic + pad, top + (signH - name.size.height) / 2 - 3.dp.toPx()))
        // The tube that fills as you pull.
        val tubeW = signW - pad * 2
        val ty = top + signH - 11.dp.toPx()
        drawRect(ink.copy(alpha = 0.22f), Offset(left + pad, ty), Size(tubeW, 3.dp.toPx()))
        drawRect(if (armed) c.onAccent else c.signal, Offset(if (fromLeft) left + pad else left + pad + tubeW * (1 - q), ty), Size(tubeW * q, 3.dp.toPx()))

        if (p > 1.02f) shutter(((p - 1f) / 0.55f).coerceIn(0f, 1f), fromLeft, c, name)
    }
}

/** A shop shutter running across the screen, with the app's name painted on it the way shops do. */
private fun DrawScope.shutter(t: Float, fromLeft: Boolean, c: NeonColors, name: TextLayoutResult) {
    val e = 1f - (1f - t) * (1f - t)
    val edge = size.width * e
    val left = if (fromLeft) 0f else size.width - edge
    val slat = 15.dp.toPx()
    clipRect(left, 0f, left + edge, size.height) {
        drawRect(c.panel)
        var y = 0f
        while (y < size.height) {
            drawRect(c.panelHi, Offset(0f, y), Size(size.width, slat * 0.42f))
            drawRect(c.bg, Offset(0f, y + slat - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
            y += slat
        }
        val k = (size.width * 0.80f / name.size.width).coerceAtMost(3.2f)
        val w = name.size.width * k
        val h = name.size.height * k
        val at = Offset((size.width - w) / 2, (size.height - h) / 2)
        drawRect(c.accent, Offset(0f, at.y - 14.dp.toPx()), Size(size.width, h + 28.dp.toPx()))
        scale(k, k, pivot = Offset.Zero) { drawText(name, color = c.onAccent, topLeft = at / k) }
        // Joints show through the paint.
        y = 0f
        while (y < size.height) { drawRect(c.bg.copy(alpha = 0.30f), Offset(0f, y + slat - 2.dp.toPx()), Size(size.width, 1.5.dp.toPx())); y += slat }
    }
    if (e < 0.98f) drawRect(c.accent, Offset(if (fromLeft) edge - 4.dp.toPx() else size.width - edge, 0f), Size(4.dp.toPx(), size.height))
}
