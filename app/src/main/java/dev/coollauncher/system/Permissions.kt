package dev.coollauncher.system

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import dev.coollauncher.edge.EdgeBarService

/** Grants the launcher asks for, how to check each one and where to send the user. */
object Permissions {
    /** UsageEvents.Event.ACTIVITY_DESTROYED: hidden in the SDK, but reported on most builds. */
    private const val ACTIVITY_DESTROYED = 24


    fun canDrawOverlays(context: Context) = Settings.canDrawOverlays(context)

    fun canWriteSettings(context: Context) = Settings.System.canWrite(context)

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun canInstallUpdates(context: Context) = context.packageManager.canRequestPackageInstalls()

    /** The edge bar is a "display over other apps" overlay now, not an accessibility service. */
    fun edgeOverlayGranted(context: Context) = Settings.canDrawOverlays(context)

    /** True while the edge bar's foreground overlay service is actually running. */
    fun edgeServiceRunning() = EdgeBarService.connected

    /** Turns the edge bar on: needs the overlay permission, then starts the service. */
    fun startEdgeBar(context: Context) {
        if (Settings.canDrawOverlays(context)) EdgeBarService.start(context) else openOverlay(context)
    }

    private fun pkgUri(context: Context) = Uri.parse("package:${context.packageName}")

    fun openOverlay(context: Context) = open(context,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri(context)), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))

    fun openWriteSettings(context: Context) = open(context,
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri(context)), Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS))

    fun openUsageAccess(context: Context) = open(context,
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkgUri(context)), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    fun openInstallSources(context: Context) = open(context,
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri(context)), Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES))

    /** The "Special app access" page, where vivo groups most of these. */
    fun openSpecialAccess(context: Context) = open(context,
        Intent("android.settings.MANAGE_SPECIAL_APP_ACCESS"), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(context)))

    private fun open(context: Context, vararg intents: Intent): Boolean =
        intents.any { SystemActions.start(context, it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    /** The app that came to the front last since [since], home screens included; null if nothing did. Cheap: a few seconds of events. */
    fun frontSince(context: Context, since: Long): String? {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val events = runCatching { usm.queryEvents(since, System.currentTimeMillis()) }.getOrNull() ?: return null
        val e = android.app.usage.UsageEvents.Event()
        var front: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) front = e.packageName
        }
        return front
    }

    /**
     * Your recent apps, newest first, as close to the system Recents list as Android allows
     * without Shizuku. From usage events over the last 3 days:
     *  - an app's screen coming to the front makes it recent (background work doesn't count);
     *  - each screen is tracked until it's destroyed. Swiping an app out of Recents destroys
     *    all its screens, so it drops off this list too.
     * Apps the system quietly killed in the background keep their place, as they do in Recents.
     * Needs usage access.
     */
    fun recentPackages(context: Context, limit: Int = 8): List<String> {
        if (!hasUsageAccess(context)) return emptyList()
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - 3L * 24 * 3600 * 1000, now) }.getOrNull() ?: return emptyList()
        val homes = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0,
        ).mapTo(HashSet()) { it.activityInfo.packageName } + context.packageName + "com.android.systemui"
        val alive = HashMap<String, MutableSet<String>>()
        val lastResumed = HashMap<String, Long>()
        var sawDestroyed = false
        val e = android.app.usage.UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            if (pkg in homes) continue
            val cls = e.className ?: ""
            when (e.eventType) {
                android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> {
                    alive.getOrPut(pkg) { HashSet() }.add(cls)
                    lastResumed[pkg] = e.timeStamp
                }
                android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED,
                android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED -> alive.getOrPut(pkg) { HashSet() }.add(cls)
                ACTIVITY_DESTROYED -> { sawDestroyed = true; alive[pkg]?.remove(cls) }
            }
        }
        // If this Android build never reports destroyed screens, the alive filter can't work:
        // fall back to apps opened in the last 8 hours.
        val since = now - 8L * 3600 * 1000
        return lastResumed.entries
            .filter { if (sawDestroyed) alive[it.key].orEmpty().isNotEmpty() else it.value >= since }
            .sortedByDescending { it.value }
            .map { it.key }
            .filter { context.packageManager.getLaunchIntentForPackage(it) != null }
            .take(limit)
    }
}
