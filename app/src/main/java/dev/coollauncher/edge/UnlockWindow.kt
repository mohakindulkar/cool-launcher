package dev.coollauncher.edge

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import dev.coollauncher.data.Accent
import dev.coollauncher.data.UnlockFx
import dev.coollauncher.system.HighRefresh
import dev.coollauncher.system.neonModeFor
import dev.coollauncher.system.phoneStateNow
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.ui.neon.UnlockFxKind
import dev.coollauncher.ui.neon.UnlockFxOverlay
import java.time.LocalTime

/**
 * The unlock animation: Braindance boot or Cyberpsychosis spike, picked at random, once per
 * unlock, over whatever is on screen. The window never takes touches, so you can start using the
 * phone straight away, and it removes itself when the animation ends.
 *
 * [blocked] says when it mustn't play at all: in landscape, or during a game.
 */
internal class UnlockWindow(
    private val context: Context,
    private val wm: WindowManager,
    private val owner: OverlayOwner,
    private val main: Handler,
    private val prefs: SharedPreferences,
    private val locked: () -> Boolean,
    private val blocked: () -> Boolean,
) {
    private var view: ComposeView? = null
    /** Set once the armed animation should start moving. */
    private var running = mutableStateOf(false)
    private var lastAt = 0L
    private var offDuringCall = false

    /** Set up behind the lock screen, not moving yet. */
    val waiting get() = view != null && !running.value

    private val level get() = UnlockFx.entries.getOrElse(prefs.getInt("unlock_fx", UnlockFx.Full.ordinal)) { UnlockFx.Full }

    fun remove() {
        val v = view ?: return
        view = null
        v.disposeComposition()
        runCatching { wm.removeView(v) }
    }

    /**
     * Gets the next one ready while the screen is off: the window is added and composed, holding
     * its first frame. The lock screen sits above app overlays, so nothing shows until it goes
     * away, and then the animation is already covering the home screen instead of popping in a
     * second later.
     */
    fun arm() {
        offDuringCall = inCall()
        if (level != UnlockFx.Off && !offDuringCall && !blocked()) show(moving = false)
    }

    fun play(preview: Boolean = false) {
        // Already armed behind the lock screen: just start it.
        if (waiting) return start()
        if (!preview) {
            // The screen went off during a call (phone at your ear): coming back isn't an unlock.
            if (offDuringCall) { offDuringCall = false; return }
            if (level == UnlockFx.Off || blocked()) return
            if (SystemClock.elapsedRealtime() - lastAt < 4000) return
        }
        if (view == null) show(moving = true)
    }

    /** The screen came on with an animation waiting: make sure it can never sit there frozen. */
    fun checkSoon() {
        main.removeCallbacks(stuckCheck)
        main.postDelayed(stuckCheck, 1200)
    }

    /** Screen on, nothing locked, animation still waiting: a call or an odd wake-up. Drop it. */
    private val stuckCheck = Runnable {
        if (waiting && context.getSystemService(PowerManager::class.java)?.isInteractive == true && !locked()) {
            EdgeLog.add(context, "Unlock animation dropped (screen on without a lock)")
            remove()
        }
    }

    private fun show(moving: Boolean) {
        val intensity = if (level == UnlockFx.Subtle) 0.55f else 1f
        val kind = UnlockFxKind.entries.random()
        val accent = Accent.entries.getOrElse(prefs.getInt("accent", Accent.Auto.ordinal)) { Accent.Auto }
        val mode = runCatching { neonModeFor(phoneStateNow(context), LocalTime.now().hour) }.getOrNull()
        val moves = mutableStateOf(false)
        val v = overlayView(context, owner) {
            if (mode != null) NeonTheme(accent, mode) { UnlockFxOverlay(kind, intensity, moves.value) { main.post(::remove) } }
            else NeonTheme(accent) { UnlockFxOverlay(kind, intensity, moves.value) { main.post(::remove) } }
        }
        running = moves
        view = v
        if (runCatching { wm.addView(v, overlayParams(touch = false)) }.isFailure) { view = null; return }
        HighRefresh.requestOnView(v)
        if (moving) start()
    }

    private fun start() {
        val v = view ?: return
        lastAt = SystemClock.elapsedRealtime()
        running.value = true
        // Safety net: never leave the overlay up if the animation is interrupted.
        main.postDelayed({ if (view === v) remove() }, 4000)
    }

    /**
     * True during a phone or VoIP call. Holding the phone to your ear turns the screen off
     * without locking it, so there's no unlock to wait for.
     */
    private fun inCall() = when (context.getSystemService(AudioManager::class.java)?.mode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE, AudioManager.MODE_CALL_SCREENING -> true
        else -> false
    }
}
