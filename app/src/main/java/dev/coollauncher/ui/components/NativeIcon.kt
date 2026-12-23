package dev.coollauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import dev.coollauncher.data.AppInfo
import androidx.compose.ui.graphics.Color
import dev.coollauncher.ui.neon.GlyphIcon
import dev.coollauncher.ui.neon.LocalGlyphIcons

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** An app's icon: a one-colour hex sign when glyph icons are on, otherwise the app's own icon. */
@Composable
fun NativeIcon(app: AppInfo, mono: Boolean, modifier: Modifier = Modifier, tint: Color? = null) {
    if (LocalGlyphIcons.current) GlyphIcon(app, modifier, tint)
    else Image(app.native, contentDescription = null, colorFilter = if (mono) grey else null, modifier = modifier)
}
