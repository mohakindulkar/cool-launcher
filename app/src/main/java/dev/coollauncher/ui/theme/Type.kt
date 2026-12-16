package dev.coollauncher.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.coollauncher.R

/**
 * Roboto Flex is one variable font with weight, width and optical-size axes.
 * Each distinct axis setting becomes its own Font so Android can cache the typeface.
 */
object Flex {
    private val cache = HashMap<List<Any>, FontFamily>()

    /**
     * [xtra] narrows the counters (323..603) and [figureHeight] stretches digits (560..788):
     * together with a low width they give tall, stencil-like numerals.
     */
    fun family(
        weight: Int,
        width: Float = 100f,
        opsz: Float = 14f,
        xtra: Float? = null,
        figureHeight: Float? = null,
    ): FontFamily = cache.getOrPut(listOf(weight, width, opsz, xtra ?: 0f, figureHeight ?: 0f)) {
        val settings = buildList {
            add(FontVariation.weight(weight))
            add(FontVariation.width(width))
            add(FontVariation.Setting("opsz", opsz))
            xtra?.let { add(FontVariation.Setting("XTRA", it)) }
            figureHeight?.let { add(FontVariation.Setting("YTFI", it)) }
        }
        FontFamily(
            Font(
                R.font.roboto_flex,
                weight = FontWeight(weight),
                variationSettings = FontVariation.Settings(*settings.toTypedArray()),
            )
        )
    }

    /** Text UI: weights resolve inside one family so FontWeight in styles keeps working. */
    val text: FontFamily by lazy {
        FontFamily(
            listOf(400, 500, 600, 700, 800).map { w ->
                Font(
                    R.font.roboto_flex,
                    weight = FontWeight(w),
                    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
                )
            }
        )
    }
}

private val base = Typography()

val LauncherTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = Flex.family(700, 112f, 96f)),
    displayMedium = base.displayMedium.copy(fontFamily = Flex.family(700, 112f, 72f)),
    displaySmall = base.displaySmall.copy(fontFamily = Flex.family(650, 110f, 48f)),
    headlineLarge = base.headlineLarge.copy(fontFamily = Flex.family(650, 108f, 36f)),
    headlineMedium = base.headlineMedium.copy(fontFamily = Flex.family(650, 106f, 32f)),
    headlineSmall = base.headlineSmall.copy(fontFamily = Flex.family(600, 104f, 28f)),
    titleLarge = base.titleLarge.copy(fontFamily = Flex.family(620, 104f, 22f)),
    titleMedium = base.titleMedium.copy(fontFamily = Flex.text, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = Flex.text, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontFamily = Flex.text),
    bodyMedium = base.bodyMedium.copy(fontFamily = Flex.text),
    bodySmall = base.bodySmall.copy(fontFamily = Flex.text),
    labelLarge = base.labelLarge.copy(fontFamily = Flex.text, fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontFamily = Flex.text, fontWeight = FontWeight.SemiBold),
    labelSmall = base.labelSmall.copy(fontFamily = Flex.text, fontWeight = FontWeight.Medium),
)

/** Clock faces push the axes to their extremes: that contrast is the launcher's signature. */
object ClockType {
    /** Condensed, heavy and stretched tall, for stacked digits. Digits are ~0.27em wide. */
    val tall = TextStyle(
        fontFamily = Flex.family(800, 25f, 144f, xtra = 323f, figureHeight = 788f),
        letterSpacing = 0.02.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    )
    /** Extended and light, for a single wide line. */
    val wide = TextStyle(fontFamily = Flex.family(250, 151f, 144f), letterSpacing = (-0.01).em)
    val dialDate = TextStyle(
        fontFamily = Flex.family(800, 25f, 144f, xtra = 323f, figureHeight = 788f),
        fontSize = 96.sp,
        lineHeight = 84.sp,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    )
}
