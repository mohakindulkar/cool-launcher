package dev.coollauncher

import androidx.compose.ui.test.junit4.createComposeRule
import dev.coollauncher.data.Backdrop
import dev.coollauncher.data.NeonClock
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.WeatherNow
import dev.coollauncher.ui.neon.District
import dev.coollauncher.ui.neon.HomeStyle
import dev.coollauncher.ui.neon.MusicState
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.districtAt
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h873dp-night-xxhdpi")
class HomeScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private fun at(h: Int, m: Int = 12) = (0L..3L).map { Fixtures.evening.withHour(h).withMinute(m).minusDays(it) }.first { districtAt(it) == District.Core }

    @Test fun nightRain() = compose.shoot("home_night_rain") { Fixtures.Home(now = at(21, 47)) }
    @Test fun day() = compose.shoot("home_day") { Fixtures.Home(HomeStyle(showSigns = true), MusicState.Idle, now = at(11), weather = WeatherNow("Sunny", 31, 0L, "Downtown"), phone = PhoneState(92, true, 31f, 3_900_000_000L, 7_700_000_000L, minutesToFull = 23)) }
    @Test fun dusk() = compose.shoot("home_dusk_orbit") { Fixtures.Home(HomeStyle(NeonClock.Ring), MusicState.Idle, now = at(18, 38), weather = WeatherNow("Partly cloudy", 27, 0L, "Downtown")) }
    @Test fun dawn() = compose.shoot("home_dawn") { Fixtures.Home(HomeStyle(), MusicState.Idle, now = at(6, 25), weather = WeatherNow("Fog", 16, 0L, "Downtown")) }
    @Test fun late() = compose.shoot("home_late_tower", NeonMode.Netrunner) { Fixtures.Home(HomeStyle(NeonClock.Stack), MusicState.Idle, now = at(1, 5), weather = WeatherNow("Clear night", 18, 0L, "Downtown")) }
    @Test fun critical() = compose.shoot("home_critical", NeonMode.Critical) { Fixtures.Home(music = MusicState.NoAccess, phone = PhoneState(9, false, 44f, 7_100_000_000L, 7_700_000_000L), weather = null) }
    @Test fun blackout() = compose.shoot("home_ram_clear", ms = 1500) { Fixtures.Home(music = MusicState.Idle, purging = true) }
    @Test fun wallpaper() = compose.shoot("home_wallpaper") { Fixtures.Home(HomeStyle(backdrop = Backdrop.Wallpaper)) }
}
