package dev.coollauncher.ui.settings

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.system.Place
import dev.coollauncher.system.Weather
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
                    placeholder = { Text("e.g. Vastrapur, Ahmedabad") },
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
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onPick(p); onDismiss() },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = if (current.isNotBlank()) ({ TextButton(onClick = { onClear(); onDismiss() }) { Text("Turn off weather") } }) else null,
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
) {
    var filter by remember { mutableStateOf("") }
    val pkgs = remember(apps) { apps.distinctBy { it.component.packageName } }
    // Apps with a rule first, then A–Z.
    val shown = pkgs
        .filter { filter.isBlank() || it.label.contains(filter, ignoreCase = true) }
        .sortedWith(compareBy({ it.component.packageName !in keep && it.component.packageName !in force }, { it.label.lowercase() }))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Text("RAM purge rules", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 8.dp))
            Text(
                "Default: stopped if it's in Recents. Never: always left running. Always: force-stopped on every purge, even when it isn't in Recents. " +
                    "Cool Launcher, your keyboard, Shizuku and the music that's playing are never stopped.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                singleLine = true,
                placeholder = { Text("Find an app") },
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(Modifier.heightIn(max = 560.dp)) {
                items(shown, key = { it.component.packageName }) { app ->
                    val pkg = app.component.packageName
                    val rule = if (pkg in keep) 1 else if (pkg in force) 2 else 0
                    Column(Modifier.padding(vertical = 6.dp)) {
                        ListItem(
                            leadingContent = { Image(app.native, contentDescription = null, modifier = Modifier.size(32.dp)) },
                            headlineContent = { Text(app.label) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                        val labels = listOf("Default", "Never clear", "Always clear")
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                            labels.forEachIndexed { i, l ->
                                SegmentedButton(
                                    selected = rule == i,
                                    onClick = { onRule(pkg, i) },
                                    shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                                ) { Text(l, maxLines = 1) }
                            }
                        }
                    }
                }
            }
        }
    }
}
