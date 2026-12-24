package dev.coollauncher.ui.drawer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.data.Search
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.components.id
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.NeonType
import dev.coollauncher.ui.neon.chamfer
import dev.coollauncher.ui.neon.sign
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.launch

/**
 * The whole drawer in one thumb's width. Slide along it to fly to a group (or a letter in
 * A to Z); a sign pops up above your thumb with the name, and each stop ticks.
 */
@Composable
internal fun ScrubStrip(stops: List<Stop>, grid: LazyGridState, letters: Boolean) {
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
internal fun HidingIcon(app: AppInfo, mono: Boolean, tint: Color, hiding: Boolean, onDone: () -> Unit, modifier: Modifier) {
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
internal fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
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
            placeholder = { Text("Search apps, people, sums", style = NeonType.label.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium)) },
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

/** A search result that isn't an app, across the full width. */
@Composable
internal fun FoundRow(icon: ImageVector, title: String, note: String?, onClick: () -> Unit, end: (@Composable () -> Unit)? = null) {
    val c = LocalNeon.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(chamfer(10.dp)).background(c.panelHi).clickable(onClick = onClick).heightIn(min = 56.dp).padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(title, style = NeonType.label.copy(fontSize = 17.sp), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, style = NeonType.label.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), color = c.dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end?.invoke()
    }
}
