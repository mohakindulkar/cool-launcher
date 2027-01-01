package dev.coollauncher.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.Backup
import dev.coollauncher.system.Place
import dev.coollauncher.system.Weather
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.neon.chamfer
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

/** Search for a district or city by name; no location permission involved. */
@Composable
fun PlacePickerDialog(current: String, onPick: (Place) -> Unit, onClear: () -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(350) // wait for typing to pause
        searching = true
        results = Weather.search(query)
        searching = false
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weather district") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.replace("\n", "") },
                    singleLine = true,
                    placeholder = { Text("e.g. Shibuya, Tokyo") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    when {
                        searching -> "Searching…"
                        query.trim().length >= 2 && results.isEmpty() -> "Nothing found. Try the area or the city on its own."
                        current.isNotBlank() && query.isBlank() -> "Now: $current"
                        else -> "Type an area, then the city after a comma."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(results, key = { "${it.lat},${it.lon},${it.name}" }) { p ->
                        ListItem(
                            headlineContent = { Text(p.name) },
                            supportingContent = { Text(p.detail) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clip(chamfer(8.dp)).clickable { onPick(p); onDismiss() },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = if (current.isNotBlank()) ({ TextButton(onClick = { onClear(); onDismiss() }) { Text("Turn off weather") } }) else null,
    )
}

/** Android has dropped us as the home app, which it does after a crash. */
@Composable
fun LostHomeDialog(onSet: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Cool Launcher isn't your home app") },
    text = { Text("The home button doesn't open it right now. Android can forget your choice after a crash.\n\nIf it asks which one to use, pick Cool Launcher, then Always.") },
    confirmButton = { TextButton(onClick = onSet) { Text("Set as home") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
)

/** What's in the file, and what putting it back replaces. */
@Composable
fun RestoreDialog(backup: Backup, onRestore: () -> Unit, onDismiss: () -> Unit) {
    val swipes = backup.count("swipe_apps")
    val hidden = backup.count("hidden_packages")
    val holds = listOfNotNull(
        "$swipes swipe ${if (swipes == 1) "app" else "apps"}".takeIf { swipes > 0 },
        "$hidden hidden ${if (hidden == 1) "app" else "apps"}".takeIf { hidden > 0 },
        if (backup.forFriend) "groups, games and colours" else "your groups, games and colours",
    ).joinToString(", ")
    val day = if (backup.savedAt > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(backup.savedAt)) else "an unknown day"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (backup.forFriend) "Use this setup?" else "Restore this backup?") },
        text = {
            Text(
                "Saved on $day. It has $holds.\n\nThis replaces your current settings" +
                    (if (backup.forFriend) ", except your hidden apps and weather district, which stay as they are" else "") +
                    ". Cool Launcher restarts to finish.",
            )
        },
        confirmButton = { TextButton(onClick = onRestore) { Text(if (backup.forFriend) "Use it" else "Restore") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Per-app RAM purge rule: Default, Never clear, or Always clear. */
@Composable
fun PurgeRulesSheet(
    apps: List<AppInfo>,
    keep: Set<String>,
    force: Set<String>,
    onRule: (pkg: String, rule: Int) -> Unit,
    onDismiss: () -> Unit,
) = AppsSheet(
    "RAM purge rules",
    "Default: stopped if it's in Recents. Never: always left running. Always: force-stopped on every purge, even when it isn't in Recents. " +
        "Cool Launcher, your keyboard, Shizuku and the music that's playing are never stopped.",
    apps,
    first = keep + force, onDismiss = onDismiss,
) { app, pkg ->
    Column(Modifier.padding(vertical = 6.dp)) {
        AppRow(app)
        val labels = listOf("Default", "Never clear", "Always clear")
        Choice(labels.indices.toList(), if (pkg in keep) 1 else if (pkg in force) 2 else 0, { labels[it] }, { onRule(pkg, it) })
    }
}

/** Every app with a switch: is it a game? [games] are the ones that count right now. */
@Composable
fun GameAppsSheet(apps: List<AppInfo>, games: Set<String>, onGame: (pkg: String, on: Boolean) -> Unit, onDismiss: () -> Unit) = AppsSheet(
    "Pick your games",
    "Game mode runs whenever one of these is open. The ones Android knows are games are already on. " +
        "The edge bar is gone while you play, so use your phone's own back and home gestures there.",
    apps, first = games, onDismiss = onDismiss,
) { app, pkg ->
    val on = pkg in games
    AppRow(app, Modifier.clip(chamfer(8.dp)).toggleable(on, role = Role.Switch) { onGame(pkg, it) }) { Breaker(on) }
}

/** Apps not opened in a month, each with a way out. [last] is when each was last used, 0 if never seen. */
@Composable
fun UnusedAppsSheet(apps: List<AppInfo>, last: Map<String, Long>, onUninstall: (AppInfo) -> Unit, onDismiss: () -> Unit) = AppsSheet(
    "Own less",
    "You installed these and haven't opened them in a month. Some work without being opened, like widgets, so check before you remove one. Android asks again first.",
    apps, first = emptySet(), onDismiss = onDismiss, search = false,
) { app, pkg ->
    val at = last[pkg] ?: 0L
    AppRow(app, under = if (at == 0L) "No use on record" else ((System.currentTimeMillis() - at) / 86_400_000L).let { d -> if (d < 60) "Last used $d days ago" else "Last used ${d / 30} months ago" }) {
        Act("Uninstall") { onUninstall(app) }
    }
}

@Composable
private fun AppRow(app: AppInfo, modifier: Modifier = Modifier, under: String? = null, end: (@Composable () -> Unit)? = null) = ListItem(
    leadingContent = { NativeIcon(app, false, Modifier.size(34.dp)) },
    headlineContent = { Text(app.label) },
    supportingContent = if (under == null) null else ({ Text(under) }),
    trailingContent = end,
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = modifier,
)

/** Every app, searchable, one [row] each. [first] go on top, the rest A to Z. */
@Composable
private fun AppsSheet(
    title: String,
    text: String,
    apps: List<AppInfo>,
    first: Set<String>,
    onDismiss: () -> Unit,
    search: Boolean = true,
    row: @Composable (app: AppInfo, pkg: String) -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    // Sorted once when it opens, so a row doesn't jump away from the finger that just changed it.
    val sorted = remember(apps) {
        apps.distinctBy { it.component.packageName }.sortedWith(compareBy({ it.component.packageName !in first }, { it.label.lowercase() }))
    }
    val shown = sorted.filter { filter.isBlank() || it.label.contains(filter, ignoreCase = true) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 8.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
            if (search) OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                singleLine = true,
                placeholder = { Text("Find an app") },
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(Modifier.heightIn(max = 560.dp)) {
                items(shown, key = { it.component.packageName }) { app -> row(app, app.component.packageName) }
            }
        }
    }
}
