package dev.coollauncher.edge

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import dev.coollauncher.system.Permissions
import java.util.concurrent.Executor

/**
 * Notices games starting and ending, for the edge service. [onEnter] and [onExit] run on the main
 * thread. Nothing is polled while a game is in landscape.
 */
internal class GameWatch(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val main: Handler,
    private val io: Executor,
    private val onEnter: (String) -> Unit,
    private val onExit: () -> Unit,
) {
    var active = false
        private set

    private val on get() = prefs.getBoolean("game_mode", true)
    private val landscape get() = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    /** The screen itself. [landscape] is what this service was told, and a phone may not tell it. */
    private val screenSideways get() = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
        .let { it == Surface.ROTATION_90 || it == Surface.ROTATION_270 }
    private val atHome get() = EdgeBarService.homeInFront

    private fun enter(pkg: String) { active = true; onEnter(pkg) }
    fun exit() { if (active) { active = false; onExit() } }

    fun stop() { main.removeCallbacks(uprightLook); main.removeCallbacks(landscapeLook) }
    fun atHomeNow() { main.removeCallbacks(uprightLook); exit() }

    /** The phone was turned. */
    fun turned() {
        main.removeCallbacks(landscapeLook)
        if (landscape) {
            if (on) { looks = 0; main.postDelayed(landscapeLook, 500) }
        } else if (active) {
            // The game may only have been turned upright. Home ends it at once, the watch if you went elsewhere.
            if (atHome || !Permissions.hasUsageAccess(context)) exit() else watchUpright(3_000)
        }
    }

    private var looks = 0

    /**
     * Landscape: find out what's in front. A game that's just starting may still be behind its
     * launcher (Stage Z-Tune opens CODM), so look a few times over the next couple of seconds.
     */
    private val landscapeLook: Runnable = object : Runnable {
        override fun run() {
            if (active || !landscape) return
            io.execute {
                val pkg = inFront()
                val game = pkg != null && isGame(pkg)
                main.post {
                    when {
                        !landscape || active -> Unit
                        game -> enter(pkg!!)
                        ++looks < 4 -> main.postDelayed(this, 700)
                    }
                }
            }
        }
    }

    private var until = 0L
    private var lastLook = 0L

    /** Upright, look for a game for the next [ms]. */
    fun watchUpright(ms: Long) {
        main.removeCallbacks(uprightLook)
        if (!on) return
        until = SystemClock.uptimeMillis() + ms
        lastLook = System.currentTimeMillis() - 3_000
        main.postDelayed(uprightLook, 500)
    }

    /**
     * Android never says which app is in front, so ask: twice a second just after you leave home,
     * then every four seconds while a game is open upright. In landscape it stops.
     */
    private val uprightLook: Runnable = object : Runnable {
        override fun run() {
            if (atHome || landscape) return
            // Still playing: ask nobody, only look at the screen again later. What was missed is read then.
            if (active && screenSideways) { main.postDelayed(this, 4_000); return }
            io.execute {
                val since = lastLook
                lastLook = System.currentTimeMillis() - 500 // a little overlap, so nothing slips between looks
                // Null: nothing new came to the front, so whatever was there still is.
                val pkg = if (Permissions.hasUsageAccess(context)) Permissions.frontSince(context, since) else inFront()
                main.post {
                    if (atHome || landscape || !EdgeBarService.connected) return@post
                    val now = SystemClock.uptimeMillis()
                    if (pkg != null && pkg != "com.android.systemui") {
                        val game = isGame(pkg)
                        if (game && !active) enter(pkg)
                        // Off to answer a message: keep an eye out for a few minutes in case you come back.
                        if (!game && active) { exit(); until = now + 180_000 }
                    }
                    val soon = !active && until - now in 0..3_000
                    if (active || now < until) { main.removeCallbacks(this); main.postDelayed(this, if (soon) 500 else 4_000) }
                }
            }
        }
    }

    private fun isGame(pkg: String) =
        GameMode.triggers(context, pkg, prefs.getStringSet(GameMode.ON, null).orEmpty(), prefs.getStringSet(GameMode.OFF, null).orEmpty())

    private fun inFront(): String? {
        if (ShizukuTasks.state(context) == ShizukuState.Ready) {
            runCatching { ShizukuTasks.recentTasks(context, 1).firstOrNull()?.packageName }.getOrNull()?.let { return it }
        }
        return Permissions.recentPackages(context, 1).firstOrNull()
    }
}
