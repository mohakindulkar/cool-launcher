package dev.coollauncher

import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.coollauncher.edge.GameMode
import dev.coollauncher.system.WhileVisible
import dev.coollauncher.ui.neon.City
import dev.coollauncher.ui.neon.CityArt
import dev.coollauncher.ui.neon.CitySpec
import dev.coollauncher.ui.neon.CityWeather
import dev.coollauncher.ui.neon.District
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonColors
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.ui.neon.SkyPhase
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The launcher must cost nothing while something else, above all a game, is in front. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
class BackgroundTest {
    @get:Rule val compose = createComposeRule()

    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    @Test fun timersStopInTheBackgroundAndComeBack() {
        val owner = Owner().apply { lifecycle.currentState = Lifecycle.State.RESUMED }
        var ticks = 0
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { WhileVisible(Unit) { while (true) { ticks++; delay(1000) } } }
        }
        fun pass(s: Long) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(s * 1000); compose.waitForIdle() }
        pass(5)
        assertTrue("ticked $ticks times", ticks in 4..7)
        compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.CREATED }
        val before = ticks
        pass(60)
        assertEquals("woke up in the background", before, ticks)
        compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        pass(3)
        assertTrue("did not come back", ticks > before)
    }

    /** The city keeps moving on a warm phone, rests when left alone, and one touch starts it again. */
    @Test fun theCityMovesWarmRestsAndWakes() {
        val owner = Owner().apply { lifecycle.currentState = Lifecycle.State.RESUMED }
        lateinit var clock: dev.coollauncher.ui.neon.CityClock
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) { clock = dev.coollauncher.ui.neon.rememberCityClock(running = true, eased = true, wake = 0) }
        }
        fun pass(s: Long) { compose.mainClock.advanceTimeBy(s * 1000); compose.waitForIdle() }
        fun moved(s: Long): Float { val a = clock.seconds.floatValue; pass(s); return clock.seconds.floatValue - a }
        assertTrue("a warm phone froze the city", moved(5) > 4f)
        assertEquals("rain should be falling", 1f, clock.flow.floatValue)
        pass(200)
        assertEquals("still drawing for nobody", 0f, moved(10))
        assertEquals("rain left hanging in the air", 0f, clock.flow.floatValue)
        compose.runOnUiThread { clock.wake() }; compose.waitForIdle()
        assertTrue("a touch did not wake the city", moved(5) > 4f)
        assertEquals(1f, clock.flow.floatValue)
    }

    /** The same through home itself: a thumb anywhere on the screen is enough. */
    @Test fun touchingHomeWakesTheCity() {
        val owner = Owner().apply { lifecycle.currentState = Lifecycle.State.RESUMED }
        compose.mainClock.autoAdvance = false
        var clock: dev.coollauncher.ui.neon.CityClock? = null
        dev.coollauncher.ui.neon.onCityClock = { clock = it }
        try {
            compose.setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                    NeonTheme(dev.coollauncher.data.Accent.Acid, dev.coollauncher.ui.neon.NeonMode.Nominal) { Fixtures.Home(music = dev.coollauncher.ui.neon.MusicState.Idle, alive = true) }
                }
            }
            fun moved(s: Long): Float { val a = clock!!.seconds.floatValue; compose.mainClock.advanceTimeBy(s * 1000); compose.waitForIdle(); return clock!!.seconds.floatValue - a }
            compose.mainClock.advanceTimeBy(100)
            assertTrue(moved(2) > 1f)
            clock!!.left = 100
            moved(2)
            assertEquals(0f, moved(2))
            compose.onRoot().performTouchInput { down(center); up() }
            compose.waitForIdle()
            assertTrue("a touch did not wake the city", moved(2) > 1f)
        } finally { dev.coollauncher.ui.neon.onCityClock = null }
    }

    /** Tapping the edge bar ad does its job once; the tab beside it only waves it away. */
    @Test fun adsActAndCanBeWavedAway() {
        val fault = dev.coollauncher.ui.neon.EdgeFault.SwitchedOff
        val done = ArrayList<dev.coollauncher.ui.neon.AdTap>()
        dev.coollauncher.ui.neon.AdMemory.clear()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NeonTheme(dev.coollauncher.data.Accent.Acid, dev.coollauncher.ui.neon.NeonMode.Nominal) {
                Fixtures.Home(music = dev.coollauncher.ui.neon.MusicState.Idle, edge = fault, onAd = { done += it.tap; dev.coollauncher.ui.neon.Ad("READING", "Here it is.", "空", 1, sky = dev.coollauncher.ui.neon.CityWeather.Snow) })
            }
        }
        fun pass(ms: Long) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
        fun up(text: String) = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        pass(500)
        assertTrue(up("edge bar offline"))
        compose.onNode(androidx.compose.ui.test.hasContentDescription("edge bar offline", substring = true)).performTouchInput { down(center); up() }
        pass(500)
        assertEquals(listOf(dev.coollauncher.ui.neon.AdTap.EdgeOn), done)
        assertTrue("the reading did not show", up("reading"))
        pass(9_000)
        assertTrue("the reading stayed", !up("reading"))
        assertTrue("still broken, so it should still say so", up("edge bar offline"))
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Dismiss ad")).performTouchInput { down(center); up() }
        pass(500)
        assertTrue("could not be waved away", !up("edge bar offline"))
        assertEquals(1, done.size)
        dev.coollauncher.ui.neon.AdMemory.clear()
    }

    /** In every district: one tap does nothing, two are home's double tap, three are Do Not Disturb, which hides every ad. */
    @Test fun threeTapsOnTheLandmark() {
        var quiet by androidx.compose.runtime.mutableStateOf(false)
        var day by androidx.compose.runtime.mutableStateOf(Fixtures.evening)
        var doubles = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            NeonTheme(dev.coollauncher.data.Accent.Acid, dev.coollauncher.ui.neon.NeonMode.Nominal) {
                Fixtures.Home(now = day, edge = dev.coollauncher.ui.neon.EdgeFault.SwitchedOff, quiet = quiet, onLandmark = { quiet = !quiet }, onDoubleTap = { doubles++ })
            }
        }
        fun pass(ms: Long) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
        fun ad() = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Billboard", substring = true)).fetchSemanticsNodes().isNotEmpty()
        fun tap(times: Int) {
            repeat(times) {
                compose.onNode(androidx.compose.ui.test.hasContentDescription("Tower.", substring = true)).performTouchInput { down(center); advanceEventTime(40); up() }
                pass(120)
            }
            pass(800)
        }
        dev.coollauncher.ui.neon.AdMemory.clear()
        for (hour in 0..3) {
            day = Fixtures.evening.plusHours(hour.toLong()); pass(600)
            assertTrue(ad())
            tap(1); assertTrue(!quiet && doubles == 2 * hour)
            tap(2); assertTrue(!quiet && doubles == 2 * hour + 1)
            tap(3); assertTrue("three taps weren't heard in hour $hour", quiet)
            assertTrue("a hologram stayed", !ad())
            tap(2); assertTrue(quiet && doubles == 2 * hour + 2)
            tap(3); assertTrue(!quiet && ad())
        }
    }

    @Test fun aGameClosesTheLauncherAndFreesTheCity() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("launcher", 0).edit().putBoolean("perm_intro_shown", true).commit()
        City.cached = city()
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            var a: MainActivity? = null
            s.onActivity { a = it }
            s.moveToState(Lifecycle.State.CREATED) // Z-Tune, then the game, comes to the front
            try {
                GameMode.set(true, "com.activision.callofduty.shooter")
                shadowOf(Looper.getMainLooper()).idle()
                assertTrue("the launcher stayed open behind the game", a!!.isFinishing)
                assertNull("the city stayed in memory", City.cached)
            } finally { GameMode.set(false, null) }
        }
    }

    /** A budget, so the city can't quietly grow: a 1080 x 2400 phone, and every district the same. */
    @Test fun everyDistrictFitsTheMemoryBudget() {
        for (d in District.entries) {
            val art = city(d)
            val mb = listOf(art.back, art.mid, art.near).sumOf { it.asAndroidBitmap().allocationByteCount / 1048576.0 }
            assertTrue("$d takes $mb MB", mb < 16)
        }
    }

    private fun city(d: District = District.Core): CityArt {
        lateinit var c: NeonColors
        if (!painted) { compose.setContent { NeonTheme(dev.coollauncher.data.Accent.Acid, dev.coollauncher.ui.neon.NeonMode.Nominal) { colors = LocalNeon.current } }; compose.waitForIdle(); painted = true }
        c = colors!!
        return City.paint(ApplicationProvider.getApplicationContext(), CitySpec(1080, 2400, 930, 3f, 60, SkyPhase.Night, CityWeather.Rain, c, d))
    }
    private var painted = false
    private var colors: NeonColors? = null
}
