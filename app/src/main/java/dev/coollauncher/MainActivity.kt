package dev.coollauncher

import androidx.compose.runtime.snapshotFlow
import dev.coollauncher.ui.gestures.DrawerPullHandler
import dev.coollauncher.ui.gestures.DrawerPullState
import dev.coollauncher.ui.gestures.drawerPull
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.data.Accent
import dev.coollauncher.ui.gestures.LocalLedger
import dev.coollauncher.ui.neon.MusicCallbacks
import dev.coollauncher.ui.neon.NeonHome
import dev.coollauncher.ui.neon.HomeStyle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import dev.coollauncher.ui.neon.NeonTheme
import dev.coollauncher.ui.settings.Need
import dev.coollauncher.ui.settings.PermissionCallbacks
import dev.coollauncher.ui.settings.PermissionsSheet
import dev.coollauncher.ui.settings.permissionItems
import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import dev.coollauncher.data.AppInfo
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import dev.coollauncher.system.HighRefresh
import dev.coollauncher.system.SystemActions
import dev.coollauncher.ui.components.launchOptions
import dev.coollauncher.ui.drawer.AppDrawer
import dev.coollauncher.ui.drawer.AppPickerDialog
import dev.coollauncher.ui.drawer.DrawerActions
import dev.coollauncher.ui.components.LocalShortcuts
import dev.coollauncher.ui.components.LocalWaiting
import dev.coollauncher.ui.components.id
import dev.coollauncher.ui.drawer.HiddenAppsSheet
import dev.coollauncher.ui.drawer.MoveToGroupDialog
import dev.coollauncher.ui.drawer.RenameGroupDialog
import dev.coollauncher.ui.gestures.HomeSwipeHandler
import dev.coollauncher.ui.gestures.LongPressLedger
import dev.coollauncher.ui.gestures.emptySpaceLongPress
import dev.coollauncher.ui.gestures.emptySpaceDoubleTap
import androidx.compose.foundation.background
import kotlinx.coroutines.withContext
import dev.coollauncher.ui.gestures.homeSwipes
import dev.coollauncher.ui.neon.NeonSwipeReveal
import dev.coollauncher.ui.neon.Ad
import dev.coollauncher.ui.neon.AdTap
import dev.coollauncher.ui.neon.EdgeFault
import dev.coollauncher.ui.neon.NeonMode
import dev.coollauncher.ui.neon.LocalGlyphIcons
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.neonTear
import dev.coollauncher.ui.neon.TargetLock
import dev.coollauncher.ui.neon.TARGET_LOCK_MS
import dev.coollauncher.system.Weather
import dev.coollauncher.system.RamCleaner
import dev.coollauncher.system.WeatherNow
import dev.coollauncher.system.neonModeFor
import dev.coollauncher.system.rememberPhoneState
import dev.coollauncher.ui.neon.rememberNow
import dev.coollauncher.ui.neon.MusicState
import dev.coollauncher.ui.settings.SettingsActions
import dev.coollauncher.ui.settings.SettingsScreen
import dev.coollauncher.ui.settings.SettingsState
import dev.coollauncher.update.UpdateState
import dev.coollauncher.update.Updater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        HighRefresh.apply(this)
        setContent { LauncherApp(vm) }
        // Game mode: if a game starts while the launcher is in the background, close its screen
        // so its UI, images and timers don't compete with the game. Home rebuilds it.
        lifecycleScope.launch {
            dev.coollauncher.edge.GameMode.active.collect { on ->
                if (on && !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        HighRefresh.apply(this)
        dev.coollauncher.edge.EdgeBarService.homeInFront = true
        dev.coollauncher.system.QuietNight.endIfMorning(this)
        vm.onResume()
    }

    override fun onPause() {
        super.onPause()
        // Lets the edge bar tell "I'm on the home screen" from "I'm in an app".
        dev.coollauncher.edge.EdgeBarService.homeInFront = false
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
    val scope = rememberCoroutineScope()
    SideEffect { HighRefresh.requestOnView(view) }

    val hideNav by vm.prefs.hideNavBar.collectAsStateWithLifecycle()
    val drawerMode by vm.prefs.drawerMode.collectAsStateWithLifecycle()
    val edgeEnabled by vm.prefs.edgeBarEnabled.collectAsStateWithLifecycle()
    val edgeHandle by vm.prefs.edgeHandle.collectAsStateWithLifecycle()
    val visibleApps by vm.visibleApps.collectAsStateWithLifecycle()
    val hiddenApps by vm.hiddenApps.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val favoriteKeys = remember(favorites) { favorites.mapTo(HashSet()) { it.key } }
    val nowPlaying by vm.media.state.collectAsStateWithLifecycle()
    val mediaAccess by vm.mediaAccess.collectAsStateWithLifecycle()
    val mic by vm.mic.collectAsStateWithLifecycle()
    val isDefaultHome by vm.isDefaultHome.collectAsStateWithLifecycle()
    val swipeApps by vm.swipeApps.collectAsStateWithLifecycle()
    val googleApp by vm.googleApp.collectAsStateWithLifecycle()
    val unlockFx by vm.prefs.unlockFx.collectAsStateWithLifecycle()
    val gameMode by vm.prefs.gameMode.collectAsStateWithLifecycle()
    val doubleTapSleep by vm.prefs.doubleTapSleep.collectAsStateWithLifecycle()
    // 0..1 while the "jack out" power-off animation plays, before the screen turns off.
    val powerT = remember { Animatable(0f) }
    val shizuku by vm.shizuku.collectAsStateWithLifecycle()
    val edgeService by vm.edgeService.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val accent by vm.prefs.accent.collectAsStateWithLifecycle()
    val backdrop by vm.prefs.backdrop.collectAsStateWithLifecycle()
    val ads by vm.prefs.ads.collectAsStateWithLifecycle()
    val cityMotion by vm.prefs.cityMotion.collectAsStateWithLifecycle()
    val realWeather by vm.prefs.realWeather.collectAsStateWithLifecycle()
    val neonClock by vm.prefs.neonClock.collectAsStateWithLifecycle()
    val monoIcons by vm.prefs.monochromeIcons.collectAsStateWithLifecycle()
    val permIntroShown by vm.prefs.permissionsIntroShown.collectAsStateWithLifecycle()
    val edgeBackLeft by vm.prefs.edgeBackLeft.collectAsStateWithLifecycle()

    // 0 = home, 1 = drawer fully open. Follows the finger while you drag.
    val drawer = remember { Animatable(0f) }
    // Sideways swipe: + toward the Google feed (finger moves right), - toward Z-Tune.
    val side = remember { Animatable(0f) }
    var sideAnchorY by remember { mutableFloatStateOf(0f) }

    var settingsOpen by remember { mutableStateOf(false) }
    var hiddenOpen by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<AppInfo?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var pickingSwipe by remember { mutableStateOf<SwipeSlot?>(null) }
    var permissionsOpen by remember { mutableStateOf(false) }
    var bootKey by remember { mutableIntStateOf(0) }
    val ledger = remember { LongPressLedger() }

    val drawerVisible = drawer.value > 0.001f || drawer.targetValue > 0f
    val drawerOpen = drawer.targetValue >= 1f

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onResume() }
    val homeRoleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.onResume() }

    // Tapping an app plays the target lock first, then the app fades in over the frame.
    var lockTarget by remember { mutableStateOf<Rect?>(null) }
    val lockT = remember { Animatable(0f) }
    val launch: (AppInfo, Rect?) -> Unit = { app, bounds ->
        val (rect, opts) = launchOptions(view, bounds)
        if (bounds != null && lockTarget == null) {
            scope.launch {
                lockTarget = bounds
                lockT.snapTo(0f)
                lockT.animateTo(1f, tween(TARGET_LOCK_MS, easing = LinearEasing))
                val fade = android.app.ActivityOptions.makeCustomAnimation(context, android.R.anim.fade_in, android.R.anim.fade_out).toBundle()
                vm.launch(app, rect, fade)
                delay(700)
                lockTarget = null
            }
        } else {
            vm.launch(app, rect, opts)
        }
    }

    var ramPurging by remember { mutableStateOf(false) }
    var ramMessage by remember { mutableStateOf<String?>(null) }
    var weather by remember { mutableStateOf<WeatherNow?>(null) }
    val weatherPlace by vm.prefs.weatherPlace.collectAsStateWithLifecycle()
    val purgeKeep by vm.prefs.purgeKeep.collectAsStateWithLifecycle()
    val purgeForce by vm.prefs.purgeForce.collectAsStateWithLifecycle()
    var placeOpen by remember { mutableStateOf(false) }
    val gameOn by vm.prefs.gameOn.collectAsStateWithLifecycle()
    val gameOff by vm.prefs.gameOff.collectAsStateWithLifecycle()
    var gameAppsOpen by remember { mutableStateOf(false) }
    val vaultLock by vm.prefs.vaultLock.collectAsStateWithLifecycle()
    val dots by vm.prefs.dots.collectAsStateWithLifecycle()
    val contactsAsked by vm.prefs.contactsAsked.collectAsStateWithLifecycle()
    var contactsOn by remember { mutableStateOf(dev.coollauncher.data.Search.canReadContacts(context)) }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { contactsOn = it; vm.prefs.setContactsAsked() }
    val waitingIds by dev.coollauncher.media.Waiting.apps.collectAsStateWithLifecycle()
    // Look for waiting notifications only while the launcher is in front.
    androidx.lifecycle.compose.LifecycleResumeEffect(dots, mediaAccess) {
        contactsOn = dev.coollauncher.data.Search.canReadContacts(context)
        dev.coollauncher.media.Waiting.watch(dots && mediaAccess)
        if (!dots || !mediaAccess) dev.coollauncher.media.Waiting.clear()
        onPauseOrDispose { dev.coollauncher.media.Waiting.watch(false) }
    }
    // Do Not Disturb, however it was turned on. Listened to only while home is in front.
    var quiet by remember { mutableStateOf(dev.coollauncher.system.QuietNight.isOn(context)) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        quiet = dev.coollauncher.system.QuietNight.isOn(context)
        val ear = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: Intent) { quiet = dev.coollauncher.system.QuietNight.isOn(c) }
        }
        androidx.core.content.ContextCompat.registerReceiver(context, ear, android.content.IntentFilter(android.app.NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { runCatching { context.unregisterReceiver(ear) } }
    }
    val openVault: () -> Unit = { if (vaultLock) dev.coollauncher.system.VaultLock.ask(context, "Unlock to see your hidden apps") { hiddenOpen = true } else hiddenOpen = true }
    // Whoever picks the phone up next has to unlock it again.
    androidx.lifecycle.compose.LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (vaultLock) hiddenOpen = false }
    // Lists in settings would give the Vault away, so its apps stay out of them while it's locked.
    val listedApps = if (vaultLock) visibleApps else visibleApps + hiddenApps
    val edgePaused by vm.prefs.edgePaused.collectAsStateWithLifecycle()
    val foodApp by vm.prefs.foodApp.collectAsStateWithLifecycle()
    var foodOpen by remember { mutableStateOf(false) }
    // Package to when it was last used; null while the list is closed.
    var unused by remember { mutableStateOf<Map<String, Long>?>(null) }
    var purgeRulesOpen by remember { mutableStateOf(false) }
    var edgeLogTick by remember { mutableStateOf(0) }
    val permissionCallbacks = PermissionCallbacks(
        onSetDefaultHome = { homeRoleLauncher.launch(SystemActions.homeRoleIntent(context)) },
        onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
        onShizuku = {
            when (shizuku) {
                ShizukuState.NeedsPermission -> ShizukuTasks.requestPermission()
                ShizukuState.NotRunning -> context.packageManager.getLaunchIntentForPackage(ShizukuTasks.SHIZUKU_PACKAGE)
                    ?.let { SystemActions.start(context, it) }
                ShizukuState.NotInstalled -> if (!SystemActions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ShizukuTasks.SHIZUKU_PACKAGE}")))) {
                    SystemActions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
                }
                ShizukuState.Ready -> Unit
            }
        },
    )
    // First run: walk through the permissions once.
    LaunchedEffect(permIntroShown) {
        if (!permIntroShown) {
            delay(900)
            permissionsOpen = true
            vm.prefs.setPermissionsIntroShown()
        }
    }

    // Telemetry for the gauges and the city; with the Auto palette it also picks the colours.
    val phone by rememberPhoneState()
    val neonMode = neonModeFor(phone, dev.coollauncher.ui.neon.rememberHour())
    val quickhacks by vm.prefs.quickhacks.collectAsStateWithLifecycle()
    val glyphIcons by vm.prefs.glyphIcons.collectAsStateWithLifecycle()
    LaunchedEffect(weatherPlace) { weather = null }
    dev.coollauncher.system.WhileVisible(weatherPlace) {
        val place = dev.coollauncher.system.Place.decode(weatherPlace)
        while (true) {
            weather = Weather.current(place)
            delay(30 * 60_000L)
        }
    }

    NeonTheme(accent, neonMode) {
    CompositionLocalProvider(LocalLedger provides ledger, LocalGlyphIcons provides glyphIcons, LocalWaiting provides waitingIds, LocalShortcuts provides vm.shortcuts) {
        val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val heightPx = with(density) { maxHeight.toPx() }
            val widthPx = with(density) { maxWidth.toPx() }
            val dragRange = heightPx * 0.55f
            val sideRange = widthPx * 0.32f
            val flick = with(density) { 650.dp.toPx() }

            fun animateDrawer(target: Float, velocityPx: Float = 0f) = scope.launch {
                drawer.animateTo(target, spring(dampingRatio = 0.86f, stiffness = 380f), initialVelocity = velocityPx / dragRange)
            }

            fun openSide(forward: Boolean) {
                val slot = SwipeSlot.at(forward, sideAnchorY, heightPx)
                val target = swipeApps[slot] ?: swipeApps[slot.top]
                scope.launch {
                    side.animateTo(sign(side.value) * 1.6f, tween(260))
                    if (target != null) {
                        launch(target, null)
                    } else if (forward) {
                        val intent = context.packageManager.getLaunchIntentForPackage(LauncherViewModel.GOOGLE_APP)
                        if (intent == null || !SystemActions.start(context, intent)) {
                            SystemActions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
                        }
                    } else {
                        Toast.makeText(context, "Stage Z-Tune isn't installed. Choose an app for this swipe.", Toast.LENGTH_LONG).show()
                        pickingSwipe = slot
                    }
                    delay(450)
                    side.snapTo(0f)
                }
            }

            // Pull the open drawer down to close it. Measured on a parent that doesn't move.
            val pullState = remember { DrawerPullState() }
            var pullStart by remember { mutableFloatStateOf(1f) }
            var pulling by remember { mutableStateOf(false) }
            var homeDragging by remember { mutableStateOf(false) }
            val pullEnabled = rememberUpdatedState(drawer.targetValue >= 0.99f && !settingsOpen && !hiddenOpen && !permissionsOpen)
            val pullHandler = rememberUpdatedState(object : DrawerPullHandler {
                override fun onPull(dy: Float) {
                    if (!pulling) { pulling = true; pullStart = drawer.value }
                    scope.launch { drawer.snapTo((pullStart - dy / dragRange).coerceIn(0f, 1f)) }
                }
                override fun onRelease(vy: Float) {
                    pulling = false
                    val close = vy > flick * 0.6f || (drawer.value < 0.8f && vy > -flick)
                    animateDrawer(if (close) 0f else 1f, -vy)
                }
            })
            // Safety net: if the drawer ever rests between open and closed with no finger on it, finish the move.
            LaunchedEffect(Unit) {
                snapshotFlow { Triple(drawer.value, drawer.isRunning, pulling || homeDragging) }.collect { (v, running, finger) ->
                    if (!running && !finger && v > 0.001f && v < 0.999f) {
                        delay(250)
                        if (!drawer.isRunning && !pulling && !homeDragging && drawer.value > 0.001f && drawer.value < 0.999f) {
                            animateDrawer(if (drawer.value > 0.5f) 1f else 0f)
                        }
                    }
                }
            }

            val swipesEnabled = rememberUpdatedState(
                drawer.targetValue == 0f && drawer.value < 0.02f && !settingsOpen && !hiddenOpen && !permissionsOpen,
            )
            val handler = rememberUpdatedState(object : HomeSwipeHandler {
                var crossed = false
                var pulledShade = false
                override fun onVerticalDrag(dy: Float) {
                    homeDragging = true
                    if (dy < 0) scope.launch { drawer.snapTo((-dy / dragRange).coerceIn(0f, 1f)) }
                    else if (!pulledShade && dy > with(density) { 72.dp.toPx() }) {
                        pulledShade = true
                        SystemActions.expandNotifications(context)
                    }
                }
                override fun onVerticalEnd(dy: Float, vy: Float) {
                    homeDragging = false
                    val pulled = pulledShade
                    pulledShade = false
                    if (dy > 0) {
                        if (!pulled && (dy > with(density) { 28.dp.toPx() } || vy > flick)) SystemActions.expandNotifications(context)
                        animateDrawer(0f)
                        return
                    }
                    val open = vy < -flick || (drawer.value > 0.28f && vy < flick)
                    animateDrawer(if (open) 1f else 0f, vy * -1f)
                }
                override fun onHorizontalStart(anchorY: Float) { sideAnchorY = anchorY; crossed = false }
                override fun onHorizontalDrag(dx: Float) {
                    val raw = dx / sideRange
                    // Resist past the trigger point so it feels like pulling a spring.
                    val p = if (abs(raw) <= 1f) raw else sign(raw) * (1f + (abs(raw) - 1f) * 0.25f)
                    scope.launch { side.snapTo(p) }
                    val nowCrossed = abs(p) >= 1f
                    if (nowCrossed != crossed) {
                        crossed = nowCrossed
                        haptics.performHapticFeedback(if (nowCrossed) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentFrequentTick)
                    }
                }
                override fun onHorizontalEnd(dx: Float, vx: Float) {
                    val p = side.value
                    val go = abs(p) >= 1f || (abs(vx) > flick * 1.4f && abs(p) > 0.3f && sign(vx) == sign(p))
                    if (go) openSide(forward = p > 0) else scope.launch { side.animateTo(0f, spatial) }
                }
            })

            LaunchedEffect(Unit) {
                vm.homePressed.collect {
                    if (drawer.value < 0.01f && !settingsOpen) bootKey++
                    settingsOpen = false
                    permissionsOpen = false
                    hiddenOpen = false
                    animateDrawer(0f)
                }
            }
            BackHandler(enabled = drawerOpen) { animateDrawer(0f) }

            // The navigation bar can be hidden on the home screen only; apps keep their own.
            DisposableEffect(hideNav, drawerOpen) {
                val window = (context as ComponentActivity).window
                val controller = WindowCompat.getInsetsController(window, view)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (hideNav) controller.hide(WindowInsetsCompat.Type.navigationBars())
                else controller.show(WindowInsetsCompat.Type.navigationBars())
                // The status bar always stays, so the layout never jumps when it comes and goes.
                // Its icons are blanked instead: home shows battery and time itself. "Low profile"
                // tells the system bar to hide notification and status icons, and dark icons on the
                // dark sky hide what an OEM still draws. Only this window: other apps keep theirs.
                controller.show(WindowInsetsCompat.Type.statusBars())
                val lowProfile = 1 shl 2 // WindowInsetsController.APPEARANCE_LOW_PROFILE_BARS (hidden in the SDK)
                window.insetsController?.setSystemBarsAppearance(lowProfile, lowProfile)
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or android.view.View.SYSTEM_UI_FLAG_LOW_PROFILE
                controller.isAppearanceLightStatusBars = true
                onDispose { }
            }

            // Visualizer runs only while the home screen is in front and music is playing.
            val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
            val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
            // Coming back to the home screen from an app replays the boot-in and glitch.
            var wasResumed by remember { mutableStateOf(true) }
            val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
            val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
            LaunchedEffect(resumed) {
                // Leaving for an app drops focus from the drawer's search box, so the keyboard
                // doesn't pop back up when you return.
                if (!resumed) focusManager.clearFocus(force = true)
                else keyboard?.hide()
                if (resumed && !wasResumed && drawer.value < 0.01f) bootKey++
                wasResumed = resumed
            }
            val homeShown = resumed && !drawerVisible && !settingsOpen
            val homeAlive = cityMotion && homeShown && phone.strain != dev.coollauncher.system.Strain.Stopped
            val playing = nowPlaying?.isPlaying == true
            // Tied to the lifecycle itself, so listening always ends the moment home is left.
            androidx.lifecycle.compose.LifecycleResumeEffect(playing, mic, homeShown) {
                if (playing && mic && homeShown) vm.bars.start()
                onPauseOrDispose { vm.bars.stop() }
            }

            // Double tap on empty space: play "jack out", then turn the screen off through Shizuku.
            fun sleepNow() {
                if (powerT.isRunning) return
                if (shizuku != ShizukuState.Ready) {
                    Toast.makeText(context, "Double tap to sleep needs Shizuku running", Toast.LENGTH_SHORT).show()
                    return
                }
                scope.launch {
                    when (unlockFx) {
                        dev.coollauncher.data.UnlockFx.Off -> Unit
                        dev.coollauncher.data.UnlockFx.Subtle -> powerT.animateTo(1f, tween(560, easing = LinearEasing))
                        dev.coollauncher.data.UnlockFx.Full -> powerT.animateTo(1f, tween(820, easing = LinearEasing))
                    }
                    withContext(kotlinx.coroutines.Dispatchers.IO) { ShizukuTasks.pressKey(223) } // KEYCODE_SLEEP
                    delay(700)
                    powerT.snapTo(0f)
                }
            }
            // Shizuku answers a moment after the launcher starts, so give it time before complaining.
            val edgeFault by produceState<EdgeFault?>(null, edgePaused, edgeEnabled, shizuku) {
                value = if (edgePaused) EdgeFault.SwitchedOff else null
                if (edgeEnabled && shizuku == ShizukuState.NotRunning) { delay(5_000); value = EdgeFault.NoShizuku }
            }
            val waitingUpdate = when (val u = update) {
                is UpdateState.Available -> u.release
                is UpdateState.NeedsPermission -> u.release
                else -> null
            }
            // What the holograms sell, delivered. RAM is handled by home itself.
            suspend fun deliver(ad: Ad): Ad? {
                val place = dev.coollauncher.system.Place.decode(weatherPlace)
                val io = kotlinx.coroutines.Dispatchers.IO
                when (ad.tap) {
                    AdTap.BatterySaver -> SystemActions.start(context, Intent(android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS))
                    AdTap.EdgeOn -> if (!dev.coollauncher.edge.EdgeSwitch.set(context, true)) dev.coollauncher.system.Permissions.openOverlay(context)
                    AdTap.Shizuku -> permissionCallbacks.onShizuku()
                    AdTap.Update -> waitingUpdate?.let { rel ->
                        if (!dev.coollauncher.system.Permissions.canInstallUpdates(context)) Updater.openInstallPermission(context)
                        else {
                            vm.installUpdate(rel).join()
                            (Updater.state.value as? UpdateState.Failed)?.let { return Ad("SURGERY FAILED", it.message, "失敗", 1, brand = ad.brand) }
                            return dev.coollauncher.ui.neon.waiting(AdTap.Update)
                        }
                    }
                    AdTap.Forecast -> if (place == null) placeOpen = true else return dev.coollauncher.ui.neon.forecastAd(Weather.forecast(place))
                    AdTap.Air -> if (place == null) placeOpen = true else return dev.coollauncher.ui.neon.airAd(Weather.air(place))
                    AdTap.ScreenTime -> if (!dev.coollauncher.system.Permissions.hasUsageAccess(context)) dev.coollauncher.system.Permissions.openUsageAccess(context) else {
                        val day = withContext(io) { dev.coollauncher.system.AppUsage.today(context) }
                        // Only apps you'd recognise; the system's own screens still count towards the total.
                        val names = (visibleApps + hiddenApps).associate { it.packageName to it.label } - hiddenApps.map { it.packageName }.toSet()
                        val top = day.entries.filter { it.key in names && it.value >= 60_000L }.sortedByDescending { it.value }.take(3).map { names.getValue(it.key) to it.value }
                        return dev.coollauncher.ui.neon.screenTimeAd(day.values.sum(), top)
                    }
                    AdTap.Unused -> if (!dev.coollauncher.system.Permissions.hasUsageAccess(context)) dev.coollauncher.system.Permissions.openUsageAccess(context) else {
                        val found = withContext(io) { dev.coollauncher.system.AppUsage.unused(context, visibleApps.map { it.packageName }) }
                        if (found.isEmpty()) return Ad("YOU USE IT ALL", "Every app you installed was opened this month.", "全部", 7, brand = ad.brand)
                        unused = found
                    }
                    AdTap.Sleep -> if (dev.coollauncher.system.QuietNight.start(context)) {
                        // Holograms are off from here on, so a toast has to say it.
                        Toast.makeText(context, "Do Not Disturb until you unlock after 6 AM", Toast.LENGTH_SHORT).show()
                        if (shizuku == ShizukuState.Ready) sleepNow()
                    }
                    AdTap.Alarms -> SystemActions.openAlarms(context)
                    AdTap.Food -> (visibleApps + hiddenApps).firstOrNull { it.packageName == foodApp }?.let { launch(it, null) } ?: run { foodOpen = true }
                    AdTap.NextSong -> vm.media.next()
                    AdTap.Next, AdTap.ClearRam, AdTap.CoolDown -> Unit
                }
                return null
            }
            val pt = powerT.value
            if (pt > 0f) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black))

            // One detector over every layer, so a swipe that starts on a widget still counts.
            Box(
                Modifier
                    .fillMaxSize()
                    .homeSwipes(swipesEnabled, ledger, handler)
                    .drawerPull(pullEnabled, pullState, pullHandler)
                    .then(
                        if (pt > 0f) Modifier
                            .graphicsLayer {
                                val (psx, psy) = dev.coollauncher.ui.neon.powerOffScale(pt)
                                scaleX = psx; scaleY = psy
                                alpha = if (pt > 0.62f) 0f else 1f
                            }
                            .neonTear(dev.coollauncher.ui.neon.powerOffTear(pt), LocalNeon.current)
                        else Modifier,
                    ),
            ) {
            // ---- Home layer. It never shrinks (that showed bad corners behind the drawer): depth
            // comes from the city's layers sliding at different speeds, read while drawing. ----
            val d = drawer.value
            Box(
                Modifier
                    .fillMaxSize()
                    .emptySpaceLongPress(ledger, enabled = !drawerVisible) { settingsOpen = true }
                    .emptySpaceDoubleTap(enabled = doubleTapSleep && !drawerVisible) { sleepNow() },
            ) {
                // Remembered, like the callbacks below, so dragging the drawer never rebuilds home.
                val musicState = remember(mediaAccess, nowPlaying) {
                    val playingNow = nowPlaying
                    when {
                        !mediaAccess -> MusicState.NoAccess
                        playingNow == null -> MusicState.Idle
                        else -> MusicState.Playing(playingNow)
                    }
                }
                val musicCallbacks = remember {
                    MusicCallbacks(
                        onPlayPause = vm.media::playPause,
                        onNext = vm.media::next,
                        onPrevious = vm.media::previous,
                        onOpenPlayer = vm.media::openPlayer,
                        onSeek = vm.media::seekTo,
                        onGrantAccess = { SystemActions.openMediaAccessSettings(context) },
                        onOpenMusicApp = { SystemActions.openMusicApp(context) },
                    )
                }
                NeonHome(
                    style = HomeStyle(neonClock, backdrop, showSigns = quickhacks, mono = monoIcons, ads = ads, realWeather = realWeather),
                    onFace = vm.prefs::setNeonClock,
                    music = musicState,
                    bars = vm.bars,
                    musicCallbacks = musicCallbacks,
                    favorites = favorites,
                    onLaunch = launch,
                    onRemoveFavorite = vm::toggleFavorite,
                    onAppInfo = vm::openAppInfo,
                    shift = { side.value.coerceIn(-1.2f, 1.2f) },
                    rise = { drawer.value },
                    alive = homeAlive, shown = homeShown,
                    bootKey = bootKey,
                    phone = phone,
                    weather = weather,
                    hasPlace = weatherPlace.isNotBlank(),
                    onPickPlace = { placeOpen = true },
                    ramPurging = ramPurging,
                    onAd = { deliver(it) },
                    quiet = quiet,
                    onDoubleTap = { if (doubleTapSleep) sleepNow() },
                    onLandmark = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        fun say(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
                        val night = dev.coollauncher.system.QuietNight
                        if (!quiet) say(if (night.on(context)) "Do Not Disturb on" else "Allow Do Not Disturb for Cool Launcher, then tap the tower again")
                        else scope.launch {
                            night.off(context)
                            delay(500)
                            // Started by you in Android, not here: only the system may end that one.
                            if (night.isOn(context) && shizuku == ShizukuState.Ready) {
                                withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { ShizukuTasks.shell("cmd", "notification", "set_dnd", "off") } }
                                delay(500)
                            }
                            quiet = night.isOn(context)
                            if (!quiet) say("Do Not Disturb off")
                            else { say("This one was turned on in Android. Turn it off here"); SystemActions.expandNotifications(context) }
                        }
                    },
                    edge = edgeFault, update = waitingUpdate?.version,
                    waiting = remember(waitingIds, visibleApps) { visibleApps.filter { it.id in waitingIds }.distinctBy { it.id } },
                    onNotifications = { SystemActions.expandNotifications(context) },
                    ramMessage = ramMessage,
                    onClearRam = {
                        if (!ramPurging) scope.launch {
                            ramPurging = true
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            val started = System.currentTimeMillis()
                            val r = runCatching {
                                RamCleaner.clear(context, purgeKeep, purgeForce, nowPlaying?.sessionKey?.substringBefore('|'))
                            }.getOrElse { dev.coollauncher.system.PurgeResult(0, 0, false) }
                            // Keep the quickhack on screen long enough to read.
                            delay((2200L - (System.currentTimeMillis() - started)).coerceAtLeast(0L))
                            ramPurging = false
                            val freed = if (r.freedBytes > 50L shl 20) "Freed %.1f GB".format(r.freedBytes / 1_073_741_824f) else "Freed under 0.1 GB"
                            ramMessage = if (r.viaShizuku) "$freed, stopped ${r.stopped} apps" else "$freed (limited without Shizuku)"
                            delay(3000)
                            ramMessage = null
                        }
                    },
                )
            }

            // ---- Edge reveals for sideways swipes. ----
            for (fromLeft in listOf(true, false)) {
                val prog = if (fromLeft) side.value.coerceAtLeast(0f) else (-side.value).coerceAtLeast(0f)
                val slot = SwipeSlot.at(fromLeft, sideAnchorY, heightPx)
                val app = swipeApps[slot] ?: swipeApps[slot.top]
                val name = app?.label ?: if (fromLeft) "Google" else "Stage Z-Tune"
                val ic = app?.native ?: if (fromLeft) googleApp?.native else null
                val fb = if (fromLeft) Icons.Rounded.DynamicFeed else Icons.Rounded.RocketLaunch
                NeonSwipeReveal(prog, fromLeft, sideAnchorY, name, ic, fb, band = slot.band)
            }

            // ---- Drawer layer: rises with the finger. ----
            // The drawer tears in and out, and glitches once more as it lands.
            val tearBurst = remember { Animatable(0f) }
            LaunchedEffect(drawerOpen) {
                if (drawerOpen) { tearBurst.snapTo(0.8f); tearBurst.animateTo(0f, tween(420)) }
            }
            val neonC = LocalNeon.current
            // A full-screen dark tint behind the drawer, edge to edge, so no wallpaper
            // shows around home while it rises.
            if (drawerVisible) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = (d * 1.3f).coerceIn(0f, 0.88f) }
                    .drawBehind { drawRect(neonC.bg) })
            }
            if (drawerVisible) {
                val drawerActions = remember(launch, contactsOn, contactsAsked, vaultLock) {
                    DrawerActions(
                        onLaunch = { app, bounds -> launch(app, bounds) },
                        onToggleFavorite = vm::toggleFavorite,
                        onAppInfo = vm::openAppInfo,
                        onUninstall = vm::uninstall,
                        onHide = vm::hide,
                        onMoveToGroup = { moving = it },
                        onRenameGroup = { renaming = it },
                        onSearchStore = { SystemActions.searchStore(context, it) },
                        onShowHidden = openVault,
                        onMode = vm.prefs::setDrawerMode,
                        onOpenSettings = { settingsOpen = true },
                        onSearchWeb = { SystemActions.searchWeb(context, it) },
                        onCopy = { SystemActions.copy(context, it) },
                        people = { dev.coollauncher.data.Search.people(context, it) },
                        onCall = { SystemActions.start(context, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", it.number, null))) },
                        onText = { SystemActions.start(context, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", it.number, null))) },
                        onOfferContacts = if (contactsOn || contactsAsked) null else ({ contactsLauncher.launch(Manifest.permission.READ_CONTACTS) }),
                    )
                }
                // The motion lives on this box, so following your finger moves the drawer
                // without rebuilding what's in it.
                Box(
                    Modifier
                        .graphicsLayer {
                            translationY = (1f - drawer.value) * heightPx * 0.35f
                            alpha = (drawer.value * 1.6f).coerceIn(0f, 1f)
                        }
                        .neonTear(maxOf(4f * d * (1f - d), tearBurst.value), neonC),
                ) {
                    AppDrawer(
                        apps = visibleApps,
                        groups = groups,
                        mode = drawerMode,
                        loading = loading,
                        favoriteKeys = favoriteKeys,
                        pinned = favorites,
                        mono = monoIcons,
                        pullState = pullState,
                        actions = drawerActions,
                    )
                }
            }
            }
        }

        lockTarget?.let { TargetLock(it, lockT.value) }
        if (powerT.value > 0f) dev.coollauncher.ui.neon.PowerOffFx(powerT.value)

        // ---- Sheets and dialogs ----
        AnimatedVisibility(settingsOpen, enter = fadeIn(tween(140)) + slideInVertically(tween(220)) { it / 10 }, exit = fadeOut(tween(130)) + slideOutVertically(tween(160)) { it / 12 }) {
            SettingsScreen(
                state = SettingsState(
                    hideNav, mediaAccess, mic, isDefaultHome,
                    drawerMode, hiddenApps.size, swipeApps, edgeEnabled, edgeService, edgeHandle,
                    shizuku, Updater.currentVersion, update,
                    accent = accent, backdrop = backdrop, cityMotion = cityMotion, ads = ads, realWeather = realWeather, phone = phone, neonClock = neonClock, monoIcons = monoIcons, edgeBackLeft = edgeBackLeft, quickhacks = quickhacks, glyphIcons = glyphIcons,
                    weatherPlace = dev.coollauncher.system.Place.decode(weatherPlace)?.name.orEmpty(),
                    unlockFx = unlockFx, gameMode = gameMode, vaultLock = vaultLock, vaultLockable = remember(settingsOpen) { dev.coollauncher.system.VaultLock.available(context) }, dots = dots, contacts = contactsOn, foodApp = (visibleApps + hiddenApps).firstOrNull { it.packageName == foodApp }?.label.orEmpty(), doubleTapSleep = doubleTapSleep,
                    purgeKeepCount = purgeKeep.size, purgeForceCount = purgeForce.size,
                    edgeLog = remember(settingsOpen, edgeLogTick) { dev.coollauncher.edge.EdgeLog.read(context) },
                    missingPermissions = remember(settingsOpen, isDefaultHome, shizuku) {
                        permissionItems(context, isDefaultHome, shizuku, permissionCallbacks).count { !it.granted && it.need != Need.Optional }
                    },
                ),
                actions = SettingsActions(
                    onHideNavBar = vm.prefs::setHideNavBar,
                    onGrantMedia = { SystemActions.openMediaAccessSettings(context) },
                    onRequestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onSetDefaultHome = { homeRoleLauncher.launch(SystemActions.homeRoleIntent(context)) },
                    onWallpaper = { SystemActions.pickWallpaper(context) },
                    onDrawerMode = vm.prefs::setDrawerMode,
                    onShowHidden = openVault,
                    onPickSwipe = { pickingSwipe = it },
                    onEdgeEnabled = { on ->
                        vm.prefs.setEdgeBarEnabled(on)
                        if (on) dev.coollauncher.system.Permissions.startEdgeBar(context)
                        else if (!dev.coollauncher.edge.EdgeBarService.wanted(context)) dev.coollauncher.edge.EdgeBarService.stop(context)
                    },
                    onUnlockFx = { fx ->
                        vm.prefs.setUnlockFx(fx)
                        if (fx != dev.coollauncher.data.UnlockFx.Off) dev.coollauncher.system.Permissions.startEdgeBar(context)
                        else if (!dev.coollauncher.edge.EdgeBarService.wanted(context)) dev.coollauncher.edge.EdgeBarService.stop(context)
                    },
                    onPreviewUnlockFx = {
                        if (android.provider.Settings.canDrawOverlays(context)) {
                            settingsOpen = false
                            dev.coollauncher.edge.EdgeBarService.previewUnlockFx(context)
                        } else dev.coollauncher.system.Permissions.openOverlay(context)
                    },
                    onGameMode = vm.prefs::setGameMode,
                    onGameApps = { gameAppsOpen = true },
                    onFoodApp = { foodOpen = true },
                    onVaultLock = { on ->
                        if (on) vm.prefs.setVaultLock(true)
                        else dev.coollauncher.system.VaultLock.ask(context, "Unlock to turn the lock off") { vm.prefs.setVaultLock(false) }
                    },
                    onDots = { on -> vm.prefs.setDots(on); if (on && !mediaAccess) SystemActions.openMediaAccessSettings(context) },
                    onContacts = {
                        // Refused twice, Android stops asking and only its own settings page can change it.
                        if (contactsOn || contactsAsked) SystemActions.openOwnAppInfo(context) else contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onAddTile = {
                        if (!dev.coollauncher.edge.EdgeTileService.offer(context))
                            Toast.makeText(context, "Open Quick Settings, tap Edit and drag in \"Edge bar\"", Toast.LENGTH_LONG).show()
                    },
                    onDoubleTapSleep = vm.prefs::setDoubleTapSleep,
                    onEdgeHandle = vm.prefs::setEdgeHandle,
                    onEnableEdge = { dev.coollauncher.system.Permissions.startEdgeBar(context) },
                    onShizuku = {
                        when (shizuku) {
                            ShizukuState.NeedsPermission -> ShizukuTasks.requestPermission()
                            ShizukuState.NotRunning -> context.packageManager.getLaunchIntentForPackage(ShizukuTasks.SHIZUKU_PACKAGE)
                                ?.let { SystemActions.start(context, it) }
                            ShizukuState.NotInstalled -> if (!SystemActions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ShizukuTasks.SHIZUKU_PACKAGE}")))) {
                                SystemActions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
                            }
                            ShizukuState.Ready -> Unit
                        }
                    },
                    onCheckUpdates = { vm.checkForUpdates() },
                    onInstallUpdate = {
                        when (val u = update) {
                            is UpdateState.Available -> vm.installUpdate(u.release)
                            is UpdateState.NeedsPermission -> vm.installUpdate(u.release)
                            is UpdateState.Failed -> u.release?.let { vm.installUpdate(it) }
                            else -> Unit
                        }
                    },
                    onInstallPermission = { Updater.openInstallPermission(context) },
                    onBackdrop = vm.prefs::setBackdrop,
                    onCityMotion = vm.prefs::setCityMotion,
                    onAds = vm.prefs::setAds,
                    onRealWeather = vm.prefs::setRealWeather,
                    onAccent = vm.prefs::setAccent,
                    onNeonClock = vm.prefs::setNeonClock,
                    onMonoIcons = vm.prefs::setMonochromeIcons,
                    onEdgeBackLeft = vm.prefs::setEdgeBackLeft,
                    onQuickhacks = vm.prefs::setQuickhacks,
                    onGlyphIcons = vm.prefs::setGlyphIcons,
                    onPickPlace = { placeOpen = true },
                    onPurgeRules = { purgeRulesOpen = true },
                    onRestart = { SystemActions.restartLauncher(context) },
                    onTestBack = {
                        android.widget.Toast.makeText(context, "Pressing Back in 3 seconds…", android.widget.Toast.LENGTH_SHORT).show()
                        scope.launch {
                            delay(3000)
                            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ShizukuTasks.pressKey(4) }
                            dev.coollauncher.edge.EdgeLog.add(context,
                                if (ok) "Test Back: key sent" else "Test Back FAILED: ${ShizukuTasks.lastInputError ?: "Shizuku not connected"}")
                            edgeLogTick++
                            if (!ok) android.widget.Toast.makeText(context, "Back failed: ${ShizukuTasks.lastInputError ?: "Shizuku not connected"}", android.widget.Toast.LENGTH_LONG).show()
                        }
                    },
                    onPermissions = { settingsOpen = false; permissionsOpen = true },
                ),
                onDismiss = { settingsOpen = false },
            )
        }
        if (permissionsOpen) {
            PermissionsSheet(isDefaultHome, shizuku, permissionCallbacks, onDismiss = { permissionsOpen = false })
        }
        if (placeOpen) {
            dev.coollauncher.ui.settings.PlacePickerDialog(
                current = dev.coollauncher.system.Place.decode(weatherPlace)?.name.orEmpty(),
                onPick = { vm.prefs.setWeatherPlace(it.encode()) },
                onClear = { vm.prefs.setWeatherPlace("") },
                onDismiss = { placeOpen = false },
            )
        }
        if (gameAppsOpen) {
            val apps = remember(listedApps) { listedApps.filter { it.component.packageName != context.packageName } }
            // Null until every app has been asked, so the list opens once, already in order.
            val tagged by produceState<Set<String>?>(null, apps) {
                value = withContext(kotlinx.coroutines.Dispatchers.IO) { apps.map { it.component.packageName }.filterTo(HashSet()) { dev.coollauncher.edge.GameMode.isGame(context, it) } }
            }
            tagged?.let {
                dev.coollauncher.ui.settings.GameAppsSheet(
                    apps = apps, games = it - gameOff + gameOn,
                    onGame = vm.prefs::setGame,
                    onDismiss = { gameAppsOpen = false },
                )
            }
        }
        unused?.let { last ->
            // Rows leave as their apps do.
            val apps = visibleApps.filter { it.packageName in last }
            if (apps.isEmpty()) LaunchedEffect(Unit) { unused = null }
            else dev.coollauncher.ui.settings.UnusedAppsSheet(apps, last, onUninstall = vm::uninstall, onDismiss = { unused = null })
        }
        if (foodOpen) AppPickerDialog(
            title = "Where do you order from?",
            apps = visibleApps,
            onPick = { vm.prefs.setFoodApp(it.packageName); if (!settingsOpen) launch(it, null) },
            onDismiss = { foodOpen = false },
        )
        if (purgeRulesOpen) {
            dev.coollauncher.ui.settings.PurgeRulesSheet(
                apps = listedApps.filter { it.component.packageName != context.packageName },
                keep = purgeKeep,
                force = purgeForce,
                onRule = vm.prefs::setPurgeRule,
                onDismiss = { purgeRulesOpen = false },
            )
        }
        if (hiddenOpen) {
            HiddenAppsSheet(
                apps = hiddenApps,
                onLaunch = { hiddenOpen = false; launch(it, null) },
                onUnhide = vm::unhide,
                onDismiss = { hiddenOpen = false },
            )
        }
        moving?.let { app ->
            MoveToGroupDialog(
                app = app,
                current = vm.groupNameOf(app),
                groups = groups.map { it.name },
                onMove = { vm.moveToGroup(app, it) },
                onDismiss = { moving = null },
            )
        }
        renaming?.let { name ->
            RenameGroupDialog(name, onRename = { vm.renameGroup(name, it) }, onDismiss = { renaming = null })
        }
        pickingSwipe?.let { slot ->
            AppPickerDialog(
                title = "Swipe ${if (slot.right) "right" else "left"}, ${slot.bandName.lowercase()} third",
                apps = visibleApps,
                onPick = { vm.prefs.setSwipePackage(slot, it.packageName) },
                onDismiss = { pickingSwipe = null },
                reset = when {
                    slot.name !in vm.prefs.swipePackages.value -> null
                    slot == SwipeSlot.RightTop -> "Use Google feed"
                    slot == SwipeSlot.LeftTop -> "Use Stage Z-Tune"
                    else -> "Same as top"
                },
                onReset = { vm.prefs.setSwipePackage(slot, null) },
            )
        }
    }
    }
}
