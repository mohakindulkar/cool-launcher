package dev.coollauncher.media

import android.service.notification.NotificationListenerService

/**
 * Exists only so Android lets the launcher see active media sessions.
 * Notifications themselves are never read.
 */
class MediaListenerService : NotificationListenerService()
