package dev.coollauncher.system

import android.content.Context
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

const val VIBRATION = "vibration"

/** The launcher's one vibration: the softest tick Android has, at most once per gesture. */
fun softTick(view: View) {
    if (!view.context.getSharedPreferences("launcher", Context.MODE_PRIVATE).getBoolean(VIBRATION, true)) return
    view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.TEXT_HANDLE_MOVE)
}

/** What Compose's own controls buzz with: a long press gets the soft tick, everything else stays quiet. */
class SoftHaptics(private val view: View) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (hapticFeedbackType == HapticFeedbackType.LongPress) softTick(view)
    }
}
