package dev.coollauncher

import android.app.Application
import android.content.Intent
import android.os.BatteryManager
import android.os.Looper
import android.view.Display
import android.view.MotionEvent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.MainTestClock
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.coollauncher.system.PhoneState
import dev.coollauncher.data.Accent
import dev.coollauncher.data.Backdrop
import dev.coollauncher.ui.neon.MusicState
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.ui.neon.HomeStyle
import dev.coollauncher.ui.neon.rememberNow
import java.time.Duration
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDisplayManager
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** An untouched home screen must stop asking for frames. Counts the frames in which anything on it changed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
class IdleHomeTest {
    @get:Rule val compose = createComposeRule()

    private class Owner : LifecycleOwner { override val lifecycle = LifecycleRegistry(this) }
    private val owner = Owner().apply { lifecycle.currentState = Lifecycle.State.RESUMED }
    private var phone by mutableStateOf(PhoneState(battery = 60, charging = false))

    private fun home(style: HomeStyle = HomeStyle()) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                NeonTheme(Accent.Acid, NeonMode.Nominal) { Fixtures.Home(music = MusicState.Idle, alive = true, phone = phone, style = style) }
            }
        }
    }

    private fun busy(s: Int) = busyShare(compose.mainClock, s)

    @Test fun anUntouchedHomeStopsDrawing() {
        home()
        assertTrue("the city should move at first", busy(3) > 0.3f)
        compose.mainClock.advanceTimeBy(20_000)
        assertEquals("unplugged", 0f, busy(40))
        // Plugged in, the light on the health bar used to keep 8 frames in 10 busy for ever.
        phone = phone.copy(charging = true, ramUsed = phone.ramUsed + 900_000_000L); busy(1)
        assertEquals("charging", 0f, busy(40))
    }

    @Test fun aTouchBringsItBackAndItSettlesAgain() {
        phone = phone.copy(charging = true)
        home()
        compose.mainClock.advanceTimeBy(20_000)
        compose.onRoot().performTouchInput { down(center); up() }
        assertTrue("the charging light and the city should run again", busy(3) > 0.5f)
        compose.mainClock.advanceTimeBy(20_000)
        assertEquals(0f, busy(20))
    }

    /** With motion off or a wallpaper behind, there is no city clock to follow, but home rests all the same. */
    @Test fun itRestsWithoutAMovingCityToo() {
        phone = phone.copy(charging = true)
        home(style = HomeStyle(backdrop = Backdrop.Wallpaper))
        compose.mainClock.advanceTimeBy(20_000)
        assertEquals(0f, busy(40))
    }

    /** At rest, and out of sight the moment another window is in front. */
    @Test fun nothingTicksOnceHomeIsPaused() {
        var now: LocalDateTime? = null
        var seen = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { CompositionLocalProvider(LocalLifecycleOwner provides owner) { now = rememberNow(); seen++ } }
        compose.mainClock.advanceTimeBy(5_000)
        compose.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        compose.mainClock.advanceTimeBy(1_000)
        val before = seen
        Thread.sleep(1_100) // the ticker reads the real clock
        compose.mainClock.advanceTimeBy(10_000)
        assertEquals(before, seen)
        assertTrue(now != null)
    }

    /** 120 Hz is asked for while a finger is down and just after, then handed back. */
    @Test fun theScreenIsOnlyHeldFastWhileTouched() {
        fun mode(id: Int, hz: Float) = ReflectionHelpers.callConstructor(Display.Mode::class.java, ClassParameter.from(Int::class.java, id),
            ClassParameter.from(Int::class.java, 1080), ClassParameter.from(Int::class.java, 2400), ClassParameter.from(Float::class.java, hz))
        ShadowDisplayManager.setSupportedModes(0, mode(1, 120f), mode(2, 60f))
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        fun fast() = a.window.attributes.let { it.preferredRefreshRate == 120f && it.preferredDisplayModeId == 1 }
        fun touch(action: Int) = a.dispatchTouchEvent(MotionEvent.obtain(0, 0, action, 5f, 5f, 0))
        fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        assertTrue("coming home is a transition", fast())
        pass(3_000); assertFalse("idle", fast())
        touch(MotionEvent.ACTION_DOWN); pass(6_000); assertTrue("finger still down", fast())
        touch(MotionEvent.ACTION_CANCEL); pass(1_000); assertTrue("fling still running", fast())
        pass(2_000); assertFalse("idle again", fast())
    }
}

/** The same for the whole app, as Android runs it: the real activity, plugged in, untouched. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
class IdleAppTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun theRealHomeScreenRestsWhileCharging() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("launcher", 0).edit().putBoolean("perm_intro_shown", true).commit()
        @Suppress("DEPRECATION")
        app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_LEVEL, 60).putExtra(BatteryManager.EXTRA_SCALE, 100)
            .putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_CHARGING))
        compose.mainClock.autoAdvance = false
        ActivityScenario.launch(MainActivity::class.java).use {
            val first = busyShare(compose.mainClock, 5)
            assertTrue("the charging light should run at first: $first", first > 0.5f)
            compose.mainClock.advanceTimeBy(20_000)
            // The memory reading may still change now and then, a frame at a time.
            val rest = busyShare(compose.mainClock, 30)
            assertTrue("still drawing in $rest of frames", rest < 0.01f)
        }
    }
}

/**
 * The share of frames in the next [s] seconds that had something new to draw. The time of day is
 * left out: its ticker reads the real clock, which hardly moves while the test's own clock races ahead.
 */
private fun busyShare(clock: MainTestClock, s: Int): Float {
    var changed = false
    val watch = Snapshot.registerApplyObserver { w, _ -> if (w.any { "value=20" !in it.toString() }) changed = true }
    var n = 0
    val frames = s * 1000 / 16
    try { repeat(frames) { changed = false; clock.advanceTimeByFrame(); Snapshot.sendApplyNotifications(); if (changed) n++ } } finally { watch.dispose() }
    return n.toFloat() / frames
}
