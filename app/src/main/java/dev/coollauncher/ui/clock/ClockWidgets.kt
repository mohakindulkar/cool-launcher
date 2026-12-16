package dev.coollauncher.ui.clock

import android.app.AlarmManager
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.data.ClockStyle
import dev.coollauncher.ui.shapes.PolygonShape
import dev.coollauncher.ui.theme.ClockType
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Ticks once a second, aligned to the wall clock so minutes flip on time. */
@Composable
fun rememberNow(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }
    return now
}

private fun nextAlarmText(context: Context): String? {
    val info = context.getSystemService(AlarmManager::class.java).nextAlarmClock ?: return null
    val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(info.triggerTime), ZoneId.systemDefault())
    if (at.isAfter(LocalDateTime.now().plusHours(24))) return null
    val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (DateFormat.is24HourFormat(context)) "Hm" else "hm")
    return at.format(DateTimeFormatter.ofPattern(pattern))
}

private fun dateText(now: LocalDateTime, skeleton: String): String =
    now.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)))

/** Faint shadow so light digits stay readable on bright wallpapers. */
private val legibility = Shadow(color = Color.Black.copy(alpha = 0.35f), offset = Offset(0f, 2f), blurRadius = 12f)

@Composable
fun ClockFace(style: ClockStyle, now: LocalDateTime, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val is24 = DateFormat.is24HourFormat(context)
    val spoken = dateText(now, if (is24) "EEEEdMMMMHm" else "EEEEdMMMMhm")
    Box(modifier.semantics { contentDescription = spoken }) {
        when (style) {
            ClockStyle.Tall -> TallClock(now, is24)
            ClockStyle.Dial -> DialClock(now)
            ClockStyle.Wide -> WideClock(now, is24)
        }
    }
}

/** Stacked condensed digits. Each digit rolls in on its own when it changes. */
@Composable
private fun TallClock(now: LocalDateTime, is24: Boolean) {
    val hour = now.format(DateTimeFormatter.ofPattern(if (is24) "HH" else "hh"))
    val minute = now.format(DateTimeFormatter.ofPattern("mm"))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Two digit rows (0.775em each, 0.06em apart) plus the date row must fit.
        val byHeight = (maxHeight.value - 72f) / (FIGURE_HEIGHT_EM * 2 + 0.06f)
        val byWidth = maxWidth.value / 0.6f
        val size = minOf(byHeight, byWidth).coerceIn(64f, 300f).sp
        val style = ClockType.tall.copy(
            fontSize = size,
            lineHeight = size * 0.8f,
            color = MaterialTheme.colorScheme.primaryFixed,
            shadow = legibility,
        )
        Column {
            DigitRow(hour, style)
            Spacer(Modifier.height(with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.06f).toDp() }))
            DigitRow(minute, style.copy(color = MaterialTheme.colorScheme.primaryFixedDim))
            Spacer(Modifier.height(16.dp))
            DateRow(now)
        }
    }
}

/**
 * One row of big digits. Each glyph box is exactly the figure height, with the baseline on its
 * bottom edge, so rows stack tightly whatever the font's line metrics say.
 */
@Composable
private fun DigitRow(text: String, style: TextStyle) {
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val figurePx = with(density) { style.fontSize.toPx() } * FIGURE_HEIGHT_EM
    Row(Modifier.clipToBounds().padding(horizontal = 4.dp)) {
        text.forEachIndexed { i, c ->
            AnimatedContent(
                targetState = c,
                transitionSpec = {
                    ContentTransform(
                        slideInVertically(spec) { it } + fadeIn(fade),
                        slideOutVertically(spec) { -it } + fadeOut(fade),
                        sizeTransform = SizeTransform(clip = false),
                    )
                },
                label = "digit$i",
            ) { ch ->
                Text(
                    ch.toString(),
                    style = style,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.layout { measurable, constraints ->
                        val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                        val baseline = p[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: p.height
                        // Round digits overshoot the baseline a little: leave room so they aren't clipped flat.
                        val overshoot = (figurePx * 0.03f).toInt()
                        val h = figurePx.toInt() + overshoot
                        layout(p.width, h) { p.placeRelative(0, h - overshoot - baseline) }
                    },
                )
            }
        }
    }
}

/** Digit height in em for the tall setting (YTFI 788 on a 2048 grid, measured). */
private const val FIGURE_HEIGHT_EM = 0.775f

@Composable
private fun DateRow(now: LocalDateTime) {
    val context = LocalContext.current
    val alarm = remember(now.minute) { nextAlarmText(context) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Text(
                dateText(now, "EEEdMMM"),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        if (alarm != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ) {
                Row(
                    Modifier.padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Alarm, contentDescription = "Next alarm", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(alarm, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/** An analog face inside a 12-sided cookie, with a seconds dot riding the scallops. */
@Composable
private fun DialClock(now: LocalDateTime) {
    val colors = MaterialTheme.colorScheme
    val cookie = remember { PolygonShape(MaterialShapes.Cookie12Sided) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val dial = minOf(maxHeight * 0.92f, maxWidth * 0.56f)
    Row(
        Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(
            Modifier.size(dial).clip(cookie).background(colors.primaryContainer),
        ) {
            Canvas(Modifier.fillMaxSize().padding(14.dp)) {
                val c = center
                val r = size.minDimension / 2f
                // Hour marks: four bold dots at the quarters, the rest small.
                for (i in 0 until 12) {
                    val major = i % 3 == 0
                    rotate(i * 30f, c) {
                        drawCircle(
                            color = colors.onPrimaryContainer.copy(alpha = if (major) 0.9f else 0.35f),
                            radius = if (major) r * 0.045f else r * 0.025f,
                            center = Offset(c.x, c.y - r * 0.86f),
                        )
                    }
                }
                val minutes = now.minute + now.second / 60f
                val hours = (now.hour % 12) + minutes / 60f
                rotate(hours * 30f, c) {
                    drawLine(colors.onPrimaryContainer, c, Offset(c.x, c.y - r * 0.48f), strokeWidth = r * 0.13f, cap = StrokeCap.Round)
                }
                rotate(minutes * 6f, c) {
                    drawLine(colors.primary, c, Offset(c.x, c.y - r * 0.74f), strokeWidth = r * 0.08f, cap = StrokeCap.Round)
                }
                rotate(now.second * 6f, c) {
                    drawCircle(colors.tertiary, radius = r * 0.06f, center = Offset(c.x, c.y - r * 0.86f))
                }
                drawCircle(colors.onPrimaryContainer, radius = r * 0.07f, center = c)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                now.dayOfMonth.toString(),
                style = ClockType.dialDate.copy(color = colors.primaryFixed, shadow = legibility),
            )
            Text(
                dateText(now, "EEEE"),
                style = MaterialTheme.typography.titleLarge.copy(shadow = legibility),
                color = colors.primaryFixedDim,
            )
            Text(
                dateText(now, "MMMM"),
                style = MaterialTheme.typography.titleMedium.copy(shadow = legibility),
                color = colors.primaryFixedDim.copy(alpha = 0.8f),
            )
        }
    }
    }
}

/** One extended, light line: the opposite end of the width axis from Tall. */
@Composable
private fun WideClock(now: LocalDateTime, is24: Boolean) {
    val time = now.format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm"))
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
        val size = (maxWidth.value / (time.length * 0.74f)).coerceIn(48f, 150f).sp
        Column {
            Text(
                time,
                style = ClockType.wide.copy(fontSize = size, lineHeight = size, color = MaterialTheme.colorScheme.primaryFixed, shadow = legibility),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            DateRow(now)
            Spacer(Modifier.height(12.dp))
        }
    }
}
