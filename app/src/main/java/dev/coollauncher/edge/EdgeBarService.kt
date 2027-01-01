package dev.coollauncher.edge

import android.app.KeyguardManager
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
import android.content.res.Configuration
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import dev.coollauncher.data.Accent
import dev.coollauncher.data.AppRepository
import dev.coollauncher.data.EdgeHandle
import dev.coollauncher.data.UnlockFx
import dev.coollauncher.system.HighRefresh
import dev.coollauncher.system.Memory
import dev.coollauncher.system.Permissions
import dev.coollauncher.system.QuietNight
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * How much of the screen's height each edge strip covers, centred. Back works anywhere on it;
 * outside it, Funtouch's own back gesture takes over.
 */
private const val EDGE_STRIP_FRACTION = 0.94f

/** Marks the look after a switch, so a new touch can call it off. */
private const val CHECK = "check"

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
            set(v) {
                field = v
                if (!v) timesLeftHome++
                instance?.let { s -> s.main.post { if (v) s.onLauncherResumed() else s.games.watchUpright(3_000) } }
            }
        @Volatile private var timesLeftHome = 0


        @Volatile private var instance: EdgeBarService? = null

        /** The launcher closed apps (the RAM bar), so the switcher's list is out of date. */
        fun recentsChanged() { instance?.loadTasks() }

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
            return p.getBoolean(EdgeSwitch.ENABLED, true) ||
                p.getInt("unlock_fx", UnlockFx.Full.ordinal) != UnlockFx.Off.ordinal
        }
    }

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    /** Reading Recents and switching get their own thread: shell commands on [io] can take seconds. */
    private val switching = Executors.newSingleThreadExecutor()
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
                Intent.ACTION_USER_PRESENT -> { QuietNight.endIfMorning(this@EdgeBarService); false }
                else -> keyguardLocked()
            }
            refreshHandle()
            if (i.action == Intent.ACTION_SCREEN_OFF) { unlock.remove(); unlock.arm() }
            if (wasLocked && !screenLocked) unlock.play()
            if (screenLocked && i.action == Intent.ACTION_SCREEN_ON) main.post(unlockWatch)
        }
    }

    private fun keyguardLocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    /**
     * vivo doesn't always send "user present" after an unlock, which left the strips hidden
     * until the launcher was restarted. While the screen is on and we think it's locked, look at
     * the keyguard every half second and bring the strips back as soon as it's gone.
     */
    private val unlockWatch: Runnable = object : Runnable {
        override fun run() {
            if (!screenLocked) return
            val interactive = getSystemService(PowerManager::class.java)?.isInteractive == true
            if (!interactive) return // screen went off again; SCREEN_ON restarts the watch
            if (!keyguardLocked()) {
                screenLocked = false
                EdgeLog.add(this@EdgeBarService, "Unlocked: strips back")
                refreshHandle()
                unlock.play()
                reclaimSoon()
            } else {
                main.postDelayed(this, 120)
            }
        }
    }

    /** Called by the launcher when it comes to the front: if it's showing, the phone is unlocked. */
    fun onLauncherResumed() {
        games.atHomeNow()
        loadTasks()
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
        main.postDelayed({ ensureGestureLimit(); loadTasks() }, 1200)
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
        if (intent?.action == ACTION_PREVIEW_FX) main.postDelayed({ unlock.play(preview = true) }, 350)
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

    /** The real Recents list from Shizuku as last read. Null: not known, which isn't the same as empty. */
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

    /** Reads Recents again. The strip asks as soon as a finger lands, so the list is fresh when the rail opens. */
    fun loadTasks() = switching.execute {
        shizukuTasks = if (ShizukuTasks.state(this) != ShizukuState.Ready) null
        else runCatching { ShizukuTasks.recentTasks(this) }
            .onSuccess { if ("shizuku_error" in prefs) prefs.edit().remove("shizuku_error").apply() }
            .onFailure(::noteShizukuError)
            .getOrNull()
        val items = fromShizuku(shizukuTasks ?: return@execute)
        main.post {
            // Never swap the list under a finger that has had time to read it.
            if (ui.active && (ui.selected <= 0 || SystemClock.uptimeMillis() - openedAt < 300)) {
                ui.selected = ui.selected.coerceAtMost((items.size - 2).coerceAtLeast(0))
                showTasks(items)
            }
        }
    }

    private fun showTasks(items: List<EdgeItem>) {
        ui.items = items
        ui.usingShizuku = true
        ui.hint = if (items.size == 1) "No apps open" else null
    }

    private fun noteShizukuError(e: Throwable) {
        val root = generateSequence(e) { it.cause }.last()
        prefs.edit().putString("shizuku_error", "${root.javaClass.simpleName}: ${root.message}".take(200)).apply()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!portrait) unlock.remove()
        games.turned()
        if (games.active) return
        refreshHandle()
        reclaimSoon()
    }

    // ---- Game mode ----

    private val games by lazy { GameWatch(this, prefs, main, io, ::enterGameMode, ::exitGameMode) }
    private val displays by lazy { getSystemService(DisplayManager::class.java) }

    /** The edge windows exist only while the bar is on and no game is; then nothing is drawn over other apps. */
    private fun syncBar() {
        if (prefs.getBoolean(EdgeSwitch.ENABLED, true) && !games.active) {
            if (handleView == null) { addPanel(); addHandle(fromLeft = false); addHandle(fromLeft = true); reclaimSoon() }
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
        ui.backHeld = false
        ui.items = emptyList()
    }

    /** Removes every window this service owns and frees what it can, until the game ends. */
    private fun enterGameMode(pkg: String) {
        main.removeCallbacks(reclaim)
        main.removeCallbacks(hidePanel)
        main.removeCallbacks(unlockWatch)
        unlock.remove()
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
        main.postDelayed({ if (games.active) Memory.giveBack() }, 2000)
        EdgeLog.add(this, "Game mode on: $pkg")
    }

    private fun exitGameMode() {
        displays?.registerDisplayListener(displayListener, main)
        GameMode.set(false, null)
        EdgeLog.add(this, "Game mode off")
        syncBar()
        reclaimSoon()
    }

    // ---- Unlock animation ----

    private val unlock by lazy { UnlockWindow(this, wm, owner, main, prefs, ::keyguardLocked, blocked = { games.active || !portrait }) }

    /**
     * Watches the display itself, which also reports screen-on and screen-off events that
     * vivo doesn't broadcast (the proximity sensor during calls). Whenever the screen comes on
     * with an animation waiting, make sure something will start it or take it away, so it can
     * never sit frozen on screen.
     */
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            // Cheapest test first: this also fires on every refresh-rate change.
            if (!unlock.waiting || displayId != Display.DEFAULT_DISPLAY) return
            if (displays?.getDisplay(displayId)?.state != Display.STATE_ON) return
            if (keyguardLocked()) {
                screenLocked = true
                main.removeCallbacks(unlockWatch)
                main.post(unlockWatch)
            }
            unlock.checkSoon()
        }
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
            unlock.remove()
            runCatching { displays?.unregisterDisplayListener(displayListener) }
            if (games.active) GameMode.set(false, null)
            owner.stop()
        }
        games.stop()
        io.shutdown()
        switching.shutdown()
        main.removeCallbacksAndMessages(null)
        keys.shutdown()
        super.onDestroy()
    }

    private val portrait get() = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
    internal fun dp(v: Float) = v * resources.displayMetrics.density

    /** A touch strip on one edge; the left one only does Back. It never asks for a refresh rate: it sits over every app, and would hold the screen at 120 Hz. */
    private fun addHandle(fromLeft: Boolean) {
        val params = overlayParams(
            touch = true, width = dp(if (fromLeft) 18f else 20f).toInt(), height = (resources.displayMetrics.heightPixels * EDGE_STRIP_FRACTION).toInt(),
            at = (if (fromLeft) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL,
        )
        val view = HandleView(this, fromLeft)
        if (fromLeft) { leftView = view; leftParams = params } else { handleView = view; handleParams = params }
        wm.addView(view, params)
        refreshHandle()
    }

    private fun addPanel() {
        val params = overlayParams(touch = false)
        val view = overlayView(this, owner) { EdgePanel(ui) }
        panelView = view
        // Hidden until a swipe starts. A full-screen overlay that's always there makes apps that
        // guard against tapjacking (Google's account menu, ⋮ menus, payment screens) ignore taps.
        view.visibility = View.GONE
        wm.addView(view, params)
        HighRefresh.requestOnView(view)
    }

    private val hidePanel = Runnable { showPanel(false) }

    /** The fast mode is asked for only while the panel shows, never by the hidden window. */
    private fun showPanel(on: Boolean) {
        val view = panelView ?: return
        if ((view.visibility == View.VISIBLE) == on) return
        view.visibility = if (on) View.VISIBLE else View.GONE
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        params.preferredDisplayModeId = if (on) HighRefresh.bestModeId(this) ?: 0 else 0
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun showPanel() {
        main.removeCallbacks(hidePanel)
        showPanel(true)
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
                view.systemGestureExclusionRects = listOf(Rect(0, 0, view.width, view.height))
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
        val on = prefs.getBoolean(EdgeSwitch.ENABLED, true) && !screenLocked && portrait
        val style = EdgeHandle.entries.getOrElse(prefs.getInt("edge_handle", EdgeHandle.Subtle.ordinal)) { EdgeHandle.Subtle }
        val alpha = when (style) { EdgeHandle.Visible -> 0.85f; EdgeHandle.Subtle -> 0.3f; EdgeHandle.Hidden -> 0f }
        val accent = Accent.entries.getOrElse(prefs.getInt("accent", Accent.Auto.ordinal)) { Accent.Auto }
        fun apply(view: HandleView?, params: WindowManager.LayoutParams?, enabled: Boolean) {
            if (view == null || params == null) return
            view.alphaLevel = alpha
            view.accent = accent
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
        val name = when (code) { KeyEvent.KEYCODE_BACK -> "Back"; KeyEvent.KEYCODE_HOME -> "Home"; else -> "Recents" }
        if (ShizukuTasks.state(this) != ShizukuState.Ready) {
            EdgeLog.add(this, "$name: Shizuku not connected")
            main.post { Toast.makeText(this, "Edge bar: $name needs Shizuku running", Toast.LENGTH_SHORT).show() }
            return@execute
        }
        val ok = ShizukuTasks.pressKey(code)
        val err = ShizukuTasks.lastInputError
        EdgeLog.add(this, if (ok) "$name key sent" else "$name key FAILED: ${err ?: "unknown"}")
        prefs.edit().apply {
            if (ok) remove("input_error") else putString("input_error", err ?: "Shizuku didn't run the key press")
        }.apply()
        if (!ok) main.post { Toast.makeText(this, "Edge bar: $name failed. Settings → Edge bar shows why.", Toast.LENGTH_SHORT).show() }
    }

    /** Called by the strip so the log shows whether vivo took the swipe away. */
    fun logGesture(line: String) = EdgeLog.add(this, line)

    private fun goHome() {
        if (ShizukuTasks.state(this) == ShizukuState.Ready) key(KeyEvent.KEYCODE_HOME)
        else packageManager.getLaunchIntentForPackage(packageName)
            ?.let { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    // ---- Gesture outcomes, called by HandleView ----

    private var openedAt = 0L

    fun beginSwitch(anchorY: Float, fromLeft: Boolean = false) {
        showPanel()
        ui.railFromLeft = fromLeft
        ui.anchorY = anchorY
        ui.selected = 0
        ui.zeroLaunches = homeInFront
        openedAt = SystemClock.uptimeMillis()
        ensureGestureLimit() // keep trying to own the whole edge
        val ready = ShizukuTasks.state(this) == ShizukuState.Ready
        val cached = shizukuTasks
        if (ready && cached != null) showTasks(fromShizuku(cached))
        else {
            ui.items = listOf(homeItem()) + recentWithoutShizuku()
            ui.usingShizuku = false
            ui.hint = if (ready) "Shizuku isn't answering" else "Back needs Shizuku"
        }
        ui.active = true
    }

    /** dy < 0 means the finger moved up. Each [SLOT] is one app. */
    fun updateSwitch(dy: Float) {
        val apps = ui.items.size - 1 // excluding Home
        val step = dp(SLOT)
        val next = (-dy / step).roundToInt().coerceIn(-1, (apps - 1).coerceAtLeast(0))
        ui.selected = next
    }

    fun commitSwitch() {
        val sel = ui.selected
        val item = ui.items.getOrNull(sel + 1)
        ui.switched = item != null && (sel != 0 || ui.zeroLaunches)
        ui.active = false
        hidePanelSoon()
        when {
            sel == -1 -> goHome()
            item == null || (sel == 0 && !ui.zeroLaunches) -> Unit
            item.task != null -> switchTo(item.task)
            item.pkg != null -> launchPackage(item.pkg)
        }
        if (item != null && sel >= 0) games.watchUpright(3_000)
    }

    private fun switchTo(task: RecentTask) {
        val fromHome = homeInFront
        val left = timesLeftHome
        switching.execute {
            if (!ShizukuTasks.switchTo(this, task)) return@execute openByName(task.packageName, "refused")
            // Android can say yes and do nothing. Look once: is it in front?
            main.postDelayed({
                if (ui.active || games.active) return@postDelayed
                loadTasks()
                switching.execute {
                    val front = shizukuTasks?.firstOrNull() ?: return@execute
                    if (front.packageName != task.packageName || (fromHome && timesLeftHome == left)) openByName(task.packageName, "ignored")
                }
            }, CHECK, 700)
        }
    }

    /** A new gesture: a check still waiting belongs to the last one. */
    fun touched() { main.removeCallbacksAndMessages(CHECK); loadTasks() }

    private fun openByName(pkg: String, why: String) {
        EdgeLog.add(this, "Switch to ${label(pkg)} $why, opening it instead")
        val activity = packageManager.getLaunchIntentForPackage(pkg)?.component ?: return
        // From the shell first: vivo can block an app that opens others from the background.
        if (ShizukuTasks.launch(activity) == null) main.post { launchPackage(pkg) }
    }

    fun cancelSwitch() { ui.switched = false; ui.active = false; hidePanelSoon() }

    /** Brings an app's task to the front by starting its launcher activity. */
    private fun launchPackage(pkg: String) {
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { startActivity(intent) }
    }

    fun updateBack(pull: Float, armed: Boolean, anchorY: Float, y: Float, fromLeft: Boolean) {
        showPanel()
        ui.backFromLeft = fromLeft
        ui.backAnchorY = anchorY
        ui.backY = y
        ui.backPull = pull
        ui.backArmed = armed
        ui.backHeld = true
    }

    fun endBack(commit: Boolean) {
        if (commit) key(KeyEvent.KEYCODE_BACK)
        ui.backFired = commit
        ui.backHeld = false
        if (!ui.active) hidePanelSoon()
    }

    fun recents() { key(KeyEvent.KEYCODE_APP_SWITCH) }

    private fun homeItem() = EdgeItem("Home", null, null, null)

    /** The switcher's list without Shizuku: recent apps from usage access, newest first. */
    private fun recentWithoutShizuku() = Permissions.recentPackages(this, limit = 8)
        .filter { it != packageName && launchable.getOrPut(it) { packageManager.getLaunchIntentForPackage(it) != null } }
        .map { EdgeItem(label(it), icon(it), null, it) }

    private fun fromShizuku(tasks: List<RecentTask>) = listOf(homeItem()) + tasks.map { EdgeItem(label(it.packageName), icon(it.packageName), it, it.packageName) }

    @Synchronized private fun label(pkg: String) = labelCache.getOrPut(pkg) {
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    }

    @Synchronized private fun icon(pkg: String) = iconCache.getOrPut(pkg) {
        runCatching { AppRepository.glyph(packageManager.getApplicationIcon(pkg)) }.getOrNull()
    }
}
