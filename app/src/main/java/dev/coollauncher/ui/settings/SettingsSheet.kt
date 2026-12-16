package dev.coollauncher.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.ClockStyle
import dev.coollauncher.data.Palette

data class SettingsState(
    val clockStyle: ClockStyle,
    val palette: Palette,
    val themedIcons: Boolean,
    val hideNavBar: Boolean,
    val mediaAccess: Boolean,
    val mic: Boolean,
    val isDefaultHome: Boolean,
)

class SettingsActions(
    val onClockStyle: (ClockStyle) -> Unit,
    val onPalette: (Palette) -> Unit,
    val onThemedIcons: (Boolean) -> Unit,
    val onHideNavBar: (Boolean) -> Unit,
    val onGrantMedia: () -> Unit,
    val onRequestMic: () -> Unit,
    val onSetDefaultHome: () -> Unit,
    val onWallpaper: () -> Unit,
)

@Composable
fun SettingsSheet(state: SettingsState, actions: SettingsActions, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            Text(
                "Home screen",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )

            if (!state.isDefaultHome) {
                ListItem(
                    headlineContent = { Text("Cool Launcher isn't your home app yet") },
                    supportingContent = { Text("The home button still opens your old launcher.") },
                    trailingContent = { Button(onClick = actions.onSetDefaultHome) { Text("Make default") } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }

            Label("Clock")
            Choice(ClockStyle.entries, state.clockStyle, { it.label }, actions.onClockStyle)
            Text(
                "You can also swipe the clock sideways.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
            )

            Label("Colors")
            Choice(Palette.entries, state.palette, { it.label }, actions.onPalette)

            Spacer(Modifier.height(8.dp))
            Toggle("Themed icons", "Tint icons to match your colors, where the app supports it.", state.themedIcons, actions.onThemedIcons)
            Toggle(
                "Hide navigation bar",
                "Hides the bar on the home screen. Swipe in from the bottom edge to show it briefly.",
                state.hideNavBar,
                actions.onHideNavBar,
            )

            Label("Music card")
            Permission(
                title = "Show what's playing",
                body = if (state.mediaAccess) "Allowed" else "Needs notification access. Notifications aren't read.",
                granted = state.mediaAccess,
                action = "Allow",
                onAction = actions.onGrantMedia,
            )
            Permission(
                title = "Bars react to sound",
                body = if (state.mic) "Allowed" else "Needs the microphone permission to read the phone's audio output. Nothing is recorded. Without it the bars move on their own.",
                granted = state.mic,
                action = "Allow",
                onAction = actions.onRequestMic,
            )

            Label("Wallpaper")
            ListItem(
                headlineContent = { Text("Change wallpaper") },
                supportingContent = { Text("Wallpaper colors restyle the launcher automatically.") },
                trailingContent = { FilledTonalButton(onClick = actions.onWallpaper) { Text("Choose") } },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun <T> Choice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
            ) { Text(label(option)) }
        }
    }
}

@Composable
private fun Toggle(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun Permission(title: String, body: String, granted: Boolean, action: String, onAction: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        trailingContent = { if (!granted) FilledTonalButton(onClick = onAction) { Text(action) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
