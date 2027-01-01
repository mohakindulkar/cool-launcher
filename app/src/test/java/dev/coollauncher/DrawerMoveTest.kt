package dev.coollauncher

import android.content.Context
import android.graphics.RenderNode
import android.view.View
import androidx.collection.IntObjectMap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import dev.coollauncher.data.Accent
import dev.coollauncher.data.AppInfo
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.ui.neon.neonTear
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
class DrawerMoveTest {
    @get:Rule val compose = createComposeRule()

    /** The tear cuts the drawer into 14 slices. Each used to draw the whole drawer again, on every frame of a swipe. */
    @Test fun aTornDrawerIsDrawnOnceNotOncePerSlice() {
        val torn = mutableFloatStateOf(0f)
        var draws = 0
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            NeonTheme(Accent.Acid, NeonMode.Nominal) {
                Box(Modifier.fillMaxSize().neonTear(LocalNeon.current) { torn.floatValue }) { Box(Modifier.fillMaxSize().drawBehind { draws++ }) }
            }
        }
        val node = RenderNode("phone").apply { setPosition(0, 0, 1080, 2400) }
        fun frame(amount: Float) {
            torn.floatValue = amount
            compose.waitForIdle()
            compose.runOnUiThread { view.draw(node.beginRecording()); node.endRecording() }
        }
        frame(0f)
        draws = 0
        for (i in 1..10) frame(i / 10f)
        assertTrue("$draws draws in 10 frames", draws <= 2)
    }
}

/** The drawer is built while home rests, so opening it is only movement. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h873dp-night-xxhdpi")
class DrawerAheadTest {
    private val prefs = object : ExternalResource() {
        override fun before() { ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("launcher", 0).edit().putBoolean("perm_intro_shown", true).commit() }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(prefs).around(compose)

    private val search get() = compose.onAllNodes(hasSetTextAction())
    private fun open() = search.fetchSemanticsNodes().isNotEmpty()
    private fun step(ms: Long) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
    private fun until(what: String, ok: () -> Boolean) { repeat(30) { if (ok()) return; Thread.sleep(20); step(100) }; assertTrue(what, ok()) }
    /** How many pieces the launcher's screen is made of. */
    private fun pieces() = (screen.javaClass.getMethod("getLayoutNodes").invoke(screen) as IntObjectMap<*>).size
    private lateinit var screen: View
    private fun back() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; until("Back did not close the drawer") { !open() } }
    private fun swipeUp() {
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.7f, height * 0.8f), Offset(width * 0.7f, height * 0.4f), 160) }
        until("The drawer did not open") { open() }
        step(1_500)
    }

    @Before fun home() {
        compose.mainClock.autoAdvance = false
        step(1_500)
        screen = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val vm = ViewModelProvider(compose.activity)[LauncherViewModel::class.java]
        until("still loading") { !vm.loading.value }
        val apps = listOf("Chat", "Music", "Games", "Work").flatMap { g -> (1..5).map { Fixtures.app("$g $it", g) } }
        compose.runOnUiThread { ReflectionHelpers.getField<MutableStateFlow<List<AppInfo>>>(vm, "_apps").value = apps }
        step(3_000)
    }

    @Test fun aSwipeBuildsNothing() {
        repeat(3) {
            assertFalse("the waiting drawer can be found by a screen reader", open())
            val before = pieces()
            compose.onRoot().performTouchInput { down(Offset(width * 0.7f, height * 0.8f)) }
            repeat(6) { compose.onRoot().performTouchInput { moveBy(Offset(0f, -height * 0.05f)) }; compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
            assertTrue("the drawer isn't moving", open())
            assertTrue("${pieces() - before} pieces were built mid-swipe", pieces() - before < 10)
            compose.onRoot().performTouchInput { up() }
            step(1_500)
            back(); step(1_500)
        }
    }

    @Test fun itStillOpensAsNewAfterASearch() {
        swipeUp()
        search.onFirst().performTextInput("zzz")
        step(500)
        compose.runOnUiThread { ViewModelProvider(compose.activity)[LauncherViewModel::class.java].onHomePressed() }
        until("Home did not close the drawer") { !open() }
        step(2_000)
        swipeUp()
        assertTrue("the last search was still there", compose.onAllNodesWithText("zzz").fetchSemanticsNodes().isEmpty())
    }

    @Test fun itWaitsOnlyWhileHomeIsInFront() {
        val built = pieces()
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED); step(200)
        val away = pieces()
        assertTrue("the drawer stayed behind another app: $built, $away", away < built / 2)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); step(100)
        assertTrue("built in the middle of a homecoming", pieces() < built / 2)
        step(1_500)
        assertTrue("not built again", pieces() > built / 2)
    }
}
