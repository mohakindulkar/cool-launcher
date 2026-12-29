package dev.coollauncher

import android.app.Application
import android.graphics.Rect
import android.os.Bundle
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.coollauncher.data.AppGroups
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.AppRepository
import dev.coollauncher.data.Prefs
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.edge.EdgeBarService
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlayingRepository
import dev.coollauncher.system.Memory
import dev.coollauncher.system.Permissions
import dev.coollauncher.system.PhoneSetup
import dev.coollauncher.system.SystemActions
import dev.coollauncher.ui.components.ShortcutSource
import dev.coollauncher.ui.drawer.AppGroup
import dev.coollauncher.ui.neon.City
import dev.coollauncher.update.Release
import dev.coollauncher.update.UpdateState
import dev.coollauncher.update.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private val repo = AppRepository(app)
    val media = NowPlayingRepository(app)
    val bars = AudioBars(bandCount = 28)

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    val visibleApps: StateFlow<List<AppInfo>> = combine(_apps, prefs.hiddenPackages.flow) { apps, hidden ->
        apps.filter { it.packageName !in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val hiddenApps: StateFlow<List<AppInfo>> = combine(_apps, prefs.hiddenPackages.flow) { apps, hidden ->
        apps.filter { it.packageName in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favorites: StateFlow<List<AppInfo>> = combine(_apps, prefs.favorites.flow) { apps, keys ->
        val byKey = apps.associateBy { it.key }
        keys.orEmpty().mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val groups: StateFlow<List<AppGroup>> = combine(visibleApps, prefs.groupOverrides.flow, prefs.groupRenames.flow) { apps, overrides, renames ->
        apps.groupBy { groupOf(it, overrides, renames) }
            .map { (name, list) -> AppGroup(name, list.sortedBy { it.label.lowercase() }) }
            .sortedWith(compareBy({ rank(it.name, renames) }, { it.name.lowercase() }))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * What each sideways swipe opens, by slot. Left top starts as anything named Z-Tune. A slot
     * that isn't here does what the top one on its side does; right top is then the Google feed.
     */
    val swipeApps: StateFlow<Map<SwipeSlot, AppInfo>> = combine(_apps, prefs.swipePackages.flow) { apps, picked ->
        SwipeSlot.entries.mapNotNull { slot ->
            val app = picked[slot.name]?.let { pkg -> apps.firstOrNull { it.packageName == pkg } }
                ?: if (slot == SwipeSlot.LeftTop) zTune(apps) else null
            app?.let { slot to it }
        }.toMap()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private fun zTune(apps: List<AppInfo>) =
        apps.firstOrNull { a -> val l = a.label.lowercase().replace(" ", "").replace("-", ""); "ztune" in l }
            ?: apps.firstOrNull { "ztune" in it.packageName.lowercase().replace(".", "").replace("_", "") }

    /** The swipe apps' own icons by package, plus Google's for the feed: the swipe sign shows them in full colour. */
    val swipeIcons: StateFlow<Map<String, ImageBitmap>> = combine(_apps, swipeApps) { apps, swipes ->
        (swipes.values + apps.filter { it.packageName == GOOGLE_APP }).distinctBy { it.packageName }
            .mapNotNull { app -> repo.ownIcon(app)?.let { app.packageName to it } }.toMap()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _mediaAccess = MutableStateFlow(SystemActions.hasMediaAccess(app))
    val mediaAccess: StateFlow<Boolean> = _mediaAccess.asStateFlow()

    private val _mic = MutableStateFlow(SystemActions.hasMic(app))
    val mic: StateFlow<Boolean> = _mic.asStateFlow()

    private val _isDefaultHome = MutableStateFlow(SystemActions.isDefaultHome(app))
    val isDefaultHome: StateFlow<Boolean> = _isDefaultHome.asStateFlow()

    private val _shizuku = MutableStateFlow(ShizukuTasks.state(app))
    val shizuku: StateFlow<ShizukuState> = _shizuku.asStateFlow()

    private val _edgeService = MutableStateFlow(Permissions.edgeOverlayGranted(app))
    /** True once the overlay permission is granted (the edge bar can run). */
    val edgeService: StateFlow<Boolean> = _edgeService.asStateFlow()

    val update = Updater.state

    private val _homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val homePressed = _homePressed.asSharedFlow()

    private var reloadJob: Job? = null
    private val packageCallback = repo.registerChanges { pkg ->
        repo.invalidate(pkg)
        scheduleReload()
    }

    private val shizukuBinder = Shizuku.OnBinderReceivedListener { refreshShizuku() }
    private val shizukuDead = Shizuku.OnBinderDeadListener { refreshShizuku() }
    private val shizukuPermission = Shizuku.OnRequestPermissionResultListener { _, _ -> refreshShizuku() }

    init {
        scheduleReload(immediate = true)
        viewModelScope.launch { prefs.glyphIcons.flow.drop(1).collect { scheduleReload(immediate = true) } }
        Shizuku.addBinderReceivedListenerSticky(shizukuBinder)
        Shizuku.addBinderDeadListener(shizukuDead)
        Shizuku.addRequestPermissionResultListener(shizukuPermission)
    }

    private fun refreshShizuku() {
        _shizuku.value = ShizukuTasks.state(getApplication())
        // Allowed from inside Shizuku's own app, which tells nobody: this is the first we hear of it.
        if (_shizuku.value == ShizukuState.Ready) PhoneSetup.apply(getApplication())
    }

    /** Starts the edge bar overlay service when it's enabled and allowed but not running. */
    private fun ensureEdgeBar() {
        val app = getApplication<Application>()
        val granted = Permissions.edgeOverlayGranted(app)
        _edgeService.value = granted
        if (granted && EdgeBarService.wanted(app) && !EdgeBarService.connected) EdgeBarService.start(app)
    }

    private fun scheduleReload(immediate: Boolean = false) {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            if (!immediate) delay(300)
            val list = repo.loadAll(signs = prefs.glyphIcons.value)
            _apps.value = list
            _loading.value = false
            if (prefs.favorites.value == null) prefs.setFavorites(repo.defaultFavoriteKeys(list))
        }
    }

    fun onResume() {
        val app = getApplication<Application>()
        _mediaAccess.value = SystemActions.hasMediaAccess(app)
        _mic.value = SystemActions.hasMic(app)
        _isDefaultHome.value = SystemActions.isDefaultHome(app)
        refreshShizuku()
        ensureEdgeBar()
        media.start()
        // Quiet update check (at most every few hours); a toast says when one is ready.
        viewModelScope.launch {
            val before = Updater.state.value
            Updater.check(quiet = true)
            val now = Updater.state.value
            if (now is UpdateState.Available && before !is UpdateState.Available) {
                Toast.makeText(app, "Cool Launcher ${now.release.version} is ready. Settings → Updates", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun onHomePressed() { _homePressed.tryEmit(Unit) }

    /** Home has been out of sight for a while: let go of everything it can make again in a blink. */
    fun rest() {
        City.release()
        media.stop() // onResume starts it again
        Memory.giveBack()
    }

    fun launch(app: AppInfo, bounds: Rect?, options: Bundle?) = repo.launch(app, bounds, options)
    /** The app with this package, hidden ones too. */
    fun app(pkg: String): AppInfo? = _apps.value.firstOrNull { it.packageName == pkg }
    fun openAppInfo(app: AppInfo) = repo.openAppInfo(app)
    fun uninstall(app: AppInfo) = repo.uninstall(app)
    val shortcuts = ShortcutSource(repo::shortcuts, repo::open)

    fun toggleFavorite(app: AppInfo) {
        val keys = prefs.favorites.value.orEmpty()
        prefs.setFavorites(if (app.key in keys) keys - app.key else keys + app.key)
    }

    fun hide(app: AppInfo) = prefs.setHidden(app.packageName, true)
    fun unhide(app: AppInfo) = prefs.setHidden(app.packageName, false)

    fun groupNameOf(app: AppInfo): String = groupOf(app, prefs.groupOverrides.value, prefs.groupRenames.value)

    fun moveToGroup(app: AppInfo, group: String) = prefs.setGroupOverride(app.packageName, group)

    fun renameGroup(from: String, to: String) = prefs.renameGroup(from, to) { shown ->
        prefs.groupRenames.value.entries.firstOrNull { it.value == shown }?.key
            ?: AppGroups.order.firstOrNull { it == shown }
    }

    fun checkForUpdates() = viewModelScope.launch { Updater.check() }
    fun installUpdate(release: Release) = viewModelScope.launch { Updater.downloadAndInstall(getApplication(), release) }

    override fun onCleared() {
        repo.unregister(packageCallback)
        Shizuku.removeBinderReceivedListener(shizukuBinder)
        Shizuku.removeBinderDeadListener(shizukuDead)
        Shizuku.removeRequestPermissionResultListener(shizukuPermission)
        media.stop()
        bars.stop()
    }

    companion object {
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

        private fun groupOf(app: AppInfo, overrides: Map<String, String>, renames: Map<String, String>): String =
            overrides[app.packageName] ?: renames[app.autoGroup] ?: app.autoGroup

        /** Built-in groups keep their order even when renamed; new groups go after them. */
        private fun rank(name: String, renames: Map<String, String>): Int {
            val auto = renames.entries.firstOrNull { it.value == name }?.key ?: name
            val i = AppGroups.order.indexOf(auto)
            return when {
                auto == AppGroups.OTHER -> 1000
                i >= 0 -> i
                else -> 500
            }
        }
    }
}
