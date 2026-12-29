package dev.coollauncher.ui.neon

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

private fun DrawScope.layer(img: ImageBitmap, x: Float, y: Float, w: Float, h: Float, power: Float, alpha: Float = 1f) {
    drawImage(
        img, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()), alpha = alpha,
        colorFilter = if (power < 0.99f) ColorFilter.tint(lerp(Color(0xFF101418), Color.White, power), BlendMode.Modulate) else null,
    )
}

/** Sky, sun and the far skyline. Goes behind the clock. [shift] is the sideways swipe, [rise] the drawer. */
@Composable
fun CityBack(art: CityArt?, colors: NeonColors, phase: SkyPhase, shift: () -> Float, rise: () -> Float, time: FloatState, modifier: Modifier = Modifier, flow: () -> Float = { 1f }) {
    val sky = remember(phase) { skyOf(phase) }
    // Its own layer, so 24 redraws a second in front don't redraw this too.
    Canvas(modifier.fillMaxSize().graphicsLayer()) {
        if (art == null) {
            drawRect(Brush.verticalGradient(listOf(sky.top, sky.mid, sky.low, sky.ink)))
            return@Canvas
        }
        val x = -size.width * BLEED + shift() * size.width * 0.018f
        drawRect(sky.ink)
        layer(art.layers.back, x, -rise() * size.height * 0.03f, size.width * (1 + BLEED * 2), size.height.toFloat(), 1f)
        // A storm lights the sky now and then: one soft double flash, about every 19 seconds.
        if (art.spec.weather == CityWeather.Storm) {
            val t = time.floatValue % 19f
            val a = if (t < 0.12f) 0.30f else if (t in 0.22f..0.6f) 0.22f * (1f - (t - 0.22f) / 0.38f) else 0f
            // Fades with the rain, or a city that rests mid-flash would stay lit.
            if (a > 0f && time.floatValue > 6f) drawRect(Color(0xFFD9ECFF).copy(alpha = a * colors.bloom * flow()))
        }
    }
}

/** The city in front of the clock: towers, traffic, weather, then the near street. */
@Composable
fun CityFront(
    art: CityArt?,
    colors: NeonColors,
    /** Memory in use, 0..1: how busy the sky lanes are. */
    traffic: () -> Float,
    charging: Boolean,
    /** 1 = lit, 0 = blackout. */
    power: () -> Float,
    shift: () -> Float,
    rise: () -> Float,
    time: FloatState,
    modifier: Modifier = Modifier,
    /** The hologram ad, where it hangs, and how glitched it is (0..1). */
    holo: HoloArt? = null,
    holoAt: Rect = Rect.Zero,
    glitch: () -> Float = { 0f },
    /** How much of the weather is falling, 0..1; it fades as the city comes to rest. */
    flow: () -> Float = { 1f },
    /** Where the clock ends now. An older, taller skyline is cut here until the new one is painted. */
    crest: Int = 0,
    /** Do Not Disturb: the landmark wears the crossed-out ring in red. */
    quiet: Boolean = false,
) {
    if (art == null) return
    val lines = remember { FloatArray(4 * 170) }
    val paint = remember { Paint().apply { strokeCap = Paint.Cap.BUTT } }
    val holoLayer = rememberGraphicsLayer()
    val holoCache = remember(holoLayer) { HoloCache(holoLayer) }
    Canvas(modifier.fillMaxSize().graphicsLayer()) {
        val w = size.width
        val h = size.height
        val pw = power()
        val sx = shift() * w
        val ry = rise() * h
        clipRect(-w * BLEED, if (crest > art.spec.crest + 2.dp.toPx()) crest - ry * 0.07f else -h, w * (1 + BLEED), h * 2) {
            layer(art.layers.mid, -w * BLEED + sx * 0.045f, art.midTop - ry * 0.07f, w * (1 + BLEED * 2), art.midHeight.toFloat(), pw)
        }

        // Charging: a bright cell climbs the tower's column.
        if (charging && pw > 0.9f) {
            val k = (time.floatValue * 0.55f) % 1f
            val col = art.column
            val y = col.bottom - col.height * k
            drawRect(Color.White.copy(alpha = 0.75f * (1f - k * 0.6f) * colors.bloom), Offset(col.left + sx * 0.045f, y - ry * 0.07f), Size(col.width, 7.dp.toPx()))
        }
        if (quiet) drawQuiet(art, colors, sx * 0.045f, -ry * 0.07f, pw)
        val t = time.floatValue
        drawTraffic(t, traffic(), art, colors, sx * 0.055f, -ry * 0.08f)
        if (holo != null) drawHolo(holo, holoAt.translate(sx * 0.06f, -ry * 0.10f), colors, t, glitch(), pw, holoCache)
        layer(art.layers.near, -w * BLEED + sx * 0.08f, art.nearTop - ry * 0.13f, w * (1 + BLEED * 2), h - art.nearTop + ry * 0.13f, pw)

        val fl = flow()
        if (fl > 0.01f) when (art.spec.weather) {
            CityWeather.Rain -> drawRain(t, 90, 1f, lines, paint, colors, fl)
            CityWeather.Storm -> drawRain(t, 165, 1.35f, lines, paint, colors, fl)
            CityWeather.Sakura -> drawPetals(t, lines, paint, colors, fl)
            CityWeather.Snow -> drawSnow(t, lines, paint, colors, fl)
            else -> Unit
        }
    }
}

/** Nullcorp's mark, lit red over the landmark's light column. It means what it says: nothing gets in. */
private fun DrawScope.drawQuiet(art: CityArt, c: NeonColors, dx: Float, dy: Float, power: Float) {
    val at = Offset(art.column.center.x + dx, art.column.top - 24.dp.toPx() + dy)
    val r = size.width * 0.0268f
    val red = c.alert
    val a = 0.25f + 0.75f * power
    drawCircle(Brush.radialGradient(listOf(red.copy(alpha = 0.55f * a), red.copy(alpha = 0f)), at, r * 3.4f), r * 3.4f, at)
    // A dark plate, so it reads on any building and covers the mark painted on Nullcorp's own.
    drawCircle(Color(0xFF12060A), r * 1.62f, at)
    for ((col, wide) in listOf(red.copy(alpha = 0.45f * a) to 6.dp.toPx(), lerp(red, Color.White, 0.25f).copy(alpha = a) to 3.dp.toPx())) {
        drawCircle(col, r, at, style = Stroke(wide))
        drawLine(col, at + Offset(-r * 1.05f, r * 1.05f), at + Offset(r * 1.05f, -r * 1.05f), wide)
    }
}

internal fun hash(i: Int): Float {
    val x = sin(i * 12.9898f) * 43758.547f
    return x - floor(x)
}

private fun DrawScope.drawRain(t: Float, n: Int, speed: Float, buf: FloatArray, paint: Paint, c: NeonColors, flow: Float) {
    val w = size.width
    val h = size.height
    val slant = w * 0.28f / h
    // Two depths, each one draw call.
    for (depth in 0..1) {
        val count = if (depth == 0) n * 2 / 3 else n / 3
        val len = (if (depth == 0) 13.dp else 26.dp).toPx()
        for (i in 0 until count) {
            val k = i + depth * 500
            val fall = (hash(k * 2) + t * speed * (if (depth == 0) 1.1f else 1.75f) * (0.85f + 0.3f * hash(k * 2 + 1))) % 1f
            val y = fall * (h + len * 2) - len
            val x = hash(k * 7 + 3) * w * 1.3f - y * slant
            buf[i * 4] = x; buf[i * 4 + 1] = y; buf[i * 4 + 2] = x - len * slant; buf[i * 4 + 3] = y + len
        }
        paint.strokeWidth = (if (depth == 0) 0.8.dp else 1.2.dp).toPx()
        paint.color = lerp(Color.White, c.signal, 0.25f).copy(alpha = (if (depth == 0) 0.20f else 0.30f) * flow * c.bloom).toArgb()
        drawContext.canvas.nativeCanvas.drawLines(buf, 0, count * 4, paint)
    }
}

/** Snow at three depths, each one draw call. */
private fun DrawScope.drawSnow(t: Float, buf: FloatArray, paint: Paint, c: NeonColors, flow: Float) {
    paint.strokeCap = Paint.Cap.ROUND
    for (depth in 0..2) {
        val n = listOf(70, 40, 16)[depth]
        for (i in 0 until n) {
            val k = i + depth * 200
            val fall = (hash(k * 3 + 2) + t * (0.030f + 0.022f * depth) * (0.8f + 0.4f * hash(k * 3))) % 1f
            buf[i * 2] = hash(k * 3 + 1) * size.width + sin(t * 0.7f + k) * (8 + 6 * depth).dp.toPx()
            buf[i * 2 + 1] = fall * (size.height + 12.dp.toPx()) - 6.dp.toPx()
        }
        paint.strokeWidth = (2.0f + 1.5f * depth).dp.toPx()
        paint.color = Color.White.copy(alpha = (0.42f + 0.18f * depth) * flow * c.bloom).toArgb()
        drawContext.canvas.nativeCanvas.drawPoints(buf, 0, n * 2, paint)
    }
    paint.strokeCap = Paint.Cap.BUTT
}

/** Cherry petals: short round-ended strokes that swing and turn over as they fall. Two draw calls. */
private fun DrawScope.drawPetals(t: Float, buf: FloatArray, paint: Paint, c: NeonColors, flow: Float) {
    val w = size.width
    val h = size.height
    paint.strokeCap = Paint.Cap.ROUND
    for (depth in 0..1) {
        val n = if (depth == 0) 34 else 16
        val big = (if (depth == 0) 2.6.dp else 4.4.dp).toPx()
        for (i in 0 until n) {
            val k = i + depth * 300
            val fall = (hash(k * 2 + 7) + t * (if (depth == 0) 0.045f else 0.075f) * (0.7f + 0.6f * hash(k * 3))) % 1f
            val swing = sin(t * (0.8f + hash(k) * 0.7f) + k)
            val x = ((hash(k * 5 + 1) + fall * 0.35f) % 1.1f) * w + swing * 20.dp.toPx()
            val y = fall * (h + big * 8) - big * 4
            // Turning over: the stroke shortens to a dot and lengthens again.
            val turn = t * (1.1f + hash(k * 7)) + k * 1.7f
            val half = big * 0.75f * abs(cos(turn * 0.8f)) + 0.1f
            val dx = cos(turn) * half
            val dy = sin(turn) * half
            buf[i * 4] = x - dx; buf[i * 4 + 1] = y - dy; buf[i * 4 + 2] = x + dx; buf[i * 4 + 3] = y + dy
        }
        paint.strokeWidth = big
        paint.color = lerp(Color(0xFFFF9CC8), Color.White, if (depth == 0) 0.10f else 0.35f).copy(alpha = (if (depth == 0) 0.62f else 0.88f) * flow * (0.4f + 0.6f * c.bloom)).toArgb()
        drawContext.canvas.nativeCanvas.drawLines(buf, 0, n * 4, paint)
    }
    paint.strokeCap = Paint.Cap.BUTT
}

/** Sky lanes. Full memory is rush hour; a cleared phone is an empty sky. */
private fun DrawScope.drawTraffic(t: Float, load: Float, art: CityArt, c: NeonColors, dx: Float, dy: Float) {
    val w = size.width
    val h = size.height
    val lanes = 5
    val n = (load * 44).roundToInt()
    for (i in 0 until n) {
        val lane = i % lanes
        val left = lane % 2 == 0
        val speed = 0.030f + 0.016f * hash(lane + 40) + 0.006f * hash(i)
        val u = (hash(i * 5 + 9) + t * speed) % 1f
        val x = (if (left) 1f - u else u) * w * 1.2f - w * 0.1f
        // Lanes run on a slight slope between the crest and the near rooftops.
        val base = art.spec.crest + h * (0.085f + 0.047f * lane)
        val y = base + (x / w - 0.5f) * h * (if (left) 0.018f else -0.014f) + dy
        val len = (5 + 5 * hash(i + 70)).dp.toPx()
        val body = if (left) c.alert else Color(0xFFFFE9C4)
        val a = (0.55f + 0.45f * hash(i + 11)) * (0.4f + 0.6f * c.bloom)
        val tail = if (left) len * 2.4f else -len * 2.4f
        drawLine(body.copy(alpha = a * 0.28f), Offset(x + dx, y), Offset(x + dx + tail, y), 1.4.dp.toPx())
        drawLine(lerp(body, Color.White, 0.25f).copy(alpha = a), Offset(x + dx, y), Offset(x + dx + (if (left) len else -len) * 0.5f, y), 2.2.dp.toPx())
    }
}
