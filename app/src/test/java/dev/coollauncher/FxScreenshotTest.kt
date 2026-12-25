package dev.coollauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.coollauncher.edge.EdgeItem
import dev.coollauncher.edge.EdgePanel
import dev.coollauncher.edge.EdgeUiState
import dev.coollauncher.edge.NeonRail
import dev.coollauncher.system.Air
import dev.coollauncher.system.Forecast
import dev.coollauncher.ui.neon.AdTap
import dev.coollauncher.ui.neon.Brand
import dev.coollauncher.ui.neon.CityWeather
import dev.coollauncher.ui.neon.District
import dev.coollauncher.ui.neon.EdgeFault
import dev.coollauncher.ui.neon.HoloCache
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.MusicState
import dev.coollauncher.ui.neon.NeonSwipeReveal
import dev.coollauncher.ui.neon.PowerOffFx
import dev.coollauncher.ui.neon.TargetLock
import dev.coollauncher.ui.neon.UnlockFxFrame
import dev.coollauncher.ui.neon.UnlockFxKind
import dev.coollauncher.ui.neon.adsFor
import dev.coollauncher.ui.neon.airAd
import dev.coollauncher.ui.neon.drawHolo
import dev.coollauncher.ui.neon.forecastAd
import dev.coollauncher.ui.neon.neonTear
import dev.coollauncher.ui.neon.powerOffScale
import dev.coollauncher.ui.neon.rememberHolo
import dev.coollauncher.ui.neon.screenTimeAd
import java.time.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h873dp-night-xxhdpi")
class FxScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun rail(left: Boolean, hint: String? = null) = EdgeUiState().apply {
        anchorY = 1300f
        items = listOf(EdgeItem("Home", null, null, null)) +
            listOf("Spotify", "WhatsApp", "Stage Z-Tune", "Chrome", "Instagram").map { EdgeItem(it, Fixtures.glyph(it.take(1)).asImageBitmap(), null, it) }
        selected = 2; active = true; usingShizuku = true; railFromLeft = left; this.hint = hint
    }
    @Test fun edgeRail() = compose.shoot("edge_rail") { Box(Modifier.fillMaxSize()) { NeonRail(rail(false), 1f) } }
    /** Through the real panel the overlay service shows, theme and all. */
    @Test fun edgeRailLeft() = compose.shoot("edge_rail_left") { EdgePanel(rail(true, "Open recents once to sync")) }
    /** A whole Back gesture through the real panel, one picture per 60 Hz frame: pull [to] dp in while drifting up, hold, let go. */
    private fun back(name: String, to: Float, fromLeft: Boolean, light: Boolean = false) {
        val ui = EdgeUiState().apply { backAnchorY = 1300f; backY = 1300f; backFromLeft = fromLeft }
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.fillMaxSize()) { Fixtures.Wallpaper { if (light) Box(Modifier.fillMaxSize().background(Color.White)) }; EdgePanel(ui) } }
        val pull = 16
        repeat(58) { i ->
            compose.runOnUiThread {
                if (i < pull) ui.apply { backPull = to * 3f * (i + 1) / pull; backArmed = backPull > 44 * 3f; backY = 1300f - 8f * i; backHeld = true }
                if (i == 26) ui.apply { backFired = backArmed; backHeld = false }
            }
            compose.mainClock.advanceTimeByFrame()
            compose.onRoot().captureRoboImage("$SHOTS/back/${name}_%02d.png".format(i))
        }
    }
    @Test fun backFires() = back("fire", 62f, false)
    @Test fun backFiresLeft() = back("left", 62f, true, light = true)
    @Test fun backTooShort() = back("short", 32f, false)

    private fun reveal(p: Float, fromLeft: Boolean, name: String) = compose.shoot(name) {
        Box(Modifier.fillMaxSize()) {
            Fixtures.Home(music = MusicState.Idle, shift = if (fromLeft) p else -p)
            NeonSwipeReveal({ p }, fromLeft, 1500f, if (fromLeft) "Google" else "Stage Z-Tune", Fixtures.nativeIcon("Z").asImageBitmap(), Icons.Rounded.RocketLaunch, band = 1)
        }
    }
    @Test fun revealHalf() = reveal(0.55f, true, "side_half")
    @Test fun revealArmed() = reveal(1.0f, false, "side_armed")
    @Test fun revealLaunch() = reveal(1.25f, true, "side_shutter")

    @Test fun lockSnap() = compose.shoot("launch_lock") { Box(Modifier.fillMaxSize()) { TargetLock(Rect(420f, 1500f, 600f, 1680f), 0.3f) } }

    private fun unlock(kind: UnlockFxKind, t: Float, name: String) = compose.shoot(name) {
        Box(Modifier.fillMaxSize()) { Fixtures.Home(music = MusicState.Idle); UnlockFxFrame(kind, t, 1f) }
    }
    @Test fun braindanceSplit() = unlock(UnlockFxKind.Braindance, 0.3f, "unlock_braindance_split")
    @Test fun braindanceSnap() = unlock(UnlockFxKind.Braindance, 0.66f, "unlock_braindance_snap")
    @Test fun psychosisSpike() = unlock(UnlockFxKind.Cyberpsychosis, 0.27f, "unlock_psychosis_spike")
    @Test fun psychosisStable() = unlock(UnlockFxKind.Cyberpsychosis, 0.72f, "unlock_psychosis_stable")

    private fun powerOff(t: Float, name: String) = compose.shoot(name) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                val (sx, sy) = powerOffScale(t)
                scaleX = sx; scaleY = sy
                alpha = if (t > 0.62f) 0f else 1f
            }) { Fixtures.Home(music = MusicState.Idle) }
            PowerOffFx(t)
        }
    }
    @Test fun powerOffSqueeze() = powerOff(0.3f, "poweroff_squeeze")
    @Test fun powerOffDot() = powerOff(0.68f, "poweroff_dot")

    @Test fun tear() = compose.shoot("drawer_tear") { Box(Modifier.fillMaxSize().neonTear(LocalNeon.current) { 0.7f }) { Fixtures.Home(music = MusicState.Idle) } }

    @Test fun appIcon() {
        compose.setContent {
            Row(
                Modifier.background(Color(0xFF2A2A2A)).padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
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
        compose.onRoot().captureRoboImage("$SHOTS/app_icon.png")
    }


    /** One ad per advertiser, side by side. */
    @Test fun billboards() = compose.shoot("ads") {
        val c = LocalNeon.current
        val w = 740f
        val now = LocalDateTime.of(2026, 12, 25, 19, 0)
        val all = CityWeather.entries.flatMap { adsFor(Fixtures.phone.copy(battery = 78), it, 24, now, District.Lantern, "Intervals") }
        val arts = Brand.entries.map { b -> rememberHolo(all.first { it.brand == b }, w)!! }
        val caches = arts.map { val l = androidx.compose.ui.graphics.rememberGraphicsLayer(); remember(l) { HoloCache(l) } }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(c.bg)
            var y = 20f
            arts.forEachIndexed { i, a -> drawHolo(a, Rect(120f, y, 120f + w, y + a.height), c, 0f, 0f, 1f, caches[i]); y += a.height + 22f }
        }
    }

    /** What tapped holograms turn into, and the ones that only show when something is wrong. */
    @Test fun readings() = compose.shoot("ads_readings") {
        val c = LocalNeon.current
        val now = LocalDateTime.of(2026, 12, 25, 6, 0)
        val live = adsFor(Fixtures.phone.copy(tempC = 44f), CityWeather.Rain, 24, now, edge = EdgeFault.SwitchedOff, update = "0.7.6")
        val all = live.take(3) + live.filter { it.tap in listOf(AdTap.Forecast, AdTap.Alarms) } + listOf(
            forecastAd(Forecast("Partly cloudy", 24, 31, 18, false, "7 PM")),
            airAd(Air(156, 65)),
            screenTimeAd(18_720_000L, listOf("Call of Duty" to 7_800_000L, "Instagram" to 3_840_000L, "YouTube" to 2_880_000L)),
        )
        val arts = all.map { rememberHolo(it, 670f)!! }
        val caches = arts.map { val l = androidx.compose.ui.graphics.rememberGraphicsLayer(); remember(l) { HoloCache(l) } }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(c.bg)
            var y = 20f
            arts.forEachIndexed { i, a -> drawHolo(a, Rect(120f, y, 790f, y + a.height), c, 0f, 0f, 1f, caches[i]); y += a.height + 22f }
        }
    }
}
