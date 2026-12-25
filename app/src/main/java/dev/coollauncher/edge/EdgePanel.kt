package dev.coollauncher.edge

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.coollauncher.data.Accent
import dev.coollauncher.system.neonModeFor
import dev.coollauncher.system.phoneStateNow
import dev.coollauncher.ui.neon.NeonTheme
import java.time.LocalTime

/** Everything the edge bar draws over other apps: the app switcher and the back control. */
@Composable
fun EdgePanel(ui: EdgeUiState) {
    val context = LocalContext.current
    val sp = remember { context.getSharedPreferences("launcher", 0) }
    // Re-read when a gesture starts (the switcher opening or a back swipe), so settings changes apply.
    val gesture = ui.active || ui.backHeld
    val accent = remember(gesture) { Accent.entries.getOrElse(sp.getInt("accent", Accent.Auto.ordinal)) { Accent.Auto } }
    val mode = remember(gesture) { neonModeFor(phoneStateNow(context), LocalTime.now().hour) }
    NeonTheme(accent, mode) {
        Box(Modifier.fillMaxSize()) {
            NeonRail(ui)
            NeonBack(ui)
        }
    }
}
