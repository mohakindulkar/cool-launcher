package dev.coollauncher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import dev.coollauncher.edge.EdgeBarService
import dev.coollauncher.edge.GameMode
import dev.coollauncher.system.HighRefresh
import dev.coollauncher.system.QuietNight
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    private var rest: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Home stays put on Back. Whatever is open on it adds its own handler later, and those go first.
        onBackPressedDispatcher.addCallback(this) {}
        setContent { LauncherApp(vm) }
        // Game mode: if a game starts while the launcher is in the background, close its screen
        // so its UI, images and timers don't compete with the game. Home rebuilds it, and game mode is
        // still on at that moment: only a game that starts later counts.
        lifecycleScope.launch {
            GameMode.active.drop(1).collect { on -> if (on && !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) finish() }
        }
    }

    override fun onStart() {
        super.onStart()
        rest?.cancel()
    }

    override fun onResume() {
        super.onResume()
        goFast()
        EdgeBarService.homeInFront = true
        QuietNight.endIfMorning(this)
        vm.onResume()
    }

    override fun onPause() {
        super.onPause()
        // Lets the edge bar tell "I'm on the home screen" from "I'm in an app".
        EdgeBarService.homeInFront = false
    }

    /** A quick trip to another app keeps everything ready; a longer one gives the memory back. */
    override fun onStop() {
        super.onStop()
        rest = lifecycleScope.launch { delay(REST_AFTER_MS); vm.rest() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) vm.rest()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        goFast()
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHomePressed()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> goFast(held = true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> goFast()
        }
        return super.dispatchTouchEvent(ev)
    }

    private val easeOff = Runnable { HighRefresh.set(this, fast = false) }

    /** 120 Hz while a finger is down, and long enough after for flings and transitions to finish. */
    private fun goFast(held: Boolean = false) {
        val decor = window.decorView
        decor.removeCallbacks(easeOff)
        HighRefresh.set(this, fast = true)
        if (!held) decor.postDelayed(easeOff, FAST_MS)
    }

    private companion object { const val REST_AFTER_MS = 30_000L; const val FAST_MS = 2_500L }
}
