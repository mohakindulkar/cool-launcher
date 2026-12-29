package dev.coollauncher.system

import android.content.Context
import dev.coollauncher.edge.EdgeLog
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.edge.ShizukuTasks
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import rikka.shizuku.Shizuku

/**
 * Keeps V-Appstore off the internet: it updates itself and then takes over Play Store links.
 * Android forgets the block on reboot, so it is set again each time Shizuku starts.
 */
object StoreBlock {
    private const val STORE = "com.vivo.appstore"

    /** Set once this Shizuku connection has had its one try. */
    private val tried = AtomicBoolean()

    fun watch(context: Context) {
        Shizuku.addBinderReceivedListenerSticky { tried.set(false); apply(context) }
        Shizuku.addRequestPermissionResultListener { _, _ -> apply(context) }
    }

    /** Blocks the store if Shizuku is ready and this connection hasn't tried yet. */
    fun apply(context: Context) {
        if (tried.get()) return
        thread(name = "store-block") {
            val ready = runCatching { ShizukuTasks.state(context) == ShizukuState.Ready }.getOrDefault(false)
            if (!ready || !tried.compareAndSet(false, true)) return@thread
            val answer = block { ShizukuTasks.shell(it) }
            if (!answer.endsWith("deny")) EdgeLog.add(context, "V-Appstore NOT blocked: $answer".take(160))
        }
    }

    /** Sets the block and returns what Android says about it afterwards. */
    internal fun block(shell: (String) -> String?): String {
        shell("cmd connectivity set-chain3-enabled true")
        shell("cmd connectivity set-package-networking-enabled false $STORE")
        return shell("cmd connectivity get-package-networking-enabled $STORE") ?: "no answer"
    }
}
