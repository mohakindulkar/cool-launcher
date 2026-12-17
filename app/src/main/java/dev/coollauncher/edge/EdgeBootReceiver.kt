package dev.coollauncher.edge

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Brings the edge bar back after a reboot or an app update, if it's enabled and allowed. */
class EdgeBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> {
                val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
                if (prefs.getBoolean("edge_bar_enabled", true) && Settings.canDrawOverlays(context)) {
                    EdgeBarService.start(context)
                }
            }
        }
    }
}
