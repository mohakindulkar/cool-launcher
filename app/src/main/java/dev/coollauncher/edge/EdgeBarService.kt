package dev.coollauncher.edge

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.coollauncher.data.EdgeHandle
import dev.coollauncher.data.UnlockFx
import dev.coollauncher.system.HighRefresh
import dev.coollauncher.system.Permissions
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** One stop on the edge rail. Index -1 is Home, 0 is the app you're in, 1+ go back in time. */
data class EdgeItem(val label: String, val icon: ImageBitmap?, val task: RecentTask?, val pkg: String?)

/** Compose-observable state shared between the touch strip and the panel. */
class EdgeUiState {
    var active by mutableStateOf(false)
    var anchorY by mutableFloatStateOf(0f)
    var items by mutableStateOf(listOf<EdgeItem>())
    var selected by mutableIntStateOf(0)
    var backProgress by mutableFloatStateOf(0f)
    var backAnchorY by mutableFloatStateOf(0f)
    var backFromLeft by mutableStateOf(false)
    var railFromLeft by mutableStateOf(false)
    var usingShizuku by mutableStateOf(false)
    /** On the home screen there's no current app, so slot 0 is the most recent app and opens it. */
    var zeroLaunches by mutableStateOf(false)
    /** A short note above the rail, e.g. when Shizuku isn't connected. */
    var hint by mutableStateOf<String?>(null)
}

/** How far you pull in before Back will fire on release. */
private const val BACK_ARM_DP = 44f

/**
 * How much of the screen's height each edge strip covers, centred. Back works anywhere on it;
 * outside it, Funtouch's own back gesture takes over.
 */
private const val EDGE_STRIP_FRACTION = 0.94f

/**
 * The edge gesture bar, as a plain foreground overlay service.
 *
 * It used to be an accessibility service, but payment apps (GPay and other UPI apps) block
 * payments whenever any sideloaded accessibility service is enabled — whatever it actually does.
 * So the bar now draws itself as a normal "display over other apps" overlay and performs back,
 * home and recents through Shizuku (`input keyevent`) instead of accessibility global actions.
 * Nothing here reads the screen, and there is no accessibility service for GPay to flag.
 *
 * Because back/home/recents are injected key events, the bar needs Shizuku to act. Without it the
 * strip still appears but the gestures do nothing, and a hint says so.
 */
class EdgeBarService : Service() {
    companion object {
        /** True while the overlay service is running. */
        @Volatile var connected = false
        /** The launcher sets this from its own onResume/onPause, so the bar knows when you're home. */
        @Volatile var homeInFront = false
            set(v) { field = v; instance?.let { s -> s.main.post { if (v) s.onLauncherResumed() else s.watchUpright(3_000) } } }

        @Volatile private var instance: EdgeBarService? = null

        private const val CHANNEL = "edge_bar"
        private const val NOTE_ID = 42

        fun start(context: Context) {
            val i = Intent(context, EdgeBarService::class.java)
            runCatching { ContextCompat.startForegroundService(context, i) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, EdgeBarService::class.java)) }
        }

        private const val ACTION_PREVIEW_FX = "dev.coollauncher.PREVIEW_UNLOCK_FX"

        /** Plays an unlock animation right away (the Preview button in settings). */
        fun previewUnlockFx(context: Context) {
            val i = Intent(context, EdgeBarService::class.java).setAction(ACTION_PREVIEW_FX)
            runCatching { ContextCompat.startForegroundService(context, i) }
        }

        /** The service is needed while either the edge bar or the unlock animation is on. */
        fun wanted(context: Context): Boolean {
            val p = context.getSharedPreferences("launcher", MODE_PRIVATE)
            return p.getBoolean("edge_bar_enabled", true) ||
                p.getInt("unlock_fx", UnlockFx.Full.ordinal) != UnlockFx.Off.ordinal
        }
    }

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val owner = OverlayOwner()
    val ui = EdgeUiState()

    private var handleView: HandleView? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var leftView: HandleView? = null
    private var leftParams: WindowManager.LayoutParams? = null
    private var panelView: ComposeView? = null
    private var screenLocked = false
    private var started = false

    private val iconCache = HashMap<String, ImageBitmap?>()
    private val labelCache = HashMap<String, String>()
    private val launchable = HashMap<String, Boolean>()

    private val prefs by lazy { getSharedPreferences("launcher", MODE_PRIVATE) }
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> syncBar() }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            // Screen on without a lock screen (no lock, or Smart Lock) never sends USER_PRESENT,
            // which used to leave the strips switched off; ask the keyguard instead.
            val wasLocked = screenLocked
            screenLocked = when (i.action) {
                Intent.ACTION_SCREEN_OFF -> true
                Intent.ACTION_USER_PRESENT -> { dev.coollauncher.system.QuietNight.endIfMorning(this@EdgeBarService); false }
                else -> keyguardLocked()
            }
            refreshHandle()
            if (i.action == Intent.ACTION_SCREEN_OFF) { removeFx(); armFx() }
            if (wasLocked && !screenLocked) playUnlockFx()
            if (screenLocked && i.action == Intent.ACTION_SCREEN_ON) main.post(unlockWatch)
        }
    }

    private fun keyguardLocked() = getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true

    /**
     * vivo doesn't always send "user present" after an unlock, which left the strips hidden
     * until the launcher was restarted. While the screen is on and we think it's locked, look at
     * the keyguard every half second and bring the strips back as soon as it's gone.
     */
    private val unlockWatch: Runnable = object : Runnable {
        override fun run() {
            if (!screenLocked) return
            val interactive = getSystemService(android.os.PowerManager::class.java)?.isInteractive == true
            if (!interactive) return // screen went off again; SCREEN_ON restarts the watch
            if (!keyguardLocked()) {
                screenLocked = false
                EdgeLog.add(this@EdgeBarService, "Unlocked: strips back")
                refreshHandle()
                playUnlockFx()
                reclaimSoon()
            } else {
                main.postDelayed(this, 120)
            }
        }
    }

    /** Called by the launcher when it comes to the front: if it's showing, the phone is unlocked. */
    fun onLauncherResumed() {
        main.removeCallbacks(uprightWatch)
        if (gameActive) exitGameMode()
        if (screenLocked && !keyguardLocked()) { screenLocked = false; refreshHandle() }
        reclaimSoon()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        connected = true
        wm = getSystemService(WindowManager::class.java)
        owner.start()
        main.postDelayed(refreshTasks, 1200)
        syncBar()
        prefs.registerOnSharedPreferenceChangeListener(prefListener)
        ContextCompat.registerReceiver(
            this, screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        displays?.registerDisplayListener(displayListener, main)
        started = true
        screenLocked = keyguardLocked()
        refreshHandle()
        instance = this
        EdgeLog.add(this, "Edge bar started")
        main.postDelayed(reclaim, 3000)
        main.postDelayed(reclaim, 8000)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground() // safe to call again; satisfies the 5s foreground deadline
        if (intent?.action == ACTION_PREVIEW_FX) main.postDelayed({ playUnlockFx(preview = true) }, 350)
        return START_STICKY
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Edge gesture bar", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Keeps the edge gesture bar running."
                    setShowBadge(false)
                },
            )
        }
        val note: Notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_more)
            .setContentTitle("Edge bar active")
            .setContentText("Swipe the screen edge for back, recents and app switch.")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTE_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTE_ID, note)
        }
    }

    /** The real Recents list from Shizuku, refreshed in the background. */
    @Volatile private var shizukuTasks: List<RecentTask>? = null
    @Volatile private var gestureLimitRaised = false

    /**
     * Asks Shizuku to lift the edge back-gesture cap so the full strip owns back, and records
     * what the system reports back (some OEMs, e.g. vivo Funtouch, revert it). Cheap to retry.
     */
    private fun ensureGestureLimit() {
        if (gestureLimitRaised || ShizukuTasks.state(this) != ShizukuState.Ready) return
        io.execute {
            val limit = ShizukuTasks.raiseGestureExclusionLimit()
            if (limit < 0) return@execute // shell not usable yet; try again next time
            prefs.edit().putInt("gesture_limit_value", limit).apply()
            if (limit >= 1000) {
                gestureLimitRaised = true
                main.post { reclaimSoon() }
            }
        }
    }

    private val refreshTasks = Runnable {
        if (ShizukuTasks.state(this) != ShizukuState.Ready) { shizukuTasks = null; return@Runnable }
        ensureGestureLimit()
        io.execute {
            runCatching { ShizukuTasks.recentTasks(this) }
                .onSuccess { shizukuTasks = it; prefs.edit().remove("shizuku_error").apply() }
                .onFailure { e ->
                    shizukuTasks = null
                    val root = generateSequence(e) { it.cause }.last()
                    prefs.edit().putString("shizuku_error", "${root.javaClass.simpleName}: ${root.message}".take(200)).apply()
                }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val landscape = newConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        main.removeCallbacks(gameCheck)
        if (landscape) {
            removeFx()
            if (prefs.getBoolean("game_mode", true)) {
                gameChecks = 0
                main.postDelayed(gameCheck, 500)
            }
        } else if (gameActive) {
            // The game may only have been turned upright. Home ends it at once, the watch if you went elsewhere.
            if (homeInFront || !Permissions.hasUsageAccess(this)) exitGameMode() else watchUpright(3_000)
        }
        if (gameActive) return
        refreshHandle()
        reclaimSoon()
    }

    // ---- Game mode ----

    private var gameActive = false
    private val displays by lazy { getSystemService(android.hardware.display.DisplayManager::class.java) }
    private var gameChecks = 0

    /**
     * Landscape: find out what's in front. A game that's just starting may still be behind its
     * launcher (Stage Z-Tune opens CODM), so look a few times over the next couple of seconds.
     */
    private val gameCheck: Runnable = object : Runnable {
        override fun run() {
            if (gameActive) return
            val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            if (!landscape) return
            io.execute {
                val pkg = foregroundPackage()
                val game = pkg != null && isGame(pkg)
                main.post {
                    val stillLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    when {
                        !stillLandscape || gameActive -> Unit
                        game -> enterGameMode(pkg!!)
                        ++gameChecks < 4 -> main.postDelayed(this, 700)
                    }
                }
            }
        }
    }

    private fun isGame(pkg: String) =
        GameMode.triggers(this, pkg, prefs.getStringSet(GameMode.ON, null).orEmpty(), prefs.getStringSet(GameMode.OFF, null).orEmpty())

    private var watchUntil = 0L
    private var lastLook = 0L

    /** Upright, look for a game for the next [ms]. */
    private fun watchUpright(ms: Long) {
        main.removeCallbacks(uprightWatch)
        if (!prefs.getBoolean("game_mode", true)) return
        watchUntil = android.os.SystemClock.uptimeMillis() + ms
        lastLook = System.currentTimeMillis() - 3_000
        main.postDelayed(uprightWatch, 500)
    }

    /**
     * Android never says which app is in front, so ask: twice a second just after you leave home,
     * then every four seconds while a game is open upright. In landscape it stops.
     */
    private val uprightWatch: Runnable = object : Runnable {
        override fun run() {
            if (homeInFront || resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) return
            io.execute {
                val since = lastLook
                lastLook = System.currentTimeMillis() - 500 // a little overlap, so nothing slips between looks
                // Null: nothing new came to the front, so whatever was there still is.
                val pkg = if (Permissions.hasUsageAccess(this@EdgeBarService)) Permissions.frontSince(this@EdgeBarService, since) else foregroundPackage()
                main.post {
                    if (homeInFront || !connected) return@post
                    if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) return@post
                    val now = android.os.SystemClock.uptimeMillis()
                    if (pkg != null && pkg != "com.android.systemui") {
                        val game = isGame(pkg)
                        if (game && !gameActive) enterGameMode(pkg)
                        // Off to answer a message: keep an eye out for a few minutes in case you come back.
                        if (!game && gameActive) { exitGameMode(); watchUntil = now + 180_000 }
                    }
                    val soon = !gameActive && watchUntil - now in 0..3_000
                    if (gameActive || now < watchUntil) { main.removeCallbacks(this); main.postDelayed(this, if (soon) 500 else 4_000) }
                }
            }
        }
    }

    private fun foregroundPackage(): String? {
        if (ShizukuTasks.state(this) == ShizukuState.Ready) {
            runCatching { ShizukuTasks.recentTasks(this, 1).firstOrNull()?.packageName }.getOrNull()?.let { return it }
        }
        return Permissions.recentPackages(this, 1).firstOrNull()
    }

    /** The edge windows exist only while the bar is on and no game is; then nothing is drawn over other apps. */
    private fun syncBar() {
        if (prefs.getBoolean(EdgeSwitch.ENABLED, true) && !gameActive) {
            if (handleView == null) { addPanel(); addHandle(); addLeftHandle(); reclaimSoon() }
        } else removeBar()
        refreshHandle()
    }

    private fun removeBar() {
        main.removeCallbacks(hidePanel)
        handleView?.let { runCatching { wm.removeView(it) } }
        leftView?.let { runCatching { wm.removeView(it) } }
        panelView?.let { it.disposeComposition(); runCatching { wm.removeView(it) } }
        handleView = null; handleParams = null
        leftView = null; leftParams = null
        panelView = null
        ui.active = false
        ui.items = emptyList()
    }

    /** Removes every window this service owns and frees what it can, until the game ends. */
    private fun enterGameMode(pkg: String) {
        gameActive = true
        main.removeCallbacks(reclaim)
        main.removeCallbacks(hidePanel)
        main.removeCallbacks(unlockWatch)
        removeFx()
        removeBar()
        iconCache.clear()
        labelCache.clear()
        launchable.clear()
        shizukuTasks = null
        // Games change the refresh rate often, and each change would wake this process.
        displays?.unregisterDisplayListener(displayListener)
        GameMode.set(true, pkg)
        // This process is never idle enough for Android to tidy it, so hand the memory back now,
        // once the launcher's screen has closed, instead of at some moment in the match.
        main.postDelayed({ if (gameActive) io.execute { Runtime.getRuntime().gc() } }, 2000)
        EdgeLog.add(this, "Game mode on: $pkg")
    }

    private fun exitGameMode() {
        gameActive = false
        displays?.registerDisplayListener(displayListener, main)
        GameMode.set(false, null)
        EdgeLog.add(this, "Game mode off")
        syncBar()
        reclaimSoon()
    }

    // ---- Unlock animation ----

    private var fxView: ComposeView? = null
    private var lastFxAt = 0L
    private var offDuringCall = false
    /** Set once the armed animation should start moving. */
    private var fxRunning = androidx.compose.runtime.mutableStateOf(false)

    private fun removeFx() {
        val v = fxView ?: return
        fxView = null
        v.disposeComposition()
        runCatching { wm.removeView(v) }
    }

    /**
     * Gets the next unlock animation ready while the screen is off: the window is added and
     * composed, holding its first frame. The lock screen sits above app overlays, so nothing
     * shows until it goes away, and then the animation is already covering the home screen
     * instead of popping in a second later.
     */
    private fun armFx() {
        val level = UnlockFx.entries.getOrElse(prefs.getInt("unlock_fx", UnlockFx.Full.ordinal)) { UnlockFx.Full }
        offDuringCall = inCall()
        if (level == UnlockFx.Off || gameActive || offDuringCall) return
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        if (landscape) return
        showFx(level, running = false)
    }

    /**
     * Plays Braindance boot or Cyberpsychosis spike (picked at random) over whatever is on
     * screen, once per unlock. The window never takes touches, so you can start using the phone
     * straight away; it removes itself when the animation ends.
     */
    private fun playUnlockFx(preview: Boolean = false) {
        val level = UnlockFx.entries.getOrElse(prefs.getInt("unlock_fx", UnlockFx.Full.ordinal)) { UnlockFx.Full }
        // Already armed behind the lock screen: just start it.
        if (fxView != null && !fxRunning.value) { startFx(fxView!!); return }
        // The screen went off during a call (phone at your ear): coming back isn't an unlock.
        if (!preview && offDuringCall) { offDuringCall = false; return }
        if (level == UnlockFx.Off && !preview) return
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        if (!preview && (gameActive || landscape)) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (!preview && now - lastFxAt < 4000) return
        if (fxView != null) return
        showFx(level, running = true)
    }

    /**
     * True during a phone or VoIP call. Holding the phone to your ear turns the screen off
     * without locking it, so there's no unlock to wait for; don't set the animation up then.
     */
    private fun inCall(): Boolean {
        val mode = getSystemService(android.media.AudioManager::class.java)?.mode ?: return false
        return mode == android.media.AudioManager.MODE_IN_CALL ||
            mode == android.media.AudioManager.MODE_IN_COMMUNICATION ||
            mode == android.media.AudioManager.MODE_RINGTONE ||
            mode == android.media.AudioManager.MODE_CALL_SCREENING
    }

    /**
     * Watches the display itself, which also reports screen-on and screen-off events that
     * vivo doesn't broadcast (the proximity sensor during calls). Whenever the screen comes on
     * with an animation waiting, make sure something will start it or take it away, so it can
     * never sit frozen on screen.
     */
    private val displayListener = object : android.hardware.display.DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            // Cheapest test first: this also fires on every refresh-rate change.
            if (fxView == null || fxRunning.value || displayId != android.view.Display.DEFAULT_DISPLAY) return
            val on = getSystemService(android.hardware.display.DisplayManager::class.java)
                ?.getDisplay(displayId)?.state == android.view.Display.STATE_ON
            if (!on) return
            if (keyguardLocked()) {
                screenLocked = true
                main.removeCallbacks(unlockWatch)
                main.post(unlockWatch)
            }
            main.removeCallbacks(fxStuckCheck)
            main.postDelayed(fxStuckCheck, 1200)
        }
    }

    /** Screen on, nothing locked, animation still waiting: a call or an odd wake-up. Drop it. */
    private val fxStuckCheck = Runnable {
        val interactive = getSystemService(android.os.PowerManager::class.java)?.isInteractive == true
        if (fxView != null && !fxRunning.value && interactive && !keyguardLocked()) {
            EdgeLog.add(this, "Unlock animation dropped (screen on without a lock)")
            removeFx()
        }
    }

    private fun startFx(view: ComposeView) {
        lastFxAt = android.os.SystemClock.elapsedRealtime()
        fxRunning.value = true
        // Safety net: never leave the overlay up if the animation is interrupted.
        main.postDelayed({ if (fxView === view) removeFx() }, 4000)
    }

    private fun showFx(level: UnlockFx, running: Boolean) {
        val intensity = if (level == UnlockFx.Subtle) 0.55f else 1f
        val kind = dev.coollauncher.ui.neon.UnlockFxKind.entries.random()
        val accent = dev.coollauncher.data.Accent.entries.getOrElse(prefs.getInt("accent", dev.coollauncher.data.Accent.Auto.ordinal)) { dev.coollauncher.data.Accent.Auto }
        val mode = runCatching {
            dev.coollauncher.system.neonModeFor(dev.coollauncher.system.phoneStateNow(this), java.time.LocalTime.now().hour)
        }.getOrNull()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        val runningState = androidx.compose.runtime.mutableStateOf(false)
        fxRunning = runningState
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val content: @androidx.compose.runtime.Composable () -> Unit = {
                    dev.coollauncher.ui.neon.UnlockFxOverlay(kind, intensity, runningState.value) { main.post { removeFx() } }
                }
                if (mode != null) dev.coollauncher.ui.neon.NeonTheme(accent, mode, content)
                else dev.coollauncher.ui.neon.NeonTheme(accent, content = content)
            }
        }
        fxView = view
        if (runCatching { wm.addView(view, params) }.isFailure) { fxView = null; return }
        HighRefresh.requestOnView(view)
        if (running) startFx(view)
    }

    override fun onDestroy() {
        connected = false
        instance = null
        EdgeLog.add(this, "Edge bar stopped")
        if (started) {
            runCatching { prefs.unregisterOnSharedPreferenceChangeListener(prefListener) }
            runCatching { unregisterReceiver(screenReceiver) }
            handleView?.let { runCatching { wm.removeView(it) } }
            leftView?.let { runCatching { wm.removeView(it) } }
            panelView?.let { runCatching { wm.removeView(it) } }
            removeFx()
            runCatching { displays?.unregisterDisplayListener(displayListener) }
            if (gameActive) GameMode.set(false, null)
            owner.stop()
        }
        main.removeCallbacks(uprightWatch)
        main.removeCallbacks(gameCheck)
        io.shutdown()
        keys.shutdown()
        super.onDestroy()
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density

    private val overlayType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    private fun addHandle() {
        val screenH = resources.displayMetrics.heightPixels
        val params = WindowManager.LayoutParams(
            dp(20f).toInt(),
            (screenH * EDGE_STRIP_FRACTION).toInt(),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            // No refresh rate here: this window sits over every app, and would hold the screen at 120 Hz.
        }
        val view = HandleView(this, fromLeft = false)
        handleView = view
        handleParams = params
        wm.addView(view, params)
        refreshHandle()
    }

    /** A back-only strip on the left edge, mirroring the right one. */
    private fun addLeftHandle() {
        val screenH = resources.displayMetrics.heightPixels
        val params = WindowManager.LayoutParams(
            dp(18f).toInt(),
            (screenH * EDGE_STRIP_FRACTION).toInt(),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        val view = HandleView(this, fromLeft = true)
        leftView = view
        leftParams = params
        wm.addView(view, params)
        refreshHandle()
    }

    private fun addPanel() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.END or Gravity.TOP
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            HighRefresh.bestModeId(this@EdgeBarService)?.let { preferredDisplayModeId = it }
        }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent { EdgePanel(ui) }
        }
        panelView = view
        // Hidden until a swipe starts. A full-screen overlay that's always there makes apps that
        // guard against tapjacking (Google's account menu, ⋮ menus, payment screens) ignore taps.
        view.visibility = View.GONE
        wm.addView(view, params)
        HighRefresh.requestOnView(view)
    }

    private val hidePanel = Runnable { panelView?.visibility = View.GONE }

    private fun showPanel() {
        main.removeCallbacks(hidePanel)
        if (panelView?.visibility != View.VISIBLE) panelView?.visibility = View.VISIBLE
    }

    /** Leaves time for the rail and back arrow to animate out, then hides the overlay again. */
    private fun hidePanelSoon() {
        main.removeCallbacks(hidePanel)
        main.postDelayed(hidePanel, 650)
    }

    /**
     * Sends the strips' claim on the screen edge to Android again. Android only takes the claim
     * when it changes, so a claim made before the full-edge limit was raised stayed capped until
     * something re-laid out the strips (which is why changing the colour fixed Back). Clearing
     * and re-setting it forces a fresh one; the strip windows are also re-applied.
     */
    private fun reclaimEdges() {
        for ((view, params) in listOf(handleView to handleParams, leftView to leftParams)) {
            if (view == null || params == null) continue
            view.systemGestureExclusionRects = emptyList()
            runCatching { wm.updateViewLayout(view, params) }
            view.post {
                view.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, view.width, view.height))
                view.requestNavHidden()
            }
        }
    }

    private val reclaim = Runnable { reclaimEdges() }

    /** Re-claims now and once more a little later (the limit raise may still be in flight). */
    private fun reclaimSoon() {
        main.removeCallbacks(reclaim)
        main.post(reclaim)
        main.postDelayed(reclaim, 2500)
    }

    private fun refreshHandle() {
        // Off in landscape, so games and videos get the whole screen edge.
        val portrait = resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val on = prefs.getBoolean("edge_bar_enabled", true) && !screenLocked && portrait
        val style = EdgeHandle.entries.getOrElse(prefs.getInt("edge_handle", EdgeHandle.Subtle.ordinal)) { EdgeHandle.Subtle }
        val alpha = when (style) { EdgeHandle.Visible -> 0.85f; EdgeHandle.Subtle -> 0.3f; EdgeHandle.Hidden -> 0f }
        fun apply(view: HandleView?, params: WindowManager.LayoutParams?, enabled: Boolean) {
            if (view == null || params == null) return
            view.alphaLevel = alpha
            view.visibility = if (enabled) View.VISIBLE else View.GONE
            params.flags = if (enabled) params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            runCatching { wm.updateViewLayout(view, params) }
            view.invalidate()
        }
        apply(handleView, handleParams, on)
        apply(leftView, leftParams, on && prefs.getBoolean("edge_back_left", true))
    }

    // ---- System actions through Shizuku ----

    /** Key presses get their own thread, so a slow Recents fetch can never delay Back. */
    private val keys = Executors.newSingleThreadExecutor()

    private fun key(code: Int) = keys.execute {
        val name = when (code) { 4 -> "Back"; 3 -> "Home"; 187 -> "Recents"; else -> "Key $code" }
        if (ShizukuTasks.state(this) != ShizukuState.Ready) {
            EdgeLog.add(this, "$name: Shizuku not connected")
            main.post { android.widget.Toast.makeText(this, "Edge bar: $name needs Shizuku running", android.widget.Toast.LENGTH_SHORT).show() }
            return@execute
        }
        val ok = ShizukuTasks.pressKey(code)
        val err = ShizukuTasks.lastInputError
        EdgeLog.add(this, if (ok) "$name key sent" else "$name key FAILED: ${err ?: "unknown"}")
        prefs.edit().apply {
            if (ok) remove("input_error") else putString("input_error", err ?: "Shizuku didn't run the key press")
        }.apply()
        if (!ok) main.post { android.widget.Toast.makeText(this, "Edge bar: $name failed. Settings → Edge bar shows why.", android.widget.Toast.LENGTH_SHORT).show() }
    }

    /** Called by the strip so the log shows whether vivo took the swipe away. */
    fun logGesture(line: String) = EdgeLog.add(this, line)

    private fun goHome() {
        if (ShizukuTasks.state(this) == ShizukuState.Ready) key(3) // KEYCODE_HOME
        else packageManager.getLaunchIntentForPackage(packageName)
            ?.let { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    // ---- Gesture outcomes, called by HandleView ----

    fun beginSwitch(anchorY: Float, fromLeft: Boolean = false) {
        showPanel()
        ui.railFromLeft = fromLeft
        ui.anchorY = anchorY
        ui.selected = 0
        val onHome = homeInFront
        ui.zeroLaunches = onHome
        ensureGestureLimit() // keep trying to own the whole edge
        val shizukuReady = ShizukuTasks.state(this) == ShizukuState.Ready
        val cached = shizukuTasks
        if (cached != null && cached.isNotEmpty()) {
            // Shizuku: the system's own Recents list, already fetched.
            ui.items = listOf(homeItem()) + cached.map { t -> EdgeItem(label(t.packageName), icon(t.packageName), t, t.packageName) }
            ui.usingShizuku = true
            ui.hint = null
        } else {
            ui.items = buildFallbackItems(onHome)
            ui.usingShizuku = false
            ui.hint = when {
                !shizukuReady -> "NO SHIZUKU: GESTURES NEED IT"
                else -> "SHIZUKU: NO ANSWER"
            }
        }
        ui.active = true
        // Refresh in the background; swap in only if the finger hasn't picked anything yet.
        if (shizukuReady) {
            io.execute {
                val tasks = runCatching { ShizukuTasks.recentTasks(this) }
                    .onFailure { e -> prefs.edit().putString("shizuku_error", "${generateSequence(e) { it.cause }.last().javaClass.simpleName}: ${generateSequence(e) { it.cause }.last().message}".take(200)).apply() }
                    .getOrNull() ?: return@execute
                shizukuTasks = tasks
                val items = listOf(homeItem()) + tasks.map { t -> EdgeItem(label(t.packageName), icon(t.packageName), t, t.packageName) }
                main.post {
                    if (ui.active && tasks.isNotEmpty() && ui.selected == 0 && items.map { it.pkg } != ui.items.map { it.pkg }) {
                        ui.items = items
                        ui.usingShizuku = true
                        ui.hint = null
                    }
                }
            }
        }
    }

    /** dy < 0 means the finger moved up. Each 46dp is one app. */
    fun updateSwitch(dy: Float, view: View) {
        val apps = ui.items.size - 1 // excluding Home
        val step = dp(46f)
        val next = (-dy / step).roundToInt().coerceIn(-1, (apps - 1).coerceAtLeast(0))
        if (next != ui.selected) {
            ui.selected = next
            // A light tick per app: SEGMENT_FREQUENT_TICK is the softest tick Android offers.
            view.performHapticFeedback(
                if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.TEXT_HANDLE_MOVE
            )
        }
    }

    fun commitSwitch() {
        val sel = ui.selected
        val item = ui.items.getOrNull(sel + 1)
        ui.active = false
        hidePanelSoon()
        when {
            sel == -1 -> goHome()
            item == null || (sel == 0 && !ui.zeroLaunches) -> Unit
            item.task != null -> io.execute {
                if (!ShizukuTasks.switchTo(this, item.task)) main.post { launchPackage(item.task.packageName) }
            }
            item.pkg != null -> launchPackage(item.pkg)
        }
        if (item != null && sel >= 0) watchUpright(3_000)
    }

    fun cancelSwitch() { ui.active = false; hidePanelSoon() }

    /** Brings an app's task to the front by starting its launcher activity. */
    private fun launchPackage(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { startActivity(intent) }
    }

    fun updateBack(progress: Float, anchorY: Float, fromLeft: Boolean = false) {
        showPanel()
        ui.backFromLeft = fromLeft
        ui.backAnchorY = anchorY
        ui.backProgress = progress
    }

    fun endBack(commit: Boolean) {
        if (commit) key(4) // KEYCODE_BACK
        ui.backProgress = 0f
        if (!ui.active) hidePanelSoon()
    }

    fun recents() { key(187) } // KEYCODE_APP_SWITCH

    private fun homeItem() = EdgeItem("Home", null, null, null)

    /**
     * The switcher list without Shizuku: recent apps from usage access (needs that permission),
     * newest first. [onHome] drops the current-app "stay here" slot, since there's no app in front.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun buildFallbackItems(onHome: Boolean): List<EdgeItem> {
        val recent = Permissions.recentPackages(this, limit = 8)
            .filter { it != packageName && launchable.getOrPut(it) { packageManager.getLaunchIntentForPackage(it) != null } }
        return listOf(homeItem()) + recent.take(8).map { EdgeItem(label(it), icon(it), null, it) }
    }

    private fun label(pkg: String) = labelCache.getOrPut(pkg) {
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    }

    private fun icon(pkg: String) = iconCache.getOrPut(pkg) {
        runCatching {
            val px = dp(64f).toInt()
            packageManager.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap()
        }.getOrNull()
    }

    /** The thin touch strip. Draws a small pill so you can find it. */
    @SuppressLint("ViewConstructor")
    class HandleView(private val service: EdgeBarService, private val fromLeft: Boolean) : View(service) {
        var alphaLevel = 0.3f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = runCatching { service.getColor(android.R.color.system_accent1_200) }.getOrDefault(0xFFC3D88A.toInt())
        }
        private val slop = ViewConfiguration.get(service).scaledTouchSlop.toFloat()
        private val holdMs = 420L
        private var x0 = 0f
        private var y0 = 0f
        private var axis = 0 // 0 undecided, 1 vertical, 2 horizontal, 3 held
        private var backArmed = false
        private val hold = Runnable {
            if (axis == 0) {
                axis = 3
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                service.recents()
            }
        }

        // Tell Android this strip is ours, so the system back gesture doesn't grab the swipe
        // half-way through and cancel it (that's when the stock back arrow showed up instead).
        override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
            super.onLayout(changed, left, top, right, bottom)
            systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, width, height))
        }

        // Android caps how much of an edge a window may claim from the back gesture (~200dp),
        // except for windows that ask for the navigation bar to be hidden with swipe-to-reveal,
        // the way full-screen games do. Asking that here lifts the cap for the strip. The strip
        // never takes focus, so the request doesn't actually hide anything on screen.
        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            requestNavHidden()
        }

        fun requestNavHidden() {
            runCatching {
                windowInsetsController?.let {
                    it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    it.hide(android.view.WindowInsets.Type.navigationBars())
                }
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (alphaLevel <= 0f) return
            paint.alpha = (alphaLevel * 255).toInt()
            val w = service.dp(4f)
            // The visible pill stays its old size; the touch area around it is much taller.
            val h = resources.displayMetrics.heightPixels * 0.13f
            val left = if (fromLeft) service.dp(3f) else width - w - service.dp(3f)
            val top = (height - h) / 2f
            canvas.drawRoundRect(RectF(left, top, left + w, top + h), w, w, paint)
        }

        private var velocity: VelocityTracker? = null

        private fun pulled(e: MotionEvent) = if (fromLeft) e.rawX - x0 else x0 - e.rawX

        private fun startBack(e: MotionEvent) {
            axis = 2
            if (service.ui.active) service.cancelSwitch()
            moveBack(e)
        }

        private fun moveBack(e: MotionEvent) {
            val pulled = pulled(e)
            service.updateBack((pulled / service.dp(72f)).coerceIn(0f, 1.2f), y0, fromLeft)
            // Buzz when Back arms, like the system back gesture; a softer one if you pull back out.
            val armed = pulled > service.dp(BACK_ARM_DP)
            if (armed != backArmed) {
                backArmed = armed
                performHapticFeedback(
                    when {
                        Build.VERSION.SDK_INT >= 34 && armed -> HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                        Build.VERSION.SDK_INT >= 34 -> HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE
                        armed -> HapticFeedbackConstants.VIRTUAL_KEY
                        else -> HapticFeedbackConstants.TEXT_HANDLE_MOVE
                    }
                )
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x0 = e.rawX; y0 = e.rawY; axis = 0; backArmed = false
                    velocity?.recycle()
                    velocity = VelocityTracker.obtain().also { it.addMovement(e) }
                    postDelayed(hold, holdMs)
                }
                MotionEvent.ACTION_MOVE -> {
                    velocity?.addMovement(e)
                    val dx = e.rawX - x0
                    val dy = e.rawY - y0
                    val inward = if (fromLeft) dx else -dx
                    if (axis == 0 && hypot(dx, dy) > slop) {
                        removeCallbacks(hold)
                        // Lean towards Back: only a clearly vertical start is an app switch.
                        if (abs(dy) > abs(dx) * 1.6f || inward < 0) {
                            axis = 1
                            service.beginSwitch(y0, fromLeft)
                        } else {
                            startBack(e)
                        }
                    }
                    when (axis) {
                        1 -> {
                            // Changed your mind into a sideways swipe before picking an app: it's Back.
                            if (service.ui.selected == 0 && inward > service.dp(36f) && inward > abs(dy) * 1.2f) startBack(e)
                            else service.updateSwitch(dy, this)
                        }
                        2 -> moveBack(e)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    removeCallbacks(hold)
                    velocity?.addMovement(e)
                    velocity?.computeCurrentVelocity(1000)
                    val vx = (velocity?.xVelocity ?: 0f).let { if (fromLeft) it else -it }
                    when (axis) {
                        1 -> service.commitSwitch()
                        // Back fires past the arm point, or on a quick inward flick.
                        2 -> {
                            val commit = pulled(e) > service.dp(BACK_ARM_DP) ||
                                (pulled(e) > service.dp(20f) && vx > service.dp(500f))
                            if (!commit) service.logGesture("Back swipe too short (${(pulled(e) / service.dp(1f)).toInt()}dp)")
                            service.endBack(commit)
                        }
                    }
                    axis = 0
                    velocity?.recycle(); velocity = null
                }
                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(hold)
                    if (axis == 1) service.cancelSwitch()
                    // The system took the touch away mid-swipe: its own back gesture won.
                    if (axis == 2) {
                        service.logGesture("Back swipe taken by the system at ${(pulled(e) / service.dp(1f)).toInt()}dp")
                        service.endBack(commit = false)
                    }
                    axis = 0
                    velocity?.recycle(); velocity = null
                }
            }
            return true
        }
    }
}
