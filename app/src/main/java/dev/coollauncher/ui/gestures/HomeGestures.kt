package dev.coollauncher.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs

/** What the home screen does with a swipe. Distances in px, velocities in px/s. */
interface HomeSwipeHandler {
    fun onVerticalDrag(dy: Float)
    fun onVerticalEnd(dy: Float, vy: Float)
    fun onHorizontalStart(anchorY: Float)
    fun onHorizontalDrag(dx: Float)
    fun onHorizontalEnd(dx: Float, vx: Float)
}

/**
 * One detector for every home swipe.
 *
 * It reads events in the Final pass, after children have had them: if a child (the seek bar,
 * a scrolling list) already consumed the move, the home screen leaves the gesture alone.
 * Otherwise it locks to an axis once, follows the finger, and reports the release velocity
 * so a short flick counts as much as a long drag.
 */
fun Modifier.homeSwipes(enabled: Boolean, handler: HomeSwipeHandler): Modifier =
    if (!enabled) this else pointerInput(handler) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var axis = 0 // 0 undecided, 1 vertical, 2 horizontal
            var lockAt = Offset.Zero
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (axis == 0 && change.isConsumed) return@awaitEachGesture
                tracker.addPosition(change.uptimeMillis, change.position)
                val total = change.position - down.position
                if (!change.pressed) {
                    val v = tracker.calculateVelocity()
                    when (axis) {
                        1 -> handler.onVerticalEnd(total.y - lockAt.y, v.y)
                        2 -> handler.onHorizontalEnd(total.x - lockAt.x, v.x)
                    }
                    break
                }
                if (axis == 0 && total.getDistance() > slop) {
                    axis = if (abs(total.y) >= abs(total.x)) 1 else 2
                    // Start from the slop point, so the drawer doesn't jump.
                    lockAt = if (axis == 1) Offset(0f, if (total.y > 0) slop else -slop) else Offset(if (total.x > 0) slop else -slop, 0f)
                    if (axis == 2) handler.onHorizontalStart(down.position.y)
                }
                when (axis) {
                    1 -> { handler.onVerticalDrag(total.y - lockAt.y); change.consume() }
                    2 -> { handler.onHorizontalDrag(total.x - lockAt.x); change.consume() }
                }
            }
        }
    }
