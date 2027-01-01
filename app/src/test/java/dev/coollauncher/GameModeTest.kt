package dev.coollauncher

import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.usage.UsageEvents.Event
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.hardware.display.DisplayManager
import android.os.Looper
import android.os.Process
import android.view.Display
import android.view.MotionEvent
import android.view.Surface
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.coollauncher.edge.EdgeBarService
import dev.coollauncher.edge.EdgeSwitch
import dev.coollauncher.edge.GameMode
import dev.coollauncher.edge.HandleView
import dev.coollauncher.system.QuietNight
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.ExecutorService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** Which apps switch game mode on, through the real edge bar service. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-port-420dpi")
class GameModeTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = ctx.getSharedPreferences("launcher", 0)
    private lateinit var service: ServiceController<EdgeBarService>

    @Before fun setUp() {
        shadowOf(ctx.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName, AppOpsManager.MODE_ALLOWED)
        install("tagged.game", ApplicationInfo.CATEGORY_GAME)
        install("untagged.game", ApplicationInfo.CATEGORY_UNDEFINED)
        prefs.edit().clear().commit()
        EdgeBarService.homeInFront = true
        service = Robolectric.buildService(EdgeBarService::class.java).create()
    }

    @After fun tearDown() { service.destroy(); GameMode.set(false, null); EdgeBarService.homeInFront = false; prefs.edit().clear().commit() }

    private fun install(pkg: String, category: Int) = shadowOf(ctx.packageManager).installPackage(PackageInfo().apply {
        packageName = pkg
        applicationInfo = ApplicationInfo().apply { packageName = pkg; this.category = category }
    })

    private fun pick(key: String, pkg: String) = prefs.edit().putStringSet(key, setOf(pkg)).commit()

    /** Lets the service's timers run for [s] seconds, and its worker thread finish what each one asked for. */
    private fun pass(s: Int) = repeat(s * 4) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250))
        ReflectionHelpers.getField<ExecutorService>(service.get(), "io").submit {}.get()
        Thread.sleep(4)
    }

    private fun front(pkg: String) {
        shadowOf(ctx.getSystemService(UsageStatsManager::class.java)).addEvent(pkg, System.currentTimeMillis(), Event.ACTIVITY_RESUMED)
    }

    private fun open(pkg: String) { EdgeBarService.homeInFront = false; front(pkg) }
    private fun home() { EdgeBarService.homeInFront = true; pass(1) }

    @Test fun rules() {
        fun on(pkg: String, on: Set<String> = emptySet(), off: Set<String> = emptySet()) = GameMode.triggers(ctx, pkg, on, off)
        assertTrue(on("tagged.game"))
        assertFalse(on("untagged.game"))
        assertTrue(on("untagged.game", on = setOf("untagged.game")))
        assertFalse(on("tagged.game", off = setOf("tagged.game")))
    }

    @Test fun aPickedAppTurnsItOnUprightAndHomeTurnsItOff() {
        pick(GameMode.ON, "untagged.game")
        open("untagged.game"); pass(2)
        assertTrue("a picked app did not start game mode", GameMode.active.value)
        assertEquals("untagged.game", GameMode.game)
        pass(30)
        assertTrue("it switched itself off mid-game", GameMode.active.value)
        home()
        assertFalse("still on at home", GameMode.active.value)
    }

    @Test fun aMessageMidGameTurnsItOffAndGoingBackTurnsItOn() {
        pick(GameMode.ON, "untagged.game")
        open("untagged.game"); pass(2)
        front("chat.app"); pass(5)
        assertFalse("still on in another app", GameMode.active.value)
        pass(20)
        front("untagged.game"); pass(5)
        assertTrue("did not come back with the game", GameMode.active.value)
    }

    @Test fun aGameAndroidKnowsWorksUprightUnlessSwitchedOff() {
        open("tagged.game"); pass(2)
        assertTrue(GameMode.active.value)
        home()
        pick(GameMode.OFF, "tagged.game")
        open("tagged.game"); pass(5)
        assertFalse(GameMode.active.value)
        home()
        open("untagged.game"); pass(5)
        assertFalse("an ordinary app started game mode", GameMode.active.value)
    }

    /** What Android sees drawn over other apps: nothing at all once the switch is off. */
    @Test fun theSwitchTakesEveryEdgeWindowAway() {
        fun windows(): List<WindowManager.LayoutParams> = org.robolectric.util.ReflectionHelpers.getField(
            Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null), "mParams")
        val before = windows().size
        assertTrue("no edge windows to begin with", before >= 3)
        // The strips sit over every app, so they mustn't pin the refresh rate.
        assertTrue(windows().filter { it.width > 0 }.all { it.preferredDisplayModeId == 0 })
        EdgeSwitch.set(ctx, false); pass(1)
        assertEquals(before - 3, windows().size)
        open("tagged.game"); pass(2); home()
        assertEquals("a game brought the bar back", before - 3, windows().size)
        EdgeSwitch.set(ctx, true); pass(1)
        assertEquals(before, windows().size)
    }

    @Test fun aBackSwipeTicksOnceAndTheSwitcherNever() {
        val strip = HandleView(service.get(), fromLeft = true)
        fun at(action: Int, x: Float, y: Float) = strip.onTouchEvent(MotionEvent.obtain(0, 10, action, x, y, 0))
        fun buzzed(): Boolean = (shadowOf(strip).lastHapticFeedbackPerformed() != -1).also { ReflectionHelpers.setField(shadowOf(strip), "hapticFeedbackPerformed", -1) }
        val dp = ctx.resources.displayMetrics.density
        buzzed()
        at(MotionEvent.ACTION_DOWN, 0f, 500f)
        val ui = service.get().ui
        val lit = mutableListOf<Boolean>()
        val felt = listOf(20, 60, 30, 60, 30).map { at(MotionEvent.ACTION_MOVE, it * dp, 500f); lit += ui.backArmed; buzzed() }
        at(MotionEvent.ACTION_CANCEL, 0f, 500f)
        assertEquals(listOf(false, true, false, false, false), felt)
        assertEquals("the plate must light exactly while letting go means Back", listOf(false, true, false, true, false), lit)
        assertFalse(ui.backHeld || ui.backFired)
        // It fires at 45 dp and not at 43, and the picture ends the same way.
        for ((dpIn, fires) in listOf(43 to false, 45 to true)) {
            at(MotionEvent.ACTION_DOWN, 0f, 500f); at(MotionEvent.ACTION_MOVE, dpIn * dp, 540f)
            assertTrue(ui.backHeld && ui.backArmed == fires && ui.backY == 540f)
            at(MotionEvent.ACTION_UP, dpIn * dp, 540f)
            assertEquals(fires, ui.backFired); assertFalse(ui.backHeld)
        }
        buzzed()
        at(MotionEvent.ACTION_DOWN, 0f, 900f)
        for (y in 1..8) at(MotionEvent.ACTION_MOVE, 0f, 900f - y * 46 * dp)
        assertFalse(buzzed())
        at(MotionEvent.ACTION_CANCEL, 0f, 500f)
    }

    @Test fun quietNightEndsInTheMorningOnly() {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        val night = LocalDateTime.of(2026, 12, 24, 1, 30)
        fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val q = QuietNight
        assertTrue(q.start(ctx, night))
        q.endIfMorning(ctx, ms(night.plusHours(2)))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, nm.currentInterruptionFilter)
        q.endIfMorning(ctx, ms(night.plusHours(6)))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, nm.currentInterruptionFilter)
        // Already quiet by hand: it stays that way.
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        q.start(ctx, night); q.endIfMorning(ctx, ms(night.plusHours(6)))
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, nm.currentInterruptionFilter)
    }

    /** Three taps on the landmark keep it on past morning; three more end it. */
    @Test fun theTowerTurnsQuietOnAndOff() {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val q = QuietNight
        shadowOf(nm).setNotificationPolicyAccessGranted(false)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        assertTrue("turned on without permission", !q.on(ctx) && !q.isOn(ctx))
        shadowOf(nm).setNotificationPolicyAccessGranted(true)
        assertTrue(q.on(ctx) && q.isOn(ctx))
        q.endIfMorning(ctx, System.currentTimeMillis() + 48 * 3_600_000L)
        assertTrue("ended by itself", q.isOn(ctx))
        q.off(ctx)
        assertTrue(!q.isOn(ctx))
    }

    @Test fun sidewaysFollowsTheRules() {
        for ((pkg, key, want) in listOf(Triple("tagged.game", null, true), Triple("tagged.game", GameMode.OFF, false), Triple("untagged.game", null, false), Triple("untagged.game", GameMode.ON, true))) {
            prefs.edit().clear().commit()
            key?.let { pick(it, pkg) }
            shadowOf(ctx.packageManager).addLaunchable(pkg)
            open(pkg)
            RuntimeEnvironment.setQualifiers("+land")
            service.get().onConfigurationChanged(service.get().resources.configuration)
            pass(4)
            assertEquals("$pkg, $key", want, GameMode.active.value)
            RuntimeEnvironment.setQualifiers("+port")
            service.get().onConfigurationChanged(service.get().resources.configuration)
            home()
            assertFalse("$pkg, $key stayed on", GameMode.active.value)
        }
    }

    private fun sideways(on: Boolean) = shadowOf(ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)).setRotation(if (on) Surface.ROTATION_90 else Surface.ROTATION_0)
    /** How often the service's own timers wake it in [s] seconds. */
    private fun wakes(s: Int): Int {
        val main = shadowOf(Looper.getMainLooper())
        var n = 0
        repeat(s * 4) {
            val due = main.nextScheduledTaskTime
            if (!due.isZero && due <= Duration.ofMillis(android.os.SystemClock.uptimeMillis() + 250)) n++
            main.idleFor(Duration.ofMillis(250))
            ReflectionHelpers.getField<ExecutorService>(service.get(), "io").submit {}.get()
            Thread.sleep(4)
        }
        return n
    }

    @Test fun aSidewaysGameIsNeverWokenFor() {
        open("tagged.game"); pass(2)
        RuntimeEnvironment.setQualifiers("+land")
        service.get().onConfigurationChanged(service.get().resources.configuration)
        pass(8)
        val n = wakes(60)
        assertTrue(GameMode.active.value)
        assertEquals("timers still run behind a sideways game", 0, n)
        RuntimeEnvironment.setQualifiers("+port")
    }

    /** A phone that turns its screen without telling the service: nobody is asked what's in front until it's upright again. */
    @Test fun aTurnedScreenIsEnoughToStopAsking() {
        open("tagged.game"); pass(2)
        sideways(true); pass(5)
        front("chat.app"); pass(10)
        assertTrue("it still asked behind a sideways game", GameMode.active.value)
        sideways(false); pass(5)
        assertFalse("it never noticed the game had gone", GameMode.active.value)
    }

    private fun org.robolectric.shadows.ShadowPackageManager.addLaunchable(pkg: String) {
        val c = ComponentName(pkg, "$pkg.Main")
        addActivityIfNotPresent(c)
        addIntentFilterForActivity(c, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER); addCategory(Intent.CATEGORY_INFO) })
    }
}
