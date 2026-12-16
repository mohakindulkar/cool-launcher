package dev.coollauncher.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.SideEffect
import dev.coollauncher.ui.gestures.DrawerPullState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.data.Look
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.gestures.LongPressLedger
import dev.coollauncher.ui.gestures.emptySpaceLongPress
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.neonTear
import dev.coollauncher.ui.neon.NeonType
import dev.coollauncher.ui.neon.chamfer
import dev.coollauncher.ui.neon.hudFrame
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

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
    val onOpenSettings: () -> Unit = {},
)

/** Look-dependent pieces of the drawer, so one layout serves both looks. */
private class DrawerStyle(
    val neon: Boolean,
    val bg: Color,
    val card: Color,
    val tile: Color,
    val text: Color,
    val dim: Color,
    val accent: Color,
    val line: Color,
    val cardShape: Shape,
    val tileShape: Shape,
    val fieldShape: Shape,
)

@Composable
private fun drawerStyle(look: Look): DrawerStyle {
    val cs = MaterialTheme.colorScheme
    return if (look == Look.Neon) {
        val n = LocalNeon.current
        DrawerStyle(true, n.bg.copy(alpha = 0.97f), n.panel, n.panelHi, n.text, n.dim, n.accent, n.line,
            chamfer(18.dp), chamfer(12.dp), chamfer(12.dp))
    } else {
        DrawerStyle(false, cs.surfaceContainerLowest.copy(alpha = 0.97f), cs.surfaceContainer, cs.surfaceContainerHighest,
            cs.onSurface, cs.onSurfaceVariant, cs.primary, cs.outlineVariant,
            RoundedCornerShape(30.dp), CircleShape, CircleShape)
    }
}

@Composable
fun AppDrawer(
    apps: List<AppInfo>,
    groups: List<AppGroup>,
    mode: DrawerMode,
    loading: Boolean,
    favoriteKeys: Set<String>,
    actions: DrawerActions,
    modifier: Modifier = Modifier,
    pinned: List<AppInfo> = emptyList(),
    look: Look = Look.Expressive,
    mono: Boolean = false,
    pullState: DrawerPullState? = null,
) {
    val st = drawerStyle(look)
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
    var openGroup by remember { mutableStateOf<String?>(null) }
    var openFrom by remember { mutableStateOf<Rect?>(null) }

    // Pull-to-close is handled by the parent (see drawerPull); grids only report whether they're at the top.
    val pull = remember { object : NestedScrollConnection {} }
    val cardState = rememberLazyGridState()
    val flatState = rememberLazyGridState()
    val searchState = rememberLazyGridState()
    val activeGrid = when {
        searching -> searchState
        mode == DrawerMode.AtoZ -> flatState
        else -> cardState
    }
    SideEffect {
        pullState?.atTop = { activeGrid.firstVisibleItemIndex == 0 && activeGrid.firstVisibleItemScrollOffset == 0 }
        pullState?.blocked = openGroup != null
    }
    val items = ItemActions(actions, favoriteKeys, ledger, hiding, mono, st,
        hide = { app -> hiding = hiding + app.key },
        hidden = { app -> actions.onHide(app); hiding = hiding - app.key },
    )

    Box(modifier.fillMaxSize().background(st.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Box(
                Modifier.weight(1f).fillMaxWidth().emptySpaceLongPress(ledger, onLongPress = actions.onShowHidden),
            ) {
                when {
                    loading && apps.isEmpty() -> LoadingIndicator(Modifier.align(Alignment.Center).size(72.dp))
                    searching && results.isEmpty() -> NoMatches(query, actions.onSearchStore, Modifier.align(Alignment.Center))
                    searching -> FlatGrid(results, items, pull, letters = false, state = searchState)
                    mode == DrawerMode.AtoZ -> FlatGrid(apps, items, pull, letters = true, state = flatState)
                    else -> CardGrid(pinned, groups, items, pull, state = cardState, onOpenGroup = { g, from -> openFrom = from; openGroup = g.name })
                }
            }
            SearchBar(query, { query = it }, apps.size, st, mode, actions, onGo = {
                results.firstOrNull()?.let { actions.onLaunch(it, null); focus.clearFocus() }
            })
        }
        val group = groups.firstOrNull { it.name == openGroup }
        if (group != null) {
            ExpandedGroup(group, openFrom, items, onRename = actions.onRenameGroup, onClose = { openGroup = null })
        }
    }
}

private fun pullToClose(actions: DrawerActions) = object : NestedScrollConnection {
    var pulling = false
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (pulling && available.y < 0) { actions.onPullDown(available.y); return available }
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
        if (pulling) { pulling = false; actions.onPullRelease(available.y); return available }
        return Velocity.Zero
    }
}

private class ItemActions(
    val actions: DrawerActions,
    val favoriteKeys: Set<String>,
    val ledger: LongPressLedger,
    val hiding: Set<String>,
    val mono: Boolean,
    val st: DrawerStyle,
    val hide: (AppInfo) -> Unit,
    val hidden: (AppInfo) -> Unit,
)

// ---------------------------------------------------------------- cards

@Composable
private fun CardGrid(
    pinned: List<AppInfo>,
    groups: List<AppGroup>,
    a: ItemActions,
    pull: NestedScrollConnection,
    state: LazyGridState,
    onOpenGroup: (AppGroup, Rect?) -> Unit,
) {
    // Cards rise in, one after another, the first time each is seen while the drawer is open.
    val seen = remember { HashSet<String>() }
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().nestedScroll(pull),
    ) {
        if (pinned.isNotEmpty()) {
            item(key = "pinned", span = { GridItemSpan(2) }) {
                Card(a.st, Modifier.rise("pinned", 0, seen)) {
                    Row(Modifier.fillMaxWidth().padding(10.dp)) {
                        pinned.take(4).forEach { app -> BigIcon(app, a, Modifier.weight(1f)) }
                        repeat(4 - pinned.take(4).size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        itemsIndexed(groups, key = { _, g -> g.name }) { i, group ->
            GroupCard(group, a, Modifier.animateItem().rise(group.name, i + 1, seen), onOpenGroup)
        }
    }
}

@Composable
private fun Modifier.rise(key: String, index: Int, seen: HashSet<String>): Modifier {
    val first = remember(key) { seen.add(key) }
    val p = remember(key) { Animatable(if (first && index < 10) 0f else 1f) }
    LaunchedEffect(key) {
        if (p.value < 1f) {
            kotlinx.coroutines.delay(index * 45L)
            p.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 320f))
        }
    }
    return this.graphicsLayer {
        val v = p.value
        translationY = (1f - v) * 70.dp.toPx()
        alpha = v.coerceIn(0f, 1f)
        scaleX = lerp(0.94f, 1f, v.coerceIn(0f, 1f)); scaleY = scaleX
    }
}

@Composable
private fun Card(st: DrawerStyle, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val base = modifier.fillMaxWidth()
    Box(
        if (st.neon) base.hudFrame(st.line, st.accent, cut = 18.dp, fill = st.card, bracket = 12.dp)
        else base.clip(st.cardShape).background(st.card),
    ) { content() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupCard(group: AppGroup, a: ItemActions, modifier: Modifier, onOpen: (AppGroup, Rect?) -> Unit) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val st = a.st
    Card(st, modifier.onGloballyPositioned { bounds = it.boundsInRoot() }) {
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Open ${group.name}",
                        onLongClickLabel = "Rename group",
                        onLongClick = { a.ledger.childHandled(); a.actions.onRenameGroup(group.name) },
                        onClick = { onOpen(group, bounds) },
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (st.neon) {
                    Text("// " + group.name.uppercase(), style = NeonType.readoutLarge, color = st.text, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("%02d".format(group.apps.size), style = NeonType.readout, color = st.accent)
                } else {
                    Text(group.name, style = MaterialTheme.typography.titleMedium, color = st.text, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            val apps = group.apps
            val cells: List<@Composable (Modifier) -> Unit> = buildList {
                apps.take(3).forEach { app -> add { m -> BigIcon(app, a, m) } }
                when {
                    apps.size == 4 -> add { m -> BigIcon(apps[3], a, m) }
                    apps.size > 4 -> add { m -> MiniCluster(apps.drop(3).take(4), a, m) { onOpen(group, bounds) } }
                }
                while (size < 4) add { m -> Spacer(m.aspectRatio(1f)) }
            }
            for (row in 0..1) {
                Row(Modifier.fillMaxWidth()) {
                    cells[row * 2](Modifier.weight(1f))
                    cells[row * 2 + 1](Modifier.weight(1f))
                }
            }
        }
    }
}

/** A large icon tile without a label, as in the card layout. Long-press for options. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BigIcon(app: AppInfo, a: ItemActions, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val isHiding = app.key in a.hiding
    Box(modifier.aspectRatio(1f).padding(5.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(a.st.tileShape)
                .background(a.st.tile)
                .onGloballyPositioned { bounds = it.boundsInRoot() }
                .combinedClickable(
                    onClickLabel = "Open",
                    onLongClickLabel = "More options",
                    onLongClick = { a.ledger.childHandled(); menu = true },
                    onClick = { a.actions.onLaunch(app, bounds) },
                )
                .semantics { contentDescription = app.label },
            contentAlignment = Alignment.Center,
        ) {
            HidingIcon(app, a.mono, isHiding, onDone = { a.hidden(app) }, Modifier.fillMaxSize(0.64f))
        }
        ItemMenu(app, a, menu) { menu = false }
    }
}

/** Four small icons in one tile; tapping it opens the whole group. */
@Composable
private fun MiniCluster(apps: List<AppInfo>, a: ItemActions, modifier: Modifier, onOpen: () -> Unit) {
    Box(
        modifier
            .aspectRatio(1f)
            .padding(5.dp)
            .clip(if (a.st.neon) chamfer(12.dp) else RoundedCornerShape(26.dp))
            .clickable(onClickLabel = "Show all", onClick = onOpen)
            .padding(4.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            for (r in 0..1) Row(Modifier.weight(1f).fillMaxWidth()) {
                for (cIdx in 0..1) {
                    val app = apps.getOrNull(r * 2 + cIdx)
                    Box(Modifier.weight(1f).fillMaxSize().padding(3.dp), contentAlignment = Alignment.Center) {
                        if (app != null) {
                            Box(
                                Modifier.fillMaxSize().clip(a.st.tileShape).background(a.st.tile),
                                contentAlignment = Alignment.Center,
                            ) { NativeIcon(app, a.mono, Modifier.fillMaxSize(0.62f)) }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- expanded group

@Composable
private fun ExpandedGroup(group: AppGroup, from: Rect?, a: ItemActions, onRename: (String) -> Unit, onClose: () -> Unit) {
    val p = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(group.name) { p.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 420f)) }
    val close: () -> Unit = { scope.launch { p.animateTo(0f, tween(180)); onClose() } }
    BackHandler(onBack = close)
    val st = a.st
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        // Scrim.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = p.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close),
        )
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = maxHeight * 0.74f)
                .graphicsLayer {
                    val v = p.value
                    // Grow out of the card that was tapped.
                    val fx = from?.center?.x ?: (w / 2)
                    val fy = from?.center?.y ?: (h / 2)
                    translationX = (fx - w / 2) * (1f - v)
                    translationY = (fy - h / 2) * (1f - v)
                    val s = lerp(0.35f, 1f, v)
                    scaleX = s; scaleY = s
                    alpha = (v * 2f).coerceIn(0f, 1f)
                }
                // Neon: the group tears open out of its card.
                .then(if (st.neon) Modifier.neonTear((1f - p.value) * 1.4f, LocalNeon.current) else Modifier)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Card(st) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val title = if (st.neon) "// " + group.name.uppercase() else group.name
                        Text(
                            title,
                            style = if (st.neon) NeonType.title else MaterialTheme.typography.headlineSmall,
                            color = st.text,
                            modifier = Modifier.weight(1f).clickable(onClickLabel = "Rename group") { onRename(group.name) },
                        )
                        IconButton(onClick = close) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = st.dim) }
                    }
                    Text(
                        if (st.neon) "%02d APPS // TAP NAME TO RENAME".format(group.apps.size) else "${group.apps.size} apps · tap the name to rename",
                        style = if (st.neon) NeonType.readout else MaterialTheme.typography.labelMedium,
                        color = st.dim,
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(columns = GridCells.Fixed(4), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(group.apps, key = { it.key }) { app -> DrawerItem(app, a, Modifier.animateItem()) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- flat grid

@Composable
private fun FlatGrid(apps: List<AppInfo>, a: ItemActions, pull: NestedScrollConnection, letters: Boolean, state: LazyGridState) {
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize().nestedScroll(pull),
    ) {
        if (!letters) {
            items(apps, key = { it.key }) { app -> DrawerItem(app, a, Modifier.animateItem()) }
        } else {
            apps.groupBy { it.label.firstOrNull()?.uppercaseChar()?.takeIf { c -> c.isLetter() } ?: '#' }
                .toSortedMap()
                .forEach { (letter, list) ->
                    item(key = "h$letter", span = { GridItemSpan(4) }) {
                        Text(
                            if (a.st.neon) "[$letter]" else letter.toString(),
                            style = if (a.st.neon) NeonType.readoutLarge else MaterialTheme.typography.titleMedium,
                            color = a.st.accent,
                            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(list, key = { it.key }) { app -> DrawerItem(app, a, Modifier.animateItem()) }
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
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClickLabel = "Open",
                    onLongClickLabel = "More options",
                    onLongClick = { a.ledger.childHandled(); menu = true },
                    onClick = { a.actions.onLaunch(app, bounds) },
                )
                .padding(vertical = 8.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HidingIcon(app, a.mono, isHiding, onDone = { a.hidden(app) },
                Modifier.size(54.dp).onGloballyPositioned { bounds = it.boundsInRoot() })
            Spacer(Modifier.height(6.dp))
            Text(
                app.label,
                style = if (a.st.neon) NeonType.label.copy(fontSize = 13.sp) else MaterialTheme.typography.labelMedium,
                color = a.st.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        ItemMenu(app, a, menu) { menu = false }
    }
}


@Composable
private fun ItemMenu(app: AppInfo, a: ItemActions, expanded: Boolean, onDismiss: () -> Unit) {
    AppMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        isFavorite = app.key in a.favoriteKeys,
        onToggleFavorite = { a.actions.onToggleFavorite(app) },
        onAppInfo = { a.actions.onAppInfo(app) },
        onUninstall = { a.actions.onUninstall(app) },
        onHide = { a.hide(app) },
        onMoveToGroup = { a.actions.onMoveToGroup(app) },
    )
}

/**
 * The app's icon. When it is hidden it "derezzes": horizontal slices tear sideways and fade
 * while a spray of square pixels flies out, then [onDone] removes it from the drawer.
 */
@Composable
private fun HidingIcon(app: AppInfo, mono: Boolean, hiding: Boolean, onDone: () -> Unit, modifier: Modifier) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(hiding) {
        if (hiding) {
            p.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
            onDone()
        }
    }
    val c1 = MaterialTheme.colorScheme.primary
    val c2 = MaterialTheme.colorScheme.secondary
    Box(modifier, contentAlignment = Alignment.Center) {
        NativeIcon(
            app, mono,
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val v = p.value
                    alpha = 1f - v * v
                    scaleY = 1f - 0.35f * v
                }
                .drawWithContent {
                    val v = p.value
                    if (v <= 0f) { drawContent(); return@drawWithContent }
                    val r = Random(app.key.hashCode())
                    val slices = 9
                    val sh = size.height / slices
                    for (i in 0 until slices) {
                        val dir = if (r.nextBoolean()) 1f else -1f
                        val amt = 0.2f + r.nextFloat() * 0.8f
                        clipRect(top = i * sh, bottom = (i + 1) * sh) {
                            translate(left = dir * amt * size.width * v * 1.3f) { this@drawWithContent.drawContent() }
                        }
                    }
                },
        )
        if (hiding) {
            Canvas(Modifier.fillMaxSize()) {
                val v = p.value
                val r = Random(app.key.hashCode() * 7)
                val px = 4.dp.toPx() * (1f - v)
                repeat(22) { i ->
                    val ang = r.nextFloat() * 6.283f
                    val dist = size.minDimension * (0.15f + r.nextFloat() * 0.9f) * v
                    val o = Offset(center.x + cos(ang) * dist, center.y + sin(ang) * dist)
                    drawRect(if (i % 2 == 0) c1 else c2, Offset(o.x - px / 2, o.y - px / 2), Size(px, px), alpha = 1f - v)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- search + menu

@Composable
private fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    count: Int,
    st: DrawerStyle,
    mode: DrawerMode,
    actions: DrawerActions,
    onGo: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = query,
            onValueChange = onQuery,
            placeholder = {
                Text(
                    if (st.neon) "SCAN $count APPS_" else "Search $count apps",
                    style = if (st.neon) NeonType.readoutLarge else MaterialTheme.typography.bodyLarge,
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                }
            },
            singleLine = true,
            shape = st.fieldShape,
            textStyle = if (st.neon) NeonType.readoutLarge.copy(color = st.text) else MaterialTheme.typography.bodyLarge,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = st.tile,
                unfocusedContainerColor = st.card,
                cursorColor = st.accent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            modifier = Modifier
                .weight(1f)
                .then(if (st.neon) Modifier.border(1.dp, st.line, st.fieldShape) else Modifier),
        )
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Drawer options", tint = st.text)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.large) {
                DropdownMenuItem(
                    text = { Text(if (mode == DrawerMode.Groups) "Sort A to Z" else "Group by kind") },
                    onClick = { menu = false; actions.onMode(if (mode == DrawerMode.Groups) DrawerMode.AtoZ else DrawerMode.Groups) },
                )
                DropdownMenuItem(text = { Text(if (st.neon) "Vault (hidden apps)" else "Hidden apps") }, onClick = { menu = false; actions.onShowHidden() })
                DropdownMenuItem(text = { Text(if (st.neon) "Ripperdoc (settings)" else "Launcher settings") }, onClick = { menu = false; actions.onOpenSettings() })
            }
        }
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
    onHide: (() -> Unit)? = null,
    onMoveToGroup: (() -> Unit)? = null,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, shape = MaterialTheme.shapes.large) {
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
