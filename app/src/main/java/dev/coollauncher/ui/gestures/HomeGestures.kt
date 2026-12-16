package dev.coollauncher.ui.gestures

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.State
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
 * One detector for every home swipe, attached to the root of the home screen.
 *
 * It reads the Initial pass, so it sees each move before any widget does. Once the finger
 * passes touch slop it locks to an axis and consumes every later move: the clock, music
 * card and icons see a consumed gesture and cancel their tap or long-press, so a swipe that
 * starts anywhere on the screen works the first time.
 *
 * The one exception is a sideways drag on a control that claimed it (the seek bar).
 *
 * The modifier is keyed on nothing: [enabled] and [handler] are read live, so the gesture
 * survives recompositions caused by the drawer it is moving or the clock ticking.
 */
fun Modifier.homeSwipes(
    enabled: State<Boolean>,
    ledger: LongPressLedger,
    handler: State<HomeSwipeHandler>,
): Modifier = pointerInput(Unit) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!enabled.value) return@awaitEachGesture
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var axis = 0 // 0 undecided, 1 vertical, 2 horizontal
        var lockAt = Offset.Zero
        var ended = false
        var last = Offset.Zero
        try {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            tracker.addPosition(change.uptimeMillis, change.position)
            val total = change.position - down.position
            last = total
            if (!change.pressed) {
                ended = true
                val v = tracker.calculateVelocity()
                when (axis) {
                    1 -> { handler.value.onVerticalEnd(total.y - lockAt.y, v.y); change.consume() }
                    2 -> { handler.value.onHorizontalEnd(total.x - lockAt.x, v.x); change.consume() }
                }
                break
            }
            if (axis == 0 && total.getDistance() > slop) {
                val vertical = abs(total.y) >= abs(total.x)
                if (!vertical && ledger.horizontalClaimed) return@awaitEachGesture
                axis = if (vertical) 1 else 2
                // Measure from the slop point, so the drawer doesn't jump.
                lockAt = if (axis == 1) Offset(0f, if (total.y > 0) slop else -slop) else Offset(if (total.x > 0) slop else -slop, 0f)
                if (axis == 2) handler.value.onHorizontalStart(down.position.y)
            }
            when (axis) {
                1 -> { handler.value.onVerticalDrag(total.y - lockAt.y); change.consume() }
                2 -> { handler.value.onHorizontalDrag(total.x - lockAt.x); change.consume() }
            }
        }
        } finally {
            // Cancelled mid-swipe (another window took the touch, a second finger...):
            // still finish, so the drawer or side reveal never stays half-way.
            if (!ended) when (axis) {
                1 -> handler.value.onVerticalEnd(last.y - lockAt.y, 0f)
                2 -> handler.value.onHorizontalEnd(last.x - lockAt.x, 0f)
            }
        }
    }
}
