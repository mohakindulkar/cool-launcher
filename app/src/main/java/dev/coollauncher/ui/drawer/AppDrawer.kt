package dev.coollauncher.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shop
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.data.AppGroups
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.data.Person
import dev.coollauncher.data.Search
import dev.coollauncher.ui.components.LocalWaiting
import dev.coollauncher.ui.components.id
import dev.coollauncher.ui.components.waitingDot
import dev.coollauncher.ui.gestures.DrawerPullState
import dev.coollauncher.ui.gestures.LongPressLedger
import dev.coollauncher.ui.gestures.emptySpaceLongPress
import dev.coollauncher.ui.neon.City
import dev.coollauncher.ui.neon.Glitch
import dev.coollauncher.ui.neon.HexSpinner
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonColors
import dev.coollauncher.ui.neon.NeonType
import dev.coollauncher.ui.neon.chamfer
import dev.coollauncher.ui.neon.hexPath
import dev.coollauncher.ui.neon.sign
import kotlinx.coroutines.delay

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
    val onSearchWeb: (String) -> Unit = {},
    val onCopy: (String) -> Unit = {},
    val people: suspend (String) -> List<Person> = { emptyList() },
    val onCall: (Person) -> Unit = {},
    val onText: (Person) -> Unit = {},
    /** Offered while contact search has never been answered; null afterwards. */
    val onOfferContacts: (() -> Unit)? = null,
)

/** Groups longer than this fold, with a "+12" sign in the last place. */
private const val FOLD = 8

/** A group's colour: fixed by its place in the built-in order, or by its name once renamed. */
fun NeonColors.groupSign(name: String): Color {
    val i = AppGroups.order.indexOf(name)
    return sign(if (i >= 0) i else name.hashCode())
}

/** The second name on a built-in group's sign. Half the signs in this town are in two languages. */
internal val KANJI = mapOf(
    AppGroups.CHAT to "通信", AppGroups.SOCIAL to "社交", AppGroups.MUSIC to "音楽", AppGroups.VIDEO to "映像", AppGroups.PHOTOS to "写真",
    AppGroups.GAMES to "遊戯", AppGroups.WORK to "仕事", AppGroups.MONEY to "金融", AppGroups.SHOPPING to "市場", AppGroups.TRAVEL to "地図",
    AppGroups.READING to "新聞", AppGroups.HEALTH to "健康", AppGroups.GOOGLE to "検索", AppGroups.SYSTEM to "制御", AppGroups.OTHER to "雑多",
)

/** One stop on the scrub strip: where it is in the grid, and how it's labelled. */
internal class Stop(val label: String, val color: Color, val index: Int)

/** What the grid shows, flattened, so the scrub strip knows every position. */
private sealed interface Cell {
    val key: String
    class Header(val title: String, val count: Int, val color: Color, val open: Boolean, val foldable: Boolean) : Cell {
        override val key get() = "h:$title"
    }
    /** [mark] is set on the first app of each letter in A to Z. */
    class App(val app: AppInfo, val color: Color, scope: String, val mark: Char? = null) : Cell { override val key = "$scope:${app.key}" }
    /** [apps] are the ones folded away. */
    class More(val group: String, val count: Int, val color: Color, val apps: List<AppInfo>) : Cell { override val key get() = "m:$group" }
    /** A group as a card, and the home screen's apps as one. */
    class Card(val group: AppGroup, val color: Color) : Cell { override val key get() = "g:${group.name}" }
    class Dock(val apps: List<AppInfo>) : Cell { override val key get() = "dock" }
    /** A line that isn't an app: a sum's answer, or somewhere else to look. */
    class Line(override val key: String, val icon: ImageVector, val title: String, val note: String?, val onClick: () -> Unit) : Cell
    class Human(val person: Person) : Cell { override val key get() = "c:${person.name}:${person.number}" }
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
        if (query.isBlank()) apps else Search.apps(apps, query)
    }
    val sum = remember(query) { Search.answer(query) }
    var people by remember { mutableStateOf(emptyList<Person>()) }
    LaunchedEffect(query, actions.onOfferContacts == null) {
        if (query.isBlank()) { people = emptyList(); return@LaunchedEffect }
        delay(120) // wait for a pause in the typing
        people = actions.people(query)
    }
    val focus = LocalFocusManager.current
    val ledger = remember { LongPressLedger() }
    var hiding by remember { mutableStateOf(emptySet<String>()) }
    var open by remember { mutableStateOf(emptySet<String>()) }

    // Which group each app belongs to, so its sign keeps that colour in search and A to Z too.
    val colorOf = remember(groups, c) {
        buildMap { groups.forEach { g -> val col = c.groupSign(g.name); g.apps.forEach { put(it.key, col) } } }
    }
    val cells = remember(searching, results, apps, groups, mode, pinned, open, c, sum, people, actions) {
        buildList<Cell> {
            when {
                searching -> {
                    val q = query.trim()
                    if (sum != null) add(Cell.Line("sum", Icons.Rounded.Calculate, "= $sum", "Tap to copy") { actions.onCopy(sum) })
                    results.forEach { add(Cell.App(it, colorOf[it.key] ?: c.accent, "s")) }
                    people.forEach { add(Cell.Human(it)) }
                    if (sum == null && q.length >= 2) actions.onOfferContacts?.let { add(Cell.Line("ask", Icons.Rounded.Contacts, "Search your contacts too", "Android will ask. They never leave the phone.", it)) }
                    add(Cell.Line("web", Icons.Rounded.Public, "Search the web", "“$q”") { actions.onSearchWeb(q) })
                    if (results.isEmpty() && sum == null) add(Cell.Line("store", Icons.Rounded.Shop, "Search the Play Store", "No installed app matches “$q”") { actions.onSearchStore(q) })
                }
                mode == DrawerMode.AtoZ -> apps
                    .groupBy { it.label.firstOrNull()?.uppercaseChar()?.takeIf { ch -> ch.isLetter() } ?: '#' }
                    .toSortedMap()
                    .forEach { (letter, list) ->
                        list.forEachIndexed { i, app -> add(Cell.App(app, colorOf[app.key] ?: c.accent, "a", letter.takeIf { i == 0 })) }
                    }
                mode == DrawerMode.Cards -> {
                    if (pinned.isNotEmpty()) add(Cell.Dock(pinned.take(4)))
                    groups.forEach { add(Cell.Card(it, c.groupSign(it.name))) }
                }
                else -> {
                    pinned.take(4).forEach { add(Cell.App(it, c.accent, "p")) }
                    groups.forEach { g ->
                        val col = c.groupSign(g.name)
                        val foldable = g.apps.size > FOLD
                        val isOpen = !foldable || g.name in open
                        add(Cell.Header(g.name, g.apps.size, col, open = isOpen, foldable = foldable))
                        (if (isOpen) g.apps else g.apps.take(FOLD - 1)).forEach { add(Cell.App(it, col, g.name)) }
                        if (!isOpen) add(Cell.More(g.name, g.apps.size - (FOLD - 1), col, g.apps.drop(FOLD - 1)))
                    }
                }
            }
        }
    }
    val stops = remember(cells) {
        cells.mapIndexedNotNull { i, cell ->
            when (cell) {
                is Cell.Header -> Stop(cell.title, cell.color, i)
                is Cell.Card -> Stop(cell.group.name, cell.color, i)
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
    // The group standing open over its card, if any, and where that card is.
    var opened by remember { mutableStateOf<Pair<String, Rect?>?>(null) }
    val shown = opened?.let { (name, _) -> groups.firstOrNull { it.name == name } }.takeIf { mode == DrawerMode.Cards && !searching }
    SideEffect {
        pullState?.atTop = { grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0 }
        pullState?.blocked = shown != null
        pullState?.fresh = { query.isEmpty() && open.isEmpty() && opened == null && browse.firstVisibleItemIndex == 0 && browse.firstVisibleItemScrollOffset == 0 }
    }
    DisposableEffect(pullState) { onDispose { pullState?.blocked = false } }
    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    val items = ItemActions(actions, favoriteKeys, ledger, hiding, mono,
        hide = { app -> hiding = hiding + app.key },
        hidden = { app -> actions.onHide(app); hiding = hiding - app.key },
    )

    Box(modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            // The same street, seen from under the signs: the painted city, nearly out.
            .drawBehind {
                val art = City.cached ?: return@drawBehind
                drawImage(art.layers.back, dstSize = IntSize((size.width * 1.2f).toInt(), size.height.toInt()), dstOffset = IntOffset((-size.width * 0.1f).toInt(), 0), alpha = 0.20f)
            }
            .statusBarsPadding().navigationBarsPadding().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth().emptySpaceLongPress(ledger, onLongPress = actions.onShowHidden)) {
            when {
                loading && apps.isEmpty() -> HexSpinner(Modifier.align(Alignment.Center).size(56.dp))
                else -> AppGrid(cells, grid, items, best = if (searching && sum == null) results.firstOrNull()?.key else null,
                    onToggle = { g -> open = if (g in open) open - g else open + g },
                    onOpen = { g, from -> focus.clearFocus(); opened = g to from })
            }
        }
        if (!searching && stops.size > 1) ScrubStrip(stops, browse, letters = mode == DrawerMode.AtoZ)
        SearchBar(query, { query = it }, mode, actions, onGo = {
            // The sum if there is one, else the best app, person, or the web.
            val app = results.firstOrNull()
            when {
                sum != null -> actions.onCopy(sum)
                app != null -> { actions.onLaunch(app, null); focus.clearFocus() }
                people.isNotEmpty() -> actions.onCall(people.first())
                query.isNotBlank() -> actions.onSearchWeb(query.trim())
            }
        })
    }
    if (shown != null) key(shown.name) { OpenGroup(shown, c.groupSign(shown.name), opened?.second, items) { opened = null } }
    }
}

internal class ItemActions(
    val actions: DrawerActions,
    val favoriteKeys: Set<String>,
    val ledger: LongPressLedger,
    val hiding: Set<String>,
    val mono: Boolean,
    val hide: (AppInfo) -> Unit,
    val hidden: (AppInfo) -> Unit,
)

@Composable
private fun AppGrid(cells: List<Cell>, state: LazyGridState, a: ItemActions, best: String?, onToggle: (String) -> Unit, onOpen: (String, Rect?) -> Unit) {
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(
            cells,
            key = { _, cell -> cell.key },
            span = { _, cell -> GridItemSpan(when (cell) { is Cell.App, is Cell.More -> 1; is Cell.Card -> 2; else -> maxLineSpan }) },
            contentType = { _, cell -> cell::class },
        ) { _, cell ->
            when (cell) {
                is Cell.Header -> ShopSign(cell, a, onToggle)
                is Cell.Card -> GroupCard(cell.group, cell.color, a, Modifier.animateItem()) { onOpen(cell.group.name, it) }
                is Cell.Dock -> DockCard(cell.apps, a)
                is Cell.App -> DrawerItem(cell.app, cell.color, a, Modifier.animateItem(), best = cell.app.key == best, mark = cell.mark)
                is Cell.More -> MoreItem(cell) { onToggle(cell.group) }
                is Cell.Line -> FoundRow(cell.icon, cell.title, cell.note, cell.onClick)
                is Cell.Human -> FoundRow(Icons.Rounded.Call, cell.person.name, cell.person.number, { a.actions.onCall(cell.person) }) {
                    IconButton(onClick = { a.actions.onText(cell.person) }) { Icon(Icons.Rounded.Sms, contentDescription = "Message ${cell.person.name}", tint = LocalNeon.current.accent) }
                }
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
    Glitch(trigger = cell.open, durationMs = 260) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    interactionSource = null, indication = null,
                    onClickLabel = if (!cell.foldable) null else if (cell.open) "Fold" else "Show all",
                    onLongClickLabel = "Rename group",
                    onLongClick = { a.ledger.childHandled(); a.actions.onRenameGroup(cell.title) },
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
internal fun DrawerItem(app: AppInfo, color: Color, a: ItemActions, modifier: Modifier = Modifier, best: Boolean = false, mark: Char? = null, label: Boolean = true) {
    val c = LocalNeon.current
    val menu = rememberAppMenu(app)
    val waiting = app.id in LocalWaiting.current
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
                    onLongClick = { a.ledger.childHandled(); menu.open() },
                    onClick = { a.actions.onLaunch(app, bounds) },
                )
                .then(if (waiting) Modifier.semantics { stateDescription = "Notification waiting" } else Modifier)
                .then(if (label) Modifier else Modifier.semantics { contentDescription = app.label })
                .padding(vertical = 8.dp, horizontal = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HidingIcon(app, a.mono, color, app.key in a.hiding, onDone = { a.hidden(app) },
                Modifier.size(54.dp).waitingDot(waiting, c.accent, c.bg).onGloballyPositioned { bounds = it.boundsInRoot() })
            if (label) Spacer(Modifier.height(5.dp))
            if (label) Text(app.label, style = NeonType.label.copy(fontWeight = FontWeight.Medium), color = c.text, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        if (mark != null) Text(mark.toString(), style = NeonType.title.copy(fontSize = 17.sp, lineHeight = 18.sp), color = c.accent,
            modifier = Modifier.padding(start = 5.dp, top = 4.dp))
        AppMenu(
            state = menu,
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
        val waiting = LocalWaiting.current
        Box(Modifier.size(54.dp).waitingDot(cell.apps.any { it.id in waiting }, c.accent, c.bg), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawPath(hexPath(size, 1.dp.toPx()), cell.color) }
            Text("+${cell.count}", style = NeonType.title.copy(fontSize = 17.sp), color = c.bg)
        }
        Spacer(Modifier.height(5.dp))
        Text("Show all", style = NeonType.label.copy(fontWeight = FontWeight.Medium), color = cell.color, maxLines = 1)
    }
}

// ---------------------------------------------------------------- scrub strip
