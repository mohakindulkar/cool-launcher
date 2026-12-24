package dev.coollauncher.edge

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowInsetsController
import kotlin.math.abs
import kotlin.math.hypot

/** How far you pull in before Back will fire on release. */
private const val BACK_ARM_DP = 44f

/** The thin touch strip. Draws a small pill so you can find it. */
@SuppressLint("ViewConstructor")
internal class HandleView(private val service: EdgeBarService, private val fromLeft: Boolean) : View(service) {
    var alphaLevel = 0.3f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = runCatching { service.getColor(android.R.color.system_accent1_200) }.getOrDefault(0xFFC3D88A.toInt())
    }
    private val slop = ViewConfiguration.get(service).scaledTouchSlop.toFloat()
    private val holdMs = 420L
    private var x0 = 0f
    private var y0 = 0f
    private var axis = 0 // 0 undecided, 1 vertical, 2 horizontal, 3 held
    private var backArmed = false
    private val hold = Runnable {
        if (axis == 0) {
            axis = 3
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            service.recents()
        }
    }

    // Tell Android this strip is ours, so the system back gesture doesn't grab the swipe
    // half-way through and cancel it (that's when the stock back arrow showed up instead).
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        systemGestureExclusionRects = listOf(Rect(0, 0, width, height))
    }

    // Android caps how much of an edge a window may claim from the back gesture (~200dp),
    // except for windows that ask for the navigation bar to be hidden with swipe-to-reveal,
    // the way full-screen games do. Asking that here lifts the cap for the strip. The strip
    // never takes focus, so the request doesn't actually hide anything on screen.
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestNavHidden()
    }

    fun requestNavHidden() {
        runCatching {
            windowInsetsController?.let {
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                it.hide(WindowInsets.Type.navigationBars())
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (alphaLevel <= 0f) return
        paint.alpha = (alphaLevel * 255).toInt()
        val w = service.dp(4f)
        // The visible pill stays its old size; the touch area around it is much taller.
        val h = resources.displayMetrics.heightPixels * 0.13f
        val left = if (fromLeft) service.dp(3f) else width - w - service.dp(3f)
        val top = (height - h) / 2f
        canvas.drawRoundRect(RectF(left, top, left + w, top + h), w, w, paint)
    }

    private var velocity: VelocityTracker? = null

    private fun pulled(e: MotionEvent) = if (fromLeft) e.rawX - x0 else x0 - e.rawX

    private fun startBack(e: MotionEvent) {
        axis = 2
        if (service.ui.active) service.cancelSwitch()
        moveBack(e)
    }

    private fun moveBack(e: MotionEvent) {
        val pulled = pulled(e)
        service.updateBack((pulled / service.dp(72f)).coerceIn(0f, 1.2f), y0, fromLeft)
        // Buzz when Back arms, like the system back gesture; a softer one if you pull back out.
        val armed = pulled > service.dp(BACK_ARM_DP)
        if (armed != backArmed) {
            backArmed = armed
            performHapticFeedback(
                when {
                    Build.VERSION.SDK_INT >= 34 && armed -> HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                    Build.VERSION.SDK_INT >= 34 -> HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE
                    armed -> HapticFeedbackConstants.VIRTUAL_KEY
                    else -> HapticFeedbackConstants.TEXT_HANDLE_MOVE
                }
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = e.rawX; y0 = e.rawY; axis = 0; backArmed = false
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(e) }
                postDelayed(hold, holdMs)
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(e)
                val dx = e.rawX - x0
                val dy = e.rawY - y0
                val inward = if (fromLeft) dx else -dx
                if (axis == 0 && hypot(dx, dy) > slop) {
                    removeCallbacks(hold)
                    // Lean towards Back: only a clearly vertical start is an app switch.
                    if (abs(dy) > abs(dx) * 1.6f || inward < 0) {
                        axis = 1
                        service.beginSwitch(y0, fromLeft)
                    } else {
                        startBack(e)
                    }
                }
                when (axis) {
                    1 -> {
                        // Changed your mind into a sideways swipe before picking an app: it's Back.
                        if (service.ui.selected == 0 && inward > service.dp(36f) && inward > abs(dy) * 1.2f) startBack(e)
                        else service.updateSwitch(dy, this)
                    }
                    2 -> moveBack(e)
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(hold)
                velocity?.addMovement(e)
                velocity?.computeCurrentVelocity(1000)
                val vx = (velocity?.xVelocity ?: 0f).let { if (fromLeft) it else -it }
                when (axis) {
                    1 -> service.commitSwitch()
                    // Back fires past the arm point, or on a quick inward flick.
                    2 -> {
                        val commit = pulled(e) > service.dp(BACK_ARM_DP) ||
                            (pulled(e) > service.dp(20f) && vx > service.dp(500f))
                        if (!commit) service.logGesture("Back swipe too short (${(pulled(e) / service.dp(1f)).toInt()}dp)")
                        service.endBack(commit)
                    }
                }
                axis = 0
                velocity?.recycle(); velocity = null
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(hold)
                if (axis == 1) service.cancelSwitch()
                // The system took the touch away mid-swipe: its own back gesture won.
                if (axis == 2) {
                    service.logGesture("Back swipe taken by the system at ${(pulled(e) / service.dp(1f)).toInt()}dp")
                    service.endBack(commit = false)
                }
                axis = 0
                velocity?.recycle(); velocity = null
            }
        }
        return true
    }
}
