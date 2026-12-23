package dev.coollauncher.edge

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.coollauncher.ui.neon.LocalNeon
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The back control: the screen edge is pulled inward like a bent neon tube.
 *
 * Three tubes stretch out of the edge at different speeds, so the pull has depth. Chevrons
 * light one at a time as you go. When Back will fire, the wedge fills solid and snaps out a
 * little further. Mirrored for the left edge; one canvas, and nothing moves unless you do.
 */
@Composable
fun BoxScope.NeonBack(progress: Float, anchorY: Float, fromLeft: Boolean) {
    val c = LocalNeon.current
    val p = progress.coerceIn(0f, 1.2f)
    val armed = p >= 0.78f
    val lock by animateFloatAsState(if (armed) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 800f), label = "lock")
    val boxW = 130.dp
    val boxH = 260.dp
    Canvas(
        Modifier
            .align(if (fromLeft) Alignment.TopStart else Alignment.TopEnd)
            .offset { IntOffset(0, (anchorY - boxH.toPx() / 2).roundToInt()) }
            .size(boxW, boxH),
    ) {
        // Drawn as if on the left edge; mirrored for the right.
        scale(if (fromLeft) 1f else -1f, 1f, pivot = center) {
            val q = p.coerceAtMost(1f)
            val cy = center.y
            val reach = 62.dp.toPx() * q + 9.dp.toPx() * lock
            fun wedge(x: Float, tall: Float, face: Float) = Path().apply {
                moveTo(0f, cy - tall); lineTo(x, cy - face); lineTo(x, cy + face); lineTo(0f, cy + tall)
            }
            // The two outer tubes run ahead of the wedge and drop back to it as it locks.
            val lead = 1f - lock * 0.75f
            drawPath(wedge(reach + 20.dp.toPx() * q * lead, 122.dp.toPx() * q, 13.dp.toPx()), c.alert.copy(alpha = 0.55f * q), style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Miter))
            drawPath(wedge(reach + 10.dp.toPx() * q * lead, 106.dp.toPx() * q, 18.dp.toPx()), c.signal.copy(alpha = 0.75f * q), style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Miter))
            val body = wedge(reach, 90.dp.toPx() * q, 24.dp.toPx())
            drawPath(body, lerp(c.bg.copy(alpha = 0.92f), c.accent, lock.coerceIn(0f, 1f)))
            drawPath(body, c.accent, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Miter))

            for (i in 0 until 3) {
                val x = reach - (17 + i * 13).dp.toPx()
                if (x < 5.dp.toPx()) continue
                val lit = p > 0.30f + i * 0.22f
                val col: Color = if (armed) c.onAccent else if (lit) c.accent else c.accent.copy(alpha = 0.22f)
                // Always points left, whichever edge you pull: it means back, not forward.
                val s = 7.dp.toPx() * (if (fromLeft) -1 else 1)
                drawPath(Path().apply { val x0 = if (fromLeft) x + abs(s) else x
                    moveTo(x0, cy - s); lineTo(x0 + s, cy); lineTo(x0, cy + s) }, col, style = Stroke(3.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter))
            }
        }
    }
}
