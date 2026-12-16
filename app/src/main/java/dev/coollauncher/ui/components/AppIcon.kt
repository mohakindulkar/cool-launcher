package dev.coollauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import dev.coollauncher.data.AppInfo

/**
 * An app icon clipped to [shape]. With [themed] on and a monochrome glyph available,
 * the glyph is tinted onto the theme's container color, like Android's themed icons.
 */
@Composable
fun AppIcon(app: AppInfo, shape: Shape, size: Dp, themed: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val mono = app.mono
    Box(
        modifier = modifier.size(size).clip(shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            themed && mono != null -> {
                Box(Modifier.fillMaxSize().background(colors.primaryContainer))
                Image(
                    bitmap = mono,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(colors.onPrimaryContainer),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            app.isAdaptive -> Image(
                bitmap = app.icon,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> {
                // Legacy icons carry their own shape: sit them on a quiet plate.
                Box(Modifier.fillMaxSize().background(colors.surfaceContainerHighest))
                Image(
                    bitmap = app.icon,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(size * 0.14f),
                )
            }
        }
    }
}
