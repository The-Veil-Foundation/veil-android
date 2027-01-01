package dev.local.veil.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Only the display label is inspected. An IP address is not a reliable country hint. */
internal enum class Scenery(
    val flags: String,
    codes: String,
    keywords: String,
    val skyTop: Color,
    val skyMid: Color,
    val skyBot: Color,
    val land: Color,
    val accent: Color,
    val sunX: Float,
    val sunY: Float,
    val sunR: Float,
    val hasWater: Boolean = true,
    val hasAurora: Boolean = false,
) {
    WINDMILL(
        flags = "🇳🇱",
        codes = "nl",
        keywords = "netherlands|holland|amsterdam|rotterdam|roosendaal|нидерланды|голландия|амстердам|роттердам",
        skyTop = Color(0xFF3C3E8C), skyMid = Color(0xFF9B6AA8), skyBot = Color(0xFFFFBC80),
        land = Color(0xFF251942), accent = Color(0xFFFFE7A8),
        sunX = 255f, sunY = 112f, sunR = 28f,
    ),
    BERLIN(
        flags = "🇩🇪",
        codes = "de",
        keywords = "germany|deutschland|berlin|frankfurt|munich|hamburg|düsseldorf|dusseldorf|германия|берлин|франкфурт|мюнхен|гамбург",
        skyTop = Color(0xFF1D447D), skyMid = Color(0xFF5A78A8), skyBot = Color(0xFFFFB970),
        land = Color(0xFF14233E), accent = Color(0xFFFFD98E),
        sunX = 286f, sunY = 108f, sunR = 26f, hasWater = false,
    ),
    PARIS(
        flags = "🇫🇷",
        codes = "fr",
        keywords = "france|paris|marseille|франция|париж|марсель",
        skyTop = Color(0xFF3F3A7A), skyMid = Color(0xFF9F6B94), skyBot = Color(0xFFFFB49A),
        land = Color(0xFF28173D), accent = Color(0xFFFFE2B3),
        sunX = 292f, sunY = 118f, sunR = 30f,
    ),
    LONDON(
        flags = "🇬🇧",
        codes = "gb|uk",
        keywords = "united kingdom|britain|england|london|manchester|великобритания|лондон|англия",
        skyTop = Color(0xFF243665), skyMid = Color(0xFF68769F), skyBot = Color(0xFFFFC88E),
        land = Color(0xFF131D36), accent = Color(0xFFFFE59E),
        sunX = 245f, sunY = 106f, sunR = 24f,
    ),
    NEW_YORK(
        flags = "🇺🇸",
        codes = "us",
        keywords = "usa|united states|new york|los angeles|chicago|miami|seattle|dallas|ashburn|phoenix|silicon valley|сша|нью-йорк|лос-анджелес|чикаго|майами",
        skyTop = Color(0xFF242A69), skyMid = Color(0xFF7D4E8C), skyBot = Color(0xFFFA9D78),
        land = Color(0xFF171538), accent = Color(0xFFFFE09E),
        sunX = 296f, sunY = 118f, sunR = 30f,
    ),
    FUJI(
        flags = "🇯🇵",
        codes = "jp",
        keywords = "japan|tokyo|osaka|япония|токио|осака",
        skyTop = Color(0xFF56438A), skyMid = Color(0xFFBE7EA9), skyBot = Color(0xFFFFD0C2),
        land = Color(0xFF2D153B), accent = Color(0xFFFFF0D6),
        sunX = 304f, sunY = 96f, sunR = 28f,
    ),
    ALPINE(
        flags = "🇨🇭🇦🇹🇳🇴🇳🇿",
        codes = "ch|at|no|nz",
        keywords = "switzerland|zurich|geneva|austria|vienna|norway|oslo|new zealand|швейцария|цюрих|женева|австрия|вена|норвегия|осло|новая зеландия",
        skyTop = Color(0xFF215499), skyMid = Color(0xFF6EA1CF), skyBot = Color(0xFFFFE0A6),
        land = Color(0xFF10294F), accent = Color(0xFFFFF3D1),
        sunX = 248f, sunY = 94f, sunR = 24f,
    ),
    NORDIC(
        flags = "🇫🇮🇸🇪🇮🇸🇩🇰",
        codes = "fi|se|is|dk",
        keywords = "finland|helsinki|sweden|stockholm|iceland|reykjavik|denmark|copenhagen|финляндия|хельсинки|швеция|стокгольм|исландия|дания|копенгаген",
        skyTop = Color(0xFF071B36), skyMid = Color(0xFF0F4466), skyBot = Color(0xFF4ADBB8),
        land = Color(0xFF072235), accent = Color(0xFFFFE39C),
        sunX = 224f, sunY = 62f, sunR = 16f, hasAurora = true,
    ),
    ISTANBUL(
        flags = "🇹🇷",
        codes = "tr",
        keywords = "turkey|türkiye|turkiye|istanbul|ankara|турция|стамбул",
        skyTop = Color(0xFF1A4E82), skyMid = Color(0xFF7D749E), skyBot = Color(0xFFFFB470),
        land = Color(0xFF192440), accent = Color(0xFFFFE099),
        sunX = 294f, sunY = 116f, sunR = 30f,
    ),
    MOSCOW(
        flags = "🇷🇺",
        codes = "ru",
        keywords = "russia|moscow|saint petersburg|россия|москва|санкт-петербург|петербург|спб",
        skyTop = Color(0xFF283B82), skyMid = Color(0xFF8B689E), skyBot = Color(0xFFFFA499),
        land = Color(0xFF23173D), accent = Color(0xFFFFE1A1),
        sunX = 296f, sunY = 114f, sunR = 28f,
    ),
    DUBAI(
        flags = "🇦🇪",
        codes = "ae",
        keywords = "uae|dubai|abu dhabi|оаэ|дубай",
        skyTop = Color(0xFF5C296B), skyMid = Color(0xFFC05B7A), skyBot = Color(0xFFFFCE75),
        land = Color(0xFF331733), accent = Color(0xFFFFE6A3),
        sunX = 306f, sunY = 116f, sunR = 32f,
    ),
    COAST(
        flags = "🇬🇷🇪🇸🇵🇹🇮🇹🇨🇾🇭🇷🇲🇹",
        codes = "gr|es|pt|it|cy|hr|mt",
        keywords = "greece|athens|spain|madrid|barcelona|portugal|lisbon|italy|milan|rome|cyprus|croatia|malta|греция|афины|испания|мадрид|барселона|португалия|лиссабон|италия|милан|рим|кипр|хорватия|мальта",
        skyTop = Color(0xFF1655A8), skyMid = Color(0xFF4CA2D9), skyBot = Color(0xFFFFE2B3),
        land = Color(0xFF123763), accent = Color(0xFFFFF5DB),
        sunX = 248f, sunY = 84f, sunR = 24f,
    ),
    OLD_TOWN(
        flags = "🇵🇱🇨🇿🇱🇻🇱🇹🇪🇪🇷🇴🇭🇺🇧🇪🇧🇬🇷🇸🇦🇲🇬🇪🇸🇰🇮🇪🇲🇩🇱🇺🇸🇮🇦🇿",
        codes = "pl|cz|lv|lt|ee|ro|hu|be|bg|rs|am|ge|sk|ie|md|lu|si|az",
        keywords = "poland|warsaw|czechia|prague|latvia|riga|lithuania|vilnius|estonia|tallinn|romania|bucharest|hungary|budapest|belgium|brussels|bulgaria|sofia|serbia|belgrade|armenia|yerevan|georgia|tbilisi|slovakia|bratislava|ireland|dublin|moldova|chisinau|luxembourg|slovenia|ljubljana|azerbaijan|baku|польша|варшава|чехия|прага|латвия|рига|литва|вильнюс|эстония|таллин|румыния|венгрия|бельгия|болгария|сербия|армения|ереван|грузия|тбилиси|словакия|ирландия|дублин|молдова|люксембург|словения|азербайджан|баку",
        skyTop = Color(0xFF284573), skyMid = Color(0xFF83799C), skyBot = Color(0xFFFFBA94),
        land = Color(0xFF1E2142), accent = Color(0xFFFFE29E),
        sunX = 286f, sunY = 114f, sunR = 26f,
    ),
    CITY(
        flags = "🇭🇰🇰🇷🇹🇼🇨🇳🇰🇿",
        codes = "hk|kr|tw|cn|kz",
        keywords = "hong kong|korea|south korea|seoul|taiwan|taipei|china|beijing|shanghai|kazakhstan|almaty|astana|гонконг|корея|южная корея|сеул|тайвань|тайбэй|китай|казахстан|алматы|астана",
        skyTop = Color(0xFF2B2475), skyMid = Color(0xFF884F9E), skyBot = Color(0xFFF797C0),
        land = Color(0xFF1A133B), accent = Color(0xFFFFE3B0),
        sunX = 298f, sunY = 114f, sunR = 26f,
    ),
    SINGAPORE(
        flags = "🇸🇬",
        codes = "sg",
        keywords = "singapore|сингапур",
        skyTop = Color(0xFF1F256E), skyMid = Color(0xFF7D4F9E), skyBot = Color(0xFFFF98B0),
        land = Color(0xFF14153B), accent = Color(0xFFFFE6A8),
        sunX = 300f, sunY = 114f, sunR = 28f,
    ),
    SYDNEY(
        flags = "🇦🇺",
        codes = "au",
        keywords = "australia|sydney|melbourne|австралия|сидней|мельбурн",
        skyTop = Color(0xFF185094), skyMid = Color(0xFF6893BD), skyBot = Color(0xFFFFCA8A),
        land = Color(0xFF112A4E), accent = Color(0xFFFFF0C4),
        sunX = 298f, sunY = 108f, sunR = 28f,
    ),
    TAJ(
        flags = "🇮🇳",
        codes = "in",
        keywords = "india|mumbai|delhi|bangalore|chennai|индия|мумбаи|дели",
        skyTop = Color(0xFF6E3C7D), skyMid = Color(0xFFD17C8C), skyBot = Color(0xFFFFD494),
        land = Color(0xFF381B3E), accent = Color(0xFFFFF1CE),
        sunX = 298f, sunY = 110f, sunR = 32f,
    ),
    CANADA(
        flags = "🇨🇦",
        codes = "ca",
        keywords = "canada|toronto|montreal|vancouver|канада|торонто|монреаль|ванкувер",
        skyTop = Color(0xFF243C7A), skyMid = Color(0xFF9E5A78), skyBot = Color(0xFFFFB97A),
        land = Color(0xFF1C1B3D), accent = Color(0xFFFFE3A3),
        sunX = 296f, sunY = 114f, sunR = 26f,
    ),
    UKRAINE(
        flags = "🇺🇦",
        codes = "ua",
        keywords = "ukraine|kyiv|kiev|lviv|украина|киев|львов",
        skyTop = Color(0xFF1E529E), skyMid = Color(0xFF6E94C4), skyBot = Color(0xFFFFD882),
        land = Color(0xFF162C4F), accent = Color(0xFFFFF0AD),
        sunX = 294f, sunY = 116f, sunR = 28f,
    ),
    TROPICS(
        flags = "🇹🇭🇻🇳🇲🇾🇮🇩🇵🇭",
        codes = "th|vn|my|id|ph",
        keywords = "thailand|bangkok|vietnam|hanoi|ho chi minh|malaysia|kuala lumpur|indonesia|jakarta|bali|philippines|manila|таиланд|бангкок|вьетнам|малайзия|индонезия|бали|филиппины",
        skyTop = Color(0xFF125478), skyMid = Color(0xFF49A3A3), skyBot = Color(0xFFFFD08A),
        land = Color(0xFF0D2C3D), accent = Color(0xFFFFE9A8),
        sunX = 290f, sunY = 112f, sunR = 28f,
    ),
    RIO(
        flags = "🇧🇷🇦🇷🇲🇽🇨🇱",
        codes = "br|ar|mx|cl",
        keywords = "brazil|sao paulo|rio|argentina|buenos aires|mexico|chile|santiago|бразилия|аргентина|мексика|чили",
        skyTop = Color(0xFF1B5A96), skyMid = Color(0xFF7F8BB8), skyBot = Color(0xFFFFC485),
        land = Color(0xFF132D4B), accent = Color(0xFFFFE8A8),
        sunX = 256f, sunY = 110f, sunR = 28f,
    ),
    PYRAMIDS(
        flags = "🇪🇬🇸🇦🇶🇦🇮🇱",
        codes = "eg|sa|qa|il",
        keywords = "egypt|cairo|saudi arabia|riyadh|qatar|doha|israel|tel aviv|jerusalem|египет|каир|саудовская аравия|катар|доха|израиль|тель-авив",
        skyTop = Color(0xFF633069), skyMid = Color(0xFFC7696B), skyBot = Color(0xFFFFD27A),
        land = Color(0xFF3B1C30), accent = Color(0xFFFFEBB0),
        sunX = 274f, sunY = 114f, sunR = 34f, hasWater = false,
    ),
    SAVANNA(
        flags = "🇿🇦🇳🇬🇰🇪",
        codes = "za|ng|ke",
        keywords = "south africa|johannesburg|cape town|nigeria|lagos|kenya|nairobi|юар|нигерия|кения",
        skyTop = Color(0xFF5E2B5C), skyMid = Color(0xFFC96355), skyBot = Color(0xFFFFC96B),
        land = Color(0xFF2F1524), accent = Color(0xFFFFE89E),
        sunX = 288f, sunY = 118f, sunR = 36f, hasWater = false,
    ),
    ;

    private val flagList = flags.chunked(4)
    private val keywordRegex = Regex("(?<![а-яёa-z])(?:$keywords)(?![а-яёa-z])")
    private val codeRegex = Regex("(?<![а-яёa-z])(?:$codes)(?![а-яёa-z])")

    companion object {
        fun detect(name: String): Scenery? {
            if (name.isBlank()) return null
            // Priority 1: flag emoji always wins.
            entries.firstOrNull { it.flagList.any(name::contains) }?.let { return it }
            val text = name.lowercase()
            // Priority 2: spelled-out country or city names beat short ISO codes like "in", "no", "at", "my".
            entries.firstOrNull { it.keywordRegex.containsMatchIn(text) }?.let { return it }
            // Priority 3: 2-letter ISO codes (e.g. "de01", "NL 1").
            return entries.firstOrNull { it.codeRegex.containsMatchIn(text) }
        }
    }
}

/** Shared vector artwork for the Compose card, server avatars, and launcher RemoteViews. */
internal fun renderScenery(scene: Scenery, night: Boolean, width: Int, height: Int): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
        scale(width / 400f, height / 200f, Offset.Zero) { drawLandscape(scene, night) }
    }
    return bitmap
}

private fun DrawScope.drawLandscape(scene: Scenery, night: Boolean) {
    val top = if (night) lerp(scene.skyTop, Color(0xFF060A1E), 0.72f) else scene.skyTop
    val midSky = if (night) lerp(scene.skyMid, Color(0xFF0E1738), 0.68f) else scene.skyMid
    val bot = if (night) lerp(scene.skyBot, scene.skyTop, 0.62f) else scene.skyBot
    val ink = if (night) lerp(scene.land, Color(0xFF050712), 0.42f) else scene.land
    val near = lerp(ink, Color.Black, 0.22f)
    val layerMid = lerp(ink, bot, 0.26f)
    val layerFar = lerp(ink, bot, 0.50f)
    val glow = scene.accent
    val waterTop = lerp(ink, bot, 0.34f)
    val waterBot = lerp(ink, Color(0xFF050814), 0.28f)

    fun path(d: String, fill: Color = ink) = drawPath(PathParser().parsePathString(d).toPath(), fill)
    fun strokePath(d: String, color: Color, width: Float, roundCap: Boolean = false) = drawPath(
        PathParser().parsePathString(d).toPath(),
        color,
        style = Stroke(width = width, cap = if (roundCap) StrokeCap.Round else StrokeCap.Butt),
    )
    fun rect(x: Float, y: Float, w: Float, h: Float, color: Color = ink, rx: Float = 0f) {
        if (rx > 0f) {
            drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(rx, rx))
        } else {
            drawRect(color, Offset(x, y), Size(w, h))
        }
    }
    fun disc(x: Float, y: Float, r: Float, color: Color) = drawCircle(color, r, Offset(x, y))
    fun pine(x: Float, y: Float, h: Float, fill: Color = near) {
        for (i in 0..2) {
            val r = h * (i + 2.4f) / 14f
            val y1 = y - h + i * h * 0.26f
            val y2 = y - h * 0.52f + i * h * 0.26f
            path("M$x,$y1 L${x - r},$y2 H${x + r}Z", fill)
        }
    }
    fun palm(x: Float, y: Float, h: Float, lean: Float, fill: Color = near) {
        val tx = x + lean
        val ty = y - h
        path(
            "M${x - 2.2f},$y Q${x + lean * 0.35f},${y - h * 0.55f} $tx,$ty " +
                "L${tx + 2.4f},${ty + 1f} Q${x + lean * 0.35f + 3f},${y - h * 0.55f} ${x + 2.2f},$y Z",
            fill,
        )
        path("M${tx + 1f},$ty Q${tx - 14f},${ty - 10f} ${tx - 24f},${ty + 2f} Q${tx - 12f},${ty - 3f} ${tx + 1f},${ty + 2f}Z", fill)
        path("M${tx + 1f},$ty Q${tx - 10f},${ty - 17f} ${tx - 20f},${ty - 11f} Q${tx - 8f},${ty - 10f} ${tx + 1f},${ty + 1f}Z", fill)
        path("M${tx + 1f},$ty Q${tx + 4f},${ty - 18f} ${tx + 17f},${ty - 14f} Q${tx + 7f},${ty - 11f} ${tx + 1f},${ty + 1f}Z", fill)
        path("M${tx + 1f},$ty Q${tx + 16f},${ty - 12f} ${tx + 26f},${ty - 1f} Q${tx + 14f},${ty - 4f} ${tx + 1f},${ty + 2f}Z", fill)
        path("M${tx + 1f},${ty + 1f} Q${tx + 13f},${ty + 2f} ${tx + 20f},${ty + 12f} Q${tx + 10f},${ty + 6f} ${tx + 1f},${ty + 3f}Z", fill)
    }

    // 1. Multi-stop sky gradient + soft radial sun halo
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(0f to top, 0.54f to midSky, 1f to bot),
            startY = 0f,
            endY = 155f,
        ),
        size = Size(400f, 200f),
    )
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to (if (night) Color(0xFFDCE7FF) else glow).copy(alpha = if (night) 0.26f else 0.46f),
                0.45f to bot.copy(alpha = 0.16f),
                1f to bot.copy(alpha = 0f),
            ),
            center = Offset(scene.sunX, scene.sunY),
            radius = scene.sunR * 3.1f,
        ),
        size = Size(400f, 170f),
    )

    // 2. Aurora ribbons (Nordic)
    if (scene.hasAurora) {
        path("M-10,58 Q70,18 165,48 T340,22 T420,42 L420,76 Q335,44 235,74 T75,54 T-10,82Z", Color(0x4764FFDA))
        path("M20,28 Q120,66 230,30 T410,18 L410,44 Q305,72 200,52 T20,56Z", Color(0x3880F5FF))
        path("M130,12 Q235,54 360,8 L410,20 L410,36 Q290,68 180,34Z", Color(0x29A8FFCE))
    }

    // 3. Stars (night or aurora)
    if (night || scene.hasAurora) {
        for (i in 0 until 48) {
            val sx = ((i * 83 + 17) % 396 + 2).toFloat()
            val sy = ((i * 41 + 9) % 86 + 4).toFloat()
            val sr = when {
                i % 7 == 0 -> 1.2f
                i % 3 == 0 -> 0.8f
                else -> 0.5f
            }
            disc(sx, sy, sr, Color.White.copy(alpha = if (i % 7 == 0) 0.85f else 0.5f))
        }
    }

    // 4. Sun or crescent moon
    if (night) {
        disc(scene.sunX, scene.sunY, scene.sunR * 0.62f, Color(0xFFF3F5FF))
        disc(
            scene.sunX - scene.sunR * 0.24f,
            scene.sunY - scene.sunR * 0.14f,
            scene.sunR * 0.54f,
            lerp(top, midSky, 0.55f),
        )
    } else {
        disc(scene.sunX, scene.sunY, scene.sunR * 1.38f, glow.copy(alpha = 0.18f))
        disc(scene.sunX, scene.sunY, scene.sunR, glow)
    }

    // 5. Soft wispy clouds (non-aurora scenes)
    if (!scene.hasAurora) {
        path("M35,56 Q62,48 92,55 T152,53 Q120,61 35,59Z", Color.White.copy(alpha = if (night) 0.08f else 0.18f))
        path("M195,40 Q235,32 276,40 T345,37 Q302,46 195,43Z", Color.White.copy(alpha = if (night) 0.07f else 0.15f))
    }

    // 6. Scene-specific hero landmarks positioned right-of-center (clear zone in StatusCard + visible in 44dp CenterEnd avatar)
    when (scene) {
        Scenery.WINDMILL -> {
            path("M0,136 Q95,129 210,136 T400,132 V200 H0Z", layerFar)
            path("M18,144 V120 L26,112 L34,120 V144 H42 V124 L50,116 L58,124 V144 H66 V118 L73,111 L80,118 V144Z", layerMid)
            path("M0,145 Q120,138 245,146 T400,141 V200 H0Z", layerMid)
            path("M284,154 L294,95 Q306,82 318,95 L328,154Z", ink)
            rect(287f, 124f, 38f, 3.5f, ink)
            path("M302,154 V141 Q306,136 310,141 V154Z", glow)
            rect(303f, 108f, 6f, 7f, glow, rx = 1f)
            for (i in 0..3) {
                drawContext.canvas.save()
                drawContext.canvas.translate(306f, 95f)
                drawContext.canvas.rotate(i * 90f + 36f)
                rect(-1.4f, -56f, 2.8f, 58f, ink)
                path("M1.4,-54 H12 L10,-14 H1.4Z", ink.copy(alpha = 0.72f))
                for (sy in listOf(-48f, -38f, -28f, -18f)) {
                    rect(1.4f, sy, 9.4f, 1.3f, glow.copy(alpha = 0.45f))
                }
                drawContext.canvas.restore()
            }
            disc(306f, 95f, 4.2f, glow)
            path("M178,148 L192,124 L203,148Z M194,127 L194,145 H206Z", layerMid)
            path("M172,150 H212 L205,155 H179Z", ink)
        }

        Scenery.BERLIN -> {
            path("M0,144 V124 H24 V116 H46 V128 H72 V110 H96 V130 H126 V118 H155 V132 H188 V120 H214 V144Z", layerFar)
            path("M210,146 V126 H244 V118 H274 V130 H348 V120 H376 V128 H400 V146Z", layerMid)
            path("M312,156 L316.2,72 H319.8 L324,156Z", ink)
            path("M317.2,24 L318,22 L318.8,24 L319.4,56 H316.6Z", ink)
            disc(318f, 69f, 14.5f, ink)
            rect(304f, 67.5f, 28f, 3f, glow)
            strokePath("M308,61 Q318,55.5 328,61", Color.White.copy(alpha = 0.35f), width = 1.3f, roundCap = true)
            rect(226f, 120f, 62f, 6f, ink)
            rect(234f, 114f, 46f, 6f, ink)
            path("M249,114 L252,107 L257,104 L262,107 L265,114Z", ink)
            var cx = 229f
            while (cx <= 284.5f) {
                rect(cx, 126f, 4.5f, 28f, ink)
                cx += 10.6f
            }
            var gx = 234.5f
            while (gx <= 277.5f) {
                rect(gx, 132f, 4.2f, 22f, glow.copy(alpha = 0.25f))
                gx += 10.6f
            }
            path("M0,152 Q110,146 250,152 T400,148 V200 H0Z", near)
        }

        Scenery.PARIS -> {
            path("M0,148 V124 L18,118 H44 L54,126 H86 V118 Q98,105 110,118 V126 H148 L160,120 H196 V148Z", layerFar)
            path("M0,152 V132 H48 V126 H82 V134 H158 V128 H215 V152Z", layerMid)
            path("M266,154 Q295,122 303.2,40 H308.8 Q317,122 346,154 H331 Q319,134 306,134 Q293,134 281,154Z", ink)
            rect(305f, 24f, 2f, 18f, ink)
            rect(299f, 44f, 14f, 3.5f, ink)
            rect(291f, 95f, 30f, 4.5f, ink)
            rect(279f, 121f, 54f, 5.5f, ink)
            path("M306,56 L302,92 H310Z", lerp(midSky, bot, 0.25f))
            path("M306,102 L296,118 H316Z", lerp(midSky, bot, 0.65f))
            disc(306f, 30f, 2f, glow)
            rect(295f, 96.5f, 22f, 1.5f, glow)
            rect(284f, 123f, 44f, 1.6f, glow)
            path("M0,147 H248 V156 H0Z", ink)
            for (ax in listOf(18, 76, 134, 192)) {
                path("M$ax,156 Q${ax + 20},142 ${ax + 40},156Z", waterTop)
            }
        }

        Scenery.LONDON -> {
            drawCircle(layerMid, 32f, Offset(196f, 116f), style = Stroke(width = 2.6f))
            drawCircle(layerMid, 24f, Offset(196f, 116f), style = Stroke(width = 1f))
            for (i in 0 until 12) {
                val rad = i * PI / 6.0
                val ex = (196.0 + cos(rad) * 32.0).toFloat()
                val ey = (116.0 + sin(rad) * 32.0).toFloat()
                drawLine(layerMid, Offset(196f, 116f), Offset(ex, ey), strokeWidth = 0.9f)
                disc(ex, ey, 2.2f, layerMid)
            }
            path("M180,152 L196,116 L210,152Z", layerMid)
            path("M230,152 V120 L236,114 L242,120 V124 H304 V152Z", ink)
            for (wx in 246..296 step 8) rect(wx.toFloat(), 130f, 3.5f, 11f, glow.copy(alpha = 0.7f), rx = 1f)
            path("M312,154 V66 H308 L314,59 L326,24 L338,59 L344,66 H340 V154Z", ink)
            rect(309f, 66f, 34f, 3f, ink)
            rect(310f, 92f, 32f, 3.5f, ink)
            disc(326f, 79f, 9.5f, glow)
            rect(325.2f, 71.5f, 1.6f, 8f, ink)
            rect(326f, 78.2f, 6f, 1.6f, ink)
            for (bx in 316..334 step 5) rect(bx.toFloat(), 99f, 2f, 46f, glow.copy(alpha = 0.16f))
            path("M356,152 V114 L362,102 L368,114 V152Z M388,152 V114 L394,102 L400,114 V152Z", layerFar)
            rect(364f, 118f, 28f, 3f, layerFar)
        }

        Scenery.NEW_YORK -> {
            path("M0,152 V112 H18 V124 H36 V100 H54 V120 H74 V108 H92 V132 H120 V116 H148 V126 H178 V104 H198 V152Z", layerFar)
            path("M58,152 V102 H72 V152Z M156,152 V106 H168 V152Z", layerMid)
            rect(61f, 114f, 4f, 14f, bot, rx = 2f)
            rect(66f, 114f, 4f, 14f, bot, rx = 2f)
            strokePath("M0,136 Q32,126 65,104 Q114,136 162,108 Q186,126 210,138", layerMid, width = 1.8f)
            rect(0f, 138f, 212f, 3.5f, layerMid)
            path("M210,152 V114 H232 V96 H252 V120 H268 V152Z", layerMid)
            path("M344,152 V108 H366 V94 H384 V116 H400 V152Z", layerMid)
            path("M254,154 L261,60 H273 L280,154Z", ink)
            rect(266.2f, 34f, 1.6f, 26f, ink)
            path("M261,60 L267,154 L273,60Z", glow.copy(alpha = 0.12f))
            rect(296f, 94f, 40f, 60f, ink)
            rect(302f, 74f, 28f, 24f, ink)
            rect(308f, 60f, 16f, 16f, ink)
            rect(312f, 48f, 8f, 13f, ink)
            rect(315f, 22f, 2f, 27f, ink)
            for (wx in 301..331 step 5) {
                for (wy in 99..144 step 7) {
                    if ((wx + wy) % 3 != 0) rect(wx.toFloat(), wy.toFloat(), 2.4f, 3.5f, glow.copy(alpha = 0.65f))
                }
            }
            for (wx in 306..326 step 5) rect(wx.toFloat(), 79f, 2f, 11f, glow.copy(alpha = 0.55f))
        }

        Scenery.FUJI -> {
            path("M0,136 Q80,118 165,134 T320,128 L400,138 V200 H0Z", layerFar)
            path("M175,154 Q264,122 298,60 H326 Q356,118 420,152 V170 H175Z", layerMid)
            path(
                "M272,96 Q288,78 298,60 H326 Q336,78 352,96 L337,88 L328,99 L314,87 L300,101 L290,89Z",
                Color.White.copy(alpha = if (night) 0.62f else 0.88f),
            )
            path("M326,60 Q352,110 400,146 L352,96 Q336,78 326,60Z", glow.copy(alpha = 0.14f))
            path("M150,144 Q255,137 345,143 T410,140 V152 H150Z", bot.copy(alpha = 0.32f))
            path("M224,104 Q256,112 288,104 L284,111 H228Z", ink)
            rect(232f, 116f, 48f, 3.8f, ink)
            rect(253.5f, 110f, 5f, 8f, ink)
            path("M239,110 H244.5 L241.5,156 H235.5Z", ink)
            path("M267.5,110 H273 L276.5,156 H270.5Z", ink)
            pine(16f, 154f, 42f, near)
            pine(34f, 156f, 32f, near)
            pine(382f, 156f, 38f, near)
        }

        Scenery.ALPINE -> {
            path("M0,124 L56,82 L118,116 L178,76 L240,124 L400,136 V200 H0Z", layerFar)
            path("M196,154 L288,68 Q304,48 314,36 Q320,48 332,74 L406,144 V170 H196Z", ink)
            path(
                "M288,68 Q304,48 314,36 L306,86 L284,106 L292,84 L268,96Z",
                Color.White.copy(alpha = if (night) 0.58f else 0.86f),
            )
            path("M314,36 Q320,48 332,74 L354,102 L332,90 L322,102 L308,84Z", bot.copy(alpha = 0.32f))
            path("M0,148 Q68,128 150,148 T260,152 V200 H0Z", layerMid)
            path("M68,144 L92,126 L118,144 H112 V154 H74 V144Z", ink)
            rect(84f, 142f, 6f, 6f, glow)
            rect(96f, 142f, 6f, 6f, glow)
            for ((px, ph) in listOf(12f to 44f, 28f to 34f, 45f to 28f, 132f to 30f, 364f to 34f, 380f to 46f, 394f to 38f)) {
                pine(px, 155f, ph, near)
            }
        }

        Scenery.NORDIC -> {
            path("M0,130 L58,76 L116,120 L180,88 L236,134 L400,136 V200 H0Z", layerFar)
            path("M222,152 L292,72 L322,94 L358,58 L408,136 V164 H222Z", layerMid)
            path("M292,72 L305,94 L293,88 L280,98Z", Color.White.copy(alpha = 0.45f))
            path("M358,58 L374,90 L360,82 L344,96Z", Color.White.copy(alpha = 0.52f))
            path("M278,154 L308,118 L338,154Z", ink)
            path("M308,118 L338,154 H322 L302,130Z", near)
            rect(300f, 138f, 12f, 11f, glow, rx = 1f)
            rect(305.5f, 138f, 1.2f, 11f, ink)
            rect(300f, 143f, 12f, 1.2f, ink)
            for ((px, ph) in listOf(14f to 42f, 30f to 30f, 256f to 34f, 270f to 26f, 350f to 38f, 368f to 48f, 388f to 36f)) {
                pine(px, 155f, ph, near)
            }
        }

        Scenery.ISTANBUL -> {
            path("M0,144 Q110,126 230,142 T400,134 V200 H0Z", layerFar)
            rect(256f, 126f, 98f, 28f, ink)
            disc(268f, 126f, 20f, ink)
            disc(342f, 126f, 20f, ink)
            disc(305f, 114f, 32f, ink)
            rect(304f, 72f, 2f, 14f, ink)
            disc(305f, 72f, 2.5f, glow)
            for ((mx, mh) in listOf(236f to 78f, 254f to 68f, 356f to 68f, 374f to 78f)) {
                rect(mx, mh, 4.5f, 154f - mh, ink)
                path("M$mx,$mh L${mx + 2.25f},${mh - 20f} L${mx + 4.5f},$mh Z", ink)
                rect(mx - 2f, mh + 12f, 8.5f, 2.5f, ink)
                rect(mx - 2f, mh + 26f, 8.5f, 2.5f, ink)
            }
            for (wx in 270..336 step 11) {
                path("M$wx,142 V133 Q${wx + 3},129 ${wx + 6},133 V142Z", glow.copy(alpha = 0.78f))
            }
            rect(90f, 114f, 12f, 38f, layerMid)
            path("M88,114 L96,94 L104,114Z", layerMid)
        }

        Scenery.MOSCOW -> {
            path("M0,146 H400 V156 H0Z", layerMid)
            rect(218f, 94f, 20f, 60f, ink)
            rect(215f, 92f, 26f, 4f, ink)
            path("M220,92 L228,54 L236,92Z", ink)
            disc(228f, 52f, 2.6f, glow)
            disc(228f, 106f, 5.5f, glow)
            rect(268f, 124f, 96f, 30f, ink)
            path("M307,124 V78 L316,42 L325,78 V124Z", ink)
            disc(316f, 40f, 3.8f, ink)
            rect(315.4f, 31f, 1.2f, 8f, glow)
            val domes = listOf(
                Triple(278f, 112f, 12.5f),
                Triple(296f, 98f, 14.5f),
                Triple(336f, 98f, 14.5f),
                Triple(354f, 112f, 12.5f),
                Triple(316f, 118f, 10.5f),
            )
            for ((dx, dy, r) in domes) {
                rect(dx - r * 0.65f, dy, r * 1.3f, 154f - dy, ink)
                path(
                    "M${dx - r},$dy Q${dx - r * 1.1f},${dy - r * 0.9f} $dx,${dy - r * 1.7f} " +
                        "Q${dx + r * 1.1f},${dy - r * 0.9f} ${dx + r},$dy Z",
                    ink,
                )
                strokePath(
                    "M${dx - r * 0.42f},${dy - 2f} Q${dx - r * 0.18f},${dy - r * 1.1f} $dx,${dy - r * 1.45f}",
                    glow.copy(alpha = 0.34f),
                    width = 1.3f,
                    roundCap = true,
                )
                rect(dx - 0.7f, dy - r * 1.7f - 7f, 1.4f, 8f, ink)
            }
            for (wx in 276..350 step 14) rect(wx.toFloat(), 132f, 5f, 9f, glow.copy(alpha = 0.72f), rx = 2f)
        }

        Scenery.DUBAI -> {
            path("M0,146 Q95,126 205,142 T400,136 V200 H0Z", layerFar)
            path("M170,152 V122 H188 V108 H206 V126 H224 V114 H240 V152Z", layerMid)
            path("M352,152 V116 H372 V104 H390 V120 H400 V152Z", layerMid)
            path("M240,154 L244,86 Q276,104 274,154Z", ink)
            rect(244f, 86f, 2.5f, 68f, ink)
            rect(245f, 76f, 1.5f, 12f, ink)
            strokePath("M246,102 L264,122 M246,120 L269,144", glow.copy(alpha = 0.35f), width = 1.3f)
            path("M292,154 V130 H299 V108 H305 V84 H310 V58 H313.5 V34 L316,14 L318.5,34 V58 H322 V84 H327 V108 H333 V130 H340 V154Z", ink)
            rect(315.4f, 24f, 1.2f, 126f, glow.copy(alpha = 0.55f))
            for (by in 66..144 step 10) rect(310f, by.toFloat(), 12f, 1.6f, glow.copy(alpha = 0.4f))
        }

        Scenery.COAST -> {
            path("M0,140 Q70,126 145,142 V200 H0Z", layerFar)
            path("M205,154 L228,118 L272,96 L336,86 L400,78 V158 H205Z", layerMid)
            val wall = if (night) lerp(Color(0xFFD8E6FF), top, 0.45f) else Color(0xFFFFF5EB)
            val dome = if (night) Color(0xFF2759A8) else Color(0xFF1E64C8)
            rect(310f, 92f, 42f, 34f, wall, rx = 2f)
            path("M313,92 Q313,76 331,76 Q349,76 349,92Z", dome)
            rect(330f, 70f, 2f, 7f, wall)
            rect(356f, 82f, 36f, 42f, wall, rx = 2f)
            path("M360,82 Q360,70 374,70 Q388,70 388,82Z", dome)
            rect(366f, 94f, 5f, 7f, glow, rx = 1f)
            rect(378f, 94f, 5f, 7f, glow, rx = 1f)
            rect(266f, 108f, 38f, 32f, wall, rx = 2f)
            path("M270,108 Q270,95 285,95 Q300,95 300,108Z", dome)
            path("M244,128 V106 H266 V128Z", wall)
            rect(248f, 111f, 5f, 9f, top, rx = 2.5f)
            rect(256f, 111f, 5f, 9f, top, rx = 2.5f)
            rect(322f, 104f, 5f, 7f, glow, rx = 1f)
            rect(336f, 104f, 5f, 7f, glow, rx = 1f)
            rect(280f, 118f, 5f, 7f, glow, rx = 1f)
            rect(292f, 122f, 5f, 6f, glow, rx = 1f)
            path("M196,156 Q268,142 335,148 T400,142 V164 H196Z", ink)
            path("M140,148 L153,124 L164,148Z", ink)
            path("M134,150 H170 L163,155 H141Z", ink)
        }

        Scenery.OLD_TOWN -> {
            path("M0,144 Q115,124 240,140 T400,130 V200 H0Z", layerFar)
            path("M216,148 V122 L228,108 L240,122 V148 H248 V116 L262,100 L276,116 V148 H344 V118 L358,104 L372,118 V148 H378 V124 L392,112 L400,122 V148Z", layerMid)
            rect(284f, 90f, 56f, 60f, ink)
            path("M286,90 L295,40 L304,90Z", ink)
            path("M320,90 L329,40 L338,90Z", ink)
            path("M304,90 L312,68 L320,90Z", ink)
            disc(312f, 106f, 6.5f, glow)
            for (wx in listOf(292f, 326f)) rect(wx, 100f, 4.5f, 13f, glow.copy(alpha = 0.78f), rx = 2f)
            path("M0,146 H400 V156 H0Z", ink)
            for (ax in 18..360 step 54) {
                path("M$ax,156 Q${ax + 20},138 ${ax + 40},156Z", waterTop)
            }
            rect(184f, 114f, 22f, 36f, ink)
            path("M181,114 L195,94 L209,114Z", ink)
            rect(192f, 124f, 6f, 8f, glow, rx = 2f)
        }

        Scenery.CITY -> {
            path("M0,148 Q95,126 210,144 T400,136 V200 H0Z", layerFar)
            path("M24,152 V124 H44 V112 H66 V128 H94 V116 H120 V132 H152 V114 H178 V152Z", layerMid)
            path("M194,152 V108 H220 V96 H244 V118 H266 V152Z", layerMid)
            path("M344,152 V106 H368 V92 H388 V116 H400 V152Z", layerMid)
            path("M292,154 L296,134 H316 L320,154Z", ink)
            for (tier in 0 until 5) {
                val y = 134 - tier * 17
                path("M294,$y L291,${y - 15} H321 L318,$y Z", ink)
                rect(296f, (y - 9).toFloat(), 20f, 2.2f, glow.copy(alpha = 0.55f))
            }
            rect(301f, 38f, 10f, 12f, ink)
            rect(305f, 18f, 2f, 22f, ink)
            rect(234.5f, 62f, 3f, 46f, ink)
            rect(227f, 68f, 18f, 7f, ink, rx = 2f)
            rect(229f, 70.5f, 14f, 2f, glow)
            rect(235.2f, 46f, 1.6f, 18f, ink)
        }

        Scenery.SINGAPORE -> {
            path("M0,150 V120 H26 V108 H52 V122 H84 V102 H112 V126 H146 V112 H178 V150Z", layerFar)
            for ((sx, sh) in listOf(194 to 42, 216 to 52)) {
                path("M${sx - 3},152 Q$sx,132 ${sx - 14},${152 - sh} H${sx + 14} Q$sx,132 ${sx + 3},152Z", layerMid)
                strokePath("M${sx - 14},${152 - sh} Q$sx,${152 - sh - 5} ${sx + 14},${152 - sh}", glow.copy(alpha = 0.5f), width = 1.4f, roundCap = true)
            }
            for (tx in listOf(266, 304, 342)) {
                path("M${tx - 11},154 L${tx - 5},64 H${tx + 5} L${tx + 11},154 H${tx + 4} L${tx + 1},104 H${tx - 1} L${tx - 4},154Z", ink)
                for (wy in 74..138 step 9) rect(tx - 3.5f, wy.toFloat(), 7f, 1.8f, glow.copy(alpha = 0.55f))
            }
            path("M246,64 Q306,56 376,58 L368,69 Q306,66 250,70Z", ink)
            strokePath("M252,64 Q306,60 368,62", glow.copy(alpha = 0.8f), width = 1.4f, roundCap = true)
            path("M220,154 L212,134 L224,142 L230,126 L236,142 L248,134 L240,154Z", near)
        }

        Scenery.SYDNEY -> {
            path("M44,152 V106 H56 V152Z M204,152 V106 H216 V152Z", layerFar)
            strokePath("M54,136 Q130,68 206,136", layerMid, width = 4.5f)
            strokePath("M54,138 Q130,90 206,138", layerMid, width = 2f)
            rect(26f, 136f, 206f, 3.5f, layerMid)
            val shell = if (night) lerp(Color(0xFFE2ECFF), top, 0.38f) else Color(0xFFFFF6EC)
            val shellShade = lerp(shell, ink, 0.25f)
            path("M220,154 L228,140 H374 L382,154Z", ink)
            path("M236,141 Q246,112 264,104 Q266,124 274,141Z", shellShade)
            path("M260,141 Q276,94 304,76 Q304,114 316,141Z", shell)
            path("M286,141 Q296,104 304,76 Q304,114 316,141Z", shellShade)
            path("M298,141 Q316,100 342,84 Q342,118 352,141Z", shell)
            path("M326,141 Q334,110 342,84 Q342,118 352,141Z", shellShade)
            path("M344,141 Q356,118 372,110 Q370,128 368,141Z", shell)
            path("M282,141 Q292,126 300,141Z M318,141 Q328,128 336,141Z", glow.copy(alpha = 0.72f))
        }

        Scenery.TAJ -> {
            path("M0,146 Q105,134 210,146 T400,140 V200 H0Z", layerFar)
            val marble = if (night) lerp(Color(0xFFE6DDF5), ink, 0.48f) else ink
            rect(236f, 144f, 128f, 10f, ink)
            for ((mx, h) in listOf(242f to 62f, 262f to 50f, 338f to 50f, 358f to 62f)) {
                path("M${mx - 2.5f},144 L${mx - 1.6f},${144f - h} H${mx + 1.6f} L${mx + 2.5f},144Z", ink)
                disc(mx, 144f - h - 3f, 3.2f, ink)
                rect(mx - 3.2f, 144f - h * 0.65f, 6.4f, 2f, ink)
                rect(mx - 3.2f, 144f - h * 0.35f, 6.4f, 2f, ink)
            }
            rect(270f, 102f, 60f, 42f, marble)
            path("M276,102 Q276,90 284,88 Q292,90 292,102Z", marble)
            path("M308,102 Q308,90 316,88 Q324,90 324,102Z", marble)
            path("M284,102 Q280,76 300,62 Q320,76 316,102Z", marble)
            rect(299.2f, 51f, 1.6f, 12f, marble)
            path("M290,144 V120 Q300,108 310,120 V144Z", glow.copy(alpha = 0.62f))
            path("M275,140 V128 Q279,122 283,128 V140Z", glow.copy(alpha = 0.45f))
            path("M317,140 V128 Q321,122 325,128 V140Z", glow.copy(alpha = 0.45f))
            for (cx in listOf(186, 204, 222)) {
                path("M$cx,150 Q${cx - 5},134 $cx,118 Q${cx + 5},134 $cx,150Z", near)
            }
        }

        Scenery.CANADA -> {
            path("M0,136 L54,88 L108,124 L164,82 L222,132 L274,110 L330,138 L400,120 V200 H0Z", layerFar)
            path("M196,152 V124 H220 V112 H244 V126 H274 V116 H294 V152Z", layerMid)
            path("M336,152 V122 H362 V110 H386 V126 H400 V152Z", layerMid)
            path("M310,154 L314.2,62 H317.8 L322,154Z", ink)
            path("M304,64 Q316,57 328,64 Q316,71 304,64Z", ink)
            rect(306f, 63f, 20f, 2f, glow)
            rect(313.5f, 44f, 5f, 5f, ink, rx = 1f)
            rect(315.2f, 20f, 1.6f, 42f, ink)
            for ((px, ph) in listOf(14f to 42f, 30f to 32f, 46f to 26f, 384f to 36f)) {
                pine(px, 155f, ph, near)
            }
        }

        Scenery.UKRAINE -> {
            path("M0,144 Q100,124 205,142 T400,134 V200 H0Z", layerFar)
            path("M186,154 Q264,126 346,136 L400,144 V200 H186Z", layerMid)
            rect(309f, 108f, 18f, 44f, ink)
            rect(311f, 86f, 14f, 24f, ink)
            rect(313f, 68f, 10f, 20f, ink)
            path("M311,68 Q318,52 325,68Z", glow)
            rect(317.4f, 42f, 1.2f, 12f, glow)
            rect(314.5f, 45.5f, 7f, 1.2f, glow)
            rect(258f, 118f, 38f, 34f, ink)
            for ((dx, dy, r) in listOf(Triple(266f, 118f, 7f), Triple(277f, 110f, 9.5f), Triple(288f, 118f, 7f))) {
                path("M${dx - r},$dy Q$dx,${dy - r * 1.5f} ${dx + r},$dy Z", glow)
            }
            for (wx in listOf(266f, 275f, 284f, 315.5f)) rect(wx, 126f, 4.5f, 9f, glow.copy(alpha = 0.72f), rx = 2f)
        }

        Scenery.TROPICS -> {
            path("M0,144 Q42,100 84,132 Q128,94 176,138 Q220,118 268,144 L400,140 V200 H0Z", layerFar)
            path("M276,154 V134 H284 V118 H290 V100 H294 V84 L300,52 L306,84 V100 H310 V118 H316 V134 H324 V154Z", ink)
            path("M254,154 V136 H260 V122 L265,104 L270,122 V136 H276 V154Z", layerMid)
            path("M324,154 V136 H330 V122 L335,104 L340,122 V136 H346 V154Z", layerMid)
            rect(297f, 134f, 6f, 14f, glow.copy(alpha = 0.72f), rx = 2f)
            rect(294f, 112f, 12f, 2f, glow.copy(alpha = 0.55f))
            rect(296f, 94f, 8f, 2f, glow.copy(alpha = 0.55f))
            palm(368f, 158f, 56f, -12f, near)
            palm(388f, 160f, 42f, -16f, near)
            palm(34f, 160f, 48f, 14f, near)
        }

        Scenery.RIO -> {
            path("M0,146 Q68,118 142,140 Q198,108 242,144 L400,144 V200 H0Z", layerFar)
            path("M206,154 Q236,104 252,96 Q266,92 276,118 L294,154Z", layerMid)
            path("M268,154 Q306,110 328,74 Q346,72 368,106 L412,154Z", ink)
            rect(330.2f, 48f, 3.6f, 26f, ink)
            rect(318f, 52.5f, 28f, 3f, ink)
            disc(332f, 46f, 2.5f, ink)
            rect(327f, 71f, 10f, 4f, ink)
            palm(26f, 160f, 50f, 14f, near)
        }

        Scenery.PYRAMIDS -> {
            path("M0,142 Q96,128 210,142 T400,136 V200 H0Z", layerFar)
            val litFace = lerp(ink, glow, 0.34f)
            path("M170,152 L202,110 L214,152Z", litFace)
            path("M202,110 L236,152 H214Z", ink)
            path("M218,154 L282,70 L306,154Z", litFace)
            path("M282,70 L348,154 H306Z", ink)
            path("M308,154 L354,90 L372,154Z", litFace)
            path("M354,90 L404,154 H372Z", ink)
            path("M0,150 Q118,138 250,154 T400,148 V200 H0Z", near)
            palm(376f, 162f, 44f, -12f, near)
            palm(38f, 162f, 38f, 10f, near)
        }

        Scenery.SAVANNA -> {
            path("M186,154 L224,96 H344 L388,154Z", layerMid)
            path("M224,96 L244,124 L256,108 L272,132 L288,112 L310,134 L330,104 L344,96Z", glow.copy(alpha = 0.16f))
            path("M0,146 Q68,132 140,144 T230,152 V200 H0Z", layerFar)
            path("M0,150 Q135,142 275,152 T400,146 V200 H0Z", near)
            path("M323,154 Q326,134 324,116 L300,102 L304,100 L325,112 L328,112 L348,99 L351,102 L329,116 Q328,134 331,154Z", near)
            path("M278,104 Q304,88 332,96 Q356,88 374,103 Q352,107 326,106 Q300,107 278,104Z", near)
            path("M334,112 Q352,104 370,111 Q354,115 334,112Z", near)
        }
    }

    // 7. Water reflection band (aligned under sunX) or grounded foreground
    if (scene.hasWater) {
        drawPath(
            path = PathParser().parsePathString("M0,152 Q115,148 250,152 T400,149 V200 H0Z").toPath(),
            brush = Brush.verticalGradient(listOf(waterTop, waterBot), startY = 146f, endY = 200f),
        )
        val shimmerColor = if (night) Color(0xFFDCE7FF) else glow
        for (i in 0 until 7) {
            val rw = (44f - i * 5.2f).coerceAtLeast(10f)
            val rx = scene.sunX - rw / 2f + (if (i % 2 == 0) 1f else -1f) * (i * 1.4f)
            val ry = 156f + i * 5.4f
            rect(rx, ry, rw, 1.8f, shimmerColor.copy(alpha = (0.42f - i * 0.045f).coerceAtLeast(0.05f)), rx = 1f)
        }
    } else {
        path("M0,158 Q125,152 260,158 T400,154 V200 H0Z", near)
    }
}
