package dev.coollauncher.ui.drawer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.ui.gestures.LongPressLedger
import dev.coollauncher.ui.gestures.emptySpaceLongPress
import dev.coollauncher.ui.shapes.PolygonShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class AppGroup(val name: String, val apps: List<AppInfo>)

class DrawerActions(
    val onLaunch: (AppInfo, Rect?) -> Unit,
    val onToggleFavorite: (AppInfo) -> Unit,
    val onAppInfo: (AppInfo) -> Unit,
    val onUninstall: (AppInfo) -> Unit,
    val onHide: (AppInfo) -> Unit,
    val onMoveToGroup: (AppInfo) -> Unit,
    val onRenameGroup: (String) -> Unit,
    val onSearchStore: (String) -> Unit,
    val onShowHidden: () -> Unit,
    val onMode: (DrawerMode) -> Unit,
    /** Finger-tracked close: delta in px (positive = down), then release velocity. */
    val onPullDown: (Float) -> Unit,
    val onPullRelease: (Float) -> Unit,
)

@Composable
fun AppDrawer(
    apps: List<AppInfo>,
    groups: List<AppGroup>,
    mode: DrawerMode,
    loading: Boolean,
    favoriteKeys: Set<String>,
    actions: DrawerActions,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val searching = query.isNotBlank()
    val results = remember(apps, query) {
        val q = query.trim()
        if (q.isEmpty()) apps else apps.filter { it.label.contains(q, ignoreCase = true) }
            .sortedBy { !it.label.startsWith(q, ignoreCase = true) }
    }
    val focus = LocalFocusManager.current
    val ledger = remember { LongPressLedger() }
    var hiding by remember { mutableStateOf(emptySet<String>()) }
    val hide: (AppInfo) -> Unit = { app -> hiding = hiding + app.key }
    val hidden: (AppInfo) -> Unit = { app ->
        actions.onHide(app)
        hiding = hiding - app.key
    }

    // Pulling down past the top of the list drags the whole drawer closed.
    val pull = remember(actions) {
        object : NestedScrollConnection {
            var pulling = false
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // While pulling, an upward move pushes the drawer back up before the list scrolls.
                if (pulling && available.y < 0) {
                    actions.onPullDown(available.y)
                    return available
                }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulling = true
                    actions.onPullDown(available.y)
                    return available
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pulling) {
                    pulling = false
                    actions.onPullRelease(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val itemActions = ItemActions(actions, favoriteKeys, ledger, hiding, hide, hidden)

    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.94f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 36.dp, height = 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .emptySpaceLongPress(ledger, onLongPress = actions.onShowHidden),
        ) {
            when {
                loading && apps.isEmpty() -> LoadingIndicator(Modifier.align(Alignment.Center).size(72.dp))
                searching && results.isEmpty() -> NoMatches(query, actions.onSearchStore, Modifier.align(Alignment.Center))
                searching || mode == DrawerMode.AtoZ -> AppGrid(results, itemActions, pull)
                else -> GroupList(groups, itemActions, actions.onRenameGroup, ledger, pull)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    results.firstOrNull()?.let { actions.onLaunch(it, null); focus.clearFocus() }
                }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            val grouped = mode == DrawerMode.Groups
            FilledTonalIconToggleButton(
                checked = grouped,
                onCheckedChange = { actions.onMode(if (it) DrawerMode.Groups else DrawerMode.AtoZ) },
                modifier = Modifier.size(56.dp),
            ) {
                AnimatedContent(grouped, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "modeIcon") { g ->
                    Icon(
                        if (g) Icons.Rounded.Workspaces else Icons.Rounded.SortByAlpha,
                        contentDescription = if (g) "Showing groups. Switch to A to Z" else "Showing A to Z. Switch to groups",
                    )
                }
            }
        }
    }
}

private class ItemActions(
    val actions: DrawerActions,
    val favoriteKeys: Set<String>,
    val ledger: LongPressLedger,
    val hiding: Set<String>,
    val hide: (AppInfo) -> Unit,
    val hidden: (AppInfo) -> Unit,
)

@Composable
private fun AppGrid(apps: List<AppInfo>, a: ItemActions, pull: NestedScrollConnection) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 80.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize().nestedScroll(pull),
    ) {
        items(apps, key = { it.key }) { app ->
            DrawerItem(app, a, Modifier.animateItem())
        }
    }
}

/** A tinted shape badge per group, cycling so neighbouring groups never match. */
private val groupBadges by lazy {
    listOf(
        MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Cookie6Sided,
        MaterialShapes.Flower, MaterialShapes.Puffy, MaterialShapes.SoftBurst, MaterialShapes.Gem,
    ).map { PolygonShape(it) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupList(
    groups: List<AppGroup>,
    a: ItemActions,
    onRename: (String) -> Unit,
    ledger: LongPressLedger,
    pull: NestedScrollConnection,
) {
    val colors = MaterialTheme.colorScheme
    val tones = listOf(
        colors.primaryContainer to colors.onPrimaryContainer,
        colors.secondaryContainer to colors.onSecondaryContainer,
        colors.tertiaryContainer to colors.onTertiaryContainer,
    )
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().nestedScroll(pull),
    ) {
        items(groups, key = { it.name }) { group ->
            val i = groups.indexOf(group)
            val (tone, onTone) = tones[i % tones.size]
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = colors.surfaceContainer,
                modifier = Modifier.fillMaxWidth().animateItem(),
            ) {
                Column(Modifier.padding(top = 14.dp, bottom = 8.dp)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .combinedClickable(
                                onClickLabel = null,
                                onLongClickLabel = "Rename group",
                                onLongClick = { ledger.childHandled(); onRename(group.name) },
                                onClick = {},
                            )
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(28.dp).clip(groupBadges[i % groupBadges.size]).background(tone), contentAlignment = Alignment.Center) {
                            Text(group.apps.size.toString(), style = MaterialTheme.typography.labelMedium, color = onTone)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(group.name, style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                    }
                    Spacer(Modifier.height(4.dp))
                    group.apps.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                            row.forEach { app -> DrawerItem(app, a, Modifier.weight(1f)) }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerItem(app: AppInfo, a: ItemActions, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val isHiding = app.key in a.hiding
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .combinedClickable(
                    onClickLabel = "Open",
                    onLongClickLabel = "More options",
                    onLongClick = { a.ledger.childHandled(); menu = true },
                    onClick = { a.actions.onLaunch(app, bounds) },
                )
                .padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isHiding) HidePoof(onDone = { a.hidden(app) })
                HidingIcon(app, isHiding, Modifier.onGloballyPositioned { bounds = it.boundsInRoot() })
            }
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
            isFavorite = app.key in a.favoriteKeys,
            onToggleFavorite = { a.actions.onToggleFavorite(app) },
            onAppInfo = { a.actions.onAppInfo(app) },
            onUninstall = { a.actions.onUninstall(app) },
            onHide = { a.hide(app) },
            onMoveToGroup = { a.actions.onMoveToGroup(app) },
        )
    }
}

/** The app's own icon. When hidden it spins away and shrinks into the burst behind it. */
@Composable
private fun HidingIcon(app: AppInfo, hiding: Boolean, modifier: Modifier) {
    val scale = remember { Animatable(1f) }
    val spin = remember { Animatable(0f) }
    LaunchedEffect(hiding) {
        if (hiding) {
            scale.animateTo(1.18f, tween(120))
            kotlinx.coroutines.coroutineScope {
                launch { spin.animateTo(-200f, tween(420)) }
                launch { scale.animateTo(0f, tween(420)) }
            }
        }
    }
    Image(
        app.native,
        contentDescription = null,
        modifier = modifier.size(56.dp).graphicsLayer {
            scaleX = scale.value; scaleY = scale.value
            rotationZ = spin.value
            alpha = scale.value.coerceIn(0f, 1f)
        },
    )
}

/** A soft burst that blooms and fades where a hidden app used to be. */
@Composable
private fun HidePoof(onDone: () -> Unit) {
    val p = remember { Animatable(0f) }
    val shape = remember { PolygonShape(MaterialShapes.SoftBurst) }
    val color = MaterialTheme.colorScheme.tertiary
    LaunchedEffect(Unit) {
        delay(120)
        p.animateTo(1f, tween(520))
        onDone()
    }
    Box(
        Modifier
            .size(72.dp)
            .graphicsLayer {
                val v = p.value
                scaleX = 0.3f + v * 1.1f; scaleY = scaleX
                rotationZ = v * 90f
                alpha = (1f - v) * 0.9f
            }
            .clip(shape)
            .background(color),
    )
}

@Composable
fun AppMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: (() -> Unit)?,
    onHide: (() -> Unit)? = null,
    onMoveToGroup: (() -> Unit)? = null,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, shape = RoundedCornerShape(20.dp)) {
        DropdownMenuItem(
            text = { Text(if (isFavorite) "Remove from home" else "Add to home") },
            onClick = { onDismiss(); onToggleFavorite() },
        )
        if (onMoveToGroup != null) DropdownMenuItem(text = { Text("Move to group") }, onClick = { onDismiss(); onMoveToGroup() })
        if (onHide != null) DropdownMenuItem(text = { Text("Hide app") }, onClick = { onDismiss(); onHide() })
        DropdownMenuItem(text = { Text("App info") }, onClick = { onDismiss(); onAppInfo() })
        if (onUninstall != null) DropdownMenuItem(text = { Text("Uninstall") }, onClick = { onDismiss(); onUninstall() })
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
