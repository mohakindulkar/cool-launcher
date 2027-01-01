package dev.coollauncher.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.coollauncher.edge.EdgeSwitch
import dev.coollauncher.edge.GameMode
import dev.coollauncher.system.VIBRATION
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Saved by position. Cards took the place of the old "Groups", so whoever had groups gets the cards. */
enum class DrawerMode(val label: String) {
    Cards("Cards"), AtoZ("A–Z"), Signs("Signs");

    companion object { val shown = listOf(Cards, Signs, AtoZ) }
}

/** What the home screen stands on: the living city, or your own wallpaper. */
enum class Backdrop(val label: String) { City("City"), Wallpaper("My wallpaper") }

/** Auto follows the phone's state (normal, critical battery or heat, night); the rest are fixed. */
enum class Accent(val label: String) { Acid("Acid"), Ice("Ice"), Blood("Blood"), Auto("Auto") }

enum class NeonClock(val label: String) { Hud("Skyline"), Ring("Orbit"), Stack("Tower") }

enum class EdgeHandle(val label: String) { Visible("Visible"), Subtle("Subtle"), Hidden("Hidden") }

/** How hard the unlock animation hits. Off skips it entirely. */
enum class UnlockFx(val label: String) { Off("Off"), Subtle("Subtle"), Full("Full") }

/** One saved setting: read [value] anywhere, or [now] in Compose, and change it with [set]. */
class Pref<T> internal constructor(initial: T, private val save: (T) -> Unit) {
    private val state = MutableStateFlow(initial)
    val flow: StateFlow<T> = state.asStateFlow()
    val value: T get() = state.value

    fun set(new: T) { state.value = new; save(new) }
    fun update(change: (T) -> T) = set(change(value))

    /** Changed from outside, by the Quick Settings tile. */
    internal fun sync(new: T) { state.value = new }

    @Composable fun now(): T = flow.collectAsStateWithLifecycle().value
}

/** Small, synchronous settings store. The edge bar service reads the same file by key, so keys never change. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    init {
        // Settings of the retired Expressive look; nothing reads them any more.
        val old = listOf("look", "palette", "themed_icons", "clock_style_v2").filter(sp::contains)
        if (old.isNotEmpty()) sp.edit { old.forEach(::remove) }

        // Up to 0.7.0 there were three choosable swipes, each under its own key.
        val oldSwipes = mapOf("swipe_left_pkg" to SwipeSlot.LeftTop, "swipe_left_bottom_pkg" to SwipeSlot.LeftBottom, "swipe_right_bottom_pkg" to SwipeSlot.RightBottom)
        if (oldSwipes.keys.any(sp::contains)) sp.edit {
            putString("swipe_apps", oldSwipes.mapNotNull { (key, slot) -> sp.getString(key, null)?.let { "${slot.name}=$it" } }.joinToString("\n"))
            oldSwipes.keys.forEach(::remove)
        }
    }

    /** Every setting a backup carries, with what a stored value must look like. Android crashes on a value of the wrong type. */
    private val rules = LinkedHashMap<String, (Any) -> Boolean>()
    private fun rule(key: String, ok: (Any) -> Boolean) = key.also { if (it !in PHONE_ONLY) rules[it] = ok }

    /** What's stored for each of them; null is a setting never touched. */
    internal fun saved(): Map<String, Any?> = sp.all.let { all -> rules.mapValues { (key, _) -> all[key] } }
    internal fun accepts(key: String, value: Any?): Boolean = rules[key]?.let { ok -> value == null || ok(value) } == true

    /** Puts a backup in place, on disk before it returns. The launcher has to restart to see it. */
    @SuppressLint("ApplySharedPref")
    fun restore(b: Backup): Boolean = sp.edit().apply {
        for ((key, v) in b.settings) when (v) {
            null -> remove(key)
            is Boolean -> putBoolean(key, v)
            is Int -> putInt(key, v)
            is String -> putString(key, v)
            is Set<*> -> putStringSet(key, v.mapTo(HashSet()) { it as String })
        }
    }.commit()

    private fun <T> pref(initial: T, write: SharedPreferences.Editor.(T) -> Unit) = Pref(initial) { v -> sp.edit { write(v) } }
    private fun on(key: String, default: Boolean) = rule(key) { it is Boolean }.let { pref(sp.getBoolean(key, default)) { putBoolean(key, it) } }
    private fun text(key: String) = rule(key) { it is String }.let { pref(sp.getString(key, "")!!) { putString(key, it) } }
    private fun packages(key: String) = rule(key) { v -> v is Set<*> && v.all { it is String } }.let { pref(sp.getStringSet(key, emptySet())!!.toSet()) { putStringSet(key, it) } }
    private fun <E : Enum<E>> choice(key: String, entries: List<E>, default: E) =
        rule(key) { it is Int && it in entries.indices }.let { pref(entries.getOrElse(sp.getInt(key, default.ordinal)) { default }) { putInt(key, it.ordinal) } }

    /** "a=b" lines; keys and values never contain newlines or '='. */
    private fun map(key: String) = rule(key) { it is String }.let { pref(
        sp.getString(key, "")!!.lines().filter { it.indexOf('=') > 0 }.associate { it.substringBefore('=') to it.substringAfter('=') },
    ) { putString(key, it.entries.joinToString("\n") { (k, v) -> "$k=$v" }) } }

    // ---- Look ----
    val backdrop = choice("backdrop", Backdrop.entries, Backdrop.City)
    /** Rain, traffic and other ambient motion in the city. Off keeps the picture still. */
    val cityMotion = on("city_motion", true)
    /** The hologram billboard over the city. */
    val ads = on("city_ads", true)
    /** The city shows the weather outside. Off, it makes its own, new every 15 minutes. */
    val realWeather = on("city_real_weather", false)
    val accent = choice("accent", Accent.entries, Accent.Auto)
    val clock = choice("neon_clock", NeonClock.entries, NeonClock.Hud)
    /** Your home apps as signs hanging in the city. Off unless you turn it on. */
    val homeSigns = on("quickhacks", false)
    /** App icons as single-colour glyphs in hex badges. */
    val glyphIcons = on("neon_glyph_icons", true)
    val monoIcons = on("mono_icons", false)
    /** Weather place as "name|lat|lon", or empty. Picked by search, not GPS. */
    val weatherPlace = text("weather_place")
    val hideNavBar = on("hide_nav_bar", false)

    // ---- Apps ----
    val drawerMode = choice("drawer_mode", DrawerMode.entries, DrawerMode.Cards)
    /** Package names hidden from the drawer. */
    val hiddenPackages = packages("hidden_packages")
    val vaultLock = on("vault_lock", true)
    val dots = on("notification_dots", true)
    /** The drawer offers contact search once; after an answer it's only in settings. */
    val contactsAsked = on("contacts_asked", false)
    /** What EAT SOMETHING opens; empty until picked. */
    val foodApp = text("food_app")
    /** Package per [SwipeSlot] name. A missing slot falls back, see LauncherViewModel.swipeApps. */
    val swipePackages = map("swipe_apps")
    /** Package name -> group name, set by hand. Wins over the automatic group. */
    val groupOverrides = map("group_overrides")
    /** Automatic group name -> the name the user gave it. */
    val groupRenames = map("group_renames")
    /** RAM purge: apps never stopped, and apps always force-stopped. */
    val purgeKeep = packages("purge_keep")
    val purgeForce = packages("purge_force")
    /** Null until the first run seeds sensible defaults. */
    val favorites = pref(sp.getString(rule(FAVORITES) { it is String }, null)?.split('\n')?.filter { it.isNotBlank() }) { putString(FAVORITES, it?.joinToString("\n")) }

    // ---- Edge bar, screen, games ----
    val edgeBar = on(EdgeSwitch.ENABLED, true)
    /** Switched off from Quick Settings, so probably for a moment; home reminds you. */
    val edgePaused = on(EdgeSwitch.PAUSED, false)
    val edgeBackLeft = on("edge_back_left", true)
    val edgeHandle = choice("edge_handle", EdgeHandle.entries, EdgeHandle.Subtle)
    val unlockFx = choice("unlock_fx", UnlockFx.entries, UnlockFx.Full)
    val doubleTapSleep = on("double_tap_sleep", true)
    val vibration = on(VIBRATION, true)
    val gameMode = on("game_mode", true)
    /** Apps switched on or off by hand as games; the rest follow Android's own games label. */
    val gameOn = packages(GameMode.ON)
    val gameOff = packages(GameMode.OFF)
    val permissionsIntroShown = on("perm_intro_shown", false)
    /** "Not now" to being the home app. Forgotten once it is, so losing it again is worth one more question. */
    val homeDeclined = on("home_declined", false)

    /** Preferences keep only a weak hold on this, so it needs a field. */
    private val outside = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == EdgeSwitch.ENABLED) edgeBar.sync(p.getBoolean(key, true))
        if (key == EdgeSwitch.PAUSED) edgePaused.sync(p.getBoolean(key, false))
    }.also(sp::registerOnSharedPreferenceChangeListener)

    fun setEdgeBar(on: Boolean) { edgeBar.set(on); edgePaused.set(false) }
    fun setHidden(pkg: String, hide: Boolean) = hiddenPackages.toggle(pkg, hide)
    fun setGroupOverride(pkg: String, group: String) = groupOverrides.update { it + (pkg to group) }
    fun setSwipePackage(slot: SwipeSlot, pkg: String?) = swipePackages.update { if (pkg == null) it - slot.name else it + (slot.name to pkg) }
    fun setGame(pkg: String, on: Boolean) { gameOn.toggle(pkg, on); gameOff.toggle(pkg, !on) }

    /** 0 = default, 1 = never clear, 2 = always clear. */
    fun setPurgeRule(pkg: String, rule: Int) { purgeKeep.toggle(pkg, rule == 1); purgeForce.toggle(pkg, rule == 2) }
    fun setFavorites(keys: List<String>) = favorites.set(keys.distinct().take(MAX_FAVORITES))

    fun renameGroup(from: String, to: String, autoNameOf: (String) -> String?) {
        groupRenames.update { it + ((autoNameOf(from) ?: from) to to) }
        groupOverrides.update { it.mapValues { (_, g) -> if (g == from) to else g } }
    }

    private fun Pref<Set<String>>.toggle(pkg: String, on: Boolean) = update { if (on) it + pkg else it - pkg }

    private companion object {
        const val MAX_FAVORITES = 10
        const val FAVORITES = "favorites"
        /** Not worth backing up: questions this phone already asked, and the edge bar being paused right now. */
        val PHONE_ONLY = setOf("contacts_asked", "perm_intro_shown", "home_declined", EdgeSwitch.PAUSED)
    }
}
