package dev.coollauncher.ui.gestures

import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Records long-presses that a child (an app icon) handled, so a parent's
 * "long-press on empty space" can tell the two apart.
 */
class LongPressLedger {
    @Volatile private var lastChildLongPress = -10_000L
    fun childHandled() { lastChildLongPress = SystemClock.uptimeMillis() }
    fun childHandledRecently() = SystemClock.uptimeMillis() - lastChildLongPress < 400

    /** True while a finger is down on a control that wants sideways drags (the seek bar). */
    @Volatile var horizontalClaimed = false
}

/** The home screen's ledger, for controls deep inside widgets. */
val LocalLedger = staticCompositionLocalOf { LongPressLedger() }

/** Marks this element as owning sideways drags, so home swipes leave them alone. */
fun Modifier.claimsHorizontalSwipes(ledger: LongPressLedger): Modifier = pointerInput(ledger) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        ledger.horizontalClaimed = true
        try {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.changes.none { it.pressed }) break
            }
        } finally {
            ledger.horizontalClaimed = false
        }
    }
}

/** Fires [onLongPress] for a press that stays still and that no child claimed. */
@Composable
fun Modifier.emptySpaceLongPress(ledger: LongPressLedger, enabled: Boolean = true, onLongPress: () -> Unit): Modifier {
    // The latest callback, without restarting the detector: home refreshes while you're holding.
    val latest by rememberUpdatedState(onLongPress)
    return if (!enabled) this else pointerInput(ledger) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            val stayedDown = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Final)
                    val c = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (!c.pressed) return@withTimeoutOrNull false
                    if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                }
                @Suppress("UNREACHABLE_CODE") false
            }
            if (stayedDown != null) return@awaitEachGesture
            // A child's long-press fires on the same timeout: give it a moment to report.
            withTimeoutOrNull(90) { awaitPointerEvent(PointerEventPass.Final) }
            if (!ledger.childHandledRecently()) latest()
        }
    }
}

/**
 * Double tap on empty home space. Reads the Final pass and gives up on any tap a child
 * consumed (an icon, the clock's own double tap, the music card), so only bare space counts.
 */
@Composable
fun Modifier.emptySpaceDoubleTap(enabled: Boolean, onDoubleTap: () -> Unit): Modifier {
    val latest by rememberUpdatedState(onDoubleTap)
    return if (!enabled) this else pointerInput(Unit) {
        var lastUp = 0L
        var lastPos = Offset.Zero
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Final)
                val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (c.isConsumed) { lastUp = 0L; return@awaitEachGesture }
                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) { lastUp = 0L; return@awaitEachGesture }
                if (!c.pressed) {
                    if (c.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) { lastUp = 0L; return@awaitEachGesture }
                    val near = (c.position - lastPos).getDistance() < 80.dp.toPx()
                    if (lastUp != 0L && c.uptimeMillis - lastUp < viewConfiguration.doubleTapTimeoutMillis && near) {
                        lastUp = 0L
                        latest()
                    } else {
                        lastUp = c.uptimeMillis
                        lastPos = c.position
                    }
                    return@awaitEachGesture
                }
            }
        }
    }
}

/**
 * Three quick taps. Two alone still count as the home screen's double tap, once it's clear that
 * no third is coming. Taps are consumed, so home doesn't count them as well; swipes and holds pass.
 */
@Composable
fun Modifier.tripleTap(onDouble: () -> Unit, onTriple: () -> Unit): Modifier {
    val double by rememberUpdatedState(onDouble)
    val triple by rememberUpdatedState(onTriple)
    val scope = rememberCoroutineScope()
    return pointerInput(Unit) {
        var taps = 0
        var ending: Job? = null
        fun end() { ending?.cancel(); taps = 0 }
        awaitEachGesture {
            val down = awaitFirstDown()
            ending?.cancel()
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (c == null || c.isConsumed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop ||
                    c.uptimeMillis - down.uptimeMillis > viewConfiguration.longPressTimeoutMillis) { end(); return@awaitEachGesture }
                if (!c.pressed) { c.consume(); break }
            }
            if (++taps == 3) { end(); triple(); return@awaitEachGesture }
            ending = scope.launch { delay(TAP_GAP_MS); val n = taps; taps = 0; if (n == 2) double() }
        }
    }
}

/** A little longer than Android's double tap: three in a row is slower going. */
private const val TAP_GAP_MS = 420L
