package dev.coollauncher.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs

/** What the open drawer tells its parent so the parent can decide when a downward drag closes it. */
class DrawerPullState {
    /** True when the visible list is scrolled to the very top. */
    @Volatile var atTop: () -> Boolean = { true }
    /** True while something inside the drawer owns gestures (an opened group). */
    @Volatile var blocked = false
    /** True while it looks the way it opens: nothing typed, scrolled or unfolded. */
    @Volatile var fresh: () -> Boolean = { true }
}

interface DrawerPullHandler {
    fun onPull(dy: Float)
    fun onRelease(vy: Float)
}

/**
 * Pull-down-to-close for the drawer, attached to a parent that does NOT move with the drawer,
 * so distances and speed are measured in screen space (the old nested-scroll version measured
 * inside the moving drawer, which halved the drag and read release speed as almost zero).
 *
 * It takes the gesture only when the finger moves down, the list is at the top and nothing
 * inside the drawer is open. Whatever happens after that (release, cancel, a second finger),
 * [DrawerPullHandler.onRelease] is called exactly once, so the drawer can't be left half-open.
 */
fun Modifier.drawerPull(enabled: State<Boolean>, state: DrawerPullState, handler: DrawerPullHandler): Modifier =
    pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!enabled.value || state.blocked) return@awaitEachGesture
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var pulling = false
            var released = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    tracker.addPosition(change.uptimeMillis, change.position)
                    val total = change.position - down.position
                    if (!change.pressed) {
                        if (pulling) {
                            handler.onRelease(tracker.calculateVelocity().y)
                            released = true
                            change.consume()
                        }
                        break
                    }
                    if (!pulling && total.getDistance() > slop) {
                        val downward = total.y > 0 && abs(total.y) > abs(total.x)
                        if (!downward || !state.atTop()) return@awaitEachGesture
                        pulling = true
                    }
                    if (pulling) {
                        handler.onPull((total.y - slop).coerceAtLeast(0f))
                        change.consume()
                    }
                }
            } finally {
                if (pulling && !released) handler.onRelease(0f)
            }
        }
    }
