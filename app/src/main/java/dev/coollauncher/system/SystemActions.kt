package dev.coollauncher.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import dev.coollauncher.media.MediaListenerService

object SystemActions {

    /**
     * Restarts the launcher from scratch: stops the edge bar, asks Android to open the home
     * screen again in a new task, then ends this process. Android brings the home app straight
     * back, and the edge bar starts again when the home screen shows.
     */
    fun restartLauncher(context: Context) {
        dev.coollauncher.edge.EdgeBarService.stop(context)
        val home = Intent(context, dev.coollauncher.MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val pending = android.app.PendingIntent.getActivity(
            context, 7, home,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_CANCEL_CURRENT,
        )
        runCatching {
            context.getSystemService(android.app.AlarmManager::class.java)
                .set(android.app.AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + 400, pending)
        }
        runCatching { context.startActivity(home) }
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            android.os.Process.killProcess(android.os.Process.myPid())
        }, 250)
    }

    /** Pulls down the notification shade. Hidden API, so it can fail on some builds. */
    @SuppressLint("WrongConstant")
    fun expandNotifications(context: Context) {
        runCatching {
            val sbm = context.getSystemService("statusbar")
            sbm.javaClass.getMethod("expandNotificationsPanel").invoke(sbm)
        }
    }

    fun hasMediaAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun hasMic(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun isDefaultHome(context: Context): Boolean =
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)

    fun homeRoleIntent(context: Context): Intent =
        context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)

    fun openMediaAccessSettings(context: Context) {
        val component = ComponentName(context, MediaListenerService::class.java)
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        if (!start(context, detail)) start(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** On Android 13+ sideloaded apps must first be allowed "restricted settings" from App info. */
    fun openOwnAppInfo(context: Context) {
        start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }

    fun openAlarms(context: Context) {
        start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))
    }

    fun openMusicApp(context: Context) {
        start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
    }

    fun pickWallpaper(context: Context) {
        start(context, Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Choose wallpaper"))
    }

    fun searchStore(context: Context, query: String) {
        if (!start(context, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=${Uri.encode(query)}")))) {
            start(context, Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", query))
        }
    }

    fun searchWeb(context: Context, query: String) {
        if (!start(context, Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, query)))
            start(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")))
    }

    fun copy(context: Context, text: String) {
        context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("Answer", text))
        // Android 13 and up show their own "copied" note.
        if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, "Copied $text", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
