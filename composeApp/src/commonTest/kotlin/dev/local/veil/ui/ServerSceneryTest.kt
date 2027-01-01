package dev.local.veil.ui

import dev.local.veil.core.NodeFacets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ServerSceneryTest {
    @Test fun flagsOverrideOtherWords() {
        assertEquals(Scenery.FUJI, Scenery.detect("US → 🇯🇵 Tokyo"))
        assertEquals(Scenery.WINDMILL, Scenery.detect("🇳🇱 01"))
    }

    @Test fun recognizesCitiesAndCodesWithoutMatchingWordFragments() {
        assertEquals(Scenery.NORDIC, Scenery.detect("Хельсинки · 12"))
        assertEquals(Scenery.BERLIN, Scenery.detect("de01"))
        assertEquals(Scenery.NEW_YORK, Scenery.detect("New York #5"))
        assertEquals(Scenery.BERLIN, Scenery.detect("No lag Germany"))
        assertEquals(Scenery.FUJI, Scenery.detect("My Tokyo server"))
        assertNull(Scenery.detect("Default transit node"))
        assertNull(Scenery.detect(""))
    }

    @Test fun coversAll68KnownCountriesWithDedicatedAndRegionalScenes() {
        assertEquals(Scenery.SINGAPORE, Scenery.detect("🇸🇬 Singapore 1"))
        assertEquals(Scenery.SYDNEY, Scenery.detect("🇦🇺 Sydney"))
        assertEquals(Scenery.TAJ, Scenery.detect("🇮🇳 Mumbai"))
        assertEquals(Scenery.CANADA, Scenery.detect("🇨🇦 Toronto"))
        assertEquals(Scenery.UKRAINE, Scenery.detect("🇺🇦 Kyiv"))
        assertEquals(Scenery.TROPICS, Scenery.detect("🇹🇭 Bangkok"))
        assertEquals(Scenery.RIO, Scenery.detect("🇧🇷 Sao Paulo"))
        assertEquals(Scenery.PYRAMIDS, Scenery.detect("🇮🇱 Tel Aviv"))
        assertEquals(Scenery.SAVANNA, Scenery.detect("🇿🇦 Cape Town"))

        val allCodes = listOf(
            "NL", "DE", "US", "GB", "FR", "SE", "FI", "NO", "DK", "PL", "CZ", "AT", "CH",
            "ES", "IT", "PT", "IE", "RO", "BG", "HU", "SK", "LT", "LV", "EE", "UA", "TR",
            "RU", "KZ", "AM", "GE", "AZ", "MD", "RS", "HR", "SI", "GR", "CY", "IL", "AE",
            "SA", "QA", "IN", "SG", "JP", "KR", "HK", "TW", "CN", "TH", "VN", "MY", "ID",
            "PH", "AU", "NZ", "CA", "BR", "AR", "MX", "CL", "ZA", "EG", "NG", "KE", "LU",
            "BE", "IS", "MT",
        )
        for (code in allCodes) {
            val flag = NodeFacets.flag(code)
            assertNotNull(Scenery.detect(flag), "Missing scenery for country $code ($flag)")
        }
    }
}
