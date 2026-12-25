package dev.coollauncher.edge

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.coollauncher.data.Accent
import dev.coollauncher.ui.neon.neonColors
import androidx.compose.ui.graphics.toArgb

/**
 * The guide on the screen edge: the switcher's spine, folded away. Five slanted bones, the longest in
 * the middle, each with a dark edge so they show over a white app too. Drawn once and then left alone.
 */
internal class HandleMark(private val d: Float) {
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.MITER }
    private var shape = Triple(0, 0, false)

    fun draw(canvas: Canvas, width: Int, height: Int, tall: Float, fromLeft: Boolean, accent: Accent, alpha: Float) {
        if (alpha <= 0f) return
        if (shape != Triple(width, height, fromLeft)) { shape = Triple(width, height, fromLeft); build(width, height, tall, fromLeft) }
        val c = neonColors(accent)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f * d
        paint.color = c.bg.toArgb(); paint.alpha = (alpha * 200).toInt()
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        paint.color = c.accent.toArgb(); paint.alpha = (alpha * 255).toInt()
        canvas.drawPath(path, paint)
    }

    private fun build(width: Int, height: Int, tall: Float, fromLeft: Boolean) {
        fun x(v: Float) = if (fromLeft) v * d else width - v * d
        val gap = 5f * d
        val unit = (tall - 4 * gap) / BONES.sum()
        var y = (height - tall) / 2f
        path.reset()
        for ((i, b) in BONES.withIndex()) {
            val h = b * unit
            val wide = if (i == 2) 7f else 5.5f
            path.moveTo(x(2f), y + 4f * d); path.lineTo(x(wide), y); path.lineTo(x(wide), y + h - 4f * d); path.lineTo(x(2f), y + h); path.close()
            y += h + gap
        }
    }

    private companion object { val BONES = floatArrayOf(0.6f, 0.9f, 1.5f, 0.9f, 0.6f) }
}
