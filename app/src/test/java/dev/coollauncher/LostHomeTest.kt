package dev.coollauncher

import android.app.Application
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.coollauncher.system.SystemActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** After a crash Android may drop the launcher as home while still saying it holds the home role. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
class LostHomeTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val stock = ComponentName("com.stock.home", "com.stock.home.Main")
    private val filter = IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME); addCategory(Intent.CATEGORY_DEFAULT) }
    private val ask = "Set as home"

    @Before fun roleHeld() {
        // AndroidX keeps one of these per process, so it would hand the launcher the previous test's app and settings.
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.single { it.type == factory }.apply { isAccessible = true }.set(null, null)
        app.getSharedPreferences("launcher", 0).edit().putBoolean("perm_intro_shown", true).commit()
        shadowOf(app.getSystemService(RoleManager::class.java)).addHeldRole(RoleManager.ROLE_HOME)
    }

    private fun homeOpens(other: Boolean) = shadowOf(app.packageManager).run {
        if (other) { addActivityIfNotPresent(stock); addIntentFilterForActivity(stock, IntentFilter(filter).apply { priority = 1 }) }
        else { clearIntentFilterForActivity(stock); removeActivity(stock) }
    }

    /** Starts the launcher, waits, and runs [then]. */
    private fun start(then: (ActivityScenario<MainActivity>) -> Unit = {}) = ActivityScenario.launch(MainActivity::class.java).use { s ->
        pass(); then(s)
    }
    private fun pass() { shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle() }
    /** The question is a window of its own, which a busy machine can open a little late. One that never comes still fails. */
    private fun asks(): Boolean { repeat(20) { if (asking()) return true; Thread.sleep(50); pass() }; return asking() }
    private fun asking() = compose.onAllNodesWithText(ask).fetchSemanticsNodes().isNotEmpty()

    @Test fun asksOnceItIsLostAndNotAgainAfterNotNow() {
        start { assertFalse("it is home", asking()) }
        homeOpens(other = true)
        assertFalse(SystemActions.isDefaultHome(app))
        start {
            assertTrue("the home key opens something else", asks())
            compose.onNodeWithText("Not now").performClick(); compose.waitForIdle()
            assertFalse(asking())
        }
        start { assertFalse("already said not now", asking()) }
        homeOpens(other = false)
        start { assertFalse(asking()) }
        homeOpens(other = true)
        start { assertTrue("lost a second time", asks()) }
    }

    @Test fun theButtonOpensTheChooserAndTheQuestionLeavesOnceItWorked() {
        homeOpens(other = true)
        start { s ->
            assertTrue(asks())
            compose.onNodeWithText(ask).performClick(); compose.waitForIdle()
            assertFalse("the question stayed", asking())
            // Asking for a role we already hold does nothing, so it has to be the home key's own intent.
            val sent = shadowOf(app).nextStartedActivity ?: s.let { var i: Intent? = null; it.onActivity { a -> i = shadowOf(a).nextStartedActivity }; i }
            assertEquals(setOf(Intent.CATEGORY_HOME), sent?.categories)
        }
        start { s ->
            assertTrue("tapping it isn't a no", asks())
            homeOpens(other = false)
            s.moveToState(Lifecycle.State.STARTED); s.moveToState(Lifecycle.State.RESUMED); compose.waitForIdle()
            assertFalse("it is home again", asking())
        }
    }
}
