package dev.coollauncher.ui.neon

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Four parts of the city. The view moves to another one every hour. */
enum class District(val sign: String) {
    Core("CORPO CORE"), Docks("DEAD HARBOUR"), Stacks("THE STACKS"), Lantern("LANTERN ROW");
}

/** One district an hour. The day shifts the order, so nine o'clock isn't always the same place. */
fun districtAt(now: LocalDateTime): District = District.entries[(now.hour + now.dayOfYear) % 4]

/** What falls on each part of town, in order. Arranged so no weather ever follows itself, even as the hour changes the view. */
private fun skiesOf(d: District): List<CityWeather> = when (d) {
    District.Core -> listOf(CityWeather.Clear, CityWeather.Rain, CityWeather.Storm, CityWeather.Fog)
    District.Docks -> listOf(CityWeather.Rain, CityWeather.Fog, CityWeather.Storm, CityWeather.Snow)
    District.Stacks -> listOf(CityWeather.Rain, CityWeather.Storm, CityWeather.Snow, CityWeather.Clear)
    District.Lantern -> listOf(CityWeather.Sakura, CityWeather.Snow, CityWeather.Rain, CityWeather.Storm)
}

/** The city makes its own weather, new every quarter of an hour; each district goes through its four. */
fun cityWeatherAt(now: LocalDateTime): CityWeather = skiesOf(districtAt(now))[(now.minute / 15 + now.dayOfYear) % 4]

/*
 * The painters. Each district has a middle layer, with a landmark that carries the battery's light
 * column on the right, and a near layer: the street you stand in. All of them are painted once,
 * off the main thread, into the same three bitmaps, so four districts cost no more than one.
 */

internal fun Painter.paintMid(g: Canvas): Rect = when (s.district) {
    District.Core -> coreMid(g)
    District.Docks -> docksMid(g)
    District.Stacks -> stacksMid(g)
    District.Lantern -> lanternMid(g)
}

internal fun Painter.paintNear(g: Canvas) {
    when (s.district) {
        District.Core -> coreNear(g)
        District.Docks -> docksNear(g)
        District.Stacks -> stacksNear(g)
        District.Lantern -> lanternNear(g)
    }
    streetShadow(g)
}

// ---------------------------------------------------------------- shared pieces

private val Painter.face get() = lerp(sky.ink, weathered(sky.mid), 0.34f)
private val Painter.nearFace get() = lerp(sky.ink, weathered(sky.mid), 0.10f)
/** How lit anything mains-powered is: signs and lamps fail with the battery. */
private val Painter.mains get() = if (s.battery < 10) 0.25f else sky.bright

private fun Painter.box(g: Canvas, l: Float, t: Float, r: Float, b: Float, col: Color) {
    p.color = col.toArgb()
    g.drawRect(l, t, r, b, p)
}

private fun Painter.line(g: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, wide: Float, col: Color) {
    p.color = col.toArgb(); p.strokeWidth = wide * d
    g.drawLine(x0, y0, x1, y1, p)
}

/** A bent glass tube: a blurred halo with a crisp line on top. */
private fun Painter.tube(g: Canvas, path: Path, col: Color, wide: Float = 2f) {
    p.style = Paint.Style.STROKE
    p.maskFilter = BlurMaskFilter(6 * d, BlurMaskFilter.Blur.NORMAL)
    p.strokeWidth = wide * 2.4f * d
    p.color = col.copy(alpha = 0.55f * mains).toArgb()
    g.drawPath(path, p)
    p.maskFilter = null
    p.strokeWidth = wide * d
    p.color = lerp(sky.ink, lerp(col, Color.White, 0.25f), 0.25f + 0.75f * mains).toArgb()
    g.drawPath(path, p)
    p.style = Paint.Style.FILL
}

/** A pool of light with no visible lamp. */
private fun Painter.pool(g: Canvas, x: Float, y: Float, r: Float, col: Color, a: Float) {
    p.color = android.graphics.Color.BLACK
    p.shader = RadialGradient(x, y, r, col.copy(alpha = a * mains).toArgb(), col.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
    g.drawCircle(x, y, r, p)
    p.shader = null
}

private fun Painter.person(g: Canvas, x: Float, feet: Float, k: Float = 1f) {
    p.color = sky.ink.toArgb()
    g.drawCircle(x, feet - 9 * d * k, 1.9f * d * k, p)
    g.drawRect(x - 2.2f * d * k, feet - 7.4f * d * k, x + 2.2f * d * k, feet, p)
}

/** Windows on a fixed threshold each, so a draining battery puts them out one at a time. */
private fun Painter.lights(g: Canvas, r: Rect, cw: Float, ch: Float, seed: Int, share: Float) {
    val rnd = Random(seed)
    var y = r.top
    while (y + ch * 0.6f < r.bottom) {
        var x = r.left
        while (x + cw * 0.7f < r.right) {
            val on = power * share > rnd.nextFloat()
            val tone = Color(windowTones[rnd.nextInt(windowTones.size)])
            box(g, x, y, x + cw * 0.62f, y + ch * 0.52f, if (on) tone.copy(alpha = 0.55f + 0.45f * rnd.nextFloat()) else Color.Black.copy(alpha = 0.22f))
            x += cw
        }
        y += ch
    }
}

// ---------------------------------------------------------------- Dead Harbour

private fun Painter.docksMid(g: Canvas): Rect {
    val crest = s.crest.toFloat()
    val far = lerp(face, low, 0.30f)
    // The bridge out of town, strung between two pylons.
    val deck = crest + h * 0.205f
    val tops = listOf(w * 0.06f, w * 0.56f)
    for (px in tops) {
        val top = crest + h * 0.022f
        for (leg in listOf(-7f, 6f)) box(g, px + leg * d, top, px + (leg + 3.4f) * d, h, far)
        for (k in 0..4) box(g, px - 7 * d, top + (4 + k * 34) * d, px + 9 * d, top + (7 + k * 34) * d, far)
        glowDot(g, px + d, top - 2 * d, c.alert, 2f)
    }
    p.style = Paint.Style.STROKE
    fun cable(x0: Float, x1: Float, y0: Float, y1: Float) {
        // The curve and its hangers share one formula, so they always meet.
        val path = Path()
        for (i in 0..30) {
            val u = i / 30f
            val x = x0 + (x1 - x0) * u
            val y = y0 + (y1 - y0) * u + (deck - 8 * d - (y0 + (y1 - y0) * u)) * (1f - (2 * u - 1f) * (2 * u - 1f))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            if (i % 2 == 1) line(g, x, y, x, deck, 0.8f, far)
        }
        p.strokeWidth = 1.8f * d; p.color = far.toArgb(); g.drawPath(path, p)
    }
    val pt = crest + h * 0.03f
    cable(tops[0], tops[1], pt, pt)
    cable(-w * 0.44f, tops[0], pt, pt)
    cable(tops[1], w * 1.06f, pt, pt)
    p.style = Paint.Style.FILL
    box(g, -bleed, deck, w + bleed, deck + 5 * d, far)
    var lx = -bleed
    var i = 0
    while (lx < w + bleed) { box(g, lx, deck + 1.2f * d, lx + 3 * d, deck + 2.6f * d, lerp(far, if (i++ % 3 == 0) c.alert else Color(0xFFFFD79A), 0.85f * mains)); lx += 9 * d }

    // A freighter, in no hurry, its bridge house still up.
    val hull = lerp(sky.ink, Color(0xFF8A2438), 0.62f * sky.bright)
    val keel = h * GROUND
    val hy = h * 0.722f
    p.color = hull.toArgb()
    g.drawPath(Path().apply { moveTo(w * 0.24f, hy); lineTo(w * 0.80f, hy); lineTo(w * 0.755f, keel); lineTo(w * 0.29f, keel); close() }, p)
    box(g, w * 0.24f, hy, w * 0.80f, hy + 2.2f * d, lerp(hull, Color.White, 0.35f * sky.bright))
    box(g, w * 0.262f, hy + 20 * d, w * 0.782f, hy + 22 * d, lerp(hull, Color.White, 0.20f * sky.bright))
    crates(g, w * 0.435f, hy, w * 0.72f, 5, 22 * d, 9.5f * d, 77, dark = 0.60f)
    box(g, w * 0.315f, hy - 66 * d, w * 0.420f, hy, lerp(face, Color(0xFFC9D4E0), 0.42f * sky.bright))
    lights(g, Rect(w * 0.327f, hy - 60 * d, w * 0.414f, hy - 4 * d), 7 * d, 9 * d, 31, 0.8f)
    box(g, w * 0.300f, hy - 71 * d, w * 0.435f, hy - 65 * d, face)
    box(g, w * 0.350f, hy - 94 * d, w * 0.386f, hy - 71 * d, lerp(hull, Color.Black, 0.2f))
    box(g, w * 0.350f, hy - 89 * d, w * 0.386f, hy - 83 * d, lerp(sky.ink, c.sign(5), 0.7f * sky.bright))

    crane(g, w * 0.36f, crest + h * 0.075f, w * 0.40f, lerp(face, c.sign(3), 0.20f * sky.bright), 0.58f)
    crane(g, w * 0.955f, crest + h * 0.115f, w * 0.30f, lerp(face, c.sign(3), 0.12f * sky.bright), 0.40f)

    // The harbour light: a concrete stem with the battery in it, under a glass crown.
    val tx = w * 0.785f
    val top = crest + 4 * d
    val stem = lerp(sky.ink, face, 0.62f)
    p.color = stem.toArgb()
    g.drawPath(Path().apply { moveTo(tx - 21 * d, top + 44 * d); lineTo(tx + 21 * d, top + 44 * d); lineTo(tx + 33 * d, h); lineTo(tx - 33 * d, h); close() }, p)
    p.color = Color.Black.copy(alpha = 0.28f).toArgb()
    g.drawPath(Path().apply { moveTo(tx - 21 * d, top + 44 * d); lineTo(tx - 13 * d, top + 44 * d); lineTo(tx - 19 * d, h); lineTo(tx - 33 * d, h); close() }, p)
    p.color = stem.toArgb()
    g.drawPath(Path().apply { moveTo(tx - 37 * d, top + 22 * d); lineTo(tx + 37 * d, top + 22 * d); lineTo(tx + 22 * d, top + 46 * d); lineTo(tx - 22 * d, top + 46 * d); close() }, p)
    box(g, tx - 31 * d, top + 6 * d, tx + 31 * d, top + 22 * d, lerp(sky.ink, c.signal, 0.62f * mains))
    for (k in 0..6) box(g, tx + (-31 + k * 10) * d, top + 6 * d, tx + (-29.4f + k * 10) * d, top + 22 * d, stem)
    box(g, tx - 35 * d, top + 2 * d, tx + 35 * d, top + 6 * d, stem)
    box(g, tx - 1.2f * d, top - 34 * d, tx + 1.2f * d, top + 2 * d, stem)
    box(g, tx - 12 * d, top - 15 * d, tx + 12 * d, top - 11 * d, stem)
    pool(g, tx, top + 14 * d, 74 * d, c.signal, 0.30f)
    glowDot(g, tx, top - 34 * d, c.alert, 2.2f)
    val col = battery(g, Rect(tx - 7 * d, top + 60 * d, tx + 7 * d, minOf(crest + h * 0.30f, h * 0.735f)))
    fadeFeet(g, low)
    return col
}

/** A quay crane: two legs, a boom reaching left over the water, and a box on the hook. */
private fun Painter.crane(g: Canvas, x: Float, top: Float, reach: Float, col: Color, hook: Float) {
    val foot = h * GROUND
    val beam = top + 40 * d
    p.style = Paint.Style.STROKE
    line(g, x - 15 * d, foot, x - 9 * d, beam, 4.6f, col)
    line(g, x + 25 * d, foot, x + 17 * d, beam, 4.6f, col)
    line(g, x - 9 * d, beam, x + 2 * d, top, 3f, col)
    line(g, x + 17 * d, beam, x + 2 * d, top, 3f, col)
    var y = beam + 34 * d
    while (y < foot - 20 * d) { line(g, x - 12 * d, y, x + 21 * d, y, 2.6f, col); line(g, x - 12 * d, y, x + 21 * d, y - 34 * d, 1.4f, col); y += 34 * d }
    // The boom, with its lattice and the stays that hold it up.
    line(g, x - reach, beam, x + 46 * d, beam, 4f, col)
    line(g, x - reach, beam - 7 * d, x + 46 * d, beam - 7 * d, 1.6f, col)
    var bx = x - reach
    var up = false
    while (bx < x + 40 * d) { line(g, bx, if (up) beam - 7 * d else beam, bx + 8 * d, if (up) beam else beam - 7 * d, 1f, col); bx += 8 * d; up = !up }
    line(g, x + 2 * d, top, x - reach * 0.92f, beam - 7 * d, 1.3f, col)
    line(g, x + 2 * d, top, x - reach * 0.5f, beam - 7 * d, 1.3f, col)
    line(g, x + 2 * d, top, x + 44 * d, beam - 7 * d, 1.3f, col)
    val hx = x - reach * hook
    val hy = beam + h * 0.052f
    line(g, hx - 5 * d, beam, hx - 9 * d, hy, 1f, col)
    line(g, hx + 5 * d, beam, hx + 9 * d, hy, 1f, col)
    p.style = Paint.Style.FILL
    crate(g, hx - 14 * d, hy, 28 * d, 12 * d, c.sign(9), null)
    box(g, x + 26 * d, beam - 15 * d, x + 46 * d, beam - 4 * d, col)
    glowDot(g, x + 2 * d, top - d, c.alert, 2f)
    glowDot(g, x - reach, beam - 9 * d, c.alert, 1.6f)
}

private fun Painter.crate(g: Canvas, x: Float, y: Float, cw: Float, ch: Float, hue: Color, code: String?, dark: Float = 0.46f) {
    val col = lerp(sky.ink, hue, dark * (0.35f + 0.65f * sky.bright))
    box(g, x, y, x + cw - d, y + ch - d, col)
    p.color = Color.Black.copy(alpha = 0.24f).toArgb()
    var lx = x + 2.4f * d
    while (lx < x + cw - 2 * d) { g.drawRect(lx, y + 1.4f * d, lx + 1.1f * d, y + ch - 2.2f * d, p); lx += 3.4f * d }
    box(g, x, y, x + cw - d, y + 1.2f * d, lerp(col, Color.White, 0.22f * sky.bright))
    if (code != null) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = latin; fontVariationSettings = "'wght' 800"; textSize = ch * 0.44f; textAlign = Paint.Align.CENTER; color = Color.White.copy(alpha = 0.55f * sky.bright).toArgb() }
        g.drawText(code, x + cw / 2, y + ch * 0.66f, tp)
    }
}

/** Stacked containers standing on [floor], as uneven as they get left. */
private fun Painter.crates(g: Canvas, x0: Float, floor: Float, x1: Float, high: Int, cw: Float, ch: Float, seed: Int, codes: Boolean = false, dark: Float = 0.46f) {
    val r = Random(seed)
    val codeNames = listOf("NULL", "HZ-9", "07", "MRCY", "K44", "空")
    var x = x0
    while (x + cw <= x1 + 1) {
        val n = (high - r.nextInt(3)).coerceAtLeast(1)
        for (k in 1..n) crate(g, x, floor - k * ch, cw, ch, c.sign(listOf(9, 3, 1, 13, 7, 0, 4)[r.nextInt(7)]), if (codes && r.nextInt(2) == 0) codeNames[r.nextInt(codeNames.size)] else null, dark)
        x += cw
    }
}

private fun Painter.docksNear(g: Canvas) {
    val ink = sky.ink
    val ground = h * GROUND
    // The quay you're standing on, with its lamps burning in the mist.
    box(g, -bleed, ground - 9 * d, w + bleed, h, lerp(ink, weathered(sky.mid), 0.16f))
    var x = -bleed
    while (x < w + bleed) { box(g, x, ground - 9 * d, x + 9 * d, ground - 6.4f * d, lerp(ink, c.sign(5), 0.55f * mains)); x += 18 * d }
    crates(g, -bleed, ground - 9 * d, w * 0.165f, 6, w * 0.13f, h * 0.0245f, 5, codes = true, dark = 0.36f)
    crates(g, w * 0.165f, ground - 9 * d, w * 0.30f, 3, w * 0.13f, h * 0.0245f, 12, codes = true, dark = 0.36f)
    crates(g, w * 0.86f, ground - 9 * d, w * 1.13f, 5, w * 0.13f, h * 0.0245f, 23, codes = true, dark = 0.36f)
    for (lamp in listOf(0.37f, 0.60f, 0.80f)) {
        val px = w * lamp
        val top = h * 0.700f
        box(g, px, top, px + 2.4f * d, ground, ink)
        box(g, px - 13 * d, top, px + 2.4f * d, top + 2 * d, ink)
        pool(g, px - 9 * d, top + 4 * d, 40 * d, Color(0xFFFFC46B), 0.42f)
        box(g, px - 14 * d, top + 2 * d, px - 4 * d, top + 4.6f * d, lerp(ink, Color(0xFFFFE2AE), 0.35f + 0.65f * mains))
        // The cone it throws on the quay.
        p.color = android.graphics.Color.BLACK
        p.shader = LinearGradient(0f, top + 4 * d, 0f, ground, Color(0xFFFFC46B).copy(alpha = 0.24f * mains).toArgb(), Color(0xFFFFC46B).copy(alpha = 0.03f).toArgb(), Shader.TileMode.CLAMP)
        g.drawPath(Path().apply { moveTo(px - 14 * d, top + 4 * d); lineTo(px - 4 * d, top + 4 * d); lineTo(px + 17 * d, ground - 9 * d); lineTo(px - 35 * d, ground - 9 * d); close() }, p)
        p.shader = null
    }
    for ((hx, k) in listOf(0.335f to 1.3f, 0.355f to 1.2f, 0.565f to 1.35f, 0.70f to 1.2f, 0.775f to 1.3f)) person(g, w * hx, ground - 8 * d, k)
    // Bollards, and a mooring line gone slack.
    for (b in listOf(0.44f, 0.52f, 0.66f)) { box(g, w * b, ground - 17 * d, w * b + 6 * d, ground - 8 * d, ink); box(g, w * b - 2 * d, ground - 18 * d, w * b + 8 * d, ground - 15 * d, ink) }
    p.style = Paint.Style.STROKE
    p.color = ink.toArgb(); p.strokeWidth = 1.6f * d
    g.drawPath(Path().apply { moveTo(w * 0.525f, ground - 16 * d); quadTo(w * 0.60f, ground - 6 * d, w * 0.655f, h * 0.742f) }, p)
    p.style = Paint.Style.FILL
    bladeSign(g, w * 0.215f, h * 0.672f, "港", c.sign(9), 24f)
    bladeSign(g, w * 0.02f, h * 0.622f, "PIER 9", c.sign(3), 14f)
    bladeSign(g, w * 0.875f, h * 0.650f, "冷凍", c.sign(6), 17f, stacked = true)
}

// ---------------------------------------------------------------- The Stacks

private fun Painter.stacksMid(g: Canvas): Rect {
    val crest = s.crest.toFloat()
    // Four hundred floors of rent. The slabs overlap the way they were built: badly.
    slab(g, -w * 0.10f, w * 0.30f, crest + h * 0.052f, lerp(face, low, 0.10f), 301, null)
    slab(g, w * 0.44f, w * 0.27f, crest + h * 0.088f, lerp(face, low, 0.16f), 303, null)
    slab(g, w * 0.165f, w * 0.31f, crest + h * 0.016f, face, 302, "07")
    slab(g, w * 0.905f, w * 0.25f, crest + h * 0.125f, lerp(face, low, 0.10f), 304, null)
    // Walkways between them, because nobody goes down to the street.
    for ((y, x0, x1) in listOf(Triple(0.138f, 0.44f, 0.72f), Triple(0.196f, 0.44f, 0.72f), Triple(0.170f, 0.86f, 0.94f))) {
        val yy = crest + h * y
        box(g, w * x0, yy, w * x1, yy + 9 * d, lerp(sky.ink, face, 0.55f))
        var x = w * x0 + 3 * d
        while (x < w * x1 - 5 * d) { box(g, x, yy + 2.4f * d, x + 5 * d, yy + 6 * d, lerp(sky.ink, Color(0xFFFFD79A), 0.75f * mains * (0.3f + 0.7f * power))); x += 8 * d }
    }
    // The lift tower everyone shares, with the battery riding in the shaft.
    val x = w * 0.70f
    val bw = w * 0.17f
    val top = crest + 4 * d
    val dark = lerp(sky.ink, face, 0.55f)
    box(g, x, top, x + bw, h, dark)
    box(g, x, top, x + bw * 0.2f, h, lerp(dark, Color.Black, 0.35f))
    for (k in 0..40) { val y = top + (28 + k * 13) * d; if (y < h) { box(g, x, y, x + bw * 0.28f, y + 3 * d, lerp(dark, low, 0.28f)); box(g, x + bw * 0.72f, y, x + bw, y + 3 * d, lerp(dark, low, 0.28f)) } }
    // Machine room and a rack of dishes on the roof.
    box(g, x - 5 * d, top, x + bw + 5 * d, top + 5 * d, lerp(dark, low, 0.30f))
    box(g, x + bw * 0.20f, top - 13 * d, x + bw * 0.62f, top, dark)
    for (k in 0..2) { p.color = dark.toArgb(); g.drawArc(RectF(x + bw * (0.04f + 0.34f * k), top - 23 * d, x + bw * (0.04f + 0.34f * k) + 17 * d, top - 6 * d), 20f, 180f, true, p) }
    box(g, x + bw * 0.80f, top - 42 * d, x + bw * 0.80f + 1.6f * d, top, dark)
    glowDot(g, x + bw * 0.80f + 0.8f * d, top - 42 * d, c.alert, 2f)
    val col = battery(g, Rect(x + bw * 0.38f, top + 34 * d, x + bw * 0.62f, minOf(crest + h * 0.30f, h * 0.735f)))
    bladeSign(g, w * 0.575f, minOf(crest + h * 0.228f, h * 0.650f), "貸間", c.sign(7), 15f, stacked = true)
    fadeFeet(g, low)
    return col
}

/** A housing slab: a concrete frame of identical boxes, each one somebody's whole home. */
private fun Painter.slab(g: Canvas, x: Float, bw: Float, top: Float, col: Color, seed: Int, number: String?) {
    val r = Random(seed)
    p.color = android.graphics.Color.BLACK
    p.shader = LinearGradient(0f, top, 0f, h * GROUND, col.toArgb(), lerp(col, low, 0.28f).toArgb(), Shader.TileMode.CLAMP)
    // Teeth along the roof: water tanks, plant rooms, somebody's illegal extra floor.
    val body = Path().apply {
        addRect(x, top + 12 * d, x + bw, h, Path.Direction.CW)
        var tx = x + 4 * d
        while (tx < x + bw - 14 * d) { val tw = (9 + r.nextInt(16)) * d; addRect(tx, top + r.nextInt(9) * d, minOf(tx + tw, x + bw), top + 13 * d, Path.Direction.CW); tx += tw + (4 + r.nextInt(12)) * d }
    }
    g.drawPath(body, p)
    p.shader = null
    val frame = lerp(col, low, 0.34f)
    val hole = lerp(col, Color.Black, 0.50f)
    val cw = 15.5f * d
    val ch = 12.5f * d
    val cols = ((bw - 6 * d) / cw).toInt()
    val x0 = x + (bw - cols * cw) / 2
    var y = top + 20 * d
    var row = 0
    while (y < h * GROUND) {
        if (row % 9 == 8) { // a service floor: vents, and a strip of tired light
            box(g, x, y + 2 * d, x + bw, y + ch - 3 * d, lerp(col, Color.Black, 0.35f))
            box(g, x, y + 4.6f * d, x + bw, y + 5.8f * d, lerp(col, c.sign(seed), 0.75f * mains))
        } else for (i in 0 until cols) {
            val bx = x0 + i * cw
            box(g, bx, y, bx + cw - 2.2f * d, y + ch - 2.6f * d, hole)
            val need = r.nextFloat()
            val tone = Color(windowTones[r.nextInt(windowTones.size)])
            if (power * 0.74f > need) {
                box(g, bx, y, bx + cw - 2.2f * d, y + ch - 2.6f * d, tone.copy(alpha = 0.50f + 0.40f * r.nextFloat()))
                if (r.nextInt(3) == 0) box(g, bx + 2 * d + r.nextInt(6) * d, y + 3 * d, bx + 5.4f * d + r.nextInt(5) * d, y + ch - 2.6f * d, hole)
            }
            // The balcony rail, and now and then washing or an aircon box on it.
            box(g, bx, y + ch - 5.4f * d, bx + cw - 2.2f * d, y + ch - 2.6f * d, frame)
            when (r.nextInt(9)) {
                0 -> for (k in 0..2) box(g, bx + (1.5f + k * 4) * d, y + ch - 5 * d, bx + (4.4f + k * 4) * d, y + ch + 1.5f * d, lerp(sky.ink, c.sign(r.nextInt(14)), 0.55f * sky.bright))
                1 -> box(g, bx + 7 * d, y + ch - 7.4f * d, bx + 13 * d, y + ch - 2.6f * d, lerp(frame, Color.White, 0.18f * sky.bright))
            }
        }
        y += ch
        row++
    }
    box(g, x, top + 12 * d, x + 3.4f * d, h, lerp(col, Color.Black, 0.40f))
    box(g, x + bw - 1.4f * d, top + 12 * d, x + bw, h, frame)
    // The block's number, painted four floors high.
    if (number != null) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = latin; fontVariationSettings = "'wght' 900"; textSize = 50 * d; textAlign = Paint.Align.CENTER; color = lerp(col, Color.White, 0.60f).copy(alpha = 0.72f * (0.3f + 0.7f * sky.bright)).toArgb() }
        g.drawText(number, maxOf(x + bw * 0.5f, 46 * d), h * 0.648f, tp)
    }
}

private fun Painter.stacksNear(g: Canvas) {
    val ink = sky.ink
    val ground = h * GROUND
    // Ground floor: shutters, stalls, whoever is still up.
    slum(g, floors = 0.62f)
    // The overhead line, and the last train on it.
    val rail = h * 0.712f
    val steel = lerp(ink, weathered(sky.mid), 0.13f)
    for (k in 0..4) {
        val px = w * (0.02f + 0.245f * k)
        box(g, px, rail, px + 13 * d, ground, steel)
        box(g, px, rail, px + 3.4f * d, ground, lerp(steel, low, 0.22f))
        p.color = steel.toArgb()
        g.drawPath(Path().apply { moveTo(px - 15 * d, rail + 9 * d); lineTo(px + 28 * d, rail + 9 * d); lineTo(px + 13 * d, rail + 25 * d); lineTo(px, rail + 25 * d); close() }, p)
    }
    val th = 25 * d
    val tl = w * 0.17f
    val tr = w * 0.80f
    val shell = lerp(ink, Color(0xFFA9B4C6), 0.34f * sky.bright)
    p.color = shell.toArgb()
    g.drawPath(Path().apply { moveTo(-bleed, rail - th); lineTo(tr - 15 * d, rail - th); quadTo(tr, rail - th * 0.95f, tr + 9 * d, rail - 2 * d); lineTo(-bleed, rail - 2 * d); close() }, p)
    box(g, -bleed, rail - th * 0.26f, tr + 7 * d, rail - th * 0.16f, lerp(ink, c.sign(1), 0.30f + 0.65f * mains))
    var x = -bleed + 4 * d
    var k = 0
    while (x < tr - 22 * d) {
        if (k++ % 7 == 6) { box(g, x, rail - th, x + 2 * d, rail - 2 * d, ink); x += 6 * d; continue }
        box(g, x, rail - th * 0.80f, x + 11 * d, rail - th * 0.40f, lerp(ink, Color(0xFFFFEBC0), 0.22f + 0.70f * mains))
        // Commuters, asleep on their feet.
        if (x > tl && hash(k) < 0.6f) { p.color = ink.copy(alpha = 0.85f).toArgb(); g.drawCircle(x + 5.5f * d, rail - th * 0.60f, 1.9f * d, p); g.drawRect(x + 3.2f * d, rail - th * 0.53f, x + 7.8f * d, rail - th * 0.40f, p) }
        x += 14 * d
    }
    glowDot(g, tr + 4 * d, rail - 8 * d, Color(0xFFFFEBC0), 2.4f)
    box(g, -bleed, rail - 2 * d, w + bleed, rail + 9 * d, steel)
    box(g, -bleed, rail - 2 * d, w + bleed, rail - 0.6f * d, lerp(steel, low, 0.45f))
    // Overhead wire masts.
    for (m in listOf(0.055f, 0.545f, 0.93f)) { box(g, w * m, rail - 47 * d, w * m + 2.6f * d, rail, ink); box(g, w * m - 14 * d, rail - 44 * d, w * m + 2 * d, rail - 42.4f * d, ink) }
    box(g, -bleed, rail - 38 * d, w + bleed, rail - 37 * d, ink)
    bladeSign(g, w * 0.215f, h * 0.738f, "LAUNDRY", c.sign(9), 11f)
    bladeSign(g, w * 0.585f, h * 0.736f, "質", c.sign(0), 18f)
    bladeSign(g, w * 0.90f, h * 0.728f, "薬局", c.sign(2), 15f, stacked = true)
}

// ---------------------------------------------------------------- Lantern Row

private fun Painter.lanternMid(g: Canvas): Rect {
    val crest = s.crest.toFloat()
    // Back wall of the quarter: narrow houses of chance, each with its name up the side.
    val back = lerp(face, low, 0.12f)
    tower(g, -w * 0.10f, w * 0.18f, crest + h * 0.085f, back, 401, 3, 8f * d, 0.55f)
    tower(g, w * 0.55f, w * 0.13f, crest + h * 0.120f, back, 402, 1, 8f * d, 0.55f)
    tower(g, w * 0.93f, w * 0.18f, crest + h * 0.105f, back, 403, 0, 8f * d, 0.55f)

    // The wheel. It hasn't stopped for anyone since it was switched on.
    val cx = w * 0.315f
    val cy = crest + h * 0.150f
    val r = minOf(w * 0.275f, h * 0.130f)
    val steel = lerp(face, sky.ink, 0.35f)
    p.style = Paint.Style.STROKE
    line(g, cx, cy, cx - r * 0.55f, h * GROUND, 6f, steel)
    line(g, cx, cy, cx + r * 0.55f, h * GROUND, 6f, steel)
    for (k in 0 until 16) { val a = k * Math.PI.toFloat() / 8f; line(g, cx, cy, cx + cos(a) * r, cy + sin(a) * r, if (k % 2 == 0) 1.6f else 0.9f, lerp(steel, c.sign(1), 0.25f * mains)) }
    p.style = Paint.Style.FILL
    tube(g, Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }, c.sign(1), 2.6f)
    tube(g, Path().apply { addCircle(cx, cy, r * 0.80f, Path.Direction.CW) }, c.sign(9), 1.5f)
    tube(g, Path().apply { addCircle(cx, cy, r * 0.20f, Path.Direction.CW) }, c.sign(0), 2f)
    for (k in 0 until 16) {
        val a = k * Math.PI.toFloat() / 8f
        val gx = cx + cos(a) * r
        val gy = cy + sin(a) * r
        val on = power * 1.05f > hash(k + 900)
        p.color = lerp(steel, sky.ink, 0.5f).toArgb()
        g.drawRoundRect(gx - 6.5f * d, gy - 1.5f * d, gx + 6.5f * d, gy + 10 * d, 3 * d, 3 * d, p)
        box(g, gx - 4.5f * d, gy + 1.4f * d, gx + 4.5f * d, gy + 6 * d, if (on) lerp(sky.ink, Color(windowTones[k % windowTones.size]), 0.9f) else sky.ink)
    }

    // The pagoda: seven roofs, and the battery burning up its spine.
    val px = w * 0.785f
    val top = crest + 2 * d
    val foot = h * 0.80f
    val tiers = 7
    val rise = (foot - top - 26 * d) / tiers
    val wall = lerp(sky.ink, lerp(face, Color(0xFF6B1230), 0.45f), 0.75f)
    val tile = lerp(sky.ink, face, 0.45f)
    for (k in tiers - 1 downTo 0) {
        val y = top + 26 * d + k * rise
        val half = (26 + k * 4.4f) * d
        box(g, px - half * 0.74f, y + 6 * d, px + half * 0.74f, y + rise + 8 * d, wall)
        // Paper windows either side of the column.
        for (sideOf in listOf(-1f, 1f)) for (q in 0..1) {
            val wx = px + sideOf * (13 + q * 9.5f) * d
            if (kotlin.math.abs(wx - px) < half * 0.70f) box(g, wx - 3 * d, y + 14 * d, wx + 3 * d, y + rise - 3 * d, if (power > hash(k * 5 + q + (if (sideOf > 0) 40 else 60)) * 0.95f) lerp(sky.ink, Color(0xFFFFB45E), 0.80f * sky.bright) else lerp(wall, Color.Black, 0.3f))
        }
        roof(g, px, y + 9 * d, half * 1.22f, 15 * d, tile, c.sign(if (k % 2 == 0) 8 else 0))
    }
    box(g, px - 1.6f * d, top - 32 * d, px + 1.6f * d, top + 26 * d, tile)
    for (k in 0..3) box(g, px - (5.4f - k) * d, top - (2 + k * 6) * d, px + (5.4f - k) * d, top - (0.2f + k * 6) * d, lerp(tile, c.sign(0), 0.6f * mains))
    glowDot(g, px, top - 33 * d, c.alert, 2.2f)
    val col = battery(g, Rect(px - 6.5f * d, top + 44 * d, px + 6.5f * d, minOf(crest + h * 0.30f, h * 0.735f)))

    bladeSign(g, w * 0.578f, minOf(crest + h * 0.180f, h * 0.61f), "大当り", c.sign(5), 15f, stacked = true)
    fadeFeet(g, low)
    return col
}

/** A tiled roof with its corners turned up, edged in tube light. */
private fun Painter.roof(g: Canvas, x: Float, y: Float, half: Float, tall: Float, tile: Color, edge: Color) {
    p.color = tile.toArgb()
    g.drawPath(Path().apply {
        moveTo(x - half * 0.42f, y - tall); lineTo(x + half * 0.42f, y - tall)
        quadTo(x + half * 0.62f, y - tall * 0.12f, x + half, y - tall * 0.42f)
        quadTo(x + half * 0.72f, y + tall * 0.24f, x + half * 0.55f, y + tall * 0.12f)
        lineTo(x - half * 0.55f, y + tall * 0.12f)
        quadTo(x - half * 0.72f, y + tall * 0.24f, x - half, y - tall * 0.42f)
        quadTo(x - half * 0.62f, y - tall * 0.12f, x - half * 0.42f, y - tall); close()
    }, p)
    tube(g, Path().apply { moveTo(x - half, y - tall * 0.42f); quadTo(x - half * 0.72f, y + tall * 0.24f, x - half * 0.50f, y + tall * 0.12f); lineTo(x + half * 0.50f, y + tall * 0.12f); quadTo(x + half * 0.72f, y + tall * 0.24f, x + half, y - tall * 0.42f) }, edge, 1.5f)
}

private fun Painter.lantern(g: Canvas, x: Float, y: Float, k: Float, hue: Color) {
    pool(g, x, y + 6 * d * k, 22 * d * k, hue, 0.50f)
    p.color = lerp(sky.ink, hue, 0.25f + 0.72f * mains).toArgb()
    g.drawOval(RectF(x - 5.4f * d * k, y, x + 5.4f * d * k, y + 12 * d * k), p)
    p.color = lerp(sky.ink, Color(0xFFFFE9B0), 0.25f + 0.72f * mains).toArgb()
    g.drawOval(RectF(x - 2.2f * d * k, y + 2 * d * k, x + 2.2f * d * k, y + 10 * d * k), p)
    box(g, x - 2.6f * d * k, y - 0.8f * d * k, x + 2.6f * d * k, y + 1 * d * k, sky.ink)
    box(g, x - 2.6f * d * k, y + 11 * d * k, x + 2.6f * d * k, y + 13 * d * k, sky.ink)
}

/** A cherry tree in full bloom, lit from below by the stalls. */
private fun Painter.cherry(g: Canvas, x: Float, y: Float, r: Float, seed: Int) {
    val rnd = Random(seed)
    val bark = lerp(sky.ink, Color(0xFF4A2A2E), 0.45f * sky.bright)
    p.style = Paint.Style.STROKE
    p.strokeCap = Paint.Cap.ROUND
    line(g, x + 3 * d, h * GROUND, x - 1 * d, y + r * 0.45f, 6f, bark)
    for ((dx, dy, wide) in listOf(Triple(-0.62f, -0.10f, 3.2f), Triple(0.55f, -0.18f, 3f), Triple(-0.10f, -0.42f, 2.6f), Triple(0.78f, 0.22f, 2f))) line(g, x, y + r * 0.50f, x + dx * r, y + dy * r, wide, bark)
    p.strokeCap = Paint.Cap.BUTT
    p.style = Paint.Style.FILL
    pool(g, x, y, r * 1.7f, Color(0xFFFF8FC2), 0.34f)
    // Shade first, then blossom, then the light catching the top of it.
    for ((tone, n, lift) in listOf(Triple(Color(0xFF8E2F62), 70, 0.10f), Triple(Color(0xFFE76BA4), 120, 0f), Triple(Color(0xFFFFC2DC), 90, -0.14f))) {
        repeat(n) {
            val a = rnd.nextFloat() * 6.283f
            val q = kotlin.math.sqrt(rnd.nextFloat())
            // Three clouds of blossom rather than one ball.
            val lobe = rnd.nextInt(3)
            val ox = listOf(-0.52f, 0.50f, 0.02f)[lobe]
            val oy = listOf(0.06f, 0.00f, -0.34f)[lobe]
            p.color = lerp(sky.ink, tone, 0.25f + 0.70f * sky.bright).copy(alpha = 0.92f).toArgb()
            g.drawCircle(x + (ox + cos(a) * q * 0.58f) * r, y + (oy + lift + sin(a) * q * 0.36f) * r, (1.6f + rnd.nextFloat() * 3.2f) * d, p)
        }
    }
    // What's already fallen.
    repeat(34) { p.color = lerp(sky.ink, Color(0xFFFF9CC8), 0.75f * sky.bright).toArgb(); g.drawCircle(x + (rnd.nextFloat() - 0.5f) * r * 3.4f, h * GROUND - rnd.nextFloat() * 3 * d, (0.7f + rnd.nextFloat() * 0.6f) * d, p) }
}

/**
 * Snow lying on every ledge: the layer's own outline in white, with the same outline knocked out a
 * few pixels lower. It finds the roofs, wires and gate beams by itself, whatever the district.
 */
internal fun Painter.settleSnow(layer: android.graphics.Bitmap, floor: Int, deep: Float) {
    val end = minOf(floor, layer.height)
    val cap = android.graphics.Bitmap.createBitmap(layer.width, end, android.graphics.Bitmap.Config.ARGB_8888)
    val g = Canvas(cap)
    g.drawBitmap(layer, 0f, 0f, null)
    g.drawColor(lerp(sky.ink, Color(0xFFE6F0FF), 0.18f + 0.64f * sky.bright).toArgb(), android.graphics.PorterDuff.Mode.SRC_ATOP)
    g.drawBitmap(layer, 0f, deep * d, Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) })
    Canvas(layer).drawBitmap(cap, 0f, 0f, null)
    cap.recycle()
}

private fun Painter.lanternNear(g: Canvas) {
    val ink = sky.ink
    val ground = h * GROUND
    slum(g, floors = 0.55f)
    if (s.weather == CityWeather.Sakura) { cherry(g, w * 0.255f, h * 0.678f, w * 0.135f, 61); cherry(g, w * 0.705f, h * 0.692f, w * 0.115f, 62) }
    // The gate into the quarter. You walk under it going in; fewer walk out.
    val red = lerp(ink, Color(0xFFE0283C), 0.22f + 0.38f * sky.bright)
    val gx = w * 0.49f
    for (leg in listOf(-1f, 1f)) { val x = gx + leg * w * 0.155f; box(g, x - 5 * d, h * 0.700f, x + 5 * d, ground, red); box(g, x - 7 * d, ground - 11 * d, x + 7 * d, ground, ink); box(g, x - 5 * d, h * 0.700f, x - 2.6f * d, ground, lerp(red, Color.Black, 0.35f)) }
    box(g, gx - w * 0.195f, h * 0.7215f, gx + w * 0.195f, h * 0.7215f + 6 * d, red)
    p.color = red.toArgb()
    g.drawPath(Path().apply { moveTo(gx - w * 0.245f, h * 0.688f); quadTo(gx, h * 0.7035f, gx + w * 0.245f, h * 0.688f); lineTo(gx + w * 0.225f, h * 0.703f); quadTo(gx, h * 0.7125f, gx - w * 0.225f, h * 0.703f); close() }, p)
    tube(g, Path().apply { moveTo(gx - w * 0.245f, h * 0.688f); quadTo(gx, h * 0.7035f, gx + w * 0.245f, h * 0.688f) }, c.sign(0), 1.6f)

    // Two houses, eave over eave, doors open.
    for (left in listOf(true, false)) {
        val x0 = if (left) -bleed else w * 0.845f
        val x1 = if (left) w * 0.175f else w + bleed
        val cx = (x0 + x1) / 2
        val wall = lerp(ink, lerp(sky.mid, Color(0xFF6B1230), 0.5f), 0.22f)
        box(g, x0, h * 0.655f, x1, ground, wall)
        for (f in 0..2) {
            val y = h * (0.672f + 0.043f * f)
            var x = x0 + 5 * d
            while (x < x1 - 8 * d) {
                val on = power > hash((x / d).roundToInt() + f * 31) * 0.9f
                box(g, x, y + 4 * d, x + 9 * d, y + h * 0.026f, if (on) lerp(ink, Color(0xFFFFA24E), 0.62f * sky.bright) else lerp(wall, Color.Black, 0.35f))
                box(g, x + 4 * d, y + 4 * d, x + 5 * d, y + h * 0.026f, wall); box(g, x, y + 11 * d, x + 9 * d, y + 12 * d, wall)
                x += 12.5f * d
            }
            roof(g, cx, y, (x1 - x0) * 0.60f, 13 * d, ink, c.sign(if (left) 8 else 1))
        }
    }
    // Lanterns strung across the street.
    for ((n, y0, drop) in listOf(Triple(9, 0.640f, 0.030f), Triple(7, 0.662f, 0.044f))) {
        val a = w * 0.17f
        val b = w * 0.85f
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.1f * d; p.color = ink.toArgb()
        g.drawPath(Path().apply { moveTo(a, h * y0); quadTo((a + b) / 2, h * (y0 + drop * 2), b, h * y0) }, p)
        p.style = Paint.Style.FILL
        for (i in 1 until n) { val u = i / n.toFloat(); lantern(g, a + (b - a) * u, h * (y0 + drop * 4 * u * (1 - u)), if (n == 9) 0.85f else 1.15f, c.sign(listOf(8, 0, 8, 1)[i % 4])) }
    }
    bladeSign(g, w * 0.165f, h * 0.700f, "賭場", c.sign(8), 17f, stacked = true)
    bladeSign(g, w * 0.012f, h * 0.612f, "BAR", c.sign(9), 18f)
    bladeSign(g, w * 0.875f, h * 0.603f, "占い", c.sign(4), 17f, stacked = true)
}
