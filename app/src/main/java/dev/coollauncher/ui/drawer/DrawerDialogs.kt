package dev.coollauncher.ui.drawer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.system.softTick
import dev.coollauncher.ui.components.LocalWaiting
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.components.id
import dev.coollauncher.ui.components.waitingDot
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.chamfer

/** Hidden apps: opened by long-pressing empty space in the drawer. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HiddenAppsSheet(apps: List<AppInfo>, onLaunch: (AppInfo) -> Unit, onUnhide: (AppInfo) -> Unit, onDismiss: () -> Unit) {
    val view = LocalView.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            ListItem(
                leadingContent = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                headlineContent = { Text("Vault", style = MaterialTheme.typography.headlineSmall) },
                supportingContent = { Text("Tap to open. Hold one for its shortcuts, or to show it in the drawer again.") },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            if (apps.isEmpty()) {
                Text(
                    "Nothing hidden. Long-press an app in the drawer and choose Hide app.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(80.dp),
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.heightIn(max = 480.dp),
                ) {
                    items(apps, key = { it.key }) { app ->
                        val menu = rememberAppMenu(app)
                        Box(Modifier.animateItem()) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(chamfer(10.dp))
                                    .combinedClickable(hapticFeedbackEnabled = false, onLongClick = { softTick(view); menu.open() }, onClick = { onLaunch(app) })
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                NativeIcon(app, false, Modifier.size(56.dp).waitingDot(app.id in LocalWaiting.current, LocalNeon.current.accent, LocalNeon.current.panelHi))
                                Spacer(Modifier.height(6.dp))
                                Text(app.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                            DropdownMenu(menu.shortcuts != null, onDismissRequest = menu::close, shape = chamfer(10.dp)) {
                                ShortcutItems(menu)
                                DropdownMenuItem(text = { Text("Show in drawer") }, onClick = { menu.close(); onUnhide(app) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Pick an existing group or type a new one. */
@Composable
fun MoveToGroupDialog(app: AppInfo, current: String, groups: List<String>, onMove: (String) -> Unit, onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf(current) }
    var newName by remember { mutableStateOf("") }
    val target = newName.trim().ifEmpty { selected }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move ${app.label}") },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(groups) { g ->
                        ListItem(
                            headlineContent = { Text(g) },
                            leadingContent = { RadioButton(selected = g == selected && newName.isBlank(), onClick = null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clip(chamfer(8.dp)).clickable { selected = g; newName = "" },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.replace("\n", "").replace("=", "") },
                    label = { Text("Or make a new group") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onMove(target); onDismiss() }, enabled = target != current) { Text("Move") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun RenameGroupDialog(name: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename group") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.replace("\n", "").replace("=", "") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(text.trim()); onDismiss() }, enabled = text.isNotBlank() && text.trim() != name) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Choose which app a sideways swipe on the home screen opens. [reset] names the way back to the default. */
@Composable
fun AppPickerDialog(
    title: String, apps: List<AppInfo>, onPick: (AppInfo) -> Unit, onDismiss: () -> Unit,
    reset: String? = null, onReset: () -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(apps, key = { it.key }) { app ->
                    ListItem(
                        leadingContent = { NativeIcon(app, false, Modifier.size(36.dp)) },
                        headlineContent = { Text(app.label) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(chamfer(8.dp)).clickable { onPick(app); onDismiss() },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        dismissButton = reset?.let { { TextButton(onClick = { onReset(); onDismiss() }) { Text(it) } } },
    )
}
