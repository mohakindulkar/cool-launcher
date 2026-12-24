package dev.coollauncher.media

import android.app.Notification
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.UserHandle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** An app, in one profile. */
data class AppId(val pkg: String, val user: UserHandle)

/**
 * Which apps have a notification waiting: only which, never what it says. It looks when you come
 * home and while home is on screen. Behind a game or any other app it does nothing.
 */
object Waiting {
    private val _apps = MutableStateFlow<Set<AppId>>(emptySet())
    val apps: StateFlow<Set<AppId>> = _apps

    @Volatile internal var service: MediaListenerService? = null
    /** True while the launcher is in front and dots are switched on. */
    @Volatile private var watching = false

    fun watch(on: Boolean) {
        watching = on
        if (on) service?.look()
    }

    fun clear() { _apps.value = emptySet() }
    internal fun changed() { if (watching) service?.look() }
    internal fun set(apps: Set<AppId>) { _apps.value = apps }

    /** Ongoing ones (music, downloads, the edge bar) and group headers aren't waiting for anybody. */
    fun counts(flags: Int, category: String?, clearable: Boolean, badge: Boolean): Boolean =
        clearable && badge && flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_GROUP_SUMMARY) == 0 &&
            category != Notification.CATEGORY_TRANSPORT
}

/** Lets the launcher see active media sessions, and which apps are [Waiting]. */
class MediaListenerService : NotificationListenerService() {
    private val worker = HandlerThread("waiting", Process.THREAD_PRIORITY_BACKGROUND)
    private var hand: Handler? = null
    private val read = Runnable {
        val found = runCatching {
            val order = currentRanking
            val rank = Ranking()
            activeNotifications.orEmpty().filter { n ->
                // canShowBadge is your own per-app "notification dot" switch in Android's settings.
                Waiting.counts(n.notification.flags, n.notification.category, n.isClearable, !order.getRanking(n.key, rank) || rank.canShowBadge())
            }.mapTo(HashSet()) { AppId(it.packageName, it.user) }
        }.getOrNull() ?: return@Runnable
        Waiting.set(found)
    }

    /** A burst of messages is one look. */
    fun look() { hand?.run { removeCallbacks(read); postDelayed(read, 250) } }

    override fun onListenerConnected() {
        if (hand == null) { worker.start(); hand = Handler(worker.looper) }
        Waiting.service = this
        Waiting.changed()
    }

    override fun onListenerDisconnected() { if (Waiting.service === this) Waiting.service = null }
    override fun onDestroy() { onListenerDisconnected(); hand = null; worker.quitSafely(); super.onDestroy() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = Waiting.changed()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Waiting.changed()
}
