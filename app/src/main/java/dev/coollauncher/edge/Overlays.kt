package dev.coollauncher.edge

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.WindowManager.LayoutParams
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** The layout of a window over other apps, as big as the screen unless told otherwise. Without [touch], taps go to what's below. */
internal fun overlayParams(touch: Boolean, width: Int = LayoutParams.MATCH_PARENT, height: Int = LayoutParams.MATCH_PARENT, at: Int = Gravity.END or Gravity.TOP) =
    LayoutParams(
        width, height, LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            if (touch) LayoutParams.FLAG_NOT_TOUCH_MODAL else LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = at
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

internal fun overlayView(context: Context, owner: OverlayOwner, content: @Composable () -> Unit) = ComposeView(context).apply {
    setViewTreeLifecycleOwner(owner)
    setViewTreeSavedStateRegistryOwner(owner)
    setContent(content)
}
