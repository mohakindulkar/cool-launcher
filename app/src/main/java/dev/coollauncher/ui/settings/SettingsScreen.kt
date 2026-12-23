package dev.coollauncher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.data.Accent
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.data.Backdrop
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.data.EdgeHandle
import dev.coollauncher.data.NeonClock
import dev.coollauncher.data.UnlockFx
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.Strain
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.neon.ChromaText
import dev.coollauncher.ui.neon.HexSpinner
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonButton
import dev.coollauncher.ui.neon.NeonType
import dev.coollauncher.ui.neon.chamfer
import dev.coollauncher.update.UpdateState

data class SettingsState(
    val hideNavBar: Boolean,
    val mediaAccess: Boolean,
    val mic: Boolean,
    val isDefaultHome: Boolean,
    val drawerMode: DrawerMode,
    val hiddenCount: Int,
    val swipeApps: Map<SwipeSlot, AppInfo>,
    val edgeEnabled: Boolean,
    val edgeService: Boolean,
    val edgeHandle: EdgeHandle,
    val shizuku: ShizukuState,
    val version: String,
    val update: UpdateState,
    val accent: Accent = Accent.Auto,
    val neonClock: NeonClock = NeonClock.Hud,
    val backdrop: Backdrop = Backdrop.City,
    val cityMotion: Boolean = true,
    val ads: Boolean = true,
    val realWeather: Boolean = false,
    val phone: PhoneState = PhoneState(),
    val monoIcons: Boolean = false,
    val missingPermissions: Int = 0,
    val edgeBackLeft: Boolean = true,
    val quickhacks: Boolean = false,
    val glyphIcons: Boolean = true,
    val weatherPlace: String = "",
    val purgeKeepCount: Int = 0,
    val purgeForceCount: Int = 0,
    val edgeLog: List<String> = emptyList(),
    val unlockFx: UnlockFx = UnlockFx.Full,
    val gameMode: Boolean = true,
    val foodApp: String = "",
    val vaultLock: Boolean = true,
    /** False on a phone with no screen lock. */
    val vaultLockable: Boolean = true,
    val dots: Boolean = true,
    val contacts: Boolean = false,
    val doubleTapSleep: Boolean = true,
)

class SettingsActions(
    val onHideNavBar: (Boolean) -> Unit,
    val onGrantMedia: () -> Unit,
    val onRequestMic: () -> Unit,
    val onSetDefaultHome: () -> Unit,
    val onWallpaper: () -> Unit,
    val onDrawerMode: (DrawerMode) -> Unit,
    val onShowHidden: () -> Unit,
    val onPickSwipe: (SwipeSlot) -> Unit,
    val onEdgeEnabled: (Boolean) -> Unit,
    val onEdgeHandle: (EdgeHandle) -> Unit,
    val onEnableEdge: () -> Unit,
    val onShizuku: () -> Unit,
    val onCheckUpdates: () -> Unit,
    val onInstallUpdate: () -> Unit,
    val onInstallPermission: () -> Unit,
    val onAccent: (Accent) -> Unit = {},
    val onNeonClock: (NeonClock) -> Unit = {},
    val onMonoIcons: (Boolean) -> Unit = {},
    val onBackdrop: (Backdrop) -> Unit = {},
    val onCityMotion: (Boolean) -> Unit = {},
    val onAds: (Boolean) -> Unit = {},
    val onRealWeather: (Boolean) -> Unit = {},
    val onPermissions: () -> Unit = {},
    val onEdgeBackLeft: (Boolean) -> Unit = {},
    val onQuickhacks: (Boolean) -> Unit = {},
    val onGlyphIcons: (Boolean) -> Unit = {},
    val onPickPlace: () -> Unit = {},
    val onPurgeRules: () -> Unit = {},
    val onTestBack: () -> Unit = {},
    val onRestart: () -> Unit = {},
    val onUnlockFx: (UnlockFx) -> Unit = {},
    val onPreviewUnlockFx: () -> Unit = {},
    val onGameMode: (Boolean) -> Unit = {},
    val onGameApps: () -> Unit = {},
    val onFoodApp: () -> Unit = {},
    val onVaultLock: (Boolean) -> Unit = {},
    val onDots: (Boolean) -> Unit = {},
    val onContacts: () -> Unit = {},
    val onAddTile: () -> Unit = {},
    val onDoubleTapSleep: (Boolean) -> Unit = {},
)

enum class SettingsTab(val label: String, val icon: ImageVector) {
    Look("Look", Icons.Rounded.LocationCity),
    Apps("Apps", Icons.Rounded.Apps),
    Edge("Edge bar", Icons.Rounded.SwapVert),
    Screen("Screen", Icons.Rounded.Bolt),
    System("System", Icons.Rounded.Memory),
}

/** Ripperdoc: every setting, on one full page with its tabs under your thumb. */
@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions, onDismiss: () -> Unit, startTab: SettingsTab = SettingsTab.Look) {
    val c = LocalNeon.current
    var tab by rememberSaveable { mutableStateOf(startTab) }
    BackHandler(onBack = onDismiss)
    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .pointerInput(Unit) { detectTapGestures {} } // nothing behind the page gets a touch
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ChromaText("Ripperdoc", style = NeonType.title.copy(fontSize = 28.sp, lineHeight = 34.sp), color = c.accent, modifier = Modifier.weight(1f).semantics { heading() })
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) { Icon(Icons.Rounded.Close, "Close settings", tint = c.text) }
        }
        AnimatedContent(tab, Modifier.weight(1f), transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(80)) }, label = "tab") { t ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
                if (!state.isDefaultHome) {
                    Spacer(Modifier.height(10.dp))
                    Item("Cool Launcher isn't your home app yet", "The home button still opens your old launcher.") { Act("Make default", filled = true, onClick = actions.onSetDefaultHome) }
                }
                when (t) {
                    SettingsTab.Look -> LookTab(state, actions)
                    SettingsTab.Apps -> AppsTab(state, actions)
                    SettingsTab.Edge -> EdgeTab(state, actions)
                    SettingsTab.Screen -> ScreenTab(state, actions)
                    SettingsTab.System -> SystemTab(state, actions)
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(c.panel).padding(horizontal = 6.dp)) {
            SettingsTab.entries.forEach { t ->
                val on = t == tab
                val needsYou = t == SettingsTab.System && (state.missingPermissions > 0 || state.update is UpdateState.Available)
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { tab = t }
                        .semantics { selected = on }
                        .padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth(0.7f).height(3.dp).background(if (on) c.accent else c.panel))
                    Spacer(Modifier.height(9.dp))
                    Box {
                        Icon(t.icon, null, tint = if (on) c.accent else c.dim, modifier = Modifier.size(24.dp))
                        if (needsYou) Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(chamfer(3.dp)).background(c.alert))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, style = NeonType.readout.copy(fontSize = 13.sp), color = if (on) c.text else c.dim, maxLines = 1)
                }
            }
        }
    }
}

/** What the motion switch does, or, when the phone is holding it back right now, why. */
private fun motionText(p: PhoneState): String = when {
    p.strain == Strain.Stopped || p.hot -> "Paused: the phone is overheating. It starts again once it cools down."
    p.critical -> "Paused: the battery is under 15%. It starts again when you charge."
    p.strain == Strain.Eased -> "Running at half speed to save power: battery saver is on, or the phone is still warm."
    else -> "Rain, traffic and storms move. They rest after three minutes without a touch, and pause under 15% battery or when the phone overheats."
}

@Composable
private fun LookTab(state: SettingsState, actions: SettingsActions) {
    Label("Backdrop")
    Choice(Backdrop.entries, state.backdrop, { it.label }, actions.onBackdrop)
    if (state.backdrop == Backdrop.City) {
        Hint("The view moves to another of its four districts every hour. Your phone runs it: battery lights the windows and the landmark's column, and memory in use is the traffic. Tap that landmark, the tallest building, three times for Do Not Disturb, and three times again to end it.")
        Toggle("Real weather", "The sky matches the weather outside. Off, the city makes its own and changes it every 15 minutes: rain, storms, smog, snow, and cherry blossom in Lantern Row.", state.realWeather, actions.onRealWeather)
        Toggle("City motion", motionText(state.phone), state.cityMotion, actions.onCityMotion)
        Toggle("Targeted ads", "A hologram that reads your phone and sells you the problem. The ones with an ✕ do something when you tap them: forecast, air quality, screen time, unused apps, alarms, a full memory. Tap the rest for the next one. Needs the room the Skyline clock leaves, and hides during Do Not Disturb.", state.ads, actions.onAds)
        if (state.ads) Item("Food app", state.foodApp.ifBlank { "What EAT SOMETHING opens. Not chosen yet." }) { Act(if (state.foodApp.isBlank()) "Choose" else "Change", onClick = actions.onFoodApp) }
    } else {
        Item("Wallpaper", "Pick a picture for behind the clock.") { Act("Choose", onClick = actions.onWallpaper) }
    }

    Label("Clock")
    Choice(NeonClock.entries, state.neonClock, { it.label }, actions.onNeonClock)
    Hint("Double-tap the clock on home to switch faces.")

    Label("Colours")
    val accents = listOf(Accent.Auto) + Accent.entries.filter { it != Accent.Auto }
    Choice(accents, state.accent, { it.label }, actions.onAccent)
    if (state.accent == Accent.Auto) Hint("Auto is yellow and cyan. It turns crimson when the battery is under 15% or the phone runs hot, and dim emerald from 11 pm to 6 am.")
    Toggle("Hex signs", "Every app as a one-colour sign in its group's colour. Off shows the apps' own icons.", state.glyphIcons, actions.onGlyphIcons)
    if (!state.glyphIcons) Toggle("Greyscale icons", "Drains the colour out of the apps' own icons.", state.monoIcons, actions.onMonoIcons)

    Label("On the home screen")
    Toggle("App signs", "Your first five home apps hang off the building on the right. Add apps from the drawer: hold one, then Add to home.", state.quickhacks, actions.onQuickhacks)
    Item("Weather district", state.weatherPlace.ifBlank { "Not set. Search for your area; no location permission or GPS is used." }) {
        Act(if (state.weatherPlace.isBlank()) "Set" else "Change", onClick = actions.onPickPlace)
    }
    Toggle(
        "Hide navigation bar",
        "On the home screen and in the drawer. Swipe in from the bottom edge to show it briefly. The keyboard and other apps can still bring it back; Android doesn't let a launcher hide it there.",
        state.hideNavBar, actions.onHideNavBar,
    )
}

@Composable
private fun AppsTab(state: SettingsState, actions: SettingsActions) {
    Label("Inventory (app drawer)")
    Choice(DrawerMode.entries, state.drawerMode, { it.label }, actions.onDrawerMode)
    Hint("Search takes initials (cod), sums (18% of 2400), people and the web. Hold an app for its shortcuts, or to move, hide or uninstall it. Hold a group's sign to rename it.")
    Item(
        "Vault (hidden apps)",
        if (state.hiddenCount == 0) "Empty. Hold an app in the drawer and choose Hide app." else "${state.hiddenCount} hidden. You can also hold empty space in the drawer to open it.",
    ) { Act("Open", onClick = actions.onShowHidden) }
    Toggle(
        "Lock the Vault",
        if (state.vaultLockable) "Asks for your fingerprint, face or PIN. While it's on, hidden apps also stay out of the game, food and RAM lists."
        else "Set a screen lock in Android's settings first. Until then the Vault opens for anyone.",
        state.vaultLock, actions.onVaultLock,
    )
    Toggle(
        "Notification dots",
        (if (state.dots && !state.mediaAccess) "Needs notification access. " else "") + "A lit corner on apps with something waiting, and their icons beside the date on home. Only looks at which app, never at what it says.",
        state.dots, actions.onDots,
    )
    Item("Contacts in search", if (state.contacts) "On. Type a name in the drawer to call or text. They never leave the phone." else "Off. Lets the drawer's search find people to call or text.") {
        Act(if (state.contacts) "Manage" else "Allow", onClick = actions.onContacts)
    }

    Label("Swipes on the home screen")
    Hint("Up opens all apps, down opens notifications. Sideways, the screen is split into three equal bands, and each can open its own app. Tap one to choose.")
    SwipeMap(state.swipeApps, actions.onPickSwipe)

    Label("Clearing RAM")
    Item(
        "Which apps to stop",
        "Tap the RAM bar on home to stop background apps. Never stopped: ${state.purgeKeepCount}. Always stopped: ${state.purgeForceCount}. Cool Launcher is never stopped.",
    ) { Act("Edit", onClick = actions.onPurgeRules) }
}

/** The home screen as a map: each app sits at the edge and height you swipe in from. */
@Composable
private fun SwipeMap(apps: Map<SwipeSlot, AppInfo>, onPick: (SwipeSlot) -> Unit) {
    val c = LocalNeon.current
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (right in listOf(true, false)) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (right) "Swipe right" else "Swipe left", style = NeonType.label.copy(fontSize = 15.sp), color = c.text)
            for (slot in SwipeSlot.entries.filter { it.right == right }) {
                val app = apps[slot]
                val name = app?.label ?: when (slot) {
                    SwipeSlot.RightTop -> "Google feed"
                    SwipeSlot.LeftTop -> "Choose an app"
                    else -> "Same as top"
                }
                Row(
                    Modifier.fillMaxWidth().height(66.dp).clip(chamfer(9.dp)).background(c.panelHi)
                        .clickable(role = Role.Button, onClickLabel = "choose the app") { onPick(slot) }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (app != null) {
                        NativeIcon(app, false, Modifier.size(34.dp))
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(slot.bandName, style = NeonType.readout.copy(fontSize = 13.sp), color = c.dim)
                        Text(name, style = NeonType.label.copy(fontSize = 15.sp), color = if (app != null || slot == slot.top) c.text else c.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun EdgeTab(state: SettingsState, actions: SettingsActions) {
    Label("Sandevistan (edge bar)")
    Hint("A thin strip on the screen edge, in every app. Slide up on it to go back through recent apps, down for home, inward for back. Hold for recents.")
    Toggle("Right edge strip", "Turns itself off in landscape, so games get the whole screen.", state.edgeEnabled, actions.onEdgeEnabled)
    Toggle("Left edge strip", "A second strip that works the same way.", state.edgeBackLeft, actions.onEdgeBackLeft)
    Item("Quick Settings switch", "Turns the edge bar off and on with one tap. Turn it off when a site or app can't ask for the camera or another permission: Android blocks that while anything is drawn on top.") { Act("Add", onClick = actions.onAddTile) }
    Label("Handle")
    Choice(EdgeHandle.entries, state.edgeHandle, { it.label }, actions.onEdgeHandle)

    Label("What it needs")
    Item(
        "Display over other apps",
        if (state.edgeService) "On. Back, home and recents go through Shizuku with no accessibility service, so payment apps don't block you."
        else "Allow this so the strip can show. Back, home and recents then need Shizuku.",
    ) { if (!state.edgeService) Act("Turn on", filled = true, onClick = actions.onEnableEdge) }
    Item(
        "Shizuku",
        when (state.shizuku) {
            ShizukuState.Ready -> "Connected. Switching restores apps exactly where you left them."
            ShizukuState.NeedsPermission -> "Running. Allow Cool Launcher to use it."
            ShizukuState.NotRunning -> "Installed but not running. Start it in the Shizuku app."
            ShizukuState.NotInstalled -> "Without it, back doesn't work and switching reopens apps by name."
        },
    ) {
        when (state.shizuku) {
            ShizukuState.Ready -> null
            ShizukuState.NeedsPermission -> "Allow"
            ShizukuState.NotRunning -> "Open"
            ShizukuState.NotInstalled -> "Get it"
        }?.let { Act(it, filled = true, onClick = actions.onShizuku) }
    }

    Label("If something's off")
    Item(
        "Test Back",
        "Presses Back 3 seconds after you tap. If this page closes by itself, pressing Back works and any problem is the swipe. If it stays open, the key press is failing.",
    ) { Act("Test", onClick = actions.onTestBack) }
    if (state.edgeLog.isNotEmpty()) Hint("Edge bar log, newest first:\n" + state.edgeLog.joinToString("\n"))
}

@Composable
private fun ScreenTab(state: SettingsState, actions: SettingsActions) {
    Label("Neural boot (unlock animation)")
    Choice(UnlockFx.entries, state.unlockFx, { it.label }, actions.onUnlockFx)
    Hint(
        "Plays once when you unlock, one of two at random. Braindance boot: the picture splits into red, green and blue, then snaps into focus. " +
            "Cyberpsychosis spike: a red heart trace crosses the screen while neural load drops. It never blocks touches, and it can't show on the lock screen itself. Needs \"display over other apps\".",
    )
    Item("Preview", "Closes settings and plays one.") { Act("Play", onClick = actions.onPreviewUnlockFx) }
    Toggle(
        "Double tap to sleep",
        "Double tap empty space on home: the picture collapses to a dot and the screen turns off. Follows the setting above for how strong it is. Needs Shizuku. " +
            "The power button can't play it, because Android turns the screen off before any app hears about it.",
        state.doubleTapSleep, actions.onDoubleTapSleep,
    )

    Label("Combat mode (games)")
    Toggle(
        "Game mode",
        "When you open a game, the launcher removes its strips and overlays, frees its pictures and closes its home screen, so the game gets the phone to itself. " +
            "It all comes back when you leave. Needs the edge bar service running, and usage access or Shizuku.",
        state.gameMode, actions.onGameMode,
    )
    if (state.gameMode) Item(
        "Your games",
        "Pick them from all your apps. The ones Android knows are games are already on.",
    ) { Act("Pick", onClick = actions.onGameApps) }
}

@Composable
private fun SystemTab(state: SettingsState, actions: SettingsActions) {
    Label("Patches (updates)")
    UpdateSection(state.version, state.update, actions)

    Label("Access")
    Item(
        "Permissions",
        if (state.missingPermissions == 0) "Everything the launcher can use is allowed." else "${state.missingPermissions} not allowed yet. The edge bar and music need some of them.",
    ) { Act("Review", filled = state.missingPermissions > 0, onClick = actions.onPermissions) }

    Label("Radioport (music)")
    Item("Show what's playing", if (state.mediaAccess) "Allowed" else "Needs notification access. Notifications aren't read.") {
        if (!state.mediaAccess) Act("Allow", onClick = actions.onGrantMedia)
    }
    Item(
        "Bars react to sound",
        if (state.mic) "Allowed" else "Needs the microphone permission to read the phone's audio output. Nothing is recorded. Without it the bars move on their own.",
    ) { if (!state.mic) Act("Allow", onClick = actions.onRequestMic) }

    Label("Reboot")
    Item("Restart Cool Launcher", "Closes the launcher and the edge bar and starts them fresh. Try this first if something stops working.") {
        Act("Restart", onClick = actions.onRestart)
    }
}

@Composable
private fun UpdateSection(version: String, update: UpdateState, actions: SettingsActions) {
    val c = LocalNeon.current
    AnimatedContent(update, contentKey = { it::class }, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "update") { u ->
        when (u) {
            UpdateState.Idle -> Item("Version $version", "Updates come straight from this project's GitHub repo.") { Act("Check", onClick = actions.onCheckUpdates) }
            UpdateState.Checking -> Item("Version $version", "Checking GitHub…") { HexSpinner(Modifier.size(36.dp)) }
            UpdateState.UpToDate -> Item("Version $version", "You're on the latest version.") { Act("Check again", onClick = actions.onCheckUpdates) }
            is UpdateState.Available -> Column {
                Item("Version ${u.release.version} is ready", u.release.notes.take(600))
                NeonButton(Modifier.fillMaxWidth(), onClick = actions.onInstallUpdate, label = "Download and install", filled = true) {
                    Text("Download and install ${sizeText(u.release.sizeBytes)}", style = NeonType.label.copy(fontSize = 16.sp), color = it)
                }
            }
            is UpdateState.Downloading -> Column {
                Item("Downloading ${u.release.version}", "${(u.progress * 100).toInt()}%")
                Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                    drawRect(c.line)
                    drawRect(c.accent, Offset.Zero, Size(size.width * u.progress, size.height))
                }
            }
            UpdateState.Installing -> Item("Installing", "Confirm the update when Android asks. The launcher restarts on the new version.") { HexSpinner(Modifier.size(36.dp)) }
            is UpdateState.NeedsPermission -> Column {
                Item("Allow Cool Launcher to install updates", "Turn on Allow from this source, come back, then tap Download.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Act("Open setting", filled = true, onClick = actions.onInstallPermission)
                    Act("Download", onClick = actions.onInstallUpdate)
                }
            }
            is UpdateState.Failed -> Item("Update didn't finish", u.message) {
                Act("Try again", onClick = if (u.release != null) actions.onInstallUpdate else actions.onCheckUpdates)
            }
        }
    }
}

private fun sizeText(bytes: Long): String = if (bytes <= 0) "" else "(%.1f MB)".format(bytes / 1_048_576f)

// ---------------------------------------------------------------- parts

@Composable
private fun Label(text: String) {
    Text(text, style = NeonType.title.copy(fontSize = 18.sp, lineHeight = 24.sp), color = LocalNeon.current.signal,
        modifier = Modifier.padding(top = 26.dp, bottom = 10.dp).semantics { heading() })
}

@Composable
private fun Hint(text: String) {
    Text(text, style = NeonType.readoutLarge, color = LocalNeon.current.dim, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
}

@Composable
internal fun Act(label: String, filled: Boolean = false, onClick: () -> Unit) {
    NeonButton(Modifier, onClick = onClick, label = label, filled = filled, height = 44.dp) {
        Text(label, style = NeonType.label.copy(fontSize = 15.sp), color = it, maxLines = 1, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** One of a few: plates side by side, the chosen one lit. */
@Composable
internal fun <T> Choice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val c = LocalNeon.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).heightIn(min = 46.dp).clip(chamfer(9.dp)).background(if (on) c.accent else c.panelHi)
                    .clickable(role = Role.RadioButton) { onSelect(o) }.semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(label(o), style = NeonType.label.copy(fontSize = 15.sp), color = if (on) c.onAccent else c.text, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Toggle(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Words(title, body, Modifier.weight(1f))
        Spacer(Modifier.width(16.dp))
        Breaker(checked)
    }
}

/** A switch drawn as a circuit breaker: a slanted bar thrown to one side. */
@Composable
internal fun Breaker(on: Boolean) {
    val c = LocalNeon.current
    val t by animateFloatAsState(if (on) 1f else 0f, tween(150), label = "breaker")
    Canvas(Modifier.size(52.dp, 28.dp)) {
        val s = size.height * 0.32f
        fun slab(x: Float, w: Float, inset: Float) = Path().apply {
            moveTo(x + s, inset); lineTo(x + w, inset); lineTo(x + w - s, size.height - inset); lineTo(x, size.height - inset); close()
        }
        drawPath(slab(0f, size.width, 0f), lerp(c.panelHi, c.accent, t))
        val kw = size.width * 0.44f
        drawPath(slab(4.dp.toPx() + (size.width - kw - 8.dp.toPx()) * t, kw, 5.dp.toPx()), lerp(c.dim, c.onAccent, t))
    }
}

@Composable
private fun Item(title: String, body: String, app: AppInfo? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (app != null) {
            NativeIcon(app, false, Modifier.size(38.dp))
            Spacer(Modifier.width(12.dp))
        }
        Words(title, body, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
private fun Words(title: String, body: String, modifier: Modifier) {
    val c = LocalNeon.current
    Column(modifier) {
        Text(title, style = NeonType.label.copy(fontSize = 17.sp, lineHeight = 21.sp), color = c.text)
        if (body.isNotBlank()) Text(body, style = NeonType.readoutLarge, color = c.dim, modifier = Modifier.padding(top = 2.dp))
    }
}
