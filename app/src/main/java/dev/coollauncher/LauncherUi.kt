package dev.coollauncher

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.viewModelScope
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.Backup
import dev.coollauncher.data.Search
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.data.UnlockFx
import dev.coollauncher.edge.EdgeBarService
import dev.coollauncher.edge.EdgeLog
import dev.coollauncher.edge.EdgeSwitch
import dev.coollauncher.edge.EdgeTileService
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import dev.coollauncher.system.AppUsage
import dev.coollauncher.system.Permissions
import dev.coollauncher.system.Place
import dev.coollauncher.system.PurgeResult
import dev.coollauncher.system.QuietNight
import dev.coollauncher.system.RamCleaner
import dev.coollauncher.system.SystemActions
import dev.coollauncher.system.VaultLock
import dev.coollauncher.system.Weather
import dev.coollauncher.ui.components.launchOptions
import dev.coollauncher.ui.neon.Ad
import dev.coollauncher.ui.neon.AdTap
import dev.coollauncher.ui.neon.TARGET_LOCK_MS
import dev.coollauncher.ui.neon.airAd
import dev.coollauncher.ui.neon.forecastAd
import dev.coollauncher.ui.neon.screenTimeAd
import dev.coollauncher.ui.neon.waiting
import dev.coollauncher.ui.settings.SettingsActions
import dev.coollauncher.update.UpdateState
import dev.coollauncher.update.Updater
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What's open on top of home, the drawer or settings. One at a time. */
sealed interface Sheet {
    data object Vault : Sheet
    data object Permissions : Sheet
    data object LostHome : Sheet
    data object WeatherPlace : Sheet
    data object Games : Sheet
    data object Food : Sheet
    data object PurgeRules : Sheet
    data class Move(val app: AppInfo) : Sheet
    data class Rename(val group: String) : Sheet
    data class Restore(val backup: Backup) : Sheet
    data class Swipe(val slot: SwipeSlot) : Sheet
    /** Package to when it was last used. */
    data class Unused(val last: Map<String, Long>) : Sheet
}

/** The launcher's screen: what's open, what's playing out, and everything a tap can set off. */
@Stable
class LauncherUi(
    val vm: LauncherViewModel,
    private val context: Context,
    val view: View,
    private val scope: CoroutineScope,
) : SettingsActions {
    private val prefs = vm.prefs

    var settingsOpen by mutableStateOf(false)
    var sheet by mutableStateOf<Sheet?>(null)
    /** Goes up each time you come back to home, which then boots in again. */
    var bootKey by mutableIntStateOf(0)
    var contactsOn by mutableStateOf(Search.canReadContacts(context))
    /** Do Not Disturb, however it was turned on. */
    var quiet by mutableStateOf(QuietNight.isOn(context))
    /** Goes up when the edge bar log has a new line worth reading. */
    var logTick by mutableIntStateOf(0)
        private set

    /** Android's own permission and home app questions, set by the screen that can ask them. */
    var onAskMic: () -> Unit = {}
    var onAskHome: () -> Unit = {}
    var onAskContacts: () -> Unit = {}
    var onSaveBackup: () -> Unit = {}
    var onSaveSetup: () -> Unit = {}
    var onPickBackup: () -> Unit = {}

    private fun toast(text: String, long: Boolean = false) = Toast.makeText(context, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    private val shizukuReady get() = vm.shizuku.value == ShizukuState.Ready

    // ---- Opening apps ----

    /** The icon you tapped, while the target lock closes on it. */
    var lockTarget by mutableStateOf<Rect?>(null)
        private set
    val lock = Animatable(0f)

    /** Tapping an app plays the target lock first, then the app fades in over the frame. */
    fun launch(app: AppInfo, bounds: Rect?) {
        val (rect, options) = launchOptions(view, bounds)
        if (bounds == null || lockTarget != null) return vm.launch(app, rect, options)
        scope.launch {
            lockTarget = bounds
            lock.snapTo(0f)
            lock.animateTo(1f, tween(TARGET_LOCK_MS, easing = LinearEasing))
            vm.launch(app, rect, ActivityOptions.makeCustomAnimation(context, android.R.anim.fade_in, android.R.anim.fade_out).toBundle())
            delay(700)
            lockTarget = null
        }
    }

    /** What a sideways swipe opens: its own app, the top one on its side, or that side's default. */
    fun openSwipe(slot: SwipeSlot) {
        val app = vm.swipeApps.value.let { it[slot] ?: it[slot.top] }
        when {
            app != null -> launch(app, null)
            slot.right -> {
                val feed = context.packageManager.getLaunchIntentForPackage(LauncherViewModel.GOOGLE_APP)
                if (feed == null || !SystemActions.start(context, feed)) SystemActions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
            }
            else -> {
                toast("Stage Z-Tune isn't installed. Choose an app for this swipe.", long = true)
                sheet = Sheet.Swipe(slot)
            }
        }
    }

    // ---- Double tap to sleep ----

    /** 0..1 while the "jack out" animation plays, before the screen turns off. */
    val power = Animatable(0f)

    /** Plays "jack out", then turns the screen off through Shizuku. */
    fun sleepNow() {
        if (power.isRunning) return
        if (!shizukuReady) return toast("Double tap to sleep needs Shizuku running")
        scope.launch {
            val ms = when (prefs.unlockFx.value) { UnlockFx.Off -> 0; UnlockFx.Subtle -> 560; UnlockFx.Full -> 820 }
            if (ms > 0) power.animateTo(1f, tween(ms, easing = LinearEasing))
            withContext(Dispatchers.IO) { ShizukuTasks.pressKey(KeyEvent.KEYCODE_SLEEP) }
            delay(700)
            power.snapTo(0f)
        }
    }

    // ---- Clearing RAM ----

    var purging by mutableStateOf(false)
        private set
    var purgeResult by mutableStateOf<String?>(null)
        private set

    fun clearRam() {
        if (purging) return
        purging = true
        scope.launch {
            val started = System.currentTimeMillis()
            val playing = vm.media.state.value?.sessionKey?.substringBefore('|')
            val r = runCatching { RamCleaner.clear(context, prefs.purgeKeep.value, prefs.purgeForce.value, playing) }.getOrElse { PurgeResult(0, 0, false) }
            // Keep the quickhack on screen long enough to read.
            delay((2200L - (System.currentTimeMillis() - started)).coerceAtLeast(0L))
            purging = false
            val freed = if (r.freedBytes > 50L shl 20) "Freed %.1f GB".format(r.freedBytes / 1_073_741_824f) else "Freed under 0.1 GB"
            purgeResult = if (r.viaShizuku) "$freed, stopped ${r.stopped} apps" else "$freed (limited without Shizuku)"
            delay(3000)
            purgeResult = null
        }
    }

    fun openNotifications() = SystemActions.expandNotifications(context)

    // ---- Do Not Disturb, from the landmark ----

    fun toggleQuiet() {
        if (!quiet) return toast(if (QuietNight.on(context)) "Do Not Disturb on" else "Allow Do Not Disturb for Cool Launcher, then tap the tower again")
        scope.launch {
            QuietNight.off(context)
            delay(500)
            // Started by you in Android, not here: only the system may end that one.
            if (QuietNight.isOn(context) && shizukuReady) {
                withContext(Dispatchers.IO) { runCatching { ShizukuTasks.shell("cmd", "notification", "set_dnd", "off") } }
                delay(500)
            }
            quiet = QuietNight.isOn(context)
            if (!quiet) toast("Do Not Disturb off")
            else { toast("This one was turned on in Android. Turn it off here"); SystemActions.expandNotifications(context) }
        }
    }

    // ---- Holograms ----

    /** What a hologram sells, delivered. Home handles RAM itself. An ad in return is shown in its place. */
    suspend fun deliver(ad: Ad): Ad? {
        val place = Place.decode(prefs.weatherPlace.value)
        when (ad.tap) {
            AdTap.BatterySaver -> SystemActions.start(context, Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
            AdTap.EdgeOn -> if (!EdgeSwitch.set(context, true)) Permissions.openOverlay(context)
            AdTap.Shizuku -> connectShizuku()
            AdTap.Update -> vm.update.value.waitingRelease?.let { release ->
                if (!Permissions.canInstallUpdates(context)) return@let Updater.openInstallPermission(context)
                vm.installUpdate(release).join()
                (vm.update.value as? UpdateState.Failed)?.let { return Ad("SURGERY FAILED", it.message, "失敗", 1, brand = ad.brand) }
                return waiting(AdTap.Update)
            }
            AdTap.Forecast -> if (place != null) return forecastAd(Weather.forecast(place)) else sheet = Sheet.WeatherPlace
            AdTap.Air -> if (place != null) return airAd(Weather.air(place)) else sheet = Sheet.WeatherPlace
            AdTap.ScreenTime -> if (allowedUsage()) return screenTime()
            AdTap.Unused -> if (allowedUsage()) {
                val found = withContext(Dispatchers.IO) { AppUsage.unused(context, vm.visibleApps.value.map { it.packageName }) }
                if (found.isEmpty()) return Ad("YOU USE IT ALL", "Every app you installed was opened this month.", "全部", 7, brand = ad.brand)
                sheet = Sheet.Unused(found)
            }
            AdTap.Sleep -> if (QuietNight.start(context)) {
                // Holograms are off from here on, so a toast has to say it.
                toast("Do Not Disturb until you unlock after 6 AM")
                if (shizukuReady) sleepNow()
            }
            AdTap.Alarms -> SystemActions.openAlarms(context)
            AdTap.Food -> vm.app(prefs.foodApp.value)?.let { launch(it, null) } ?: run { sheet = Sheet.Food }
            AdTap.NextSong -> vm.media.next()
            AdTap.Next, AdTap.ClearRam, AdTap.CoolDown -> Unit
        }
        return null
    }

    private fun allowedUsage() = Permissions.hasUsageAccess(context).also { if (!it) Permissions.openUsageAccess(context) }

    private suspend fun screenTime(): Ad {
        val day = withContext(Dispatchers.IO) { AppUsage.today(context) }
        // Only apps you'd recognise, and none from the Vault; the rest still count towards the total.
        val names = vm.visibleApps.value.associate { it.packageName to it.label }
        val top = day.entries.filter { it.key in names && it.value >= 60_000L }.sortedByDescending { it.value }.take(3).map { names.getValue(it.key) to it.value }
        return screenTimeAd(day.values.sum(), top)
    }

    // ---- What the settings and permission pages ask for ----

    override fun open(sheet: Sheet) { this.sheet = sheet }
    override fun openVault() {
        if (prefs.vaultLock.value) VaultLock.ask(context, "Unlock to see your hidden apps") { sheet = Sheet.Vault } else sheet = Sheet.Vault
    }
    override fun openPermissions() { settingsOpen = false; sheet = Sheet.Permissions }
    override fun askMic() = onAskMic()
    override fun makeDefault() = onAskHome()
    override fun allowMedia() = SystemActions.openMediaAccessSettings(context)
    override fun pickWallpaper() = SystemActions.pickWallpaper(context)
    override fun allowEdgeBar() = Permissions.startEdgeBar(context)

    override fun setEdgeBar(on: Boolean) {
        prefs.setEdgeBar(on)
        runService(on)
    }

    override fun setUnlockFx(fx: UnlockFx) {
        prefs.unlockFx.set(fx)
        runService(fx != UnlockFx.Off)
    }

    /** The strips and the unlock animation share one service, so it stops only when neither needs it. */
    private fun runService(needed: Boolean) {
        if (needed) Permissions.startEdgeBar(context) else if (!EdgeBarService.wanted(context)) EdgeBarService.stop(context)
    }

    override fun previewUnlockFx() {
        if (Permissions.edgeOverlayGranted(context)) {
            settingsOpen = false
            EdgeBarService.previewUnlockFx(context)
        } else Permissions.openOverlay(context)
    }

    override fun setVaultLock(on: Boolean) {
        if (on) prefs.vaultLock.set(true) else VaultLock.ask(context, "Unlock to turn the lock off") { prefs.vaultLock.set(false) }
    }

    override fun setDots(on: Boolean) {
        prefs.dots.set(on)
        if (on && !vm.mediaAccess.value) allowMedia()
    }

    /** Refused twice, Android stops asking and only its own settings page can change it. */
    override fun manageContacts() = if (contactsOn || prefs.contactsAsked.value) SystemActions.openOwnAppInfo(context) else onAskContacts()

    override fun addTile() {
        if (!EdgeTileService.offer(context)) toast("Open Quick Settings, tap Edit and drag in \"Edge bar\"", long = true)
    }

    override fun connectShizuku() {
        val pkg = ShizukuTasks.SHIZUKU_PACKAGE
        when (vm.shizuku.value) {
            ShizukuState.NeedsPermission -> ShizukuTasks.requestPermission()
            ShizukuState.NotRunning -> context.packageManager.getLaunchIntentForPackage(pkg)?.let { SystemActions.start(context, it) }
            ShizukuState.NotInstalled -> if (!SystemActions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))))
                SystemActions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
            ShizukuState.Ready -> Unit
        }
    }

    override fun checkUpdates() { vm.checkForUpdates() }
    override fun installUpdate() {
        val u = vm.update.value
        (u.waitingRelease ?: (u as? UpdateState.Failed)?.release)?.let { vm.installUpdate(it) }
    }
    override fun allowInstalls() { Updater.openInstallPermission(context) }
    override fun restart() = SystemActions.restartLauncher(context)

    /** A backup names your hidden apps, so it takes the same key as the Vault. */
    override fun saveBackup() = withVault("Unlock to back up your hidden apps too") { pickFile(onSaveBackup) }
    override fun saveSetup() = pickFile(onSaveSetup)
    override fun pickBackup() = pickFile(onPickBackup)

    private fun withVault(why: String, then: () -> Unit) = if (prefs.vaultLock.value && prefs.hiddenPackages.value.isNotEmpty()) VaultLock.ask(context, why, then) else then()
    private fun pickFile(ask: () -> Unit) { runCatching(ask).onFailure { toast("This phone has no app for picking files", long = true) } }

    fun writeBackup(to: Uri, forFriend: Boolean) {
        vm.viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(to, "wt")!!.use { it.write(Backup.write(prefs, Updater.currentVersion, forFriend).toByteArray()) } }.isSuccess
            }
            toast(if (!ok) "Couldn't write that file. Try another folder." else if (forFriend) "Setup saved. Send that file to your friend." else "Backup saved")
        }
    }

    fun readBackup(from: Uri) {
        vm.viewModelScope.launch {
            val backup = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(from)!!.use { s ->
                        val out = ByteArrayOutputStream()
                        val part = ByteArray(16 * 1024)
                        while (out.size() <= Backup.MAX_BYTES) { val n = s.read(part); if (n < 0) break; out.write(part, 0, n) }
                        if (out.size() > Backup.MAX_BYTES) null else Backup.read(prefs, out.toString("UTF-8"))
                    }
                }.getOrNull()
            }
            if (backup == null) toast("That isn't a Cool Launcher backup, or it's damaged", long = true) else sheet = Sheet.Restore(backup)
        }
    }

    fun restore(b: Backup) {
        val go: () -> Unit = {
            vm.viewModelScope.launch {
                if (withContext(Dispatchers.IO) { prefs.restore(b) }) restart() else toast("Couldn't save the settings. Is the phone's storage full?", long = true)
            }
        }
        if (b.touchesVault) withVault("Unlock to replace your hidden apps", go) else go()
    }

    override fun testBack() {
        toast("Pressing Back in 3 seconds…")
        scope.launch {
            delay(3000)
            val ok = withContext(Dispatchers.IO) { ShizukuTasks.pressKey(KeyEvent.KEYCODE_BACK) }
            val why = ShizukuTasks.lastInputError ?: "Shizuku not connected"
            EdgeLog.add(context, if (ok) "Test Back: key sent" else "Test Back FAILED: $why")
            logTick++
            if (!ok) toast("Back failed: $why", long = true)
        }
    }
}

/** An update that's found and only needs your go-ahead. */
internal val UpdateState.waitingRelease get() = when (this) {
    is UpdateState.Available -> release
    is UpdateState.NeedsPermission -> release
    else -> null
}
