package dev.coollauncher.ui.neon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlaying
import dev.coollauncher.system.WhileVisible
import dev.coollauncher.ui.gestures.LocalLedger
import dev.coollauncher.ui.gestures.claimsHorizontalSwipes
import dev.coollauncher.ui.music.BarVisualizer
import kotlinx.coroutines.delay

sealed interface MusicState {
    data object NoAccess : MusicState
    data object Idle : MusicState
    data class Playing(val now: NowPlaying) : MusicState
}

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
 * Radioport: a beat-up music deck bolted to the bottom of the screen, under your thumb. With
 * nothing playing it shrinks to one line.
 */
@Composable
fun MusicStrip(state: MusicState, bars: AudioBars, cb: MusicCallbacks, replay: Any?, shown: Boolean = true) {
    val c = LocalNeon.current
    val now = (state as? MusicState.Playing)?.now
    val playing = now?.isPlaying == true && shown
    Box {
        Column(Modifier.fillMaxWidth().held(playing).padding(DECK_RIM).chassis(c).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
            when (state) {
                is MusicState.Playing -> Player(state.now, cb, replay)
                MusicState.Idle -> QuietRow("Dead air", "Nothing playing", "Open music", cb.onOpenMusicApp)
                MusicState.NoAccess -> QuietRow("Radio's locked", "Allow notification access to control music here", "Allow", cb.onGrantAccess)
            }
        }
        // Over the deck, in the gap it leaves, so the deck itself isn't redrawn with them.
        if (now != null) BarVisualizer(
            source = bars, isPlaying = playing, low = c.signal, high = c.accent, peak = c.alert,
            segments = 9, modifier = Modifier.padding(DECK_RIM).padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().height(BARS),
        )
    }
}

private val BARS = 54.dp

/** Room round the deck for its outline, which a picture cut to the deck's own size would lose. */
internal val DECK_RIM = 2.dp

@Composable
private fun QuietRow(title: String, text: String, action: String, onAction: () -> Unit) {
    val c = LocalNeon.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = NeonType.title.copy(fontSize = 18.sp, lineHeight = 23.sp), color = c.text)
            Text(text, style = NeonType.readoutLarge, color = c.dim)
        }
        Spacer(Modifier.width(12.dp))
        NeonButton(Modifier, onClick = onAction, label = action, height = 44.dp) { tint ->
            Text(action, style = NeonType.label.copy(fontSize = 15.sp), color = tint, modifier = Modifier.padding(horizontal = 18.dp))
        }
    }
}

@Composable
private fun Player(now: NowPlaying, cb: MusicCallbacks, replay: Any?) {
    val c = LocalNeon.current
    Spacer(Modifier.height(BARS + 2.dp))
    Seek(now, cb.onSeek)
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Open ${now.appLabel}", onClick = cb.onOpenPlayer),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(52.dp).clip(chamfer(10.dp)).background(c.panelHi), contentAlignment = Alignment.Center) {
                if (now.art != null) Image(now.art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Rounded.MusicNote, null, tint = c.accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // Titles come in every script, so they use the reading face, which falls back cleanly.
                DecodeText(now.title, NeonType.label.copy(fontSize = 18.sp, lineHeight = 22.sp), c.text, replayKey = replay)
                Text(now.artist.ifBlank { now.appLabel }, style = NeonType.readoutLarge, color = c.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Control(Icons.Rounded.SkipPrevious, "Previous", cb.onPrevious)
        NeonButton(Modifier.width(56.dp), onClick = cb.onPlayPause, filled = true, label = if (now.isPlaying) "Pause" else "Play", height = 46.dp) {
            Icon(if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = it)
        }
        Control(Icons.Rounded.SkipNext, "Next", cb.onNext)
    }
}

@Composable
private fun Control(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = LocalNeon.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier.size(46.dp).clickable(source, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (pressed) c.signal else c.text, modifier = Modifier.size(28.dp)) }
}

/** The ground line the sound towers stand on. Tap or drag it to seek. */
@Composable
private fun Seek(now: NowPlaying, onSeek: (Long) -> Unit) {
    if (now.durationMs <= 0) return
    val c = LocalNeon.current
    // Four updates a second is plenty for a line this long; a drag redraws on its own.
    var tick by remember { mutableIntStateOf(0) }
    WhileVisible(now.isPlaying) { while (now.isPlaying) { delay(250); tick++ } }
    var drag by remember { mutableStateOf<Float?>(null) }
    // Read while drawing: a tick moves the line without rebuilding the row. The time changes once a second.
    val live = { tick.let { (now.positionNow().toFloat() / now.durationMs).coerceIn(0f, 1f) } }
    val time by remember(now) { derivedStateOf { formatTime(((drag ?: live()) * now.durationMs).toLong()) } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(time, style = NeonType.readout, color = c.text, modifier = Modifier.width(44.dp))
        Canvas(
            Modifier
                .weight(1f)
                .height(36.dp)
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
                        drag = ((drag ?: live()) + dx / size.width).coerceIn(0f, 1f)
                    }
                }
                .semantics { contentDescription = "Seek. ${formatTime(now.positionNow())} of ${formatTime(now.durationMs)}" }
                .graphicsLayer(),
        ) {
            val y = size.height / 2
            val th = if (drag != null) 5.dp.toPx() else 3.dp.toPx()
            val x = size.width * (drag ?: live())
            drawRect(c.text.copy(alpha = 0.22f), Offset(0f, y - th / 2), Size(size.width, th))
            drawRect(c.accent, Offset(0f, y - th / 2), Size(x, th))
            // A slanted marker, cut the same way as the battery bar's end.
            val hh = if (drag != null) 11.dp.toPx() else 7.dp.toPx()
            val s = 4.dp.toPx()
            drawPath(Path().apply { moveTo(x - s + 2, y + hh); lineTo(x + 2, y - hh); lineTo(x + s + 2, y - hh); lineTo(x + 2, y + hh); close() }, c.text)
        }
        Text(formatTime(now.durationMs), style = NeonType.readout, color = c.dim, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
    }
}

/** A cut-corner button: filled with the accent, or a dark plate. It flashes the signal colour on press. */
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
    Box(
        modifier
            .height(height)
            .clip(chamfer(9.dp))
            .background(if (pressed) c.signal else if (filled) c.accent else c.panelHi)
            .clickable(source, null, onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content(if (filled || pressed) c.onAccent else c.accent) }
}
