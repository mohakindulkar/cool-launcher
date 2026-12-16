package dev.coollauncher

import android.app.Application
import android.graphics.Rect
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.AppRepository
import dev.coollauncher.data.Prefs
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlayingRepository
import dev.coollauncher.system.SystemActions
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

class LauncherViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private val repo = AppRepository(app)
    val media = NowPlayingRepository(app)
    val bars = AudioBars(bandCount = 28)

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    val favorites: StateFlow<List<AppInfo>> = combine(_apps, prefs.favorites) { apps, keys ->
        val byKey = apps.associateBy { it.key }
        keys.orEmpty().mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _mediaAccess = MutableStateFlow(SystemActions.hasMediaAccess(app))
    val mediaAccess: StateFlow<Boolean> = _mediaAccess.asStateFlow()

    private val _mic = MutableStateFlow(SystemActions.hasMic(app))
    val mic: StateFlow<Boolean> = _mic.asStateFlow()

    private val _isDefaultHome = MutableStateFlow(SystemActions.isDefaultHome(app))
    val isDefaultHome: StateFlow<Boolean> = _isDefaultHome.asStateFlow()

    /** Fires when the home button is pressed while the launcher is already showing. */
    private val _homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val homePressed = _homePressed.asSharedFlow()

    private var reloadJob: Job? = null
    private val packageCallback = repo.registerChanges { pkg ->
        repo.invalidate(pkg)
        scheduleReload()
    }

    init { scheduleReload(immediate = true) }

    /** Package events arrive in bursts during updates: coalesce them. */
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
        media.start()
    }

    fun onHomePressed() { _homePressed.tryEmit(Unit) }

    fun launch(app: AppInfo, bounds: Rect?, options: Bundle?) = repo.launch(app, bounds, options)
    fun openAppInfo(app: AppInfo) = repo.openAppInfo(app)
    fun uninstall(app: AppInfo) = repo.uninstall(app)

    fun toggleFavorite(app: AppInfo) {
        val keys = prefs.favorites.value.orEmpty()
        prefs.setFavorites(if (app.key in keys) keys - app.key else keys + app.key)
    }

    override fun onCleared() {
        repo.unregister(packageCallback)
        media.stop()
        bars.stop()
    }
}
