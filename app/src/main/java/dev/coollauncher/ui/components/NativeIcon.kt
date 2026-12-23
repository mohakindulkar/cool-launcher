package dev.coollauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import dev.coollauncher.data.AppInfo
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import dev.coollauncher.ui.neon.GlyphIcon
import dev.coollauncher.ui.neon.LocalGlyphIcons

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** An app's icon: a one-colour hex sign when glyph icons are on, otherwise the app's own icon. */
@Composable
fun NativeIcon(app: AppInfo, mono: Boolean, modifier: Modifier = Modifier, tint: Color? = null) {
    if (LocalGlyphIcons.current) GlyphIcon(app, modifier, tint)
    else Image(app.native, contentDescription = null, colorFilter = if (mono) grey else null, modifier = modifier)
}

/** Which apps have something waiting; empty when dots are off. */
val LocalWaiting = androidx.compose.runtime.compositionLocalOf<Set<dev.coollauncher.media.AppId>> { emptySet() }

val AppInfo.id get() = dev.coollauncher.media.AppId(packageName, user)

/** How a held app finds and opens its own shortcuts. */
class ShortcutSource(val load: suspend (AppInfo) -> List<dev.coollauncher.data.AppShortcut> = { emptyList() }, val open: (dev.coollauncher.data.AppShortcut) -> Unit = {})
val LocalShortcuts = androidx.compose.runtime.staticCompositionLocalOf { ShortcutSource() }

/** A lit diamond on the icon's top right corner, with a dark rim so it reads on any artwork. */
fun Modifier.waitingDot(on: Boolean, color: Color, rim: Color): Modifier = if (!on) this else drawWithContent {
    drawContent()
    val r = 7.dp.toPx()
    val at = Offset(size.width - r * 0.75f, r * 0.75f)
    fun diamond(k: Float) = Path().apply { moveTo(at.x, at.y - k); lineTo(at.x + k, at.y); lineTo(at.x, at.y + k); lineTo(at.x - k, at.y); close() }
    drawPath(diamond(r + 2.5.dp.toPx()), rim)
    drawPath(diamond(r), color)
}
