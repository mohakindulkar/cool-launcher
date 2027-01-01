package dev.coollauncher.ui.neon

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import dev.coollauncher.system.WhileVisible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The home screen's city. It isn't scenery: the phone runs it.
 *
 *  - Battery lights the windows, and fills the light column on the tallest tower.
 *  - Memory in use is air traffic. Clearing RAM blacks the city out and empties the sky.
 *  - The weather in your district falls on it; the hour colours it.
 *
 * The buildings are painted once into three bitmaps off the main thread, and again only when
 * something they show has changed. Each frame is then three images plus a few hundred short
 * lines for rain and traffic, and those run at 24 fps and stop 15 seconds after the last touch.
 */

/** Margin on each side of the bitmaps, as a share of the screen width, for parallax. */
internal const val BLEED = 0.1f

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

/** The three cuts of a painting: far sky, the city, the near street. They slide at different speeds. */
class CityLayers(val back: ImageBitmap, val mid: ImageBitmap, val near: ImageBitmap)

/** A finished painting and where its parts stand on the screen. */
class CityArt(
    val spec: CitySpec,
    /** About 15 MB. Not a state itself: Compose keeps a state's last value until the next frame, and that held on to it. */
    @Volatile private var full: CityLayers?,
    /** A quarter-size copy under 1 MB, always kept: home opens on it while the city is painted again. */
    private val small: CityLayers,
    val midTop: Int,
    val nearTop: Int,
    val midHeight: Int,
    /** The tower's light column, in screen coordinates. */
    val column: Rect,
) {
    /** The state the screen watches: whether the full painting is still here. */
    var complete by mutableStateOf(true)
        private set
    val layers get() = if (complete) full ?: small else small
    fun shrink() { full = null; complete = false }
}

object City {
    private val shown = mutableStateOf<CityArt?>(null)

    /** The painting on show. The one it replaces shrinks at once. */
    var cached: CityArt?
        get() = shown.value
        set(new) { shown.value?.takeIf { it !== new }?.shrink(); shown.value = new }

    /** A game started, or home has been out of sight for half a minute: keep only the small copy. */
    fun release() { cached?.shrink() }

    /** Off in tests, which draw in software. */
    @Volatile var hardware = true

    fun paint(context: Context, s: CitySpec): CityArt = Painter(context, s).paint()
}

/** The painting for [spec], or the previous one (or its small copy) while a new one is being made. */
@Composable
fun rememberCity(spec: CitySpec?, inline: Boolean = false): CityArt? {
    val context = LocalContext.current
    if (inline) return remember(spec) { spec?.let { City.paint(context, it) } }
    // Only while home shows. Leaving home, for a game or anything else, cancels it, so a city
    // painted for nobody is never kept.
    WhileVisible(spec) {
        if (spec == null || City.cached?.let { it.complete && it.spec == spec } == true) return@WhileVisible
        withContext(Dispatchers.Default) { runCatching { City.paint(context, spec) }.getOrNull() }?.let { City.cached = it }
    }
    return City.cached?.takeIf { spec == null || (it.spec.width == spec.width && it.spec.height == spec.height) }
}

/**
 * The city's clock: [seconds] drives rain and traffic, [flow] is 1 while they move and 0 at rest.
 * Everything else that moves by itself on home stops with it, once it is [asleep].
 */
class CityClock {
    val seconds = mutableFloatStateOf(0f)
    val flow = mutableFloatStateOf(0f)
    internal var left = CITY_AWAKE_MS
    var asleep by mutableStateOf(false)
        internal set

    /** Any touch keeps the city going, or starts it again. */
    fun wake() { left = CITY_AWAKE_MS; asleep = false }
}

/** For tests: hands over the clock home is using. */
internal var onCityClock: ((CityClock) -> Unit)? = null

private const val CITY_AWAKE_MS = 15_000L

/** 24 fps: the drawing is chunky, so it suits it, and a 120 Hz screen shows each frame for exactly five refreshes. */
internal const val RETRO_FRAME_MS = 42L

/**
 * Ticks at 24 fps while [running], or 12 when [eased]. It rests 15 seconds after the last
 * touch, so a phone left on the home screen isn't redrawing for nobody. The rain thins out as it
 * stops, rather than hanging in the air.
 */
@Composable
fun rememberCityClock(running: Boolean, eased: Boolean, wake: Any?, clock: CityClock = remember { CityClock() }): CityClock {
    remember(clock) { onCityClock?.invoke(clock) }
    LaunchedEffect(wake) { clock.wake() }
    LaunchedEffect(running) { if (running) clock.wake() else clock.flow.floatValue = 0f }
    WhileVisible(listOf(running, eased, clock.asleep)) {
        if (clock.asleep) return@WhileVisible
        clock.left = CITY_AWAKE_MS
        // No moving city (a wallpaper, motion switched off): the rest of home still goes to sleep on time.
        if (!running) { while (clock.left > 0) { delay(1_000); clock.left -= 1_000 }; clock.asleep = true; return@WhileVisible }
        val step = if (eased) RETRO_FRAME_MS * 2 else RETRO_FRAME_MS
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
