package dev.coollauncher

import androidx.compose.ui.test.junit4.createComposeRule
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.WeatherNow
import dev.coollauncher.data.NeonClock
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

/** Every part of town, in the light and weather that suits it least. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h873dp-night-xxhdpi")
class DistrictScreenshotTest {
    @get:Rule val compose = createComposeRule()

    /** A day on which [d] comes up at [hour]. */
    private fun at(d: District, hour: Int) = (0L..3L).map { Fixtures.evening.withHour(hour).minusDays(it) }.first { districtAt(it) == d }

    private fun shoot(name: String, d: District, hour: Int, sky: String, mode: NeonMode = NeonMode.Nominal, face: NeonClock = NeonClock.Hud, phone: PhoneState = Fixtures.phone.copy(battery = 78)) =
        compose.shoot(name, mode) { Fixtures.Home(HomeStyle(face, realWeather = true), MusicState.Idle, now = at(d, hour), weather = WeatherNow(sky, 24, 0L, "Downtown"), phone = phone) }

    @Test fun docksNight() = shoot("city_docks_night", District.Docks, 21, "Clear night")
    @Test fun docksDusk() = shoot("city_docks_dusk", District.Docks, 18, "Fog", face = NeonClock.Ring)
    @Test fun stacksNight() = shoot("city_stacks_night", District.Stacks, 22, "Rainy")
    @Test fun stacksDay() = shoot("city_stacks_day", District.Stacks, 11, "Sunny", face = NeonClock.Stack)
    @Test fun lanternNight() = shoot("city_lantern_night", District.Lantern, 20, "Thunderstorm")
    @Test fun lanternDawn() = shoot("city_lantern_dawn", District.Lantern, 6, "Clear")
    @Test fun lanternCritical() = shoot("city_lantern_critical", District.Lantern, 20, "Clear night", NeonMode.Critical, phone = Fixtures.phone.copy(battery = 8))
}
