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

    /** Removes a task from Recents (the same as swiping its card away). */
    fun removeTask(taskId: Int): Boolean = runCatching {
        val tm = taskManager()
        tm.javaClass.getMethod("removeTask", Int::class.java).invoke(tm, taskId) as? Boolean ?: false
    }.getOrDefault(false)

    /**
     * Runs a shell command with Shizuku's rights. Returns its output, or null if it failed.
     * (Shizuku keeps newProcess private in this version, hence the reflection.)
     */
    fun shell(vararg cmd: String): String? = runCatching {
        val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        val p = m.invoke(null, arrayOf("sh", "-c", cmd.joinToString(" ")), null, null) as java.lang.Process
        val out = p.inputStream.bufferedReader().use { it.readText() }
        if (p.waitFor() == 0) out.trim() else null
    }.getOrNull()

    /**
     * Android only lets an app keep about 200dp of each screen edge away from the system back
     * gesture; past that, the system's back takes over, which is why the top and bottom of the
     * strips fell through to Funtouch's gesture. The limit is a system setting that the shell
     * may change, so with Shizuku we raise it to cover the whole strip.
     */
    fun raiseGestureExclusionLimit(): Boolean {
        val key = "window_manager system_gesture_exclusion_limit_dp"
        if ((shell("device_config get $key")?.toIntOrNull() ?: 0) >= GESTURE_LIMIT_DP) return true
        shell("device_config put $key $GESTURE_LIMIT_DP") ?: return false
        return (shell("device_config get $key")?.toIntOrNull() ?: 0) >= GESTURE_LIMIT_DP
    }

    private const val GESTURE_LIMIT_DP = 1200

    /**
     * Switches an accessibility service off and on again. After its process dies (an app update,
     * a background cleaner, a crash), Android marks the service "not working" and won't start it
     * again by itself; re-enabling it is the only way back, and the shell may do that.
     */
    fun restartAccessibilityService(component: String): Boolean {
        val key = "enabled_accessibility_services"
        val current = shell("settings get secure $key")?.takeIf { it != "null" }.orEmpty()
        val others = current.split(':').filter { it.isNotBlank() && !it.equals(component, ignoreCase = true) }
        val off = if (others.isEmpty()) "settings delete secure $key" else "settings put secure $key '${others.joinToString(":")}'"
        shell(off) ?: return false
        Thread.sleep(400)
        shell("settings put secure $key '${(others + component).joinToString(":")}'") ?: return false
        shell("settings put secure accessibility_enabled 1")
        return true
    }

    private fun homePackages(context: Context): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(intent, 0).mapTo(HashSet()) { it.activityInfo.packageName } + context.packageName
    }
}
