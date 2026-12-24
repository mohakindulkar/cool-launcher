package dev.coollauncher

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Process
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dev.coollauncher.data.Accent
import dev.coollauncher.data.AppGroups
import dev.coollauncher.data.AppInfo
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlaying
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.WeatherNow
import dev.coollauncher.ui.neon.Ad
import dev.coollauncher.ui.neon.EdgeFault
import dev.coollauncher.ui.neon.HomeStyle
import dev.coollauncher.ui.neon.LocalGlyphIcons
import dev.coollauncher.ui.neon.MusicCallbacks
import dev.coollauncher.ui.neon.MusicState
import dev.coollauncher.ui.neon.NeonHome
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.NeonTheme
import java.time.LocalDateTime

/** Where the tests draw their pictures, inside the app module. */
const val SHOTS = "build/screens"

/** Sample phone, apps and music shared by the screenshot tests. */
object Fixtures {
    fun glyph(letter: String): Bitmap {
        val b = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 64f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        Canvas(b).drawText(letter, 84f, 84f + 22f, p)
        return b
    }

    /** A stand-in "real" icon: a coloured rounded square with a letter, like a typical app icon. */
    fun nativeIcon(label: String): Bitmap {
        val b = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888)
        val hues = intArrayOf(0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFF8E24AA.toInt(), 0xFF00ACC1.toInt(), 0xFFFDD835.toInt())
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hues[(label.hashCode() and 0xffff) % hues.size] }
        val c = Canvas(b)
        c.drawRoundRect(RectF(8f, 8f, 160f, 160f), 44f, 44f, bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = 72f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        c.drawText(label.take(1), 84f, 110f, p)
        return b
    }

    fun app(label: String, group: String = AppGroups.OTHER) = AppInfo(
        key = label, label = label,
        component = ComponentName("pkg.$label", "Main"),
        user = Process.myUserHandle(),
        glyph = glyph(label.take(1)).asImageBitmap(),
        native = nativeIcon(label).asImageBitmap(),
        autoGroup = group,
    )

    fun art(): Bitmap {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val p = Paint().apply {
            shader = LinearGradient(0f, 0f, 300f, 300f, 0xFFE8572A.toInt(), 0xFFF2B84B.toInt(), Shader.TileMode.CLAMP)
        }
        Canvas(b).drawRect(0f, 0f, 300f, 300f, p)
        return b
    }

    val playing get() = NowPlaying(
        title = "Intervals", artist = "Rubicon Artist", art = art().asImageBitmap(),
        isPlaying = true, durationMs = 214_000, positionMs = 81_000,
        positionAt = SystemClock.elapsedRealtime(), speed = 1f, appLabel = "Music", sessionKey = "x",
    )

    val evening: LocalDateTime = LocalDateTime.of(2026, 12, 23, 21, 47, 20)
    val phone = PhoneState(46, false, 33f, 5_200_000_000L, 7_700_000_000L)
    val rain = WeatherNow("Rainy", 24, 0L, "Downtown")
    val homeApps get() = listOf("Phone", "WhatsApp", "Camera", "YouTube", "Instagram").map { app(it) }

    @Composable
    fun Wallpaper(content: @Composable () -> Unit) = Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF26301A), Color(0xFF6B8A3C), Color(0xFFD8C27A)))),
    ) { content() }

    @Composable
    fun Home(
        style: HomeStyle = HomeStyle(),
        music: MusicState = MusicState.Playing(playing),
        phone: PhoneState = this.phone,
        weather: WeatherNow? = rain,
        now: LocalDateTime = evening,
        purging: Boolean = false,
        shift: Float = 0f,
        alive: Boolean = false,
        ownWeather: Boolean = false,
        edge: EdgeFault? = null,
        waiting: List<AppInfo> = emptyList(),
        quiet: Boolean = false,
        onLandmark: () -> Unit = {},
        onDoubleTap: () -> Unit = {},
        onNotifications: () -> Unit = {},
        onAd: suspend (Ad) -> Ad? = { null },
    ) = NeonHome(
        style = style.copy(realWeather = !ownWeather), onFace = {}, music = music, bars = AudioBars(28),
        musicCallbacks = MusicCallbacks({}, {}, {}, {}, {}, {}, {}),
        favorites = homeApps, onLaunch = { _, _ -> }, onRemoveFavorite = {}, onAppInfo = {},
        bootKey = 0, phone = phone, weather = weather, hasPlace = weather != null, ramPurging = purging,
        shift = { shift }, alive = alive, inlineCity = true, now = now, edge = edge, onAd = onAd, waiting = waiting, onNotifications = onNotifications, quiet = quiet, onLandmark = onLandmark, onDoubleTap = onDoubleTap,
    )
}

/** Renders [content] in the launcher's theme after [ms], and saves it as [SHOTS]/[name].png. */
fun ComposeContentTestRule.shoot(name: String, mode: NeonMode = NeonMode.Nominal, accent: Accent = Accent.Auto, ms: Long = 2000, glyphs: Boolean = true, content: @Composable () -> Unit) {
    mainClock.autoAdvance = false
    setContent {
        NeonTheme(accent, mode) { CompositionLocalProvider(LocalGlyphIcons provides glyphs) { Fixtures.Wallpaper(content) } }
    }
    mainClock.advanceTimeBy(ms)
    onRoot().captureRoboImage("$SHOTS/$name.png")
}
