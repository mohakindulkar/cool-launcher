package dev.coollauncher.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.ui.components.LocalWaiting
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.components.id
import dev.coollauncher.ui.components.waitingDot
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonType
import dev.coollauncher.ui.neon.chamfer
import dev.coollauncher.ui.neon.neonTear
import kotlinx.coroutines.launch

/** A shopfront: a lit tube along the top in the group's colour, its light falling on a dark window. */
@Composable
private fun Modifier.shopfront(color: Color, cut: Int): Modifier {
    val c = LocalNeon.current
    val shape = chamfer(cut.dp)
    return clip(shape).drawWithCache {
        val light = Brush.radialGradient(listOf(color.copy(alpha = 0.20f * c.bloom), Color.Transparent), Offset(size.width * 0.2f, 0f), size.width * 1.1f)
        val tube = Size(size.width, 4.dp.toPx())
        onDrawBehind {
            drawRect(c.panel)
            drawRect(light)
            drawRect(color, size = tube)
        }
    }.border(1.2.dp, color.copy(alpha = 0.42f), shape)
}

/** The group's name, cut out of a plate that hangs from the tube. */
@Composable
private fun Plate(name: String, color: Color, big: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.clip(CutCornerShape(bottomEnd = 10.dp)).background(color).padding(start = 12.dp, end = 15.dp, top = if (big) 7.dp else 4.dp, bottom = 5.dp)) {
        Text(name, style = NeonType.title.copy(fontSize = if (big) 24.sp else 17.sp, lineHeight = if (big) 30.sp else 22.sp), color = LocalNeon.current.bg,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
    }
}

/** The apps you keep on home, across the top. */
@Composable
internal fun DockCard(apps: List<AppInfo>, a: ItemActions) {
    val c = LocalNeon.current
    Row(Modifier.padding(5.dp).fillMaxWidth().shopfront(c.accent, 14).padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)) {
        for (i in 0..3) Box(Modifier.weight(1f)) { apps.getOrNull(i)?.let { DrawerItem(it, c.accent, a, label = false) } }
    }
}

/**
 * One group: its first three apps to tap straight away, and the rest as small signs in the last place.
 * Tap the plate or the small signs to open all of it; hold the plate to rename.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupCard(group: AppGroup, color: Color, a: ItemActions, modifier: Modifier = Modifier, onOpen: (Rect?) -> Unit) {
    // Read only when the card is tapped, so scrolling doesn't have to keep it up to date.
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val open = { onOpen(at[0]?.takeIf { it.isAttached }?.boundsInRoot()) }
    val apps = group.apps
    Column(modifier.padding(5.dp).fillMaxWidth().onPlaced { at[0] = it }.shopfront(color, 14)) {
        Row(
            Modifier.fillMaxWidth().combinedClickable(
                interactionSource = null, indication = null,
                onClickLabel = "Show all", onLongClickLabel = "Rename group",
                onLongClick = { a.ledger.childHandled(); a.actions.onRenameGroup(group.name) }, onClick = open,
            ),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Plate(group.name, color, big = false, Modifier.weight(1f, fill = false))
            Text(apps.size.toString(), style = NeonType.label.copy(fontSize = 15.sp), color = color, modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp))
        }
        Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp)) {
            for (row in 0..1) Row(Modifier.fillMaxWidth().height(CELL)) {
                for (i in row * 2..row * 2 + 1) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (i == 3 && apps.size > 4) Rest(group.name, apps.drop(3), color, a, open)
                    else apps.getOrNull(i)?.let { DrawerItem(it, color, a, label = false) }
                }
            }
        }
    }
}

private val CELL = 74.dp

/** The apps that don't fit, small. The fourth place counts whatever is still left over. */
@Composable
private fun Rest(group: String, apps: List<AppInfo>, color: Color, a: ItemActions, onOpen: () -> Unit) {
    val c = LocalNeon.current
    val waiting = LocalWaiting.current
    Column(
        Modifier.size(60.dp).waitingDot(apps.any { it.id in waiting }, c.accent, c.bg).clip(chamfer(10.dp)).background(c.panelHi)
            .clickable(onClickLabel = "Show all of $group", onClick = onOpen).padding(5.dp)
            .clearAndSetSemantics { contentDescription = "${apps.size} more" },
    ) {
        for (row in 0..1) Row(Modifier.weight(1f)) {
            for (i in row * 2..row * 2 + 1) Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (i == 3 && apps.size > 4) Text("+${apps.size - 3}", style = NeonType.title.copy(fontSize = 12.sp, lineHeight = 14.sp), color = color, maxLines = 1)
                else apps.getOrNull(i)?.let { NativeIcon(it, a.mono, Modifier.size(21.dp), color) }
            }
        }
    }
}

/** A whole group, torn open out of the card you tapped. */
@Composable
internal fun OpenGroup(group: AppGroup, color: Color, from: Rect?, a: ItemActions, onClose: () -> Unit) {
    val c = LocalNeon.current
    val p = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { p.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 520f)) }
    val close: () -> Unit = { scope.launch { p.animateTo(0f, tween(150)); onClose() } }
    BackHandler(onBack = close)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        Box(
            Modifier.fillMaxSize().drawBehind { drawRect(c.bg, alpha = 0.78f * p.value.coerceIn(0f, 1f)) }
                .clickable(interactionSource = null, indication = null, onClickLabel = "Close", onClick = close),
        )
        Column(
            Modifier
                .align(Alignment.Center).padding(horizontal = 14.dp).heightIn(max = maxHeight * 0.72f).fillMaxWidth()
                .graphicsLayer {
                    val v = p.value
                    if (from != null) { translationX = (from.center.x - w / 2) * (1f - v); translationY = (from.center.y - h / 2) * (1f - v) }
                    scaleX = lerp((from?.width ?: (w * 0.5f)) / w, 1f, v); scaleY = lerp(0.4f, 1f, v)
                    alpha = (v * 2.5f).coerceIn(0f, 1f)
                }
                .neonTear(c) { (1f - p.value) * 1.2f }
                .shopfront(color, 20)
                .clickable(interactionSource = null, indication = null) {}, // taps between icons aren't for the scrim
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Plate(group.name, color, big = true, Modifier.weight(1f, fill = false))
                    KANJI[group.name]?.let {
                        Text(it, style = NeonType.label.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold), color = color, maxLines = 1,
                            modifier = Modifier.padding(start = 12.dp).clearAndSetSemantics {})
                    }
                }
                IconButton(onClick = { a.actions.onRenameGroup(group.name) }) { Icon(Icons.Rounded.Edit, contentDescription = "Rename group", tint = c.dim) }
                IconButton(onClick = close) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.text) }
            }
            LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 14.dp)) {
                items(group.apps, key = { it.key }) { DrawerItem(it, color, a, Modifier.animateItem()) }
            }
        }
    }
}
