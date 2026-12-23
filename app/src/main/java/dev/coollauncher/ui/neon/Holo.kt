package dev.coollauncher.ui.neon

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coollauncher.system.Air
import dev.coollauncher.system.Forecast
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.Strain
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import java.time.DayOfWeek
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.random.Random

/** What tapping an ad does. The jokes skip to the next one; the rest do what they say. */
enum class AdTap(val label: String) {
    Next("Next ad"), ClearRam("Clear RAM"), BatterySaver("Battery saver"), CoolDown("Stop background apps"),
    EdgeOn("Turn the edge bar on"), Shizuku("Open Shizuku"), Update("Install the update"),
    Forecast("Weather forecast"), Air("Air quality"), ScreenTime("Screen time today"), Unused("Apps you don't use"),
    Sleep("Do Not Disturb and screen off"), Alarms("Alarms"), Food("Order food"), NextSong("Next song"),
}

/** Why the edge bar isn't answering. */
enum class EdgeFault { SwitchedOff, NoShizuku }

/** Who's shouting at you. Each has its own mark, and some hang their sign the other way round. */
enum class Brand(val label: String, val mark: Mark, val flip: Boolean = false) {
    Null("NULLCORP", Mark.Eye), Mercy("MERCY MEDICAL", Mark.Cross, true), Lastlight("LASTLIGHT POWER", Mark.Bolt),
    Slurp("SLURP", Mark.Bowl, true), Tender("TENDER LOANS", Mark.Coin), Heartline("HEARTLINE", Mark.Heart, true),
    Civic("CIVIC NOTICE", Mark.Warning), Overclock("OVERCLOCK", Mark.Chip, true),
}

enum class Mark { Eye, Cross, Bolt, Bowl, Coin, Heart, Warning, Chip }

/** One hologram ad. [hue] picks a sign colour; [side] is the vertical kanji. */
data class Ad(val head: String, val body: String, val side: String, val hue: Int, val tap: AdTap = AdTap.Next, val brand: Brand = Brand.Null,
    /** Something needs you: it stays up until it's fixed or waved away. */
    val urgent: Boolean = false,
    /** A reading that also shows the city under this sky. */
    val sky: CityWeather? = null,
)

/** When each urgent ad may come back after you've dealt with it. Outlives the home screen, which game mode closes. */
object AdMemory {
    private val until = mutableStateMapOf<AdTap, Long>()
    fun quiet(tap: AdTap, minutes: Int) { until[tap] = System.currentTimeMillis() + minutes * 60_000L }
    fun isQuiet(tap: AdTap) = (until[tap] ?: 0L) > System.currentTimeMillis()
    fun clear() = until.clear()
}

// What a tapped hologram turns into.

internal fun waiting(tap: AdTap): Ad? = when (tap) {
    AdTap.Forecast -> Ad("LOOKING UP", "Hold still.", "空", 9, brand = Brand.Civic)
    AdTap.Air -> Ad("SNIFFING", "Hold your breath.", "空気", 2, brand = Brand.Mercy)
    AdTap.ScreenTime -> Ad("COUNTING", "Don't blink.", "監視", 9)
    AdTap.Update -> Ad("HOLD STILL", "Installing. The lights will go out for a second.", "手術", 5, brand = Brand.Overclock)
    else -> null
}

fun forecastAd(f: Forecast?): Ad {
    if (f == null) return Ad("NO SIGNAL", "Couldn't reach the weather. Try again in a bit.", "圏外", 13, brand = Brand.Civic)
    val rain = when {
        f.wet && f.rainAt != null -> "Easing off around ${f.rainAt}."
        f.wet -> "Rain for the next 12 hours."
        f.rainAt != null -> "Rain likely around ${f.rainAt}."
        else -> "No rain for 12 hours."
    }
    return Ad("${f.tempC}° ${f.condition.uppercase()}", "$rain High ${f.high}°, low ${f.low}°.", "天気", 9, brand = Brand.Civic, sky = cityWeather(f.condition))
}

fun airAd(a: Air?): Ad {
    if (a == null) return Ad("NO SIGNAL", "Couldn't reach the air sensors. Try again in a bit.", "圏外", 13, brand = Brand.Mercy)
    val (word, hue) = when {
        a.aqi <= 50 -> "Good. Breathe all you like." to 7
        a.aqi <= 100 -> "Moderate. Fine for most lungs." to 5
        a.aqi <= 150 -> "Bad for sensitive lungs." to 3
        a.aqi <= 200 -> "Unhealthy. Wear a mask outside." to 3
        a.aqi <= 300 -> "Very unhealthy. Stay indoors." to 1
        else -> "Hazardous. Shut the windows." to 1
    }
    return Ad("AQI ${a.aqi}", "$word PM2.5: ${a.pm25}.", "空気", hue, brand = Brand.Mercy)
}

/** [top] is app names with their time, longest first. */
fun screenTimeAd(totalMs: Long, top: List<Pair<String, Long>>): Ad =
    if (totalMs < 60_000L) Ad("NOTHING YET", "Not a minute on screen today. We're worried.", "監視", 9)
    else Ad("${span(totalMs).uppercase()} TODAY", top.joinToString(", ") { (n, ms) -> "$n ${span(ms)}" } + ".", "監視", 9)

private fun span(ms: Long): String { val m = ms / 60_000L; return if (m < 60) "${m}m" else "${m / 60}h ${m % 60}m" }


/**
 * The billboard is a targeted ad: it reads your phone the way everything in this town does.
 * Whatever is wrong right now comes first, then the moment, the sky and the street you're on,
 * then the usual noise. Nothing leaves the phone; it only looks at what home already shows.
 */
fun adsFor(phone: PhoneState, weather: CityWeather, tempC: Int?, now: LocalDateTime, district: District = District.Core, song: String? = null, edge: EdgeFault? = null, update: String? = null): List<Ad> {
    val hour = now.hour
    val night = hour >= 20 || hour < 5
    val first = buildList {
        if (phone.battery < 15 && !phone.charging) add(Ad("RUNNING ON FUMES", "Tap for battery saver.", "電力", 6, AdTap.BatterySaver, Brand.Lastlight, urgent = true))
        if (phone.hot || phone.strain == Strain.Stopped) add(Ad("RUNNING TOO HOT", "Tap to shut background apps down.", "冷却", 9, AdTap.CoolDown, Brand.Overclock, urgent = true))
        if (edge == EdgeFault.SwitchedOff) add(Ad("EDGE BAR OFFLINE", "Tap to plug it back in.", "切断", 3, AdTap.EdgeOn, Brand.Overclock, urgent = true))
        if (edge == EdgeFault.NoShizuku) add(Ad("EDGE BAR OFFLINE", "Shizuku has stopped. Tap to open it.", "切断", 3, AdTap.Shizuku, Brand.Overclock, urgent = true))
        if (phone.ramFraction > 0.80f) add(Ad("MEMORY FULL", "Tap to forget everything.", "記憶", 1, AdTap.ClearRam, urgent = true))
        if (update != null) add(Ad("NEW CHROME IN STOCK", "Version $update. Tap to install.", "入荷", 5, AdTap.Update, Brand.Overclock, urgent = true))
    }
    val rest = buildList {
        if (phone.charging) add(if (phone.battery >= 100) Ad("FULL. NOW LEAVE.", "Every extra minute is billed.", "満電", 2, brand = Brand.Lastlight) else Ad("DRINK UP", "Grid power, metered by the breath.", "充電", 2, brand = Brand.Lastlight))
        else if (phone.battery in 15..35) add(Ad("LIVING ON THE EDGE", "${phone.battery}% left. We admire that. We also sell chargers.", "残量", 3, brand = Brand.Lastlight))
        if (!song.isNullOrBlank()) add(Ad("STOP HUMMING", "$song is licensed. Tap for the next one.", "音楽", 4, AdTap.NextSong))
        when (weather) {
            CityWeather.Rain -> { add(Ad("ACID RAIN", "Umbrella ¥900. New skin ¥90,000.", "酸性雨", 9, brand = Brand.Mercy)) }
            CityWeather.Storm -> { add(Ad("STAY INDOORS", "The lightning is not covered by your plan.", "雷雨", 9, brand = Brand.Civic)); add(Ad("FREE LIGHTNING", "First strike is on us.", "落雷", 5, brand = Brand.Lastlight)) }
            CityWeather.Fog -> { add(Ad("CAN'T SEE THE SMOG?", "That's the smog.", "煙霧", 10, brand = Brand.Civic)) }
            CityWeather.Snow -> { add(Ad("IT'S NOT SNOW", "Keep your mouth closed.", "灰", 13, brand = Brand.Civic)); add(Ad("RENT A FIRE", "¥200 a minute. Warmth is extra.", "暖炉", 3, brand = Brand.Tender)) }
            CityWeather.Sakura -> { add(Ad("PETALS ARE LITTER", "Fines from ¥500 each.", "花見", 1, brand = Brand.Civic)); add(Ad("BLOSSOM SEASON", "Real trees. Viewing by the second.", "桜", 14)); add(Ad("SAKURA RAMEN", "Limited edition. Mostly bark.", "桜麺", 1, brand = Brand.Slurp)) }
            CityWeather.Clear -> add(if (night) Ad("STARS, SPONSORED", "Tonight's sky is brought to you by us.", "星空", 12) else Ad("SUN'S OUT", "Shade rates now apply.", "快晴", 5, brand = Brand.Tender))
            else -> Unit
        }
        add(Ad("DON'T LOOK UP!", "Tap for the real sky.", "空", 6, AdTap.Forecast, Brand.Civic))
        add(Ad("BREATHE LESS", "Tap to test the air outside.", "空気", 2, AdTap.Air, Brand.Mercy))
        if (tempC != null && tempC >= 36) add(Ad("${tempC}° AND RISING", "Shade is a premium feature.", "猛暑", 3, brand = Brand.Mercy))
        when (district) {
            District.Core -> { add(Ad("TRUST THE TOWER", "We can see your house from here.", "信用", 0)); add(Ad("SMILE FOR PAYROLL", "Frowning is deducted.", "笑顔", 1)) }
            District.Docks -> { add(Ad("FELL OFF A SHIP", "Genuine parts. Don't ask whose.", "密輸", 3, brand = Brand.Overclock)); add(Ad("DO NOT SWIM", "Something in the harbour already does.", "遊泳禁止", 8, brand = Brand.Civic)) }
            District.Stacks -> { add(Ad("ROOM WITH A VIEW", "Of another room. ¥70,000 a month.", "貸間", 7, brand = Brand.Tender)); add(Ad("LIFT OUT OF ORDER", "Since the last mayor. Floor 90 sends its love.", "故障", 3, brand = Brand.Civic)) }
            District.Lantern -> { add(Ad("LUCKY LANTERNS", "Luck expires at midnight.", "提灯", 8, brand = Brand.Tender)); add(Ad("HONEST NOODLES", "Never ask about the broth.", "拉麺", 0, brand = Brand.Slurp)) }
        }
        if (hour < 5) add(Ad("SLEEP IS FOR THE INSURED", "Shift starts in ${6 - hour} hours. Tap for lights out.", "不眠", 1, AdTap.Sleep, Brand.Mercy))
        if (hour in 5..9) add(Ad("RISE. GRIND. REPAY.", "Your debt is already up. Tap for alarms.", "労働", 0, AdTap.Alarms, Brand.Tender))
        if (hour in 12..14 || hour in 19..21) add(Ad("EAT SOMETHING", "Slurp. Tap to order.", "食事", 3, AdTap.Food, Brand.Slurp))
        val day = now.dayOfWeek
        if (day == DayOfWeek.MONDAY && hour < 12) add(Ad("MONDAY, AGAIN", "Ask your doctor if quitting is right for you.", "月曜", 13, brand = Brand.Mercy))
        if (day == DayOfWeek.FRIDAY && hour >= 16) add(Ad("IT'S FRIDAY", "Your weekend starts after this ad.", "金曜", 1, brand = Brand.Heartline))
        if (now.monthValue == 12 && now.dayOfMonth >= 30 || now.dayOfYear <= 2) add(Ad("NEW YEAR, SAME DEBT", "Resolutions from 9.9% a month.", "新年", 5, brand = Brand.Tender))
        add(Ad("UPGRADE YOUR EYES", "First month free. Then we take them back.", "義眼", 1, brand = Brand.Mercy))
        add(Ad("OWN NOTHING", "Tap for the apps you never open.", "賃貸", 1, AdTap.Unused))
        add(Ad("YOUR DATA MISSES YOU", "It's happier with us.", "電脳", 9))
        add(Ad("BORN AT 60 HZ?", "We can fix that. Bring cash.", "残像", 5, brand = Brand.Overclock))
        add(Ad("DREAM WITH ADS", "Skip them for ¥90 a night.", "夢", 4))
        add(Ad("WE BUY BIRTHDAYS", "Your memories, our cash. Slight scarring.", "思い出", 14, brand = Brand.Tender))
        add(Ad("YOU BLINKED", "Tap to see where today went.", "監視", 9, AdTap.ScreenTime))
    }
    // A new running order every hour, so the same ad doesn't always follow the same one.
    return first + rest.shuffled(Random(now.dayOfYear * 24 + hour))
}

/** An ad measured and ready to throw onto the city. */
class HoloArt(val ad: Ad, val head: TextLayoutResult, val body: TextLayoutResult, val brand: TextLayoutResult, val side: List<TextLayoutResult>, val height: Float)

@Composable
fun rememberHolo(ad: Ad?, widthPx: Float): HoloArt? {
    val m = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(ad, widthPx, density) {
        if (ad == null) return@remember null
        with(density) {
            val room = Constraints(maxWidth = (widthPx - 58.dp.toPx()).toInt().coerceAtLeast(1))
            val head = m.measure(ad.head, TextStyle(fontFamily = NeonType.narrow, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 30.sp), constraints = room, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val body = m.measure(ad.body, TextStyle(fontFamily = NeonType.body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp), constraints = room, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val brand = m.measure(ad.brand.label, TextStyle(fontFamily = NeonType.display, fontWeight = FontWeight.Bold, fontSize = 11.sp))
            val side = ad.side.map { m.measure(it.toString(), TextStyle(fontWeight = FontWeight.Black, fontSize = 19.sp, lineHeight = 21.sp)) }
            val h = maxOf(30.dp.toPx() + head.size.height + 5.dp.toPx() + body.size.height + 12.dp.toPx(), 34.dp.toPx() + side.sumOf { it.size.height })
            HoloArt(ad, head, body, brand, side, h)
        }
    }
}

/** Side of the tab that waves an ad away, in dp. */
internal const val HOLO_TAB = 26

/** The ad as one finished picture, redrawn only when it changes instead of 30 times a second. */
class HoloCache(val layer: GraphicsLayer) { internal var key: Any? = null }

/**
 * Draws the hologram in [r]: scan lines, a split-colour headline, and the eye that watches
 * you read it. [t] drifts a scan bar; [glitch] (1..0) tears it apart as the ad changes.
 */
fun DrawScope.drawHolo(a: HoloArt, r: Rect, c: NeonColors, t: Float, glitch: Float, power: Float, cache: HoloCache) {
    if (power < 0.3f) return // blackout
    val col = c.sign(a.ad.hue)
    val u = 1.dp.toPx()
    val lum = c.bloom * power

    // Ads that do something when tapped get a tab at the side to wave them away with.
    if (a.ad.tap != AdTap.Next) {
        val s = HOLO_TAB.dp.toPx()
        val tab = Path().apply { moveTo(r.right, r.top); lineTo(r.right + s, r.top); lineTo(r.right + s, r.top + s * 0.66f); lineTo(r.right + s * 0.66f, r.top + s); lineTo(r.right, r.top + s); close() }
        drawPath(tab, c.bg.copy(alpha = 0.72f))
        drawPath(tab, col.copy(alpha = 0.34f * lum))
        val m = Offset(r.right + s / 2, r.top + s / 2)
        val k = 4.5f * u
        drawLine(c.text, m + Offset(-k, -k), m + Offset(k, k), 1.8f * u)
        drawLine(c.text, m + Offset(k, -k), m + Offset(-k, k), 1.8f * u)
    }

    // The projector's beams, from the roofs below.
    val beam = Brush.verticalGradient(listOf(col.copy(alpha = 0.20f * lum), Color.Transparent), r.bottom, r.bottom + 54 * u)
    drawPath(Path().apply { moveTo(r.left + 10 * u, r.bottom); lineTo(r.right - 10 * u, r.bottom); lineTo(r.center.x + 16 * u, r.bottom + 54 * u); lineTo(r.center.x - 16 * u, r.bottom + 54 * u); close() }, beam)

    if (glitch <= 0.02f) {
        val key = listOf(a, c, r.size, power)
        if (cache.key != key) {
            cache.key = key
            cache.layer.compositingStrategy = CompositingStrategy.Offscreen
            // Drawn through the layer's own scope; borrowing this one would tie it to itself.
            cache.layer.record(Density(density, fontScale), layoutDirection, IntSize(ceil(r.width).toInt(), ceil(r.height).toInt())) {
                holoBody(a, Rect(Offset.Zero, r.size), c, 0f, lum)
            }
        }
        translate(r.left, r.top) { drawLayer(cache.layer) }
        // One slow bright bar.
        val by = r.top + r.height * ((t * 0.16f) % 1f)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, col.copy(alpha = 0.30f * lum), Color.Transparent), by - 14 * u, by + 14 * u), Offset(r.left, (by - 14 * u).coerceAtLeast(r.top)), Size(r.width, 28 * u.coerceAtMost(r.bottom - by + 14 * u)))
        return
    }
    clipRect(r.left - 30 * u, r.top, r.right + 30 * u, r.bottom) {
        run {
            val rnd = Random((glitch * 24).toInt() * 17 + 3)
            val n = 9
            val sh = r.height / n
            for (i in 0 until n) {
                if (rnd.nextFloat() < glitch * 0.25f) continue // a dropped line
                val dx = if (rnd.nextFloat() < 0.6f) (rnd.nextFloat() - 0.5f) * 70 * u * glitch else 0f
                clipRect(r.left - 30 * u, r.top + i * sh, r.right + 30 * u, r.top + (i + 1) * sh) { translate(left = dx) { holoBody(a, r, c, glitch, lum) } }
            }
        }
    }
}

/** Everything on the ad that holds still. */
private fun DrawScope.holoBody(a: HoloArt, r: Rect, c: NeonColors, glitch: Float, lum: Float) {
    val col = c.sign(a.ad.hue)
    val u = 1.dp.toPx()
    drawRect(c.bg.copy(alpha = 0.66f), r.topLeft, r.size)
    drawRect(Brush.verticalGradient(listOf(col.copy(alpha = 0.30f * lum), col.copy(alpha = 0.10f * lum)), r.top, r.bottom), r.topLeft, r.size)

    // Kanji down one side, cut out of a lit strip. Civic notices come with hazard tape.
    val sw = 30 * u
    val flip = a.ad.brand.flip
    val sl = if (flip) r.right - sw else r.left
    val strip = lerp(c.bg, col, 0.35f + 0.65f * c.bloom)
    drawRect(strip, Offset(sl, r.top), Size(sw, r.height))
    if (a.ad.brand == Brand.Civic) clipRect(sl, r.top, sl + 7 * u, r.bottom) {
        drawRect(c.bg, Offset(sl, r.top), Size(7 * u, r.height))
        var hz = r.top - 8 * u
        while (hz < r.bottom) { drawLine(strip, Offset(sl - 2 * u, hz + 9 * u), Offset(sl + 9 * u, hz - 2 * u), 4 * u); hz += 11 * u }
    }
    val kc = sl + sw / 2 + if (a.ad.brand == Brand.Civic) 3 * u else 0f
    var y = r.top + (r.height - a.side.sumOf { it.size.height }) / 2
    for (k in a.side) { drawText(k, color = c.bg, topLeft = Offset(kc - k.size.width / 2, y)); y += k.size.height }

    val x = r.left + 12 * u + if (flip) 0f else sw
    drawText(a.brand, color = col, topLeft = Offset(x, r.top + 9 * u))
    mark(a.ad.brand.mark, Offset(r.right - 32 * u - (if (flip) sw - 8 * u else 0f), r.top + 17 * u), 17 * u, col, c, glitch)

    val hy = r.top + 28 * u
    val split = 1.6f * u + glitch * 9 * u
    drawText(a.head, color = c.ghostA.copy(alpha = 0.85f * lum), topLeft = Offset(x - split, hy))
    drawText(a.head, color = c.ghostB.copy(alpha = 0.85f * lum), topLeft = Offset(x + split, hy))
    drawText(a.head, color = c.text, topLeft = Offset(x, hy))
    drawText(a.body, color = lerp(col, c.text, 0.55f), topLeft = Offset(x, hy + a.head.size.height + 5 * u))

    // Scan lines over everything.
    var ly = r.top
    while (ly < r.bottom) { drawRect(c.bg.copy(alpha = 0.26f), Offset(r.left, ly), Size(r.width, 1.1f * u)); ly += 3.2f * u }
    // The frame: heavy corners only.
    val k = 14 * u
    val st = 2.5f * u
    val ex = if (flip) r.left else r.right - st
    val ek = if (flip) r.left else r.right - k
    for (ey in listOf(r.top, r.bottom - st)) drawRect(col, Offset(ek, ey), Size(k, st))
    for (ey in listOf(r.top, r.bottom - k)) drawRect(col, Offset(ex, ey), Size(st, k))
}

/** The advertiser's mark. Like the eye, it shuts flat as the ad changes. */
private fun DrawScope.mark(m: Mark, at: Offset, r: Float, col: Color, c: NeonColors, shut: Float) {
    if (m == Mark.Eye) return eye(at, r, col, c, shut)
    val line = Stroke(1.6f.dp.toPx())
    val soft = col.copy(alpha = 0.35f)
    fun path(vararg xy: Float) = Path().apply { moveTo(at.x + xy[0] * r, at.y + xy[1] * r); for (i in 2 until xy.size step 2) lineTo(at.x + xy[i] * r, at.y + xy[i + 1] * r); close() }
    scale(1f, (1f - shut * 1.6f).coerceIn(0.06f, 1f), at) {
        when (m) {
            Mark.Cross -> path(-0.26f, -0.8f, 0.26f, -0.8f, 0.26f, -0.26f, 0.8f, -0.26f, 0.8f, 0.26f, 0.26f, 0.26f, 0.26f, 0.8f, -0.26f, 0.8f, -0.26f, 0.26f, -0.8f, 0.26f, -0.8f, -0.26f, -0.26f, -0.26f)
                .let { drawPath(it, soft); drawPath(it, col, style = line) }
            Mark.Bolt -> path(0.25f, -0.95f, -0.62f, 0.14f, -0.06f, 0.14f, -0.25f, 0.95f, 0.62f, -0.16f, 0.06f, -0.16f).let { drawPath(it, soft); drawPath(it, col, style = line) }
            Mark.Warning -> { path(0f, -0.85f, 0.92f, 0.75f, -0.92f, 0.75f).let { drawPath(it, soft); drawPath(it, col, style = line) }
                drawRect(c.text, at + Offset(-0.09f * r, -0.30f * r), Size(0.18f * r, 0.55f * r)); drawRect(c.text, at + Offset(-0.09f * r, 0.38f * r), Size(0.18f * r, 0.18f * r)) }
            Mark.Coin -> { drawCircle(soft, r * 0.82f, at); drawCircle(col, r * 0.82f, at, style = line)
                for ((x0, y0, x1, y1) in listOf(listOf(-0.36f, -0.46f, 0f, 0.02f), listOf(0.36f, -0.46f, 0f, 0.02f), listOf(0f, 0.02f, 0f, 0.52f), listOf(-0.32f, 0.10f, 0.32f, 0.10f), listOf(-0.32f, 0.30f, 0.32f, 0.30f)))
                    drawLine(c.text, at + Offset(x0 * r, y0 * r), at + Offset(x1 * r, y1 * r), line.width) }
            Mark.Heart -> { val p = Path().apply { moveTo(at.x, at.y + 0.80f * r); cubicTo(at.x - 1.5f * r, at.y - 0.20f * r, at.x - 0.62f * r, at.y - 1.15f * r, at.x, at.y - 0.38f * r); cubicTo(at.x + 0.62f * r, at.y - 1.15f * r, at.x + 1.5f * r, at.y - 0.20f * r, at.x, at.y + 0.80f * r); close() }
                drawPath(p, soft); drawPath(p, col, style = line)
                // Cracked, naturally.
                val z = Path().apply { moveTo(at.x, at.y - 0.38f * r); lineTo(at.x - 0.18f * r, at.y - 0.05f * r); lineTo(at.x + 0.14f * r, at.y + 0.15f * r); lineTo(at.x, at.y + 0.50f * r) }
                drawPath(z, c.text, style = line) }
            Mark.Bowl -> { val p = Path().apply { moveTo(at.x - 0.92f * r, at.y - 0.02f * r); lineTo(at.x + 0.92f * r, at.y - 0.02f * r); quadraticTo(at.x + 0.78f * r, at.y + 0.82f * r, at.x + 0.30f * r, at.y + 0.82f * r); lineTo(at.x - 0.30f * r, at.y + 0.82f * r); quadraticTo(at.x - 0.78f * r, at.y + 0.82f * r, at.x - 0.92f * r, at.y - 0.02f * r); close() }
                drawPath(p, soft); drawPath(p, col, style = line)
                drawLine(col, at + Offset(0.10f * r, -0.06f * r), at + Offset(0.80f * r, -0.95f * r), line.width); drawLine(col, at + Offset(0.34f * r, -0.06f * r), at + Offset(1.0f * r, -0.80f * r), line.width)
                for (k in 0..1) { val s = Path().apply { moveTo(at.x + (-0.55f + k * 0.38f) * r, at.y - 0.20f * r); quadraticTo(at.x + (-0.80f + k * 0.38f) * r, at.y - 0.45f * r, at.x + (-0.52f + k * 0.38f) * r, at.y - 0.62f * r); quadraticTo(at.x + (-0.32f + k * 0.38f) * r, at.y - 0.78f * r, at.x + (-0.52f + k * 0.38f) * r, at.y - 0.95f * r) }; drawPath(s, c.text, style = line) } }
            Mark.Chip -> { for (k in -1..1) { val o = k * 0.36f * r; drawLine(col, at + Offset(o, -0.92f * r), at + Offset(o, 0.92f * r), line.width); drawLine(col, at + Offset(-0.92f * r, o), at + Offset(0.92f * r, o), line.width) }
                drawRect(c.bg, at + Offset(-0.60f * r, -0.60f * r), Size(1.2f * r, 1.2f * r)); drawRect(soft, at + Offset(-0.60f * r, -0.60f * r), Size(1.2f * r, 1.2f * r)); drawRect(col, at + Offset(-0.60f * r, -0.60f * r), Size(1.2f * r, 1.2f * r), style = line)
                drawRect(c.text, at + Offset(-0.18f * r, -0.18f * r), Size(0.36f * r, 0.36f * r)) }
            Mark.Eye -> Unit
        }
    }
}

/** A machine eye. It shuts as the ad changes and opens on the next one. */
private fun DrawScope.eye(at: Offset, r: Float, col: Color, c: NeonColors, shut: Float) {
    val open = (1f - shut * 1.6f).coerceIn(0.06f, 1f)
    val lid = Path().apply {
        moveTo(at.x - r * 1.25f, at.y); quadraticTo(at.x, at.y - r * 1.25f * open, at.x + r * 1.25f, at.y); quadraticTo(at.x, at.y + r * 1.25f * open, at.x - r * 1.25f, at.y); close()
    }
    clipPath(lid) {
        drawCircle(col.copy(alpha = 0.35f), r * 0.62f, at)
        for (k in 0..3) drawArc(col, k * 90f + 14f, 56f, false, Offset(at.x - r * 0.46f, at.y - r * 0.46f), Size(r * 0.92f, r * 0.92f), style = Stroke(r * 0.15f))
        drawCircle(c.text, r * 0.17f, at)
    }
    drawPath(lid, col, style = Stroke(1.5.dp.toPx()))
}
