package dev.coollauncher.edge

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.os.Process
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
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

    /** Drops the cached system-service handles, so the next call reconnects through Shizuku. */
    private fun forget() { taskManager = null; inputManager = null }

    init {
        // If Shizuku restarts (or vivo drops its connection), the old handles are dead; without
        // this the switcher and Back failed until the launcher was killed.
        runCatching {
            Shizuku.addBinderReceivedListener { forget() }
            Shizuku.addBinderDeadListener { forget() }
        }
    }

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
    fun recentTasks(context: Context, max: Int = 16): List<RecentTask> =
        try { loadRecentTasks(context, max) } catch (e: Throwable) { forget(); throw e }

    private fun loadRecentTasks(context: Context, max: Int): List<RecentTask> {
        val tm = taskManager()
        val userId = Process.myUid() / 100_000
        // Some OEM builds change this method's parameters, so find it by name and shape:
        // the standard one is (int maxNum, int flags, int userId).
        val method = tm.javaClass.methods
            .filter { it.name == "getRecentTasks" && it.parameterTypes.all { p -> p == Int::class.javaPrimitiveType } }
            .minByOrNull { abs(it.parameterCount - 3) }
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

    /**
     * Resumes [task] exactly where it was. Returns false if the system refused, so the caller
     * can fall back to opening the app normally.
     *
     * startActivityFromRecents reports failure with its result code instead of throwing: negative
     * ones are errors, and from 100 on Android dropped the request (100 cancelled, 102 aborted).
     * (moveTaskToFront is not used: Android silently ignores it from the background, which made
     * switches look like they did nothing.)
     */
    fun switchTo(context: Context, task: RecentTask): Boolean = runCatching {
        val tm = taskManager()
        val m = tm.javaClass.getMethod("startActivityFromRecents", Int::class.java, Bundle::class.java)
        val result = m.invoke(tm, task.taskId, null) as? Int ?: 0
        result in 0..99
    }.getOrElse { forget(); false }

    /** Opens an app the way its icon does, with the shell's rights. Null if it failed. */
    fun launch(activity: ComponentName): String? =
        shell("am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n '${activity.flattenToString()}'", timeoutMs = 2500)

    /** Removes a task from Recents (the same as swiping its card away). */
    fun removeTask(taskId: Int): Boolean = runCatching {
        val tm = taskManager()
        tm.javaClass.getMethod("removeTask", Int::class.java).invoke(tm, taskId) as? Boolean ?: false
    }.getOrDefault(false)

    private val shellPool = Executors.newCachedThreadPool()

    /**
     * Runs a shell command with Shizuku's rights. Returns its output, or null if it failed or
     * took longer than [timeoutMs] (a hung command used to block the edge bar's whole queue).
     * (Shizuku keeps newProcess private in this version, hence the reflection.)
     */
    fun shell(vararg cmd: String, timeoutMs: Long = 4000): String? = run(timeoutMs) {
        val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        m.invoke(null, arrayOf("sh", "-c", cmd.joinToString(" ")), null, null) as java.lang.Process
    }

    /** [start]s a process and waits for it. One that takes too long is destroyed, even if it was still starting. */
    internal fun run(timeoutMs: Long, start: () -> java.lang.Process): String? {
        val proc = AtomicReference<java.lang.Process?>()
        val over = AtomicBoolean()
        fun destroy() { runCatching { proc.getAndSet(null)?.destroy() } }
        val job = shellPool.submit<String?> {
            val p = start()
            proc.set(p)
            if (over.get()) { destroy(); return@submit null }
            // Errors have their own pipe, and a command stops dead once nobody empties it.
            shellPool.execute { runCatching { p.errorStream.use { e -> val b = ByteArray(4096); while (e.read(b) >= 0) Unit } } }
            val out = p.inputStream.bufferedReader().use { it.readText() }
            if (p.waitFor() == 0) out.trim() else null
        }
        return runCatching { job.get(timeoutMs, TimeUnit.MILLISECONDS) }
            .getOrElse { over.set(true); job.cancel(true); destroy(); null }
    }

    @Volatile private var inputManager: Any? = null
    @Volatile var lastInputError: String? = null
        private set

    private fun inputManager(): Any {
        inputManager?.let { return it }
        HiddenApiBypass.addHiddenApiExemptions("")
        val binder: IBinder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("input"))
        val stub = Class.forName("android.hardware.input.IInputManager\$Stub")
        val im = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        inputManager = im
        return im
    }

    /**
     * Presses a key (Back, Home, Recents) as the system would, through the input service with
     * Shizuku's rights. A direct binder call: no shell process to spawn, so it's instant and
     * can't hang. Falls back to `input keyevent` if the binder call fails.
     */
    fun pressKey(code: Int): Boolean {
        val ok = runCatching {
            val im = inputManager()
            val inject = im.javaClass.methods.first { it.name == "injectInputEvent" && it.parameterTypes.size == 2 }
            val now = SystemClock.uptimeMillis()
            for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                val ev = KeyEvent(
                    now, now, action, code, 0, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                    KeyEvent.FLAG_FROM_SYSTEM or KeyEvent.FLAG_VIRTUAL_HARD_KEY,
                    InputDevice.SOURCE_KEYBOARD,
                )
                val sent = inject.invoke(im, ev, 0) as? Boolean ?: true // 0 = async
                if (!sent) error("injectInputEvent refused key $code")
            }
            true
        }.getOrElse { e ->
            forget()
            val root = generateSequence(e) { it.cause }.last()
            lastInputError = "${root.javaClass.simpleName}: ${root.message}".take(160)
            false
        }
        if (ok) { lastInputError = null; return true }
        return shell("input keyevent $code", timeoutMs = 2500) != null
    }

    /**
     * Android only lets an app keep about 200dp of each screen edge away from the system back
     * gesture; past that, the system's back takes over, which is why the top and bottom of the
     * strips fell through to Funtouch's gesture. The limit is a system setting that the shell
     * may change, so with Shizuku we raise it to cover the whole strip.
     */
    /**
     * Tries to lift the ~200dp cap on how much of each edge an app may keep from the system
     * back gesture, so the whole strip can own back. Returns the limit the system reports AFTER
     * we try (so the caller can tell whether the OEM honoured it): the raised value on success,
     * the unchanged value if the OEM reverts it, or -1 if the shell call failed.
     */
    fun raiseGestureExclusionLimit(): Int {
        val key = "window_manager system_gesture_exclusion_limit_dp"
        val before = shell("device_config get $key") ?: return -1 // shell/Shizuku not usable
        if ((before.toIntOrNull() ?: 0) < GESTURE_LIMIT_DP) {
            shell("device_config put $key $GESTURE_LIMIT_DP")
        }
        return shell("device_config get $key")?.toIntOrNull() ?: (before.toIntOrNull() ?: 0)
    }

    private const val GESTURE_LIMIT_DP = 1200


    private fun homePackages(context: Context): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(intent, 0).mapTo(HashSet()) { it.activityInfo.packageName } + context.packageName -
            "com.android.settings" // it stands in for home during start-up, but it's an app like any other
    }
}
