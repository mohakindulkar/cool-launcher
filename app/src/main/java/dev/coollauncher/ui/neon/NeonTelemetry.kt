package dev.coollauncher.ui.neon

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.WeatherNow
import kotlinx.coroutines.delay
import kotlin.random.Random

/** One of five glitches, picked fresh every ten seconds, and how far through it we are. */
private data class Fault(val kind: Int, val t: Float)

/**
 * Runs a short fault at every ten-second mark. The kind changes each time, so the bar never
 * glitches the same way twice in a row.
 */
@Composable
private fun rememberFault(enabled: Boolean): Fault? {
    var fault by remember { mutableStateOf<Fault?>(null) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        var last = -1
        while (true) {
            val now = System.currentTimeMillis()
            delay(10_000 - now % 10_000)
            var kind = Random.nextInt(5)
            if (kind == last) kind = (kind + 1 + Random.nextInt(4)) % 5
            last = kind
            val start = withFrameMillis { it }
            val dur = if (kind == 4) 900 else 520
            while (true) {
                val t = (withFrameMillis { it } - start) / dur.toFloat()
                if (t >= 1f) break
                fault = Fault(kind, t)
            }
            fault = null
        }
    }
    return fault
}

/**
 * Battery as a health bar: the charge in a framed level box, a long bar with a thin track
 * above it, a row of temperature cells below, and "current max" on the right. Every ten
 * seconds it suffers one of five faults: torn slices, a colour split, a blackout flicker,
 * scrambled digits, or a "hit" that knocks the bar down and lets it crawl back.
 */
@Composable
fun HealthBar(state: PhoneState, modifier: Modifier = Modifier, animate: Boolean = true) {
    val c = LocalNeon.current
    val fault = rememberFault(animate)
    val sweepT by androidx.compose.animation.core.rememberInfiniteTransition(label = "charge").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1600, easing = androidx.compose.animation.core.LinearEasing)), label = "sweep",
    )
    val measurer = rememberTextMeasurer()
    val fill = if (c.mode == NeonMode.Nominal) c.alert else c.accent
    val seed = ((fault?.t ?: 0f) * 30).toInt()
    val r = Random(seed + (fault?.kind ?: 0) * 100)
    val scramble = fault?.kind == 3
    val levelText = if (scramble) r.nextInt(10, 99).toString() else state.battery.toString()
    val label = when {
        state.charging -> "HEALTH // CHARGING"
        state.critical && state.hot -> "HEALTH // OVERHEAT"
        state.critical -> "HEALTH // CRITICAL"
        else -> "HEALTH"
    }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .graphicsLayer {
                alpha = if (fault?.kind == 2) (if ((fault.t * 14).toInt() % 2 == 0) 0.15f else 1f) else 1f
            }
            .semantics { contentDescription = "Battery ${state.battery} percent${if (state.charging) ", charging" else ""}, ${state.tempC.toInt()} degrees" },
    ) {
        val box = 44.dp.toPx()
        val boxH = 36.dp.toPx()
        val top = 16.dp.toPx()
        val readW = 96.dp.toPx()
        val x0 = box + 10.dp.toPx()
        val x1 = size.width - readW
        val barW = x1 - x0

        fun body() {
            // Level box, cut on one corner.
            val cut = 8.dp.toPx()
            val boxPath = Path().apply {
                moveTo(0f, top); lineTo(box - cut, top); lineTo(box, top + cut); lineTo(box, top + boxH); lineTo(0f, top + boxH); close()
            }
            drawPath(boxPath, c.signal.copy(alpha = 0.12f))
            drawPath(boxPath, c.signal, style = Stroke(1.dp.toPx()))
            val lv = measurer.measure(levelText, TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = c.signal))
            drawText(lv, topLeft = Offset((box - lv.size.width) / 2, top + (boxH - lv.size.height) / 2))

            // Label above the bar.
            val lab = measurer.measure(label, NeonType.readout.copy(fontSize = 9.sp, color = if (state.critical) c.accent else c.dim))
            drawText(lab, topLeft = Offset(x0, 0f))

            // Thin track above the bar: full length, the "max".
            drawRect(c.signal.copy(alpha = 0.8f), Offset(x0, top), Size(barW, 2.dp.toPx()))
            // The bar.
            val barTop = top + 5.dp.toPx()
            val barH = 13.dp.toPx()
            drawRect(c.line.copy(alpha = 0.6f), Offset(x0, barTop), Size(barW, barH))
            var frac = state.battery / 100f
            if (scramble) frac = r.nextFloat()
            if (fault?.kind == 4) {
                // Took a hit: the bar drops, a white chunk marks the loss and drains away.
                val t = fault.t
                val loss = 0.22f * (1f - t)
                val shown = (frac - loss).coerceAtLeast(0f)
                drawRect(fill, Offset(x0, barTop), Size(barW * shown, barH))
                drawRect(Color.White.copy(alpha = 0.85f * (1f - t)), Offset(x0 + barW * shown, barTop), Size(barW * (frac - shown), barH))
            } else {
                drawRect(fill, Offset(x0, barTop), Size(barW * frac, barH))
            }
            // Charging: a bright sliver sweeps along the filled part.
            if (state.charging) {
                val sweep = sweepT
                drawRect(Color.White.copy(alpha = 0.35f), Offset(x0 + barW * frac * sweep, barTop), Size(6.dp.toPx(), barH))
            }

            // Temperature cells under the bar.
            val cells = 26
            val gap = 2.dp.toPx()
            val cw = (barW * 0.62f - gap * (cells - 1)) / cells
            val lit = ((state.tempC / 50f) * cells).toInt().coerceIn(0, cells)
            val cellTop = barTop + barH + 5.dp.toPx()
            for (i in 0 until cells) {
                val col = if (i < lit) (if (state.hot) c.alert else c.signal) else c.line.copy(alpha = 0.6f)
                drawRect(col, Offset(x0 + i * (cw + gap), cellTop), Size(cw, 9.dp.toPx()))
            }
            val temp = measurer.measure("${state.tempC.toInt()}°C", NeonType.readout.copy(fontSize = 9.sp, color = if (state.hot) c.alert else c.dim))
            drawText(temp, topLeft = Offset(x0 + cells * (cw + gap) + 6.dp.toPx(), cellTop - 1.dp.toPx()))

            // Readout: current and max.
            val cur = measurer.measure(levelText, TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Medium, fontSize = 30.sp, color = fill))
            val max = measurer.measure("100", TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Medium, fontSize = 17.sp, color = fill.copy(alpha = 0.7f)))
            val rx = x1 + 12.dp.toPx()
            drawText(cur, topLeft = Offset(rx, top - 6.dp.toPx()))
            drawText(max, topLeft = Offset(rx + cur.size.width + 6.dp.toPx(), top + cur.size.height - max.size.height - 10.dp.toPx()))
        }

        when (fault?.kind) {
            0 -> { // Torn slices.
                val slices = 6
                val sh = size.height / slices
                for (i in 0 until slices) {
                    val dx = if (r.nextFloat() < 0.5f) r.nextInt(-24, 25).dp.toPx() * (1f - fault.t) else 0f
                    clipRect(top = i * sh, bottom = (i + 1) * sh) { translate(left = dx) { body() } }
                }
            }
            1 -> { // Colour split.
                val d = 5.dp.toPx() * (1f - fault.t)
                translate(left = -d) { tinted(c.signal.copy(alpha = 0.6f)) { body() } }
                translate(left = d) { tinted(c.alert.copy(alpha = 0.6f)) { body() } }
                body()
            }
            else -> body()
        }
    }
}

/** Draws [block] flattened to one colour. */
private fun DrawScope.tinted(color: Color, block: DrawScope.() -> Unit) {
    val paint = androidx.compose.ui.graphics.Paint()
    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), paint)
    block()
    drawRect(color, blendMode = androidx.compose.ui.graphics.BlendMode.SrcIn)
    drawContext.canvas.restore()
}

/**
 * Memory in use as RAM cells, like a deck's RAM: one cell per slice of total memory.
 * Tap it to clear background apps ([onClick]); while [purging] the cells sweep, then
 * [message] (for example "FREED 1.2 GB") stands in for the readout for a moment.
 */
@Composable
fun RamBar(
    state: PhoneState,
    modifier: Modifier = Modifier,
    purging: Boolean = false,
    message: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = LocalNeon.current
    val measurer = rememberTextMeasurer()
    val gb = { b: Long -> "%.1f".format(b / 1_073_741_824f) }
    val sweep by androidx.compose.animation.core.rememberInfiniteTransition(label = "purge").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.LinearEasing)), label = "purgeT",
    )
    Canvas(
        modifier.fillMaxWidth().height(28.dp)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Clear background apps", onClick = onClick) else Modifier)
            .semantics { contentDescription = "Memory ${gb(state.ramUsed)} of ${gb(state.ramTotal)} gigabytes in use. Tap to clear background apps." },
    ) {
        val label = measurer.measure(if (purging) "PURGE" else "RAM", NeonType.readout.copy(fontSize = 10.sp, color = if (purging) c.accent else c.dim))
        drawText(label, topLeft = Offset(0f, (size.height - label.size.height) / 2))
        val readText = message ?: "${gb(state.ramUsed)} / ${gb(state.ramTotal)} GB"
        val read = measurer.measure(readText, NeonType.readout.copy(fontSize = 10.sp, color = if (message != null) c.accent else c.signal))
        drawText(read, topLeft = Offset(size.width - read.size.width, (size.height - read.size.height) / 2))
        val x0 = 46.dp.toPx()
        val x1 = size.width - read.size.width - 12.dp.toPx()
        val cells = 12
        val gap = 4.dp.toPx()
        val cw = (x1 - x0 - gap * (cells - 1)) / cells
        val ch = 12.dp.toPx()
        val y = (size.height - ch) / 2
        val used = state.ramFraction * cells
        val head = sweep * (cells + 3)
        for (i in 0 until cells) {
            val x = x0 + i * (cw + gap)
            drawRect(c.signal, Offset(x, y), Size(cw, ch), style = Stroke(1.dp.toPx()))
            if (purging) {
                // A bright pulse runs along the cells while memory is cleared.
                val d = head - i
                if (d in 0f..3f) drawRect(c.accent.copy(alpha = 1f - d / 3f), Offset(x, y), Size(cw, ch))
            } else {
                val part = (used - i).coerceIn(0f, 1f)
                if (part > 0f) drawRect(c.signal.copy(alpha = if (part < 1f) 0.55f else 1f), Offset(x, y), Size(cw, ch))
            }
        }
    }
}

/** "Good evening, Night City" and the weather, or a tap to allow location for it. */
@Composable
fun GreetingLine(
    greeting: String,
    weather: WeatherNow?,
    hasPlace: Boolean,
    onPickPlace: () -> Unit,
    purging: Boolean = false,
) {
    val c = LocalNeon.current
    // A purge swaps the greeting for the quickhack, glitching in and out.
    Glitch(trigger = purging) {
        Column {
            DecodeText(
                if (purging) "Quickhack applied" else "$greeting, Night City",
                NeonType.title.copy(fontSize = 22.sp, lineHeight = 24.sp),
                if (purging) c.alert else c.text,
            )
            val line = when {
                purging -> "Clearing RAM // stopping background apps"
                weather != null -> "${weather.condition} // ${weather.tempC}°C" + (if (weather.place.isNotBlank()) " // ${weather.place}" else "")
                !hasPlace -> "Tap to set your district for weather"
                else -> "Weather unavailable // tap to change district"
            }
            Text(
                line,
                style = NeonType.readoutLarge.copy(letterSpacing = 0.6.sp),
                color = if (purging) c.alert else if (weather != null) c.signal else c.dim,
                maxLines = 1,
                modifier = if (purging) Modifier else Modifier.clickable(onClickLabel = "Set weather place", onClick = onPickPlace),
            )
        }
    }
}
