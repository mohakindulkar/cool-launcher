package dev.coollauncher.data

import dev.coollauncher.edge.EdgeSwitch
import dev.coollauncher.edge.GameMode
import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DrawerMode(val label: String) { Groups("Groups"), AtoZ("A–Z") }

/** What the home screen stands on: the living city, or your own wallpaper. */
enum class Backdrop(val label: String) { City("City"), Wallpaper("My wallpaper") }



/** Auto follows the phone's state (normal, critical battery or heat, night); the rest are fixed. */
enum class Accent(val label: String) { Acid("Acid"), Ice("Ice"), Blood("Blood"), Auto("Auto") }

enum class NeonClock(val label: String) { Hud("Skyline"), Ring("Orbit"), Stack("Tower") }

enum class EdgeHandle(val label: String) { Visible("Visible"), Subtle("Subtle"), Hidden("Hidden") }

/** How hard the unlock animation hits. Off skips it entirely. */
enum class UnlockFx(val label: String) { Off("Off"), Subtle("Subtle"), Full("Full") }

/** Small, synchronous settings store. Every value is exposed as a StateFlow for Compose. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    init {
        // Settings of the retired Expressive look; nothing reads them any more.
        val old = listOf("look", "palette", "themed_icons", "clock_style_v2").filter(sp::contains)
        if (old.isNotEmpty()) sp.edit().apply { old.forEach(::remove) }.apply()

        // Up to 0.7.0 there were three choosable swipes, each under its own key.
        val oldSwipes = mapOf("swipe_left_pkg" to SwipeSlot.LeftTop, "swipe_left_bottom_pkg" to SwipeSlot.LeftBottom, "swipe_right_bottom_pkg" to SwipeSlot.RightBottom)
        if (oldSwipes.keys.any(sp::contains)) sp.edit().apply {
            putString("swipe_apps", oldSwipes.mapNotNull { (key, slot) -> sp.getString(key, null)?.let { "${slot.name}=$it" } }.joinToString("\n"))
            oldSwipes.keys.forEach(::remove)
        }.apply()
    }

    private inner class Pref<T>(initial: T, private val write: SharedPreferences.Editor.(T) -> Unit) {
        private val flow = MutableStateFlow(initial)
        val state: StateFlow<T> = flow.asStateFlow()
        /** Changed from outside, by the Quick Settings tile. */
        fun sync(value: T) { flow.value = value }
        fun set(value: T) {
            flow.value = value
            sp.edit().apply { write(value) }.apply()
        }
    }

    private fun <E : Enum<E>> enumPref(key: String, entries: List<E>, default: E) =
        Pref(entries.getOrElse(sp.getInt(key, default.ordinal)) { default }) { putInt(key, it.ordinal) }

    private fun boolPref(key: String, default: Boolean) =
        Pref(sp.getBoolean(key, default)) { putBoolean(key, it) }

    private fun stringSetPref(key: String) =
        Pref(sp.getStringSet(key, emptySet())!!.toSet()) { putStringSet(key, it) }

    /** "a=b" lines; keys and values never contain newlines or '='. */
    private fun mapPref(key: String) = Pref(
        sp.getString(key, "")!!.lineSequence().mapNotNull { line ->
            val i = line.indexOf('=')
            if (i <= 0) null else line.substring(0, i) to line.substring(i + 1)
        }.toMap()
    ) { putString(key, it.entries.joinToString("\n") { (k, v) -> "$k=$v" }) }

    private val backdropPref = enumPref("backdrop", Backdrop.entries, Backdrop.City)
    val backdrop = backdropPref.state
    fun setBackdrop(v: Backdrop) = backdropPref.set(v)

    private val cityMotionPref = boolPref("city_motion", true)
    /** Rain, traffic and other ambient motion in the city. Off keeps the picture still. */
    val cityMotion = cityMotionPref.state
    /** The hologram billboard over the city. */
    private val adsPref = boolPref("city_ads", true)
    val ads = adsPref.state
    fun setAds(v: Boolean) = adsPref.set(v)
    /** The city shows the weather outside. Off, it makes its own, new every 15 minutes. */
    private val realWeatherPref = boolPref("city_real_weather", false)
    val realWeather = realWeatherPref.state
    fun setRealWeather(v: Boolean) = realWeatherPref.set(v)
    fun setCityMotion(v: Boolean) = cityMotionPref.set(v)


    private val accentPref = enumPref("accent", Accent.entries, Accent.Auto)
    val accent = accentPref.state
    fun setAccent(v: Accent) = accentPref.set(v)

    private val neonClockPref = enumPref("neon_clock", NeonClock.entries, NeonClock.Hud)
    val neonClock = neonClockPref.state
    fun setNeonClock(v: NeonClock) = neonClockPref.set(v)

    private val quickhacksPref = boolPref("quickhacks", false)
    /** Your home apps as signs hanging in the city. Off unless you turn it on. */
    val quickhacks = quickhacksPref.state
    fun setQuickhacks(v: Boolean) = quickhacksPref.set(v)

    private val glyphIconsPref = boolPref("neon_glyph_icons", true)
    /** App icons as single-colour glyphs in hex badges. */
    val glyphIcons = glyphIconsPref.state
    fun setGlyphIcons(v: Boolean) = glyphIconsPref.set(v)

    /** RAM purge: apps never stopped, and apps always force-stopped. */
    private val purgeKeepPref = stringSetPref("purge_keep")
    val purgeKeep = purgeKeepPref.state
    private val purgeForcePref = stringSetPref("purge_force")
    val purgeForce = purgeForcePref.state
    /** 0 = default, 1 = never clear, 2 = always clear. */
    fun setPurgeRule(pkg: String, rule: Int) {
        purgeKeepPref.set(if (rule == 1) purgeKeep.value + pkg else purgeKeep.value - pkg)
        purgeForcePref.set(if (rule == 2) purgeForce.value + pkg else purgeForce.value - pkg)
    }

    /** Weather place as "name|lat|lon", or empty. Picked by search, not GPS. */
    private val weatherPlacePref = Pref(sp.getString("weather_place", "")!!) { putString("weather_place", it) }
    val weatherPlace = weatherPlacePref.state
    fun setWeatherPlace(v: String) = weatherPlacePref.set(v)

    private val monoIcons = boolPref("mono_icons", false)
    val monochromeIcons = monoIcons.state
    fun setMonochromeIcons(v: Boolean) = monoIcons.set(v)

    private val permIntro = boolPref("perm_intro_shown", false)
    val permissionsIntroShown = permIntro.state
    fun setPermissionsIntroShown() = permIntro.set(true)

    private val hideNav = boolPref("hide_nav_bar", false)
    val hideNavBar = hideNav.state
    fun setHideNavBar(v: Boolean) = hideNav.set(v)

    private val drawer = enumPref("drawer_mode", DrawerMode.entries, DrawerMode.Groups)
    val drawerMode = drawer.state
    fun setDrawerMode(v: DrawerMode) = drawer.set(v)

    /** Package names hidden from the drawer. */
    private val hidden = stringSetPref("hidden_packages")
    val hiddenPackages = hidden.state
    fun setHidden(pkg: String, hide: Boolean) =
        hidden.set(if (hide) hidden.state.value + pkg else hidden.state.value - pkg)

    /** Package name -> group name, set by hand. Wins over the automatic group. */
    private val groupOverride = mapPref("group_overrides")
    val groupOverrides = groupOverride.state
    fun setGroupOverride(pkg: String, group: String) = groupOverride.set(groupOverride.state.value + (pkg to group))

    /** Automatic group name -> the name the user gave it. */
    private val renames = mapPref("group_renames")
    val groupRenames = renames.state

    fun renameGroup(from: String, to: String, autoNameOf: (String) -> String?) {
        val auto = autoNameOf(from) ?: from
        renames.set(renames.state.value + (auto to to))
        groupOverride.set(groupOverride.state.value.mapValues { (_, g) -> if (g == from) to else g })
    }

    private val swipes = mapPref("swipe_apps")
    /** Package per [SwipeSlot] name. A missing slot falls back, see LauncherViewModel.swipeApps. */
    val swipePackages = swipes.state
    fun setSwipePackage(slot: SwipeSlot, pkg: String?) =
        swipes.set(if (pkg == null) swipes.state.value - slot.name else swipes.state.value + (slot.name to pkg))

    private val edge = boolPref("edge_bar_enabled", true)
    val edgeBarEnabled = edge.state
    fun setEdgeBarEnabled(v: Boolean) { edge.set(v); paused.set(false) }

    /** Switched off from Quick Settings, so probably for a moment; home reminds you. */
    private val paused = boolPref(EdgeSwitch.PAUSED, false)
    val edgePaused = paused.state
    private val outside = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == EdgeSwitch.ENABLED) edge.sync(p.getBoolean(key, true))
        if (key == EdgeSwitch.PAUSED) paused.sync(p.getBoolean(key, false))
    }.also(sp::registerOnSharedPreferenceChangeListener)

    private val vaultLockPref = boolPref("vault_lock", true)
    val vaultLock = vaultLockPref.state
    fun setVaultLock(v: Boolean) = vaultLockPref.set(v)

    private val dotsPref = boolPref("notification_dots", true)
    val dots = dotsPref.state
    fun setDots(v: Boolean) = dotsPref.set(v)

    /** The drawer offers contact search once; after an answer it's only in settings. */
    private val contactsAskedPref = boolPref("contacts_asked", false)
    val contactsAsked = contactsAskedPref.state
    fun setContactsAsked() = contactsAskedPref.set(true)

    /** What EAT SOMETHING opens; empty until picked. */
    private val foodPref = Pref(sp.getString("food_app", "")!!) { putString("food_app", it) }
    val foodApp = foodPref.state
    fun setFoodApp(pkg: String) = foodPref.set(pkg)

    private val backLeft = boolPref("edge_back_left", true)
    val edgeBackLeft = backLeft.state
    fun setEdgeBackLeft(v: Boolean) = backLeft.set(v)

    private val edgeHandlePref = enumPref("edge_handle", EdgeHandle.entries, EdgeHandle.Subtle)
    val edgeHandle = edgeHandlePref.state
    fun setEdgeHandle(v: EdgeHandle) = edgeHandlePref.set(v)

    private val unlockFxPref = enumPref("unlock_fx", UnlockFx.entries, UnlockFx.Full)
    val unlockFx = unlockFxPref.state
    fun setUnlockFx(v: UnlockFx) = unlockFxPref.set(v)

    private val doubleTapSleepPref = boolPref("double_tap_sleep", true)
    val doubleTapSleep = doubleTapSleepPref.state
    fun setDoubleTapSleep(v: Boolean) = doubleTapSleepPref.set(v)

    private val gameModePref = boolPref("game_mode", true)
    val gameMode = gameModePref.state
    fun setGameMode(v: Boolean) = gameModePref.set(v)

    /** Apps switched on or off by hand as games; the rest follow Android's own games label. */
    private val gameOnPref = stringSetPref(GameMode.ON)
    val gameOn = gameOnPref.state
    private val gameOffPref = stringSetPref(GameMode.OFF)
    val gameOff = gameOffPref.state
    fun setGame(pkg: String, on: Boolean) {
        gameOnPref.set(if (on) gameOn.value + pkg else gameOn.value - pkg)
        gameOffPref.set(if (on) gameOff.value - pkg else gameOff.value + pkg)
    }

    /** null until the first run seeds sensible defaults. */
    private val favs = Pref(
        sp.getString(KEY_FAVORITES, null)?.split('\n')?.filter { it.isNotBlank() }
    ) { putString(KEY_FAVORITES, it?.joinToString("\n")) }
    val favorites = favs.state
    fun setFavorites(keys: List<String>) = favs.set(keys.distinct().take(MAX_FAVORITES))

    companion object {
        const val MAX_FAVORITES = 10
        private const val KEY_FAVORITES = "favorites"

        /** The edge bar service runs separately from the activity, so it reads the same file. */
        fun read(context: Context) = Prefs(context.applicationContext)
    }
}
