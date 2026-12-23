package dev.coollauncher

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.coollauncher.data.Accent
import dev.coollauncher.data.Backdrop
import dev.coollauncher.data.Prefs
import dev.coollauncher.system.Weather
import dev.coollauncher.ui.neon.CityWeather
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.SkyPhase
import dev.coollauncher.ui.neon.cityWeather
import dev.coollauncher.ui.neon.skyPhase
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.Strain
import dev.coollauncher.system.strainOf
import dev.coollauncher.ui.neon.AdTap
import dev.coollauncher.ui.neon.District
import dev.coollauncher.ui.neon.adsFor
import dev.coollauncher.ui.neon.cityWeatherAt
import dev.coollauncher.ui.neon.districtAt
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LauncherLogicTest {
    @Test fun phoneStateBeatsTheHour() {
        assertEquals(SkyPhase.Critical, skyPhase(12, NeonMode.Critical))
        assertEquals(SkyPhase.Late, skyPhase(23, NeonMode.Netrunner))
        assertEquals(listOf(SkyPhase.Dawn, SkyPhase.Day, SkyPhase.Dusk, SkyPhase.Night), listOf(5, 7, 17, 20).map { skyPhase(it, NeonMode.Nominal) })
    }

    /** Every condition the weather service can name lands on the right sky. */
    @Test fun weatherCodesReachTheCity() {
        val got = listOf(0, 1, 3, 45, 53, 61, 65, 73, 80, 95).map { cityWeather(Weather.describe(it, true)) }
        assertEquals(listOf(CityWeather.Clear, CityWeather.Cloud, CityWeather.Cloud, CityWeather.Fog, CityWeather.Rain, CityWeather.Rain,
            CityWeather.Storm, CityWeather.Snow, CityWeather.Rain, CityWeather.Storm), got)
        assertEquals(CityWeather.Clear, cityWeather(null))
    }

    /** Someone updating from the Expressive look lands on the city with everything else kept. */
    @Test fun expressiveUsersKeepTheirSetup() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val sp = ctx.getSharedPreferences("launcher", 0)
        sp.edit().putInt("look", 0).putInt("palette", 1).putBoolean("themed_icons", true).putInt("clock_style_v2", 3)
            .putInt("accent", 1).putString("favorites", "a\nb").putStringSet("hidden_packages", setOf("x.y")).commit()
        val p = Prefs(ctx)
        assertEquals(Backdrop.City, p.backdrop.value)
        assertEquals(Accent.Ice, p.accent.value)
        assertEquals(listOf("a", "b"), p.favorites.value)
        assertEquals(setOf("x.y"), p.hiddenPackages.value)
        assertFalse(sp.contains("look") || sp.contains("palette") || sp.contains("themed_icons") || sp.contains("clock_style_v2"))
    }

    @Test fun sideSwipesSplitTheScreenInThreeEqualBands() {
        val h = 2400f
        for (right in listOf(true, false)) {
            val hits = (0 until 2400).map { SwipeSlot.at(right, it + 0.5f, h) }.groupingBy { it }.eachCount()
            assertEquals(SwipeSlot.entries.filter { it.right == right }.associateWith { 800 }, hits)
        }
        assertEquals(SwipeSlot.LeftBottom, SwipeSlot.at(false, h, h))
    }

    /** The swipes someone picked before there were six keep working in the matching place. */
    @Test fun oldSwipeChoicesMoveOver() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val sp = ctx.getSharedPreferences("launcher", 0)
        sp.edit().putString("swipe_left_pkg", "a.tune").putString("swipe_right_bottom_pkg", "b.music").commit()
        assertEquals(mapOf("LeftTop" to "a.tune", "RightBottom" to "b.music"), Prefs(ctx).swipePackages.value)
        val p = Prefs(ctx) // a second start must not lose them
        p.setSwipePackage(SwipeSlot.RightTop, "c.app")
        p.setSwipePackage(SwipeSlot.LeftTop, null)
        assertEquals(mapOf("RightBottom" to "b.music", "RightTop" to "c.app"), Prefs(ctx).swipePackages.value)
    }

    /** A new view every hour and new weather every quarter, all year, never the same twice in a row. */
    @Test fun theCityNeverStandsStill() {
        var t = LocalDateTime.of(2026, 1, 1, 0, 0)
        val views = mutableListOf<District>(); val skies = mutableListOf<CityWeather>()
        while (t.year == 2026) { if (t.minute == 0) views += districtAt(t); skies += cityWeatherAt(t); t = t.plusMinutes(15) }
        assertTrue(views.zipWithNext().all { (a, b) -> a != b })
        assertTrue(skies.zipWithNext().all { (a, b) -> a != b })
        assertTrue(views.chunked(24).all { day -> day.windowed(4).all { it.toSet().size == 4 } })
        assertTrue(skies.chunked(4).all { it.toSet().size == 4 })
        assertEquals(CityWeather.entries.toSet() - CityWeather.Cloud, skies.toSet())
        // Blossom belongs to Lantern Row alone.
        assertTrue(skies.withIndex().filter { it.value == CityWeather.Sakura }.all { views[it.index / 4] == District.Lantern })
    }

    /** What's wrong with the phone always comes before the noise, and there's enough noise to go round. */
    @Test fun adsPutThePhoneFirst() {
        val now = LocalDateTime.of(2026, 12, 23, 21, 0)
        val low = adsFor(PhoneState(9, false, 30f, 7_000L, 7_200L), CityWeather.Rain, 24, now)
        assertEquals(listOf(AdTap.BatterySaver, AdTap.ClearRam), low.take(2).map { it.tap })
        assertTrue(low.drop(2).all { it.tap == AdTap.Next })
        for (d in District.entries) assertTrue(adsFor(PhoneState(70, false, 30f, 3_000L, 7_200L), CityWeather.Fog, 24, now, d, "Song").size >= 13)
    }

    /** Warm after a game, or on battery saver, slows the city. Only overheating stops it. */
    @Test fun aWarmPhoneOnlySlowsTheCity() {
        assertEquals(listOf(Strain.None, Strain.None, Strain.Eased, Strain.Stopped, Strain.Stopped), (0..4).map { strainOf(false, it) })
        assertEquals(Strain.Eased, strainOf(true, 0))
    }
}
