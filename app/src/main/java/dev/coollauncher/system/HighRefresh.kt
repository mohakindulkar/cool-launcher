package dev.coollauncher.system

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.View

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

    fun apply(activity: Activity) {
        val mode = bestMode(activity) ?: return
        val window = activity.window
        window.attributes = window.attributes.also {
            it.preferredDisplayModeId = mode.modeId
            it.preferredRefreshRate = mode.refreshRate
        }
        requestOnView(window.decorView)
    }

    fun requestOnView(view: View) {
        if (Build.VERSION.SDK_INT >= 35) {
            view.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
        }
    }
}
