package dev.coollauncher.edge

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import dev.coollauncher.MainActivity
import dev.coollauncher.R

/** The edge bar's on/off switch, shared by the Quick Settings tile and the home screen. */
object EdgeSwitch {
    const val ENABLED = "edge_bar_enabled"
    const val PAUSED = "edge_paused"

    private fun prefs(context: Context) = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun isOn(context: Context) = prefs(context).getBoolean(ENABLED, true)

    /**
     * Off takes every edge window away at once: Android won't let apps ask for the camera and
     * other permissions while something is drawn on top. The service itself stays, with nothing
     * on screen, so switching back on is instant. Returns false if Android refused to start it.
     */
    fun set(context: Context, on: Boolean): Boolean {
        prefs(context).edit().putBoolean(ENABLED, on).putBoolean(PAUSED, !on).apply()
        if (!on || EdgeBarService.connected) return true
        if (!Settings.canDrawOverlays(context)) return false
        return runCatching { ContextCompat.startForegroundService(context, Intent(context, EdgeBarService::class.java)) }.isSuccess
    }
}

/** One tap in Quick Settings: edge bar off, one more: back on. */
class EdgeTileService : TileService() {
    override fun onStartListening() = show()

    override fun onClick() {
        if (!EdgeSwitch.set(this, !EdgeSwitch.isOn(this))) {
            // It needs a permission first, or a visible app to start from: the launcher has both answers.
            val home = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, home, PendingIntent.FLAG_IMMUTABLE))
            else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(home)
        }
        show()
    }

    private fun show() {
        val on = EdgeSwitch.isOn(this)
        qsTile?.apply {
            state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = getString(R.string.edge_bar_name)
            subtitle = if (on) "On" else "Off"
            updateTile()
        }
    }

    companion object {
        /** Asks Android to add the tile for you. Before Android 13 it can only be dragged in by hand. */
        fun offer(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 33) return false
            val bar = context.getSystemService(StatusBarManager::class.java) ?: return false
            return runCatching {
                bar.requestAddTileService(
                    ComponentName(context, EdgeTileService::class.java), context.getString(R.string.edge_bar_name),
                    Icon.createWithResource(context, R.drawable.ic_tile_edge), context.mainExecutor,
                ) { r ->
                    if (r == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) android.widget.Toast.makeText(context, "It's already in Quick Settings", android.widget.Toast.LENGTH_SHORT).show()
                }
            }.isSuccess
        }
    }
}
