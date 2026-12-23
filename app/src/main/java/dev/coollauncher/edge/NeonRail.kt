package dev.coollauncher.edge

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.ui.neon.Glyphs
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonType
import dev.coollauncher.ui.neon.chamfer
import dev.coollauncher.ui.neon.hexPath
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Sandevistan, the app switcher: your recent apps as hex signs on a pole at the screen edge.
 * The one under your finger lights up and hangs its name out over the app you're in.
 */
@Composable
internal fun NeonRail(ui: EdgeUiState, appear: Float) {
    val c = LocalNeon.current
    val slotPx = with(LocalDensity.current) { SLOT.toPx() }
    val n = ui.items.size
    val topPx = ui.anchorY - (n - 1.5f) * slotPx
    val left = ui.railFromLeft
    val edge = if (left) Alignment.TopStart else Alignment.TopEnd
    fun Modifier.edgePad(dp: Dp) = if (left) padding(start = dp) else padding(end = dp)

    Box(
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(((1f - appear) * 110.dp.toPx() * (if (left) -1 else 1)).roundToInt(), topPx.roundToInt()) }
            .graphicsLayer { alpha = appear.coerceIn(0f, 1f) },
    ) {
        // The pole, on a dark plate so it reads over any app.
        Box(Modifier.align(edge).edgePad(4.dp).width(66.dp).height(SLOT * n + 12.dp).clip(chamfer(14.dp)).background(c.bg.copy(alpha = 0.90f)))
        Canvas(Modifier.align(edge).edgePad(4.dp).width(2.dp).height(SLOT * n + 12.dp)) { drawRect(c.accent) }

        Column(Modifier.align(edge).edgePad(12.dp).padding(top = 6.dp)) {
            for (s in (n - 2) downTo -1) {
                val item = ui.items[s + 1]
                val distance = abs(s - ui.selected)
                val selected = distance == 0
                val scale by animateFloatAsState(when (distance) { 0 -> 1.12f; 1 -> 0.9f; else -> 0.8f }, spring(dampingRatio = 0.7f, stiffness = 900f), label = "hex$s")
                Box(Modifier.size(52.dp, SLOT), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(43.dp).graphicsLayer { scaleX = scale; scaleY = scale }, contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(43.dp)) {
                            val hex = hexPath(size, 1.dp.toPx())
                            drawPath(hex, if (selected) c.accent else lerp(c.bg, c.accent, 0.08f))
                            if (!selected) drawPath(hex, c.line, style = Stroke(1.2.dp.toPx()))
                        }
                        val tint = if (selected) c.onAccent else c.text
                        when {
                            s == -1 -> Icon(Icons.Rounded.Home, null, tint = tint, modifier = Modifier.size(20.dp))
                            item.icon != null -> Image(Glyphs.of(item.icon), null, modifier = Modifier.size(22.dp), colorFilter = ColorFilter.tint(tint))
                            else -> Text(item.label.take(1), color = tint, style = NeonType.label)
                        }
                    }
                }
            }
        }

        // The lit app's name, on an arm off the pole.
        val sel = ui.selected
        val name = if (sel == -1) "Home" else ui.items.getOrNull(sel + 1)?.label.orEmpty()
        val row = (n - 2) - sel
        val plate = 38.dp
        Box(
            Modifier.align(edge).edgePad(70.dp).offset { IntOffset(0, (6.dp.toPx() + row * slotPx + (slotPx - plate.toPx()) / 2f).roundToInt()) }.height(plate),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.align(if (left) Alignment.CenterStart else Alignment.CenterEnd).size(14.dp, 3.dp)) { drawRect(c.accent, Offset.Zero, Size(size.width, size.height)) }
            Box(Modifier.edgePad(12.dp).height(plate).clip(chamfer(9.dp)).background(c.accent).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(name, style = NeonType.title.copy(fontSize = 18.sp, lineHeight = 22.sp), color = c.onAccent, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp))
            }
        }

        // Only when something needs saying, e.g. Shizuku isn't connected.
        ui.hint?.let {
            Text(it, style = NeonType.label, color = c.text,
                modifier = Modifier.align(edge).edgePad(6.dp).offset { IntOffset(0, (-40).dp.roundToPx()) }.clip(chamfer(6.dp)).background(c.panelHi).padding(horizontal = 10.dp, vertical = 5.dp))
        }
    }
}
