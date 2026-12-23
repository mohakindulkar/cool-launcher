package dev.coollauncher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Starts the real launcher and uses it the way a thumb does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h873dp-night-xxhdpi")
class LauncherSmokeTest {
    /** Before the activity: past the first-run permissions page, with the clock stopped. */
    private val prefs = object : ExternalResource() {
        override fun before() {
            val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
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
        compose.onRoot().captureRoboImage("../screenshots/real_launcher.png")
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

    @Test fun halfASideSwipeSpringsBack() {
        drag(0.35f, 0.5f, 0.5f, 0.5f, 400)
        assert(!drawerIsOpen())
        assert(org.robolectric.Shadows.shadowOf(compose.activity).nextStartedActivity == null) { "A short side swipe opened an app" }
    }
}
