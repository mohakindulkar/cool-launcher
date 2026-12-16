package dev.coollauncher

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Process
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.ClockStyle
import dev.coollauncher.data.Palette
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlaying
import dev.coollauncher.ui.drawer.AppDrawer
import dev.coollauncher.ui.home.HomeContent
import dev.coollauncher.ui.music.MusicState
import dev.coollauncher.ui.music.MusicWidget
import dev.coollauncher.ui.theme.LauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h873dp-night-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun glyph(letter: String): Bitmap {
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

    private fun app(label: String) = AppInfo(
        key = label, label = label,
        component = ComponentName("pkg.$label", "Main"),
        user = Process.myUserHandle(),
        icon = glyph(label.take(1)).asImageBitmap(),
        isAdaptive = true,
        mono = glyph(label.take(1)).asImageBitmap(),
    )

    private fun art(): Bitmap {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val p = Paint().apply {
            shader = LinearGradient(0f, 0f, 300f, 300f, 0xFFE8572A.toInt(), 0xFFF2B84B.toInt(), Shader.TileMode.CLAMP)
        }
        Canvas(b).drawRect(0f, 0f, 300f, 300f, p)
        return b
    }

    private val playing get() = NowPlaying(
        title = "Intervals", artist = "Rubicon Artist", art = art().asImageBitmap(),
        isPlaying = true, durationMs = 214_000, positionMs = 81_000,
        positionAt = SystemClock.elapsedRealtime(), speed = 1f, appLabel = "Music", sessionKey = "x",
    )

    private val favorites = listOf("Phone", "Messages", "Camera", "WhatsApp", "Play Store", "YouTube", "Instagram", "Maps")

    @Composable
    private fun Wallpaper(content: @Composable () -> Unit) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF26301A), Color(0xFF3B4A1C), Color(0xFF161B0E)))
            )
        ) { content() }
    }

    private fun home(style: ClockStyle, state: MusicState, name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LauncherTheme(Palette.Olive) {
                Wallpaper {
                    HomeContent(
                        clockStyle = style, onClockStyle = {}, onClockTap = {},
                        music = {
                            MusicWidget(state, AudioBars(28), {}, {}, {}, {}, {}, {}, {})
                        },
                        favorites = favorites.map(::app), themed = true,
                        onLaunch = { _, _ -> }, onRemoveFavorite = {}, onAppInfo = {}, onOpenDrawer = {},
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(1600)
        compose.onRoot().captureRoboImage("../screenshots/$name.png")
    }

    @Test fun homeTall() = home(ClockStyle.Tall, MusicState.Playing(playing), "home_tall_playing")
    @Test fun homeDial() = home(ClockStyle.Dial, MusicState.Playing(playing), "home_dial_playing")
    @Test fun homeWide() = home(ClockStyle.Wide, MusicState.Idle, "home_wide_idle")
    @Test fun homeNoAccess() = home(ClockStyle.Tall, MusicState.NoAccess, "home_tall_noaccess")

    @Test fun drawer() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LauncherTheme(Palette.Olive) {
                AppDrawer(
                    apps = (favorites + listOf("Calendar", "Clock", "Drive", "Files", "Gmail", "Notes", "Photos", "Settings", "Spotify", "Weather", "Wallet", "Contacts")).sorted().map(::app),
                    loading = false, themed = true, favoriteKeys = emptySet(),
                    onLaunch = { _, _ -> }, onToggleFavorite = {}, onAppInfo = {}, onUninstall = {}, onSearchStore = {}, onClose = {},
                )
            }
        }
        compose.mainClock.advanceTimeBy(800)
        compose.onRoot().captureRoboImage("../screenshots/drawer.png")
    }
}
