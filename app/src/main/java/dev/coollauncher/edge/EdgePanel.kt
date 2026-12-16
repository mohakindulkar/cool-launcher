package dev.coollauncher.edge

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Home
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import dev.coollauncher.data.Palette
import dev.coollauncher.ui.shapes.MorphShape
import dev.coollauncher.ui.theme.LauncherTheme
import kotlin.math.abs
import kotlin.math.roundToInt

internal val SLOT = 46.dp // matches the 46dp finger step, so the chosen app stays under your finger

@Composable
fun EdgePanel(ui: EdgeUiState) {
    val context = LocalContext.current
    val sp = remember { context.getSharedPreferences("launcher", 0) }
    // Re-read the look each time the rail opens, so a change in settings shows up right away.
    // Re-read when a gesture starts (the rail opening or a back swipe), so settings changes apply.
    val gesture = ui.active || ui.backProgress > 0f
    val palette = remember(gesture) { Palette.entries.getOrElse(sp.getInt("palette", 0)) { Palette.Wallpaper } }
    val look = remember(gesture) { dev.coollauncher.data.Look.entries.getOrElse(sp.getInt("look", 0)) { dev.coollauncher.data.Look.Expressive } }
    val accent = remember(gesture) {
        dev.coollauncher.data.Accent.entries.getOrElse(sp.getInt("accent", dev.coollauncher.data.Accent.Auto.ordinal)) { dev.coollauncher.data.Accent.Auto }
    }
    val mode = remember(gesture) {
        dev.coollauncher.system.neonModeFor(dev.coollauncher.system.phoneStateNow(context), java.time.LocalTime.now().hour)
    }
    val neon = look == dev.coollauncher.data.Look.Neon
    val themed: @Composable (@Composable () -> Unit) -> Unit = { content ->
        if (neon) dev.coollauncher.ui.neon.NeonTheme(accent, mode, content) else LauncherTheme(palette, content)
    }
    themed {
        Box(Modifier.fillMaxSize()) {
            val appear by animateFloatAsState(
                if (ui.active) 1f else 0f,
                spring(dampingRatio = 0.72f, stiffness = 520f),
                label = "rail",
            )
            if (appear > 0.01f && ui.items.isNotEmpty()) { if (neon) NeonRail(ui, appear) else Rail(ui, appear) }
            if (ui.backProgress > 0.01f) {
                if (look == dev.coollauncher.data.Look.Neon) NeonBackBubble(ui.backProgress, ui.backAnchorY, ui.backFromLeft)
                else BackBubble(ui.backProgress, ui.backAnchorY, ui.backFromLeft)
            }
        }
    }
}

@Composable
private fun Rail(ui: EdgeUiState, appear: Float) {
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val slotPx = with(density) { SLOT.toPx() }
    val n = ui.items.size // includes Home
    // Selection s runs from -1 (Home, bottom) to n-2 (oldest, top). s = 0 sits on the finger.
    val topPx = ui.anchorY - (n - 1.5f) * slotPx
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Circle) }
    val left = ui.railFromLeft
    val edge = if (left) Alignment.TopStart else Alignment.TopEnd
    fun Modifier.edgePad(dp: androidx.compose.ui.unit.Dp) = if (left) padding(start = dp) else padding(end = dp)

    Box(
        Modifier
            // The overlay window spans the whole screen (the back bubble can be on either side),
            // so stretch to its width and let the rail align to the right edge.
            .fillMaxWidth()
            .offset { IntOffset(((1f - appear) * 140.dp.toPx() * (if (left) -1 else 1)).roundToInt(), topPx.roundToInt()) }
            .graphicsLayer { alpha = appear.coerceIn(0f, 1f) },
    ) {
        // The rail itself.
        Surface(
            shape = RoundedCornerShape(40.dp),
            color = colors.surfaceContainerHigh.copy(alpha = 0.96f),
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(edge)
                .edgePad(10.dp)
                .width(64.dp)
                .height(SLOT * n + 12.dp),
        ) {}
        Column(Modifier.align(edge).edgePad(10.dp).padding(top = 6.dp)) {
            for (s in (n - 2) downTo -1) {
                val item = ui.items[s + 1]
                val distance = abs(s - ui.selected)
                val selected = distance == 0
                val scale by animateFloatAsState(
                    when (distance) { 0 -> 1.32f; 1 -> 0.92f; else -> 0.78f },
                    spring(dampingRatio = 0.55f, stiffness = 700f),
                    label = "fish$s",
                )
                val round by animateFloatAsState(if (selected) 1f else 0f, spring(stiffness = 500f), label = "round$s")
                Box(Modifier.size(64.dp, SLOT), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .graphicsLayer {
                                scaleX = scale; scaleY = scale
                                alpha = if (distance > 3) 0.35f else 1f - distance * 0.15f
                            }
                            .clip(MorphShape(morph, round))
                            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) {
                        val icon = item.icon
                        when {
                            s == -1 -> Icon(Icons.Rounded.Home, contentDescription = null, tint = colors.onPrimaryContainer)
                            icon != null -> Image(icon, contentDescription = null, modifier = Modifier.size(32.dp))
                            else -> Text(item.label.take(1), color = colors.onSurface)
                        }
                    }
                }
            }
        }
        // Shown until the list has been synced with the real Recents list once.
        ui.hint?.let { hint ->
            Surface(
                shape = CircleShape,
                color = colors.surfaceContainerHighest,
                contentColor = colors.onSurfaceVariant,
                modifier = Modifier.align(edge).edgePad(10.dp).offset { IntOffset(0, -34.dp.roundToPx()) },
            ) {
                Text(hint, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
        // Name of the app under your finger, beside the rail.
        val sel = ui.selected
        val label = when {
            sel == -1 -> "Home"
            else -> ui.items.getOrNull(sel + 1)?.label.orEmpty()
        }
        val row = (n - 2) - sel
        AnimatedContent(
            targetState = label,
            transitionSpec = { (slideInHorizontally { if (left) -it / 3 else it / 3 } + fadeIn()) togetherWith fadeOut() },
            label = "edgeLabel",
            modifier = Modifier
                .align(edge)
                .edgePad(84.dp)
                .offset { IntOffset(0, (6.dp.toPx() + row * slotPx + (slotPx - 40.dp.toPx()) / 2f).roundToInt()) },
        ) { text ->
            Surface(shape = CircleShape, color = colors.inverseSurface, contentColor = colors.inverseOnSurface) {
                Text(
                    text,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** A bubble that bulges out of the edge as you swipe inward, and fills in once Back will fire. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.BackBubble(progress: Float, anchorY: Float, fromLeft: Boolean) {
    val colors = MaterialTheme.colorScheme
    val armed = progress >= 0.78f
    val morph = remember { Morph(MaterialShapes.Cookie9Sided, MaterialShapes.Circle) }
    val fill by animateFloatAsState(if (armed) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "armed")
    val size = 56.dp
    Box(
        Modifier
            .align(if (fromLeft) Alignment.TopStart else Alignment.TopEnd)
            .offset {
                val inset = ((1f - progress.coerceAtMost(1f)) * 40.dp.toPx() - 12.dp.toPx())
                IntOffset((if (fromLeft) -inset else inset).roundToInt(), (anchorY - size.toPx() / 2).roundToInt())
            }
            .size(size)
            .graphicsLayer {
                val sc = 0.6f + 0.4f * progress.coerceAtMost(1f) + fill * 0.08f
                scaleX = sc; scaleY = sc
                rotationZ = (1f - fill) * (if (fromLeft) -40f else 40f)
            }
            .clip(MorphShape(morph, fill))
            .background(if (armed) colors.primary else colors.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (fromLeft) Icons.AutoMirrored.Rounded.ArrowForward else Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = null,
            tint = if (armed) colors.onPrimary else colors.onSurface,
        )
    }
}

