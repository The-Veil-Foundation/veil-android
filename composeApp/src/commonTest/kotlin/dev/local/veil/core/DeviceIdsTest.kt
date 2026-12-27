package dev.local.veil.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceIdsTest {
    @Test
    fun mintedIdMatchesMacFormat() {
        repeat(50) {
            val id = DeviceIds.mint()
            assertEquals(16, id.length)
            assertTrue(id.all { it in '0'..'9' || it in 'A'..'F' }, id)
        }
    }

    @Test
    fun manualIdIsTrimmedAndUppercased() {
        assertEquals("ABC-123", DeviceIds.normalizedManual("  abc-123\n"))
        assertNull(DeviceIds.normalizedManual("   "))
    }

    @Test
    fun newSubscriptionPlanFollowsGlobalDefaultAndOverridesCleanly() {
        val defaultOff = DeviceIds.planForNewSubscription(
            globalSendHwid = false,
            defaultDeviceId = "DEFAULT123456789",
            sendHwidChoice = false,
            separateHwid = true,
            mint = { "MINTED0123456789" },
        )
        assertNull(defaultOff.requestHwid)
        assertNull(defaultOff.storedSendHwid)
        assertEquals("", defaultOff.storedHwid)

        val optInSeparate = DeviceIds.planForNewSubscription(
            globalSendHwid = false,
            defaultDeviceId = "DEFAULT123456789",
            sendHwidChoice = true,
            separateHwid = true,
            mint = { "MINTED0123456789" },
        )
        assertEquals("MINTED0123456789", optInSeparate.requestHwid)
        assertEquals(true, optInSeparate.storedSendHwid)
        assertEquals("MINTED0123456789", optInSeparate.storedHwid)

        val optInShared = DeviceIds.planForNewSubscription(
            globalSendHwid = false,
            defaultDeviceId = "DEFAULT123456789",
            sendHwidChoice = true,
            separateHwid = false,
            mint = { "MINTED0123456789" },
        )
        assertEquals("DEFAULT123456789", optInShared.requestHwid)
        assertEquals(true, optInShared.storedSendHwid)
        assertEquals("", optInShared.storedHwid)

        val optOutFromGlobalOn = DeviceIds.planForNewSubscription(
            globalSendHwid = true,
            defaultDeviceId = "DEFAULT123456789",
            sendHwidChoice = false,
            separateHwid = true,
            mint = { "MINTED0123456789" },
        )
        assertNull(optOutFromGlobalOn.requestHwid)
        assertEquals(false, optOutFromGlobalOn.storedSendHwid)
        assertEquals("", optOutFromGlobalOn.storedHwid)
    }
}
