package dev.coollauncher.ui.neon

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.WeatherNow
import dev.coollauncher.ui.components.NativeIcon
import kotlin.random.Random
import kotlinx.coroutines.delay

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
        fault = null // never rest in the middle of one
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

/** What the health panel is telling you, above its bar. */
private fun healthLabel(s: PhoneState) = when {
    s.hot && s.battery < 15 -> "Critical, running hot"
    s.hot -> "Overheating"
    s.charging && s.battery >= 100 -> "Health, full"
    s.charging -> "Charging"
    s.critical -> "Critical, plug in"
    else -> "Health"
}

/**
 * Battery as a health panel: the charge in a cut level box, a crimson bar under a thin rail
 * with the danger mark at 15%, temperature cells whose last few are the overheat zone, and
 * "46 of 100" on the right. Every ten seconds it suffers one of five faults: torn slices, a
 * colour split, a brown-out, scrambled digits, or a "hit" that knocks the bar down and lets
 * it crawl back.
 */
@Composable
fun HealthBar(state: PhoneState, modifier: Modifier = Modifier, animate: Boolean = true) {
    val c = LocalNeon.current
    val fault = rememberFault(animate)
    val measurer = rememberTextMeasurer()
    // A sliver of light runs along the bar while charging. It ticks only then.
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(state.charging, animate) {
        if (state.charging && animate) while (true) { sweep.snapTo(0f); sweep.animateTo(1f, tween(1700, easing = LinearEasing)); delay(500) }
        else sweep.snapTo(0f)
    }
    val fill = if (c.mode == NeonMode.Nominal) c.alert else c.accent
    val seed = ((fault?.t ?: 0f) * 30).toInt()
    val r = Random(seed + (fault?.kind ?: 0) * 100)
    val scramble = fault?.kind == 3
    val level = (if (scramble) r.nextInt(10, 99) else state.battery).toString()
    Canvas(
        modifier
            .fillMaxWidth()
            .height(70.dp)
            .graphicsLayer { alpha = if (fault?.kind == 2 && (fault.t * 9).toInt() % 3 == 0) 0.35f else 1f }
            .semantics { contentDescription = "Battery ${state.battery} percent${if (state.charging) ", charging" else ""}, ${state.tempC.toInt()} degrees" },
    ) {
        val u = 1.dp.toPx()
        val box = 50 * u
        val boxH = 44 * u
        val top = 20 * u
        val x0 = box + 12 * u
        val x1 = size.width - 96 * u
        val barW = x1 - x0
        val barTop = top + 6 * u
        val barH = 16 * u
        val cut = 7 * u

        /** The bar's shape up to [to], with its far end cut at 45 degrees. */
        fun bar(to: Float) = Path().apply {
            val b = x0 + barW * to.coerceIn(0f, 1f)
            val k = cut.coerceAtMost(b - x0)
            moveTo(x0, barTop); lineTo(b, barTop); lineTo(b, barTop + barH - k); lineTo(b - k, barTop + barH); lineTo(x0, barTop + barH); close()
        }

        fun body() {
            // Level box.
            val k = 10 * u
            val plate = Path().apply {
                moveTo(0f, top); lineTo(box - k, top); lineTo(box, top + k); lineTo(box, top + boxH); lineTo(k, top + boxH); lineTo(0f, top + boxH - k); close()
            }
            drawPath(plate, lerp(c.bg, c.signal, 0.16f).copy(alpha = 0.85f))
            drawPath(plate, c.signal, style = Stroke(1.5f * u))
            if (state.charging) {
                val bx = box / 2 - 8 * u
                val by = top + boxH / 2 - 14 * u
                drawPath(Path().apply {
                    moveTo(bx + 11 * u, by); lineTo(bx, by + 16 * u); lineTo(bx + 7 * u, by + 16 * u)
                    lineTo(bx + 5 * u, by + 28 * u); lineTo(bx + 16 * u, by + 11 * u); lineTo(bx + 9 * u, by + 11 * u); close()
                }, c.signal)
            } else {
                val lv = measurer.measure(level, TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Bold, fontSize = 23.sp, color = c.signal))
                drawText(lv, topLeft = Offset((box - lv.size.width) / 2, top + (boxH - lv.size.height) / 2))
            }

            // State on the left, time to full on the right while charging.
            val lab = measurer.measure(healthLabel(state), NeonType.readout.copy(fontWeight = FontWeight.SemiBold, color = if (state.critical) c.accent else c.text))
            drawText(lab, topLeft = Offset(x0, top - lab.size.height - 1 * u))
            if (state.charging && state.minutesToFull > 0) {
                val m = state.minutesToFull
                val eta = measurer.measure("Full in " + if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m", NeonType.readout.copy(color = c.signal))
                drawText(eta, topLeft = Offset(size.width - eta.size.width, top - eta.size.height - 1 * u))
            }

            // The rail: full length, with ticks at the ends and the danger mark at 15%.
            drawRect(c.signal, Offset(x0, top), Size(barW, 2 * u))
            drawRect(c.signal, Offset(x1 - 2 * u, top), Size(2 * u, 6 * u))
            drawRect(c.alert, Offset(x0 + barW * 0.15f - u, top), Size(2 * u, 6 * u))

            drawPath(bar(1f), lerp(c.bg, c.text, 0.13f).copy(alpha = 0.80f))
            if (state.critical) clipPath(bar(1f)) {
                // What's gone is taped off with hazard stripes.
                var x = x0 - barH
                while (x < x1 + barH) {
                    drawLine(c.accent.copy(alpha = 0.55f), Offset(x, barTop + barH), Offset(x + barH, barTop), 5 * u)
                    x += 13 * u
                }
            }
            val frac = if (scramble) r.nextFloat() else state.battery / 100f
            val shown = if (fault?.kind == 4) (frac - 0.22f * (1f - fault.t)).coerceAtLeast(0.02f) else frac.coerceAtLeast(0.02f)
            // Took a hit: a white chunk marks the loss and drains away.
            if (fault?.kind == 4) drawPath(bar(frac), Color.White.copy(alpha = 0.85f * (1f - fault.t)))
            if (state.critical) drawPath(bar(shown + 0.015f), c.bg)
            drawPath(bar(shown), Brush.horizontalGradient(listOf(lerp(fill, c.bg, 0.38f), fill), x0, x0 + barW * shown))
            clipPath(bar(shown)) {
                drawRect(Color.White.copy(alpha = 0.30f), Offset(x0, barTop), Size(barW, 2 * u))
                for (i in 1..9) drawRect(c.bg.copy(alpha = 0.55f), Offset(x0 + barW * i / 10f - u / 2, barTop), Size(1.5f * u, barH))
                if (sweep.value > 0f) drawRect(Color.White.copy(alpha = 0.55f * (1f - sweep.value)), Offset(x0 + barW * shown * sweep.value, barTop), Size(8 * u, barH))
            }

            // Temperature: one cell per two degrees, the last few framed as the overheat zone.
            val cells = 25
            val gap = 2 * u
            val cw = (barW * 0.74f - gap * (cells - 1)) / cells
            val cy = barTop + barH + 6 * u
            val ch = 10 * u
            val lit = (state.tempC / 2f).toInt().coerceIn(0, cells)
            val danger = (PhoneState.HOT_C / 2f).toInt()
            for (i in 0 until cells) {
                val on = i < lit
                val hue = if (i >= danger) c.alert else c.signal
                drawRect(if (on) hue else lerp(c.bg, hue, 0.28f), Offset(x0 + i * (cw + gap), cy), Size(cw, ch))
            }
            val temp = measurer.measure("${state.tempC.toInt()}°C", NeonType.readout.copy(fontWeight = FontWeight.SemiBold, color = if (state.hot) c.alert else c.text))
            drawText(temp, topLeft = Offset(x0 + cells * (cw + gap) + 5 * u, cy + ch / 2 - temp.size.height / 2))

            // Current of max.
            val cur = measurer.measure(level, TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.SemiBold, fontSize = if (level.length > 2) 27.sp else 34.sp, color = fill))
            val max = measurer.measure("100", TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = lerp(c.bg, fill, 0.75f)))
            val base = barTop + barH + 5 * u
            val rx = size.width - max.size.width
            if (level != "100") drawText(max, topLeft = Offset(rx, base - max.firstBaseline))
            val right = if (level != "100") rx - 5 * u else size.width
            drawText(cur, topLeft = Offset(right - cur.size.width, base - cur.firstBaseline))
        }

        when (fault?.kind) {
            0 -> { // Torn slices.
                val slices = 5
                val sh = size.height / slices
                for (i in 0 until slices) {
                    val dx = if (r.nextFloat() < 0.5f) r.nextInt(-18, 19).dp.toPx() * (1f - fault.t) else 0f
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
    val paint = Paint()
    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), paint)
    block()
    drawRect(color, blendMode = BlendMode.SrcIn)
    drawContext.canvas.restore()
}

/**
 * Memory in use as a deck's RAM: outlined cells that fill up, the last ones turning red when
 * it's nearly full. Tap to stop background apps ([onClick]); while [purging] a pulse runs
 * along the cells, then [message] (for example "Freed 1.2 GB") stands in for a moment.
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
    // Only ticks while a purge runs; an always-on transition would redraw home for nothing.
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(purging) {
        if (purging) while (true) { sweep.snapTo(0f); sweep.animateTo(1f, tween(520, easing = LinearEasing)) }
    }
    Canvas(
        modifier.fillMaxWidth().height(40.dp)
            .then(if (onClick != null) Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Stop background apps", onClick = onClick) else Modifier)
            .semantics { contentDescription = "Memory ${gb(state.ramUsed)} of ${gb(state.ramTotal)} gigabytes in use" },
    ) {
        val u = 1.dp.toPx()
        val label = measurer.measure(if (purging) "Purge" else "RAM", TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = if (purging) c.accent else c.signal))
        drawText(label, topLeft = Offset(0f, (size.height - label.size.height) / 2))
        val x0 = 62 * u
        if (message != null) {
            val m = measurer.measure(message, NeonType.readoutLarge.copy(fontWeight = FontWeight.SemiBold, color = c.accent))
            drawText(m, topLeft = Offset(x0, (size.height - m.size.height) / 2))
            return@Canvas
        }
        val read = measurer.measure("${gb(state.ramUsed)} / ${gb(state.ramTotal)} GB", NeonType.readout.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text))
        drawText(read, topLeft = Offset(size.width - read.size.width, (size.height - read.size.height) / 2))
        val x1 = size.width - 96 * u
        val cells = 12
        val gap = 4 * u
        val cw = (x1 - x0 - gap * (cells - 1)) / cells
        val ch = 16 * u
        val y = (size.height - ch) / 2
        val used = state.ramFraction * cells
        for (i in 0 until cells) {
            val x = x0 + i * (cw + gap)
            val col = if (i >= cells - 2 && state.ramFraction > 0.85f) c.alert else c.signal
            // One corner cut, like everything else here.
            val k = 4 * u
            val cell = Path().apply { moveTo(x, y); lineTo(x + cw, y); lineTo(x + cw, y + ch - k); lineTo(x + cw - k, y + ch); lineTo(x, y + ch); close() }
            drawPath(cell, c.bg.copy(alpha = 0.55f))
            if (purging) {
                // A bright pulse runs along the cells while memory is cleared.
                val d = sweep.value * (cells + 3) - i
                if (d in 0f..3f) drawPath(cell, c.accent.copy(alpha = 1f - d / 3f))
            } else {
                val part = (used - i).coerceIn(0f, 1f)
                if (part > 0f) clipRect(x, y, x + cw * part, y + ch) { drawPath(cell, col) }
            }
            drawPath(cell, col, style = Stroke(1.3f * u))
        }
    }
}

/** "Good evening, Night City", then the date and the weather. Tap the weather to pick your district. */
@Composable
fun GreetingLine(
    greeting: String,
    date: String,
    alarm: String?,
    weather: WeatherNow?,
    hasPlace: Boolean,
    onPickPlace: () -> Unit,
    purging: Boolean = false,
    waiting: List<AppInfo> = emptyList(),
    onNotifications: () -> Unit = {},
) {
    val c = LocalNeon.current
    // A purge swaps the greeting for the quickhack, glitching in and out.
    Glitch(trigger = purging) {
        Column {
            DecodeText(
                if (purging) "Quickhack applied" else "$greeting, Night City",
                NeonType.title.copy(fontSize = 21.sp, lineHeight = 26.sp, shadow = Shadow(if (purging) c.signal else c.ghostA, Offset(-3.5f, 0f), 0.1f)),
                if (purging) c.alert else c.text,
            )
            Spacer(Modifier.height(3.dp))
            if (purging) {
                Text("Stopping background apps", style = NeonType.readoutLarge, color = c.alert)
                Text("The lights come back when it's done", style = NeonType.readoutLarge, color = c.text)
            } else {
                Row {
                    Text(date, style = NeonType.readoutLarge, color = c.text, maxLines = 1)
                    if (alarm != null) Text("Alarm $alarm", style = NeonType.readoutLarge, color = c.accent, maxLines = 1, modifier = Modifier.padding(start = 14.dp))
                    if (waiting.isNotEmpty()) {
                        Spacer(Modifier.weight(1f))
                        // Taller than the line but measured as nothing, so the clock below never moves.
                        Row(
                            Modifier
                                .layout { m, k -> val p = m.measure(k.copy(minHeight = 0, maxHeight = 44.dp.roundToPx())); layout(p.width, 0) { p.place(0, 9.dp.roundToPx() - p.height / 2) } }
                                .height(44.dp)
                                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Show notifications", onClick = onNotifications)
                                .semantics(mergeDescendants = true) { contentDescription = "Waiting: " + waiting.joinToString { it.label } }
                                .padding(start = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val fit = if (alarm == null) 4 else 2
                            // Never "+1" where the icon itself would fit.
                            val show = if (waiting.size <= fit) waiting else waiting.take(fit - 1)
                            show.forEach { NativeIcon(it, false, Modifier.size(24.dp), tint = c.accent) }
                            if (show.size < waiting.size) Text("+${waiting.size - show.size}", style = NeonType.readoutLarge, color = c.accent, maxLines = 1)
                        }
                    }
                }
                Text(
                    when {
                        weather != null -> "${weather.tempC}° ${weather.condition.lowercase()}" + (if (weather.place.isNotBlank()) " in ${weather.place}" else "")
                        !hasPlace -> "Tap to set your district for weather"
                        else -> "Weather unavailable. Tap to change district"
                    },
                    style = NeonType.readoutLarge,
                    color = if (weather != null) c.signal else c.text,
                    maxLines = 1,
                    modifier = Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Set weather place", onClick = onPickPlace),
                )
            }
        }
    }
}
