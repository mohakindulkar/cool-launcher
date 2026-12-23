package dev.coollauncher.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.data.AppGroups
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.gestures.DrawerPullState
import dev.coollauncher.ui.gestures.LongPressLedger
import dev.coollauncher.ui.gestures.emptySpaceLongPress
import dev.coollauncher.ui.neon.City
import dev.coollauncher.ui.neon.Glitch
import dev.coollauncher.ui.neon.HexSpinner
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonButton
import dev.coollauncher.ui.neon.NeonColors
import dev.coollauncher.ui.neon.NeonType
import dev.coollauncher.ui.neon.chamfer
import dev.coollauncher.ui.neon.hexPath
import dev.coollauncher.ui.neon.sign
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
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
    val onOpenSettings: () -> Unit = {},
)

/** Groups longer than this fold, with a "+12" sign in the last place. */
private const val FOLD = 8

/** A group's colour: fixed by its place in the built-in order, or by its name once renamed. */
fun NeonColors.groupSign(name: String): Color {
    val i = AppGroups.order.indexOf(name)
    return sign(if (i >= 0) i else name.hashCode())
}

/** The second name on a built-in group's sign. Half the signs in this town are in two languages. */
private val KANJI = mapOf(
    AppGroups.CHAT to "通信", AppGroups.SOCIAL to "社交", AppGroups.MUSIC to "音楽", AppGroups.VIDEO to "映像", AppGroups.PHOTOS to "写真",
    AppGroups.GAMES to "遊戯", AppGroups.WORK to "仕事", AppGroups.MONEY to "金融", AppGroups.SHOPPING to "市場", AppGroups.TRAVEL to "地図",
    AppGroups.READING to "新聞", AppGroups.HEALTH to "健康", AppGroups.GOOGLE to "検索", AppGroups.SYSTEM to "制御", AppGroups.OTHER to "雑多",
)

/** One stop on the scrub strip: where it is in the grid, and how it's labelled. */
private class Stop(val label: String, val color: Color, val index: Int)

/** What the grid shows, flattened, so the scrub strip knows every position. */
private sealed interface Cell {
    val key: String
    class Header(val title: String, val count: Int, val color: Color, val open: Boolean, val foldable: Boolean) : Cell {
        override val key get() = "h:$title"
    }
    /** [mark] is set on the first app of each letter in A to Z. */
    class App(val app: AppInfo, val color: Color, scope: String, val mark: Char? = null) : Cell { override val key = "$scope:${app.key}" }
    class More(val group: String, val count: Int, val color: Color) : Cell { override val key get() = "m:$group" }
}

/**
 * Every app, as a street of shop signs. Each group hangs its own colour out, so you find the
 * right one by colour before you read it, and nothing is hidden behind a second tap unless a
 * group is long. Search and the scrub strip sit at the bottom, where your thumb is.
 */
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
    mono: Boolean = false,
    pullState: DrawerPullState? = null,
) {
    val c = LocalNeon.current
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
    var open by remember { mutableStateOf(emptySet<String>()) }

    // Which group each app belongs to, so its sign keeps that colour in search and A to Z too.
    val colorOf = remember(groups, c) {
        buildMap { groups.forEach { g -> val col = c.groupSign(g.name); g.apps.forEach { put(it.key, col) } } }
    }
    val cells = remember(searching, results, apps, groups, mode, pinned, open, c) {
        buildList<Cell> {
            when {
                searching -> results.forEach { add(Cell.App(it, colorOf[it.key] ?: c.accent, "s")) }
                mode == DrawerMode.AtoZ -> apps
                    .groupBy { it.label.firstOrNull()?.uppercaseChar()?.takeIf { ch -> ch.isLetter() } ?: '#' }
                    .toSortedMap()
                    .forEach { (letter, list) ->
                        list.forEachIndexed { i, app -> add(Cell.App(app, colorOf[app.key] ?: c.accent, "a", letter.takeIf { i == 0 })) }
                    }
                else -> {
                    pinned.take(4).forEach { add(Cell.App(it, c.accent, "p")) }
                    groups.forEach { g ->
                        val col = c.groupSign(g.name)
                        val foldable = g.apps.size > FOLD
                        val isOpen = !foldable || g.name in open
                        add(Cell.Header(g.name, g.apps.size, col, open = isOpen, foldable = foldable))
                        (if (isOpen) g.apps else g.apps.take(FOLD - 1)).forEach { add(Cell.App(it, col, g.name)) }
                        if (!isOpen) add(Cell.More(g.name, g.apps.size - (FOLD - 1), col))
                    }
                }
            }
        }
    }
    val stops = remember(cells) {
        cells.mapIndexedNotNull { i, cell ->
            when (cell) {
                is Cell.Header -> Stop(cell.title, cell.color, i)
                is Cell.App -> cell.mark?.let { Stop(it.toString(), c.accent, i) }
                else -> null
            }
        }
    }

    // Pull-to-close is handled by the parent (see drawerPull); the grid only reports whether it's at the top.
    val browse = rememberLazyGridState()
    val found = rememberLazyGridState()
    val grid = if (searching) found else browse
    LaunchedEffect(query) { found.scrollToItem(0) }
    SideEffect { pullState?.atTop = { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0 } }
    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    val items = ItemActions(actions, favoriteKeys, ledger, hiding, mono,
        hide = { app -> hiding = hiding + app.key },
        hidden = { app -> actions.onHide(app); hiding = hiding - app.key },
    )

    Column(
        modifier
            .fillMaxSize()
            .background(c.bg)
            // The same street, seen from under the signs: the painted city, nearly out.
            .drawBehind {
                val art = City.cached ?: return@drawBehind
                drawImage(art.back, dstSize = IntSize((size.width * 1.2f).toInt(), size.height.toInt()), dstOffset = IntOffset((-size.width * 0.1f).toInt(), 0), alpha = 0.20f)
            }
            .statusBarsPadding().navigationBarsPadding().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().emptySpaceLongPress(ledger, onLongPress = actions.onShowHidden)) {
            when {
                loading && apps.isEmpty() -> HexSpinner(Modifier.align(Alignment.Center).size(56.dp))
                searching && results.isEmpty() -> NoMatches(query, actions.onSearchStore, Modifier.align(Alignment.Center))
                else -> AppGrid(cells, grid, items, best = if (searching) results.firstOrNull()?.key else null,
                    onToggle = { g -> open = if (g in open) open - g else open + g })
            }
        }
        if (!searching && stops.size > 1) ScrubStrip(stops, browse, letters = mode == DrawerMode.AtoZ)
        SearchBar(query, { query = it }, apps.size, mode, actions, onGo = {
            results.firstOrNull()?.let { actions.onLaunch(it, null); focus.clearFocus() }
        })
    }
}

private class ItemActions(
    val actions: DrawerActions,
    val favoriteKeys: Set<String>,
    val ledger: LongPressLedger,
    val hiding: Set<String>,
    val mono: Boolean,
    val hide: (AppInfo) -> Unit,
    val hidden: (AppInfo) -> Unit,
)

@Composable
private fun AppGrid(cells: List<Cell>, state: LazyGridState, a: ItemActions, best: String?, onToggle: (String) -> Unit) {
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(
            cells,
            key = { _, cell -> cell.key },
            span = { _, cell -> GridItemSpan(if (cell is Cell.Header) maxLineSpan else 1) },
            contentType = { _, cell -> cell::class },
        ) { _, cell ->
            when (cell) {
                is Cell.Header -> ShopSign(cell, a, onToggle)
                is Cell.App -> DrawerItem(cell.app, cell.color, a, Modifier.animateItem(), best = cell.app.key == best, mark = cell.mark)
                is Cell.More -> MoreItem(cell) { onToggle(cell.group) }
            }
        }
    }
}

/**
 * A group's sign: a plate in the group's colour with its name cut out of it, and a tube that
 * runs on to the far wall. Tap folds or unfolds long groups; hold to rename.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShopSign(cell: Cell.Header, a: ItemActions, onToggle: (String) -> Unit) {
    val c = LocalNeon.current
    val haptics = LocalHapticFeedback.current
    Glitch(trigger = cell.open, durationMs = 260) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = null, indication = null,
                    onClickLabel = if (!cell.foldable) null else if (cell.open) "Fold" else "Show all",
                    onLongClickLabel = "Rename group",
                    onLongClick = { a.ledger.childHandled(); haptics.performHapticFeedback(HapticFeedbackType.LongPress); a.actions.onRenameGroup(cell.title) },
                    onClick = { if (cell.foldable) onToggle(cell.title) },
                )
                // The sign throws its light down over its own apps.
                .drawBehind {
                    val r = size.width * 0.75f
                    val at = Offset(36.dp.toPx(), size.height * 0.6f)
                    drawRect(Brush.radialGradient(listOf(cell.color.copy(alpha = 0.17f * c.bloom), Color.Transparent), at, r),
                        Offset(-12.dp.toPx(), at.y), Size(size.width + 24.dp.toPx(), r))
                }
                .padding(start = 6.dp, end = 6.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.widthIn(max = 240.dp).clip(chamfer(8.dp)).background(cell.color).padding(horizontal = 12.dp, vertical = 3.dp)) {
                Text(cell.title, style = NeonType.title.copy(fontSize = 18.sp, lineHeight = 24.sp), color = c.bg, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            }
            KANJI[cell.title]?.let {
                Box(Modifier.border(1.5.dp, cell.color, chamfer(0.dp)).padding(horizontal = 8.dp, vertical = 3.dp).clearAndSetSemantics {}) {
                    Text(it, style = NeonType.label.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold), color = cell.color, maxLines = 1)
                }
            }
            Box(Modifier.weight(1f).height(2.dp).background(cell.color.copy(alpha = 0.55f)))
            Text(
                if (cell.foldable && cell.open) "Fold" else cell.count.toString(),
                style = NeonType.label.copy(fontSize = 15.sp), color = cell.color, modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerItem(app: AppInfo, color: Color, a: ItemActions, modifier: Modifier = Modifier, best: Boolean = false, mark: Char? = null) {
    val c = LocalNeon.current
    var menu by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(chamfer(10.dp))
                // The one the keyboard's Go key opens.
                .then(if (best) Modifier.background(c.panelHi).border(1.dp, color, chamfer(10.dp)) else Modifier)
                .combinedClickable(
                    onClickLabel = "Open",
                    onLongClickLabel = "More options",
                    onLongClick = { a.ledger.childHandled(); menu = true },
                    onClick = { a.actions.onLaunch(app, bounds) },
                )
                .padding(vertical = 8.dp, horizontal = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HidingIcon(app, a.mono, color, app.key in a.hiding, onDone = { a.hidden(app) },
                Modifier.size(54.dp).onGloballyPositioned { bounds = it.boundsInRoot() })
            Spacer(Modifier.height(5.dp))
            Text(app.label, style = NeonType.label.copy(fontWeight = FontWeight.Medium), color = c.text, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        if (mark != null) Text(mark.toString(), style = NeonType.title.copy(fontSize = 17.sp, lineHeight = 18.sp), color = c.accent,
            modifier = Modifier.padding(start = 5.dp, top = 4.dp))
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

@Composable
private fun MoreItem(cell: Cell.More, onOpen: () -> Unit) {
    val c = LocalNeon.current
    Column(
        Modifier.fillMaxWidth().clip(chamfer(10.dp)).clickable(onClickLabel = "Show all of ${cell.group}", onClick = onOpen).padding(vertical = 8.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawPath(hexPath(size, 1.dp.toPx()), cell.color) }
            Text("+${cell.count}", style = NeonType.title.copy(fontSize = 17.sp), color = c.bg)
        }
        Spacer(Modifier.height(5.dp))
        Text("Show all", style = NeonType.label.copy(fontWeight = FontWeight.Medium), color = cell.color, maxLines = 1)
    }
}

// ---------------------------------------------------------------- scrub strip

/**
 * The whole drawer in one thumb's width. Slide along it to fly to a group (or a letter in
 * A to Z); a sign pops up above your thumb with the name, and each stop ticks.
 */
@Composable
private fun ScrubStrip(stops: List<Stop>, grid: LazyGridState, letters: Boolean) {
    val c = LocalNeon.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val measurer = rememberTextMeasurer()
    val live by rememberUpdatedState(stops)
    var held by remember { mutableStateOf<Int?>(null) }
    val here by remember(stops) { derivedStateOf { stops.indexOfLast { it.index <= grid.firstVisibleItemIndex }.coerceAtLeast(0) } }
    val active = (held ?: here).coerceIn(stops.indices)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val w = constraints.maxWidth.toFloat()
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(38.dp)
                .semantics { contentDescription = if (letters) "Slide to jump to a letter" else "Slide to jump to a group" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun go(x: Float) {
                            val i = (x / size.width * live.size).toInt().coerceIn(live.indices)
                            if (i != held) {
                                held = i
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                                scope.launch { grid.scrollToItem(live[i].index) }
                            }
                        }
                        try {
                            go(down.position.x)
                            down.consume()
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                go(ch.position.x)
                                ch.consume()
                            }
                        } finally { held = null }
                    }
                },
        ) {
            val step = size.width / stops.size
            stops.forEachIndexed { i, stop ->
                val on = i == active
                if (letters) {
                    val t = measurer.measure(stop.label, NeonType.title.copy(fontSize = if (on) 20.sp else 13.sp, color = if (on) c.accent else c.dim))
                    drawText(t, topLeft = Offset(step * (i + 0.5f) - t.size.width / 2f, (size.height - t.size.height) / 2))
                } else {
                    val bh = (if (on) 18.dp else 6.dp).toPx()
                    drawRect(stop.color.copy(alpha = if (on) 1f else 0.7f), Offset(step * i + 2.dp.toPx(), (size.height - bh) / 2), Size(step - 4.dp.toPx(), bh))
                }
            }
        }
        held?.let { i ->
            val stop = stops[i.coerceIn(stops.indices)]
            var tag by remember { mutableStateOf(0) }
            Box(
                Modifier
                    .onGloballyPositioned { tag = it.size.width }
                    .offset {
                        val x = w / stops.size * (i + 0.5f) - tag / 2f
                        IntOffset(x.coerceIn(0f, (w - tag).coerceAtLeast(0f)).roundToInt(), (-58).dp.roundToPx())
                    }
                    .clip(chamfer(10.dp)).background(stop.color).padding(horizontal = 18.dp, vertical = 8.dp),
            ) { Text(stop.label, style = NeonType.title, color = c.bg, maxLines = 1) }
        }
    }
}

// ---------------------------------------------------------------- hiding

/**
 * The app's icon. When it is hidden it "derezzes": horizontal slices tear sideways and fade
 * while a spray of square pixels flies out, then [onDone] removes it from the drawer.
 */
@Composable
private fun HidingIcon(app: AppInfo, mono: Boolean, tint: Color, hiding: Boolean, onDone: () -> Unit, modifier: Modifier) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(hiding) {
        if (hiding) {
            p.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
            onDone()
        }
    }
    val c2 = LocalNeon.current.text
    Box(modifier, contentAlignment = Alignment.Center) {
        NativeIcon(
            app, mono, tint = tint, modifier =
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
                    drawRect(if (i % 2 == 0) tint else c2, Offset(o.x - px / 2, o.y - px / 2), Size(px, px), alpha = 1f - v)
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
    mode: DrawerMode,
    actions: DrawerActions,
    onGo: () -> Unit,
) {
    val c = LocalNeon.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = query,
            onValueChange = onQuery,
            placeholder = { Text("Search $count apps", style = NeonType.label.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") }
            },
            singleLine = true,
            shape = chamfer(12.dp),
            textStyle = NeonType.label.copy(fontSize = 17.sp, color = c.text),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = c.panelHi,
                unfocusedContainerColor = c.panelHi,
                focusedLeadingIconColor = c.accent,
                unfocusedLeadingIconColor = c.accent,
                focusedPlaceholderColor = c.dim,
                unfocusedPlaceholderColor = c.dim,
                cursorColor = c.accent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Drawer options", tint = c.text)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.large) {
                DropdownMenuItem(
                    text = { Text(if (mode == DrawerMode.Groups) "Sort A to Z" else "Group by kind") },
                    onClick = { menu = false; actions.onMode(if (mode == DrawerMode.Groups) DrawerMode.AtoZ else DrawerMode.Groups) },
                )
                DropdownMenuItem(text = { Text("Vault (hidden apps)") }, onClick = { menu = false; actions.onShowHidden() })
                DropdownMenuItem(text = { Text("Ripperdoc (settings)") }, onClick = { menu = false; actions.onOpenSettings() })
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
        Text("No apps match “${query.trim()}”", style = MaterialTheme.typography.titleMedium, color = LocalNeon.current.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        NeonButton(Modifier, onClick = { onSearchStore(query.trim()) }, label = "Search the Play Store", filled = true) {
            Text("Search the Play Store", style = NeonType.label.copy(fontSize = 16.sp), color = it, modifier = Modifier.padding(horizontal = 20.dp))
        }
    }
}
