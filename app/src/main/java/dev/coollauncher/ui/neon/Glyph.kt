package dev.coollauncher.ui.neon

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import kotlin.math.abs

/** True where app icons should be drawn as single-colour glyphs. */
val LocalGlyphIcons = compositionLocalOf { false }

/**
 * Turns any app icon into a single-colour glyph: the app's own themed icon when it has one,
 * otherwise its foreground, found by separating it from the icon's background colour.
 * Results are cached per icon.
 */
object Glyphs {
    private val cache = LruCache<Int, ImageBitmap>(400)

    /** The least of the icon a real glyph can cover: a single thin letter. */
    private const val THIN = 0.012f

    fun of(app: AppInfo): ImageBitmap = app.mono ?: of(app.icon, fullBleed = app.isAdaptive)

    fun of(icon: ImageBitmap, fullBleed: Boolean = false): ImageBitmap {
        val key = System.identityHashCode(icon)
        cache.get(key)?.let { return it }
        return extract(icon, fullBleed).also { cache.put(key, it) }
    }

    private fun extract(icon: ImageBitmap, fullBleed: Boolean): ImageBitmap {
        val n = 96
        val src = icon.asAndroidBitmap().let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
        // Full-bleed adaptive art: keep the middle, where the foreground lives.
        val cropped = if (fullBleed) {
            val m = (src.width * 0.17f).toInt()
            Bitmap.createBitmap(src, m, m, src.width - 2 * m, src.height - 2 * m)
        } else src
        val bmp = Bitmap.createScaledBitmap(cropped, n, n, true)
        val px = IntArray(n * n).also { bmp.getPixels(it, 0, n, 0, 0, n, n) }

        // Background: the most common colour on a ring just inside the icon's edge.
        val counts = HashMap<Int, Int>()
        val ringR = if (fullBleed) 0.47f else 0.40f
        for (i in 0 until 64) {
            val a = i / 64f * 2 * Math.PI
            val x = (n / 2 + Math.cos(a) * n * ringR).toInt().coerceIn(0, n - 1)
            val y = (n / 2 + Math.sin(a) * n * ringR).toInt().coerceIn(0, n - 1)
            val p = px[y * n + x]
            if ((p ushr 24) < 128) continue
            counts.merge(quant(p), 1, Int::plus)
        }
        val bg = counts.maxByOrNull { it.value }?.key

        fun mask(test: (Int) -> Boolean) = BooleanArray(n * n) { i -> (px[i] ushr 24) >= 128 && test(px[i]) }
        var m = if (bg != null) mask { dist(it, bg) > 70 } else mask { true }
        val coverage = m.count { it } / (n * n).toFloat()
        if (coverage < THIN || coverage > 0.6f) {
            // Couldn't separate by colour: fall back to the brighter half of the icon.
            val lums = px.filter { (it ushr 24) >= 128 }.map(::lum)
            val mid = if (lums.isEmpty()) 128f else lums.average().toFloat()
            m = mask { lum(it) > mid + 12 }
            if (m.count { it } / (n * n).toFloat() < THIN) m = mask { lum(it) < mid - 12 }
            // Never a blank sign: a flat icon shows its silhouette.
            if (m.count { it } / (n * n).toFloat() < THIN) m = mask { true }
        }
        val out = IntArray(n * n) { if (m[it]) -0x1 else 0 }
        return Bitmap.createBitmap(out, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    private fun quant(p: Int) = ((p shr 16 and 0xFF) / 24) * 10000 + ((p shr 8 and 0xFF) / 24) * 100 + (p and 0xFF) / 24
    private fun dist(p: Int, q: Int): Int {
        val qr = q / 10000 * 24 + 12
        val qg = q / 100 % 100 * 24 + 12
        val qb = q % 100 * 24 + 12
        return abs((p shr 16 and 0xFF) - qr) + abs((p shr 8 and 0xFF) - qg) + abs((p and 0xFF) - qb)
    }
    private fun lum(p: Int) = 0.299f * (p shr 16 and 0xFF) + 0.587f * (p shr 8 and 0xFF) + 0.114f * (p and 0xFF)
}

/** An app as a hex sign: a dark plate, one tube around it and the glyph, all in one colour. */
@Composable
fun GlyphIcon(app: AppInfo, modifier: Modifier = Modifier, tint: Color? = null) {
    val c = LocalNeon.current
    val glyph = remember(app.key, app.icon) { Glyphs.of(app) }
    val col = tint ?: c.accent
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val hex = hexPath(size, 1.dp.toPx())
            drawPath(hex, lerp(c.bg, col, 0.09f))
            drawPath(hex, col.copy(alpha = 0.55f), style = Stroke(1.2.dp.toPx()))
        }
        Image(glyph, contentDescription = null, colorFilter = ColorFilter.tint(col), modifier = Modifier.fillMaxSize(0.52f))
    }
}

/** A flat-topped hexagon filling [size], inset by [inset]. */
internal fun hexPath(size: Size, inset: Float = 0f): Path {
    val w = size.width - inset * 2
    val h = size.height * 0.9f - inset * 2
    val top = (size.height - h) / 2
    val q = w * 0.25f
    return Path().apply {
        moveTo(inset + q, top); lineTo(inset + w - q, top); lineTo(inset + w, top + h / 2)
        lineTo(inset + w - q, top + h); lineTo(inset + q, top + h); lineTo(inset, top + h / 2); close()
    }
}
