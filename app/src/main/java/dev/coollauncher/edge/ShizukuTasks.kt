package dev.coollauncher.edge

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

enum class ShizukuState { NotInstalled, NotRunning, NeedsPermission, Ready }

data class RecentTask(val taskId: Int, val packageName: String, val component: ComponentName?, val baseIntent: Intent?)

/**
 * Talks to the system's task manager with shell rights borrowed from Shizuku, which is what
 * lets a launcher list other apps' tasks and bring one back to the front.
 */
object ShizukuTasks {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val PERMISSION_CODE = 4127

    fun state(context: Context): ShizukuState {
        val installed = runCatching { context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) }.isSuccess
        if (!installed) return ShizukuState.NotInstalled
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return ShizukuState.NotRunning
        if (Shizuku.isPreV11()) return ShizukuState.NotRunning
        return if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) ShizukuState.Ready
        else ShizukuState.NeedsPermission
    }

    fun requestPermission() {
        runCatching { Shizuku.requestPermission(PERMISSION_CODE) }
    }

    @Volatile private var taskManager: Any? = null

    private fun taskManager(): Any {
        taskManager?.let { return it }
        HiddenApiBypass.addHiddenApiExemptions("")
        val binder: IBinder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("activity_task"))
        val stub = Class.forName("android.app.IActivityTaskManager\$Stub")
        val tm = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        taskManager = tm
        return tm
    }

    /** Most recent first. The first entry is usually the app on screen right now. */
    fun recentTasks(context: Context, max: Int = 16): List<RecentTask> {
        val tm = taskManager()
        val userId = Process.myUid() / 100_000
        // Some OEM builds change this method's parameters, so find it by name and shape:
        // the standard one is (int maxNum, int flags, int userId).
        val method = tm.javaClass.methods
            .filter { it.name == "getRecentTasks" && it.parameterTypes.all { p -> p == Int::class.javaPrimitiveType } }
            .minByOrNull { kotlin.math.abs(it.parameterCount - 3) }
            ?: error("getRecentTasks not found")
        // 0x0002 = RECENT_IGNORE_UNAVAILABLE
        val args: Array<Any> = when (method.parameterCount) {
            3 -> arrayOf(max + 4, 0x0002, userId)
            2 -> arrayOf(max + 4, 0x0002)
            else -> Array(method.parameterCount) { i -> if (i == 0) max + 4 else if (i == method.parameterCount - 1) userId else 0x0002 }
        }
        val result = method.invoke(tm, *args) ?: return emptyList()
        @Suppress("UNCHECKED_CAST")
        val list = (if (result is List<*>) result else result.javaClass.getMethod("getList").invoke(result)) as List<ActivityManager.RecentTaskInfo>
        val home = homePackages(context)
        return list.mapNotNull { info ->
            val component = info.baseActivity ?: info.baseIntent?.component ?: info.topActivity
            val pkg = component?.packageName ?: info.baseIntent?.`package` ?: return@mapNotNull null
            if (pkg in home || pkg == "com.android.systemui") return@mapNotNull null
            RecentTask(info.taskId, pkg, component, info.baseIntent)
        }.distinctBy { it.taskId }.take(max)
    }

    /** Brings a task back exactly as it was left, with the system's own transition. */
    /**
     * Resumes [task] exactly where it was. Returns false if the system refused, so the caller
     * can fall back to opening the app normally.
     *
     * startActivityFromRecents reports failure with a negative result code instead of throwing,
     * so the code is checked. (moveTaskToFront is not used: Android silently ignores it from
     * the background, which made switches look like they did nothing.)
     */
    fun switchTo(context: Context, task: RecentTask): Boolean = runCatching {
        val tm = taskManager()
        val m = tm.javaClass.getMethod("startActivityFromRecents", Int::class.java, Bundle::class.java)
        val result = m.invoke(tm, task.taskId, null) as? Int ?: 0
        result >= 0
    }.getOrDefault(false)

    private fun homePackages(context: Context): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(intent, 0).mapTo(HashSet()) { it.activityInfo.packageName } + context.packageName
    }
}
