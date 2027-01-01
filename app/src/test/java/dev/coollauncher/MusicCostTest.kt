package dev.coollauncher

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.media.audiofx.Visualizer
import android.view.View
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlaying
import dev.coollauncher.ui.music.BarVisualizer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowVisualizer
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xxhdpi")
class MusicCostTest {
    @get:Rule val compose = createComposeRule()

    /** Counts what one redraw of the whole scene issues. */
    private class Counter(b: Bitmap) : Canvas(b) {
        var ops = 0
        override fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Paint) { ops++; super.drawRect(l, t, r, b, p) }
        override fun drawLine(a: Float, b: Float, c: Float, d: Float, p: Paint) { ops++; super.drawLine(a, b, c, d, p) }
        override fun drawPath(path: Path, p: Paint) { ops++; super.drawPath(path, p) }
        override fun drawBitmap(b: Bitmap, s: Rect?, d: Rect, p: Paint?) { ops++; super.drawBitmap(b, s, d, p) }
        override fun drawArc(o: RectF, a: Float, s: Float, c: Boolean, p: Paint) { ops++; super.drawArc(o, a, s, c, p) }
    }

    /** The bars are all that is issued again 24 times a second, so they have to stay cheap: one copy each, plus peaks. */
    @Test fun theBarsAreCheapToDraw() {
        lateinit var view: View
        compose.mainClock.autoAdvance = false
        compose.setContent { view = LocalView.current; BarVisualizer(AudioBars(28), true, Color.Cyan, Color.Green, Modifier.size(288.dp, 54.dp), segments = 9, peak = Color.Red) }
        compose.mainClock.advanceTimeBy(3_000)
        val c = Counter(Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)); compose.runOnUiThread { view.draw(c) }
        assertTrue("${c.ops} draws", c.ops in 28..56)
    }
}

/** Robolectric's stand-in knows no capture sizes, and the real one always does. */
@Implements(Visualizer::class)
class SizedVisualizer : ShadowVisualizer() {
    companion object { @JvmStatic @Implementation fun getCaptureSizeRange() = intArrayOf(128, 1024) }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-night-xxhdpi", shadows = [SizedVisualizer::class])
class VisualizerTest {
    @get:Rule val compose = createEmptyComposeRule()

    /** Music keeps playing, but nothing listens to it once home is left or the screen goes off. */
    @Test fun listeningEndsWithHomeEvenIfTheMusicPlaysOn() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        app.getSharedPreferences("launcher", 0).edit().putBoolean("perm_intro_shown", true).commit()
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            lateinit var vm: LauncherViewModel
            s.onActivity { vm = ViewModelProvider(it)[LauncherViewModel::class.java] }
            val playing = ReflectionHelpers.getField<MutableStateFlow<NowPlaying?>>(vm.media, "_state")
            fun on(): Boolean { playing.value = Fixtures.playing; compose.waitForIdle(); return ReflectionHelpers.getField<Any?>(vm.bars, "visualizer") != null }
            assertTrue("home in front", on())
            s.moveToState(Lifecycle.State.STARTED); assertFalse("another window in front, or the screen off", on())
            s.moveToState(Lifecycle.State.RESUMED); assertTrue("back home", on())
            s.moveToState(Lifecycle.State.CREATED); assertFalse("another app", on())
        }
    }
}
