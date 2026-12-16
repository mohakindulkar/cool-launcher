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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * The Neon look: near-black panels, one loud accent, hairline frames with cut corners,
 * condensed display type and monospaced readouts. Motion is quick and digital: text
 * decodes into place, digits glitch when they change, a faint scan line drifts down.
 */

/**
 * What the phone is doing, which in the Auto palette decides the colours:
 * Nominal (acid yellow and cyan), Critical (low battery or running hot: crimson, hazard
 * stripes, jittery scan lines) and Netrunner (late at night: dim emerald, no bloom).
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
        bg = Color(0xFF050505), panel = Color(0xFF0C0D10), panelHi = Color(0xFF16181D), line = Color(0xFF2A2D33),
        text = Color(0xFFE9E7E2), dim = Color(0xFF7C818B),
    )
    return when (accent) {
        Accent.Auto -> when (mode) {
            NeonMode.Nominal -> base
            NeonMode.Critical -> base.copy(
                accent = Color(0xFFFF003C), signal = Color(0xFFFF5C7A), alert = Color(0xFFFCEE09),
                panel = Color(0xFF120508), panelHi = Color(0xFF1E0A0F), line = Color(0xFF4A1420), mode = mode,
            )
            NeonMode.Netrunner -> base.copy(
                accent = Color(0xFF00C47A), signal = Color(0xFF0F8F72), alert = Color(0xFF9E3550), onAccent = Color(0xFF000000),
                bg = Color(0xFF000000), panel = Color(0xFF040807), panelHi = Color(0xFF0A120F), line = Color(0xFF15261F),
                text = Color(0xFFA9B8B0), dim = Color(0xFF55645C), mode = mode,
            )
        }
        Accent.Acid -> base
        Accent.Ice -> base.copy(accent = Color(0xFF00F0FF), signal = Color(0xFFFF3FD2))
        Accent.Blood -> base.copy(accent = Color(0xFFFF003C), signal = Color(0xFFFCEE09), alert = Color(0xFFFCEE09))
    }
}

val LocalNeon = staticCompositionLocalOf { neonColors(Accent.Acid) }

object NeonType {
    /** Chakra Petch: its letters have 45° cut corners, like every panel in this look. */
    val display = FontFamily(
        Font(R.font.chakra_petch_medium, FontWeight.Medium),
        Font(R.font.chakra_petch_semibold, FontWeight.SemiBold),
        Font(R.font.chakra_petch_bold, FontWeight.Bold),
    )
    val mono = FontFamily(
        Font(R.font.jetbrains_mono, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.jetbrains_mono, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.jetbrains_mono, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    )

    /** Small uppercase readout, the "HUD" voice. */
    val readout = TextStyle(fontFamily = mono, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 1.2.sp)
    val readoutLarge = readout.copy(fontSize = 13.sp, letterSpacing = 1.sp)
    val title = TextStyle(fontFamily = display, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp, letterSpacing = 0.5.sp)
    val label = TextStyle(fontFamily = display, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.4.sp)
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
    surfaceContainerHighest = Color(0xFF20242B),
    inverseSurface = c.text, inverseOnSurface = c.bg,
    outline = c.line, outlineVariant = c.line,
    primaryFixed = c.accent, primaryFixedDim = c.accent, onPrimaryFixed = c.onAccent, onPrimaryFixedVariant = c.panelHi,
    secondaryFixed = c.signal, secondaryFixedDim = c.signal, tertiaryFixed = c.alert, tertiaryFixedDim = c.alert,
)

private fun neonTypography(): Typography {
    val base = Typography()
    fun TextStyle.d(size: Int, w: FontWeight = FontWeight.SemiBold) = copy(fontFamily = NeonType.display, fontWeight = w, fontSize = size.sp)
    fun TextStyle.m() = copy(fontFamily = NeonType.mono, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
    return base.copy(
        displayLarge = base.displayLarge.d(57, FontWeight.Bold),
        displayMedium = base.displayMedium.d(45, FontWeight.Bold),
        displaySmall = base.displaySmall.d(36, FontWeight.Bold),
        headlineLarge = base.headlineLarge.d(32, FontWeight.Bold),
        headlineMedium = base.headlineMedium.d(28, FontWeight.Bold),
        headlineSmall = base.headlineSmall.d(24, FontWeight.Bold),
        titleLarge = base.titleLarge.d(22, FontWeight.Bold),
        titleMedium = base.titleMedium.d(17),
        titleSmall = base.titleSmall.d(15),
        bodyLarge = base.bodyLarge.d(17, FontWeight.Medium),
        bodyMedium = base.bodyMedium.d(15, FontWeight.Medium),
        bodySmall = base.bodySmall.d(13, FontWeight.Medium),
        labelLarge = base.labelLarge.m(),
        labelMedium = base.labelMedium.m(),
        labelSmall = base.labelSmall.m(),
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

/**
 * A hairline chamfered frame with bright corner brackets on the two square corners
 * and a short accent tick on the cut ones.
 */
fun Modifier.hudFrame(
    line: Color,
    accent: Color,
    cut: Dp = 14.dp,
    fill: Color = Color.Transparent,
    bracket: Dp = 14.dp,
    hazard: Boolean = false,
): Modifier = drawWithCache {
    val c = cut.toPx()
    val b = bracket.toPx()
    val w = size.width
    val h = size.height
    val hair = 1.dp.toPx()
    val thick = 2.dp.toPx()
    val outline = Path().apply {
        moveTo(c, 0f); lineTo(w, 0f); lineTo(w, h - c); lineTo(w - c, h); lineTo(0f, h); lineTo(0f, c); close()
    }
    onDrawBehind {
        if (fill != Color.Transparent) drawPath(outline, fill)
        if (hazard) {
            // Critical: a band of warning stripes along the top edge instead of a smooth border.
            val band = 5.dp.toPx()
            val step = 9.dp.toPx()
            clipRect(left = c, top = 0f, right = w, bottom = band) {
                var x = c - band
                while (x < w) {
                    drawPath(Path().apply { moveTo(x, band); lineTo(x + band, 0f); lineTo(x + band + step / 2, 0f); lineTo(x + step / 2, band); close() }, accent)
                    x += step
                }
            }
        }
        drawPath(outline, line, style = Stroke(hair))
        // Square corners: brackets.
        drawLine(accent, Offset(w - b, 0f), Offset(w, 0f), thick)
        drawLine(accent, Offset(w, 0f), Offset(w, b), thick)
        drawLine(accent, Offset(0f, h - b), Offset(0f, h), thick)
        drawLine(accent, Offset(0f, h), Offset(b, h), thick)
        // Cut corners: a tick along the diagonal.
        val t = c * 0.55f
        drawLine(accent, Offset(c * 0.5f - t * 0.35f, c * 0.5f + t * 0.35f), Offset(c * 0.5f + t * 0.35f, c * 0.5f - t * 0.35f), thick, StrokeCap.Square)
        drawLine(accent, Offset(w - c * 0.5f - t * 0.35f, h - c * 0.5f + t * 0.35f), Offset(w - c * 0.5f + t * 0.35f, h - c * 0.5f - t * 0.35f), thick, StrokeCap.Square)
    }
}

/** Faint horizontal scan lines, every [gap]. */
fun Modifier.scanlines(color: Color, gap: Dp = 3.dp): Modifier = drawWithContent {
    drawContent()
    val g = gap.toPx()
    var y = 0f
    while (y < size.height) {
        drawLine(color, Offset(0f, y), Offset(size.width, y), 1f)
        y += g
    }
}

/** A soft bright band that drifts down the screen every few seconds. */
@Composable
fun ScanSweep(color: Color, modifier: Modifier = Modifier, periodMs: Int = 7000) {
    val t by rememberInfiniteTransition(label = "sweep").animateFloat(
        0f, 1f, infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart), label = "sweepT",
    )
    Box(
        modifier.drawWithContent {
            val band = 140.dp.toPx()
            val y = -band + (size.height + band * 2) * t
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, color, Color.Transparent), startY = y, endY = y + band),
                topLeft = Offset(0f, y), size = androidx.compose.ui.geometry.Size(size.width, band),
            )
        },
    )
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
