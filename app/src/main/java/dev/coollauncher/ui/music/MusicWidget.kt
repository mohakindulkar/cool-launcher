package dev.coollauncher.ui.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.pointer.pointerInput
import dev.coollauncher.ui.gestures.claimsHorizontalSwipes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import dev.coollauncher.media.AudioBars
import dev.coollauncher.media.NowPlaying
import dev.coollauncher.ui.shapes.MorphShape
import dev.coollauncher.ui.shapes.PolygonShape

sealed interface MusicState {
    data object NoAccess : MusicState
    data object Idle : MusicState
    data class Playing(val now: NowPlaying) : MusicState
}

private val CardShape = RoundedCornerShape(36.dp)

@Composable
fun MusicWidget(
    state: MusicState,
    bars: AudioBars,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenPlayer: () -> Unit,
    onSeek: (Long) -> Unit,
    onGrantAccess: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenMusicApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) },
            label = "music",
        ) { s ->
            when (s) {
                is MusicState.Playing -> PlayerContent(s.now, bars, onPlayPause, onNext, onPrevious, onOpenPlayer, onSeek)
                MusicState.Idle -> EmptyContent(
                    title = "Nothing playing",
                    body = "Start a song in any music app and it shows up here.",
                    action = "Open music app",
                    onAction = onOpenMusicApp,
                    bars = bars,
                )
                MusicState.NoAccess -> EmptyContent(
                    title = "See what's playing",
                    body = "Allow notification access so this card can show and control your music. Notifications aren't read.",
                    action = "Allow access",
                    onAction = onGrantAccess,
                    secondary = "Setting greyed out? Open app info, tap ⋮ and allow restricted settings.",
                    onSecondary = onOpenAppInfo,
                    bars = bars,
                )
            }
        }
    }
}

@Composable
private fun PlayerContent(
    now: NowPlaying,
    bars: AudioBars,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenPlayer: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(18.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClickLabel = "Open ${now.appLabel.ifEmpty { "player" }}", onClick = onOpenPlayer),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpinningArt(now)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    now.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = 2),
                )
                Text(
                    now.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        BarVisualizer(
            source = bars,
            isPlaying = now.isPlaying,
            low = colors.primary.copy(alpha = 0.55f),
            high = colors.tertiary,
            modifier = Modifier.fillMaxWidth().height(64.dp),
        )
        Spacer(Modifier.height(6.dp))
        SeekBar(now, onSeek)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = onPrevious,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).height(60.dp),
            ) { Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous track") }
            PlayPauseButton(now.isPlaying, onPlayPause, Modifier.weight(1.4f).height(68.dp))
            FilledTonalIconButton(
                onClick = onNext,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).height(60.dp),
            ) { Icon(Icons.Rounded.SkipNext, contentDescription = "Next track") }
        }
    }
}

/** Album art in a 9-sided cookie that turns slowly while music plays, like a record. */
@Composable
private fun SpinningArt(now: NowPlaying) {
    val colors = MaterialTheme.colorScheme
    val shape = remember { PolygonShape(MaterialShapes.Cookie9Sided) }
    val spin = rememberInfiniteTransition(label = "spin")
    val angle by if (now.isPlaying) {
        spin.animateFloat(0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "angle")
    } else remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    Box(
        Modifier.size(76.dp).graphicsLayer { rotationZ = angle }.clip(shape).background(colors.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val art = now.art
        if (art != null) {
            Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = colors.onPrimaryContainer,
                modifier = Modifier.size(32.dp).rotate(-angle),
            )
        }
    }
}

/**
 * Wavy progress that you can tap or drag to seek. While dragging, the wave flattens,
 * a tall thumb appears and the time labels follow your finger.
 */
@Composable
private fun SeekBar(now: NowPlaying, onSeek: (Long) -> Unit) {
    if (now.durationMs <= 0) return
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(now.isPlaying) {
        while (now.isPlaying) withFrameMillis { tick = it }
    }
    var drag by remember { mutableStateOf<Float?>(null) }
    val colors = MaterialTheme.colorScheme
    val live = tick.let { (now.positionNow().toFloat() / now.durationMs).coerceIn(0f, 1f) }
    val fraction = drag ?: live
    val thumb by animateFloatAsState(if (drag != null) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "thumb")
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .claimsHorizontalSwipes(dev.coollauncher.ui.gestures.LocalLedger.current)
                .pointerInput(now.durationMs) {
                    detectTapGestures { pos ->
                        onSeek((pos.x / size.width).coerceIn(0f, 1f).times(now.durationMs).toLong())
                    }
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
                .semantics {
                    contentDescription = "Seek. ${formatTime(now.positionNow())} of ${formatTime(now.durationMs)}"
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            LinearWavyProgressIndicator(
                progress = { fraction },
                color = colors.primary,
                trackColor = colors.surfaceContainerHighest,
                amplitude = { if (now.isPlaying && drag == null) 1f else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            if (thumb > 0.01f) {
                Canvas(Modifier.fillMaxSize()) {
                    val x = size.width * fraction
                    val h = size.height * (0.4f + 0.6f * thumb)
                    drawRoundRect(
                        color = colors.primary,
                        topLeft = androidx.compose.ui.geometry.Offset(x - 3.dp.toPx(), (size.height - h) / 2f),
                        size = androidx.compose.ui.geometry.Size(6.dp.toPx(), h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            val shown = (fraction * now.durationMs).toLong()
            Text(formatTime(shown), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("−" + formatTime(now.durationMs - shown), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

internal fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Circle when paused, rounded square while playing, squeezed toward a cookie when pressed. */
@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Square) }
    val pressMorph = remember { Morph(MaterialShapes.Square, MaterialShapes.Cookie4Sided) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val spatial = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val progress by animateFloatAsState(if (isPlaying) 1f else 0f, spatial, label = "playShape")
    val squeeze by animateFloatAsState(if (pressed) 1f else 0f, spatial, label = "press")
    val shape = if (squeeze > 0.01f) MorphShape(pressMorph, squeeze * 0.6f) else MorphShape(morph, progress)
    Box(
        modifier
            .clip(shape)
            .background(colors.primary)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClickLabel = if (isPlaying) "Pause" else "Play",
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isPlaying) "Pause" else "Play",
            tint = colors.onPrimary,
            modifier = Modifier.size(34.dp),
        )
    }
}

@Composable
private fun EmptyContent(
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
    bars: AudioBars,
    secondary: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = remember { PolygonShape(MaterialShapes.Cookie9Sided) }
    Column(Modifier.padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(shape).background(colors.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colors.onSecondaryContainer)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        BarVisualizer(
            source = bars,
            isPlaying = false,
            low = colors.outlineVariant,
            high = colors.outlineVariant,
            modifier = Modifier.fillMaxWidth().height(16.dp),
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = onAction, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(action) }
        if (secondary != null && onSecondary != null) {
            TextButton(onClick = onSecondary, modifier = Modifier.fillMaxWidth()) {
                Text(secondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
