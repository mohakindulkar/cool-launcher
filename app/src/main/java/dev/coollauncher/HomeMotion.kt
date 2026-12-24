package dev.coollauncher

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.IntSize
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.ui.gestures.DrawerPullHandler
import dev.coollauncher.ui.gestures.DrawerPullState
import dev.coollauncher.ui.gestures.HomeSwipeHandler
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * How the drawer and the sideways swipes follow your finger, and where they go when it lifts.
 *
 * [drawer] and [side] change every frame of a drag, so read them only while drawing. For anything
 * that changes what's on screen there are [drawerShown] and [drawerOpen], which change twice a swipe.
 */
@Stable
class HomeMotion(private val ui: LauncherUi, private val scope: CoroutineScope, private val haptics: HapticFeedback, private val settle: AnimationSpec<Float>) {
    /** 0 = home, 1 = drawer fully open. */
    val drawer = Animatable(0f)
    /** + while the finger moves right, - left; 1 is the point where letting go opens the app. */
    val side = Animatable(0f)
    /** Where on the screen the sideways swipe started, which picks its third. */
    var sideY by mutableFloatStateOf(0f)
        private set
    var height by mutableFloatStateOf(0f)
        private set
    private var width = 0f
    /** Pixels per dp. */
    var density = 1f

    fun resize(size: IntSize) { width = size.width.toFloat(); height = size.height.toFloat() }

    val drawerShown by derivedStateOf { drawer.value > 0.001f || drawer.targetValue > 0f }
    val drawerOpen by derivedStateOf { drawer.targetValue >= 1f }
    private val clear get() = !ui.settingsOpen && ui.sheet == null
    val swipesOn = derivedStateOf { drawer.targetValue == 0f && drawer.value < 0.02f && clear }
    val pullOn = derivedStateOf { drawer.targetValue >= 0.99f && clear }

    private val dragRange get() = height * 0.55f
    private val flick get() = 650 * density
    /** A finger is on the drawer, from either end. */
    private var held by mutableStateOf(false)

    fun moveDrawer(target: Float, velocityPx: Float = 0f) = scope.launch {
        drawer.animateTo(target, spring(dampingRatio = 0.86f, stiffness = 380f), initialVelocity = velocityPx / dragRange.coerceAtLeast(1f))
    }

    /** Safety net: if the drawer ever rests between open and closed with no finger on it, finish the move. */
    suspend fun finishStrayMoves() {
        fun stray() = !drawer.isRunning && !held && drawer.value > 0.001f && drawer.value < 0.999f
        snapshotFlow { Triple(drawer.value, drawer.isRunning, held) }.collect {
            if (stray()) { delay(250); if (stray()) moveDrawer(if (drawer.value > 0.5f) 1f else 0f) }
        }
    }

    // ---- Pulling the open drawer down. Measured on a parent that doesn't move. ----

    val pullState = DrawerPullState()
    val pull = object : DrawerPullHandler {
        private var start = 1f
        override fun onPull(dy: Float) {
            if (!held) { held = true; start = drawer.value }
            scope.launch { drawer.snapTo((start - dy / dragRange).coerceIn(0f, 1f)) }
        }
        override fun onRelease(vy: Float) {
            held = false
            moveDrawer(if (vy > flick * 0.6f || (drawer.value < 0.8f && vy > -flick)) 0f else 1f, -vy)
        }
    }

    // ---- Swipes on home ----

    val swipe = object : HomeSwipeHandler {
        private var crossed = false
        private var pulledShade = false

        override fun onVerticalDrag(dy: Float) {
            held = true
            if (dy < 0) scope.launch { drawer.snapTo((-dy / dragRange).coerceIn(0f, 1f)) }
            else if (!pulledShade && dy > 72 * density) { pulledShade = true; ui.openNotifications() }
        }

        override fun onVerticalEnd(dy: Float, vy: Float) {
            held = false
            val pulled = pulledShade
            pulledShade = false
            if (dy > 0) {
                if (!pulled && (dy > 28 * density || vy > flick)) ui.openNotifications()
                moveDrawer(0f)
            } else moveDrawer(if (vy < -flick || (-dy / dragRange > 0.28f && vy < flick)) 1f else 0f, -vy) // by the finger: on a busy phone the drawer may be a frame behind
        }

        override fun onHorizontalStart(anchorY: Float) { sideY = anchorY; crossed = false }

        override fun onHorizontalDrag(dx: Float) {
            val raw = dx / (width * 0.32f)
            // Resist past the trigger point so it feels like pulling a spring.
            val p = if (abs(raw) <= 1f) raw else sign(raw) * (1f + (abs(raw) - 1f) * 0.25f)
            scope.launch { side.snapTo(p) }
            if ((abs(p) >= 1f) == crossed) return
            crossed = !crossed
            haptics.performHapticFeedback(if (crossed) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentFrequentTick)
        }

        override fun onHorizontalEnd(dx: Float, vx: Float) {
            val p = side.value
            val go = abs(p) >= 1f || (abs(vx) > flick * 1.4f && abs(p) > 0.3f && sign(vx) == sign(p))
            scope.launch {
                if (!go) { side.animateTo(0f, settle); return@launch }
                side.animateTo(sign(p) * 1.6f, tween(260))
                ui.openSwipe(SwipeSlot.at(p > 0, sideY, height))
                delay(450)
                side.snapTo(0f)
            }
        }
    }
}
