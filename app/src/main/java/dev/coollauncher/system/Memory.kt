package dev.coollauncher.system

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * Handing memory back while another app is in front. Android normally has an app do this when its
 * last window goes, but the edge strips are always up, so it never asks us and the graphics
 * driver kept 50 MB of finished frames for later.
 */
object Memory {
    /** Call from the main thread. */
    @SuppressLint("PrivateApi")
    fun giveBack() {
        // What Android itself calls at that moment; if a phone lacks it, things stay as they were.
        runCatching {
            val global = Class.forName("android.view.WindowManagerGlobal")
            val it = HiddenApiBypass.invoke(global, null, "getInstance")
            HiddenApiBypass.invoke(global, it, "trimMemory", ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        }
        // Pictures live outside the Java heap, so Android is in no hurry to collect them.
        CoroutineScope(Dispatchers.Default).launch { Runtime.getRuntime().gc() }
    }
}
