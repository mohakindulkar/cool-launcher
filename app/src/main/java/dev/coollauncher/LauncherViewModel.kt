package dev.coollauncher

import android.app.Application
import android.content.ComponentName
import android.graphics.Rect
import android.os.Bundle
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.coollauncher.data.AppGroups
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.AppRepository
import dev.coollauncher.data.Prefs
import dev.coollauncher.edge.EdgeBarService
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlayingRepository
import dev.coollauncher.system.SystemActions
import dev.coollauncher.ui.drawer.AppGroup
import dev.coollauncher.update.Release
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private val repo = AppRepository(app)
    val media = NowPlayingRepository(app)
    val bars = AudioBars(bandCount = 28)

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    val visibleApps: StateFlow<List<AppInfo>> = combine(_apps, prefs.hiddenPackages) { apps, hidden ->
        apps.filter { it.packageName !in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val hiddenApps: StateFlow<List<AppInfo>> = combine(_apps, prefs.hiddenPackages) { apps, hidden ->
        apps.filter { it.packageName in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favorites: StateFlow<List<AppInfo>> = combine(_apps, prefs.favorites) { apps, keys ->
        val byKey = apps.associateBy { it.key }
        keys.orEmpty().mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val groups: StateFlow<List<AppGroup>> = combine(visibleApps, prefs.groupOverrides, prefs.groupRenames) { apps, overrides, renames ->
        apps.groupBy { groupOf(it, overrides, renames) }
            .map { (name, list) -> AppGroup(name, list.sortedBy { it.label.lowercase() }) }
            .sortedWith(compareBy({ rank(it.name, renames) }, { it.name.lowercase() }))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The app the left swipe opens: the one picked in settings, else anything named Z-Tune. */
    val swipeLeftApp: StateFlow<AppInfo?> = combine(_apps, prefs.swipeLeftPackage) { apps, pkg ->
        apps.firstOrNull { it.packageName == pkg }
            ?: apps.firstOrNull { a -> val l = a.label.lowercase().replace(" ", "").replace("-", ""); "ztune" in l }
            ?: apps.firstOrNull { "ztune" in it.packageName.lowercase().replace(".", "").replace("_", "") }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val googleApp: StateFlow<AppInfo?> = combine(_apps, prefs.hiddenPackages) { apps, _ ->
        apps.firstOrNull { it.packageName == GOOGLE_APP }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _mediaAccess = MutableStateFlow(SystemActions.hasMediaAccess(app))
    val mediaAccess: StateFlow<Boolean> = _mediaAccess.asStateFlow()

    private val _mic = MutableStateFlow(SystemActions.hasMic(app))
    val mic: StateFlow<Boolean> = _mic.asStateFlow()

    private val _isDefaultHome = MutableStateFlow(SystemActions.isDefaultHome(app))
    val isDefaultHome: StateFlow<Boolean> = _isDefaultHome.asStateFlow()

    private val _shizuku = MutableStateFlow(ShizukuTasks.state(app))
    val shizuku: StateFlow<ShizukuState> = _shizuku.asStateFlow()

    private val _edgeService = MutableStateFlow(isEdgeServiceOn())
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
        Shizuku.addBinderReceivedListenerSticky(shizukuBinder)
        Shizuku.addBinderDeadListener(shizukuDead)
        Shizuku.addRequestPermissionResultListener(shizukuPermission)
    }

    private fun refreshShizuku() { _shizuku.value = ShizukuTasks.state(getApplication()) }

    private var lastRevive = 0L

    /**
     * The edge bar is an accessibility service. If its process was killed (an update, vivo's
     * background cleaner), Android leaves it switched on in Settings but not running. With
     * Shizuku we switch it off and on, which brings it back; without, Settings shows it as off
     * so the permissions list asks for it.
     */
    private fun reviveEdgeBar() {
        viewModelScope.launch {
            delay(2500) // give Android a moment to bind it after the launcher starts
            if (EdgeBarService.connected || !prefs.edgeBarEnabled.value) return@launch
            val now = System.currentTimeMillis()
            if (now - lastRevive < 15_000) return@launch
            if (ShizukuTasks.state(getApplication()) != ShizukuState.Ready) {
                _edgeService.value = false // on in Settings but not running: show it as off
                return@launch
            }
            lastRevive = now
            val me = ComponentName(getApplication<Application>(), EdgeBarService::class.java).flattenToString()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ShizukuTasks.restartAccessibilityService(me) }
            delay(1500)
            _edgeService.value = isEdgeServiceOn() && EdgeBarService.connected
        }
    }

    private fun isEdgeServiceOn(): Boolean {
        val app = getApplication<Application>()
        val enabled = Settings.Secure.getString(app.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val me = ComponentName(app, EdgeBarService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    private fun scheduleReload(immediate: Boolean = false) {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            if (!immediate) delay(300)
            val list = repo.loadAll()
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
        _edgeService.value = isEdgeServiceOn()
        refreshShizuku()
        reviveEdgeBar()
        media.start()
        // Quiet update check (at most every few hours); a toast says when one is ready.
        viewModelScope.launch {
            val before = Updater.state.value
            Updater.check(quiet = true)
            val now = Updater.state.value
            if (now is dev.coollauncher.update.UpdateState.Available && before !is dev.coollauncher.update.UpdateState.Available) {
                android.widget.Toast.makeText(app, "Cool Launcher ${now.release.version} is ready. Settings → Updates", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    fun onHomePressed() { _homePressed.tryEmit(Unit) }

    fun launch(app: AppInfo, bounds: Rect?, options: Bundle?) = repo.launch(app, bounds, options)
    fun openAppInfo(app: AppInfo) = repo.openAppInfo(app)
    fun uninstall(app: AppInfo) = repo.uninstall(app)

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
