package dev.coollauncher.ui.neon

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.R
import dev.coollauncher.data.Accent
import kotlinx.coroutines.delay
import kotlin.random.Random

/*
 * The look: a city at street level. Ink-dark ground, lit signs, plates cut at 45 degrees.
 * Tektur is the voice of signs and digits; Chakra Petch is for anything you read. Colour means
 * something wherever it appears: the phone's state, or which group an app belongs to.
 * Motion answers a touch or an event, then stops.
 */

/**
 * What the phone is doing, which in the Auto palette decides the colours:
 * Nominal (acid yellow and cyan), Critical (low battery or running hot: crimson and hazard
 * stripes) and Netrunner (late at night: dim emerald, no bloom).
 */
enum class NeonMode { Nominal, Critical, Netrunner }

@Immutable
data class NeonColors(
    val accent: Color,
    val onAccent: Color,
    /** The second, cooler signal colour: selection rings, live data. */
    val signal: Color,
    val alert: Color,
    val bg: Color,
    val panel: Color,
    val panelHi: Color,
    val line: Color,
    val text: Color,
    val dim: Color,
    val mode: NeonMode = NeonMode.Nominal,
) {
    val critical get() = mode == NeonMode.Critical
    /** How strong glows and sweeps are; Netrunner turns them down for dark rooms. */
    val bloom get() = if (mode == NeonMode.Netrunner) 0.35f else 1f
}

fun neonColors(accent: Accent, mode: NeonMode = NeonMode.Nominal): NeonColors {
    val base = NeonColors(
        accent = Color(0xFFFCEE09), onAccent = Color(0xFF050505), signal = Color(0xFF00F0FF), alert = Color(0xFFFF003C),
        bg = Color(0xFF060A14), panel = Color(0xFF0D1422), panelHi = Color(0xFF172136), line = Color(0xFF2C3A57),
        text = Color(0xFFEDF3FF), dim = Color(0xFF93A2BF),
    )
    return when (accent) {
        Accent.Auto -> when (mode) {
            NeonMode.Nominal -> base
            NeonMode.Critical -> base.copy(
                accent = Color(0xFFFF2B55), signal = Color(0xFFFF8296), alert = Color(0xFFFCEE09),
                bg = Color(0xFF0B0407), panel = Color(0xFF17070C), panelHi = Color(0xFF270C14), line = Color(0xFF561A28),
                text = Color(0xFFFFEDEF), dim = Color(0xFFC28C96), mode = mode,
            )
            NeonMode.Netrunner -> base.copy(
                accent = Color(0xFF00C47A), signal = Color(0xFF0F8F72), alert = Color(0xFF9E3550), onAccent = Color(0xFF000000),
                bg = Color(0xFF010403), panel = Color(0xFF050B09), panelHi = Color(0xFF0B1613), line = Color(0xFF1A3029),
                text = Color(0xFFA9BDB3), dim = Color(0xFF6B8076), mode = mode,
            )
        }
        Accent.Acid -> base
        Accent.Ice -> base.copy(accent = Color(0xFF00F0FF), signal = Color(0xFFFF3FD2))
        Accent.Blood -> base.copy(accent = Color(0xFFFF2B55), signal = Color(0xFFFCEE09), alert = Color(0xFFFCEE09))
    }
}

val LocalNeon = staticCompositionLocalOf { neonColors(Accent.Acid) }

object NeonType {
    private fun tektur(weight: Int, width: Float = 100f) = Font(
        R.font.tektur, FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
    )
    /** Tektur: squared, cut-corner letters. Signs, digits and titles. */
    val display = FontFamily(tektur(500), tektur(600), tektur(700), tektur(900))
    /** The same face at its narrowest, for the giant clock. */
    val narrow = FontFamily(tektur(700, 75f), tektur(900, 75f))
    /** Chakra Petch: everything you read rather than glance at. Squared like Tektur, but quiet. */
    val body = FontFamily(
        Font(R.font.chakra_petch_medium, FontWeight.Medium),
        Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
        Font(R.font.chakra_petch_bold, FontWeight.Bold),
    )

    /** Small print: meters, hints, times. */
    val readout = TextStyle(fontFamily = body, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.2.sp, fontFeatureSettings = "tnum")
    val readoutLarge = readout.copy(fontSize = 14.sp, lineHeight = 19.sp)
    val title = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 28.sp)
    val label = TextStyle(fontFamily = body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
}

private fun neonScheme(c: NeonColors): ColorScheme = darkColorScheme(
    primary = c.accent, onPrimary = c.onAccent,
    primaryContainer = c.panelHi, onPrimaryContainer = c.accent,
    secondary = c.signal, onSecondary = c.onAccent,
    secondaryContainer = c.panelHi, onSecondaryContainer = c.signal,
    tertiary = c.alert, onTertiary = c.onAccent,
    tertiaryContainer = c.panelHi, onTertiaryContainer = c.alert,
    background = c.bg, onBackground = c.text,
    surface = c.bg, onSurface = c.text,
    surfaceVariant = c.panelHi, onSurfaceVariant = c.dim,
    surfaceContainerLowest = c.bg, surfaceContainerLow = c.panel,
    surfaceContainer = c.panel, surfaceContainerHigh = c.panelHi,
    surfaceContainerHighest = lerp(c.panelHi, c.line, 0.4f),
    inverseSurface = c.text, inverseOnSurface = c.bg,
    outline = c.line, outlineVariant = c.line,
    primaryFixed = c.accent, primaryFixedDim = c.accent, onPrimaryFixed = c.onAccent, onPrimaryFixedVariant = c.panelHi,
    secondaryFixed = c.signal, secondaryFixedDim = c.signal, tertiaryFixed = c.alert, tertiaryFixedDim = c.alert,
)

private fun neonTypography(): Typography {
    val base = Typography()
    fun TextStyle.d(size: Int, w: Int = 700) = copy(fontFamily = NeonType.display, fontWeight = FontWeight(w), fontSize = size.sp, lineHeight = (size * 1.2f).sp, letterSpacing = 0.sp)
    fun TextStyle.b(size: Int, w: Int = 400) = copy(fontFamily = NeonType.body, fontWeight = FontWeight(w), fontSize = size.sp, lineHeight = (size * 1.3f).sp, letterSpacing = 0.sp)
    return base.copy(
        displayLarge = base.displayLarge.d(57),
        displayMedium = base.displayMedium.d(45),
        displaySmall = base.displaySmall.d(36),
        headlineLarge = base.headlineLarge.d(32),
        headlineMedium = base.headlineMedium.d(28),
        headlineSmall = base.headlineSmall.d(23),
        titleLarge = base.titleLarge.d(20),
        titleMedium = base.titleMedium.b(17, 600),
        titleSmall = base.titleSmall.b(15, 600),
        bodyLarge = base.bodyLarge.b(17),
        bodyMedium = base.bodyMedium.b(15),
        bodySmall = base.bodySmall.b(14),
        labelLarge = base.labelLarge.b(15, 600),
        labelMedium = base.labelMedium.b(13, 500),
        labelSmall = base.labelSmall.b(12, 500),
    )
}

val NeonShapes = Shapes(
    extraSmall = CutCornerShape(3.dp),
    small = CutCornerShape(topStart = 6.dp, bottomEnd = 6.dp),
    medium = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp),
    large = CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp),
    extraLarge = CutCornerShape(topStart = 22.dp, bottomEnd = 22.dp),
)

/** Material components (sheets, dialogs, menus) dressed in the Neon colours, type and cut corners. */
@Composable
fun NeonTheme(accent: Accent, mode: NeonMode = NeonMode.Nominal, content: @Composable () -> Unit) {
    val c = remember(accent, mode) { neonColors(accent, mode) }
    CompositionLocalProvider(LocalNeon provides c) {
        MaterialTheme(colorScheme = neonScheme(c), typography = remember { neonTypography() }, shapes = NeonShapes, content = content)
    }
}

/** A panel cut on two opposite corners: top-start and bottom-end. */
fun chamfer(cut: Dp) = CutCornerShape(topStart = cut, bottomEnd = cut)

/** Diagonal warning stripes, for the critical state only. */
fun Modifier.hazard(color: Color, step: Dp = 9.dp): Modifier = drawWithCache {
    val w = step.toPx()
    val path = Path().apply {
        var x = -size.height
        while (x < size.width) {
            moveTo(x, size.height); lineTo(x + size.height, 0f); lineTo(x + size.height + w / 2, 0f); lineTo(x + w / 2, size.height); close()
            x += w
        }
    }
    onDrawBehind { clipRect { drawPath(path, color) } }
}

/**
 * The colours of the street's signs. Each drawer group owns one, so you find it by colour
 * before you read it. The critical and late-night palettes pull them toward their own hue.
 */
private val signHues = listOf(
    0xFFFFB02E, 0xFFFF5C93, 0xFFB6FF3C, 0xFFFF7A3D, 0xFFB79CFF, 0xFFFCEE09, 0xFF5CB2FF, 0xFF3DFFB5,
    0xFFFF6B5E, 0xFF00F0FF, 0xFFE8D3A0, 0xFF7DE36B, 0xFF7FA8FF, 0xFFA9BAD6, 0xFFD88BFF,
).map { Color(it) }

fun NeonColors.sign(i: Int): Color {
    val hue = signHues[Math.floorMod(i, signHues.size)]
    return when (mode) {
        NeonMode.Nominal -> hue
        NeonMode.Critical -> lerp(hue, accent, 0.72f)
        NeonMode.Netrunner -> lerp(lerp(hue, accent, 0.6f), Color.Black, 0.28f)
    }
}

/** The two misregistered inks behind headline type. They follow the phone's state like everything else. */
val NeonColors.ghostA get() = (if (mode == NeonMode.Nominal) Color(0xFFFF2E88) else alert).copy(alpha = 0.9f)
val NeonColors.ghostB get() = signal.copy(alpha = 0.9f)

/** A headline printed out of register. */
@Composable
fun ChromaText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val c = LocalNeon.current
    fun ghost(ink: Color, dx: Float) = Modifier.drawWithContent { translate(left = dx.dp.toPx()) { this@drawWithContent.drawContent() } } to ink
    Box(modifier) {
        for ((m, ink) in listOf(ghost(c.ghostA, -1.6f), ghost(c.ghostB, 1.6f))) Text(text, style = style, color = ink, maxLines = 1, modifier = m.clearAndSetSemantics {})
        Text(text, style = style, color = color, maxLines = 1)
    }
}

/**
 * Salvaged hardware: a dark steel plate cut at two corners, riveted on, scratched from use,
 * with heavy brackets where it's been reinforced.
 */
fun Modifier.chassis(c: NeonColors, cut: Dp = 16.dp): Modifier = drawWithCache {
    val k = cut.toPx()
    val w = size.width
    val h = size.height
    val u = 1.dp.toPx()
    val plate = Path().apply { moveTo(k, 0f); lineTo(w, 0f); lineTo(w, h - k); lineTo(w - k, h); lineTo(0f, h); lineTo(0f, k); close() }
    val r = Random(9)
    // Fixed wear: short scuffs, denser toward the bottom edge where hands go.
    val scuffs = List(26) { val x = r.nextFloat() * w; val y = h * (1f - r.nextFloat() * r.nextFloat()); val l = (4 + r.nextInt(22)) * u; floatArrayOf(x, y, x + l, y - l * (0.15f + r.nextFloat() * 0.4f), 0.04f + r.nextFloat() * 0.10f) }
    onDrawBehind {
        drawPath(plate, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(lerp(c.panel, c.bg, 0.15f).copy(alpha = 0.90f), c.bg.copy(alpha = 0.94f))))
        clipPath(plate) {
            for (s in scuffs) drawLine(c.text.copy(alpha = s[4]), Offset(s[0], s[1]), Offset(s[2], s[3]), 0.8f * u)
        }
        drawPath(plate, c.line, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * u))
        val b = 20 * u
        val t = 2.5f * u
        drawLine(c.accent, Offset(w - b, t / 2), Offset(w, t / 2), t); drawLine(c.accent, Offset(w - t / 2, 0f), Offset(w - t / 2, b), t)
        drawLine(c.accent, Offset(0f, h - t / 2), Offset(b, h - t / 2), t); drawLine(c.accent, Offset(t / 2, h), Offset(t / 2, h - b), t)
        drawLine(c.accent, Offset(k * 0.15f, k * 0.85f), Offset(k * 0.85f, k * 0.15f), t); drawLine(c.accent, Offset(w - k * 0.85f, h - k * 0.15f), Offset(w - k * 0.15f, h - k * 0.85f), t)
        for (at in listOf(Offset(k + 4 * u, 9 * u), Offset(w - 10 * u, 10 * u), Offset(10 * u, h - 10 * u), Offset(w - k - 4 * u, h - 9 * u))) {
            drawCircle(lerp(c.line, c.text, 0.25f), 2.6f * u, at)
            drawLine(c.bg, Offset(at.x - 1.7f * u, at.y - 1.1f * u), Offset(at.x + 1.7f * u, at.y + 1.1f * u), u)
        }
    }
}

/** Busy: a hexagon with one lit edge running round it. */
@Composable
fun HexSpinner(modifier: Modifier = Modifier) {
    val c = LocalNeon.current
    val t by rememberInfiniteTransition(label = "hex").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "hexT",
    )
    Box(modifier.drawWithCache {
        val path = hexPath(size, 3.dp.toPx())
        val len = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, true) }.length
        onDrawBehind {
            val w = 3.dp.toPx()
            drawPath(path, c.line, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawPath(path, c.accent, style = androidx.compose.ui.graphics.drawscope.Stroke(w,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(len * 0.22f, len * 0.78f), -len * t)))
        }
    })
}

private const val GLYPHS = "ABCDEFGHJKLMNPRSTUVWXYZ0123456789#$%&*+/<>=_"

/**
 * Text that decodes into place: characters resolve left to right out of random glyphs
 * whenever [text] changes (and once when it first appears).
 */
@Composable
fun DecodeText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    durationMs: Int = 520,
    maxLines: Int = 1,
    replayKey: Any? = null,
) {
    var shown by remember { mutableStateOf(text) }
    LaunchedEffect(text, replayKey) {
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val p = ((now - start) / 1_000_000f / durationMs).coerceIn(0f, 1f)
            val resolved = (p * text.length).toInt()
            shown = buildString {
                text.forEachIndexed { i, ch ->
                    append(if (i < resolved || ch == ' ') ch else GLYPHS[Random.nextInt(GLYPHS.length)])
                }
            }
            if (p >= 1f) break
        }
        shown = text
    }
    Text(shown, style = style, color = color, modifier = modifier, maxLines = maxLines, softWrap = maxLines > 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Clip)
}

/**
 * Wraps [content] in a short digital glitch every time [trigger] changes: a few horizontal
 * slices jump sideways and split into signal and alert colours, then everything snaps back.
 */
@Composable
fun Glitch(trigger: Any?, modifier: Modifier = Modifier, durationMs: Int = 380, content: @Composable () -> Unit) {
    val c = LocalNeon.current
    var frame by remember { mutableIntStateOf(-1) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) { first = false; return@LaunchedEffect }
        val steps = durationMs / 40
        for (i in 0 until steps) { frame = i; delay(40) }
        frame = -1
    }
    val active = frame >= 0
    val seed = frame
    Box(modifier) {
        // Colour-split ghosts underneath.
        if (active) {
            val r = Random(seed * 31 + 7)
            Box(Modifier.graphicsLayer { translationX = r.nextInt(-10, 10).toFloat(); alpha = 0.85f }) {
                TintBox(c.signal) { content() }
            }
            Box(Modifier.graphicsLayer { translationX = r.nextInt(-10, 10).toFloat(); alpha = 0.85f }) {
                TintBox(c.alert) { content() }
            }
        }
        Box(
            Modifier.drawWithContent {
                if (!active) { drawContent(); return@drawWithContent }
                val r = Random(seed)
                val slices = 7
                val sh = size.height / slices
                for (i in 0 until slices) {
                    val dx = if (r.nextFloat() < 0.45f) r.nextInt(-28, 28).toFloat() else 0f
                    clipRect(top = i * sh, bottom = (i + 1) * sh) { translate(left = dx) { this@drawWithContent.drawContent() } }
                }
            },
        ) { content() }
    }
}

/** Draws [content] flattened to a single colour (used for the glitch ghosts). */
@Composable
private fun TintBox(color: Color, content: @Composable () -> Unit) {
    Box(
        Modifier
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(color, blendMode = androidx.compose.ui.graphics.BlendMode.SrcIn)
            },
    ) { content() }
}

/**
 * Boot-in: the element wipes in from the left with a brief flicker. [order] staggers
 * neighbours; [replay] restarts it (for example when Home is pressed).
 */
fun Modifier.bootReveal(progress: Float): Modifier = graphicsLayer {
    val p = progress.coerceIn(0f, 1f)
    alpha = when {
        p <= 0f -> 0f
        p < 0.25f -> if ((p * 40).toInt() % 2 == 0) 0.25f else 0.9f
        else -> 1f
    }
}.drawWithContent {
    val p = progress.coerceIn(0f, 1f)
    if (p >= 1f) drawContent() else clipRect(right = size.width * (p * 1.15f).coerceAtMost(1f)) { this@drawWithContent.drawContent() }
}

/** Shared boot clock: 0 → 1 over [durationMs] each time [replay] changes. */
@Composable
fun rememberBoot(replay: Any?, durationMs: Int = 900): Animatable<Float, *> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(replay) {
        a.snapTo(0f)
        a.animateTo(1f, tween(durationMs, easing = LinearEasing))
    }
    return a
}

/** Progress of item [i] of [n] within a shared boot timeline. */
fun stagger(t: Float, i: Int, n: Int, span: Float = 0.55f): Float {
    val start = if (n <= 1) 0f else (1f - span) * i / (n - 1)
    return ((t - start) / span).coerceIn(0f, 1f)
}

/**
 * A digital tear: the content is cut into horizontal slices that jump sideways, with
 * accent, signal and alert bars flashing across. [amount] 0 draws normally, 1 is the worst.
 * The pattern steps rather than slides, so it reads as glitching, not wobbling.
 */
fun Modifier.neonTear(amount: Float, c: NeonColors): Modifier = drawWithContent {
    val a = amount.coerceIn(0f, 1f)
    if (a < 0.02f) { drawContent(); return@drawWithContent }
    val r = Random((a * 24).toInt() * 7919 + 13)
    val slices = 14
    val sh = size.height / slices
    for (i in 0 until slices) {
        val dx = if (r.nextFloat() < 0.5f) r.nextInt(-56, 57).dp.toPx() * a else 0f
        clipRect(top = i * sh, bottom = (i + 1) * sh) { translate(left = dx) { this@drawWithContent.drawContent() } }
    }
    val colors = listOf(c.accent, c.signal, c.alert)
    repeat(5) {
        val y = r.nextFloat() * size.height
        val h = r.nextInt(2, 12).dp.toPx() * a
        val x = r.nextFloat() * size.width * 0.4f
        drawRect(colors[it % 3].copy(alpha = 0.75f * a * c.bloom.coerceAtLeast(0.5f)),
            Offset(x, y), androidx.compose.ui.geometry.Size(size.width * (0.3f + r.nextFloat() * 0.7f), h))
    }
}
