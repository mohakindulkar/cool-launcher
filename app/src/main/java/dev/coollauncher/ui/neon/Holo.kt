package dev.coollauncher.ui.neon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.system.PhoneState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.random.Random

/** What tapping an ad does. Most just skip to the next one; some fix the thing they're selling. */
enum class AdTap { Next, ClearRam, BatterySaver }

/** One hologram ad. [hue] picks a sign colour; [side] is the vertical kanji. */
data class Ad(val head: String, val body: String, val side: String, val hue: Int, val tap: AdTap = AdTap.Next)

/**
 * The billboard is a targeted ad: it reads your phone the way everything in this town does.
 * Whatever is wrong right now comes first, then the usual corporate noise. Nothing leaves
 * the phone; it only looks at what the gauges already show.
 */
fun adsFor(phone: PhoneState, weather: CityWeather, tempC: Int?, hour: Int): List<Ad> = buildList {
    if (phone.battery < 15 && !phone.charging) add(Ad("RUNNING ON FUMES", "Tap for battery saver.", "電力", 6, AdTap.BatterySaver))
    if (phone.hot) add(Ad("YOU ARE OVERHEATING", "Put the phone down. Coolant sold separately.", "冷却", 9))
    if (phone.ramFraction > 0.80f) add(Ad("MEMORY FULL", "Tap to forget everything.", "記憶", 1, AdTap.ClearRam))
    if (phone.charging) add(if (phone.battery >= 100) Ad("FULL. NOW LEAVE.", "Every extra minute is billed.", "満電", 2) else Ad("DRINK UP", "Grid power, metered by the breath.", "充電", 2))
    when (weather) {
        CityWeather.Rain -> add(Ad("ACID RAIN TONIGHT", "Umbrella ¥900. New skin ¥90,000.", "酸性雨", 9))
        CityWeather.Storm -> add(Ad("STAY INDOORS", "The lightning is not covered by your plan.", "雷雨", 9))
        CityWeather.Fog -> add(Ad("BREATHE LESS", "Clean air, by subscription.", "空気", 2))
        else -> Unit
    }
    if (tempC != null && tempC >= 36) add(Ad("${tempC}° AND RISING", "Shade is a premium feature.", "猛暑", 3))
    if (hour < 5) add(Ad("SLEEP IS FOR THE INSURED", "Shift starts in ${6 - hour} ${if (hour == 5) "hour" else "hours"}.", "不眠", 1))
    if (hour in 5..9) add(Ad("RISE. GRIND. REPAY.", "Your debt woke up before you.", "労働", 0))
    add(Ad("UPGRADE YOUR EYES", "First month free. Then we take them back.", "義眼", 1))
    add(Ad("OWN NOTHING", "Hands to rent, ¥40 a day.", "賃貸", 1))
    add(Ad("YOUR DATA MISSES YOU", "It's happier with us.", "電脳", 9))
    add(Ad("TRUST THE TOWER", "We can see your house from here.", "信用", 0))
}

/** An ad measured and ready to throw onto the city. */
class HoloArt(val ad: Ad, val head: TextLayoutResult, val body: TextLayoutResult, val brand: TextLayoutResult, val side: List<TextLayoutResult>, val height: Float)

@Composable
fun rememberHolo(ad: Ad?, widthPx: Float): HoloArt? {
    val m = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(ad, widthPx, density) {
        if (ad == null) return@remember null
        with(density) {
            val room = Constraints(maxWidth = (widthPx - 58.dp.toPx()).toInt().coerceAtLeast(1))
            val head = m.measure(ad.head, TextStyle(fontFamily = NeonType.narrow, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 30.sp), constraints = room, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val body = m.measure(ad.body, TextStyle(fontFamily = NeonType.body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp), constraints = room, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val brand = m.measure("NULLCORP", TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Bold, fontSize = 11.sp))
            val side = ad.side.map { m.measure(it.toString(), TextStyle(fontWeight = FontWeight.Black, fontSize = 19.sp, lineHeight = 21.sp)) }
            val h = maxOf(30.dp.toPx() + head.size.height + 5.dp.toPx() + body.size.height + 12.dp.toPx(), 34.dp.toPx() + side.sumOf { it.size.height })
            HoloArt(ad, head, body, brand, side, h)
        }
    }
}

/** The ad as one finished picture, redrawn only when it changes instead of 30 times a second. */
class HoloCache(val layer: GraphicsLayer) { internal var key: Any? = null }

/**
 * Draws the hologram in [r]: scan lines, a split-colour headline, and the eye that watches
 * you read it. [t] drifts a scan bar; [glitch] (1..0) tears it apart as the ad changes.
 */
fun DrawScope.drawHolo(a: HoloArt, r: Rect, c: NeonColors, t: Float, glitch: Float, power: Float, cache: HoloCache) {
    if (power < 0.3f) return // blackout
    val col = c.sign(a.ad.hue)
    val u = 1.dp.toPx()
    val lum = c.bloom * power

    // The projector's beams, from the roofs below.
    val beam = Brush.verticalGradient(listOf(col.copy(alpha = 0.20f * lum), Color.Transparent), r.bottom, r.bottom + 54 * u)
    drawPath(Path().apply { moveTo(r.left + 10 * u, r.bottom); lineTo(r.right - 10 * u, r.bottom); lineTo(r.center.x + 16 * u, r.bottom + 54 * u); lineTo(r.center.x - 16 * u, r.bottom + 54 * u); close() }, beam)

    if (glitch <= 0.02f) {
        val key = listOf(a, c, r.size, power)
        if (cache.key != key) {
            cache.key = key
            cache.layer.compositingStrategy = CompositingStrategy.Offscreen
            // Drawn through the layer's own scope; borrowing this one would tie it to itself.
            cache.layer.record(Density(density, fontScale), layoutDirection, IntSize(ceil(r.width).toInt(), ceil(r.height).toInt())) {
                holoBody(a, Rect(Offset.Zero, r.size), c, 0f, lum)
            }
        }
        translate(r.left, r.top) { drawLayer(cache.layer) }
        // One slow bright bar.
        val by = r.top + r.height * ((t * 0.16f) % 1f)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, col.copy(alpha = 0.30f * lum), Color.Transparent), by - 14 * u, by + 14 * u), Offset(r.left, (by - 14 * u).coerceAtLeast(r.top)), Size(r.width, 28 * u.coerceAtMost(r.bottom - by + 14 * u)))
        return
    }
    clipRect(r.left - 30 * u, r.top, r.right + 30 * u, r.bottom) {
        run {
            val rnd = Random((glitch * 24).toInt() * 17 + 3)
            val n = 9
            val sh = r.height / n
            for (i in 0 until n) {
                if (rnd.nextFloat() < glitch * 0.25f) continue // a dropped line
                val dx = if (rnd.nextFloat() < 0.6f) (rnd.nextFloat() - 0.5f) * 70 * u * glitch else 0f
                clipRect(r.left - 30 * u, r.top + i * sh, r.right + 30 * u, r.top + (i + 1) * sh) { translate(left = dx) { holoBody(a, r, c, glitch, lum) } }
            }
        }
    }
}

/** Everything on the ad that holds still. */
private fun DrawScope.holoBody(a: HoloArt, r: Rect, c: NeonColors, glitch: Float, lum: Float) {
    val col = c.sign(a.ad.hue)
    val u = 1.dp.toPx()
    drawRect(c.bg.copy(alpha = 0.66f), r.topLeft, r.size)
    drawRect(Brush.verticalGradient(listOf(col.copy(alpha = 0.30f * lum), col.copy(alpha = 0.10f * lum)), r.top, r.bottom), r.topLeft, r.size)

    // Kanji down the side, cut out of a lit strip.
    val sw = 30 * u
    drawRect(lerp(c.bg, col, 0.35f + 0.65f * c.bloom), r.topLeft, Size(sw, r.height))
    var y = r.top + (r.height - a.side.sumOf { it.size.height }) / 2
    for (k in a.side) { drawText(k, color = c.bg, topLeft = Offset(r.left + (sw - k.size.width) / 2, y)); y += k.size.height }

    val x = r.left + sw + 12 * u
    drawText(a.brand, color = col, topLeft = Offset(x, r.top + 9 * u))
    eye(Offset(r.right - 32 * u, r.top + 17 * u), 17 * u, col, c, glitch)

    val hy = r.top + 28 * u
    val split = 1.6f * u + glitch * 9 * u
    drawText(a.head, color = c.ghostA.copy(alpha = 0.85f * lum), topLeft = Offset(x - split, hy))
    drawText(a.head, color = c.ghostB.copy(alpha = 0.85f * lum), topLeft = Offset(x + split, hy))
    drawText(a.head, color = c.text, topLeft = Offset(x, hy))
    drawText(a.body, color = lerp(col, c.text, 0.55f), topLeft = Offset(x, hy + a.head.size.height + 5 * u))

    // Scan lines over everything.
    var ly = r.top
    while (ly < r.bottom) { drawRect(c.bg.copy(alpha = 0.26f), Offset(r.left, ly), Size(r.width, 1.1f * u)); ly += 3.2f * u }
    // The frame: heavy corners only.
    val k = 14 * u
    val st = 2.5f * u
    drawRect(col, Offset(r.right - k, r.top), Size(k, st)); drawRect(col, Offset(r.right - st, r.top), Size(st, k))
    drawRect(col, Offset(r.right - k, r.bottom - st), Size(k, st)); drawRect(col, Offset(r.right - st, r.bottom - k), Size(st, k))
}

/** A machine eye. It shuts as the ad changes and opens on the next one. */
private fun DrawScope.eye(at: Offset, r: Float, col: Color, c: NeonColors, shut: Float) {
    val open = (1f - shut * 1.6f).coerceIn(0.06f, 1f)
    val lid = Path().apply {
        moveTo(at.x - r * 1.25f, at.y); quadraticTo(at.x, at.y - r * 1.25f * open, at.x + r * 1.25f, at.y); quadraticTo(at.x, at.y + r * 1.25f * open, at.x - r * 1.25f, at.y); close()
    }
    clipPath(lid) {
        drawCircle(col.copy(alpha = 0.35f), r * 0.62f, at)
        for (k in 0..3) drawArc(col, k * 90f + 14f, 56f, false, Offset(at.x - r * 0.46f, at.y - r * 0.46f), Size(r * 0.92f, r * 0.92f), style = Stroke(r * 0.15f))
        drawCircle(c.text, r * 0.17f, at)
    }
    drawPath(lid, col, style = Stroke(1.5.dp.toPx()))
}
