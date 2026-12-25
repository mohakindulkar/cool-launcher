package dev.coollauncher.edge

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonColors
import dev.coollauncher.ui.neon.NeonType
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

/** Distance between two apps, in dp. The finger moves this far per app, so the lit one stays beside it. */
internal const val SLOT = 46f

/** A vertebra, its fin and the bones of the tail, in dp around their own middle. x points into the screen. */
private val BONE = floatArrayOf(-18f, -14f, -13f, -19f, 12f, -19f, 23f, -9f, 23f, 3f, 17f, 9f, 17f, 14f, 12f, 19f, -9f, 19f, -19f, 9f)
private val BONE_TOP = floatArrayOf(-18f, -14f, -13f, -19f, 12f, -19f, 23f, -9f, 23f, -5f, 10f, -14f)
private val BONE_LOW = floatArrayOf(23f, 3f, 17f, 9f, 17f, 14f, 12f, 19f, -9f, 19f, -19f, 9f, -19f, 4f, -7f, 14f, 9f, 14f, 13f, 7f)
private val FIN = floatArrayOf(-14f, -14f, -14f, 12f, -37f, 23f, -27f, 6f, -31f, -3f)
private val TAIL = floatArrayOf(-10f, -6f, 8f, -6f, 11f, -1f, 5f, 6f, -5f, 6f, -20f, 8f, -13f, 0f)

/** How long opening takes per bone and how much later the next one starts; how long letting go lasts. */
private const val UNFOLD_S = 0.14f
private const val STAGGER_S = 0.016f
private const val FOLD_S = 0.15f
private const val DASH_S = 0.26f
private const val GHOST_S = 0.2f

/**
 * Sandevistan, the app switcher: a chrome spine that unfolds from the screen edge, one vertebra per
 * recent app and Home at the tail. It arches towards the app beside your finger, which lights up and
 * draws a blade with its name. Moving fast leaves afterimages; letting go sends the blade across.
 *
 * One canvas and one small simulation. While the finger is still it asks for no frames at all.
 */
@Composable
internal fun NeonRail(ui: EdgeUiState) {
    val c = LocalNeon.current
    val density = LocalDensity.current
    val spine = remember { Spine() }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(ui.active) {
        val calm = !ValueAnimator.areAnimatorsEnabled()
        if (ui.active) spine.open(ui.selected, calm) else spine.close(ui.switched, calm)
        frame++
        var last = 0L
        while (spine.live) {
            if (spine.resting) { snapshotFlow { ui.selected }.first { it != spine.lit }; last = 0L }
            withFrameNanos { now ->
                val dt = if (last == 0L) 0.008f else ((now - last) / 1e9f).coerceAtMost(0.032f)
                last = now
                spine.step(dt, ui.selected, ui.items.size)
                frame++
            }
        }
    }

    val measurer = rememberTextMeasurer(cacheSize = 0)
    val items = ui.items
    // Names are laid out the first time they light up, so opening stays cheap.
    val names = remember(items, density) { arrayOfNulls<TextLayoutResult>(items.size) }
    val hint = remember(ui.hint, density) { ui.hint?.let { measurer.measure(it, NeonType.label, maxLines = 1) } }
    val ink = remember(c) { Ink(c) }
    val path = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        if (frame < 0 || !spine.live || items.isEmpty()) return@Canvas
        val pen = Pen(this, path, ui.railFromLeft, ui.anchorY / this.density)
        fun name(i: Int) = names[i] ?: measurer.measure(
            items[i].label, NeonType.title.copy(fontSize = 18.sp, lineHeight = 22.sp), TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
            constraints = Constraints(maxWidth = (190 * this.density).toInt()),
        ).also { names[i] = it }
        pen.drawSpine(spine, items, ink, stays = !ui.zeroLaunches, name = ::name)
        hint?.let { pen.drawHint(it, items.size, spine, ink) }
    }
}

/** Where the spine is. Slots count up from the app you're in at 0; Home is -1. */
internal class Spine {
    var live = false; private set
    /** The slot that is lit, and where the arch is on its way there. */
    var lit = 0; private set
    var arch = 0f; private set
    /** How far the name's blade is out. */
    var blade = 0f; private set
    /** Seconds since opening, and since letting go or -1 while held. */
    var age = 0f; private set
    var since = -1f; private set
    var dashed = false; private set
    /** Slots that were lit a moment ago, newest first, and how long ago. */
    val ghostSlot = IntArray(3)
    val ghostAge = FloatArray(3) { GHOST_S }
    var resting = false; private set

    private var speed = 0f
    private var calm = false

    fun open(selected: Int, calm: Boolean) {
        live = true; this.calm = calm; resting = false
        lit = selected; arch = selected.toFloat(); speed = 0f
        blade = 0f; age = 0f; since = -1f; ghostAge.fill(GHOST_S)
    }

    fun close(dash: Boolean, calm: Boolean) {
        if (!live) return
        since = 0f; dashed = dash; resting = false
        if (calm) live = false
    }

    fun step(dt: Float, selected: Int, count: Int) {
        if (since >= 0f) {
            since += dt
            if (since > if (dashed) DASH_S else FOLD_S) live = false
            return
        }
        age += dt
        for (i in ghostAge.indices) ghostAge[i] += dt
        if (selected != lit) {
            for (i in 2 downTo 1) { ghostSlot[i] = ghostSlot[i - 1]; ghostAge[i] = ghostAge[i - 1] }
            ghostSlot[0] = lit; ghostAge[0] = 0f
            lit = selected; blade = 0.6f
        }
        if (calm) { arch = lit.toFloat(); blade = 1f; age = 9f; ghostAge.fill(GHOST_S); resting = true; return }
        repeat(4) { val h = dt / 4; speed += ((lit - arch) * 1500f - speed * 58f) * h; arch += speed * h }
        blade += (1f - blade) * (1f - exp(-dt * 26f))
        if (blade > 0.995f) blade = 1f
        val settled = abs(lit - arch) < 0.004f && abs(speed) < 0.05f
        if (settled) { arch = lit.toFloat(); speed = 0f }
        resting = settled && blade == 1f && ghostAge[0] >= GHOST_S && age > UNFOLD_S + STAGGER_S * (count + 3)
    }

    /** 0 folded into the edge, 1 in place. It unfolds from your finger outwards, and all goes back at once. */
    fun out(slot: Int): Float {
        val o = ((age - abs(slot) * STAGGER_S) / UNFOLD_S).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) * (1f - it) }
        return if (since < 0f) o else o * (1f - (since / FOLD_S).coerceIn(0f, 1f).let { it * it })
    }

    /** How far the arch pushes this slot into the screen, 0 to 1. */
    fun push(slot: Float) = (slot - arch).let { exp(-it * it * 0.85f) }
}

/** The colours a spine is drawn with, mixed once per palette. */
private class Ink(val c: NeonColors) {
    val bone = lerp(c.panelHi, c.line, 0.35f)
    val shine = lerp(c.line, c.text, 0.45f)
    val fin = lerp(c.bg, c.line, 0.8f)
    val shade = lerp(c.bg, c.panelHi, 0.45f)
    val casing = c.bg.copy(alpha = 0.88f)
    val onBone = ColorFilter.tint(c.text)
    val onLit = ColorFilter.tint(c.onAccent)
    val onStay = ColorFilter.tint(c.accent)
}

/** Draws in dp from whichever edge the spine hangs on, so left and right are one drawing. */
private class Pen(val s: DrawScope, val path: Path, val left: Boolean, val anchor: Float) {
    val d = s.density
    fun x(v: Float) = if (left) v * d else s.size.width - v * d
    fun at(vx: Float, vy: Float) = Offset(x(vx), vy * d)

    fun shape(p: FloatArray, cx: Float, cy: Float, k: Float = 1f) = path.apply {
        reset()
        moveTo(x(cx + p[0] * k), (cy + p[1] * k) * d)
        for (i in 2 until p.size step 2) lineTo(x(cx + p[i] * k), (cy + p[i + 1] * k) * d)
        close()
    }

    /** A lit vertebra and its blade as one piece of steel, ending in a slanted point. */
    fun sword(cx: Float, cy: Float, reach: Float) = path.apply {
        reset()
        moveTo(x(cx - 17f), (cy - 20f) * d)
        lineTo(x(cx + 20f), (cy - 20f) * d)
        if (reach > 0f) {
            lineTo(x(cx + 25f), (cy - 15f) * d); lineTo(x(cx + 25f + reach + 17f), (cy - 15f) * d)
            lineTo(x(cx + 25f + reach), (cy + 16f) * d); lineTo(x(cx + 34f), (cy + 16f) * d); lineTo(x(cx + 29f), (cy + 21f) * d)
        } else { lineTo(x(cx + 25f), (cy - 15f) * d); lineTo(x(cx + 25f), (cy + 10f) * d) }
        lineTo(x(cx + 14f), (cy + 21f) * d); lineTo(x(cx - 12f), (cy + 21f) * d)
        lineTo(x(cx - 21f), (cy + 12f) * d); lineTo(x(cx - 21f), (cy - 16f) * d)
        close()
    }

    fun outline(color: Color, w: Float) = s.drawPath(path, color, style = Stroke(w * d, join = StrokeJoin.Miter))
}

private fun Pen.drawSpine(sp: Spine, items: List<EdgeItem>, ink: Ink, stays: Boolean, name: (Int) -> TextLayoutResult) {
    val c = ink.c
    val top = items.size - 2
    fun cy(slot: Float) = anchor - slot * SLOT
    fun cx(slot: Float, out: Float) = 40f + 26f * sp.push(slot) - (1f - out) * 90f

    // The cord behind the bones. It is live from the app you're in to the one that's lit.
    for (i in -1 until top) {
        val o = minOf(sp.out(i), sp.out(i + 1))
        if (o <= 0f || sp.dashed && sp.since >= 0f && (i == sp.lit || i + 1 == sp.lit)) continue
        val a = at(cx(i.toFloat(), o) - 3f, cy(i.toFloat())); val b = at(cx(i + 1f, o) - 3f, cy(i + 1f))
        val on = if (sp.lit >= 0) i >= 0 && i < sp.lit else i == -1
        s.drawLine(ink.casing, a, b, 20f * d)
        s.drawLine(ink.fin, a, b, 13f * d)
        s.drawLine(if (on) c.signal else c.bg, a, b, 4f * d)
    }
    // The tail under Home, tapering back to the edge, and one last bone at the neck.
    sp.out(3).let { o ->
        val a = at(cx(-1f, o) - 3f, cy(-1f)); val b = at(28f - (1f - o) * 90f, cy(-1f) + 56f)
        s.drawLine(ink.casing, a, b, 9f * d)
        s.drawLine(ink.fin, a, b, 5f * d)
    }
    for (i in 0..2) {
        val o = sp.out(2 + i)
        if (o > 0f) small(33f - i * 5f - (1f - o) * 90f + 12f * sp.push(-1.6f - i * 0.4f), cy(-1f) + 31f + i * 14f, 0.95f - i * 0.2f, ink)
    }
    sp.out(top + 1).let { if (it > 0f) small(33f - (1f - it) * 90f + 12f * sp.push(top + 0.7f), cy(top.toFloat()) - 29f, 0.8f, ink) }

    // Afterimages, oldest underneath.
    for (g in 2 downTo 0) {
        val fade = 1f - sp.ghostAge[g] / GHOST_S
        val slot = sp.ghostSlot[g]
        if (fade <= 0f || sp.since >= 0f || slot + 1 !in items.indices) continue
        sword(66f, cy(slot.toFloat()), name(slot + 1).size.width / d + 24f)
        val color = if (g % 2 == 0) c.signal else c.alert
        s.drawPath(path, color.copy(alpha = 0.20f * fade))
        outline(color.copy(alpha = 0.9f * fade), 1.5f)
    }

    val litItem = items.getOrNull(sp.lit + 1)
    for (i in -1..top) {
        val o = sp.out(i)
        if (o <= 0f || (i == sp.lit && litItem != null)) continue
        val x = cx(i.toFloat(), o); val y = cy(i.toFloat())
        s.drawPath(shape(FIN, x, y), ink.fin)
        outline(ink.casing, 2f)
        s.drawPath(shape(BONE, x, y), ink.bone)
        outline(ink.casing, 3f)
        s.drawPath(shape(BONE_LOW, x, y), ink.shade)
        s.drawPath(shape(BONE_TOP, x, y), ink.shine)
        // Light from the blade catches the bones nearest to it.
        val glint = c.signal.copy(alpha = 0.15f + 0.85f * sp.push(i.toFloat()).coerceAtMost(1f))
        s.drawLine(glint, at(x + 12f, y - 19f), at(x + 23f, y - 9f), 1.8f * d)
        s.drawLine(glint, at(x + 23f, y - 9f), at(x + 23f, y + 3f), 1.8f * d)
        sign(items[i + 1], i, x + 1f, y + 0.5f, 21f, ink.onBone, c.text)
    }

    if (litItem == null) return
    // Letting go here does nothing when it's the app you're already in: an empty blade, not a lit one.
    val hollow = sp.lit == 0 && stays
    val y = cy(sp.lit.toFloat())
    val label = name(sp.lit + 1)
    val full = label.size.width / d + 24f
    val reach = full * sp.blade * if (sp.since < 0f) sp.out(sp.lit) else 1f
    var x = cx(sp.lit.toFloat(), sp.out(sp.lit))
    var alpha = 1f
    if (sp.since >= 0f && sp.dashed) {
        val t = (sp.since / DASH_S).coerceIn(0f, 1f)
        fun dash(t: Float) = 66f + 150f * (1f - (1f - t.coerceAtLeast(0f)).let { it * it * it })
        for (g in 2 downTo 0) {
            sword(dash(t - 0.12f * (g + 1)), y, full)
            val color = when (g) { 0 -> c.accent; 1 -> c.signal; else -> c.alert }
            s.drawPath(path, color.copy(alpha = 0.22f * (1f - t)))
            outline(color.copy(alpha = 0.9f * (1f - t)), 1.5f)
        }
        x = dash(t); alpha = 1f - t * t * t * t
    }
    if (!sp.dashed || sp.since < 0f) { s.drawPath(shape(FIN, x, y, 1.12f), if (hollow) ink.fin else c.accent); outline(ink.casing, 2f) }
    // A cyan edge that sits slightly off, like a misprinted sign.
    if (!hollow && sp.since < 0f) { sword(x + 3f, y + 3f, reach); s.drawPath(path, c.signal.copy(alpha = alpha)) }
    sword(x, y, reach)
    outline(ink.casing.copy(alpha = 0.88f * alpha), 3f)
    s.drawPath(path, (if (hollow) c.bg else c.accent).copy(alpha = alpha))
    if (hollow) outline(c.accent.copy(alpha = alpha), 2f)
    val on = if (hollow) c.accent else c.onAccent
    s.drawLine(on.copy(alpha = 0.55f * alpha), at(x + 25f, y - 9f), at(x + 25f, y + 10f), 1.5f * d)
    sign(litItem, sp.lit, x + 2f, y, 24f, if (hollow) ink.onStay else ink.onLit, on, alpha)
    // The start of the name is what you read, so that end is never the hidden one.
    val textAt = Offset(if (left) x(x + 35f) else x(x + 35f + reach - full) - label.size.width, y * d - label.size.height / 2f + 0.5f * d)
    if (reach >= full) s.drawText(label, on, textAt, alpha)
    else { val a = x(x + 27f); val b = x(x + 27f + reach); s.clipRect(minOf(a, b), 0f, maxOf(a, b)) { drawText(label, on, textAt, alpha) } }
}

private fun Pen.small(x: Float, y: Float, k: Float, ink: Ink) {
    s.drawPath(shape(TAIL, x, y, k), ink.bone)
    outline(ink.casing, 2.5f)
}

/** The app's own glyph, a house for Home, or a blank chip when there's no icon. */
private fun Pen.sign(item: EdgeItem, slot: Int, cx: Float, cy: Float, size: Float, tint: ColorFilter, color: Color, alpha: Float = 1f) {
    val icon: ImageBitmap? = item.icon
    if (slot != -1 && icon != null) {
        val px = (size * d).roundToInt(); val o = at(cx, cy)
        s.drawImage(icon, dstOffset = IntOffset(o.x.roundToInt() - px / 2, o.y.roundToInt() - px / 2), dstSize = IntSize(px, px), colorFilter = tint, alpha = alpha)
        return
    }
    val u = size / 20f
    if (slot == -1) shape(HOUSE, cx, cy, u) else shape(BLANK, cx, cy, u)
    s.drawPath(path, color.copy(alpha = alpha))
}

private val HOUSE = floatArrayOf(0f, -9f, 9f, -1f, 7f, 1f, 7f, 8f, 2.5f, 8f, 2.5f, 2f, -2.5f, 2f, -2.5f, 8f, -7f, 8f, -7f, 1f, -9f, -1f)
private val BLANK = floatArrayOf(-7f, -7f, 4f, -7f, 7f, -4f, 7f, 7f, -4f, 7f, -7f, 4f)

/** Only when something needs saying, e.g. Shizuku isn't connected. */
private fun Pen.drawHint(text: TextLayoutResult, count: Int, sp: Spine, ink: Ink) {
    val o = sp.out(0)
    val w = text.size.width / d + 22f; val y = anchor - (count - 2) * SLOT - 64f; val near = 6f - (1f - o) * 60f
    path.apply {
        reset()
        moveTo(x(near), (y - 14f) * d); lineTo(x(near + w), (y - 14f) * d); lineTo(x(near + w - 9f), (y + 14f) * d); lineTo(x(near), (y + 14f) * d); close()
    }
    s.drawPath(path, ink.c.panelHi.copy(alpha = o))
    s.drawText(text, ink.c.text, Offset(if (left) x(near + 7f) else x(near + 7f) - text.size.width, y * d - text.size.height / 2f), alpha = o)
}
