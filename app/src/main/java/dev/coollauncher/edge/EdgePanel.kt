package dev.coollauncher.edge

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.Accent
import dev.coollauncher.system.neonModeFor
import dev.coollauncher.system.phoneStateNow
import dev.coollauncher.ui.neon.NeonTheme
import java.time.LocalTime

internal val SLOT = 46.dp // matches the 46dp finger step, so the chosen app stays under your finger

/** Everything the edge bar draws over other apps: the app switcher and the back control. */
@Composable
fun EdgePanel(ui: EdgeUiState) {
    val context = LocalContext.current
    val sp = remember { context.getSharedPreferences("launcher", 0) }
    // Re-read when a gesture starts (the switcher opening or a back swipe), so settings changes apply.
    val gesture = ui.active || ui.backProgress > 0f
    val accent = remember(gesture) { Accent.entries.getOrElse(sp.getInt("accent", Accent.Auto.ordinal)) { Accent.Auto } }
    val mode = remember(gesture) { neonModeFor(phoneStateNow(context), LocalTime.now().hour) }
    NeonTheme(accent, mode) {
        Box(Modifier.fillMaxSize()) {
            val appear by animateFloatAsState(if (ui.active) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 620f), label = "rail")
            if (appear > 0.01f && ui.items.isNotEmpty()) NeonRail(ui, appear)
            if (ui.backProgress > 0.01f) NeonBack(ui.backProgress, ui.backAnchorY, ui.backFromLeft)
        }
    }
}
