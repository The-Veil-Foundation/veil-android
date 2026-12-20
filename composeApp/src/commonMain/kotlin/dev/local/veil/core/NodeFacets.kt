package dev.local.veil.core

/**
 * Extracts lightweight display facets (country ISO code and flag emoji) from a server label,
 * matching the rules used by veil-macos.
 */
object NodeFacets {

    fun flag(code: String): String {
        val upper = code.uppercase()
        if (upper.length != 2 || upper.any { it !in 'A'..'Z' }) return ""
        return buildString(4) {
            for (ch in upper) {
                val cp = 0x1F1E6 + (ch - 'A')
                appendCodePointCompat(cp)
            }
        }
    }

    private fun StringBuilder.appendCodePointCompat(cp: Int) {
        val offset = cp - 0x10000
        append((0xD800 + (offset shr 10)).toChar())
        append((0xDC00 + (offset and 0x3FF)).toChar())
    }

    fun countryName(code: String, russian: Boolean): String {
        val upper = code.uppercase()
        val pair = COUNTRY_NAMES[upper] ?: return upper
        return if (russian) pair.first else pair.second
    }

    fun country(name: String, proto: ProxyProtocol? = null): String? {
        flagCode(name)?.let { return it }

        val lowered = name.lowercase()
        val wordTokens = tokens(lowered)

        var bestKeyLen = 0
        var bestCode: String? = null
        for (token in wordTokens) {
            val candidates = SPELLED_BY_FIRST_WORD[token] ?: continue
            for ((key, code) in candidates) {
                if (key.length > bestKeyLen && lowered.contains(key)) {
                    bestKeyLen = key.length
                    bestCode = code
                }
            }
        }
        if (bestCode != null) return bestCode

        val protoCode = proto?.wire?.uppercase()
        for (token in wordTokens) {
            if (token.length != 2) continue
            val code = token.uppercase()
            if (code !in KNOWN_CODES || code in NON_PLACES) continue
            if (protoCode != null && code == protoCode) continue
            return code
        }
        return null
    }

    private fun flagCode(name: String): String? {
        var first = -1
        var i = 0
        while (i < name.length - 1) {
            val hi = name[i]
            val lo = name[i + 1]
            if (hi.isHighSurrogate() && lo.isLowSurrogate()) {
                val cp = 0x10000 + ((hi.code - 0xD800) shl 10) + (lo.code - 0xDC00)
                if (cp in 0x1F1E6..0x1F1FF) {
                    val letter = cp - 0x1F1E6
                    if (first < 0) {
                        first = letter
                    } else {
                        return "${('A' + first)}${('A' + letter)}"
                    }
                }
                i += 2
            } else {
                i++
            }
        }
        return null
    }

    private fun tokens(lowered: String): List<String> {
        val out = ArrayList<String>()
        var start = -1
        for (i in lowered.indices) {
            val ch = lowered[i]
            if (ch.isLetterOrDigit()) {
                if (start < 0) start = i
            } else if (start >= 0) {
                out.add(lowered.substring(start, i))
                start = -1
            }
        }
        if (start >= 0) out.add(lowered.substring(start))
        return out
    }

    private val NON_PLACES = setOf("SS", "WS", "TG", "IO", "TV", "CC", "MU")

    private val COUNTRY_NAMES: Map<String, Pair<String, String>> = mapOf(
        "NL" to ("Нидерланды" to "Netherlands"),
        "DE" to ("Германия" to "Germany"),
        "US" to ("США" to "United States"),
        "GB" to ("Великобритания" to "United Kingdom"),
        "FR" to ("Франция" to "France"),
        "SE" to ("Швеция" to "Sweden"),
        "FI" to ("Финляндия" to "Finland"),
        "NO" to ("Норвегия" to "Norway"),
        "DK" to ("Дания" to "Denmark"),
        "PL" to ("Польша" to "Poland"),
        "CZ" to ("Чехия" to "Czechia"),
        "AT" to ("Австрия" to "Austria"),
        "CH" to ("Швейцария" to "Switzerland"),
        "ES" to ("Испания" to "Spain"),
        "IT" to ("Италия" to "Italy"),
        "PT" to ("Португалия" to "Portugal"),
        "IE" to ("Ирландия" to "Ireland"),
        "RO" to ("Румыния" to "Romania"),
        "BG" to ("Болгария" to "Bulgaria"),
        "HU" to ("Венгрия" to "Hungary"),
        "SK" to ("Словакия" to "Slovakia"),
        "LT" to ("Литва" to "Lithuania"),
        "LV" to ("Латвия" to "Latvia"),
        "EE" to ("Эстония" to "Estonia"),
        "UA" to ("Украина" to "Ukraine"),
        "TR" to ("Турция" to "Turkey"),
        "RU" to ("Россия" to "Russia"),
        "KZ" to ("Казахстан" to "Kazakhstan"),
        "AM" to ("Армения" to "Armenia"),
        "GE" to ("Грузия" to "Georgia"),
        "AZ" to ("Азербайджан" to "Azerbaijan"),
        "MD" to ("Молдова" to "Moldova"),
        "RS" to ("Сербия" to "Serbia"),
        "HR" to ("Хорватия" to "Croatia"),
        "SI" to ("Словения" to "Slovenia"),
        "GR" to ("Греция" to "Greece"),
        "CY" to ("Кипр" to "Cyprus"),
        "IL" to ("Израиль" to "Israel"),
        "AE" to ("ОАЭ" to "UAE"),
        "SA" to ("Саудовская Аравия" to "Saudi Arabia"),
        "QA" to ("Катар" to "Qatar"),
        "IN" to ("Индия" to "India"),
        "SG" to ("Сингапур" to "Singapore"),
        "JP" to ("Япония" to "Japan"),
        "KR" to ("Южная Корея" to "South Korea"),
        "HK" to ("Гонконг" to "Hong Kong"),
        "TW" to ("Тайвань" to "Taiwan"),
        "CN" to ("Китай" to "China"),
        "TH" to ("Таиланд" to "Thailand"),
        "VN" to ("Вьетнам" to "Vietnam"),
        "MY" to ("Малайзия" to "Malaysia"),
        "ID" to ("Индонезия" to "Indonesia"),
        "PH" to ("Филиппины" to "Philippines"),
        "AU" to ("Австралия" to "Australia"),
        "NZ" to ("Новая Зеландия" to "New Zealand"),
        "CA" to ("Канада" to "Canada"),
        "BR" to ("Бразилия" to "Brazil"),
        "AR" to ("Аргентина" to "Argentina"),
        "MX" to ("Мексика" to "Mexico"),
        "CL" to ("Чили" to "Chile"),
        "ZA" to ("ЮАР" to "South Africa"),
        "EG" to ("Египет" to "Egypt"),
        "NG" to ("Нигерия" to "Nigeria"),
        "KE" to ("Кения" to "Kenya"),
        "LU" to ("Люксембург" to "Luxembourg"),
        "BE" to ("Бельгия" to "Belgium"),
        "IS" to ("Исландия" to "Iceland"),
        "MT" to ("Мальта" to "Malta"),
    )

    private val KNOWN_CODES: Set<String> = COUNTRY_NAMES.keys

    private val SPELLED_OUT: List<Pair<String, String>> = buildList {
        COUNTRY_NAMES.forEach { (code, pair) ->
            val ru = pair.first.lowercase()
            val en = pair.second.lowercase()
            if (ru.length >= 4) add(ru to code)
            if (en.length >= 4) add(en to code)
        }
        val extra = mapOf(
            "holland" to "NL", "голландия" to "NL", "amsterdam" to "NL", "roosendaal" to "NL", "амстердам" to "NL",
            "deutschland" to "DE", "frankfurt" to "DE", "berlin" to "DE", "munich" to "DE", "düsseldorf" to "DE",
            "франкфурт" to "DE", "берлин" to "DE", "мюнхен" to "DE",
            "britain" to "GB", "england" to "GB", "london" to "GB", "manchester" to "GB", "лондон" to "GB",
            "paris" to "FR", "marseille" to "FR", "париж" to "FR",
            "stockholm" to "SE", "стокгольм" to "SE",
            "helsinki" to "FI", "хельсинки" to "FI",
            "oslo" to "NO", "copenhagen" to "DK", "warsaw" to "PL", "варшава" to "PL",
            "prague" to "CZ", "прага" to "CZ", "vienna" to "AT", "вена" to "AT",
            "zurich" to "CH", "цюрих" to "CH", "geneva" to "CH",
            "madrid" to "ES", "barcelona" to "ES", "milan" to "IT", "милан" to "IT",
            "rome" to "IT", "lisbon" to "PT", "dublin" to "IE", "bucharest" to "RO",
            "sofia" to "BG", "budapest" to "HU", "vilnius" to "LT", "riga" to "LV",
            "tallinn" to "EE", "таллин" to "EE",
            "kyiv" to "UA", "kiev" to "UA", "киев" to "UA",
            "istanbul" to "TR", "стамбул" to "TR", "türkiye" to "TR",
            "moscow" to "RU", "москва" to "RU", "петербург" to "RU",
            "almaty" to "KZ", "алматы" to "KZ", "yerevan" to "AM", "ереван" to "AM",
            "tbilisi" to "GE", "тбилиси" to "GE", "dubai" to "AE", "дубай" to "AE",
            "tokyo" to "JP", "токио" to "JP", "osaka" to "JP", "seoul" to "KR",
            "hong kong" to "HK", "гонконг" to "HK", "singapore" to "SG", "сингапур" to "SG",
            "taipei" to "TW", "bangkok" to "TH", "mumbai" to "IN", "sydney" to "AU",
            "toronto" to "CA", "montreal" to "CA", "new york" to "US", "los angeles" to "US",
            "silicon valley" to "US", "ashburn" to "US", "dallas" to "US", "miami" to "US",
            "seattle" to "US", "chicago" to "US", "phoenix" to "US", "usa" to "US",
            "sao paulo" to "BR", "buenos aires" to "AR",
        )
        extra.forEach { (k, v) -> add(k to v) }
    }.sortedByDescending { it.first.length }

    private val SPELLED_BY_FIRST_WORD: Map<String, List<Pair<String, String>>> =
        SPELLED_OUT.groupBy { it.first.substringBefore(' ') }
}
