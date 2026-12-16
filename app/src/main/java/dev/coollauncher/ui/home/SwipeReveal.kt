package dev.coollauncher.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import dev.coollauncher.ui.shapes.MorphShape
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What appears at the screen edge as you swipe sideways on the home screen.
 * [progress] is 0 at rest, 1 at the point where letting go opens the app, and keeps
 * growing while it launches, so the shape swells to fill the screen.
 */
@Composable
fun BoxScope.SwipeReveal(
    progress: Float,
    fromLeft: Boolean,
    anchorY: Float,
    label: String,
    icon: ImageBitmap?,
    fallbackIcon: ImageVector,
) {
    val p = abs(progress)
    if (p < 0.02f) return
    val colors = MaterialTheme.colorScheme
    val armed = p >= 1f
    val morph = remember { Morph(MaterialShapes.SoftBurst, MaterialShapes.Circle) }
    val round by animateFloatAsState(if (armed) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "round")
    val size = 76.dp
    val blobColor by androidx.compose.animation.animateColorAsState(
        if (armed) colors.primaryFixedDim else colors.secondaryContainer, label = "blob",
    )
    Box(
        Modifier
            .align(if (fromLeft) Alignment.TopStart else Alignment.TopEnd)
            .offset {
                val travel = (p.coerceAtMost(1f) * 64.dp.toPx())
                val x = if (fromLeft) (-size.toPx() / 2 + travel) else (size.toPx() / 2 - travel)
                IntOffset(x.roundToInt(), (anchorY - size.toPx() / 2).roundToInt())
            }
            .size(size)
            .graphicsLayer {
                val grow = if (p > 1f) 1f + (p - 1f) * 30f else 0.55f + 0.45f * p
                scaleX = grow; scaleY = grow
                rotationZ = (1f - round) * (if (fromLeft) -60f else 60f) * (1f - p.coerceAtMost(1f))
            }
            .clip(MorphShape(morph, round))
            .background(blobColor),
        contentAlignment = Alignment.Center,
    ) {
        if (p <= 1.05f) {
            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(44.dp))
            else Icon(fallbackIcon, contentDescription = null, tint = if (armed) colors.onPrimaryFixed else colors.onSecondaryContainer, modifier = Modifier.size(32.dp))
        }
    }
    if (p in 0.35f..1.05f) {
        Surface(
            shape = CircleShape,
            color = colors.inverseSurface,
            contentColor = colors.inverseOnSurface,
            modifier = Modifier
                .align(if (fromLeft) Alignment.TopStart else Alignment.TopEnd)
                .offset {
                    val x = (64.dp.toPx() + 52.dp.toPx()) * (if (fromLeft) 1 else -1)
                    IntOffset(x.roundToInt(), (anchorY - 20.dp.toPx()).roundToInt())
                }
                .graphicsLayer { alpha = ((p - 0.35f) / 0.4f).coerceIn(0f, 1f) },
        ) {
            Text(
                if (armed) "Let go to open $label" else label,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}
