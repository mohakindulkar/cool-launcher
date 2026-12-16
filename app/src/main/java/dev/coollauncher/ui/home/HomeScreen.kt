package dev.coollauncher.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.ClockStyle
import dev.coollauncher.data.Prefs
import dev.coollauncher.ui.clock.ClockFace
import dev.coollauncher.ui.clock.rememberNow
import dev.coollauncher.ui.components.AppIcon
import dev.coollauncher.ui.drawer.AppMenu
import dev.coollauncher.ui.shapes.IconShapes

@Composable
fun HomeContent(
    clockStyle: ClockStyle,
    onClockStyle: (ClockStyle) -> Unit,
    onClockTap: () -> Unit,
    music: @Composable () -> Unit,
    favorites: List<AppInfo>,
    themed: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onRemoveFavorite: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    onOpenDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        ClockPager(clockStyle, onClockStyle, onClockTap, Modifier.weight(1f).fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        music()
        Spacer(Modifier.height(20.dp))
        FavoritesGrid(favorites, themed, onLaunch, onRemoveFavorite, onAppInfo)
        DrawerHandle(onOpenDrawer)
    }
}

@Composable
private fun ClockPager(
    style: ClockStyle,
    onStyle: (ClockStyle) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier,
) {
    val styles = ClockStyle.entries
    val pager = rememberPagerState(initialPage = style.ordinal) { styles.size }
    val now = rememberNow()
    LaunchedEffect(style) { if (pager.currentPage != style.ordinal) pager.animateScrollToPage(style.ordinal) }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { onStyle(styles[it]) } }
    Column(modifier) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            ClockFace(
                styles[page], now,
                Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .clickable(onClickLabel = "Open alarms", onClick = onTap),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            styles.indices.forEach { i ->
                val active = pager.currentPage == i
                val w by animateDpAsState(if (active) 22.dp else 6.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "dot")
                Box(
                    Modifier.size(width = w, height = 6.dp).background(
                        if (active) MaterialTheme.colorScheme.primaryFixed else MaterialTheme.colorScheme.primaryFixed.copy(alpha = 0.4f),
                        CircleShape,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoritesGrid(
    favorites: List<AppInfo>,
    themed: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onRemove: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
) {
    if (favorites.isEmpty()) {
        Text(
            "Long-press any app in the drawer and choose Add to home.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large)
                .padding(16.dp),
        )
        return
    }
    val perRow = Prefs.MAX_FAVORITES / 2
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        favorites.chunked(perRow).forEachIndexed { row, apps ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                apps.forEachIndexed { col, app ->
                    var menu by remember { mutableStateOf(false) }
                    var bounds by remember { mutableStateOf<Rect?>(null) }
                    val shape = IconShapes.cycle[(row * perRow + col) % IconShapes.cycle.size]
                    Box {
                        AppIcon(
                            app, shape, 60.dp, themed,
                            Modifier
                                .onGloballyPositioned { bounds = it.boundsInRoot() }
                                .combinedClickable(
                                    onClickLabel = "Open",
                                    onLongClickLabel = "More options",
                                    onLongClick = { menu = true },
                                    onClick = { onLaunch(app, bounds) },
                                )
                                .semantics { contentDescription = app.label },
                        )
                        AppMenu(
                            expanded = menu,
                            onDismiss = { menu = false },
                            isFavorite = true,
                            onToggleFavorite = { onRemove(app) },
                            onAppInfo = { onAppInfo(app) },
                            onUninstall = null,
                        )
                    }
                }
                // Keep a short last row left-aligned instead of spreading it out.
                repeat(perRow - apps.size) { Spacer(Modifier.width(60.dp)) }
            }
        }
    }
}

@Composable
private fun DrawerHandle(onOpen: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(CircleShape)
            .clickable(onClickLabel = "Open all apps", onClick = onOpen)
            .semantics { contentDescription = "All apps" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(width = 40.dp, height = 5.dp).background(MaterialTheme.colorScheme.primaryFixed.copy(alpha = 0.7f), CircleShape))
    }
}
