package dev.coollauncher.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.ClockStyle
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.data.EdgeHandle
import dev.coollauncher.data.Palette
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.update.UpdateState

data class SettingsState(
    val clockStyle: ClockStyle,
    val palette: Palette,
    val themedIcons: Boolean,
    val hideNavBar: Boolean,
    val mediaAccess: Boolean,
    val mic: Boolean,
    val isDefaultHome: Boolean,
    val drawerMode: DrawerMode,
    val hiddenCount: Int,
    val swipeLeftApp: AppInfo?,
    val edgeEnabled: Boolean,
    val edgeService: Boolean,
    val edgeHandle: EdgeHandle,
    val shizuku: ShizukuState,
    val version: String,
    val update: UpdateState,
    val look: dev.coollauncher.data.Look = dev.coollauncher.data.Look.Expressive,
    val accent: dev.coollauncher.data.Accent = dev.coollauncher.data.Accent.Acid,
    val neonClock: dev.coollauncher.data.NeonClock = dev.coollauncher.data.NeonClock.Hud,
    val monoIcons: Boolean = false,
    val missingPermissions: Int = 0,
    val edgeBackLeft: Boolean = true,
    val quickhacks: Boolean = false,
    val glyphIcons: Boolean = true,
    val weatherPlace: String = "",
    val purgeKeepCount: Int = 0,
    val purgeForceCount: Int = 0,
    val edgeLog: List<String> = emptyList(),
    val swipeLeftBottomApp: AppInfo? = null,
    val swipeRightBottomApp: AppInfo? = null,
    val unlockFx: dev.coollauncher.data.UnlockFx = dev.coollauncher.data.UnlockFx.Full,
    val gameMode: Boolean = true,
    val doubleTapSleep: Boolean = true,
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
    val onDrawerMode: (DrawerMode) -> Unit,
    val onShowHidden: () -> Unit,
    val onPickSwipeLeft: () -> Unit,
    val onEdgeEnabled: (Boolean) -> Unit,
    val onEdgeHandle: (EdgeHandle) -> Unit,
    val onEnableEdge: () -> Unit,
    val onShizuku: () -> Unit,
    val onCheckUpdates: () -> Unit,
    val onInstallUpdate: () -> Unit,
    val onInstallPermission: () -> Unit,
    val onLook: (dev.coollauncher.data.Look) -> Unit = {},
    val onAccent: (dev.coollauncher.data.Accent) -> Unit = {},
    val onNeonClock: (dev.coollauncher.data.NeonClock) -> Unit = {},
    val onMonoIcons: (Boolean) -> Unit = {},
    val onPermissions: () -> Unit = {},
    val onEdgeBackLeft: (Boolean) -> Unit = {},
    val onQuickhacks: (Boolean) -> Unit = {},
    val onGlyphIcons: (Boolean) -> Unit = {},
    val onPickPlace: () -> Unit = {},
    val onPurgeRules: () -> Unit = {},
    val onTestBack: () -> Unit = {},
    val onRestart: () -> Unit = {},
    val onPickSwipeBottom: (String) -> Unit = {},
    val onResetSwipeBottom: (String) -> Unit = {},
    val onUnlockFx: (dev.coollauncher.data.UnlockFx) -> Unit = {},
    val onPreviewUnlockFx: () -> Unit = {},
    val onGameMode: (Boolean) -> Unit = {},
    val onDoubleTapSleep: (Boolean) -> Unit = {},
)

@Composable
fun SettingsSheet(state: SettingsState, actions: SettingsActions, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        // Neon names its sections after the street; each still says plainly what it does.
        val neon = state.look == dev.coollauncher.data.Look.Neon
        fun nm(street: String, plain: String) = if (neon) street else plain
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            Text(
                nm("Ripperdoc", "Home screen"),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )

            if (!state.isDefaultHome) {
                Item(
                    "Cool Launcher isn't your home app yet",
                    "The home button still opens your old launcher.",
                ) { Button(onClick = actions.onSetDefaultHome) { Text("Make default") } }
            }

            Item(
                nm("Cyberware permissions", "Permissions"),
                if (state.missingPermissions == 0) "Everything the launcher can use is allowed."
                else "${state.missingPermissions} not allowed yet. The edge bar and music panel need some of them.",
            ) { FilledTonalButton(onClick = actions.onPermissions) { Text("Review") } }

            Label("Look")
            Choice(dev.coollauncher.data.Look.entries, state.look, { if (it == dev.coollauncher.data.Look.Neon) "Night City" else it.label }, actions.onLook)
            Hint(
                if (state.look == dev.coollauncher.data.Look.Neon) "Night City: a HUD with battery health, RAM, weather, cut-corner panels and glitchy motion."
                else "Expressive: Material 3 shapes and colours from your wallpaper."
            )

            Label("Clock")
            if (state.look == dev.coollauncher.data.Look.Neon) {
                Choice(dev.coollauncher.data.NeonClock.entries, state.neonClock, { it.label }, actions.onNeonClock)
            } else {
                Choice(ClockStyle.entries, state.clockStyle, { it.label }, actions.onClockStyle)
            }
            Hint("Double-tap the clock to switch faces.")

            Label("Colors")
            if (state.look == dev.coollauncher.data.Look.Neon) {
                val accents = listOf(dev.coollauncher.data.Accent.Auto) + dev.coollauncher.data.Accent.entries.filter { it != dev.coollauncher.data.Accent.Auto }
                Choice(accents, state.accent, { it.label }, actions.onAccent)
                if (state.accent == dev.coollauncher.data.Accent.Auto) {
                    Hint("Auto: yellow and cyan normally; crimson with warning stripes when the battery is under 15% or the phone runs hot; dim emerald from 11 pm to 6 am.")
                }
            } else {
                Choice(Palette.entries, state.palette, { it.label }, actions.onPalette)
            }
            if (neon) {
                Toggle("Glyph icons", "Every app as a single-colour glyph in a hex badge.", state.glyphIcons, actions.onGlyphIcons)
                Toggle("Quickhacks bar", "Your home apps in a row above the music panel.", state.quickhacks, actions.onQuickhacks)
                Item(
                    "Weather district",
                    state.weatherPlace.ifBlank { "Not set. Search for your area; no location permission or GPS is used." },
                ) { FilledTonalButton(onClick = actions.onPickPlace) { Text(if (state.weatherPlace.isBlank()) "Set" else "Change") } }
                Item(
                    "RAM purge rules",
                    "Tap the RAM bar to stop background apps. Never clear: ${state.purgeKeepCount}. Always clear: ${state.purgeForceCount}. Cool Launcher is never cleared.",
                ) { FilledTonalButton(onClick = actions.onPurgeRules) { Text("Edit") } }
            } else {
                Toggle("Monochrome app icons", "Show every app icon in greyscale, in the drawer and on home.", state.monoIcons, actions.onMonoIcons)
            }
            if (state.look == dev.coollauncher.data.Look.Expressive) Toggle("Themed icons on home", "Tint home screen icons to match your colors, where the app supports it.", state.themedIcons, actions.onThemedIcons)
            Toggle(
                "Hide navigation bar",
                "Hides the bar on the home screen and in the app drawer. Swipe in from the bottom edge to show it briefly. The keyboard and other apps can still bring it back; Android doesn't let a launcher hide it there.",
                state.hideNavBar,
                actions.onHideNavBar,
            )

            Label(nm("Inventory (app drawer)", "App drawer"))
            Choice(DrawerMode.entries, state.drawerMode, { it.label }, actions.onDrawerMode)
            Hint("Groups sort your apps into cards by what they're for. Tap a card's name or its small icons to open it. Long-press an app to move it to another group.")
            Item(
                nm("Vault (hidden apps)", "Hidden apps"),
                if (state.hiddenCount == 0) "None. Long-press empty space in the drawer to see them later."
                else "${state.hiddenCount} hidden. Long-press empty space in the drawer to open them.",
            ) { FilledTonalButton(onClick = actions.onShowHidden) { Text("Show") } }

            Label("Swipes on the home screen")
            Item("Swipe up", "All apps") {}
            Item("Swipe down", "Notifications") {}
            Hint("Sideways swipes on the upper half of the screen and the lower half can open different apps.")
            Item("Swipe right, upper half", "Google feed") {}
            Item(
                "Swipe left, upper half",
                state.swipeLeftApp?.label ?: "Stage Z-Tune isn't installed. Choose an app.",
                leading = state.swipeLeftApp?.let { app -> { Image(app.native, contentDescription = null, modifier = Modifier.size(36.dp)) } },
            ) { FilledTonalButton(onClick = actions.onPickSwipeLeft) { Text("Change") } }
            for ((which, app) in listOf("right" to state.swipeRightBottomApp, "left" to state.swipeLeftBottomApp)) {
                val same = if (which == "right") "Google feed" else state.swipeLeftApp?.label ?: "the upper-half app"
                Item(
                    "Swipe $which, lower half",
                    app?.label ?: "Same as the upper half ($same). Choose an app to make it different.",
                    leading = app?.let { a -> { Image(a.native, contentDescription = null, modifier = Modifier.size(36.dp)) } },
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (app != null) TextButton(onClick = { actions.onResetSwipeBottom(which) }) { Text("Reset") }
                        FilledTonalButton(onClick = { actions.onPickSwipeBottom(which) }) { Text(if (app == null) "Choose" else "Change") }
                    }
                }
            }

            Label(nm("Sandevistan (edge bar)", "Edge bar"))
            Hint("A thin strip on the right edge, in every app. Slide up on it to go back through recent apps, down for home, inward for back. Hold for recents.")
            Toggle("Edge bar", "Show the strip on the right edge. It turns itself off in landscape, so games get the whole screen.", state.edgeEnabled, actions.onEdgeEnabled)
            Toggle(
                "Left edge strip",
                "A second strip on the left edge that works the same way: slide to switch apps, swipe in for back, hold for recents.",
                state.edgeBackLeft,
                actions.onEdgeBackLeft,
            )
            Item(
                "Display over other apps",
                if (state.edgeService) "On. Draws over other apps and uses Shizuku for back, home and recents — no accessibility service, so payment apps won't block you."
                else "Allow \"display over other apps\" so the strip can show. Back, home and recents then need Shizuku.",
            ) { if (!state.edgeService) FilledTonalButton(onClick = actions.onEnableEdge) { Text("Turn on") } }
            Item(
                "Shizuku",
                when (state.shizuku) {
                    ShizukuState.Ready -> "Connected. Switching restores apps exactly where you left them."
                    ShizukuState.NeedsPermission -> "Running. Allow Cool Launcher to use it."
                    ShizukuState.NotRunning -> "Installed but not running. Start it in the Shizuku app."
                    ShizukuState.NotInstalled -> "Optional. Without it, switching reopens apps by name and can't tell tasks apart."
                },
            ) {
                val label = when (state.shizuku) {
                    ShizukuState.Ready -> null
                    ShizukuState.NeedsPermission -> "Allow"
                    ShizukuState.NotRunning -> "Open"
                    ShizukuState.NotInstalled -> "Get it"
                }
                if (label != null) FilledTonalButton(onClick = actions.onShizuku) { Text(label) }
            }
            Item(
                "Test Back",
                "Presses Back through Shizuku 3 seconds after you tap. If this sheet closes by itself, " +
                    "pressing Back works and any problem is the swipe; if it stays open, the key press is failing.",
            ) { FilledTonalButton(onClick = actions.onTestBack) { Text("Test") } }
            if (state.edgeLog.isNotEmpty()) {
                Hint("Edge bar log (newest first):\n" + state.edgeLog.joinToString("\n"))
            }
            Text("Handle", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 8.dp))
            Choice(EdgeHandle.entries, state.edgeHandle, { it.label }, actions.onEdgeHandle)

            Label(nm("Neural boot (unlock animation)", "Unlock animation"))
            Hint(
                "Plays once each time you unlock, over whatever is on screen: either Braindance boot " +
                    "(the picture splits into red, green and blue, scanlines roll, BD SYNC climbs to 100% and it snaps into focus) " +
                    "or Cyberpsychosis spike (a red heart trace runs across the screen while neural load drops from 117% to 34%). " +
                    "It never blocks touches. Needs \"display over other apps\". It can't show on the lock screen itself.",
            )
            Choice(dev.coollauncher.data.UnlockFx.entries, state.unlockFx, { it.label }, actions.onUnlockFx)
            Item("Preview", "Closes settings and plays one at random.") {
                FilledTonalButton(onClick = actions.onPreviewUnlockFx) { Text("Play") }
            }
            Toggle(
                "Double tap to sleep",
                "Double tap empty space on the home screen: the screen collapses into a line and a dot (\"jacking out\"), " +
                    "then turns off. Uses the same Off / Subtle / Full setting. Needs Shizuku. " +
                    "The power button can't play it: Android turns the screen off before any app hears about it.",
                state.doubleTapSleep,
                actions.onDoubleTapSleep,
            )

            Label(nm("Combat mode (games)", "Game mode"))
            Toggle(
                "Game mode",
                "When a game opens in landscape (CODM included), the launcher removes its edge strips and overlays, " +
                    "frees its icons and closes its home screen in the background, so the game gets the phone to itself. " +
                    "Everything comes back when you return to portrait. Needs the edge bar service running.",
                state.gameMode,
                actions.onGameMode,
            )

            Label(nm("Radioport (music)", "Music card"))
            Item(
                "Show what's playing",
                if (state.mediaAccess) "Allowed" else "Needs notification access. Notifications aren't read.",
            ) { if (!state.mediaAccess) FilledTonalButton(onClick = actions.onGrantMedia) { Text("Allow") } }
            Item(
                "Bars react to sound",
                if (state.mic) "Allowed" else "Needs the microphone permission to read the phone's audio output. Nothing is recorded. Without it the bars move on their own.",
            ) { if (!state.mic) FilledTonalButton(onClick = actions.onRequestMic) { Text("Allow") } }

            Label("Wallpaper")
            Item("Change wallpaper", "Wallpaper colors restyle the launcher automatically.") {
                FilledTonalButton(onClick = actions.onWallpaper) { Text("Choose") }
            }

            Label(nm("Patches (updates)", "Updates"))
            UpdateSection(state.version, state.update, actions)
            Item(
                nm("Reboot cyberdeck", "Restart Cool Launcher"),
                "Closes the launcher and the edge bar and starts them fresh. Try this first if something stops working.",
            ) { FilledTonalButton(onClick = actions.onRestart) { Text("Restart") } }
        }
    }
}

@Composable
private fun UpdateSection(version: String, update: UpdateState, actions: SettingsActions) {
    AnimatedContent(
        targetState = update,
        contentKey = { it::class },
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "update",
    ) { u ->
        when (u) {
            UpdateState.Idle -> Item("Version $version", "Updates come straight from this project's GitHub repo.") {
                FilledTonalButton(onClick = actions.onCheckUpdates) { Text("Check for updates") }
            }
            UpdateState.Checking -> Item("Version $version", "Checking GitHub…") { LoadingIndicator(Modifier.size(40.dp)) }
            UpdateState.UpToDate -> Item("Version $version", "You're on the latest published release.") {
                TextButton(onClick = actions.onCheckUpdates) { Text("Check again") }
            }
            is UpdateState.Available -> Column(Modifier.padding(horizontal = 24.dp)) {
                Text("Version ${u.release.version} is available", style = MaterialTheme.typography.titleMedium)
                if (u.release.notes.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        u.release.notes.take(600),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = actions.onInstallUpdate, modifier = Modifier.fillMaxWidth()) {
                    Text("Download and install ${sizeText(u.release.sizeBytes)}")
                }
            }
            is UpdateState.Downloading -> Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text("Downloading ${u.release.version}… ${(u.progress * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                LinearWavyProgressIndicator(progress = { u.progress }, modifier = Modifier.fillMaxWidth())
            }
            UpdateState.Installing -> Item("Installing", "Confirm the update when Android asks. The launcher restarts on the new version.") {
                LoadingIndicator(Modifier.size(40.dp))
            }
            is UpdateState.NeedsPermission -> Column(Modifier.padding(horizontal = 24.dp)) {
                Text("Allow Cool Launcher to install updates", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Turn on Allow from this source, come back, then tap Download again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = actions.onInstallPermission) { Text("Open setting") }
                    FilledTonalButton(onClick = actions.onInstallUpdate) { Text("Download") }
                }
            }
            is UpdateState.Failed -> Item("Update didn't finish", u.message) {
                FilledTonalButton(onClick = if (u.release != null) actions.onInstallUpdate else actions.onCheckUpdates) { Text("Try again") }
            }
        }
    }
}

private fun sizeText(bytes: Long): String = if (bytes <= 0) "" else "(%.1f MB)".format(bytes / 1_048_576f)

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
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
                icon = {},
            ) { Text(label(option), maxLines = 1) }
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
private fun Item(
    title: String,
    body: String,
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    ListItem(
        leadingContent = leading,
        headlineContent = { Text(title) },
        supportingContent = { Text(body) },
        trailingContent = { Row(verticalAlignment = Alignment.CenterVertically) { trailing(); Spacer(Modifier.width(0.dp)) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}
