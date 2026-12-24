package dev.coollauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.AppShortcut
import dev.coollauncher.media.AppId
import dev.coollauncher.ui.neon.GlyphIcon
import dev.coollauncher.ui.neon.LocalGlyphIcons

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** An app's icon: a one-colour hex sign when glyph icons are on, otherwise the app's own icon. */
@Composable
fun NativeIcon(app: AppInfo, mono: Boolean, modifier: Modifier = Modifier, tint: Color? = null) {
    val own = app.native
    // Apps keep one kind of icon. Just after the setting changes, that's still the other one.
    if (own == null || LocalGlyphIcons.current && app.glyph != null) GlyphIcon(app, modifier, tint)
    else Image(own, contentDescription = null, colorFilter = if (mono) grey else null, modifier = modifier)
}

/** Which apps have something waiting; empty when dots are off. */
val LocalWaiting = compositionLocalOf<Set<AppId>> { emptySet() }

val AppInfo.id get() = AppId(packageName, user)

/** How a held app finds and opens its own shortcuts. */
class ShortcutSource(val load: suspend (AppInfo) -> List<AppShortcut> = { emptyList() }, val open: (AppShortcut) -> Unit = {})
val LocalShortcuts = staticCompositionLocalOf { ShortcutSource() }

/** A lit diamond on the icon's top right corner, with a dark rim so it reads on any artwork. */
fun Modifier.waitingDot(on: Boolean, color: Color, rim: Color): Modifier = if (!on) this else drawWithContent {
    drawContent()
    val r = 7.dp.toPx()
    val at = Offset(size.width - r * 0.75f, r * 0.75f)
    fun diamond(k: Float) = Path().apply { moveTo(at.x, at.y - k); lineTo(at.x + k, at.y); lineTo(at.x, at.y + k); lineTo(at.x - k, at.y); close() }
    drawPath(diamond(r + 2.5.dp.toPx()), rim)
    drawPath(diamond(r), color)
}
