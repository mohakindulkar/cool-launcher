package dev.coollauncher.ui.drawer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.ui.components.AppIcon
import dev.coollauncher.ui.shapes.IconShapes

@Composable
fun AppDrawer(
    apps: List<AppInfo>,
    loading: Boolean,
    themed: Boolean,
    favoriteKeys: Set<String>,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onToggleFavorite: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    onUninstall: (AppInfo) -> Unit,
    onSearchStore: (String) -> Unit,
    onClose: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim()
        if (q.isEmpty()) apps else apps.filter { it.label.contains(q, ignoreCase = true) }
    }
    val focus = LocalFocusManager.current
    val closePx = with(LocalDensity.current) { 120.dp.toPx() }
    val gridState = rememberLazyGridState()

    // Pulling down past the top of the list closes the drawer.
    val pullToClose = remember(onClose) {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled += available.y
                    if (pulled > closePx) { pulled = 0f; onClose() }
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { pulled = 0f; return Velocity.Zero }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Grab handle: drag down to close.
        var drag by remember { mutableFloatStateOf(0f) }
        Box(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .pointerInput(onClose) {
                    detectVerticalDragGestures(
                        onDragEnd = { if (drag > closePx / 2) onClose(); drag = 0f },
                        onDragCancel = { drag = 0f },
                    ) { _, dy -> drag += dy }
                }
                .semantics { contentDescription = "Drag down to close all apps" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(width = 36.dp, height = 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading && apps.isEmpty() -> LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
                filtered.isEmpty() -> NoMatches(query, onSearchStore, Modifier.align(Alignment.Center))
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 80.dp),
                    state = gridState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize().nestedScroll(pullToClose),
                ) {
                    items(filtered, key = { it.key }) { app ->
                        DrawerItem(
                            app = app,
                            themed = themed,
                            isFavorite = app.key in favoriteKeys,
                            onLaunch = onLaunch,
                            onToggleFavorite = onToggleFavorite,
                            onAppInfo = onAppInfo,
                            onUninstall = onUninstall,
                        )
                    }
                }
            }
        }

        // Search lives at the bottom, where the thumb already is.
        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search ${apps.size} apps") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = {
                filtered.firstOrNull()?.let { onLaunch(it, null); focus.clearFocus() }
            }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerItem(
    app: AppInfo,
    themed: Boolean,
    isFavorite: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onToggleFavorite: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    onUninstall: (AppInfo) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .combinedClickable(
                    onClickLabel = "Open",
                    onLongClickLabel = "More options",
                    onLongClick = { menu = true },
                    onClick = { onLaunch(app, bounds) },
                )
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(
                app, IconShapes.drawer, 56.dp, themed,
                Modifier.onGloballyPositioned { bounds = it.boundsInRoot() },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                app.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        AppMenu(
            expanded = menu,
            onDismiss = { menu = false },
            isFavorite = isFavorite,
            onToggleFavorite = { onToggleFavorite(app) },
            onAppInfo = { onAppInfo(app) },
            onUninstall = { onUninstall(app) },
        )
    }
}

@Composable
fun AppMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: (() -> Unit)?,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp)) {
        DropdownMenuItem(
            text = { Text(if (isFavorite) "Remove from home" else "Add to home") },
            onClick = { onDismiss(); onToggleFavorite() },
        )
        DropdownMenuItem(text = { Text("App info") }, onClick = { onDismiss(); onAppInfo() })
        if (onUninstall != null) {
            DropdownMenuItem(text = { Text("Uninstall") }, onClick = { onDismiss(); onUninstall() })
        }
    }
}

@Composable
private fun NoMatches(query: String, onSearchStore: (String) -> Unit, modifier: Modifier) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("No apps match “${query.trim()}”", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onSearchStore(query.trim()) }) { Text("Search the Play Store") }
    }
}

