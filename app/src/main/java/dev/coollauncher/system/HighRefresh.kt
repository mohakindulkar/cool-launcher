package dev.coollauncher.system

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.View
import android.view.ViewGroup

/**
 * Asks for the panel's fastest refresh rate (120 Hz on most current phones) at the current
 * resolution. Some skins, vivo's included, also cap apps from their own display settings.
 */
object HighRefresh {
    fun bestModeId(context: Context): Int? = bestMode(context)?.modeId

    private fun bestMode(context: Context): Display.Mode? {
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return null
        val current = display.mode
        return display.supportedModes
            .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
            .maxByOrNull { it.refreshRate }
    }

    /** [fast] while something is touched or in transition; otherwise the phone picks the rate itself. */
    fun set(activity: Activity, fast: Boolean) {
        val mode = if (fast) bestMode(activity) else null
        val window = activity.window
        // Setting attributes lays the window out again, so only when they change.
        if (window.attributes.preferredRefreshRate != (mode?.refreshRate ?: 0f)) window.attributes = window.attributes.also {
            it.preferredDisplayModeId = mode?.modeId ?: 0
            it.preferredRefreshRate = mode?.refreshRate ?: 0f
        }
        // The decor, and Compose's own view two levels inside the content frame: each votes for itself.
        val content = generateSequence(activity.findViewById<View>(android.R.id.content)) { (it as? ViewGroup)?.getChildAt(0) }.take(3)
        (content + window.decorView).forEach { requestOnView(it, fast) }
    }

    fun requestOnView(view: View, fast: Boolean = true) {
        if (Build.VERSION.SDK_INT >= 35) {
            view.requestedFrameRate = if (fast) View.REQUESTED_FRAME_RATE_CATEGORY_HIGH else View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL
        }
    }
}
