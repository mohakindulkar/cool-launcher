package dev.coollauncher.system

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Do Not Disturb, from three taps on the landmark or from the late-night hologram. Your own Do Not Disturb rules apply, so alarms
 * and favourite callers get through as you've set them. The late-night one ends the first time
 * the phone is unlocked after six; nothing has to run overnight for that. The other stays on
 * until you tap the landmark again.
 */
object QuietNight {
    private const val UNTIL = "quiet_until"
    private fun prefs(c: Context) = c.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun isOn(context: Context): Boolean =
        when (context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter) {
            null, NotificationManager.INTERRUPTION_FILTER_ALL, NotificationManager.INTERRUPTION_FILTER_UNKNOWN -> false
            else -> true
        }

    /** On until switched off. False when Android has to be asked first; that settings page opens instead. */
    fun on(context: Context): Boolean {
        val nm = allowed(context) ?: return false
        prefs(context).edit().remove(UNTIL).apply()
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        return true
    }

    /**
     * Since Android 15 an app can only end the Do Not Disturb it started, so one you switched on
     * yourself may still be there afterwards: ask [isOn] again.
     */
    fun off(context: Context) {
        prefs(context).edit().remove(UNTIL).apply()
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.isNotificationPolicyAccessGranted) nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    private fun allowed(context: Context): NotificationManager? {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return null
        if (nm.isNotificationPolicyAccessGranted) return nm
        SystemActions.start(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        return null
    }

    /** False when Android hasn't been told to allow it yet; that settings page opens instead. */
    fun start(context: Context, now: LocalDateTime = LocalDateTime.now()): Boolean {
        val nm = allowed(context) ?: return false
        // Already quiet by your own hand: leave it, and don't end it in the morning.
        if (nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) return true
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        val six = now.toLocalDate().atTime(6, 0).let { if (it.isAfter(now)) it else it.plusDays(1) }
        prefs(context).edit().putLong(UNTIL, six.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()).apply()
        return true
    }

    fun endIfMorning(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val until = prefs(context).getLong(UNTIL, 0L)
        if (until == 0L || nowMs < until) return
        prefs(context).edit().remove(UNTIL).apply()
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.isNotificationPolicyAccessGranted && nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }
}
