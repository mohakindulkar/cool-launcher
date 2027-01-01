package dev.coollauncher.ui.neon

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.data.AppInfo
import dev.coollauncher.data.Backdrop
import dev.coollauncher.data.NeonClock
import dev.coollauncher.media.AudioBars
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.Strain
import dev.coollauncher.system.WeatherNow
import dev.coollauncher.system.greeting
import dev.coollauncher.ui.components.LocalWaiting
import dev.coollauncher.ui.components.NativeIcon
import dev.coollauncher.ui.components.id
import dev.coollauncher.ui.components.waitingDot
import dev.coollauncher.ui.drawer.AppMenu
import dev.coollauncher.ui.drawer.rememberAppMenu
import dev.coollauncher.ui.gestures.LocalLedger
import dev.coollauncher.ui.gestures.tripleTap
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How the home screen looks, as opposed to what the phone is doing. */
data class HomeStyle(
    val face: NeonClock = NeonClock.Hud,
    val backdrop: Backdrop = Backdrop.City,
    val showSigns: Boolean = false,
    val mono: Boolean = false,
    /** The hologram billboard and its targeted ads. */
    val ads: Boolean = true,
    /** The city follows the weather outside instead of making its own every quarter of an hour. */
    val realWeather: Boolean = false,
)

/**
 * The home screen, back to front: the sky, the clock standing in it, the city that covers the
 * clock's feet, then the gauges at the top and the music at street level.
 *
 * [shift] is the sideways swipe (-1.2..1.2) and [rise] how far the drawer is open (0..1); both
 * are read while drawing, so following a finger never recomposes anything.
 */
@Composable
fun NeonHome(
    style: HomeStyle,
    onFace: (NeonClock) -> Unit,
    music: MusicState,
    bars: AudioBars,
    musicCallbacks: MusicCallbacks,
    favorites: List<AppInfo>,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onRemoveFavorite: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    bootKey: Any?,
    modifier: Modifier = Modifier,
    phone: PhoneState = PhoneState(),
    weather: WeatherNow? = null,
    hasPlace: Boolean = true,
    onPickPlace: () -> Unit = {},
    ramPurging: Boolean = false,
    ramMessage: String? = null,
    onClearRam: (() -> Unit)? = null,
    /** Does what a tapped ad sells. An ad in return is shown in its place for a few seconds. */
    onAd: suspend (Ad) -> Ad? = { null },
    /** Apps with a notification waiting, shown small beside the date. */
    waiting: List<AppInfo> = emptyList(),
    onNotifications: () -> Unit = {},
    edge: EdgeFault? = null,
    /** Version of a waiting update. */
    update: String? = null,
    /** Do Not Disturb is on: no holograms at all, and the landmark says so. */
    quiet: Boolean = false,
    /** Three taps on the landmark, the tallest thing in every district. */
    onLandmark: () -> Unit = {},
    /** Two taps on it, which mean the same as anywhere else on home. */
    onDoubleTap: () -> Unit = {},
    shift: () -> Float = { 0f },
    rise: () -> Float = { 0f },
    /** Rain, traffic and gauge faults run only while this is true. */
    alive: Boolean = true,
    /** False while something covers home, so the music bars rest too. */
    shown: Boolean = true,
    /** Paint the city during composition; for screenshots. */
    inlineCity: Boolean = false,
    clock: CityClock = remember { CityClock() },
    /** Every second only for the faces that show seconds; else for the glitch, and once a minute at rest. */
    now: LocalDateTime = rememberNow(if (style.face != NeonClock.Stack) 1 else if (clock.asleep) 60 else 20),
) {
    val c = LocalNeon.current
    val context = LocalContext.current
    val density = LocalDensity.current

    val home = remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Only listens: every touch still reaches whatever is under it.
    val wakes = Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) { if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Press) clock.wake() } } }
    val slide = Modifier.graphicsLayer {
        translationX = shift() * (home.value?.size?.width ?: 0) * 0.12f; alpha = 1f - 0.75f * rise()
        // Behind the drawer it only fades, so it's drawn once and that picture is faded. Always kept, because
        // making it costs a frame just as the drawer starts to move; so put this on no more than it has to hold.
        compositingStrategy = CompositingStrategy.Offscreen
    }
    // At rest with music on, only the bars move. They sit outside this box, which is then held as one picture.
    val playing = (music as? MusicState.Playing)?.now?.isPlaying == true && shown
    BoxWithConstraints(modifier.fillMaxSize().held(playing && clock.asleep).onPlaced { home.value = it }.then(wakes)) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        // Where the clock's digits end; the skyline is painted to cover just their feet.
        var crest by remember { mutableIntStateOf(0) }
        var foot by remember { mutableIntStateOf(0) }
        val phase = skyPhase(now.hour, c.mode)
        val district = districtAt(now)
        val sky = if (style.realWeather) cityWeather(weather?.condition) else cityWeatherAt(now)
        // What a tapped ad shows for a few seconds; the forecast also borrows the sky.
        var readout by remember { mutableStateOf<Ad?>(null) }
        val cityOn = style.backdrop == Backdrop.City
        val spec = if (!cityOn || crest == 0) null else CitySpec(
            w, h, crest.coerceIn((h * 0.30f).toInt(), (h * 0.56f).toInt()), density.density,
            battery = if (phone.battery < 10) phone.battery else phone.battery / 4 * 4,
            phase = phase, weather = readout?.sky ?: sky, colors = c, district = district,
        )
        val art = rememberCity(spec, inlineCity)
        rememberCityClock(alive && cityOn && !phone.critical, phone.strain == Strain.Eased, bootKey to ramPurging, clock)
        // Left alone, home holds still: nothing may ask for frames until the next touch.
        val lively = !clock.asleep
        val time = clock.seconds
        val power = rememberPower(bootKey, ramPurging)
        // A new view or new weather arrives with a power cut, the way everything does here.
        val scene = art?.spec?.let { it.district to it.weather }
        var lastScene by remember { mutableStateOf(scene) }
        LaunchedEffect(scene) {
            if (lastScene != null && scene != lastScene && !ramPurging) { power.snapTo(0.18f); power.lightsOn() }
            lastScene = scene
        }
        var wasQuiet by remember { mutableStateOf(quiet) }
        LaunchedEffect(quiet) {
            if (quiet != wasQuiet && !ramPurging) { power.snapTo(0.10f); power.lightsOn() }
            wasQuiet = quiet
        }
        val traffic by animateFloatAsState(if (ramPurging) 0f else phone.ramFraction, if (lively) tween(1400) else snap(), label = "traffic")

        if (cityOn) CityBack(art, c, phase, shift, rise, time, flow = { clock.flow.floatValue })
        else Canvas(Modifier.fillMaxSize()) {
            // Your wallpaper, shaded where text sits.
            drawRect(Brush.verticalGradient(0f to c.bg.copy(alpha = 0.72f), 0.45f to c.bg.copy(alpha = 0.30f), 1f to c.bg.copy(alpha = 0.88f)))
        }

        // Room at the bottom for the clock, whose digits hang a little below their box.
        Column(Modifier.fillMaxWidth().then(slide).statusBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
            Spacer(Modifier.height(8.dp))
            HealthBar(phone, animate = alive && lively)
            RamBar(phone, purging = ramPurging, message = ramMessage, onClick = onClearRam)
            Spacer(Modifier.height(14.dp))
            val alarm = remember(now.minute) { nextAlarmText(context) }
            GreetingLine(greeting(now.hour), dateText(now), alarm, weather, hasPlace, onPickPlace, ramPurging, waiting, onNotifications)
            Spacer(Modifier.height(if (style.face == NeonClock.Ring) 18.dp else 22.dp))
            Glitch(trigger = bootKey, durationMs = 440) {
                ClockFace(style.face, now, lively, onFace, Modifier.onGloballyPositioned {
                    // Measured inside home, so a slide or the power-off squeeze can't move the skyline.
                    val top = home.value?.localPositionOf(it, Offset.Zero)?.y ?: return@onGloballyPositioned
                    foot = (top + it.size.height).roundToInt()
                    crest = (top + it.size.height * (1f - style.face.sink)).roundToInt()
                })
            }
        }

        // The billboard changes with the clock's own glitch, every 20 seconds, so the screen
        // twitches once, not twice. Tapping a joke skips it; the others do what they say.
        val song = (music as? MusicState.Playing)?.now?.takeIf { it.isPlaying }?.title
        val ads = remember(phone.battery < 15, phone.hot, phone.strain == Strain.Stopped, phone.charging, phone.battery >= 100, phone.ramFraction > 0.80f, sky, weather?.tempC, now.hour, song, edge, update) {
            adsFor(phone, sky, weather?.tempC, now, district, song, edge, update).partition { it.urgent }
        }
        var skipped by remember(ads) { mutableIntStateOf(0) }
        val ad = if (!cityOn || !style.ads || quiet) null else readout ?: ads.first.firstOrNull { !AdMemory.isQuiet(it.tap) } ?: ads.second[(glitchTick(now) + skipped).mod(ads.second.size)]
        val adScope = rememberCoroutineScope()
        var adJob by remember { mutableStateOf<Job?>(null) }
        val shownSky by rememberUpdatedState(art?.spec?.weather)
        val runAd by rememberUpdatedState(onAd)
        fun tap(a: Ad) {
            adJob?.cancel()
            if (readout != null) { readout = null; skipped++; return }
            if (a.tap == AdTap.Next) { skipped++; return }
            // Handled: give it time to take effect before nagging again.
            if (a.urgent) AdMemory.quiet(a.tap, if (a.tap == AdTap.EdgeOn) 0 else 10)
            adJob = adScope.launch {
                try {
                    readout = waiting(a.tap)
                    val r = if (a.tap == AdTap.ClearRam || a.tap == AdTap.CoolDown) { onClearRam?.invoke(); null } else runAd(a)
                    readout = r
                    if (r != null) {
                        // Five seconds of the real sky, counted from when it has been painted.
                        if (r.sky != null) { withTimeoutOrNull(3_000) { snapshotFlow { shownSky }.first { it == r.sky } }; delay(5_000) } else delay(8_000)
                    }
                } finally { readout = null; skipped++ }
            }
        }
        val holo = rememberHolo(ad, w * 0.62f)
        val at = if (holo == null || spec == null) Rect.Zero else {
            // Only where it fits between the clock and the rooftops. Taller clocks leave no room.
            val top = minOf(spec.crest + h * 0.052f, h * 0.665f - holo.height)
            if (top < spec.crest + h * 0.03f) Rect.Zero else Rect(w * 0.04f, top, w * 0.66f, top + holo.height)
        }
        val tear = remember { Animatable(0f) }
        LaunchedEffect(ad) { if (ad != null && alive && lively) { tear.snapTo(1f); tear.animateTo(0f, tween(420)) } }
        if (cityOn) CityFront(art, c, { traffic }, phone.charging, { power.value }, shift, rise, time, holo = holo.takeIf { at != Rect.Zero }, holoAt = at, glitch = { tear.value }, flow = { if (inlineCity) 1f else clock.flow.floatValue }, crest = spec?.crest ?: 0, quiet = quiet)
        // The landmark, from the clock's feet to the street. Under the hologram, which overlaps it a little.
        if (cityOn && art != null && foot > 0) {
            val left = art.column.center.x - w * 0.105f
            // From the sign, where that hangs higher than the clock's feet.
            val top = minOf(foot, (art.column.top - with(density) { 24.dp.toPx() } - w * 0.045f).toInt())
            val bottom = h * 0.70f
            if (bottom > top) Box(
                Modifier
                    .offset { IntOffset(left.roundToInt(), top) }
                    .size(with(density) { (w * 0.21f).toDp() }, with(density) { (bottom - top).toDp() })
                    .tripleTap(onDoubleTap, onLandmark)
                    .semantics {
                        contentDescription = if (quiet) "Tower. Do Not Disturb is on. Tap three times to turn it off" else "Tower. Tap three times for Do Not Disturb"
                        onClick(if (quiet) "Turn Do Not Disturb off" else "Turn Do Not Disturb on") { onLandmark(); true }
                    },
            )
        }
        if (ad != null && at != Rect.Zero) Box(
            Modifier
                .offset { IntOffset(at.left.roundToInt(), at.top.roundToInt()) }
                .size(with(density) { at.width.toDp() }, with(density) { at.height.toDp() })
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = ad.tap.label) { tap(ad) }
                .semantics { contentDescription = "Billboard. ${ad.head.lowercase()}. ${ad.body}" },
        )
        // A finger-sized target around the small tab.
        if (ad != null && at != Rect.Zero && ad.tap != AdTap.Next) Box(
            Modifier
                .offset { IntOffset(at.right.roundToInt(), (at.top - 9.dp.toPx()).roundToInt()) }
                .size(44.dp)
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Dismiss") { if (ad.urgent) AdMemory.quiet(ad.tap, 60); skipped++ }
                .semantics { contentDescription = "Dismiss ad" },
        )

        // Hung from a fixed height, so they stay put when the music strip grows or shrinks.
        if (style.showSigns && favorites.isNotEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = maxHeight * (1f - GROUND) + 4.dp), contentAlignment = Alignment.BottomEnd) {
                AppSigns(favorites, style.mono, onLaunch, onRemoveFavorite, onAppInfo, slide.padding(end = 6.dp))
            }
        }
    }
    Column(Modifier.fillMaxHeight().wrapContentHeight(Alignment.Bottom).then(slide).navigationBarsPadding().padding(horizontal = 20.dp - DECK_RIM)) {
        // Only the deck listens: this column covers the screen, and would keep touches from what's under it.
        Box(wakes) { MusicStrip(music, bars, musicCallbacks, replay = bootKey, shown = shown) }
        Spacer(Modifier.height(14.dp - DECK_RIM))
    }
}

/** The city's mains: lights stutter on when you come home, and go out while memory is cleared. */
@Composable
private fun rememberPower(bootKey: Any?, purging: Boolean): Animatable<Float, AnimationVector1D> {
    val a = remember { Animatable(1f) }
    val dark by rememberUpdatedState(purging)
    LaunchedEffect(purging) {
        if (purging) a.animateTo(0.10f, tween(650))
        else if (a.value < 1f) a.lightsOn()
    }
    LaunchedEffect(bootKey) { if (!dark) { a.snapTo(0.30f); a.lightsOn() } }
    return a
}

private suspend fun Animatable<Float, AnimationVector1D>.lightsOn() {
    delay(90)
    snapTo(0.65f); delay(70)
    snapTo(0.38f); delay(110)
    animateTo(1f, tween(420))
}

// ---------------------------------------------------------------- clock

/** How much of the face the skyline may cover, from the bottom. */
private val NeonClock.sink get() = when (this) { NeonClock.Hud -> 0.16f; NeonClock.Ring -> 0.20f; NeonClock.Stack -> 0.09f }

/** Changes every 20 seconds, so the clock glitches three times a minute (and on every new minute). */
private fun glitchTick(now: LocalDateTime) = now.minute * 3 + now.second / 20

private fun hm(now: LocalDateTime, h24: Boolean): Pair<String, String> {
    val h = if (h24) now.hour else (now.hour % 12).let { if (it == 0) 12 else it }
    return "%02d".format(h) to "%02d".format(now.minute)
}

private fun digitStyle(size: TextUnit) = TextStyle(
    fontFamily = NeonType.narrow,
    fontWeight = FontWeight.Black,
    fontSize = size,
)

/**
 * Digits with no slack around them, printed out of register: a pink and a cyan ghost sit a
 * hair either side, the way a cheap screen splits its colours. They're as tall as the glyphs
 * and stand on their baseline; the font's own line box would leave holes above and below.
 */
@Composable
private fun Digits(text: String, style: TextStyle, color: Color) {
    val c = LocalNeon.current
    val m = rememberTextMeasurer()
    val t = remember(text, style) { m.measure(text, style, softWrap = false, maxLines = 1) }
    val density = LocalDensity.current
    val tall = with(density) { style.fontSize.toDp() * 0.70f }
    Canvas(Modifier.size(with(density) { t.size.width.toDp() }, tall)) {
        val y = size.height - t.firstBaseline
        val off = (style.fontSize.toPx() * 0.016f).coerceAtLeast(1.5f)
        drawText(t, color = c.ghostA, topLeft = Offset(-off, y))
        drawText(t, color = c.ghostB, topLeft = Offset(off, y))
        drawText(t, color = color, topLeft = Offset(0f, y))
    }
}

/** Sixty ticks over the clock; the lit ones are this minute, spent. */
@Composable
private fun SecondsRail(second: Int) {
    val c = LocalNeon.current
    Canvas(Modifier.fillMaxWidth().height(9.dp)) {
        val step = size.width / 60
        for (i in 0 until 60) {
            val on = i <= second
            val tall = if (i % 15 == 0) size.height else size.height * 0.5f
            drawRect(if (i == second) c.text else if (on) c.signal else c.text.copy(alpha = 0.22f), Offset(i * step, size.height - tall), Size(step * 0.55f, tall))
        }
    }
}

/** The size at which [digits] digits (and a colon) fill [width], whatever the font or time. */
@Composable
private fun fitSize(digits: Int, colon: Boolean, width: Dp): TextUnit {
    val m = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(digits, colon, width, density) {
        with(density) {
            val probe = 100.sp
            fun wide(t: String) = m.measure(t, digitStyle(probe), softWrap = false, maxLines = 1).size.width
            // Digits differ in width, so allow for the widest one in every place.
            val widest = ('0'..'9').maxOf { wide(it.toString()) }
            probe * (width.toPx() / (widest * digits + if (colon) wide(":") else 0))
        }
    }
}

@Composable
private fun ClockFace(face: NeonClock, now: LocalDateTime, lively: Boolean, onFace: (NeonClock) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val (h, m) = hm(now, DateFormat.is24HourFormat(context))
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            // Tap does nothing on purpose; double-tap flips through the faces.
            .pointerInput(face) {
                detectTapGestures(onDoubleTap = { onFace(NeonClock.entries[(face.ordinal + 1) % NeonClock.entries.size]) })
            }
            .semantics { contentDescription = "$h:$m. Double-tap to change the clock" },
    ) {
        val tick = glitchTick(now)
        when (face) {
            NeonClock.Hud -> Skyline(h, m, now.second, maxWidth, tick, lively)
            NeonClock.Ring -> Orbit(h, m, now, maxWidth, tick, lively)
            NeonClock.Stack -> Tower(h, m, maxWidth, tick, lively)
        }
    }
}

/** Skyline: the time in one line, wall to wall. */
@Composable
private fun Skyline(h: String, m: String, second: Int, width: Dp, tick: Int, lively: Boolean) {
    val c = LocalNeon.current
    val size = fitSize(4, true, width - 2.dp)
    val st = digitStyle(size)
    Column {
        SecondsRail(second)
        Spacer(Modifier.height(10.dp))
        Glitch(trigger = tick, durationMs = 520, enabled = lively) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Digits(h, st, c.accent)
                Box(Modifier.graphicsLayer { alpha = if (second % 2 == 0) 1f else 0.35f }) { Digits(":", st, c.accent) }
                Digits(m, st, c.text)
            }
        }
    }
}

/** Orbit: a ring of sixty seconds that rises from behind the skyline like a second moon. */
@Composable
private fun Orbit(h: String, m: String, now: LocalDateTime, width: Dp, tick: Int, lively: Boolean) {
    val c = LocalNeon.current
    val d = width * 0.86f
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(d), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val st = 9.dp.toPx()
                val box = Size(size.width - st, size.height - st)
                for (i in 0 until 60) {
                    val on = i <= now.second
                    drawArc(if (i == now.second) c.text else if (on) c.accent else c.text.copy(alpha = 0.20f),
                        -90f + i * 6f + 0.7f, 4.6f, false, Offset(st / 2, st / 2), box, style = Stroke(st))
                }
                // The hour hand is a moon on an inner orbit.
                val a = Math.toRadians(-90.0 + (now.hour % 12 + now.minute / 60.0) * 30.0)
                val r = size.width / 2 - 26.dp.toPx()
                drawCircle(c.text.copy(alpha = 0.22f), r, style = Stroke(1.dp.toPx()))
                drawCircle(c.signal, 7.dp.toPx(), Offset(center.x + (r * Math.cos(a)).toFloat(), center.y + (r * Math.sin(a)).toFloat()))
            }
            Glitch(trigger = tick, enabled = lively) {
                val st = digitStyle(fitSize(4, true, d * 0.68f))
                Row {
                    Digits(h, st, c.accent)
                    Digits(":", st, c.accent)
                    Digits(m, st, c.text)
                }
            }
        }
    }
}

/** Tower: hours stacked on minutes, as tall as a building. */
@Composable
private fun Tower(h: String, m: String, width: Dp, tick: Int, lively: Boolean) {
    val c = LocalNeon.current
    val st = digitStyle(fitSize(2, false, width * 0.54f))
    Glitch(trigger = tick, enabled = lively) {
        Column {
            Digits(h, st, c.accent)
            Spacer(Modifier.height(14.dp))
            Digits(m, st, c.text)
        }
    }
}

// ---------------------------------------------------------------- signs

/** Your home apps, hung as hex signs off the building on the right. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppSigns(
    favorites: List<AppInfo>,
    mono: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onRemove: (AppInfo) -> Unit,
    onAppInfo: (AppInfo) -> Unit,
    modifier: Modifier,
) {
    val c = LocalNeon.current
    val ledger = LocalLedger.current
    Column(modifier, horizontalAlignment = Alignment.End) {
        favorites.take(5).forEachIndexed { i, app ->
            val menu = rememberAppMenu(app)
            var bounds by remember { mutableStateOf<Rect?>(null) }
            Row(
                Modifier.combinedClickable(
                    interactionSource = null, indication = null,
                    onClickLabel = "Open ${app.label}",
                    onLongClickLabel = "Options",
                    onLongClick = { ledger.childHandled(); menu.open() },
                    onClick = { onLaunch(app, bounds) },
                ).semantics { contentDescription = app.label },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.padding(vertical = 4.dp).size(50.dp).onGloballyPositioned { bounds = it.boundsInRoot() }) {
                    NativeIcon(app, mono, Modifier.fillMaxSize().waitingDot(app.id in LocalWaiting.current, c.accent, c.bg), tint = c.sign(i))
                    AppMenu(menu, isFavorite = true, onToggleFavorite = { onRemove(app) }, onAppInfo = { onAppInfo(app) }, onUninstall = null)
                }
                // The arm that holds it to the wall.
                Canvas(Modifier.width(9.dp).height(2.dp)) { drawRect(c.sign(i).copy(alpha = 0.6f)) }
            }
        }
    }
}
