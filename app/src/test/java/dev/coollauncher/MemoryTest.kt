package dev.coollauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.coollauncher.data.Accent
import dev.coollauncher.data.AppRepository
import dev.coollauncher.ui.neon.City
import dev.coollauncher.ui.neon.CityArt
import dev.coollauncher.ui.neon.CityLayers
import dev.coollauncher.ui.neon.CitySpec
import dev.coollauncher.ui.neon.CityWeather
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonColors
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.ui.neon.SkyPhase
import java.lang.ref.WeakReference
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Budgets, so the launcher can't quietly grow again: what it keeps for each app, and what it keeps behind other apps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
class MemoryTest {
    @get:Rule val compose = createComposeRule()
    @After fun tearDown() { City.cached = null }

    private fun CityLayers.mb() = listOf(back, mid, near).sumOf { it.asAndroidBitmap().allocationByteCount / 1048576.0 }

    private fun city(): CityArt {
        lateinit var c: NeonColors
        compose.setContent { NeonTheme(Accent.Acid, NeonMode.Nominal) { c = LocalNeon.current } }
        compose.waitForIdle()
        return City.paint(ApplicationProvider.getApplicationContext(), CitySpec(1080, 2400, 930, 3f, 60, SkyPhase.Night, CityWeather.Rain, c))
    }

    @Test fun anAppsSignTakesUnderTenKilobytes() {
        val disc = ShapeDrawable(OvalShape()).apply { paint.color = Color.WHITE }
        for ((kind, icon) in listOf("themed" to AdaptiveIconDrawable(ColorDrawable(Color.BLUE), disc, disc), "adaptive" to AdaptiveIconDrawable(ColorDrawable(Color.BLUE), disc), "plain" to disc)) {
            val b = AppRepository.glyph(icon).asAndroidBitmap()
            assertEquals(kind, Bitmap.Config.ALPHA_8, b.config)
            assertTrue("$kind takes ${b.allocationByteCount} bytes", b.allocationByteCount < 10_000)
            assertTrue("$kind is blank", (0 until b.width).any { Color.alpha(b.getPixel(it, b.height / 2)) > 128 })
        }
    }

    @Test fun aReleasedCityLeavesOnlyItsSmallCopy() {
        val art = city()
        assertTrue(art.complete && art.layers.mb() > 10)
        City.cached = art
        City.release()
        assertFalse(art.complete)
        assertTrue("${art.layers.mb()} MB stayed", art.layers.mb() < 1)
    }

    /** A glance at another app keeps the city; half a minute away lets it go. */
    @Test fun halfAMinuteAwayFreesTheCityAndComingBackKeepsAPicture() {
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("launcher", 0).edit().putBoolean("perm_intro_shown", true).commit()
        val art = city()
        City.cached = art
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            City.cached = art
            s.moveToState(Lifecycle.State.CREATED)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20))
            assertTrue("gone after a glance", art.complete)
            s.moveToState(Lifecycle.State.RESUMED)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(20))
            City.cached = art
            assertTrue("coming back didn't stop the clock", art.complete)
            s.moveToState(Lifecycle.State.CREATED)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(31))
            assertFalse("still held after 31 seconds", City.cached!!.complete)
        }
    }

    /** The clean-up runs the moment the city is let go, before Compose's next frame would drop a state's old value. */
    @Test
    fun aCityThatWasLetGoCanBeCollectedAtOnce() {
        val first = city()
        fun show() { City.cached = City.paint(ApplicationProvider.getApplicationContext(), first.spec); Snapshot.sendApplyNotifications() }
        fun gone(what: String, letGo: () -> Unit) {
            show()
            val pictures = WeakReference(City.cached!!.layers)
            letGo()
            repeat(20) { if (pictures.get() != null) { System.gc(); Thread.sleep(50) } }
            assertNull("the $what city stayed in memory", pictures.get())
        }
        gone("released") { City.release() }
        gone("replaced") { City.cached = first }
    }
}
