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
}
