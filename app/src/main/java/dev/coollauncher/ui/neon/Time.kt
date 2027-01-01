package dev.coollauncher.ui.neon

import android.app.AlarmManager
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.coollauncher.system.WhileVisible
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/** Ticks every [every] seconds, aligned to the wall clock so minutes flip on time. */
@Composable
fun rememberNow(every: Int = 1): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    WhileVisible(every) {
        while (true) {
            now = LocalDateTime.now()
            delay(every * 1000L - System.currentTimeMillis() % (every * 1000L))
        }
    }
    return now
}

/** The hour alone, so whoever reads it isn't redrawn every second. */
@Composable
fun rememberHour(): Int {
    var hour by remember { mutableIntStateOf(LocalDateTime.now().hour) }
    WhileVisible(Unit) {
        while (true) {
            val now = LocalDateTime.now()
            hour = now.hour
            delay((60 - now.second) * 1000L)
        }
    }
    return hour
}

/** The next alarm within a day, in the phone's own time format, or null. */
internal fun nextAlarmText(context: Context): String? {
    val info = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock ?: return null
    val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(info.triggerTime), ZoneId.systemDefault())
    if (at.isAfter(LocalDateTime.now().plusHours(24))) return null
    val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (DateFormat.is24HourFormat(context)) "Hm" else "hm")
    return at.format(DateTimeFormatter.ofPattern(pattern))
}

internal fun dateText(now: LocalDateTime): String = now.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))

internal fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
