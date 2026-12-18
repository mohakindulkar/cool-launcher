package dev.coollauncher.edge

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A tiny log of what the edge bar just did (service start/stop, strips shown/hidden, back
 * swipes and key presses), shown in Settings so a problem on the phone can be described exactly.
 */
object EdgeLog {
    private const val KEY = "edge_log"
    private const val MAX = 8

    fun add(context: Context, line: String) {
        val sp = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val lines = (listOf("$time  $line") + read(context)).take(MAX)
        sp.edit().putString(KEY, lines.joinToString("\n")).apply()
    }

    fun read(context: Context): List<String> =
        context.getSharedPreferences("launcher", Context.MODE_PRIVATE).getString(KEY, "")!!
            .lines().filter { it.isNotBlank() }
}
