package dev.coollauncher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.coollauncher.data.Accent
import dev.coollauncher.edge.EdgeItem
import dev.coollauncher.edge.EdgePanel
import dev.coollauncher.edge.EdgeUiState
import dev.coollauncher.edge.HandleMark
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
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.NeonSwipeReveal
import dev.coollauncher.ui.neon.NeonTheme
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    @Test fun edgeRail() = compose.shoot("edge_rail") { EdgePanel(rail(false)) }
    /** The app you're in: letting go changes nothing, so its blade is hollow. The guides rest on both edges. */
    @Test fun edgeRailStays() = compose.shoot("edge_rail_stays") {
        EdgePanel(rail(false).apply { selected = 0 })
        Canvas(Modifier.fillMaxSize()) { for (left in listOf(true, false)) HandleMark(density).draw(drawContext.canvas.nativeCanvas, size.width.toInt(), size.height.toInt(), size.height * 0.13f, left, Accent.Auto, 0.85f) }
    }
    /** It sits over every app, so a finger holding still must cost nothing: not one redraw. */
    @Test fun aStillFingerDrawsNothing() {
        val ui = rail(false).apply { active = false }
        var draws = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.fillMaxSize().drawWithContent { draws++; drawContent() }) { EdgePanel(ui) } }
        fun during(frames: Int, change: () -> Unit = {}): Int {
            compose.runOnUiThread(change)
            val before = draws
            repeat(frames) { compose.mainClock.advanceTimeByFrame(); compose.onRoot().captureToImage() }
            return draws - before
        }
        assertTrue("opening was not drawn", during(40) { ui.active = true } > 5)
        assertEquals("redraws while the finger is still", 0, during(30))
        assertTrue("moving was not drawn", during(40) { ui.selected = 3 } > 5)
        assertEquals("redraws after moving", 0, during(30))
        assertTrue("letting go was not drawn", during(30) { ui.switched = true; ui.active = false } > 5)
        assertEquals("redraws once it's gone", 0, during(30))
    }
    /** Every palette, with a name too long for its blade. */
    @Test fun edgeRailPalettes() = compose.shoot("edge_rail_palettes") {
        val long = rail(false).apply { items = items.map { if (it.label == "Stage Z-Tune") it.copy(label = "Netflix: Movies, Shows and Games") else it } }
        Column {
            for ((accent, mode) in listOf(Accent.Auto to NeonMode.Critical, Accent.Auto to NeonMode.Netrunner, Accent.Ice to NeonMode.Nominal))
                Box(Modifier.weight(1f).clipToBounds()) { NeonTheme(accent, mode) { NeonRail(long.apply { anchorY = 700f }) } }
        }
    }
    /** Open, run up three apps, let go: one picture per 60 Hz frame. */
    @Test fun edgeRailMoves() {
        val ui = rail(false).apply { selected = 0; active = false }
        compose.mainClock.autoAdvance = false
        compose.setContent { Box(Modifier.fillMaxSize()) { Fixtures.Wallpaper { Box(Modifier.fillMaxSize().background(Color.White)) }; EdgePanel(ui) } }
        repeat(52) { i ->
            compose.runOnUiThread {
                if (i == 1) ui.active = true
                if (i in listOf(12, 15, 18)) ui.selected++
                if (i == 32) { ui.switched = true; ui.active = false }
            }
            compose.mainClock.advanceTimeByFrame()
            compose.onRoot().captureRoboImage("$SHOTS/rail/%02d.png".format(i))
        }
    }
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
