package dev.coollauncher.media

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.coollauncher.system.SystemActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlaying(
    val title: String,
    val artist: String,
    val art: ImageBitmap?,
    val isPlaying: Boolean,
    val durationMs: Long,
    val positionMs: Long,
    /** elapsedRealtime of [positionMs], so the UI can extrapolate between updates. */
    val positionAt: Long,
    val speed: Float,
    val appLabel: String,
    val sessionKey: String,
) {
    fun positionNow(now: Long = SystemClock.elapsedRealtime()): Long {
        if (!isPlaying) return positionMs
        return (positionMs + ((now - positionAt) * speed).toLong()).coerceIn(0, durationMs.coerceAtLeast(0))
    }
}

class NowPlayingRepository(private val context: Context) {
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, MediaListenerService::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow<NowPlaying?>(null)
    val state: StateFlow<NowPlaying?> = _state.asStateFlow()

    private var controllers: List<MediaController> = emptyList()
    private var current: MediaController? = null
    private var started = false

    /** A few pixels of the picture [lastArt] was made from; the picture itself can be several MB. */
    private var lastArtPrint: List<Int>? = null
    private var lastArt: ImageBitmap? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onSessionDestroyed() = refresh()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bind(list.orEmpty())
    }

    /** Safe to call repeatedly, e.g. on every resume: picks up access granted while we were away. */
    fun start() {
        if (!SystemActions.hasMediaAccess(context)) {
            stop()
            return
        }
        if (started) return
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, handler)
            bind(sessionManager.getActiveSessions(listenerComponent))
            started = true
        } catch (_: SecurityException) {
            stop()
        }
    }

    fun stop() {
        if (started) runCatching { sessionManager.removeOnActiveSessionsChangedListener(sessionsListener) }
        controllers.forEach { runCatching { it.unregisterCallback(callback) } }
        controllers = emptyList()
        current = null
        started = false
        _state.value = null
    }

    fun playPause() {
        val c = current ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    fun seekTo(positionMs: Long) { current?.transportControls?.seekTo(positionMs.coerceAtLeast(0)) }

    fun next() { current?.transportControls?.skipToNext() }
    fun previous() { current?.transportControls?.skipToPrevious() }

    /** Opens the app that owns the session, at its player screen when it offers one. */
    fun openPlayer() {
        val c = current ?: return
        val pi: PendingIntent? = c.sessionActivity
        if (pi != null) {
            runCatching { pi.send() }.onSuccess { return }
        }
        context.packageManager.getLaunchIntentForPackage(c.packageName)?.let { SystemActions.start(context, it) }
    }

    private fun bind(list: List<MediaController>) {
        controllers.forEach { runCatching { it.unregisterCallback(callback) } }
        controllers = list
        list.forEach { it.registerCallback(callback, handler) }
        refresh()
    }

    private fun refresh() {
        val live = controllers.filter { it.playbackState?.state != PlaybackState.STATE_NONE || it.metadata != null }
        val pick = live.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: live.firstOrNull { it.packageName == current?.packageName }
            ?: live.firstOrNull()
        current = pick
        _state.value = pick?.let(::snapshot)
    }

    private fun snapshot(c: MediaController): NowPlaying? {
        val md = c.metadata ?: return null
        val pb = c.playbackState
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: return null
        val appLabel = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(c.packageName, 0)).toString()
        }.getOrDefault("")
        val artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: appLabel
        return NowPlaying(
            title = title,
            artist = artist,
            art = artOf(md),
            isPlaying = pb?.state == PlaybackState.STATE_PLAYING,
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMs = pb?.position ?: 0L,
            positionAt = pb?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            speed = pb?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            appLabel = appLabel,
            sessionKey = c.packageName + "|" + title,
        )
    }

    private fun artOf(md: MediaMetadata): ImageBitmap? {
        val src = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: return null
        // Players hand over a new copy of the same cover on every play and pause.
        val print = runCatching { List(16) { src.getPixel(src.width * (it % 4 * 2 + 1) / 8, src.height * (it / 4 * 2 + 1) / 8) } + src.width }.getOrNull()
        if (print != null && print == lastArtPrint) return lastArt
        val scaled = if (src.width > ART_PX || src.height > ART_PX) {
            Bitmap.createScaledBitmap(src, ART_PX, ART_PX * src.height / src.width.coerceAtLeast(1), true)
        } else src
        lastArtPrint = print
        lastArt = scaled.asImageBitmap()
        return lastArt
    }

    companion object { private const val ART_PX = 200 }
}
