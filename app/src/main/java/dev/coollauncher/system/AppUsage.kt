package dev.coollauncher.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.provider.Settings
import dev.coollauncher.edge.ShizukuTasks
import java.time.LocalDate
import java.time.ZoneId

/** What usage access can tell you about yourself. Read only when you ask, and never sent anywhere. */
object AppUsage {
    /** One app screen coming to the front ([front]) or leaving it. */
    data class Shift(val pkg: String, val at: Long, val front: Boolean)

    /** Time in front per app between [from] and [to]. Only one app counts at a time. */
    fun tally(shifts: List<Shift>, from: Long, to: Long): Map<String, Long> {
        val out = HashMap<String, Long>()
        var pkg: String? = null
        var since = from
        fun close(at: Long) { pkg?.let { out[it] = (out[it] ?: 0L) + (at - since).coerceAtLeast(0L) }; pkg = null }
        shifts.forEachIndexed { i, s ->
            if (s.front) { close(s.at); pkg = s.pkg; since = s.at }
            // The day began inside this app.
            else if (i == 0) out[s.pkg] = s.at - from
            else if (s.pkg == pkg) close(s.at)
        }
        close(to)
        return out
    }

    fun today(context: Context): Map<String, Long> {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val from = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val to = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(from, to) }.getOrNull() ?: return emptyMap()
        val e = UsageEvents.Event()
        val shifts = ArrayList<Shift>()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> shifts += Shift(e.packageName, e.timeStamp, true)
                UsageEvents.Event.ACTIVITY_PAUSED -> shifts += Shift(e.packageName, e.timeStamp, false)
            }
        }
        return tally(shifts, from, to) - context.packageName
    }

    private const val DAY = 24 * 3600_000L

    /** Apps you installed that haven't been used in a month, with when they last were (0 = no record). */
    fun unused(context: Context, packages: Collection<String>): Map<String, Long> {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        val now = System.currentTimeMillis()
        val used = runCatching { usm.queryAndAggregateUsageStats(now - 365 * DAY, now) }.getOrNull().orEmpty()
        // No record of anything means no access, not an unused phone.
        if (used.isEmpty()) return emptyMap()
        val keep = setOf(context.packageName, ShizukuTasks.SHIZUKU_PACKAGE) +
            setOfNotNull(Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/'))
        return packages.toSet().mapNotNull { pkg ->
            val info = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
            val system = (info.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0
            val last = used[pkg]?.lastTimeUsed ?: 0L
            if (pkg in keep || system || now - info.firstInstallTime < 30 * DAY || now - last < 30 * DAY) null else pkg to last
        }.toMap()
    }
}
