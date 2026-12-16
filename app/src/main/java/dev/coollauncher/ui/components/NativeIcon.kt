package dev.coollauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import dev.coollauncher.data.AppInfo

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** The app's own icon, optionally drained to greyscale (for a calmer, monochrome drawer). */
@Composable
fun NativeIcon(app: AppInfo, mono: Boolean, modifier: Modifier = Modifier) {
    Image(app.native, contentDescription = null, colorFilter = if (mono) grey else null, modifier = modifier)
}
