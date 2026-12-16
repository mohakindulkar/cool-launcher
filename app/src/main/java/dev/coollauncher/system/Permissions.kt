package dev.coollauncher.system

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import dev.coollauncher.edge.EdgeBarService

/** Grants the launcher asks for, how to check each one and where to send the user. */
object Permissions {

    fun canDrawOverlays(context: Context) = Settings.canDrawOverlays(context)

    fun canWriteSettings(context: Context) = Settings.System.canWrite(context)

    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun canInstallUpdates(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun edgeServiceOn(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(context, EdgeBarService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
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

    fun openAccessibility(context: Context) = open(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    /** The "Special app access" page, where vivo groups most of these. */
    fun openSpecialAccess(context: Context) = open(context,
        Intent("android.settings.MANAGE_SPECIAL_APP_ACCESS"), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri(context)))

    private fun open(context: Context, vararg intents: Intent): Boolean =
        intents.any { SystemActions.start(context, it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    /**
     * Apps you actually opened recently, newest first, from usage events (an app counts only
     * when one of its screens came to the front, not when it merely ran in the background).
     * Looks back 8 hours. Needs usage access. Used by the edge bar when Shizuku isn't available.
     */
    fun recentPackages(context: Context, limit: Int = 8): List<String> {
        if (!hasUsageAccess(context)) return emptyList()
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - 8L * 3600 * 1000, now) }.getOrNull() ?: return emptyList()
        val homes = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0,
        ).mapTo(HashSet()) { it.activityInfo.packageName } + context.packageName + "com.android.systemui"
        val lastSeen = LinkedHashMap<String, Long>()
        val e = android.app.usage.UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED && e.packageName !in homes) {
                lastSeen[e.packageName] = e.timeStamp
            }
        }
        return lastSeen.entries.sortedByDescending { it.value }.map { it.key }
            .filter { context.packageManager.getLaunchIntentForPackage(it) != null }
            .take(limit)
    }
}
