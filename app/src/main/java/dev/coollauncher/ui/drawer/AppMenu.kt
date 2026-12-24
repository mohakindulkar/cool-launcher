package dev.coollauncher.ui.drawer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.AppShortcut
import dev.coollauncher.ui.components.LocalShortcuts
import dev.coollauncher.ui.components.ShortcutSource
import dev.coollauncher.ui.neon.LocalNeon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** A held app's menu: null while closed, else the app's own shortcuts. They load first, so the menu opens at its full size. */
class AppMenuState internal constructor(private val app: AppInfo, private val scope: CoroutineScope, val source: ShortcutSource) {
    var shortcuts by mutableStateOf<List<AppShortcut>?>(null)
        private set

    fun open() { scope.launch { shortcuts = withTimeoutOrNull(250) { source.load(app) }.orEmpty() } }
    fun close() { shortcuts = null }
}

@Composable
fun rememberAppMenu(app: AppInfo): AppMenuState {
    val scope = rememberCoroutineScope()
    val source = LocalShortcuts.current
    return remember(app, source) { AppMenuState(app, scope, source) }
}

@Composable
fun ShortcutItems(state: AppMenuState) {
    val c = LocalNeon.current
    // Kept while the menu fades out, so it doesn't collapse on its way.
    var shown by remember { mutableStateOf(emptyList<AppShortcut>()) }
    state.shortcuts?.let { shown = it }
    shown.forEach { s ->
        DropdownMenuItem(
            leadingIcon = { if (s.icon != null) Image(s.icon, contentDescription = null, modifier = Modifier.size(24.dp)) else Spacer(Modifier.size(24.dp)) },
            text = { Text(s.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            onClick = { state.close(); state.source.open(s) },
        )
    }
    if (shown.isNotEmpty()) Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(1.dp).background(c.accent.copy(alpha = 0.5f)))
}

@Composable
fun AppMenu(
    state: AppMenuState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: (() -> Unit)?,
    onHide: (() -> Unit)? = null,
    onMoveToGroup: (() -> Unit)? = null,
) {
    DropdownMenu(expanded = state.shortcuts != null, onDismissRequest = state::close, shape = MaterialTheme.shapes.large) {
        ShortcutItems(state)
        DropdownMenuItem(
            text = { Text(if (isFavorite) "Remove from home" else "Add to home") },
            onClick = { state.close(); onToggleFavorite() },
        )
        if (onMoveToGroup != null) DropdownMenuItem(text = { Text("Move to group") }, onClick = { state.close(); onMoveToGroup() })
        if (onHide != null) DropdownMenuItem(text = { Text("Hide app") }, onClick = { state.close(); onHide() })
        DropdownMenuItem(text = { Text("App info") }, onClick = { state.close(); onAppInfo() })
        if (onUninstall != null) DropdownMenuItem(text = { Text("Uninstall") }, onClick = { state.close(); onUninstall() })
    }
}
