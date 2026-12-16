package dev.coollauncher.ui.neon

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.NeonClock
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlaying
import dev.coollauncher.ui.clock.nextAlarmText
import dev.coollauncher.ui.clock.rememberNow
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.drawer.AppMenu
import dev.coollauncher.ui.gestures.LocalLedger
import dev.coollauncher.ui.gestures.claimsHorizontalSwipes
import dev.coollauncher.ui.music.BarVisualizer
import dev.coollauncher.ui.music.MusicState
import dev.coollauncher.ui.music.formatTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class MusicCallbacks(
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onOpenPlayer: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onGrantAccess: () -> Unit,
    val onOpenMusicApp: () -> Unit,
)

/**
 * The Neon home screen: a HUD clock, a "now playing" panel with an LED meter, and a dock.
 * Everything wipes in on [bootKey] changes (first show and every Home press).
 */
@Composable
fun NeonHome(
    face: NeonClock,
    onFace: (NeonClock) -> Unit,
    music: MusicState,
    bars: AudioBars,
    musicCallbacks: MusicCallbacks,
    favorites: List<AppInfo>,
    mono: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onRemoveFavorite: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    onOpenDrawer: () -> Unit,
    bootKey: Any?,
    modifier: Modifier = Modifier,
) {
    val c = LocalNeon.current
    val boot = rememberBoot(bootKey, durationMs = 1100).value
    Box(modifier.fillMaxSize()) {
        // Backdrop: the wallpaper, darkened, with scan lines and a slow sweep.
        Box(Modifier.fillMaxSize().background(c.bg.copy(alpha = 0.62f)).scanlines(Color.White.copy(alpha = 0.022f)))
        ScanSweep(c.accent.copy(alpha = 0.045f), Modifier.fillMaxSize())
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(18.dp))
            Glitch(trigger = bootKey, Modifier.fillMaxWidth().bootReveal(stagger(boot, 0, 3)), durationMs = 520) {
                NeonClockFace(face, onFace)
            }
            Spacer(Modifier.weight(1f))
            Glitch(trigger = bootKey, Modifier.bootReveal(stagger(boot, 1, 3)), durationMs = 440) {
                NeonMusic(music, bars, musicCallbacks, replay = bootKey)
            }
            Spacer(Modifier.height(18.dp))
            Glitch(trigger = bootKey, Modifier.bootReveal(stagger(boot, 2, 3)), durationMs = 360) {
                NeonDock(favorites, mono, onLaunch, onRemoveFavorite, onAppInfo)
            }
            SwipeHint(onOpenDrawer)
        }
    }
}

// ---------------------------------------------------------------- clock

@Composable
private fun NeonClockFace(face: NeonClock, onFace: (NeonClock) -> Unit) {
    val now = rememberNow()
    Box(
        Modifier
            .fillMaxWidth()
            // Tap does nothing on purpose; double-tap flips through the faces.
            .pointerInput(face) {
                detectTapGestures(onDoubleTap = { onFace(NeonClock.entries[(face.ordinal + 1) % NeonClock.entries.size]) })
            }
            .semantics { contentDescription = "Clock. Double-tap to change the face." },
    ) {
        AnimatedContent(face, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) }, label = "neonFace") { f ->
            when (f) {
                NeonClock.Hud -> HudClock(now)
                NeonClock.Ring -> RingClock(now)
                NeonClock.Stack -> StackClock(now)
            }
        }
    }
}

private val clockDigits = TextStyle(
    fontFamily = NeonType.display,
    fontWeight = FontWeight.Bold,
    fontSize = 128.sp,
    lineHeight = 112.sp,
    letterSpacing = (-2).sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/** Changes every 20 seconds, so the clock glitches three times a minute (and on every new minute). */
private fun glitchTick(now: LocalDateTime) = now.minute * 3 + now.second / 20

private fun is24(context: android.content.Context) = android.text.format.DateFormat.is24HourFormat(context)

private fun hm(now: LocalDateTime, h24: Boolean): Pair<String, String> {
    val h = if (h24) now.hour else (now.hour % 12).let { if (it == 0) 12 else it }
    return "%02d".format(h) to "%02d".format(now.minute)
}

private fun dateReadout(now: LocalDateTime) =
    now.format(DateTimeFormatter.ofPattern("EEE dd MMM", Locale.getDefault())).uppercase()

@Composable
private fun HudClock(now: LocalDateTime) {
    val c = LocalNeon.current
    val context = LocalContext.current
    val (h, m) = hm(now, is24(context))
    val alarm = remember(now.minute) { nextAlarmText(context) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).background(c.accent))
            Spacer(Modifier.width(8.dp))
            Text("LOCAL TIME", style = NeonType.readout, color = c.dim)
            Spacer(Modifier.weight(1f))
            Text(if (is24(context)) "24H" else if (now.hour < 12) "AM" else "PM", style = NeonType.readout, color = c.dim)
        }
        Spacer(Modifier.height(6.dp))
        Glitch(trigger = glitchTick(now)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(h, style = clockDigits, color = c.accent)
                Text(":", style = clockDigits, color = if (now.second % 2 == 0) c.accent else c.accent.copy(alpha = 0.2f))
                Text(m, style = clockDigits, color = c.text)
            }
        }
        Spacer(Modifier.height(10.dp))
        SecondsTicks(now.second, Modifier.fillMaxWidth().height(14.dp))
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            DecodeText(dateReadout(now), NeonType.readoutLarge, c.text)
            Spacer(Modifier.weight(1f))
            if (alarm != null) {
                Text("ALM ", style = NeonType.readoutLarge, color = c.dim)
                Text(alarm, style = NeonType.readoutLarge, color = c.accent)
                Spacer(Modifier.width(12.dp))
            }
            Text("S%02d".format(now.second), style = NeonType.readoutLarge, color = c.signal)
        }
    }
}

/** Sixty ticks: past seconds lit, the current one tall in the signal colour. */
@Composable
private fun SecondsTicks(second: Int, modifier: Modifier) {
    val c = LocalNeon.current
    Canvas(modifier) {
        val step = size.width / 60f
        val w = (step * 0.45f).coerceAtLeast(1.5f)
        for (i in 0 until 60) {
            val x = i * step + step / 2
            val major = i % 5 == 0
            val (col, hFrac) = when {
                i == second -> c.signal to 1f
                i < second -> c.accent.copy(alpha = if (major) 1f else 0.7f) to (if (major) 0.75f else 0.5f)
                else -> c.line to (if (major) 0.75f else 0.4f)
            }
            val hh = size.height * hFrac
            drawLine(col, Offset(x, size.height - hh), Offset(x, size.height), w)
        }
    }
}

@Composable
private fun RingClock(now: LocalDateTime) {
    val c = LocalNeon.current
    val context = LocalContext.current
    val (h, m) = hm(now, is24(context))
    val spin by rememberInfiniteTransition(label = "ring").animateFloat(
        0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart), label = "spin",
    )
    val alarm = remember(now.minute) { nextAlarmText(context) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(212.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                val center = this.center
                // Seconds: 60 arc segments.
                val segSweep = 6f
                for (i in 0 until 60) {
                    val col = when {
                        i == now.second -> c.signal
                        i < now.second -> c.accent
                        else -> c.line
                    }
                    drawArc(col, -90f + i * segSweep + 0.8f, segSweep - 1.6f, false,
                        topLeft = Offset(center.x - r + 6.dp.toPx(), center.y - r + 6.dp.toPx()),
                        size = Size((r - 6.dp.toPx()) * 2, (r - 6.dp.toPx()) * 2),
                        style = Stroke(8.dp.toPx(), cap = StrokeCap.Butt))
                }
                // A slowly turning dashed ring.
                rotate(spin) {
                    val rr = r - 22.dp.toPx()
                    for (i in 0 until 36) {
                        if (i % 3 == 2) continue
                        drawArc(c.dim.copy(alpha = 0.6f), i * 10f, 6f, false,
                            topLeft = Offset(center.x - rr, center.y - rr), size = Size(rr * 2, rr * 2), style = Stroke(1.5.dp.toPx()))
                    }
                }
                // Hours: 12 thick segments.
                val hr = r - 34.dp.toPx()
                val hour = now.hour % 12
                for (i in 0 until 12) {
                    drawArc(if (i <= hour) c.accent.copy(alpha = if (i == hour) 1f else 0.45f) else c.line, -90f + i * 30f + 3f, 24f, false,
                        topLeft = Offset(center.x - hr, center.y - hr), size = Size(hr * 2, hr * 2), style = Stroke(4.dp.toPx()))
                }
                // Marker on the current second.
                val a = (-90f + now.second * 6f + 3f) * PI.toFloat() / 180f
                val tip = Offset(center.x + cos(a) * (r + 2.dp.toPx()), center.y + sin(a) * (r + 2.dp.toPx()))
                drawCircle(c.signal, 3.dp.toPx(), tip)
            }
            Glitch(trigger = glitchTick(now)) {
                Text("$h:$m", style = clockDigits.copy(fontSize = 56.sp, lineHeight = 52.sp, letterSpacing = 0.sp), color = c.text)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("DAY", style = NeonType.readout, color = c.dim)
            DecodeText(now.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())).uppercase(), NeonType.label.copy(fontSize = 18.sp), c.text)
            Spacer(Modifier.height(10.dp))
            Text("DATE", style = NeonType.readout, color = c.dim)
            Text(now.format(DateTimeFormatter.ofPattern("dd.MM.yy")), style = NeonType.readoutLarge, color = c.accent)
            if (alarm != null) {
                Spacer(Modifier.height(10.dp))
                Text("ALARM", style = NeonType.readout, color = c.dim)
                Text(alarm, style = NeonType.readoutLarge, color = c.signal)
            }
        }
    }
}

@Composable
private fun StackClock(now: LocalDateTime) {
    val c = LocalNeon.current
    val context = LocalContext.current
    val (h, m) = hm(now, is24(context))
    val alarm = remember(now.minute) { nextAlarmText(context) }
    val big = clockDigits.copy(fontSize = 144.sp, lineHeight = 118.sp, letterSpacing = (-4).sp)
    Row(verticalAlignment = Alignment.Bottom) {
        Glitch(trigger = glitchTick(now)) {
            Column {
                Text(h, style = big, color = c.accent)
                Text(m, style = big.copy(drawStyle = Stroke(width = 5f)), color = c.text)
            }
        }
        Spacer(Modifier.width(10.dp))
        val side = buildString {
            append(now.format(DateTimeFormatter.ofPattern("EEE.dd.MM.yyyy", Locale.getDefault())).uppercase())
            if (alarm != null) append("  //  ALM $alarm")
        }
        Text(
            side,
            style = NeonType.readoutLarge.copy(letterSpacing = 3.sp),
            color = c.dim,
            maxLines = 1,
            modifier = Modifier.vertical().padding(bottom = 0.dp),
        )
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text("SEC", style = NeonType.readout, color = c.dim)
            Text("%02d".format(now.second), style = NeonType.title.copy(fontSize = 34.sp), color = c.signal)
        }
    }
}

/** Lays the element out rotated a quarter turn, reading bottom to top. */
private fun Modifier.vertical() = layout { measurable, _ ->
    val p = measurable.measure(Constraints())
    layout(p.height, p.width) {
        p.placeWithLayer(-(p.width - p.height) / 2, (p.width - p.height) / 2) { rotationZ = -90f }
    }
}

// ---------------------------------------------------------------- music

@Composable
private fun NeonMusic(state: MusicState, bars: AudioBars, cb: MusicCallbacks, replay: Any?) {
    val c = LocalNeon.current
    Column(
        Modifier
            .fillMaxWidth()
            .hudFrame(c.line, c.accent, cut = 18.dp, fill = c.panel.copy(alpha = 0.88f))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        when (state) {
            is MusicState.Playing -> PlayingPanel(state.now, bars, cb, replay)
            MusicState.Idle -> EmptyPanel(
                tag = "○ STANDBY", tagColor = c.dim, title = "Nothing playing",
                body = "Start a song in any app and it shows up here.",
                action = "OPEN MUSIC", onAction = cb.onOpenMusicApp, bars = bars,
            )
            MusicState.NoAccess -> EmptyPanel(
                tag = "!! SIGNAL LOST", tagColor = c.alert, title = "No music access",
                body = "Allow notification access so this panel can show and control what's playing. Notifications aren't read.",
                action = "GRANT ACCESS", onAction = cb.onGrantAccess, bars = bars,
            )
        }
    }
}

@Composable
private fun PlayingPanel(now: NowPlaying, bars: AudioBars, cb: MusicCallbacks, replay: Any?) {
    val c = LocalNeon.current
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open player", onClick = cb.onOpenPlayer),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (now.isPlaying) "▶ NOW PLAYING" else "❚❚ PAUSED", style = NeonType.readout, color = if (now.isPlaying) c.accent else c.dim)
        Spacer(Modifier.weight(1f))
        Text(now.appLabel.uppercase(), style = NeonType.readout, color = c.dim, maxLines = 1)
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(58.dp).clip(chamfer(10.dp)).background(c.panelHi),
            contentAlignment = Alignment.Center,
        ) {
            if (now.art != null) Image(now.art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Text("♪", style = NeonType.title, color = c.accent)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            DecodeText(now.title, NeonType.title, c.text, replayKey = replay)
            Spacer(Modifier.height(2.dp))
            DecodeText(now.artist.uppercase(), NeonType.readoutLarge, c.dim, replayKey = replay)
        }
    }
    Spacer(Modifier.height(14.dp))
    BarVisualizer(
        source = bars,
        isPlaying = now.isPlaying,
        low = c.signal,
        high = c.accent,
        peak = c.alert,
        off = c.line.copy(alpha = 0.35f),
        segments = 11,
        modifier = Modifier.fillMaxWidth().height(62.dp),
    )
    Spacer(Modifier.height(10.dp))
    NeonSeek(now, cb.onSeek)
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NeonButton(Modifier.weight(1f), onClick = cb.onPrevious, label = "Previous") {
            Icon(Icons.Rounded.SkipPrevious, null, tint = it)
        }
        NeonButton(Modifier.weight(1.6f), onClick = cb.onPlayPause, filled = true, label = if (now.isPlaying) "Pause" else "Play") {
            Icon(if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = it)
        }
        NeonButton(Modifier.weight(1f), onClick = cb.onNext, label = "Next") {
            Icon(Icons.Rounded.SkipNext, null, tint = it)
        }
    }
}

@Composable
private fun EmptyPanel(tag: String, tagColor: Color, title: String, body: String, action: String, onAction: () -> Unit, bars: AudioBars) {
    val c = LocalNeon.current
    Text(tag, style = NeonType.readout, color = tagColor)
    Spacer(Modifier.height(10.dp))
    Glitch(trigger = tag) { Text(title, style = NeonType.title, color = c.text) }
    Spacer(Modifier.height(4.dp))
    Text(body, style = NeonType.label.copy(fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 19.sp), color = c.dim)
    Spacer(Modifier.height(12.dp))
    BarVisualizer(bars, isPlaying = false, low = c.line, high = c.line, off = c.line.copy(alpha = 0.25f), segments = 4,
        modifier = Modifier.fillMaxWidth().height(14.dp))
    Spacer(Modifier.height(12.dp))
    NeonButton(Modifier.fillMaxWidth(), onClick = onAction, filled = true, label = action) { tint ->
        Text("[ $action ]", style = NeonType.readoutLarge.copy(fontWeight = FontWeight.Bold), color = tint)
    }
}

/** A thin line with five-percent ticks and a bar thumb; tap or drag to seek. */
@Composable
private fun NeonSeek(now: NowPlaying, onSeek: (Long) -> Unit) {
    if (now.durationMs <= 0) return
    val c = LocalNeon.current
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(now.isPlaying) { while (now.isPlaying) withFrameMillis { tick = it } }
    var drag by remember { mutableStateOf<Float?>(null) }
    val live = tick.let { (now.positionNow().toFloat() / now.durationMs).coerceIn(0f, 1f) }
    val f = drag ?: live
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(26.dp)
            .claimsHorizontalSwipes(LocalLedger.current)
            .pointerInput(now.durationMs) {
                detectTapGestures { pos -> onSeek(((pos.x / size.width).coerceIn(0f, 1f) * now.durationMs).toLong()) }
            }
            .pointerInput(now.durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { pos -> drag = (pos.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { drag?.let { onSeek((it * now.durationMs).toLong()) }; drag = null },
                    onDragCancel = { drag = null },
                ) { change, dx ->
                    change.consume()
                    drag = ((drag ?: live) + dx / size.width).coerceIn(0f, 1f)
                }
            }
            .semantics { contentDescription = "Seek. ${formatTime(now.positionNow())} of ${formatTime(now.durationMs)}" },
    ) {
        val y = size.height / 2
        drawLine(c.line, Offset(0f, y), Offset(size.width, y), 2.dp.toPx())
        for (i in 0..20) {
            val x = size.width * i / 20f
            val th = if (i % 5 == 0) 6.dp.toPx() else 3.dp.toPx()
            drawLine(if (x <= size.width * f) c.accent.copy(alpha = 0.7f) else c.line, Offset(x, y - th), Offset(x, y + th), 1.dp.toPx())
        }
        drawLine(c.accent, Offset(0f, y), Offset(size.width * f, y), 2.5.dp.toPx())
        val tw = if (drag != null) 6.dp.toPx() else 4.dp.toPx()
        val tH = if (drag != null) size.height else size.height * 0.7f
        drawRect(c.signal, Offset(size.width * f - tw / 2, y - tH / 2), Size(tw, tH))
    }
    val shown = (f * now.durationMs).toLong()
    Row(Modifier.fillMaxWidth()) {
        Text(formatTime(shown), style = NeonType.readout, color = c.text)
        Spacer(Modifier.weight(1f))
        Text("-" + formatTime(now.durationMs - shown), style = NeonType.readout, color = c.dim)
    }
}

/** A chamfered button: outlined, or filled with the accent. It flashes the signal colour on press. */
@Composable
fun NeonButton(
    modifier: Modifier,
    onClick: () -> Unit,
    label: String,
    filled: Boolean = false,
    height: Dp = 48.dp,
    content: @Composable (Color) -> Unit,
) {
    val c = LocalNeon.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = chamfer(10.dp)
    val bg = when {
        pressed -> c.signal
        filled -> c.accent
        else -> Color.Transparent
    }
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(bg)
            .border(1.dp, if (filled || pressed) Color.Transparent else c.line, shape)
            .clickable(interactionSource = source, indication = null, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        content(if (filled || pressed) c.onAccent else c.text)
    }
}

// ---------------------------------------------------------------- dock

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NeonDock(
    favorites: List<AppInfo>,
    mono: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onRemove: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
) {
    val c = LocalNeon.current
    val ledger = LocalLedger.current
    if (favorites.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("QUICK ACCESS", style = NeonType.readout, color = c.dim)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f).height(1.dp).background(c.line))
            Spacer(Modifier.width(10.dp))
            Text("%02d".format(favorites.size), style = NeonType.readout, color = c.accent)
        }
        Spacer(Modifier.height(10.dp))
        favorites.chunked(5).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { app ->
                    var menu by remember { mutableStateOf(false) }
                    var bounds by remember { mutableStateOf<Rect?>(null) }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .padding(vertical = 6.dp)
                                .size(58.dp)
                                .clip(chamfer(10.dp))
                                .background(c.panel.copy(alpha = 0.7f))
                                .border(1.dp, c.line, chamfer(10.dp))
                                .onGloballyPositioned { bounds = it.boundsInRoot() }
                                .combinedClickable(
                                    onClickLabel = "Open ${app.label}",
                                    onLongClick = { ledger.childHandled(); menu = true },
                                    onClick = { onLaunch(app, bounds) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            NativeIcon(app, mono, Modifier.size(40.dp))
                        }
                        AppMenu(
                            expanded = menu,
                            onDismiss = { menu = false },
                            isFavorite = true,
                            onToggleFavorite = { onRemove(app) },
                            onAppInfo = { onAppInfo(app) },
                            onUninstall = null,
                        )
                    }
                }
                repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SwipeHint(onOpen: () -> Unit) {
    val c = LocalNeon.current
    val a by rememberInfiniteTransition(label = "hint").animateFloat(
        0.35f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "hintA",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clickable(onClickLabel = "Open all apps", onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        Text("▲  SWIPE UP  //  APPS", style = NeonType.readout, color = c.accent.copy(alpha = a))
    }
}
