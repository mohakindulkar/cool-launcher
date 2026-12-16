package dev.coollauncher.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Clears background apps to free memory, from the RAM bar.
 *
 * With Shizuku: `am kill-all`, which stops every background process the system considers
 * safe to stop (never the app on screen, and never system services).
 * Without it: Android lets an app stop other apps' cached background processes one package
 * at a time, which frees less but still helps.
 */
object RamCleaner {
    /** Bytes freed (0 if nothing changed). */
    suspend fun clear(context: Context): Long = withContext(Dispatchers.IO) {
        val am = context.getSystemService(ActivityManager::class.java) ?: return@withContext 0L
        fun avail() = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        val before = avail()
        val viaShizuku = ShizukuTasks.state(context) == ShizukuState.Ready && ShizukuTasks.shell("am kill-all") != null
        if (!viaShizuku) {
            val keep = homePackages(context) + context.packageName
            context.packageManager.getInstalledApplications(0)
                .map { it.packageName }
                .filter { it !in keep }
                .forEach { runCatching { am.killBackgroundProcesses(it) } }
        }
        delay(900) // let the system reclaim the memory before measuring
        (avail() - before).coerceAtLeast(0L)
    }

    private fun homePackages(context: Context): Set<String> =
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
            .mapTo(HashSet()) { it.activityInfo.packageName }
}
