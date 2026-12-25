package dev.coollauncher.edge

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** How far you pull in before Back will fire on release. */
internal const val BACK_ARM_DP = 44f

/** Half the length of the wire, and how long letting go lasts when Back fires and when it doesn't. */
private const val HALF = 150f
private const val FIRE_S = 0.42f
private const val SLACK_S = 0.2f
/** How long the plate takes to hit the edge once Back fires. */
private const val SNAP_S = 0.085f

/**
 * Back as a monowire: a live wire along the screen edge that you pull out like a bowstring.
 *
 * Current runs from both ends of the wire towards the plate at your finger and gets there exactly
 * when letting go would mean Back; the plate lights. Let go and it snaps home through its own
 * afterimages while the wire rings. Let go early and it only falls slack.
 *
 * One canvas and one small simulation, which draws nothing new while the finger is still.
 */
@Composable
internal fun BoxScope.NeonBack(ui: EdgeUiState) {
    val c = LocalNeon.current
    val density = LocalDensity.current.density
    val wire = remember { BackWire() }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(ui.backHeld) {
        when {
            ui.backHeld -> wire.grab()
            wire.live && ValueAnimator.areAnimatorsEnabled() -> wire.letGo(ui.backFired)
            else -> { wire.live = false; frame++ }
        }
        var last = 0L
        while (wire.live) withFrameNanos { now ->
            val dt = if (last == 0L) 0.008f else ((now - last) / 1e9f).coerceAtMost(0.032f)
            last = now
            if (wire.step(dt, ui.backPull / density, ui.backArmed, ui.backAnchorY / density, ui.backY / density)) frame++
        }
    }
    val path = remember { Path() }
    Canvas(Modifier.align(if (ui.backFromLeft) Alignment.TopStart else Alignment.TopEnd).fillMaxHeight().width(130.dp)) {
        if (frame < 0 || !wire.live) return@Canvas
        // Drawn as if on the left edge; mirrored for the right.
        scale(if (ui.backFromLeft) 1f else -1f, 1f, pivot = center) { drawWire(wire, path, c, pointsAtEdge = ui.backFromLeft) }
    }
}

/** Where the wire, its two colour ghosts and the plate are, in dp from the edge. */
internal class BackWire {
    var live = false
    var x = 0f; private set
    var y = 0f; private set
    var anchor = 0f; private set
    /** The cyan and red ghosts trail the wire, so colours split only while it moves. */
    val ghostX = FloatArray(2); val ghostY = FloatArray(2)
    /** How far the current has run along the wire, and how lit the plate is. */
    var charge = 0f; private set
    var lit = 0f; private set
    /** Seconds since letting go, or -1 while held. */
    var since = -1f; private set
    var fired = false; private set
    var from = 0f; private set

    private var vx = 0f; private var vy = 0f
    private val gvx = FloatArray(2); private val gvy = FloatArray(2)
    private var armed = false
    private var fresh = false

    /** A finger takes hold. Caught while still settling, the wire carries on from where it is. */
    fun grab() {
        fresh = !live
        if (fresh) { x = 0f; ghostX.fill(0f); gvx.fill(0f); lit = 0f }
        vx = 0f; live = true; since = -1f; armed = false
    }

    /** A quick flick can fire Back before the pull is long enough to see, so it gets a minimum. */
    fun letGo(fire: Boolean) {
        since = 0f; fired = fire
        from = if (fire) x.coerceAtLeast(40f) else x
        if (fire) { charge = 1f; lit = 1f }
    }

    /** Moves everything on by [dt] seconds. True if anything changed enough to draw. */
    fun step(dt: Float, pull: Float, isArmed: Boolean, anchorY: Float, fingerY: Float): Boolean {
        val x0 = x; val y0 = y; val lit0 = lit; val g0 = ghostX[1]; val gy0 = ghostY[1]
        if (since >= 0f) {
            since += dt
            if (since > if (fired) FIRE_S else SLACK_S) { live = false; return true }
            if (fired) x = from * (1f - (since / SNAP_S).let { it * it }).coerceAtLeast(0f)
            else { val left = (1f - since / SLACK_S).coerceAtLeast(0f); x = from * left * left; charge *= left; lit *= left }
        } else {
            anchor = anchorY
            val drift = (fingerY - anchorY).coerceIn(-90f, 90f)
            if (fresh) { y = anchorY; ghostY.fill(y); vy = 0f; gvy.fill(0f); fresh = false }
            // The plate runs ahead of the finger so a thumb can't hide it, and stiffens once armed.
            val goal = if (pull < BACK_ARM_DP) pull * 1.5f else 66f + (pull - BACK_ARM_DP) * 0.35f
            if (isArmed && !armed) vx += 420f // the click
            armed = isArmed
            repeat(4) {
                val h = dt / 4
                vx += ((goal.coerceAtMost(84f) - x) * 1600f - vx * 48f) * h; x += vx * h
                vy += ((anchorY + drift - y) * 1600f - vy * 72f) * h; y += vy * h
            }
            charge = if (isArmed) 1f else (pull / BACK_ARM_DP).coerceIn(0f, 1f)
            lit += ((if (isArmed) 1f else 0f) - lit) * (dt * 28f).coerceAtMost(1f)
        }
        for (i in 0..1) repeat(4) {
            val h = dt / 4; val k = if (i == 0) 620f else 300f; val d = sqrt(k) * 1.3f
            gvx[i] += ((x - ghostX[i]) * k - gvx[i] * d) * h; ghostX[i] += gvx[i] * h
            gvy[i] += ((y - ghostY[i]) * k - gvy[i] * d) * h; ghostY[i] += gvy[i] * h
        }
        return since >= 0f || abs(x - x0) + abs(y - y0) + abs(ghostX[1] - g0) + abs(ghostY[1] - gy0) > 0.05f || abs(lit - lit0) > 0.004f
    }

    /** The wire ringing after the plate has hit the edge, in dp. */
    fun ring(late: Float): Float {
        val t = since - SNAP_S - late
        return if (!fired || t <= 0f) 0f else 15f * exp(-9f * t) * cos(2f * PI.toFloat() * 13f * t)
    }
}

private fun DrawScope.drawWire(w: BackWire, path: Path, c: NeonColors, pointsAtEdge: Boolean) {
    val d = density
    val out = w.since >= 0f
    val fade = if (!out) 1f else (1f - w.since / if (w.fired) FIRE_S else SLACK_S).coerceIn(0f, 1f)
    val near = (w.x / 14f).coerceIn(0f, 1f) // a wire still on the edge stays quiet

    /** The wire from the edge to [x], [y] and back, or ringing along the edge once it is home. */
    fun trace(x: Float, y: Float, ring: Float) = path.apply {
        reset()
        moveTo(0f, (w.anchor - HALF) * d)
        if (ring == 0f || x > 1f) lineTo(x * d, y * d)
        else for (i in 1..23) { val s = i / 24f; lineTo((ring * sin(3f * PI.toFloat() * s) * sin(PI.toFloat() * s)).coerceAtLeast(0f) * d, (w.anchor - HALF + 2 * HALF * s) * d) }
        lineTo(0f, (w.anchor + HALF) * d)
    }

    // A dark web behind the wire, so it reads over a white app as well as a black one.
    if (w.x > 1f) {
        drawPath(trace(w.x, w.y, 0f), c.bg.copy(alpha = 0.80f * near * (if (out) fade else 1f)))
    }

    val ghost = near.coerceAtLeast(if (w.fired) fade else 0f) * fade
    drawPath(trace(w.ghostX[1], w.ghostY[1], w.ring(0.030f)), c.alert.copy(alpha = 0.85f * ghost), style = Stroke(2f * d, join = StrokeJoin.Miter))
    drawPath(trace(w.ghostX[0], w.ghostY[0], w.ring(0.015f)), c.signal.copy(alpha = 0.95f * ghost), style = Stroke(2f * d, join = StrokeJoin.Miter))

    // The wire itself: unlit, then current from both ends. Once the web is gone it keeps a dark casing.
    val heat = if (w.fired && out) lerp(c.accent, Color.White, fade * 0.35f) else c.accent
    if (w.fired && out) drawPath(trace(w.x, w.y, w.ring(0f)), c.bg.copy(alpha = 0.6f * fade), style = Stroke(7f * d, join = StrokeJoin.Miter))
    drawPath(trace(w.x, w.y, w.ring(0f)), if (w.fired && out) heat.copy(alpha = fade) else lerp(c.bg, c.accent, 0.38f).copy(alpha = near * fade), style = Stroke(2.5f * d, join = StrokeJoin.Miter))
    if (w.x > 1f) for (end in intArrayOf(-1, 1)) {
        val a = Offset(0f, (w.anchor + end * HALF) * d); val b = a + (Offset(w.x * d, w.y * d) - a) * w.charge
        drawLine(c.accent.copy(alpha = 0.22f * c.bloom * near * fade), a, b, 9f * d)
        drawLine(heat.copy(alpha = near * fade), a, b, (2.5f + w.lit) * d)
        if (w.charge < 0.98f) drawCircle(heat, 3f * d, b, alpha = near * fade)
    }

    // Back fired: the current carries on up and down the edge.
    if (w.fired && out) {
        val run = 1f - (1f - (w.since / 0.32f).coerceAtMost(1f)).let { it * it * it }
        for (end in intArrayOf(-1, 1)) {
            val tip = w.anchor + end * (30f + run * (HALF + 110f))
            val a = Offset(2f * d, tip * d); val b = Offset(2f * d, (tip - end * 90f * (1f - run * 0.6f)) * d)
            drawLine(c.bg.copy(alpha = 0.6f * fade), a, b, 9f * d)
            drawLine(heat.copy(alpha = fade), a, b, 4f * d)
        }
        // Afterimages where the plate has been, the oldest going first.
        for (i in 0..2) {
            val a = (1f - w.since / (0.20f + i * 0.05f)).coerceIn(0f, 1f)
            val at = w.from * (1f - i * 0.32f)
            if (a > 0f && at > w.x) plate(path, at, w.y, 1f, when (i) { 0 -> c.alert; 1 -> c.signal; else -> c.accent }, a, null, c, pointsAtEdge)
        }
    }
    if (w.x > 4f) plate(path, w.x, w.y, 0.72f + 0.28f * w.charge + 0.12f * w.lit, c.accent, if (w.fired && out) near else near * fade, w.lit, c, pointsAtEdge, bend = w.charge)
}

/** The cut plate at the head of the wire. [lit] fills it; null draws only its outline, for an afterimage. The bar on it bends into an arrow with the wire. */
private fun DrawScope.plate(path: Path, x: Float, y: Float, size: Float, color: Color, alpha: Float, lit: Float?, c: NeonColors, pointsAtEdge: Boolean, bend: Float = 1f) {
    val u = density * size
    val cx = x * density; val cy = y * density
    fun cut(u: Float) = path.apply {
        reset()
        moveTo(cx - 17 * u, cy - 23 * u); lineTo(cx + 6 * u, cy - 23 * u); lineTo(cx + 17 * u, cy - 12 * u)
        lineTo(cx + 17 * u, cy + 23 * u); lineTo(cx - 6 * u, cy + 23 * u); lineTo(cx - 17 * u, cy + 12 * u); close()
    }
    if (lit == null) drawPath(cut(u), color.copy(alpha = 0.22f * alpha))
    else {
        // It lights from the middle out, so it is never a muddy half-colour.
        drawPath(cut(u), c.bg.copy(alpha = alpha))
        if (lit > 0.02f) drawPath(cut(u * lit), color.copy(alpha = alpha))
        cut(u)
    }
    drawPath(path, color.copy(alpha = alpha), style = Stroke(2f * density, join = StrokeJoin.Miter))
    if (lit == null) return
    // Always points left, whichever edge you pull: it means back, not forward.
    val s = 5.5f * u * bend * if (pointsAtEdge) -1 else 1
    path.apply { reset(); moveTo(cx - s, cy - 10 * u); lineTo(cx + s, cy); lineTo(cx - s, cy + 10 * u) }
    drawPath(path, (if (lit > 0.35f) c.onAccent else color).copy(alpha = alpha), style = Stroke(3.5f * u, cap = StrokeCap.Square, join = StrokeJoin.Miter))
}
