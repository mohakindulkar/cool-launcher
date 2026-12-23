package dev.coollauncher.system

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.coollauncher.ui.neon.NeonMode
import kotlinx.coroutines.delay

/** Live telemetry for the Neon HUD: battery, its temperature and memory in use. */
data class PhoneState(
    val battery: Int = 100,
    val charging: Boolean = false,
    /** Battery temperature in °C; the closest thing to a CPU temperature apps can read. */
    val tempC: Float = 30f,
    val ramUsed: Long = 0L,
    val ramTotal: Long = 1L,
    /** While charging, Android's own estimate; 0 when it has none. */
    val minutesToFull: Int = 0,
) {
    val ramFraction get() = (ramUsed.toFloat() / ramTotal).coerceIn(0f, 1f)
    val hot get() = tempC >= HOT_C
    val critical get() = (battery < 15 && !charging) || hot

    companion object { const val HOT_C = 43f }
}

/** Which palette the Auto accent uses right now. */
fun neonModeFor(state: PhoneState, hour: Int): NeonMode = when {
    state.critical -> NeonMode.Critical
    hour >= 23 || hour < 6 -> NeonMode.Netrunner
    else -> NeonMode.Nominal
}

fun readBattery(intent: Intent?, base: PhoneState): PhoneState {
    if (intent == null) return base
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
    return base.copy(
        battery = if (level >= 0) level * 100 / scale else base.battery,
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
        tempC = if (temp > 0) temp / 10f else base.tempC,
    )
}

/** Adds the time left to full, which isn't part of the battery broadcast. */
private fun withChargeTime(context: Context, s: PhoneState): PhoneState {
    val ms = if (!s.charging) 0L else runCatching {
        context.getSystemService(BatteryManager::class.java)?.computeChargeTimeRemaining() ?: 0L
    }.getOrDefault(0L)
    return s.copy(minutesToFull = (ms / 60_000L).toInt().coerceAtLeast(0))
}

fun readRam(context: Context, base: PhoneState): PhoneState {
    val am = context.getSystemService(ActivityManager::class.java) ?: return base
    val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    return base.copy(ramUsed = info.totalMem - info.availMem, ramTotal = info.totalMem.coerceAtLeast(1L))
}

/** A one-off reading, for places that can't keep a receiver (the edge overlay). */
fun phoneStateNow(context: Context): PhoneState =
    readRam(context, readBattery(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)), PhoneState()))

@Composable
fun rememberPhoneState(): State<PhoneState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(phoneStateNow(context)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { state.value = withChargeTime(c, readBattery(i, state.value)) }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    LaunchedEffect(context) {
        while (true) {
            state.value = readRam(context, state.value)
            delay(4000)
        }
    }
    return state
}
