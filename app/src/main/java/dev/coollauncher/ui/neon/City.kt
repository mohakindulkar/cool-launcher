package dev.coollauncher.ui.neon

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import dev.coollauncher.R
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.lifecycle.Lifecycle
import dev.coollauncher.system.WhileVisible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * The home screen's city. It isn't scenery: the phone runs it.
 *
 *  - Battery lights the windows, and fills the light column on the tallest tower.
 *  - Memory in use is air traffic. Clearing RAM blacks the city out and empties the sky.
 *  - The weather in your district falls on it; the hour colours it.
 *
 * The buildings are painted once into three bitmaps off the main thread, and again only when
 * something they show has changed. Each frame is then three images plus a few hundred short
 * lines for rain and traffic, and those run at 30 fps and stop three minutes after the last touch.
 */

/** Margin on each side of the bitmaps, as a share of the screen width, for parallax. */
private const val BLEED = 0.1f

/** Where the street meets the buildings, as a share of the screen height. */
const val GROUND = 0.80f

enum class SkyPhase { Dawn, Day, Dusk, Night, Late, Critical }

fun skyPhase(hour: Int, mode: NeonMode): SkyPhase = when {
    mode == NeonMode.Critical -> SkyPhase.Critical
    mode == NeonMode.Netrunner -> SkyPhase.Late
    hour in 5..6 -> SkyPhase.Dawn
    hour in 7..16 -> SkyPhase.Day
    hour in 17..19 -> SkyPhase.Dusk
    else -> SkyPhase.Night
}

enum class CityWeather { Clear, Cloud, Fog, Rain, Storm, Snow, Sakura }

/** Maps the plain-word condition from the weather service to what falls on the city. */
fun cityWeather(condition: String?): CityWeather = when (condition) {
    "Partly cloudy", "Overcast" -> CityWeather.Cloud
    "Fog" -> CityWeather.Fog
    "Drizzle", "Rainy", "Showers" -> CityWeather.Rain
    "Heavy rain", "Thunderstorm" -> CityWeather.Storm
    "Snow" -> CityWeather.Snow
    else -> CityWeather.Clear
}

internal class Sky(val top: Color, val mid: Color, val low: Color, val disc: Color, val discY: Float, val ink: Color, val bright: Float)

internal fun skyOf(p: SkyPhase) = when (p) {
    SkyPhase.Dawn -> Sky(Color(0xFF04061A), Color(0xFF2A2468), Color(0xFFE8567E), Color(0xFFFFC9A8), 0.50f, Color(0xFF04040C), 0.95f)
    // Daylight here is acid smog.
    SkyPhase.Day -> Sky(Color(0xFF03110E), Color(0xFF1B4A3C), Color(0xFFC2B63C), Color(0xFFF1F7A0), 0.485f, Color(0xFF030A09), 0.9f)
    SkyPhase.Dusk -> Sky(Color(0xFF0B0424), Color(0xFF64135E), Color(0xFFFF4A58), Color(0xFFFFAE4A), 0.47f, Color(0xFF050309), 1f)
    SkyPhase.Night -> Sky(Color(0xFF010106), Color(0xFF13083A), Color(0xFF402092), Color(0xFFD6E6FF), 0.42f, Color(0xFF020206), 1f)
    SkyPhase.Late -> Sky(Color(0xFF000302), Color(0xFF02100C), Color(0xFF07382B), Color(0xFF3F8A70), 0.42f, Color(0xFF010504), 0.42f)
    SkyPhase.Critical -> Sky(Color(0xFF0C0205), Color(0xFF3B0815), Color(0xFFC2183A), Color(0xFFFF4A66), 0.45f, Color(0xFF0C0306), 0.9f)
}

/** Everything that changes how the painted city looks. Equal specs share one painting. */
data class CitySpec(
    val width: Int,
    val height: Int,
    /** The highest a roof may reach, so the skyline covers only the feet of the clock. */
    val crest: Int,
    val density: Float,
    /** Battery, rounded so the city isn't repainted for every percent. */
    val battery: Int,
    val phase: SkyPhase,
    val weather: CityWeather,
    val colors: NeonColors,
    val district: District = District.Core,
)

class CityArt(
    val spec: CitySpec,
    val back: ImageBitmap,
    val mid: ImageBitmap,
    val near: ImageBitmap,
    val midTop: Int,
    val nearTop: Int,
    /** The tower's light column, in screen coordinates. */
    val column: Rect,
)

object City {
    /** Kept across activity restarts so home is never blank; dropped when a game starts. */
    @Volatile var cached: CityArt? = null
    fun release() { cached = null }

    /** Off in tests, which draw in software. */
    @Volatile var hardware = true

    fun paint(context: Context, s: CitySpec): CityArt = Painter(context, s).paint()
}

/** The painting for [spec], or the previous one while a new one is being made. */
@Composable
fun rememberCity(spec: CitySpec?, inline: Boolean = false): CityArt? {
    val context = LocalContext.current
    if (inline) return remember(spec) { spec?.let { City.paint(context, it) } }
    var art by remember { mutableStateOf(City.cached) }
    LaunchedEffect(spec) {
        if (spec == null || art?.spec == spec) return@LaunchedEffect
        val made = withContext(Dispatchers.Default) { runCatching { City.paint(context, spec) }.getOrNull() } ?: return@LaunchedEffect
        // A game may have started while this was being painted; don't hold on to it then.
        if (!dev.coollauncher.edge.GameMode.active.value) City.cached = made
        art = made
    }
    return art?.takeIf { spec == null || (it.spec.width == spec.width && it.spec.height == spec.height) }
}

/** The city's clock: [seconds] drives rain and traffic, [flow] is 1 while they move and 0 at rest. */
class CityClock {
    val seconds = mutableFloatStateOf(0f)
    val flow = mutableFloatStateOf(0f)
    internal var left = CITY_AWAKE_MS
    internal var asleep by mutableStateOf(false)

    /** Any touch keeps the city going, or starts it again. */
    fun wake() { left = CITY_AWAKE_MS; asleep = false }
}

/** For tests: hands over the clock home is using. */
internal var onCityClock: ((CityClock) -> Unit)? = null

private const val CITY_AWAKE_MS = 180_000L

/**
 * Ticks at 30 fps while [running], or 15 when [eased]. It rests three minutes after the last
 * touch, so a phone left on the home screen isn't redrawing for nobody. The rain thins out as it
 * stops, rather than hanging in the air.
 */
@Composable
fun rememberCityClock(running: Boolean, eased: Boolean, wake: Any?): CityClock {
    val clock = remember { CityClock().also { onCityClock?.invoke(it) } }
    LaunchedEffect(wake) { clock.wake() }
    LaunchedEffect(running) { if (!running) clock.flow.floatValue = 0f }
    WhileVisible(listOf(running, eased, clock.asleep), Lifecycle.State.RESUMED) {
        if (!running || clock.asleep) return@WhileVisible
        clock.left = CITY_AWAKE_MS
        val step = if (eased) 66L else 33L
        while (clock.left > 0) {
            delay(step)
            clock.left -= step
            clock.seconds.floatValue += step / 1000f
            clock.flow.floatValue = minOf(1f, clock.flow.floatValue + step / 600f, clock.left / 2500f).coerceAtLeast(0f)
        }
        clock.asleep = true
    }
    return clock
}

// ---------------------------------------------------------------- painting

internal class Painter(private val context: Context, val s: CitySpec) {
    val sky = skyOf(s.phase)
    val c = s.colors
    val d = s.density
    val w = s.width.toFloat()
    val h = s.height.toFloat()
    val bleed = w * BLEED
    val full = w + bleed * 2
    val dull = when (s.weather) {
        CityWeather.Clear, CityWeather.Sakura -> 0f
        CityWeather.Cloud, CityWeather.Snow -> 0.35f
        CityWeather.Rain -> 0.5f
        CityWeather.Fog, CityWeather.Storm -> 0.62f
    }
    fun weathered(col: Color) = lerp(col, lerp(sky.mid, Color(0xFF26323F), 0.6f), dull)
    val low = weathered(sky.low)
    val power = s.battery / 100f
    val latin: Typeface? = runCatching { ResourcesCompat.getFont(context, R.font.tektur) }.getOrNull()
    val p = Paint(Paint.ANTI_ALIAS_FLAG)

    val windowTones: IntArray = run {
        val b = sky.bright
        fun t(col: Color) = lerp(sky.ink, col, b).toArgb()
        when (s.phase) {
            SkyPhase.Critical -> intArrayOf(t(Color(0xFFFF8A95)), t(c.accent), t(Color(0xFFFFC2B0)))
            SkyPhase.Late -> intArrayOf(t(Color(0xFF7FD9B4)), t(Color(0xFFBFE8C9)), t(c.accent))
            else -> intArrayOf(
                t(Color(0xFFFFC46B)), t(Color(0xFFFF2E88)), t(c.signal), t(Color(0xFFFFE8C2)),
                t(Color(0xFFFFB45E)), t(Color(0xFF9A5CFF)), t(c.signal), t(Color(0xFFFF5FA2)), t(Color(0xFFFFC46B)),
            )
        }
    }

    fun paint(): CityArt {
        val back = back()
        val midTop = (s.crest - 90 * d).roundToInt().coerceIn(0, s.height - 10)
        val nearTop = (h * 0.55f).roundToInt()
        // Nothing of the towers shows below the street, so don't store it.
        val midEnd = ((h * GROUND) + 8 * d).roundToInt().coerceAtMost(s.height)
        val mid = Bitmap.createBitmap(full.roundToInt(), midEnd - midTop, Bitmap.Config.ARGB_8888)
        val col = android.graphics.Canvas(mid).run { translate(bleed, -midTop.toFloat()); paintMid(this) }
        val near = Bitmap.createBitmap(full.roundToInt(), s.height - nearTop, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(near).run { translate(bleed, -nearTop.toFloat()); paintNear(this) }
        if (s.weather == CityWeather.Snow) {
            settleSnow(mid, mid.height, 2.2f)
            settleSnow(near, (h * GROUND).roundToInt() - nearTop, 2.8f)
        }
        wetStreet(back, mid, midTop, near, nearTop)
        return CityArt(s, seal(back), seal(mid), seal(near), midTop, nearTop, col)
    }

    /** Moves a finished painting to graphics memory. Otherwise it's kept twice: here and on the GPU. */
    private fun seal(b: Bitmap): ImageBitmap {
        val hw = if (City.hardware) runCatching { b.copy(Bitmap.Config.HARDWARE, false) }.getOrNull() else null
        if (hw != null) b.recycle()
        return (hw ?: b).asImageBitmap()
    }

    /** Sky, sun or moon, clouds and the far skyline dissolving in haze. Half size: it's all soft. */
    private fun back(): Bitmap {
        val bmp = Bitmap.createBitmap((full / 2).roundToInt(), s.height / 2, Bitmap.Config.ARGB_8888)
        val g = android.graphics.Canvas(bmp)
        g.scale(0.5f, 0.5f)
        g.translate(bleed, 0f)
        val dither = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        dither.shader = LinearGradient(0f, 0f, 0f, h * 0.72f, intArrayOf(sky.top.toArgb(), weathered(sky.mid).toArgb(), low.toArgb()),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        g.drawRect(-bleed, 0f, w + bleed, h, dither)

        // Sun or moon, sitting in its own haze. Bad weather leaves only the glow.
        val place = s.district.ordinal
        val dx = w * listOf(0.70f, 0.30f, 0.60f, 0.52f)[place]
        val dy = h * sky.discY
        val r = w * 0.21f
        dither.shader = RadialGradient(dx, dy, r * 3f, sky.disc.copy(alpha = 0.34f * (1f - dull * 0.7f)).toArgb(), sky.disc.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
        g.drawRect(-bleed, 0f, w + bleed, h, dither)
        if (dull < 0.6f) {
            val a = 1f - dull * 1.5f
            dither.shader = LinearGradient(0f, dy - r, 0f, dy + r, sky.disc.copy(alpha = 0.95f * a).toArgb(), sky.disc.copy(alpha = 0.12f * a).toArgb(), Shader.TileMode.CLAMP)
            g.drawCircle(dx, dy, r, dither)
        }
        dither.shader = null

        val rnd = Random(11)
        if (s.phase == SkyPhase.Night || s.phase == SkyPhase.Late) {
            if (dull < 0.3f) repeat(46) {
                p.color = Color.White.copy(alpha = 0.10f + rnd.nextFloat() * 0.35f * sky.bright).toArgb()
                g.drawCircle(rnd.nextFloat() * full - bleed, rnd.nextFloat() * h * 0.42f, (0.5f + rnd.nextFloat() * 0.9f) * d, p)
            }
        }
        // Long flat smog bands, heavier the worse the weather.
        val bands = if (dull == 0f) 4 else 11
        repeat(bands) {
            val y = h * (0.10f + rnd.nextFloat() * 0.42f)
            val bh = (10 + rnd.nextInt(34)) * d
            val x = rnd.nextFloat() * full - bleed
            val bw = w * (0.5f + rnd.nextFloat() * 0.7f)
            val tone = lerp(low, sky.top, 0.35f).copy(alpha = if (dull == 0f) 0.10f else 0.24f)
            p.shader = RadialGradient(0f, 0f, 1f, tone.toArgb(), tone.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP).apply {
                setLocalMatrix(android.graphics.Matrix().apply { setScale(bw / 2, bh); postTranslate(x, y) })
            }
            g.drawRect(x - bw / 2, y - bh, x + bw / 2, y + bh, p)
        }
        p.shader = null

        // Two far ranges of slabs.
        val floor = h
        for (range in 0..1) {
            val col = lerp(low, weathered(sky.mid), if (range == 0) 0.38f else 0.70f)
            val r2 = Random(5 + range + place * 10)
            var x = -bleed
            while (x < w + bleed) {
                val bw = (18 + r2.nextInt(34)) * d
                val lift = if (r2.nextInt(5) == 0) 0.10f else 0f
                val top = s.crest + h * (0.05f + 0.05f * range + r2.nextFloat() * 0.12f - lift).coerceAtLeast(0.02f)
                p.color = col.toArgb()
                g.drawRect(x, top, x + bw, floor, p)
                if (r2.nextInt(3) == 0) g.drawRect(x + bw * 0.4f, top - (10 + r2.nextInt(26)) * d, x + bw * 0.4f + 1.5f * d, top, p)
                // A scatter of distant lights.
                val n = (bw / d * 0.9f * power).toInt()
                repeat(n) {
                    p.color = Color(windowTones[r2.nextInt(windowTones.size)]).copy(alpha = 0.35f + 0.2f * range).toArgb()
                    val lx = x + 2 * d + r2.nextFloat() * (bw - 4 * d)
                    val ly = top + 6 * d + r2.nextFloat() * h * 0.22f
                    g.drawRect(lx, ly, lx + 1.8f * d, ly + 2.4f * d, p)
                }
                x += bw + r2.nextInt(9) * d
            }
        }
        // Neon bleeding into the haze: magenta on one side of town, cyan on the other.
        if (s.phase != SkyPhase.Critical && s.phase != SkyPhase.Late) {
            val k = when (s.phase) { SkyPhase.Day -> 0.20f; SkyPhase.Dusk, SkyPhase.Dawn -> 0.38f; else -> 0.58f }
            for ((hx, tone) in listOf(0.12f to Color(0xFFFF2E88), 0.95f to c.signal)) {
                // As wide as the street, but gone before it reaches the rooftops.
                val r = w * 0.75f
                val flat = ((h * 0.68f - s.crest) / r).coerceIn(0.2f, 1f)
                dither.shader = RadialGradient(w * hx, h * 0.68f, r, tone.copy(alpha = k).toArgb(), tone.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
                g.save()
                g.scale(1f, flat, 0f, h * 0.68f)
                g.drawCircle(w * hx, h * 0.68f, r, dither)
                g.restore()
            }
        }
        // Haze pooling at street level.
        dither.shader = LinearGradient(0f, s.crest.toFloat(), 0f, h * 0.72f, low.copy(alpha = 0f).toArgb(),
            low.copy(alpha = if (s.weather == CityWeather.Fog) 0.95f else 0.7f).toArgb(), Shader.TileMode.CLAMP)
        g.drawRect(-bleed, s.crest.toFloat(), w + bleed, h, dither)
        return bmp
    }

    /** One tower: a lit face, a darker side, a roof shape and a grid of windows. */
    fun tower(g: android.graphics.Canvas, x: Float, bw: Float, top: Float, face: Color, seed: Int, roof: Int, cell: Float, density: Float) {
        val r = Random(seed)
        val side = bw * 0.16f
        val bottom = h
        p.shader = null
        val path = android.graphics.Path()
        // Silhouette, by roof type: flat, stepped, cut corner, crown.
        when (roof) {
            1 -> { val st = 16 * d
                path.addRect(x + bw * 0.2f, top, x + bw * 0.8f, bottom, android.graphics.Path.Direction.CW)
                path.addRect(x, top + st, x + bw, bottom, android.graphics.Path.Direction.CW) }
            2 -> { val cut = bw * 0.45f
                path.moveTo(x, top + cut); path.lineTo(x + cut, top); path.lineTo(x + bw, top); path.lineTo(x + bw, bottom); path.lineTo(x, bottom); path.close() }
            3 -> { path.addRect(x, top + 10 * d, x + bw, bottom, android.graphics.Path.Direction.CW)
                for (i in 0..2) path.addRect(x + bw * (0.08f + 0.32f * i), top, x + bw * (0.28f + 0.32f * i), top + 12 * d, android.graphics.Path.Direction.CW) }
            else -> path.addRect(x, top, x + bw, bottom, android.graphics.Path.Direction.CW)
        }
        p.shader = LinearGradient(0f, top, 0f, bottom, face.toArgb(), lerp(face, low, 0.30f).toArgb(), Shader.TileMode.CLAMP)
        g.drawPath(path, p)
        p.shader = null
        // Side face in shadow, and a hairline of sky light on the roof edge.
        g.save(); g.clipPath(path)
        p.color = Color.Black.copy(alpha = 0.30f).toArgb()
        g.drawRect(x, top, x + side, bottom, p)
        g.restore()
        p.color = lerp(face, low, 0.55f).toArgb()
        val rl = when (roof) { 1 -> x + bw * 0.2f to x + bw * 0.8f; 2 -> x + bw * 0.45f to x + bw; 3 -> x to x; else -> x to x + bw }
        g.drawRect(rl.first, top, rl.second, top + 1.2f * d, p)
        // Mast.
        if (r.nextInt(3) != 0) {
            val mx = x + bw * (0.45f + r.nextFloat() * 0.4f)
            val mh = (18 + r.nextInt(38)) * d
            p.color = face.toArgb()
            g.drawRect(mx, top - mh, mx + 1.6f * d, top + 2 * d, p)
            g.drawRect(mx - 3 * d, top - mh * 0.6f, mx + 4.6f * d, top - mh * 0.6f + 1.2f * d, p)
            glowDot(g, mx + 0.8f * d, top - mh, c.alert, 2f)
        }
        // Windows. Each has its own fixed threshold, so as the battery drains the same
        // windows go dark one by one instead of the whole pattern reshuffling.
        val cw = cell
        val ch = cell * 1.35f
        val x0 = x + side + 4 * d
        val cols = ((x + bw - 4 * d - x0) / cw).toInt()
        var y = top + 20 * d
        var row = 0
        while (y < bottom - ch) {
            val floorLit = r.nextInt(9) == 0
            val tone = windowTones[r.nextInt(windowTones.size)]
            for (i in 0 until cols) {
                val need = r.nextFloat()
                val on = if (floorLit) power > need * 0.5f else power * density > need
                val hue = if (floorLit) tone else windowTones[r.nextInt(windowTones.size)]
                val a = 0.55f + 0.45f * r.nextFloat()
                p.color = if (on) Color(hue).copy(alpha = a).toArgb() else Color.Black.copy(alpha = 0.22f).toArgb()
                g.drawRect(x0 + i * cw, y, x0 + i * cw + cw * 0.62f, y + ch * 0.52f, p)
            }
            y += ch
            if (++row % 12 == 0) y += ch * 0.8f
        }
    }

    fun glowDot(g: android.graphics.Canvas, x: Float, y: Float, col: Color, r: Float) {
        p.shader = RadialGradient(x, y, r * 5 * d, col.copy(alpha = 0.6f * sky.bright).toArgb(), col.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
        g.drawCircle(x, y, r * 5 * d, p)
        p.shader = null
        p.color = lerp(col, Color.White, 0.4f).toArgb()
        g.drawCircle(x, y, r * d, p)
    }

    fun coreMid(g: android.graphics.Canvas): Rect {
        val face = lerp(sky.ink, weathered(sky.mid), 0.34f)
        val crest = s.crest.toFloat()
        // Placed by hand, as shares of the screen: x, width, how far below the crest, roof.
        val plan = listOf(
            floatArrayOf(-0.10f, 0.17f, 0.100f, 0f), floatArrayOf(0.05f, 0.15f, 0.025f, 1f), floatArrayOf(0.185f, 0.11f, 0.150f, 0f),
            floatArrayOf(0.28f, 0.17f, 0.075f, 2f), floatArrayOf(0.435f, 0.12f, 0.175f, 3f), floatArrayOf(0.54f, 0.13f, 0.115f, 0f),
            floatArrayOf(0.90f, 0.20f, 0.135f, 1f),
        )
        plan.forEachIndexed { i, b ->
            tower(g, w * b[0], w * b[1], crest + h * b[2], lerp(face, sky.ink, (i % 3) * 0.16f), 100 + i, b[3].toInt(), 7.5f * d, 0.62f)
        }
        // The battery tower: the tallest thing in the city, with its charge as a light column.
        val tx = w * 0.695f
        val tw = w * 0.185f
        val tt = crest + 2 * d
        // The one clean building in town: no windows to look in, just fins, a mark and its reserves.
        corpTower(g, tx, tw, tt, lerp(face, sky.ink, 0.45f))
        val col = battery(g, Rect(tx + tw * 0.42f, tt + 62 * d, tx + tw * 0.60f, minOf(crest + h * 0.30f, h * 0.735f)))
        glowDot(g, tx + tw * 0.5f, tt - 2 * d, if (s.phase == SkyPhase.Critical) c.accent else c.signal, 2.4f)

        bladeSign(g, w * 0.605f, minOf(crest + h * 0.235f, h * 0.655f), "酒場", c.sign(0), 15f, stacked = true)
        fadeFeet(g, low)
        return col
    }

    /** The charge as a column of lit cells. Every district's landmark carries one. Returns where it is. */
    fun battery(g: android.graphics.Canvas, col: Rect): Rect {
        val face = lerp(sky.ink, weathered(sky.mid), 0.34f)
        val fill = if (s.phase == SkyPhase.Critical) c.accent else c.signal
        p.color = lerp(sky.ink, Color.Black, 0.3f).toArgb()
        g.drawRect(col.left - 3 * d, col.top - 3 * d, col.right + 3 * d, col.bottom + 3 * d, p)
        val cells = 20
        val gap = 2 * d
        val chh = (col.height - gap * (cells - 1)) / cells
        val litCells = (power * cells).roundToInt().coerceAtLeast(if (s.battery > 0) 1 else 0)
        // Glow first, so the cells sit crisp on top of it.
        val glowTop = col.bottom - (col.height * power)
        p.maskFilter = BlurMaskFilter(16 * d, BlurMaskFilter.Blur.NORMAL)
        p.color = fill.copy(alpha = 0.42f * sky.bright).toArgb()
        g.drawRect(col.left - 4 * d, glowTop, col.right + 4 * d, col.bottom, p)
        p.maskFilter = null
        for (i in 0 until cells) {
            val y = col.bottom - (i + 1) * chh - i * gap
            p.color = if (i < litCells) lerp(sky.ink, fill, 0.45f + 0.55f * sky.bright).toArgb() else lerp(face, fill, 0.10f).toArgb()
            g.drawRect(col.left, y, col.right, y + chh, p)
        }
        return col
    }

    /** Nullcorp's tower: polished, sealed, and lit only for its own benefit. */
    private fun corpTower(g: android.graphics.Canvas, x: Float, bw: Float, top: Float, face: Color) {
        val st = 14 * d
        p.color = android.graphics.Color.BLACK // a shader is drawn at the paint's alpha
        p.shader = LinearGradient(x, 0f, x + bw, 0f, intArrayOf(lerp(face, Color.Black, 0.55f).toArgb(), lerp(face, low, 0.22f).toArgb(), lerp(face, Color.Black, 0.25f).toArgb()),
            floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP)
        g.drawRect(x + bw * 0.18f, top, x + bw * 0.82f, h, p)
        g.drawRect(x, top + st, x + bw, h, p)
        p.shader = null
        // Edge light, unbroken from roof to street.
        val rim = lerp(c.signal, Color.White, 0.35f)
        p.maskFilter = BlurMaskFilter(5 * d, BlurMaskFilter.Blur.NORMAL)
        p.color = rim.copy(alpha = 0.5f * sky.bright).toArgb()
        g.drawRect(x, top + st, x + 2 * d, h, p); g.drawRect(x + bw - 2 * d, top + st, x + bw, h, p)
        p.maskFilter = null
        p.color = rim.copy(alpha = 0.8f * sky.bright).toArgb()
        g.drawRect(x, top + st, x + 1.2f * d, h, p); g.drawRect(x + bw - 1.2f * d, top + st, x + bw, h, p)
        g.drawRect(x + bw * 0.18f, top, x + bw * 0.82f, top + 1.2f * d, p)
        p.color = Color.White.copy(alpha = 0.06f).toArgb()
        for (k in 1..7) g.drawRect(x + bw * k / 8f, top + st, x + bw * k / 8f + d, h, p)
        // Its mark: nothing, crossed out.
        val cx = x + bw * 0.51f
        val cy = top + 38 * d
        val r = bw * 0.145f
        p.style = Paint.Style.STROKE
        for (glow in listOf(true, false)) {
            p.maskFilter = if (glow) BlurMaskFilter(7 * d, BlurMaskFilter.Blur.NORMAL) else null
            p.strokeWidth = 3 * d
            p.color = (if (glow) c.signal else Color.White).copy(alpha = sky.bright * (if (s.battery < 10) 0.35f else 0.95f)).toArgb()
            g.drawCircle(cx, cy, r, p)
            g.drawLine(cx - r * 1.05f, cy + r * 1.05f, cx + r * 1.05f, cy - r * 1.05f, p)
        }
        p.maskFilter = null
        p.style = Paint.Style.FILL
        val mx = x + bw * 0.70f
        p.color = face.toArgb()
        g.drawRect(mx, top - 34 * d, mx + 1.6f * d, top, p)
        glowDot(g, mx + 0.8f * d, top - 34 * d, c.alert, 2f)
    }

    /** A sign hung on a wall: a plate, a tube outline and lit letters. */
    fun bladeSign(g: android.graphics.Canvas, x: Float, y: Float, text: String, col: Color, size: Float, stacked: Boolean = false) {
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            // Kanji falls back to the phone's own font.
            typeface = latin
            fontVariationSettings = "'wght' 800"
            isFakeBoldText = text.any { it.code > 0x2E80 }
            textSize = size * d
            textAlign = Paint.Align.CENTER
        }
        val rows = if (stacked) text.map { it.toString() } else listOf(text)
        val lh = tp.textSize * 0.98f
        val pw = (rows.maxOf { tp.measureText(it) }) + 12 * d
        val ph = lh * rows.size + 9 * d
        val box = RectF(x, y, x + pw, y + ph)
        p.color = lerp(sky.ink, col, 0.08f).toArgb()
        g.drawRect(box, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.6f * d
        p.maskFilter = BlurMaskFilter(6 * d, BlurMaskFilter.Blur.NORMAL)
        p.color = col.copy(alpha = 0.55f * sky.bright).toArgb()
        g.drawRect(box, p)
        p.maskFilter = null
        p.color = lerp(sky.ink, col, 0.35f + 0.55f * sky.bright).toArgb()
        g.drawRect(box, p)
        p.style = Paint.Style.FILL
        rows.forEachIndexed { i, t -> neonText(g, t, box.centerX(), y + 4 * d + lh * (i + 0.80f), tp, col) }
    }

    private fun neonText(g: android.graphics.Canvas, text: String, x: Float, y: Float, tp: Paint, col: Color) {
        // Below 10% the signs lose power along with the windows.
        val on = if (s.battery < 10) 0.25f else 1f
        tp.maskFilter = BlurMaskFilter(tp.textSize * 0.38f, BlurMaskFilter.Blur.NORMAL)
        tp.color = col.copy(alpha = 0.7f * sky.bright * on).toArgb()
        g.drawText(text, x, y, tp)
        tp.maskFilter = null
        tp.color = lerp(sky.ink, lerp(col, Color.White, 0.18f), (0.4f + 0.6f * sky.bright) * on).toArgb()
        g.drawText(text, x, y, tp)
    }

    /** Dissolves the lower part of what's painted so far into [into], keeping the silhouette. */
    fun fadeFeet(g: android.graphics.Canvas, into: Color) {
        val a = when (s.weather) { CityWeather.Fog -> 0.85f; CityWeather.Clear, CityWeather.Cloud, CityWeather.Sakura -> 0.42f; else -> 0.55f }
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        p.shader = LinearGradient(0f, h * 0.50f, 0f, h * 0.80f, into.copy(alpha = 0f).toArgb(), into.copy(alpha = a).toArgb(), Shader.TileMode.CLAMP)
        g.drawRect(-bleed, h * 0.50f, w + bleed, h, p)
        p.shader = null
        p.xfermode = null
    }

    /** The street you stand in: two dark blocks left and right, rooftops between, wires across. */
    fun coreNear(g: android.graphics.Canvas) {
        val ink = sky.ink
        val lit = lerp(ink, weathered(sky.mid), 0.10f)
        tower(g, -w * 0.10f, w * 0.265f, h * 0.635f, lit, 201, 0, 11f * d, 0.40f)
        tower(g, w * 0.86f, w * 0.25f, h * 0.665f, lit, 202, 1, 11f * d, 0.40f)
        slum(g)
        // Rooftop clutter: water tanks and air-conditioners.
        tank(g, w * 0.225f, h * 0.722f, 26 * d, ink)
        tank(g, w * 0.70f, h * 0.728f, 24 * d, ink)
        p.style = Paint.Style.STROKE
        // Wires sagging across the street.
        for (k in 0..5) {
            val wire = android.graphics.Path()
            val y0 = h * (0.645f + 0.011f * k)
            wire.moveTo(w * 0.165f, y0)
            wire.quadTo(w * 0.5f, y0 + h * (0.050f + 0.013f * ((k * 3) % 5)), w * 0.87f, y0 + h * (0.012f + 0.006f * (k % 3)))
            p.strokeWidth = (if (k % 3 == 1) 2.4f else 1.0f) * d
            p.color = ink.copy(alpha = 0.9f).toArgb()
            g.drawPath(wire, p)
        }
        p.style = Paint.Style.FILL
        // Shop signs hung off the two blocks.
        bladeSign(g, w * 0.165f, h * 0.655f, "ラーメン", c.sign(1), 14f, stacked = true)
        bladeSign(g, w * 0.015f, h * 0.665f, "24H", c.sign(9), 17f)
        bladeSign(g, w * 0.035f, h * 0.715f, "薬", c.sign(2), 22f)
        bladeSign(g, w * 0.905f, h * 0.700f, "質屋", c.sign(13), 16f, stacked = true)
    }

    fun streetShadow(g: android.graphics.Canvas) {
        val ink = sky.ink
        // Street level falls into shadow (its own lamps excepted), and the ground is cut clean for the reflection.
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        p.shader = LinearGradient(0f, h * 0.70f, 0f, h * GROUND, ink.copy(alpha = 0f).toArgb(), ink.copy(alpha = 0.45f).toArgb(), Shader.TileMode.CLAMP)
        g.drawRect(-bleed, h * 0.70f, w + bleed, h, p)
        p.shader = null
        p.xfermode = null
    }

    /**
     * Where everyone else lives: shacks bolted onto shacks, patched in whatever was lying
     * around, with pipes, aircon boxes and market stalls lit from under their awnings.
     */
    fun slum(g: android.graphics.Canvas, floors: Float = 1f) {
        val r = Random(41)
        val ground = h * GROUND
        val scrap = listOf(Color(0xFF3A2430), Color(0xFF1C2E3A), Color(0xFF2E2A1C), Color(0xFF231C3C), Color(0xFF16302C))
        var x = w * 0.15f
        while (x < w * 0.88f) {
            val stackTop = ground - h * (0.050f + 0.045f * r.nextFloat()) * floors
            val colW = (34 + r.nextInt(22)) * d
            var y = ground
            while (y > stackTop) {
                val bh = (17 + r.nextInt(10)) * d
                val bw = colW * (0.86f + r.nextFloat() * 0.3f)
                val bx = x + (r.nextFloat() - 0.5f) * 7 * d
                val tone = lerp(sky.ink, lerp(scrap[r.nextInt(scrap.size)], sky.mid, 0.25f), 0.72f * (0.4f + 0.6f * sky.bright))
                p.color = tone.toArgb()
                g.drawRect(bx, y - bh, bx + bw, y, p)
                // Corrugated sheet, a rusty lip, a patch.
                p.color = Color.Black.copy(alpha = 0.22f).toArgb()
                if (r.nextInt(3) > 0) { var lx = bx + 3 * d; while (lx < bx + bw) { g.drawRect(lx, y - bh, lx + d, y, p); lx += 3.4f * d } }
                p.color = lerp(tone, Color(0xFFB4683C), 0.35f * sky.bright).toArgb()
                g.drawRect(bx - 1.5f * d, y - bh, bx + bw + 1.5f * d, y - bh + 1.8f * d, p)
                // A window with someone home, or an aircon box dripping down the wall.
                if (r.nextFloat() < 0.35f + 0.5f * power) {
                    val lit = Color(windowTones[r.nextInt(windowTones.size)])
                    val wx = bx + bw * (0.12f + r.nextFloat() * 0.35f)
                    val ww = (8 + r.nextInt(9)) * d
                    p.color = lit.toArgb()
                    g.drawRect(wx, y - bh * 0.74f, wx + ww, y - bh * 0.32f, p)
                    p.color = tone.toArgb()
                    g.drawRect(wx + ww * 0.48f, y - bh * 0.74f, wx + ww * 0.56f, y - bh * 0.32f, p)
                }
                if (r.nextInt(3) == 0) {
                    val ax = bx + bw * 0.68f
                    p.color = lerp(tone, Color(0xFF9AA3B0), 0.30f * sky.bright).toArgb()
                    g.drawRect(ax, y - bh * 0.62f, ax + 9 * d, y - bh * 0.22f, p)
                    p.color = sky.ink.toArgb()
                    g.drawCircle(ax + 4.5f * d, y - bh * 0.42f, 2.6f * d, p)
                }
                y -= bh
            }
            // Something always sticks out of the top.
            p.color = sky.ink.toArgb()
            val ah = (8 + r.nextInt(18)) * d
            g.drawRect(x + colW * 0.4f, y - ah, x + colW * 0.4f + 1.3f * d, y, p)
            g.drawRect(x + colW * 0.4f - 4 * d, y - ah * 0.8f, x + colW * 0.4f + 5 * d, y - ah * 0.8f + 1.2f * d, p)
            // Pipes run past everything.
            if (r.nextInt(2) == 0) {
                val px = x + colW * 0.9f
                p.color = lerp(sky.ink, Color(0xFF6B5A66), 0.45f * sky.bright).toArgb()
                g.drawRect(px, stackTop, px + 4 * d, ground, p)
                var jy = stackTop + 8 * d
                while (jy < ground) { g.drawRect(px - 1.4f * d, jy, px + 5.4f * d, jy + 2.4f * d, p); jy += 17 * d }
            }
            x += colW * 0.86f
        }
        // Market stalls along the kerb.
        x = w * 0.19f
        var i = 0
        while (x < w * 0.84f) {
            val sw = (30 + r.nextInt(16)) * d
            val hue = c.sign(listOf(1, 9, 0, 13, 2)[i++ % 5])
            val on = if (s.battery < 10) 0.25f else sky.bright
            val ay = ground - 15 * d
            p.shader = RadialGradient(x + sw / 2, ground - 5 * d, sw * 0.9f, Color(0xFFFFC46B).copy(alpha = 0.55f * on).toArgb(), Color(0xFFFFC46B).copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
            g.drawRect(x - sw * 0.4f, ground - 26 * d, x + sw * 1.4f, ground, p)
            p.shader = null
            p.color = lerp(sky.ink, Color(0xFFFFC46B), 0.75f * on).toArgb()
            g.drawRect(x + 2 * d, ay + 4 * d, x + sw - 2 * d, ground, p)
            p.color = sky.ink.toArgb()
            // Whoever's buying.
            for (k in 0 until 1 + r.nextInt(3)) {
                val hx = x + sw * (0.18f + 0.62f * r.nextFloat())
                g.drawCircle(hx, ground - 9 * d, 1.9f * d, p)
                g.drawRect(hx - 2.2f * d, ground - 7.4f * d, hx + 2.2f * d, ground, p)
            }
            val aw = android.graphics.Path().apply { moveTo(x - 2 * d, ay + 6 * d); lineTo(x + 3 * d, ay); lineTo(x + sw - 3 * d, ay); lineTo(x + sw + 2 * d, ay + 6 * d); close() }
            p.color = lerp(sky.ink, hue, 0.25f + 0.6f * on).toArgb()
            g.drawPath(aw, p)
            x += sw + (8 + r.nextInt(20)) * d
        }
    }

    /**
     * The road, still wet: everything above it, mirrored, stretched and broken into ripples.
     * It's painted into the near layer, so it costs nothing to show, and it darkens towards
     * the bottom so the music strip has a calm ground.
     */
    private fun wetStreet(back: Bitmap, mid: Bitmap, midTop: Int, near: Bitmap, nearTop: Int) {
        val ground = (h * GROUND).roundToInt()
        val g = android.graphics.Canvas(near)
        val fw = near.width
        val top = ground - nearTop
        val step = (1.5f * d).roundToInt().coerceAtLeast(2)
        val rain = s.weather == CityWeather.Rain || s.weather == CityWeather.Storm
        val src = android.graphics.Rect()
        val dst = android.graphics.Rect()
        val soft = Paint(Paint.FILTER_BITMAP_FLAG)
        p.color = sky.ink.toArgb()
        g.drawRect(0f, top.toFloat(), fw.toFloat(), near.height.toFloat(), p)
        // The mirror reads the near layer above the ground line while writing below it.
        val above = Bitmap.createBitmap(near, 0, 0, fw, top)
        var y = 0
        while (y < near.height - top) {
            val far = y / d
            val from = ground - (y * 0.62f).roundToInt() - step
            val sway = (sin(far * 0.62f) * (0.6f + far * 0.030f) + sin(far * 0.23f + 1f) * far * 0.035f) * d * (if (rain) 1.5f else 0.8f) * (if (s.district == District.Docks) 1.7f else 1f)
            val x = sway.roundToInt()
            dst.set(x, top + y, x + fw, top + y + step)
            src.set(0, from / 2, back.width, from / 2 + (step / 2).coerceAtLeast(1)); g.drawBitmap(back, src, dst, soft)
            if (from >= midTop) { src.set(0, from - midTop, fw, from - midTop + step); g.drawBitmap(mid, src, dst, soft) }
            if (from >= nearTop) { src.set(0, from - nearTop, fw, from - nearTop + step); g.drawBitmap(above, src, dst, soft) }
            y += step
        }
        above.recycle()
        val ink = sky.ink
        p.shader = LinearGradient(0f, top.toFloat(), 0f, near.height.toFloat(),
            intArrayOf(ink.copy(alpha = 0.30f).toArgb(), ink.copy(alpha = if (rain) 0.60f else 0.68f).toArgb(), ink.copy(alpha = 0.86f).toArgb(), ink.copy(alpha = 0.95f).toArgb()),
            floatArrayOf(0f, 0.22f, 0.55f, 1f), Shader.TileMode.CLAMP)
        g.drawRect(0f, top.toFloat(), fw.toFloat(), near.height.toFloat(), p)
        p.shader = null
        // The kerb.
        p.color = ink.toArgb()
        g.drawRect(0f, top - 3 * d, fw.toFloat(), top + 1.5f * d, p)
    }

    private fun tank(g: android.graphics.Canvas, x: Float, roofY: Float, size: Float, ink: Color) {
        p.color = ink.toArgb()
        val top = roofY - size * 1.05f
        g.drawRoundRect(x, top, x + size * 0.78f, roofY - size * 0.28f, 3 * d, 3 * d, p)
        g.drawRect(x + size * 0.28f, top - 3 * d, x + size * 0.5f, top + d, p)
        for (k in 0..2) g.drawRect(x + size * (0.08f + 0.28f * k), roofY - size * 0.3f, x + size * (0.08f + 0.28f * k) + 1.8f * d, roofY + d, p)
    }
}

// ---------------------------------------------------------------- showing it

private fun DrawScope.layer(img: ImageBitmap, x: Float, y: Float, w: Float, h: Float, power: Float, alpha: Float = 1f) {
    drawImage(
        img, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()), alpha = alpha,
        colorFilter = if (power < 0.99f) ColorFilter.tint(lerp(Color(0xFF101418), Color.White, power), BlendMode.Modulate) else null,
    )
}

/** Sky, sun and the far skyline. Goes behind the clock. [shift] is the sideways swipe, [rise] the drawer. */
@Composable
fun CityBack(art: CityArt?, colors: NeonColors, phase: SkyPhase, shift: () -> Float, rise: () -> Float, time: FloatState, modifier: Modifier = Modifier) {
    val sky = remember(phase) { skyOf(phase) }
    // Its own layer, so 30 redraws a second in front don't redraw this too.
    Canvas(modifier.fillMaxSize().graphicsLayer()) {
        if (art == null) {
            drawRect(Brush.verticalGradient(listOf(sky.top, sky.mid, sky.low, sky.ink)))
            return@Canvas
        }
        val x = -size.width * BLEED + shift() * size.width * 0.018f
        drawRect(sky.ink)
        layer(art.back, x, -rise() * size.height * 0.03f, size.width * (1 + BLEED * 2), size.height.toFloat(), 1f)
        // A storm lights the sky now and then: one soft double flash, about every 19 seconds.
        if (art.spec.weather == CityWeather.Storm) {
            val t = time.floatValue % 19f
            val a = if (t < 0.12f) 0.30f else if (t in 0.22f..0.6f) 0.22f * (1f - (t - 0.22f) / 0.38f) else 0f
            if (a > 0f && time.floatValue > 6f) drawRect(Color(0xFFD9ECFF).copy(alpha = a * colors.bloom))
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
            layer(art.mid, -w * BLEED + sx * 0.045f, art.midTop - ry * 0.07f, w * (1 + BLEED * 2), art.mid.height.toFloat(), pw)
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
        layer(art.near, -w * BLEED + sx * 0.08f, art.nearTop - ry * 0.13f, w * (1 + BLEED * 2), h - art.nearTop + ry * 0.13f, pw)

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
    return x - kotlin.math.floor(x)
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
            val half = big * 0.75f * kotlin.math.abs(kotlin.math.cos(turn * 0.8f)) + 0.1f
            val dx = kotlin.math.cos(turn) * half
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
