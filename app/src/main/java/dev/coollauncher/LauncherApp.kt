package dev.coollauncher

import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.view.View
import android.view.WindowInsetsController
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import dev.coollauncher.data.Search
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.media.Waiting
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.Place
import dev.coollauncher.system.QuietNight
import dev.coollauncher.system.SoftHaptics
import dev.coollauncher.system.Strain
import dev.coollauncher.system.SystemActions
import dev.coollauncher.system.Weather
import dev.coollauncher.system.WeatherNow
import dev.coollauncher.system.WhileVisible
import dev.coollauncher.system.neonModeFor
import dev.coollauncher.system.rememberPhoneState
import dev.coollauncher.ui.components.LocalShortcuts
import dev.coollauncher.ui.components.LocalWaiting
import dev.coollauncher.ui.components.id
import dev.coollauncher.ui.drawer.AppDrawer
import dev.coollauncher.ui.drawer.DrawerActions
import dev.coollauncher.ui.gestures.LocalLedger
import dev.coollauncher.ui.gestures.LongPressLedger
import dev.coollauncher.ui.gestures.drawerPull
import dev.coollauncher.ui.gestures.emptySpaceDoubleTap
import dev.coollauncher.ui.gestures.emptySpaceLongPress
import dev.coollauncher.ui.gestures.homeSwipes
import dev.coollauncher.ui.neon.EdgeFault
import dev.coollauncher.ui.neon.HomeStyle
import dev.coollauncher.ui.neon.LocalGlyphIcons
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.MusicCallbacks
import dev.coollauncher.ui.neon.MusicState
import dev.coollauncher.ui.neon.NeonHome
import dev.coollauncher.ui.neon.NeonSwipeReveal
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.ui.neon.PowerOffFx
import dev.coollauncher.ui.neon.TargetLock
import dev.coollauncher.ui.neon.neonTear
import dev.coollauncher.ui.neon.powerOffScale
import dev.coollauncher.ui.neon.powerOffTear
import dev.coollauncher.ui.neon.rememberHour
import java.time.LocalDate
import kotlinx.coroutines.delay

/** Back to front: home, the sideways swipe's sign, the drawer, then settings and sheets. */
@Composable
fun LauncherApp(vm: LauncherViewModel) {
    val view = LocalView.current
    val context = LocalContext.current
    val haptics = remember(view) { SoftHaptics(view) }
    val scope = rememberCoroutineScope()
    val ui = remember { LauncherUi(vm, context, view, scope) }
    AnswerAndroid(ui)
    WatchThePhone(ui)

    // The gauges and the city run on this; with the Auto palette it also picks the colours.
    val phone = rememberPhoneState()
    val hour = rememberHour()
    val mode by remember(hour) { derivedStateOf { neonModeFor(phone.value, hour) } }
    val ledger = remember { LongPressLedger() }
    NeonTheme(vm.prefs.accent.now(), mode) {
        val settle = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val motion = remember { HomeMotion(ui, scope, settle) }
        motion.density = LocalDensity.current.density
        CompositionLocalProvider(
            LocalHapticFeedback provides haptics, LocalLedger provides ledger, LocalGlyphIcons provides vm.prefs.glyphIcons.now(),
            LocalWaiting provides Waiting.apps.collectAsStateWithLifecycle().value, LocalShortcuts provides vm.shortcuts,
        ) {
            ComeAndGo(ui, motion)
            HomeBars(vm.prefs.hideNavBar.now(), motion.drawerOpen)
            val poweringOff by remember { derivedStateOf { ui.power.value > 0f } }
            if (poweringOff) Box(Modifier.fillMaxSize().background(Color.Black))
            // One detector over every layer, so a swipe that starts on a widget still counts.
            Box(
                Modifier.fillMaxSize().onSizeChanged(motion::resize)
                    .homeSwipes(motion.swipesOn, ledger, motion.swipe)
                    .drawerPull(motion.pullOn, motion.pullState, motion.pull)
                    .then(if (poweringOff) Modifier.poweredOff(ui) else Modifier),
            ) {
                HomeLayer(ui, motion, phone, ledger)
                for (right in listOf(true, false)) SwipeSign(vm, motion, right)
                if (rememberDrawerBuilt(ui, motion) || motion.drawerShown) DrawerLayer(ui, motion)
            }
            ui.lockTarget?.let { TargetLock(it, ui.lock.value) }
            if (poweringOff) PowerOffFx(ui.power.value)
            SettingsPage(ui, phone)
            OpenSheet(ui)
        }
    }
}

@Composable
private fun Modifier.poweredOff(ui: LauncherUi): Modifier = graphicsLayer {
    val t = ui.power.value
    val (sx, sy) = powerOffScale(t)
    scaleX = sx; scaleY = sy
    alpha = if (t > 0.62f) 0f else 1f
}.neonTear(LocalNeon.current) { powerOffTear(ui.power.value) }

/** Android's own permission and home app questions, and the one-time walk through the permissions. */
@Composable
private fun AnswerAndroid(ui: LauncherUi) {
    val vm = ui.vm
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onResume() }
    val home = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.onResume() }
    val contacts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ui.contactsOn = it; vm.prefs.contactsAsked.set(true) }
    // One question each, so an answer that arrives after a restart still knows which file it's for.
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { ui.writeBackup(it, forFriend = false) } }
    val setup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { ui.writeBackup(it, forFriend = true) } }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(ui::readBackup) }
    val context = LocalContext.current
    LaunchedEffect(ui) {
        ui.onSaveBackup = { backup.launch("cool-launcher-backup-${LocalDate.now()}.json") }
        ui.onSaveSetup = { setup.launch("cool-launcher-setup.json") }
        ui.onPickBackup = { restore.launch(arrayOf("*/*")) } // file apps disagree on what a .json is
        ui.onAskMic = { mic.launch(Manifest.permission.RECORD_AUDIO) }
        ui.onAskHome = { home.launch(SystemActions.askHome(context)) }
        ui.onAskContacts = { contacts.launch(Manifest.permission.READ_CONTACTS) }
        if (!vm.prefs.permissionsIntroShown.value) {
            delay(900)
            ui.sheet = Sheet.Permissions
            vm.prefs.permissionsIntroShown.set(true)
        }
    }
    val isHome = vm.isDefaultHome.collectAsStateWithLifecycle().value
    LaunchedEffect(isHome) {
        if (isHome) {
            vm.prefs.homeDeclined.set(false)
            if (ui.sheet == Sheet.LostHome) ui.sheet = null
        } else if (vm.prefs.permissionsIntroShown.value && !vm.prefs.homeDeclined.value) {
            delay(900)
            if (ui.sheet == null) ui.sheet = Sheet.LostHome
        }
    }
}

/** Waiting notifications and Do Not Disturb, listened to only while the launcher is in front. */
@Composable
private fun WatchThePhone(ui: LauncherUi) {
    val context = LocalContext.current
    val dots = ui.vm.prefs.dots.now() && ui.vm.mediaAccess.collectAsStateWithLifecycle().value
    LifecycleResumeEffect(dots) {
        ui.contactsOn = Search.canReadContacts(context)
        Waiting.watch(dots)
        if (!dots) Waiting.clear()
        onPauseOrDispose { Waiting.watch(false) }
    }
    LifecycleResumeEffect(Unit) {
        ui.quiet = QuietNight.isOn(context)
        val ear = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { ui.quiet = QuietNight.isOn(c) }
        }
        ContextCompat.registerReceiver(context, ear, IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { runCatching { context.unregisterReceiver(ear) } }
    }
    // Whoever picks the phone up next has to unlock the Vault again.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (ui.vm.prefs.vaultLock.value && ui.sheet == Sheet.Vault) ui.sheet = null }
}

/** The home key, back, and what happens each time home comes to the front. */
@Composable
private fun ComeAndGo(ui: LauncherUi, motion: HomeMotion) {
    LaunchedEffect(motion) { motion.finishStrayMoves() }
    LaunchedEffect(motion) {
        ui.vm.homePressed.collect {
            if (motion.drawer.value < 0.01f && !ui.settingsOpen) ui.bootKey++
            ui.settingsOpen = false
            ui.sheet = null
            if (motion.drawerShown) motion.homeClosedIt = true
            motion.moveDrawer(0f)
        }
    }
    BackHandler(enabled = motion.drawerOpen) { motion.moveDrawer(0f) }

    val resumed = rememberResumed()
    var wasResumed by remember { mutableStateOf(true) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(resumed) {
        // Leaving for an app drops focus from the drawer's search box, so the keyboard
        // doesn't pop back up when you return.
        if (!resumed) focus.clearFocus(force = true) else keyboard?.hide()
        // Coming back to home from an app replays the boot-in and glitch.
        if (resumed && !wasResumed && motion.drawer.value < 0.01f) ui.bootKey++
        wasResumed = resumed
    }
}

@Composable
private fun rememberResumed(): Boolean = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value.isAtLeast(Lifecycle.State.RESUMED)

/** The navigation bar can be hidden on the home screen only; apps keep their own. */
@Composable
private fun HomeBars(hideNav: Boolean, drawerOpen: Boolean) {
    val view = LocalView.current
    val window = (LocalContext.current as ComponentActivity).window
    DisposableEffect(hideNav, drawerOpen) {
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideNav) controller.hide(WindowInsetsCompat.Type.navigationBars()) else controller.show(WindowInsetsCompat.Type.navigationBars())
        // The status bar always stays, so the layout never jumps when it comes and goes.
        // Its icons are blanked instead: home shows battery and time itself. "Low profile"
        // tells the system bar to hide notification and status icons, and dark icons on the
        // dark sky hide what an OEM still draws. Only this window: other apps keep theirs.
        controller.show(WindowInsetsCompat.Type.statusBars())
        window.insetsController?.setSystemBarsAppearance(LOW_PROFILE_BARS, LOW_PROFILE_BARS)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LOW_PROFILE
        controller.isAppearanceLightStatusBars = true
        onDispose { }
    }
}

/** [WindowInsetsController]'s APPEARANCE_LOW_PROFILE_BARS, hidden in the SDK. */
private const val LOW_PROFILE_BARS = 1 shl 2

/** Home never shrinks (that showed bad corners behind the drawer): depth comes from the city's layers sliding. */
@Composable
private fun HomeLayer(ui: LauncherUi, motion: HomeMotion, phoneState: State<PhoneState>, ledger: LongPressLedger) {
    val vm = ui.vm
    val prefs = vm.prefs
    val context = LocalContext.current
    val phone by phoneState
    val shown = rememberResumed() && !motion.drawerShown && !ui.settingsOpen
    val sleeps = prefs.doubleTapSleep.now()

    val nowPlaying by vm.media.state.collectAsStateWithLifecycle()
    val mediaAccess by vm.mediaAccess.collectAsStateWithLifecycle()
    val music = remember(mediaAccess, nowPlaying) { if (!mediaAccess) MusicState.NoAccess else nowPlaying?.let { MusicState.Playing(it) } ?: MusicState.Idle }
    val musicCallbacks = remember {
        MusicCallbacks(
            onPlayPause = vm.media::playPause, onNext = vm.media::next, onPrevious = vm.media::previous,
            onOpenPlayer = vm.media::openPlayer, onSeek = vm.media::seekTo,
            onGrantAccess = ui::allowMedia, onOpenMusicApp = { SystemActions.openMusicApp(context) },
        )
    }
    // Tied to the lifecycle itself, so listening always ends the moment home is left.
    val listening = shown && nowPlaying?.isPlaying == true && vm.mic.collectAsStateWithLifecycle().value
    LifecycleResumeEffect(listening) {
        if (listening) vm.bars.start()
        onPauseOrDispose { vm.bars.stop() }
    }

    // Shizuku answers a moment after the launcher starts, so give it time before complaining.
    val shizuku by vm.shizuku.collectAsStateWithLifecycle()
    val edgeOn = prefs.edgeBar.now()
    val paused = prefs.edgePaused.now()
    val edgeFault by produceState<EdgeFault?>(null, paused, edgeOn, shizuku) {
        value = if (paused) EdgeFault.SwitchedOff else null
        if (edgeOn && shizuku == ShizukuState.NotRunning) { delay(5_000); value = EdgeFault.NoShizuku }
    }
    val place = prefs.weatherPlace.now()
    val apps by vm.visibleApps.collectAsStateWithLifecycle()
    val waitingIds = LocalWaiting.current
    val update by vm.update.collectAsStateWithLifecycle()

    Box(
        Modifier.fillMaxSize()
            .emptySpaceLongPress(ledger, enabled = !motion.drawerShown) { ui.settingsOpen = true }
            .emptySpaceDoubleTap(enabled = sleeps && !motion.drawerShown) { ui.sleepNow() },
    ) {
        NeonHome(
            style = HomeStyle(prefs.clock.now(), prefs.backdrop.now(), prefs.homeSigns.now(), prefs.monoIcons.now(), prefs.ads.now(), prefs.realWeather.now()),
            onFace = prefs.clock::set,
            music = music, bars = vm.bars, musicCallbacks = musicCallbacks,
            favorites = vm.favorites.collectAsStateWithLifecycle().value,
            onLaunch = ui::launch, onRemoveFavorite = vm::toggleFavorite, onAppInfo = vm::openAppInfo,
            shift = { motion.side.value.coerceIn(-1.2f, 1.2f) }, rise = { motion.drawer.value },
            alive = prefs.cityMotion.now() && shown && phone.strain != Strain.Stopped, shown = shown,
            bootKey = ui.bootKey,
            phone = phone,
            weather = rememberWeather(place), hasPlace = place.isNotBlank(), onPickPlace = { ui.sheet = Sheet.WeatherPlace },
            ramPurging = ui.purging, ramMessage = ui.purgeResult, onClearRam = ui::clearRam,
            onAd = ui::deliver, edge = edgeFault, update = update.waitingRelease?.version,
            quiet = ui.quiet, onLandmark = ui::toggleQuiet, onDoubleTap = { if (sleeps) ui.sleepNow() },
            waiting = remember(waitingIds, apps) { apps.filter { it.id in waitingIds }.distinctBy { it.id } },
            onNotifications = ui::openNotifications,
        )
    }
}

@Composable
private fun rememberWeather(encodedPlace: String): WeatherNow? {
    var weather by remember(encodedPlace) { mutableStateOf<WeatherNow?>(null) }
    WhileVisible(encodedPlace) {
        while (true) {
            weather = Weather.current(Place.decode(encodedPlace))
            delay(30 * 60_000L)
        }
    }
    return weather
}

/** The sign that swings out as you swipe sideways. */
@Composable
private fun BoxScope.SwipeSign(vm: LauncherViewModel, motion: HomeMotion, right: Boolean) {
    val slot = SwipeSlot.at(right, motion.sideY, motion.height)
    val apps by vm.swipeApps.collectAsStateWithLifecycle()
    val icons by vm.swipeIcons.collectAsStateWithLifecycle()
    val app = apps[slot] ?: apps[slot.top]
    NeonSwipeReveal(
        progress = { if (right) motion.side.value else -motion.side.value },
        fromLeft = right, anchorY = motion.sideY,
        label = app?.label ?: if (right) "Google" else "Stage Z-Tune",
        icon = if (app != null) icons[app.packageName] else if (right) icons[LauncherViewModel.GOOGLE_APP] else null,
        fallbackIcon = if (right) Icons.Rounded.DynamicFeed else Icons.Rounded.RocketLaunch,
        band = slot.band,
    )
}

/**
 * True once home has settled: the drawer is then built out of sight, so a swipe only has to move it.
 * It always opens as new, so one that was used is built again, and behind other apps there is none.
 */
@Composable
private fun rememberDrawerBuilt(ui: LauncherUi, motion: HomeMotion): Boolean {
    val resumed = rememberResumed()
    val loading = ui.vm.loading.collectAsStateWithLifecycle().value
    val focus = LocalFocusManager.current
    var built by remember { mutableStateOf(false) }
    // At once, not at the next frame: there is none until home comes back, which it has to do without this.
    LifecycleResumeEffect(Unit) { onPauseOrDispose { built = false } }
    LaunchedEffect(motion.drawerShown, resumed, loading, built) {
        if (motion.drawerShown) { built = true; return@LaunchedEffect }
        focus.clearFocus() // from the search box, or its cursor would blink on unseen
        if (motion.homeClosedIt || !motion.pullState.fresh()) built = false
        motion.homeClosedIt = false
        if (resumed && !loading) { delay(SETTLE_MS); built = true }
    }
    return built
}

/** Long enough for the lights of a homecoming to be mostly on. */
private const val SETTLE_MS = 700L

/** The drawer rises with your finger, torn on the way, and glitches once more as it lands. */
@Composable
private fun DrawerLayer(ui: LauncherUi, motion: HomeMotion) {
    val vm = ui.vm
    val prefs = vm.prefs
    val context = LocalContext.current
    val colors = LocalNeon.current
    val burst = remember { Animatable(0f) }
    LaunchedEffect(motion.drawerOpen) { if (motion.drawerOpen) { burst.snapTo(0.8f); burst.animateTo(0f, tween(420)) } }
    val offerContacts = !ui.contactsOn && !prefs.contactsAsked.now()
    val actions = remember(offerContacts) {
        DrawerActions(
            onLaunch = ui::launch,
            onToggleFavorite = vm::toggleFavorite, onAppInfo = vm::openAppInfo, onUninstall = vm::uninstall, onHide = vm::hide,
            onMoveToGroup = { ui.sheet = Sheet.Move(it) }, onRenameGroup = { ui.sheet = Sheet.Rename(it) },
            onSearchStore = { SystemActions.searchStore(context, it) },
            onShowHidden = ui::openVault, onMode = prefs.drawerMode::set, onOpenSettings = { ui.settingsOpen = true },
            onSearchWeb = { SystemActions.searchWeb(context, it) }, onCopy = { SystemActions.copy(context, it) },
            people = { Search.people(context, it) },
            onCall = { SystemActions.start(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", it.number, null))) },
            onText = { SystemActions.start(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", it.number, null))) },
            onOfferContacts = if (offerContacts) ({ ui.onAskContacts() }) else null,
        )
    }
    // A full-screen dark tint, edge to edge, so no wallpaper shows around home while the drawer rises.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = (motion.drawer.value * 1.3f).coerceIn(0f, 0.88f) }.drawBehind { drawRect(colors.bg) })
    // The motion lives on this box, so following your finger never rebuilds what's in it.
    Box(
        // Built ahead, it waits off to the side, where touches and screen readers can't find it.
        (if (motion.drawerShown) Modifier else Modifier.clearAndSetSemantics {})
            .graphicsLayer {
                translationX = if (motion.drawerShown) 0f else motion.height * 2f
                translationY = (1f - motion.drawer.value) * motion.height * 0.35f
                alpha = (motion.drawer.value * 1.6f).coerceIn(0f, 1f)
            }
            .neonTear(colors, hold = { motion.drawer.value < 0.5f }) { motion.drawer.value.let { d -> maxOf(4f * d * (1f - d), burst.value) } },
    ) {
        val pinned by vm.favorites.collectAsStateWithLifecycle()
        AppDrawer(
            apps = vm.visibleApps.collectAsStateWithLifecycle().value,
            groups = vm.groups.collectAsStateWithLifecycle().value,
            mode = prefs.drawerMode.now(),
            loading = vm.loading.collectAsStateWithLifecycle().value,
            favoriteKeys = remember(pinned) { pinned.mapTo(HashSet()) { it.key } }, pinned = pinned,
            mono = prefs.monoIcons.now(),
            pullState = motion.pullState,
            actions = actions,
        )
    }
}
