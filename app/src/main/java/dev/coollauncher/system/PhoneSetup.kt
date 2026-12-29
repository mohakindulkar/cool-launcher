package dev.coollauncher.system

import android.content.Context
import android.os.Build
import android.util.Log
import dev.coollauncher.edge.EdgeLog
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import rikka.shizuku.Shizuku

/**
 * Settings the phone forgets on reboot, set again each time Shizuku starts: V-Appstore stays offline
 * and quiet (it updates itself and then takes over Play Store links), and Link to Windows stays off.
 *
 * Only on [MODEL]: these are its owner's own choices, not something to do to anyone else's phone.
 *
 * V-Appstore itself is never suspended, stopped or disabled: paused, it still catches Play Store
 * links and shows its own "App paused" screen instead.
 */
object PhoneSetup {
    const val STORE = "com.vivo.appstore"
    private const val MODEL = "I2301"
    private const val PHONE = "android.permission.READ_PHONE_STATE"
    private const val NOTIFY = "android.permission.POST_NOTIFICATIONS"

    internal val STEPS = listOf(
        "cmd connectivity set-chain3-enabled true",
        "cmd connectivity set-package-networking-enabled false $STORE",
        "pm revoke --user 0 $STORE $PHONE",
        "pm revoke --user 0 $STORE $NOTIFY",
        "pm set-permission-flags --user 0 $STORE $PHONE user-set user-fixed",
        "pm set-permission-flags --user 0 $STORE $NOTIFY user-set user-fixed",
        "pm disable-user --user 0 com.microsoft.appmanager",
    )
    internal const val CHECK = "cmd connectivity get-package-networking-enabled $STORE"

    /** Set once this Shizuku connection has had its one try. */
    private val tried = AtomicBoolean()

    fun watch(context: Context) {
        Shizuku.addBinderReceivedListenerSticky { tried.set(false); apply(context) }
        Shizuku.addRequestPermissionResultListener { _, _ -> apply(context) }
    }

    /** Runs the steps if Shizuku is ready and this connection hasn't tried yet. */
    fun apply(context: Context) {
        if (tried.get() || listOf(Build.MODEL, Build.PRODUCT, Build.DEVICE).none { MODEL in it }) return
        // Nothing here is worth taking the home screen down for.
        thread(name = "phone-setup") { runCatching { setUp(context) }.onFailure { Log.w("PhoneSetup", it) } }
    }

    /** One at a time: if Shizuku restarts halfway, the new run waits, so the steps never mix. */
    @Synchronized private fun setUp(context: Context) {
        if (ShizukuTasks.state(context) != ShizukuState.Ready || !tried.compareAndSet(false, true)) return
        val failed = STEPS.mapNotNull { step -> run(step).let { (ok, said) -> if (ok) null else "$step ($said)" } }
        failed.forEach { Log.w("PhoneSetup", "Failed: $it") }
        // One line for all of them: the log in Settings only holds eight.
        if (failed.isNotEmpty()) EdgeLog.add(context, "Phone setup, ${failed.size} of ${STEPS.size} failed: ${failed.joinToString("; ")}".take(600))
        val now = run(CHECK).second
        EdgeLog.add(context, if (now.endsWith("deny")) "V-Appstore offline: $now" else "V-Appstore NOT offline: $now")
    }

    /** Whether [cmd] worked, and what it said, errors included. */
    private fun run(cmd: String): Pair<Boolean, String> {
        val out = ShizukuTasks.shell("$cmd 2>&1; echo \"exit=$?\"", timeoutMs = 10_000) ?: return false to "no answer"
        val said = out.substringBeforeLast("exit=").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
        return (out.substringAfterLast("exit=") == "0") to (if (cmd == CHECK) said.lastOrNull() else said.firstOrNull()).orEmpty().take(120)
    }
}
