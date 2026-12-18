package dev.coollauncher.ui.neon

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The two "boot" sequences that play once when the phone is unlocked. */
enum class UnlockFxKind { Braindance, Cyberpsychosis }

/** Full-intensity lengths. Subtle plays them shorter and softer. */
private const val BRAINDANCE_MS = 1500
private const val PSYCHOSIS_MS = 1650

/** Plays one sequence from start to finish, then calls [onDone] so the overlay can go. */
@Composable
fun UnlockFxOverlay(kind: UnlockFxKind, intensity: Float, running: Boolean = true, onDone: () -> Unit) {
    val t = remember { Animatable(0f) }
    val base = if (kind == UnlockFxKind.Braindance) BRAINDANCE_MS else PSYCHOSIS_MS
    val duration = (base * (0.6f + 0.4f * intensity)).toInt()
    // While not running it holds its first frame, so it can sit ready behind the lock screen
    // and cover the home screen the moment the lock screen goes away.
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        t.animateTo(1f, tween(duration, easing = LinearEasing))
        onDone()
    }
    UnlockFxFrame(kind, t.value, intensity)
}

/** One frame of a sequence at progress [t] (0 to 1). Split out so tests can render any moment. */
@Composable
fun UnlockFxFrame(kind: UnlockFxKind, t: Float, intensity: Float, modifier: Modifier = Modifier.fillMaxSize()) {
    val c = LocalNeon.current
    val measurer = rememberTextMeasurer()
    Canvas(modifier) {
        when (kind) {
            UnlockFxKind.Braindance -> braindance(t, intensity, c, measurer)
            UnlockFxKind.Cyberpsychosis -> psychosis(t, intensity, c, measurer)
        }
    }
}

private fun smooth(a: Float, b: Float, x: Float): Float {
    val k = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return k * k * (3 - 2 * k)
}

/** A short spike centred on [at], [width] wide: the shape of one heartbeat flash. */
private fun pulse(t: Float, at: Float, width: Float): Float {
    val d = kotlin.math.abs(t - at) / width
    return (1f - d).coerceIn(0f, 1f).let { it * it }
}

private val RED = Color(0xFFFF2448)
private val GREEN = Color(0xFF24FF6A)
private val BLUE = Color(0xFF2A6BFF)

private fun display(size: Float) = TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Bold, fontSize = size.sp, letterSpacing = 2.sp)
private fun mono(size: Float) = TextStyle(fontFamily = NeonType.mono, fontWeight = FontWeight.Medium, fontSize = size.sp, letterSpacing = 1.6.sp)

private fun DrawScope.centred(m: TextMeasurer, text: String, style: TextStyle, y: Float, color: Color, dx: Float = 0f, alpha: Float = 1f, blend: BlendMode = BlendMode.SrcOver) {
    var layout = m.measure(text, style)
    val maxW = size.width * 0.9f
    if (layout.size.width > maxW) {
        // Shrink long lines (big fonts, narrow phones) so they never run off the screen.
        layout = m.measure(text, style.copy(fontSize = style.fontSize * (maxW / layout.size.width)))
    }
    drawText(layout, color, Offset((size.width - layout.size.width) / 2f + dx, y - layout.size.height / 2f), alpha = alpha, blendMode = blend)
}

/**
 * Braindance boot. The screen goes dark, the picture splits into red, green and blue layers,
 * scanlines roll down, "BD SYNC" climbs from 78% to 100%, then the layers snap together into
 * one sharp image with a flash and the whole thing fades away to show the phone.
 */
private fun DrawScope.braindance(t: Float, k: Float, c: NeonColors, m: TextMeasurer) {
    val w = size.width
    val h = size.height
    val fade = if (t < 0.72f) 1f else 1f - smooth(0.72f, 1f, t)
    val veil = (0.62f + 0.33f * k) * fade
    drawRect(Color.Black, alpha = veil)

    // Scanlines, and one bright band rolling down the screen twice.
    val step = px(6)
    var y = 0f
    while (y < h) { drawRect(Color.White, Offset(0f, y), Size(w, 1f), alpha = 0.05f * fade); y += step }
    val roll = ((t * 2.2f) % 1f) * (h + px(160)) - px(80)
    drawRect(c.signal, Offset(0f, roll), Size(w, px(70)), alpha = 0.09f * fade * k)

    // How far apart the colour layers are: wide at first, closing to zero as sync completes.
    val focus = smooth(0.08f, 0.6f, t)
    val wobble = sin(t * 40f) * px(3) * (1f - focus)
    val split = (1f - focus) * px(26) * k + wobble
    val snapped = t >= 0.62f
    val sync = when {
        t < 0.1f -> null
        else -> (78 + 22 * smooth(0.1f, 0.6f, t)).toInt().coerceAtMost(100)
    }
    val cy = h * 0.46f
    val title = "BRAINDANCE"
    val line = if (sync == null) "BD SYNC  --%" else "BD SYNC  $sync%"
    if (!snapped) {
        // Additive colour layers: where they overlap they add up to white.
        for ((col, dx) in listOf(RED to -split, GREEN to 0f, BLUE to split)) {
            centred(m, title, display(44f), cy, col, dx, alpha = fade, blend = BlendMode.Plus)
            centred(m, line, mono(15f), cy + px(54), col, dx * 0.7f, alpha = fade, blend = BlendMode.Plus)
        }
    } else {
        centred(m, title, display(44f), cy, c.accent, alpha = fade)
        centred(m, line, mono(15f), cy + px(54), c.signal, alpha = fade)
    }

    // Sync bar under the readout.
    val barW = min(w * 0.6f, px(300))
    val barX = (w - barW) / 2f
    val barY = cy + px(78)
    drawRect(c.line, Offset(barX, barY), Size(barW, px(3)), alpha = fade)
    val filled = ((sync ?: 0) / 100f)
    drawRect(if (snapped) c.accent else c.signal, Offset(barX, barY), Size(barW * filled, px(3)), alpha = fade)

    // Chamfered frame corners, split like the text until focus.
    val frame = Rect(w * 0.1f, h * 0.3f, w * 0.9f, h * 0.64f)
    val frameCols = if (snapped) listOf(c.accent to 0f) else listOf(RED to -split, GREEN to 0f, BLUE to split)
    for ((col, dx) in frameCols) corners(frame.translate(dx, 0f), px(22), col, fade, if (snapped) BlendMode.SrcOver else BlendMode.Plus)

    // The snap: a white line rips across the middle and the screen flashes once.
    val flash = pulse(t, 0.63f, 0.05f)
    if (flash > 0f) {
        drawRect(Color.White, alpha = 0.22f * flash * k)
        val lw = w * smooth(0.6f, 0.68f, t)
        drawRect(Color.White, Offset((w - lw) / 2f, cy - px(1)), Size(lw, px(2)), alpha = flash)
    }
    centred(m, "COOL.OS // SYNC", mono(10f), h - px(60), c.dim, alpha = fade * 0.9f)
}

private fun DrawScope.corners(r: Rect, len: Float, col: Color, alpha: Float, blend: BlendMode) {
    val s = Stroke(width = px(2))
    val p = Path().apply {
        moveTo(r.left, r.top + len); lineTo(r.left, r.top + len * 0.35f); lineTo(r.left + len * 0.35f, r.top); lineTo(r.left + len, r.top)
        moveTo(r.right - len, r.top); lineTo(r.right, r.top); lineTo(r.right, r.top + len)
        moveTo(r.right, r.bottom - len); lineTo(r.right, r.bottom - len * 0.35f); lineTo(r.right - len * 0.35f, r.bottom); lineTo(r.right - len, r.bottom)
        moveTo(r.left + len, r.bottom); lineTo(r.left, r.bottom); lineTo(r.left, r.bottom - len)
    }
    drawPath(p, col, alpha = alpha, style = s, blendMode = blend)
}

private val PSYCHO_LINES = listOf(
    "NEURAL LOAD CRITICAL", "RELIC MALFUNCTION", "CYBERWARE OVERLOAD // 117%",
    "SYNAPSE DESYNC", "HUMANITY 12%", "ICE BREACH DETECTED", "REALITY FILTER: FAIL",
)
private const val SCRAMBLE = "!<>-_\\/[]{}=+*^?#%01ΞΔ"

/**
 * Cyberpsychosis spike. Red hazard frames flicker on a heartbeat, the screen tears into
 * offset colour slices, warnings scramble across it ("NEURAL LOAD CRITICAL",
 * "RELIC MALFUNCTION"), then the noise drains out and it settles on "STABILIZED".
 */
private fun DrawScope.psychosis(t: Float, k: Float, c: NeonColors, m: TextMeasurer) {
    val w = size.width
    val h = size.height
    val fade = if (t < 0.8f) 1f else 1f - smooth(0.8f, 1f, t)
    val calm = smooth(0.62f, 0.8f, t) // 0 = full spike, 1 = stabilised
    drawRect(Color.Black, alpha = (0.55f + 0.35f * k) * fade)

    // Heartbeat: two double-beats, each flashing the hazard frame and tinting the screen red.
    val beat = max(max(pulse(t, 0.06f, 0.05f), pulse(t, 0.17f, 0.05f)), max(pulse(t, 0.4f, 0.05f), pulse(t, 0.51f, 0.05f)))
    if (beat > 0f) drawRect(c.alert, alpha = 0.22f * beat * k * fade)
    hazardFrame(px(14), c.alert, (0.35f + 0.65f * beat) * (1f - calm) * fade)

    // Tearing: a new set of offset slices every ~45 ms.
    val tick = (t * 36).toInt()
    val rnd = Random(tick * 7919 + 13)
    val slices = ((6 + 10 * k) * (1f - calm)).toInt()
    repeat(slices) {
        val sy = rnd.nextFloat() * h
        val sh = px(4 + rnd.nextFloat() * 40)
        val dx = (rnd.nextFloat() - 0.5f) * px(60) * k
        val col = if (rnd.nextBoolean()) c.alert else c.signal
        drawRect(col, Offset(dx, sy), Size(w, sh), alpha = (0.18f + rnd.nextFloat() * 0.4f) * fade)
        drawRect(Color.White, Offset(rnd.nextFloat() * w, sy), Size(rnd.nextFloat() * w * 0.3f, px(1.5f)), alpha = 0.5f * fade)
    }

    // Warnings scattered across the screen, each with a red/cyan split.
    val count = ((2 + 3 * k) * (1f - calm)).toInt()
    repeat(count) {
        val text = PSYCHO_LINES[rnd.nextInt(PSYCHO_LINES.size)]
        val ty = h * (0.12f + rnd.nextFloat() * 0.76f)
        val layout = m.measure(text, mono(12f + rnd.nextInt(6)))
        val tx = rnd.nextFloat() * max(1f, w - layout.size.width)
        drawText(layout, c.signal, Offset(tx - px(2), ty), alpha = 0.8f * fade)
        drawText(layout, c.alert, Offset(tx + px(2), ty), alpha = 0.9f * fade)
    }

    // The headline: scrambled while spiking, resolving to STABILIZED as it calms down.
    val cy = h * 0.46f
    if (calm < 1f) {
        val head = "NEURAL LOAD CRITICAL"
        val resolved = (head.length * smooth(0.05f, 0.45f, t)).toInt()
        val shown = buildString {
            head.forEachIndexed { i, ch -> append(if (i < resolved || ch == ' ') ch else SCRAMBLE[rnd.nextInt(SCRAMBLE.length)]) }
        }
        val jx = (rnd.nextFloat() - 0.5f) * px(10) * (1f - calm)
        centred(m, shown, display(30f), cy, c.signal, jx - px(3), alpha = (1f - calm) * (1f - calm) * fade)
        centred(m, shown, display(30f), cy, c.alert, jx + px(3), alpha = (1f - calm) * (1f - calm) * fade)
        centred(m, "RELIC MALFUNCTION // HOLD STILL", mono(12f), cy + px(40), c.text, alpha = (1f - calm) * (1f - calm) * fade * (if (tick % 3 == 0) 0.3f else 1f))
    }
    if (calm > 0f) {
        centred(m, "STABILIZED", display(34f), cy, c.accent, alpha = calm * fade)
        centred(m, "COOL.OS // NEURAL LOAD 34%", mono(12f), cy + px(40), c.signal, alpha = calm * fade)
    }
}

/** A thick border with diagonal warning stripes, like a hazard tape frame. */
private fun DrawScope.hazardFrame(thick: Float, col: Color, alpha: Float) {
    if (alpha <= 0.01f) return
    val frame = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(0f, 0f, size.width, size.height))
        addRect(Rect(thick, thick, size.width - thick, size.height - thick))
    }
    clipPath(frame) {
        drawRect(col, alpha = alpha)
        val gap = thick * 1.6f
        var x = -size.height
        while (x < size.width) {
            drawLine(Color.Black, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = thick * 0.55f, alpha = alpha)
            x += gap
        }
    }
}

private fun DrawScope.px(v: Float) = v * density
private fun DrawScope.px(v: Int) = v * density

// ---- Power off: "jack out" ----

/** How much of the real home screen is left at progress [t]: (scaleX, scaleY). */
fun powerOffScale(t: Float): Pair<Float, Float> {
    val sy = 1f - 0.994f * smooth(0.06f, 0.46f, t)
    val sx = 1f - 0.99f * smooth(0.48f, 0.7f, t)
    return sx to sy
}

/** A short burst of tearing at the start, fed to Modifier.neonTear on the home screen. */
fun powerOffTear(t: Float): Float = pulse(t, 0.06f, 0.08f) * 0.9f

/**
 * Drawn over the home screen while it collapses like an old CRT tube switching off: the
 * picture glitches, squeezes into a glowing line with red and cyan ghosts, the line pulls in
 * to a dot that fades, and "JACKING OUT" resolves underneath before the screen goes dark.
 */
@Composable
fun PowerOffFx(t: Float, modifier: Modifier = Modifier.fillMaxSize()) {
    val c = LocalNeon.current
    val m = rememberTextMeasurer()
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val (sx, sy) = powerOffScale(t)
        val bandH = max(px(2f), h * sy)
        val bandW = w * sx
        // The squeezed picture glows brighter the thinner it gets.
        val glow = smooth(0.2f, 0.5f, t) * (1f - smooth(0.72f, 0.92f, t))
        if (glow > 0f) {
            drawRect(Color.White, Offset((w - bandW) / 2f, cy - bandH / 2f), Size(bandW, bandH), alpha = 0.9f * glow)
            val g = px(3f) * (1f - smooth(0.6f, 0.8f, t)) + px(1f)
            drawRect(c.alert, Offset((w - bandW) / 2f - g, cy - bandH / 2f - g), Size(bandW, px(1.5f)), alpha = 0.8f * glow, blendMode = BlendMode.Plus)
            drawRect(c.signal, Offset((w - bandW) / 2f + g, cy + bandH / 2f + g), Size(bandW, px(1.5f)), alpha = 0.8f * glow, blendMode = BlendMode.Plus)
        }
        // The last dot of light.
        val dot = smooth(0.62f, 0.7f, t) * (1f - smooth(0.78f, 0.96f, t))
        if (dot > 0f) {
            drawCircle(c.signal, px(18f), Offset(w / 2f, cy), alpha = 0.25f * dot)
            drawCircle(Color.White, px(4f), Offset(w / 2f, cy), alpha = dot)
        }
        // Scrambled text resolving underneath.
        val textA = smooth(0.14f, 0.24f, t) * (1f - smooth(0.82f, 0.95f, t))
        if (textA > 0f) {
            val head = "JACKING OUT"
            val rnd = Random((t * 40).toInt() * 31 + 7)
            val resolved = (head.length * smooth(0.18f, 0.6f, t)).toInt()
            val shown = buildString { head.forEachIndexed { i, ch -> append(if (i < resolved || ch == ' ') ch else SCRAMBLE[rnd.nextInt(SCRAMBLE.length)]) } }
            val y = cy + px(56f)
            centred(m, shown, display(26f), y, c.signal, -px(2f), alpha = textA)
            centred(m, shown, display(26f), y, c.alert, px(2f), alpha = textA)
            centred(m, "NEURAL LINK SEVERED // SEE YOU SOON", mono(11f), y + px(34f), c.dim, alpha = textA)
        }
    }
}
