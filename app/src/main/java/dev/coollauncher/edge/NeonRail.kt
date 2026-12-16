package dev.coollauncher.edge

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonType
import dev.coollauncher.ui.neon.chamfer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** A flat-sided hexagon, the badge every app sits in. */
object HexShape : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val q = w * 0.25f
        return Outline.Generic(Path().apply {
            moveTo(q, 0f); lineTo(w - q, 0f); lineTo(w, h / 2); lineTo(w - q, h); lineTo(q, h); lineTo(0f, h / 2); close()
        })
    }
}

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * Sandevistan: the Neon app switcher. A spine of ticks along the edge, apps in hex badges,
 * and the one under your finger locked in a reticle with colour-split ghosts, its name on a
 * cut-corner tag. A readout says where the list came from (Shizuku or the Recents screen).
 */
@Composable
internal fun NeonRail(ui: EdgeUiState, appear: Float) {
    val c = LocalNeon.current
    val density = LocalDensity.current
    val slotPx = with(density) { SLOT.toPx() }
    val n = ui.items.size
    val topPx = ui.anchorY - (n - 1.5f) * slotPx
    val left = ui.railFromLeft
    val edge = if (left) Alignment.TopStart else Alignment.TopEnd
    fun Modifier.edgePad(dp: androidx.compose.ui.unit.Dp) = if (left) padding(start = dp) else padding(end = dp)
    val tick by rememberInfiniteTransition(label = "sande").animateFloat(
        0f, 1f, infiniteRepeatable(tween(110, easing = LinearEasing), RepeatMode.Restart), label = "jit",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .offset { IntOffset(((1f - appear) * 120.dp.toPx() * (if (left) -1 else 1)).roundToInt(), topPx.roundToInt()) }
            .graphicsLayer { alpha = appear.coerceIn(0f, 1f) },
    ) {
        // Spine: a hairline along the edge with a tick per slot, and a dark glass strip.
        Canvas(Modifier.align(edge).edgePad(4.dp).width(68.dp).height(SLOT * n + 12.dp)) {
            val x = if (left) 2.dp.toPx() else size.width - 2.dp.toPx()
            drawRect(c.bg.copy(alpha = 0.78f), Offset(if (left) 0f else size.width - 64.dp.toPx(), 0f),
                androidx.compose.ui.geometry.Size(64.dp.toPx(), size.height))
            drawLine(c.accent, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            for (i in 0 until n) {
                val y = 6.dp.toPx() + i * slotPx + slotPx / 2
                val len = 7.dp.toPx()
                drawLine(c.accent.copy(alpha = 0.7f), Offset(x, y), Offset(if (left) x + len else x - len, y), 1.dp.toPx())
            }
            // End caps.
            val cap = 12.dp.toPx()
            drawLine(c.accent, Offset(x, 0f), Offset(if (left) x + cap else x - cap, 0f), 2.dp.toPx())
            drawLine(c.accent, Offset(x, size.height), Offset(if (left) x + cap else x - cap, size.height), 2.dp.toPx())
        }

        Column(Modifier.align(edge).edgePad(14.dp).padding(top = 6.dp)) {
            for (s in (n - 2) downTo -1) {
                val item = ui.items[s + 1]
                val distance = abs(s - ui.selected)
                val selected = distance == 0
                val scale by animateFloatAsState(
                    when (distance) { 0 -> 1.28f; 1 -> 0.9f; else -> 0.76f },
                    spring(dampingRatio = 0.6f, stiffness = 900f), label = "hex$s",
                )
                Box(Modifier.size(52.dp, SLOT), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(42.dp, 38.dp).graphicsLayer {
                            scaleX = scale; scaleY = scale
                            alpha = if (distance > 3) 0.3f else 1f - distance * 0.16f
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            // Colour-split ghosts behind the locked badge.
                            val r = Random((tick * 1000).toInt() + s)
                            Box(Modifier.matchParentSizeCompat().offset(x = (-2 + r.nextInt(-1, 2)).dp).clip(HexShape).background(c.signal.copy(alpha = 0.7f)))
                            Box(Modifier.matchParentSizeCompat().offset(x = (2 + r.nextInt(-1, 2)).dp).clip(HexShape).background(c.alert.copy(alpha = 0.7f)))
                        }
                        Box(
                            Modifier.matchParentSizeCompat().clip(HexShape).background(if (selected) c.accent else c.panelHi),
                            contentAlignment = Alignment.Center,
                        ) {
                            val icon = item.icon
                            when {
                                s == -1 -> Icon(Icons.Rounded.Home, null, tint = if (selected) c.onAccent else c.accent, modifier = Modifier.size(20.dp))
                                icon != null -> Image(dev.coollauncher.ui.neon.Glyphs.of(icon), null, modifier = Modifier.size(22.dp),
                                    colorFilter = ColorFilter.tint(if (selected) c.onAccent else c.text.copy(alpha = 0.8f)))
                                else -> Text(item.label.take(1), color = c.text, style = NeonType.label)
                            }
                        }
                        if (selected) Reticle(c.accent)
                    }
                }
            }
        }

        // Name tag beside the locked app.
        val sel = ui.selected
        val name = if (sel == -1) "HOME" else ui.items.getOrNull(sel + 1)?.label?.uppercase().orEmpty()
        val row = (n - 2) - sel
        Column(
            Modifier
                .align(edge)
                .edgePad(80.dp)
                .offset { IntOffset(0, (6.dp.toPx() + row * slotPx + (slotPx - 44.dp.toPx()) / 2f).roundToInt()) },
            horizontalAlignment = if (left) Alignment.Start else Alignment.End,
        ) {
            val count = (n - 1).coerceAtLeast(1)
            Text(
                if (sel == -1) "SANDEVISTAN // EXIT" else "SANDEVISTAN // %02d/%02d".format(sel + 1, count),
                style = NeonType.readout.copy(fontSize = 9.sp), color = c.accent,
            )
            Box(Modifier.clip(chamfer(8.dp)).background(c.accent).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(name, style = NeonType.label.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp, letterSpacing = 1.sp),
                    color = c.onAccent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp))
            }
        }

        // Where the list came from, plus the sync hint if there is one.
        Column(Modifier.align(edge).edgePad(10.dp).offset { IntOffset(0, (-30).dp.roundToPx()) },
            horizontalAlignment = if (left) Alignment.Start else Alignment.End) {
            Text(
                ui.hint ?: if (ui.usingShizuku) "LINK: SHIZUKU" else "LINK: RECENTS",
                style = NeonType.readout.copy(fontSize = 9.sp),
                color = if (ui.hint != null) c.alert else c.dim,
            )
        }
    }
}

/** Four corner brackets around the locked badge. */
@Composable
private fun Reticle(color: Color) {
    Canvas(Modifier.size(54.dp, 50.dp)) {
        val b = 8.dp.toPx()
        val t = 2.dp.toPx()
        val w = size.width
        val h = size.height
        listOf(Offset(0f, 0f) to Offset(1f, 1f), Offset(w, 0f) to Offset(-1f, 1f), Offset(0f, h) to Offset(1f, -1f), Offset(w, h) to Offset(-1f, -1f))
            .forEach { (p, d) ->
                drawLine(color, p, Offset(p.x + d.x * b, p.y), t)
                drawLine(color, p, Offset(p.x, p.y + d.y * b), t)
            }
    }
}

private fun Modifier.matchParentSizeCompat() = this.then(Modifier.size(42.dp, 38.dp))
