package dev.coollauncher.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ClockStyle(val label: String) { Tall("Tall"), Dial("Dial"), Wide("Wide") }

enum class Palette(val label: String) { Wallpaper("Wallpaper"), Olive("Olive") }

/** Small, synchronous settings store. Every value is exposed as a StateFlow for Compose. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    private val _clockStyle = MutableStateFlow(
        ClockStyle.entries.getOrElse(sp.getInt(KEY_CLOCK, 0)) { ClockStyle.Tall }
    )
    val clockStyle: StateFlow<ClockStyle> = _clockStyle.asStateFlow()

    private val _palette = MutableStateFlow(
        Palette.entries.getOrElse(sp.getInt(KEY_PALETTE, 0)) { Palette.Wallpaper }
    )
    val palette: StateFlow<Palette> = _palette.asStateFlow()

    private val _themedIcons = MutableStateFlow(sp.getBoolean(KEY_THEMED, true))
    val themedIcons: StateFlow<Boolean> = _themedIcons.asStateFlow()

    private val _hideNavBar = MutableStateFlow(sp.getBoolean(KEY_HIDE_NAV, false))
    val hideNavBar: StateFlow<Boolean> = _hideNavBar.asStateFlow()

    /** null until the first run seeds sensible defaults. */
    private val _favorites = MutableStateFlow(
        sp.getString(KEY_FAVORITES, null)?.split('\n')?.filter { it.isNotBlank() }
    )
    val favorites: StateFlow<List<String>?> = _favorites.asStateFlow()

    fun setClockStyle(style: ClockStyle) {
        _clockStyle.value = style
        sp.edit().putInt(KEY_CLOCK, style.ordinal).apply()
    }

    fun setPalette(palette: Palette) {
        _palette.value = palette
        sp.edit().putInt(KEY_PALETTE, palette.ordinal).apply()
    }

    fun setThemedIcons(on: Boolean) {
        _themedIcons.value = on
        sp.edit().putBoolean(KEY_THEMED, on).apply()
    }

    fun setHideNavBar(on: Boolean) {
        _hideNavBar.value = on
        sp.edit().putBoolean(KEY_HIDE_NAV, on).apply()
    }

    fun setFavorites(keys: List<String>) {
        val trimmed = keys.distinct().take(MAX_FAVORITES)
        _favorites.value = trimmed
        sp.edit().putString(KEY_FAVORITES, trimmed.joinToString("\n")).apply()
    }

    companion object {
        const val MAX_FAVORITES = 10
        private const val KEY_CLOCK = "clock_style"
        private const val KEY_PALETTE = "palette"
        private const val KEY_THEMED = "themed_icons"
        private const val KEY_HIDE_NAV = "hide_nav_bar"
        private const val KEY_FAVORITES = "favorites"
    }
}
