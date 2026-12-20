package dev.local.veil.ui

import kotlin.test.Test
import kotlin.test.assertEquals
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
        assertNull(Scenery.detect("Default transit node"))
        assertNull(Scenery.detect(""))
    }
}
