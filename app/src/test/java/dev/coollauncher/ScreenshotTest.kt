package dev.coollauncher

import dev.coollauncher.ui.neon.NeonSwipeReveal
import dev.coollauncher.ui.neon.neonTear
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.ClockStyle
import dev.coollauncher.data.Palette
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlaying
import dev.coollauncher.data.AppGroups
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.data.Look
import dev.coollauncher.data.Accent
import dev.coollauncher.data.NeonClock
import dev.coollauncher.ui.neon.MusicCallbacks
import dev.coollauncher.ui.neon.NeonHome
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.edge.EdgeItem
import dev.coollauncher.edge.EdgePanel
import dev.coollauncher.edge.NeonBackBubble
import dev.coollauncher.edge.EdgeUiState
import dev.coollauncher.ui.drawer.AppDrawer
import dev.coollauncher.ui.drawer.AppGroup
import dev.coollauncher.ui.drawer.DrawerActions
import dev.coollauncher.ui.gestures.LongPressLedger
import dev.coollauncher.ui.home.SwipeReveal
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RocketLaunch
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

    /** A stand-in "real" icon: a coloured rounded square with a letter, like a typical app icon. */
    private fun nativeIcon(label: String): Bitmap {
        val b = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888)
        val hues = intArrayOf(0xFF1E88E5.toInt(), 0xFF43A047.toInt(), 0xFFE53935.toInt(), 0xFFFB8C00.toInt(), 0xFF8E24AA.toInt(), 0xFF00ACC1.toInt(), 0xFFFDD835.toInt())
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = hues[(label.hashCode() and 0xffff) % hues.size] }
        val c = Canvas(b)
        c.drawRoundRect(android.graphics.RectF(8f, 8f, 160f, 160f), 44f, 44f, bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = 72f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        c.drawText(label.take(1), 84f, 110f, p)
        return b
    }

    private fun app(label: String, group: String = AppGroups.OTHER) = AppInfo(
        key = label, label = label,
        component = ComponentName("pkg.$label", "Main"),
        user = Process.myUserHandle(),
        icon = glyph(label.take(1)).asImageBitmap(),
        isAdaptive = true,
        mono = glyph(label.take(1)).asImageBitmap(),
        native = nativeIcon(label).asImageBitmap(),
        autoGroup = group,
    )

    private val noDrawerActions = DrawerActions({ _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    private val drawerApps = mapOf(
        AppGroups.CHAT to listOf("WhatsApp", "Messages", "Telegram"),
        AppGroups.SOCIAL to listOf("Instagram", "Reddit"),
        AppGroups.MUSIC to listOf("Spotify", "YT Music"),
        AppGroups.VIDEO to listOf("YouTube", "Netflix", "Prime Video"),
        AppGroups.GAMES to listOf("Stage Z-Tune", "BGMI", "Chess"),
        AppGroups.WORK to listOf("Gmail", "Calendar", "Drive", "Notion", "Claude"),
        AppGroups.SYSTEM to listOf("Settings", "Clock", "Files"),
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
                            MusicWidget(state, AudioBars(28), {}, {}, {}, {}, {}, {}, {}, {})
                        },
                        favorites = favorites.map(::app), themed = true,
                        onLaunch = { _, _ -> }, onRemoveFavorite = {}, onAppInfo = {}, onOpenDrawer = {},
                        ledger = LongPressLedger(),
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
    @Test fun homeBubble() = home(ClockStyle.Bubble, MusicState.Playing(playing), "home_bubble_playing")
    @Test fun homeNoAccess() = home(ClockStyle.Tall, MusicState.NoAccess, "home_tall_noaccess")

    private fun drawer(mode: DrawerMode, name: String, look: Look = Look.Expressive) {
        compose.mainClock.autoAdvance = false
        val apps = drawerApps.flatMap { (g, names) -> names.map { app(it, g) } }.sortedBy { it.label.lowercase() }
        val groups = drawerApps.map { (g, names) -> AppGroup(g, names.sorted().map { app(it, g) }) }
        val pinned = listOf("WhatsApp", "Instagram", "YouTube", "Spotify").map { app(it) }
        compose.setContent {
            val body: @Composable () -> Unit = {
                Wallpaper {
                    AppDrawer(apps, groups, mode, loading = false, favoriteKeys = emptySet(), actions = noDrawerActions,
                        pinned = pinned, look = look)
                }
            }
            if (look == Look.Neon) NeonTheme(Accent.Auto) {
                androidx.compose.runtime.CompositionLocalProvider(dev.coollauncher.ui.neon.LocalGlyphIcons provides true, content = body)
            } else LauncherTheme(Palette.Olive, body)
        }
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("../screenshots/$name.png")
    }

    private fun neonHome(
        face: NeonClock, state: MusicState, name: String, accent: Accent = Accent.Auto,
        mode: dev.coollauncher.ui.neon.NeonMode = dev.coollauncher.ui.neon.NeonMode.Nominal,
        phone: dev.coollauncher.system.PhoneState = dev.coollauncher.system.PhoneState(46, false, 33f, 5_200_000_000L, 8_000_000_000L),
        weather: dev.coollauncher.system.WeatherNow? = dev.coollauncher.system.WeatherNow("Rainy", 18, 0L),
        quickhacks: Boolean = false,
        purging: Boolean = false,
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NeonTheme(accent, mode) {
                Wallpaper {
                    NeonHome(
                        face = face, onFace = {}, music = state, bars = AudioBars(28),
                        musicCallbacks = MusicCallbacks({}, {}, {}, {}, {}, {}, {}),
                        favorites = favorites.map(::app), mono = false,
                        onLaunch = { _, _ -> }, onRemoveFavorite = {}, onAppInfo = {}, onOpenDrawer = {},
                        bootKey = 0,
                        phone = phone, weather = weather, hasPlace = weather != null,
                        showQuickhacks = quickhacks, animateTelemetry = false, ramPurging = purging,
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(2000)
        compose.onRoot().captureRoboImage("../screenshots/$name.png")
    }

    @Test fun neonHud() = neonHome(NeonClock.Hud, MusicState.Playing(playing), "neon_hud_playing", quickhacks = true)
    @Test fun neonRing() = neonHome(NeonClock.Ring, MusicState.Idle, "neon_ring_netrunner", mode = dev.coollauncher.ui.neon.NeonMode.Netrunner, weather = null)
    @Test fun neonStack() = neonHome(NeonClock.Stack, MusicState.NoAccess, "neon_stack_critical", mode = dev.coollauncher.ui.neon.NeonMode.Critical,
        phone = dev.coollauncher.system.PhoneState(9, false, 44f, 7_100_000_000L, 8_000_000_000L))
    @Test fun neonHudIdle() = neonHome(NeonClock.Hud, MusicState.Idle, "neon_hud_idle")
    @Test fun neonHudPurging() = neonHome(NeonClock.Hud, MusicState.Idle, "neon_hud_purging", purging = true)

    @Test fun neonRail() {
        compose.mainClock.autoAdvance = false
        val ui = EdgeUiState().apply {
            anchorY = 1300f
            items = listOf(EdgeItem("Home", null, null, null)) +
                listOf("Spotify", "WhatsApp", "Stage Z-Tune", "Chrome", "Instagram").map { EdgeItem(it, nativeIcon(it).asImageBitmap(), null, it) }
            selected = 2; active = true; usingShizuku = true
        }
        compose.setContent {
            NeonTheme(Accent.Auto) { Wallpaper { Box(Modifier.fillMaxSize()) { dev.coollauncher.edge.NeonRail(ui, 1f) } } }
        }
        compose.mainClock.advanceTimeBy(800)
        compose.onRoot().captureRoboImage("../screenshots/neon_rail.png")
    }
    @Test fun drawerNeon() = drawer(DrawerMode.Groups, "drawer_neon", Look.Neon)

    @Test fun drawerGroups() = drawer(DrawerMode.Groups, "drawer_groups")
    @Test fun drawerAtoZ() = drawer(DrawerMode.AtoZ, "drawer_az")

    @Test fun edgeRail() {
        compose.mainClock.autoAdvance = false
        val ui = EdgeUiState().apply {
            anchorY = 1300f
            items = listOf(EdgeItem("Home", null, null, null)) +
                listOf("Spotify", "WhatsApp", "Stage Z-Tune", "Chrome", "Instagram").map { EdgeItem(it, nativeIcon(it).asImageBitmap(), null, it) }
            selected = 2; hint = "OPEN RECENTS ONCE TO SYNC"
            active = true
        }
        compose.setContent {
            Wallpaper {
                Box(Modifier.fillMaxSize()) {
                    EdgePanel(ui)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.onRoot().captureRoboImage("../screenshots/edge_rail.png")
    }

    @Test fun edgeRailLeft() {
        compose.mainClock.autoAdvance = false
        val ui = EdgeUiState().apply {
            anchorY = 1300f
            items = listOf(EdgeItem("Home", null, null, null)) +
                listOf("Spotify", "WhatsApp", "Stage Z-Tune", "Chrome", "Instagram").map { EdgeItem(it, nativeIcon(it).asImageBitmap(), null, it) }
            selected = 2
            active = true
            railFromLeft = true
        }
        compose.setContent {
            Wallpaper {
                Box(Modifier.fillMaxSize()) {
                    EdgePanel(ui)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.onRoot().captureRoboImage("../screenshots/edge_rail_left.png")
    }

    @Test fun edgeBack() {
        compose.mainClock.autoAdvance = false
        val ui = EdgeUiState().apply { backAnchorY = 1100f; backProgress = 0.9f }
        compose.setContent {
            Wallpaper {
                Box(Modifier.fillMaxSize()) {
                    EdgePanel(ui)
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        compose.onRoot().captureRoboImage("../screenshots/edge_back.png")
    }

    private fun neonReveal(p: Float, fromLeft: Boolean, name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            dev.coollauncher.ui.neon.NeonTheme(dev.coollauncher.data.Accent.Acid) {
                Wallpaper {
                    Box(Modifier.fillMaxSize()) {
                        NeonSwipeReveal(p, fromLeft, 1200f, if (fromLeft) "Google" else "Stage Z-Tune", nativeIcon("Z").asImageBitmap(), Icons.Rounded.RocketLaunch)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        compose.onRoot().captureRoboImage("../screenshots/$name.png")
    }

    @Test fun neonRevealHalf() = neonReveal(0.6f, true, "neon_reveal_half")
    @Test fun neonRevealArmed() = neonReveal(1.0f, false, "neon_reveal_armed")
    @Test fun neonRevealLaunch() = neonReveal(1.3f, true, "neon_reveal_launch")

    @Test fun swipeReveal() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LauncherTheme(Palette.Olive) {
                Wallpaper {
                    Box(Modifier.fillMaxSize()) {
                        SwipeReveal(-1.0f, fromLeft = false, anchorY = 1200f, label = "Stage Z-Tune", icon = nativeIcon("Z").asImageBitmap(), fallbackIcon = Icons.Rounded.RocketLaunch)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        compose.onRoot().captureRoboImage("../screenshots/swipe_reveal.png")
    }

    private fun neonBack(progress: Float, fromLeft: Boolean, name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NeonTheme(Accent.Acid) {
                Wallpaper {
                    Box(Modifier.fillMaxSize()) {
                        NeonBackBubble(progress, 1100f, fromLeft)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        compose.onRoot().captureRoboImage("../screenshots/$name.png")
    }

    @Test fun neonBackHalf() = neonBack(0.55f, fromLeft = false, "neon_back_half")
    @Test fun neonBackArmed() = neonBack(1.0f, fromLeft = true, "neon_back_armed")

    private fun lock(t: Float, name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NeonTheme(Accent.Auto) { Wallpaper { Box(Modifier.fillMaxSize()) {
                dev.coollauncher.ui.neon.TargetLock(androidx.compose.ui.geometry.Rect(420f, 1500f, 600f, 1680f), t)
            } } }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onRoot().captureRoboImage("../screenshots/$name.png")
    }
    @Test fun neonLockSnap() = lock(0.3f, "neon_lock_snap")
    @Test fun neonLockExpand() = lock(0.7f, "neon_lock_expand")

    @Test fun appIcon() {
        compose.setContent {
            androidx.compose.foundation.layout.Row(
                Modifier.background(Color(0xFF2A2A2A)).padding(24.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp),
            ) {
                for (shape in listOf(CircleShape, RoundedCornerShape(30.dp))) {
                    Box(Modifier.size(160.dp).clip(shape)) {
                        // A launcher shows the middle 72 of the icon's 108 units, so scale up 1.5x.
                        Box(Modifier.size(160.dp).scale(1.5f)) {
                            Image(painterResource(R.drawable.ic_launcher_background), null, Modifier.fillMaxSize())
                            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
                        }
                    }
                }
                Box(Modifier.size(160.dp).clip(CircleShape).background(Color(0xFF3A3F2A))) {
                    Box(Modifier.size(160.dp).scale(1.5f)) {
                        Image(painterResource(R.drawable.ic_launcher_monochrome), null, Modifier.fillMaxSize(),
                            colorFilter = ColorFilter.tint(Color(0xFFDDE6B0)))
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("../screenshots/app_icon.png")
    }

    private fun unlockFx(kind: dev.coollauncher.ui.neon.UnlockFxKind, t: Float, name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NeonTheme(Accent.Auto) {
                Wallpaper {
                    Box(Modifier.fillMaxSize()) {
                        NeonHome(
                            face = NeonClock.Hud, onFace = {}, music = MusicState.Idle, bars = AudioBars(28),
                            musicCallbacks = MusicCallbacks({}, {}, {}, {}, {}, {}, {}),
                            favorites = emptyList(), mono = false,
                            onLaunch = { _, _ -> }, onRemoveFavorite = {}, onAppInfo = {}, onOpenDrawer = {},
                            bootKey = 0, animateTelemetry = false,
                        )
                        dev.coollauncher.ui.neon.UnlockFxFrame(kind, t, 1f)
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("../screenshots/$name.png")
    }
    @Test fun unlockBraindanceSplit() = unlockFx(dev.coollauncher.ui.neon.UnlockFxKind.Braindance, 0.3f, "unlock_braindance_split")
    @Test fun unlockBraindanceSnap() = unlockFx(dev.coollauncher.ui.neon.UnlockFxKind.Braindance, 0.66f, "unlock_braindance_snap")
    @Test fun unlockPsychosisSpike() = unlockFx(dev.coollauncher.ui.neon.UnlockFxKind.Cyberpsychosis, 0.27f, "unlock_psychosis_spike")
    @Test fun unlockPsychosisStable() = unlockFx(dev.coollauncher.ui.neon.UnlockFxKind.Cyberpsychosis, 0.72f, "unlock_psychosis_stable")

    private fun powerOff(t: Float, name: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NeonTheme(Accent.Auto) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val (sx, sy) = dev.coollauncher.ui.neon.powerOffScale(t)
                        scaleX = sx; scaleY = sy
                        alpha = if (t > 0.62f) 0f else 1f
                    }) {
                        Wallpaper {
                            NeonHome(
                                face = NeonClock.Hud, onFace = {}, music = MusicState.Idle, bars = AudioBars(28),
                                musicCallbacks = MusicCallbacks({}, {}, {}, {}, {}, {}, {}),
                                favorites = emptyList(), mono = false,
                                onLaunch = { _, _ -> }, onRemoveFavorite = {}, onAppInfo = {}, onOpenDrawer = {},
                                bootKey = 0, animateTelemetry = false,
                            )
                        }
                    }
                    dev.coollauncher.ui.neon.PowerOffFx(t)
                }
            }
        }
        compose.onRoot().captureRoboImage("../screenshots/$name.png")
    }
    @Test fun powerOffSqueeze() = powerOff(0.3f, "poweroff_squeeze")
    @Test fun powerOffDot() = powerOff(0.68f, "poweroff_dot")

    @Test fun neonTear() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NeonTheme(Accent.Auto) {
                Wallpaper {
                    Box(Modifier.fillMaxSize().neonTear(0.7f, dev.coollauncher.ui.neon.LocalNeon.current)) {
                        NeonHome(
                            face = NeonClock.Hud, onFace = {}, music = MusicState.Idle, bars = AudioBars(28),
                            musicCallbacks = MusicCallbacks({}, {}, {}, {}, {}, {}, {}),
                            favorites = emptyList(), mono = false,
                            onLaunch = { _, _ -> }, onRemoveFavorite = {}, onAppInfo = {}, onOpenDrawer = {},
                            bootKey = 0, animateTelemetry = false,
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2000)
        compose.onRoot().captureRoboImage("../screenshots/neon_tear.png")
    }
}

