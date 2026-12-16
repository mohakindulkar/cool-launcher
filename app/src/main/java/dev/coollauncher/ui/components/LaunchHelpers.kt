package dev.coollauncher.ui.components

import android.app.ActivityOptions
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import androidx.compose.ui.geometry.Rect as ComposeRect

/** The app grows out of the icon that was tapped. */
fun launchOptions(view: View, bounds: ComposeRect?): Pair<Rect?, Bundle?> {
    if (bounds == null) return null to null
    val r = Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
    val opts = ActivityOptions.makeClipRevealAnimation(view, r.left, r.top, r.width(), r.height()).toBundle()
    val loc = IntArray(2).also { view.getLocationOnScreen(it) }
    r.offset(loc[0], loc[1])
    return r to opts
}
