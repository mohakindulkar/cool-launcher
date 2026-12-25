package dev.coollauncher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.LauncherApps
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.coollauncher.data.AppGroups
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.SwipeSlot
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

/** Starts the real launcher and uses it the way a thumb does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h873dp-night-xxhdpi")
class LauncherSmokeTest {
    /** Before the activity: past the first-run permissions page, with the clock stopped. */
    private val prefs = object : ExternalResource() {
        override fun before() {
            val ctx = ApplicationProvider.getApplicationContext<Context>()
            ctx.getSharedPreferences("launcher", 0).edit().putBoolean("perm_intro_shown", true).commit()
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(prefs).around(compose)

    @Before fun settle() { compose.mainClock.autoAdvance = false; step(1500) }
    private fun step(ms: Long) = compose.mainClock.advanceTimeBy(ms)

    /**
     * Lets time pass until [ok], for at most three seconds. A busy machine can deliver a state
     * change a step late, which is fine; a tap that is really lost still fails.
     */
    private fun until(message: String, ok: () -> Boolean) {
        repeat(30) { if (ok()) return; compose.waitForIdle(); step(100) }
        assert(ok()) { message }
    }
    private fun sees(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun drag(fromX: Float, fromY: Float, toX: Float, toY: Float, ms: Long = 160) {
        compose.onRoot().performTouchInput { swipe(Offset(width * fromX, height * fromY), Offset(width * toX, height * toY), ms) }
        step(1500)
    }
    private fun drawerIsOpen() = compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()

    @Test fun swipeUpAnywhereOpensTheDrawerAndDownClosesIt() {
        assert(!drawerIsOpen())
        for ((x, y) in listOf(0.5f to 0.9f, 0.3f to 0.45f, 0.7f to 0.3f)) { // music strip, clock, over the city
            drag(x, y, x, y - 0.22f)
            until("Swipe up from $x,$y did not open the drawer") { drawerIsOpen() }
            drag(0.5f, 0.3f, 0.5f, 0.7f)
            until("The drawer stayed open after pulling down (from $x,$y)") { !drawerIsOpen() }
        }
    }

    @Test fun drawerMenuReachesSettingsAndEveryTabOpens() {
        drag(0.5f, 0.8f, 0.5f, 0.4f)
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        step(1200)
        until("Back did not close the drawer") { !drawerIsOpen() }
        // Hold empty sky for settings.
        compose.onRoot().performTouchInput { down(Offset(width * 0.9f, height * 0.22f)) }
        step(900)
        compose.onRoot().performTouchInput { up() }
        step(900)
        until("Holding empty space did not open settings") { sees("Ripperdoc") }
        for ((tab, proof) in listOf("Apps" to "Inventory (app drawer)", "Edge bar" to "Handle", "Screen" to "Combat mode (games)", "System" to "Patches (updates)", "Look" to "Backdrop")) {
            compose.onNodeWithText(tab).performClick()
            step(500)
            until("$tab did not show $proof") { sees(proof) }
        }
        // Switching the clock takes effect on home at once.
        compose.onNodeWithText("Tower").performClick()
        step(300)
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        step(900)
        until("Back did not close settings") { !sees("Ripperdoc") }
        // The new skyline is painted on another thread; give it real time to land.
        repeat(20) { Thread.sleep(40); compose.waitForIdle(); step(60) }
        compose.onRoot().captureRoboImage("$SHOTS/real_launcher.png")
    }

    /** With no Shizuku here, a recognised double tap says so instead of turning the screen off. */
    @Test fun doubleTapOnEmptySpaceIsHeard() {
        step(3900) // straddle the four-second memory refresh, which used to lose the first tap
        repeat(2) {
            compose.onRoot().performTouchInput { down(Offset(width * 0.9f, height * 0.6f)); advanceEventTime(40); up(); advanceEventTime(90) }
            step(120)
        }
        step(200)
        val toast = org.robolectric.shadows.ShadowToast.getTextOfLatestToast()
        assert(toast?.contains("Shizuku") == true) { "Double tap wasn't heard (toast: $toast)" }
    }

    /** The key itself, as the phone sends it: the activity once swallowed it before anything could close. */
    @Test fun theBackKeyClosesTheDrawerAndNeverLeavesHome() {
        fun back() {
            compose.runOnUiThread { for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) compose.activity.dispatchKeyEvent(KeyEvent(a, KeyEvent.KEYCODE_BACK)) }
            step(1200)
        }
        drag(0.5f, 0.8f, 0.5f, 0.4f)
        until("The drawer did not open") { drawerIsOpen() }
        back()
        until("The back key did not close the drawer") { !drawerIsOpen() }
        back()
        assert(!compose.activity.isFinishing) { "Back closed the launcher" }
    }

    /** The finger wavers around the point that counts: that used to buzz every time it crossed. */
    /** With a group open, Back and a pull down belong to the group; only then to the drawer. */
    @Test fun backClosesAnOpenGroupBeforeTheDrawer() {
        val vm = ViewModelProvider(compose.activity)[LauncherViewModel::class.java]
        @Suppress("UNCHECKED_CAST")
        val apps = LauncherViewModel::class.java.getDeclaredField("_apps").apply { isAccessible = true }.get(vm) as MutableStateFlow<List<AppInfo>>
        compose.runOnUiThread { apps.value = listOf("Mail", "Docs", "Notes", "Drive", "Sheets", "Zoom").map { Fixtures.app(it, AppGroups.WORK) } }
        fun back() = compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        drag(0.5f, 0.8f, 0.5f, 0.4f)
        until("The drawer did not open on cards") { drawerIsOpen() && sees(AppGroups.WORK) }
        assertEquals("a card has no names", false, sees("Zoom"))
        compose.onNodeWithText(AppGroups.WORK).performClick()
        until("The group did not open") { sees("Zoom") }
        step(500)
        drag(0.5f, 0.1f, 0.5f, 0.7f)
        assertEquals("pulling down closed the drawer under an open group", true, drawerIsOpen())
        back()
        until("Back did not close the group") { !sees("Zoom") }
        assertEquals("Back closed the drawer too", true, drawerIsOpen())
        back()
        until("The second Back did not close the drawer") { !drawerIsOpen() }
    }

    @Test fun aSideSwipeTicksOnceAtMost() {
        val view = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        fun buzzed(): Boolean = (shadowOf(view).lastHapticFeedbackPerformed() != -1).also { ReflectionHelpers.setField(shadowOf(view), "hapticFeedbackPerformed", -1) }
        fun waver(): List<Boolean> {
            fun to(x: Float) { compose.onRoot().performTouchInput { moveTo(Offset(width * x, height * 0.3f)) }; step(50) }
            compose.onRoot().performTouchInput { down(Offset(width * 0.2f, height * 0.3f)) }
            buzzed()
            for (x in listOf(0.25f, 0.35f, 0.45f)) to(x)
            val felt = mutableListOf(buzzed())
            for (x in listOf(0.7f, 0.4f, 0.7f, 0.4f)) { to(x); felt += buzzed() }
            for (x in listOf(0.3f, 0.21f)) to(x)
            compose.onRoot().performTouchInput { up() }
            step(1500)
            return felt
        }
        assertEquals(listOf(false, true, false, false, false), waver())
        compose.activity.getSharedPreferences("launcher", 0).edit().putBoolean("vibration", false).commit()
        assertEquals(List(5) { false }, waver())
    }

    @Test fun halfASideSwipeSpringsBack() {
        drag(0.35f, 0.5f, 0.5f, 0.5f, 400)
        assert(!drawerIsOpen())
        assert(org.robolectric.Shadows.shadowOf(compose.activity).nextStartedActivity == null) { "A short side swipe opened an app" }
    }

    /** Six apps, six swipes: each band of each side opens its own, and an empty band uses the top one. */
    @Test fun eachBandOpensItsOwnApp() {
        val slots = SwipeSlot.entries
        val vm = ViewModelProvider(compose.activity)[LauncherViewModel::class.java]
        @Suppress("UNCHECKED_CAST")
        val apps = LauncherViewModel::class.java.getDeclaredField("_apps").apply { isAccessible = true }.get(vm)
            as MutableStateFlow<List<AppInfo>>
        compose.runOnUiThread {
            apps.value = slots.map { Fixtures.app(it.name) }
            slots.forEach { vm.prefs.setSwipePackage(it, "pkg.${it.name}") }
        }
        until("The six choices did not load") { vm.swipeApps.value.size == 6 }
        compose.waitForIdle(); step(200) // home draws the change
        // Listen where the request leaves the app: the connection to Android's launcher service.
        var opened: String? = null
        val field = LauncherApps::class.java.getDeclaredField("mService").apply { isAccessible = true }
        val repo = LauncherViewModel::class.java.getDeclaredField("repo").apply { isAccessible = true }.get(vm)!!
        val service = repo.javaClass.getDeclaredField("launcherApps").apply { isAccessible = true }.get(repo)
        val real = field.get(service)
        field.set(service, Proxy.newProxyInstance(field.type.classLoader, arrayOf(field.type)) { _, m, args ->
            if (m.name.startsWith("startActivity")) { opened = args.filterIsInstance<ComponentName>().first().packageName; null }
            else if (args == null) m.invoke(real) else m.invoke(real, *args)
        })
        try {
        fun open(slot: SwipeSlot, y: Float): String? {
            opened = null
            if (slot.right) drag(0.2f, y, 0.85f, y) else drag(0.8f, y, 0.15f, y)
            until("Swiping at $y for $slot opened nothing") { opened != null }
            return opened
        }
        // Both edges of every band, so the split is really in thirds.
        for (slot in slots) for (y in listOf(0.03f, 0.30f)) {
            org.junit.Assert.assertEquals("pkg.${slot.name}", open(slot, slot.band / 3f + y))
        }
        compose.runOnUiThread { vm.prefs.setSwipePackage(SwipeSlot.LeftMiddle, null) }
        until("The slot did not clear") { vm.swipeApps.value.size == 5 }
        compose.waitForIdle(); step(200) // home draws the change
        org.junit.Assert.assertEquals("pkg.LeftTop", open(SwipeSlot.LeftMiddle, 0.5f))
        } finally { field.set(service, real) } // other tests share it
    }

    /** Backs up through Android's file screen, changes something, then puts it back the same way. */
    @Test fun aBackupGoesOutToAFileAndComesBack() {
        val activity = compose.activity
        // The launcher's own file: Robolectric can hand its view model the application of an earlier test.
        val sp = ReflectionHelpers.getField<SharedPreferences>(ViewModelProvider(activity)[LauncherViewModel::class.java].prefs, "sp")
        val fresh = { sp.edit().clear().putBoolean("perm_intro_shown", true).commit() }
        fresh()
        val file = File.createTempFile("backup", ".json")
        /** Answers the file screen the launcher just opened with [file]. */
        fun answer(action: String) {
            val asked = shadowOf(activity).nextStartedActivityForResult.intent
            assertEquals(action, asked.action)
            compose.runOnUiThread { shadowOf(activity).receiveResult(asked, Activity.RESULT_OK, Intent().setData(Uri.fromFile(file))) }
        }
        fun openSystem() {
            compose.onRoot().performTouchInput { down(Offset(width * 0.9f, height * 0.22f)) }
            step(900); compose.onRoot().performTouchInput { up() }; step(900)
            until("Settings did not open") { sees("Ripperdoc") }
            compose.onNodeWithText("System").performClick(); step(500)
            until("The System tab did not open") { sees("Back up") }
        }
        openSystem()
        sp.edit().putInt("accent", 1).putString("swipe_apps", "LeftTop=a.game").commit()
        while (shadowOf(activity).nextStartedActivityForResult != null) Unit
        compose.onNodeWithText("Back up").performSemanticsAction(SemanticsActions.OnClick)
        answer(Intent.ACTION_CREATE_DOCUMENT)
        until("Nothing was written") { Thread.sleep(20); file.length() > 0 }
        sp.edit().putInt("accent", 2).putString("swipe_apps", "").putBoolean("game_mode", false).commit()

        compose.onNodeWithText("Pick file").performSemanticsAction(SemanticsActions.OnClick)
        answer(Intent.ACTION_OPEN_DOCUMENT)
        until("It did not ask first") { Thread.sleep(20); sees("Restore this backup?") }
        assertEquals("changed before you said yes", 2, sp.getInt("accent", -1))
        step(400)
        compose.onAllNodes(isRoot()).onLast().captureRoboImage("$SHOTS/restore.png")
        compose.onAllNodesWithText("Restore").onLast().performClick()
        until("It was not put back") { Thread.sleep(20); sp.getInt("accent", -1) == 1 }
        assertEquals("LeftTop=a.game", sp.getString("swipe_apps", null))
        assertEquals("a setting that was still at its default stayed changed", false, "game_mode" in sp)
        fresh()
    }
}
