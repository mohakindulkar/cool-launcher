package dev.coollauncher.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import dev.coollauncher.edge.EdgeBarService
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class PurgeResult(val freedBytes: Long, val stopped: Int, val viaShizuku: Boolean)

/**
 * Clears background apps to free memory, from the RAM bar.
 *
 * With Shizuku it does what "Clear all" in Recents plus a force stop would do: every app in
 * Recents is removed from Recents and force-stopped, the apps on your "always clear" list are
 * force-stopped too, and then the system drops every other cached process (`am kill-all`).
 * The phone's own launcher is force-stopped as well while Cool Launcher is the default home.
 * Without Shizuku, Android only lets an app stop other apps' cached background processes.
 *
 * Never touched: Cool Launcher, the home app in use, Shizuku, the keyboard, the music app that's
 * playing, V-Appstore, apps with an accessibility service on, persistent system apps, and anything on your
 * "never clear" list.
 */
object RamCleaner {
    suspend fun clear(
        context: Context,
        neverClear: Set<String>,
        alwaysClear: Set<String>,
        playingPackage: String?,
    ): PurgeResult = withContext(Dispatchers.IO) {
        val am = context.getSystemService(ActivityManager::class.java) ?: return@withContext PurgeResult(0, 0, false)
        fun avail() = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        val before = avail()
        val pm = context.packageManager
        val keep = buildSet {
            addAll(neverClear)
            add(context.packageName)
            add(ShizukuTasks.SHIZUKU_PACKAGE)
            add("com.android.systemui")
            add(PhoneSetup.STORE) // back within seconds, so stopping it gains nothing
            addAll(homePackages(context))
            playingPackage?.let(::add)
            // Stopping an app kills its accessibility service until it's switched on again by hand.
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?.split(':')?.mapNotNull { it.substringBefore('/').takeIf(String::isNotBlank) }?.let(::addAll)
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/')?.let(::add)
        }
        fun persistent(pkg: String) = runCatching {
            pm.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_PERSISTENT != 0
        }.getOrDefault(true)

        var stopped = 0
        val shizuku = ShizukuTasks.state(context) == ShizukuState.Ready
        if (shizuku) {
            val tasks = runCatching { ShizukuTasks.recentTasks(context, max = 60) }.getOrDefault(emptyList())
            val targets = LinkedHashSet<String>()
            for (t in tasks) {
                if (t.packageName in keep || persistent(t.packageName)) continue
                ShizukuTasks.removeTask(t.taskId)
                targets += t.packageName
            }
            targets += alwaysClear.filter { it !in keep }
            for (pkg in targets) {
                if (ShizukuTasks.shell("am force-stop $pkg") != null) stopped++
            }
            EdgeBarService.recentsChanged()
            ShizukuTasks.shell("am kill-all")
            idleStockHome(SystemActions.isDefaultHome(context), neverClear)?.let { ShizukuTasks.shell("am force-stop $it") }
        } else {
            val targets = pm.getInstalledApplications(0)
                .filter { it.packageName !in keep && it.flags and ApplicationInfo.FLAG_PERSISTENT == 0 }
                .map { it.packageName }
            for (pkg in targets) runCatching { am.killBackgroundProcesses(pkg) }
            stopped = targets.size
        }
        delay(1200) // let the system reclaim the memory before measuring
        PurgeResult((avail() - before).coerceAtLeast(0L), stopped, shizuku)
    }

    /** The phone's own launcher stays loaded with nothing to do once Cool Launcher is home. Null while it could still be in use. */
    internal fun idleStockHome(coolIsHome: Boolean, neverClear: Set<String>): String? =
        STOCK_HOME.takeIf { coolIsHome && it !in neverClear }

    /** vivo's launcher, and plain Android's. */
    private const val STOCK_HOME = "com.android.launcher3"

    private fun homePackages(context: Context): Set<String> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .mapTo(HashSet()) { it.activityInfo.packageName } - "com.android.settings"
}
