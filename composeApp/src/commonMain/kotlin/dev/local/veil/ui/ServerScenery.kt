package dev.local.veil.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Only the display label is inspected. An IP address is not a reliable country hint. */
internal enum class Scenery(val flags: String, names: String, val sky: Color, val horizon: Color, val land: Color) {
    ALPINE("🇨🇭🇦🇹🇨🇦🇳🇴🇳🇿", "ch|at|ca|no|nz|switzerland|zurich|austria|vienna|canada|toronto|norway|oslo|швейцария|цюрих|австрия|вена|канада|норвегия|осло", Color(0xFF427CCA), Color(0xFFFFDEA1), Color(0xFF15366B)),
    WINDMILL("🇳🇱", "nl|netherlands|holland|amsterdam|rotterdam|нидерланды|голландия|амстердам|роттердам", Color(0xFF6554AC), Color(0xFFFFB382), Color(0xFF36254F)),
    PARIS("🇫🇷", "fr|france|paris|франция|париж", Color(0xFF615B98), Color(0xFFFFAC9C), Color(0xFF39244D)),
    BERLIN("🇩🇪", "de|germany|deutschland|berlin|frankfurt|munich|hamburg|германия|берлин|франкфурт|мюнхен|гамбург", Color(0xFF275996), Color(0xFFFFBD73), Color(0xFF193254)),
    LONDON("🇬🇧", "gb|uk|united kingdom|britain|england|london|manchester|великобритания|лондон|англия", Color(0xFF344A82), Color(0xFFFFCC95), Color(0xFF172540)),
    FUJI("🇯🇵", "jp|japan|tokyo|osaka|япония|токио|осака", Color(0xFF805BA1), Color(0xFFFFC5BE), Color(0xFF41204D)),
    NORDIC("🇫🇮🇸🇪🇮🇸", "fi|se|is|finland|helsinki|sweden|stockholm|iceland|финляндия|хельсинки|швеция|стокгольм|исландия", Color(0xFF113967), Color(0xFF6CE5C3), Color(0xFF0B3049)),
    NEW_YORK("🇺🇸", "us|usa|united states|new york|los angeles|chicago|miami|сша|нью-йорк|лос-анджелес|чикаго", Color(0xFF373F86), Color(0xFFF9A07C), Color(0xFF211F48)),
    ISTANBUL("🇹🇷", "tr|turkey|türkiye|istanbul|турция|стамбул", Color(0xFF226D99), Color(0xFFFFB375), Color(0xFF213450)),
    MOSCOW("🇷🇺", "ru|russia|moscow|saint petersburg|россия|москва|санкт-петербург|спб", Color(0xFF374D98), Color(0xFFFCA19A), Color(0xFF342250)),
    DUBAI("🇦🇪", "ae|uae|dubai|оаэ|дубай", Color(0xFF873E77), Color(0xFFFFCB74), Color(0xFF48233C)),
    COAST("🇪🇸🇵🇹🇮🇹🇬🇷🇨🇾", "es|pt|it|gr|cy|italy|milan|rome|spain|madrid|barcelona|portugal|lisbon|greece|cyprus|италия|милан|рим|испания|мадрид|португалия|греция|кипр", Color(0xFF2969B6), Color(0xFFFFD3A3), Color(0xFF12406A)),
    OLD_TOWN("🇵🇱🇨🇿🇱🇻🇱🇹🇪🇪🇷🇴🇭🇺🇧🇪🇧🇬🇷🇸🇦🇲🇬🇪", "pl|cz|lv|lt|ee|ro|hu|be|bg|rs|am|ge|poland|warsaw|czechia|prague|latvia|riga|lithuania|estonia|tallinn|romania|hungary|belgium|bulgaria|serbia|armenia|georgia|польша|варшава|чехия|прага|латвия|рига|литва|эстония|таллин|румыния|венгрия|бельгия|болгария|сербия|армения|грузия", Color(0xFF395783), Color(0xFFFCB997), Color(0xFF282C50)),
    CITY("🇸🇬🇭🇰🇰🇷🇹🇼🇨🇳🇦🇺🇮🇳🇰🇿", "sg|hk|kr|tw|cn|au|in|kz|singapore|hong kong|korea|seoul|taiwan|china|australia|india|kazakhstan|almaty|сингапур|гонконг|корея|сеул|тайвань|китай|австралия|индия|казахстан|алматы", Color(0xFF41328D), Color(0xFFF794C4), Color(0xFF261D4B));

    private val flagList = flags.chunked(4)
    private val label = Regex("(?<![а-яёa-z])(?:$names)(?![а-яёa-z])")

    companion object {
        fun detect(name: String): Scenery? {
            // A flag takes priority over abbreviations and incidental city names.
            entries.firstOrNull { it.flagList.any(name::contains) }?.let { return it }
            val text = name.lowercase()
            return entries.firstOrNull { it.label.containsMatchIn(text) }
        }
    }
}

/** Shared vector artwork for the Compose card and the launcher RemoteViews. */
internal fun renderScenery(scene: Scenery, night: Boolean, width: Int, height: Int): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
        scale(width / 400f, height / 200f, Offset.Zero) { drawLandscape(scene, night) }
    }
    return bitmap
}

private fun DrawScope.drawLandscape(scene: Scenery, night: Boolean) {
    val sky = if (night) lerp(scene.sky, Color(0xFF070C25), .72f) else scene.sky
    val glow = if (night) lerp(scene.horizon, scene.sky, .66f) else scene.horizon
    val ink = if (night) lerp(scene.land, Color.Black, .35f) else scene.land
    val sun = Color(0xFFFFE6AC)
    val mid = lerp(ink, glow, .26f)
    val far = lerp(ink, glow, .56f)
    fun path(d: String, fill: Color = ink) = drawPath(PathParser().parsePathString(d).toPath(), fill)
    fun rect(x: Int, y: Int, w: Int, h: Int, color: Color = ink) =
        drawRect(color, Offset(x.toFloat(), y.toFloat()), Size(w.toFloat(), h.toFloat()))
    fun disc(x: Int, y: Int, radius: Float, color: Color) = drawCircle(color, radius, Offset(x.toFloat(), y.toFloat()))
    fun pine(x: Int, y: Int, h: Int) {
        for (i in 0..2) {
            val r = h * (i + 3) / 18
            path("M$x,${y-h+i*h/4} L${x-r},${y-h/2+i*h/4} h${2*r}Z")
        }
    }
    drawRect(Brush.verticalGradient(listOf(sky, glow), endY = 132f), size = Size(400f, 200f))
    if (scene == Scenery.NORDIC) {
        path("M0,18 Q95,95 215,39 T400,15 L400,35 Q340,7 216,59 T0,46Z", Color(0x4471FFCC))
        path("M0,71 Q103,40 204,62 T400,24 L400,56 Q336,96 205,75 T0,87Z", Color(0x4474FCE7))
    }
    if (night || scene == Scenery.NORDIC) repeat(58) {
        disc(it * 73 % 400, it * 37 % 91, if (it % 5 == 0) 1f else .55f, Color.White.copy(.65f))
    }
    disc(293, 86, 34f, sun.copy(.14f))
    disc(293, 86, 24f, if (night) Color(0xFFF4F3FF) else sun)
    if (night) disc(283, 77, 21f, lerp(sky, glow, .58f))
    path("M0 94 Q37 82 78 93 T163 90 Q138 100 0 98Z M233 102 Q305 97 400 84 V91 Q330 104 233 102Z", Color.White.copy(.22f))
    path("M0 114 L38 101 93 119 153 94 204 110 272 103 344 86 400 110 V200 H0Z", far)
    path("M0 104 Q80 91 169 125 T400 100 V200 H0Z", mid)

    when (scene) {
        Scenery.ALPINE, Scenery.NORDIC, Scenery.FUJI -> {
            path("M166 144 L298 72 L320 72 L400 123 V161Z", mid)
            path("M253 97 L298 72 H320 L358 96 L326 88 L330 97 L310 86 L286 102 L291 88Z", Color.White.copy(.8f))
            if (scene == Scenery.FUJI) {
                path("M30 82 Q80 91 130 82 L124 91 H36Z M42 98 H118 V102 H42Z M55 90 H62 L58 146 H49Z M98 90 H105 L111 146 H102Z M77 90 H83 V101 H77Z")
            } else {
                path("M0 91 L67 51 L155 121 L0 140Z", mid)
                path("M14 83 L67 51 L113 88 L80 72 L85 83 L65 68 L42 86 L51 69Z", Color.White.copy(.71f))
                if (scene == Scenery.NORDIC) {
                    path("M35 126 L59 107 L89 109 L109 127 H101 V146 H42 V126Z")
                    rect(54, 127, 6, 8, sun); rect(75, 127, 12, 8, sun)
                }
            }
        }
        Scenery.WINDMILL -> {
            path("M49 148 L57 93 L68 81 L79 93 L88 148Z")
            for (i in 0..3) {
                val center = Offset(68f, 91f)
                val rotation = (i * 90f) + 32f
                drawContext.canvas.save()
                drawContext.canvas.translate(center.x, center.y)
                drawContext.canvas.rotate(rotation)
                rect(-1, -49, 2, 50)
                rect(0, -49, 8, 34)
                drawContext.canvas.restore()
            }
            disc(68, 91, 4f, sun); rect(65, 117, 6, 9, sun)
            path("M291 137 L316 106 338 137Z M318 108 L318 133 H337Z M279 141 H348 L337 147 H292Z")
        }
        Scenery.PARIS -> {
            path("M34 148 Q62 118 68 53 H72 Q78 118 106 148 H92 Q70 113 48 148Z")
            rect(69, 42, 2, 18); rect(63, 63, 14, 3); rect(55, 102, 30, 4); rect(45, 122, 50, 5)
            path("M70 87 L65 100 H75Z M63 107 L57 119 H82 L76 107Z", far)
        }
        Scenery.LONDON -> {
            path("M48 146 V74 H45 L51 69 60 41 69 69 75 74 H72 V146Z M72 146 V112 H84 V106 H90 V112 H127 V147Z")
            rect(45, 94, 30, 4); disc(60, 84, 9f, sun)
            rect(59, 77, 2, 8); rect(60, 83, 6, 2)
            for (x in 77..124 step 8) rect(x, 117, 3, 10, glow)
        }
        Scenery.ISTANBUL -> {
            disc(75, 125, 26f, ink); rect(40, 124, 70, 24)
            for (x in listOf(34, 111, 130)) {
                rect(x, 90, 5, 58); rect(x-2, 101, 9, 3)
                path("M$x 90 l2 -25 3 25Z")
            }
            for (x in 52..102 step 9) rect(x, 128, 3, 9, sun)
        }
        Scenery.MOSCOW, Scenery.OLD_TOWN, Scenery.COAST -> {
            for (x in listOf(22, 53, 84, 116, 301, 337, 365)) {
                val y = if (x == 53) 85 else 105 + x % 14
                rect(x, y, 24, 150-y)
                if (scene == Scenery.MOSCOW) {
                    path("M$x $y q-9 -14 12 -29 q21 15 12 29Z")
                    rect(x+11,y-34,2,10)
                } else if (scene == Scenery.COAST) {
                    disc(x+12,y,12f,ink)
                } else path("M$x $y l12 -23 12 23Z")
                rect(x+9, y+5, 5, 8, sun)
            }
        }
        else -> {
            for (i in 0..25) {
                val x = i * 16
                val h = 16 + (i*37)%43
                rect(x, 150-h, 15, h)
                for (y in 154-h..139 step 7) if ((x+y)%3 == 0) rect(x+4, y, 6, 2, glow)
            }
            when (scene) {
                Scenery.BERLIN -> {
                    rect(73, 35, 2, 107); rect(71, 76, 6, 69)
                    disc(74, 77, 13f, ink); rect(61, 76, 26, 3, sun)
                }
                Scenery.DUBAI -> path("M41 147 V95 H52 V75 H60 V50 H65 L69 25 L71 64 H76 V81 H81 V112 H90 V147Z")
                else -> {
                    rect(49, 84, 34, 62); rect(55, 65, 22, 25); rect(60, 56, 12, 10); rect(65, 39, 2, 18)
                    for (x in 56..77 step 5) rect(x, 88, 2, 35, glow)
                }
            }
        }
    }
    path("M0 133 Q60 145 179 143 T400 132 V200 H0Z")
    if (scene == Scenery.ALPINE || scene == Scenery.NORDIC || scene == Scenery.FUJI) {
        for (x in listOf(1, 13, 26, 37, 344, 357, 379, 395)) pine(x, 147, 32 + x * 7 % 45)
    }
    path("M0 150 Q96 144 242 147 T400 145 V200 H0Z", lerp(ink, glow, .16f))
    for (i in 0..8) rect(270 + i*13%31, 151+i*5, 42-i*4, 2, sun.copy(.35f))
}
