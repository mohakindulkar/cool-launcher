package dev.coollauncher

import dev.coollauncher.edge.BackWire
import dev.coollauncher.system.RamCleaner
import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.coollauncher.data.Accent
import dev.coollauncher.data.Backdrop
import dev.coollauncher.data.Prefs
import dev.coollauncher.data.Search
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.media.Waiting
import dev.coollauncher.system.Air
import dev.coollauncher.system.AppUsage
import dev.coollauncher.system.Forecast
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.Strain
import dev.coollauncher.system.Weather
import dev.coollauncher.system.strainOf
import dev.coollauncher.ui.neon.AdTap
import dev.coollauncher.ui.neon.CityWeather
import dev.coollauncher.ui.neon.District
import dev.coollauncher.ui.neon.EdgeFault
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.SkyPhase
import dev.coollauncher.ui.neon.adsFor
import dev.coollauncher.ui.neon.airAd
import dev.coollauncher.ui.neon.cityWeather
import dev.coollauncher.ui.neon.cityWeatherAt
import dev.coollauncher.ui.neon.districtAt
import dev.coollauncher.ui.neon.forecastAd
import dev.coollauncher.ui.neon.screenTimeAd
import dev.coollauncher.ui.neon.skyPhase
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
        assertTrue(low.drop(2).none { it.urgent })
        // These three only while they're true.
        fun heads(p: PhoneState, edge: EdgeFault? = null, update: String? = null) = adsFor(p, CityWeather.Rain, 24, now, edge = edge, update = update).map { it.head }
        val well = PhoneState(70, false, 30f, 3_000L, 7_200L)
        val rare = listOf("RUNNING TOO HOT", "EDGE BAR OFFLINE", "NEW CHROME IN STOCK")
        assertTrue(heads(well).none { it in rare })
        assertEquals(rare, heads(well.copy(tempC = 44f), EdgeFault.SwitchedOff, "9.9").take(3))
        for (d in District.entries) assertTrue(adsFor(PhoneState(70, false, 30f, 3_000L, 7_200L), CityWeather.Fog, 24, now, d, "Song").size >= 13)
    }

    /** Replies shaped like Open-Meteo's own documentation. */
    @Test fun forecastAndAirReadings() {
        fun reply(code: Int, odds: List<Int?>) = org.json.JSONObject("""{"current":{"time":"2026-12-23T17:15","temperature_2m":24.4,"weather_code":$code,"is_day":1},
            "hourly":{"time":${odds.indices.map { "\"2026-12-23T%02d:00\"".format(17 + it) }},"precipitation_probability":$odds},
            "daily":{"time":["2026-12-23"],"temperature_2m_max":[30.6],"temperature_2m_min":[17.5]}}""")
        assertEquals(Forecast("Partly cloudy", 24, 31, 18, false, "7 PM"), Weather.parseForecast(reply(2, listOf(5, null, 60, 80))))
        assertEquals(Forecast("Rainy", 24, 31, 18, true, "8 PM"), Weather.parseForecast(reply(61, listOf(90, 80, 70, 20))))
        val dry = forecastAd(Weather.parseForecast(reply(0, listOf(0, 0))))
        assertEquals("24° SUNNY", dry.head)
        assertEquals("No rain for 12 hours. High 31°, low 18°.", dry.body)
        assertEquals(CityWeather.Clear, dry.sky)
        assertEquals(Air(156, 65), Weather.parseAir(org.json.JSONObject("""{"current":{"us_aqi":156,"pm2_5":64.7}}""")))
        assertEquals("AQI 156", airAd(Air(156, 65)).head)
        assertEquals("NO SIGNAL", forecastAd(null).head)
    }

    @Test fun screenTimeCountsOneAppAtATime() {
        fun on(p: String, t: Long) = AppUsage.Shift(p, t, true)
        fun off(p: String, t: Long) = AppUsage.Shift(p, t, false)
        // In "a" at midnight, then b, a quick hop to c whose pause of b arrives late, and c still open.
        val t = AppUsage.tally(listOf(off("a", 100), on("b", 200), on("c", 500), off("b", 510), off("c", 600), on("c", 900)), 0, 1000)
        assertEquals(mapOf("a" to 100L, "b" to 300L, "c" to 200L), t)
        assertEquals("2H 5M TODAY", screenTimeAd(7_500_000L, listOf("Maps" to 7_500_000L)).head)
    }

    /** Warm after a game, or on battery saver, slows the city. Only overheating stops it. */
    @Test fun aWarmPhoneOnlySlowsTheCity() {
        assertEquals(listOf(Strain.None, Strain.None, Strain.Eased, Strain.Stopped, Strain.Stopped), (0..4).map { strainOf(false, it) })
        assertEquals(Strain.Eased, strainOf(true, 0))
    }

    @Test fun searchForgivesHowYouType() {
        val names = listOf("Call of Duty", "Calendar", "Discord", "Stage Z-Tune", "Google Pay", "Scoda")
        fun find(q: String) = Search.apps(names.map { Fixtures.app(it) }, q).map { it.label }
        assertEquals(listOf("Call of Duty", "Scoda"), find("cod"))
        assertEquals(listOf("Stage Z-Tune"), find("ztune"))
        assertEquals(listOf("Google Pay"), find("pay"))
        assertEquals(listOf("Call of Duty", "Calendar"), find("cal"))
        assertEquals(emptyList<String>(), find("zzz"))
    }

    @Test fun searchDoesSums() {
        val sums = mapOf("2+2" to "4", "18% of 2400" to "432", "(45+5)*3" to "150", "200+10%" to "220", "0.1+0.2" to "0.3", "5 x 3" to "15",
            "1,000/8" to "125", "-3*2" to "-6", "2^10" to "1024", "7-2=" to "5", "500-20%" to "400", "10/4" to "2.5", "2+3*4" to "14")
        for ((q, a) in sums) assertEquals(q, a, Search.answer(q))
        for (q in listOf("whatsapp", "7-eleven", "2048", "5/0", "2+", "(3", "", "9apps", "b-612", "-5", "1.2.3+1")) assertEquals(q, null, Search.answer(q))
    }

    @Test fun onlyRealNotificationsLightADot() {
        fun counts(flags: Int = 0, category: String? = null, clearable: Boolean = true, badge: Boolean = true) = Waiting.counts(flags, category, clearable, badge)
        assertEquals(true, counts(category = "msg"))
        assertEquals(false, counts(flags = Notification.FLAG_ONGOING_EVENT))
        assertEquals(false, counts(flags = Notification.FLAG_GROUP_SUMMARY))
        assertEquals(false, counts(category = "transport"))
        assertEquals(false, counts(clearable = false))
        assertEquals(false, counts(badge = false))
    }

    @Test fun clearingRamStopsThePhonesLauncherOnlyWhenItIsNotInUse() {
        assertEquals("com.android.launcher3", RamCleaner.idleStockHome(coolIsHome = true, neverClear = emptySet()))
        assertEquals(null, RamCleaner.idleStockHome(coolIsHome = false, neverClear = emptySet()))
        assertEquals(null, RamCleaner.idleStockHome(coolIsHome = true, neverClear = setOf("com.android.launcher3")))
    }

    /** Back's wire: still when the finger is still, gone soon after it lets go, and never past the strip's canvas. */
    @Test fun theBackWireSettlesAndEnds() {
        for (fire in listOf(true, false)) {
            val w = BackWire().apply { grab() }
            val pull = if (fire) 70f else 40f
            var far = 0f
            repeat(90) { w.step(1 / 60f, pull, fire, 400f, 430f); far = maxOf(far, w.x) }
            assertFalse("still drawing under a still finger", w.step(1 / 60f, pull, fire, 400f, 430f))
            assertTrue("$far", far < 105f && w.x > pull)
            assertEquals(430f, w.y, 1f)
            assertEquals(if (fire) 1f else 0f, w.lit, 0.01f)
            assertEquals(fire, w.charge == 1f)
            w.letGo(fire)
            var frames = 0
            while (w.live && frames < 200) { w.step(1 / 60f, 0f, false, 0f, 0f); frames++; assertTrue(w.x.isFinite() && w.x in 0f..far) }
            assertTrue("$frames frames", frames in 10..28)
        }
        // Caught mid-snap, it carries on from where it is.
        val w = BackWire().apply { grab(); repeat(30) { step(1 / 60f, 60f, true, 400f, 400f) }; letGo(true); step(1 / 60f, 0f, false, 0f, 0f) }
        val x = w.x
        w.grab(); w.step(0.001f, 60f, true, 400f, 400f)
        assertEquals(x, w.x, 3f)
    }
}
