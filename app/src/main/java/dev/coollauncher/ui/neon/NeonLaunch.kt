package dev.coollauncher.ui.neon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Total length of the target-lock launch, in ms. The reticle takes the first 80. */
const val TARGET_LOCK_MS = 300

/**
 * The Neon app launch, drawn over everything while [t] runs 0 → 1 across [TARGET_LOCK_MS]:
 *  1. (0–80 ms) a reticle snaps from wide onto the tapped tile, with crosshair lines;
 *  2. a horizontal scanline flashes across the screen through the tile;
 *  3. the tile's chamfered frame expands to fill the screen, which the app then fades in over.
 */
@Composable
fun TargetLock(target: Rect, t: Float) {
    val c = LocalNeon.current
    Canvas(Modifier.fillMaxSize()) {
        val snapEnd = 80f / TARGET_LOCK_MS
        val flashEnd = 0.45f
        val center = target.center

        // 3. Expanding frame (drawn first so the reticle and flash sit on top while it starts).
        if (t > flashEnd - 0.05f) {
            val e = ((t - (flashEnd - 0.05f)) / (1f - flashEnd + 0.05f)).coerceIn(0f, 1f)
            val k = 1f - (1f - e) * (1f - e)
            val l = target.left * (1f - k)
            val tp = target.top * (1f - k)
            val r = target.right + (size.width - target.right) * k
            val b = target.bottom + (size.height - target.bottom) * k
            val cut = 14.dp.toPx() + 10.dp.toPx() * k
            val frame = Path().apply {
                moveTo(l + cut, tp); lineTo(r, tp); lineTo(r, b - cut); lineTo(r - cut, b); lineTo(l, b); lineTo(l, tp + cut); close()
            }
            drawPath(frame, c.bg.copy(alpha = 0.55f + 0.45f * k))
            // Scan lines inside the frame.
            var y = tp
            while (y < b) {
                drawLine(c.accent.copy(alpha = 0.05f), Offset(l, y), Offset(r, y), 1f)
                y += 4.dp.toPx()
            }
            drawPath(frame, c.accent, style = Stroke(1.dp.toPx()))
        }

        // 1. Reticle: four brackets closing in from 1.8× the tile, plus crosshair hairlines.
        if (t < flashEnd + 0.1f) {
            val s = (t / snapEnd).coerceIn(0f, 1f)
            val grow = 1.8f - 0.8f * (1f - (1f - s) * (1f - s))
            val hw = target.width / 2 * grow + 4.dp.toPx()
            val hh = target.height / 2 * grow + 4.dp.toPx()
            val bl = 12.dp.toPx()
            val th = 2.dp.toPx()
            val col = if (s >= 1f) c.accent else c.accent.copy(alpha = 0.7f)
            for ((dx, dy) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
                val p = Offset(center.x + dx * hw, center.y + dy * hh)
                drawLine(col, p, Offset(p.x - dx * bl, p.y), th)
                drawLine(col, p, Offset(p.x, p.y - dy * bl), th)
            }
            val ca = (if (s >= 1f) 0.6f else 0.3f)
            drawLine(c.accent.copy(alpha = ca), Offset(0f, center.y), Offset(center.x - hw - 6.dp.toPx(), center.y), 1f)
            drawLine(c.accent.copy(alpha = ca), Offset(center.x + hw + 6.dp.toPx(), center.y), Offset(size.width, center.y), 1f)
            drawLine(c.accent.copy(alpha = ca), Offset(center.x, 0f), Offset(center.x, center.y - hh - 6.dp.toPx()), 1f)
            drawLine(c.accent.copy(alpha = ca), Offset(center.x, center.y + hh + 6.dp.toPx()), Offset(center.x, size.height), 1f)
        }

        // 2. Scanline flash through the tile.
        if (t in snapEnd..flashEnd + 0.15f) {
            val f = ((t - snapEnd) / (flashEnd + 0.15f - snapEnd)).coerceIn(0f, 1f)
            val a = if (f < 0.3f) f / 0.3f else 1f - (f - 0.3f) / 0.7f
            val band = 26.dp.toPx() * (1f + f)
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, c.signal.copy(alpha = 0.55f * a), Color.Transparent),
                    startY = center.y - band, endY = center.y + band),
                topLeft = Offset(0f, center.y - band), size = Size(size.width, band * 2),
            )
            drawRect(Color.White.copy(alpha = 0.9f * a), Offset(0f, center.y - 1.dp.toPx()), Size(size.width, 2.dp.toPx()))
        }
    }
}
