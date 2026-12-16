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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import kotlin.math.abs

/** True where app icons should be drawn as Neon glyphs (set by the Neon look). */
val LocalGlyphIcons = compositionLocalOf { false }

/** True while the Neon look is on, for the street names (Vault, Ripperdoc, ...). */
val LocalNeonLook = compositionLocalOf { false }

/**
 * Turns any app icon into a single-colour glyph: the app's own themed icon when it has one,
 * otherwise its foreground, found by separating it from the icon's background colour.
 * Results are cached per icon.
 */
object Glyphs {
    private val cache = LruCache<Int, ImageBitmap>(400)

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
        if (coverage < 0.03f || coverage > 0.6f) {
            // Couldn't separate by colour: fall back to the brighter half of the icon.
            val lums = px.filter { (it ushr 24) >= 128 }.map(::lum)
            val mid = if (lums.isEmpty()) 128f else lums.average().toFloat()
            m = mask { lum(it) > mid + 12 }
            if (m.count { it } / (n * n).toFloat() < 0.03f) m = mask { lum(it) < mid - 12 }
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

/** An app as a Neon glyph in a hex badge: hairline frame, accent glyph. */
@Composable
fun GlyphIcon(app: AppInfo, modifier: Modifier = Modifier, tint: Color? = null) {
    val c = LocalNeon.current
    val glyph = remember(app.key, app.icon) { Glyphs.of(app) }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height * 0.9f
            val top = (size.height - h) / 2
            val q = w * 0.25f
            val hex = Path().apply {
                moveTo(q, top); lineTo(w - q, top); lineTo(w, top + h / 2); lineTo(w - q, top + h); lineTo(q, top + h); lineTo(0f, top + h / 2); close()
            }
            drawPath(hex, c.panelHi)
            drawPath(hex, c.line, style = Stroke(1.dp.toPx()))
            // A tick on the top-left edge.
            drawLine(c.accent, androidx.compose.ui.geometry.Offset(q, top), androidx.compose.ui.geometry.Offset(q + w * 0.16f, top), 2.dp.toPx())
        }
        Image(glyph, contentDescription = null, colorFilter = ColorFilter.tint(tint ?: c.accent),
            modifier = Modifier.fillMaxSize(0.52f))
    }
}
