package dev.coollauncher.edge

import android.content.Context
import android.content.pm.ApplicationInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Game mode: while a game is in front, Cool Launcher gets out of the way.
 *
 * The edge bar service notices the screen turning to landscape, checks which app is in front,
 * and if it's a game it removes every overlay window it owns (no touch strips, no refresh-rate
 * requests, no gesture claims) and drops its icon caches. The launcher sees [active] and closes
 * its screen if it's in the background, so its UI, images and timers are freed too. Going back
 * to portrait brings everything back; the launcher rebuilds itself when you next go home.
 *
 * Games played upright count too. Nothing announces those, so the service looks at what's in
 * front for three seconds after you leave home, and then only while a game is open upright. A
 * game in landscape is never polled.
 */
object GameMode {
    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active

    /** The game that switched game mode on, for the log and settings. */
    @Volatile var game: String? = null
        private set

    internal fun set(on: Boolean, pkg: String?) {
        game = if (on) pkg else null
        _active.value = on // first, so nothing being painted right now is kept
        if (on) { dev.coollauncher.ui.neon.City.release(); dev.coollauncher.ui.neon.Glyphs.clear() }
    }

    /** Preference keys: packages switched on or off as games by hand. */
    const val ON = "game_on"
    const val OFF = "game_off"

    /** Whether [pkg] turns game mode on: your own choice first, Android's games label otherwise. */
    fun triggers(context: Context, pkg: String, on: Set<String>, off: Set<String>): Boolean =
        pkg in on || (pkg !in off && isGame(context, pkg))

    /** Call of Duty Mobile's package names in different regions, in case one isn't tagged as a game. */
    private val KNOWN = setOf(
        "com.activision.callofduty.shooter",
        "com.activision.callofduty.warzone",
        "com.garena.game.codm",
        "com.tencent.tmgp.kr.codm",
        "com.vng.codmvn",
    )

    fun isGame(context: Context, pkg: String): Boolean {
        if (pkg in KNOWN) return true
        val info = runCatching { context.packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: return false
        @Suppress("DEPRECATION")
        return info.category == ApplicationInfo.CATEGORY_GAME || (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    }
}
