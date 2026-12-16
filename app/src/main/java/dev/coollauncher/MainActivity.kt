package dev.coollauncher

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import dev.coollauncher.system.SystemActions
import dev.coollauncher.ui.components.launchOptions
import dev.coollauncher.ui.drawer.AppDrawer
import dev.coollauncher.ui.home.HomeContent
import dev.coollauncher.ui.music.MusicState
import dev.coollauncher.ui.music.MusicWidget
import dev.coollauncher.ui.settings.SettingsActions
import dev.coollauncher.ui.settings.SettingsSheet
import dev.coollauncher.ui.settings.SettingsState
import dev.coollauncher.ui.theme.LauncherTheme
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent { LauncherApp(vm) }
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHomePressed()
    }

    @Deprecated("Home screens ignore back at the root.")
    override fun onBackPressed() = Unit
}

@Composable
private fun LauncherApp(vm: LauncherViewModel) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current

    val palette by vm.prefs.palette.collectAsStateWithLifecycle()
    val clockStyle by vm.prefs.clockStyle.collectAsStateWithLifecycle()
    val themed by vm.prefs.themedIcons.collectAsStateWithLifecycle()
    val hideNav by vm.prefs.hideNavBar.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val favoriteKeys = remember(favorites) { favorites.mapTo(HashSet()) { it.key } }
    val nowPlaying by vm.media.state.collectAsStateWithLifecycle()
    val mediaAccess by vm.mediaAccess.collectAsStateWithLifecycle()
    val mic by vm.mic.collectAsStateWithLifecycle()
    val isDefaultHome by vm.isDefaultHome.collectAsStateWithLifecycle()

    var drawerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.homePressed.collect { drawerOpen = false; settingsOpen = false } }
    BackHandler(enabled = drawerOpen) { drawerOpen = false }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onResume() }
    val homeRoleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.onResume() }

    // The navigation bar can be hidden on the home screen only; apps keep their own.
    DisposableEffect(hideNav, drawerOpen) {
        val window = (context as ComponentActivity).window
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideNav && !drawerOpen) controller.hide(WindowInsetsCompat.Type.navigationBars())
        else controller.show(WindowInsetsCompat.Type.navigationBars())
        onDispose { }
    }

    // Visualizer runs only while the home screen is in front and music is playing.
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    val playing = nowPlaying?.isPlaying == true
    DisposableEffect(resumed, playing, mic, drawerOpen) {
        if (resumed && playing && mic && !drawerOpen) vm.bars.start()
        onDispose { vm.bars.stop() }
    }

    val launch: (dev.coollauncher.data.AppInfo, androidx.compose.ui.geometry.Rect?) -> Unit = { app, bounds ->
        val (rect, opts) = launchOptions(view, bounds)
        vm.launch(app, rect, opts)
    }

    LauncherTheme(palette) {
        val swipePx = with(LocalDensity.current) { 64.dp.toPx() }
        val longPressMs = LocalViewConfiguration.current.longPressTimeoutMillis
        var dragY by remember { mutableFloatStateOf(0f) }

        Box(
            Modifier
                .fillMaxSize()
                // Swipe up: all apps. Swipe down: notifications.
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onDragEnd = {
                            when {
                                dragY < -swipePx -> drawerOpen = true
                                dragY > swipePx -> SystemActions.expandNotifications(context)
                            }
                            dragY = 0f
                        },
                        onDragCancel = { dragY = 0f },
                    ) { change, dy -> dragY += dy; change.consume() }
                }
                // Long-press on empty space: settings. Children that handle the touch win.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val released = withTimeoutOrNull(longPressMs) {
                            var up = false
                            while (!up) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed || c.isConsumed) up = true
                                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) up = true
                            }
                            true
                        }
                        if (released == null) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            settingsOpen = true
                        }
                    }
                },
        ) {
            HomeContent(
                clockStyle = clockStyle,
                onClockStyle = vm.prefs::setClockStyle,
                onClockTap = { SystemActions.openAlarms(context) },
                music = {
                    val state = when {
                        !mediaAccess -> MusicState.NoAccess
                        nowPlaying == null -> MusicState.Idle
                        else -> MusicState.Playing(nowPlaying!!)
                    }
                    MusicWidget(
                        state = state,
                        bars = vm.bars,
                        onPlayPause = vm.media::playPause,
                        onNext = vm.media::next,
                        onPrevious = vm.media::previous,
                        onOpenPlayer = vm.media::openPlayer,
                        onGrantAccess = { SystemActions.openMediaAccessSettings(context) },
                        onOpenAppInfo = { SystemActions.openOwnAppInfo(context) },
                        onOpenMusicApp = { SystemActions.openMusicApp(context) },
                    )
                },
                favorites = favorites,
                themed = themed,
                onLaunch = launch,
                onRemoveFavorite = vm::toggleFavorite,
                onAppInfo = vm::openAppInfo,
                onOpenDrawer = { drawerOpen = true },
            )

            AnimatedVisibility(
                visible = drawerOpen,
                enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it / 3 } +
                    fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                exit = slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it / 3 } +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
            ) {
                AppDrawer(
                    apps = apps,
                    loading = loading,
                    themed = themed,
                    favoriteKeys = favoriteKeys,
                    onLaunch = { app, bounds -> launch(app, bounds) },
                    onToggleFavorite = vm::toggleFavorite,
                    onAppInfo = vm::openAppInfo,
                    onUninstall = vm::uninstall,
                    onSearchStore = { SystemActions.searchStore(context, it) },
                    onClose = { drawerOpen = false },
                )
            }

            if (settingsOpen) {
                SettingsSheet(
                    state = SettingsState(clockStyle, palette, themed, hideNav, mediaAccess, mic, isDefaultHome),
                    actions = SettingsActions(
                        onClockStyle = vm.prefs::setClockStyle,
                        onPalette = vm.prefs::setPalette,
                        onThemedIcons = vm.prefs::setThemedIcons,
                        onHideNavBar = vm.prefs::setHideNavBar,
                        onGrantMedia = { SystemActions.openMediaAccessSettings(context) },
                        onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onSetDefaultHome = { homeRoleLauncher.launch(SystemActions.homeRoleIntent(context)) },
                        onWallpaper = { SystemActions.pickWallpaper(context) },
                    ),
                    onDismiss = { settingsOpen = false },
                )
            }
        }
    }
}
