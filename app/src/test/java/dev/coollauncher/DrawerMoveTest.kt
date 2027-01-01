package dev.coollauncher

import android.graphics.RenderNode
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import dev.coollauncher.data.Accent
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.ui.neon.neonTear
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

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
