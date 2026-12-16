package dev.coollauncher.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import dev.coollauncher.ui.gestures.LongPressLedger
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith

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
    ledger: LongPressLedger,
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
        ClockArea(clockStyle, onClockStyle, onClockTap, Modifier.weight(1f).fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        music()
        Spacer(Modifier.height(20.dp))
        FavoritesGrid(favorites, themed, onLaunch, onRemoveFavorite, onAppInfo, ledger)
        DrawerHandle(onOpenDrawer)
    }
}

/**
 * The clock face. Tap for alarms; double-tap to switch to the next face, which springs in
 * from below while the old one shrinks away.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClockArea(style: ClockStyle, onStyle: (ClockStyle) -> Unit, onTap: () -> Unit, modifier: Modifier) {
    val now = rememberNow()
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    AnimatedContent(
        targetState = style,
        transitionSpec = {
            (scaleIn(spatial, initialScale = 0.85f) + fadeIn(effects)) togetherWith
                (scaleOut(spatial, targetScale = 1.08f) + fadeOut(effects))
        },
        label = "clockFace",
        modifier = modifier
            // A single tap does nothing (it kept opening the Clock app by accident);
            // double-tap flips through the faces.
            .pointerInput(style) {
                detectTapGestures(onDoubleTap = { onStyle(ClockStyle.entries[(style.ordinal + 1) % ClockStyle.entries.size]) })
            },
    ) { face ->
        ClockFace(face, now, Modifier.fillMaxSize())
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
    ledger: LongPressLedger,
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
                                    onLongClick = { ledger.childHandled(); menu = true },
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
