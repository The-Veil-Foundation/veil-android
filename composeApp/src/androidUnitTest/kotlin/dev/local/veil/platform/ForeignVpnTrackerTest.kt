package dev.local.veil.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ForeignVpnTrackerTest {

    @Test
    fun reconnectsAfterForeignVpnDisconnectsAndDebounceElapses() {
        val tracker = ForeignVpnTracker(ownNetworks = setOf(10L), startedAtMs = 1_000L)

        // Dying own network is ignored.
        assertFalse(tracker.onVpnAvailable(10L, isOwn = false, nowMs = 1_050L))
        assertFalse(tracker.onVpnAvailable(11L, isOwn = true, nowMs = 1_060L))
        assertEquals(ForeignVpnDecision.WAIT, tracker.evaluate(1_100L))

        // Another VPN establishes its tunnel.
        assertTrue(tracker.onVpnAvailable(20L, isOwn = false, nowMs = 1_250L))
        assertTrue(tracker.sawForeignVpn)
        assertTrue(tracker.hasActiveForeignVpn)
        assertNull(tracker.nextCheckDelayMs(1_250L))
        assertEquals(ForeignVpnDecision.WAIT, tracker.evaluate(60_000L))

        // User turns off the other VPN.
        tracker.onVpnLost(20L, nowMs = 65_000L)
        assertFalse(tracker.hasActiveForeignVpn)
        assertEquals(ForeignVpnDecision.WAIT, tracker.evaluate(65_400L))
        assertEquals(400L, tracker.nextCheckDelayMs(65_400L))

        // After debounce, Veil reconnects.
        assertEquals(ForeignVpnDecision.RECONNECT, tracker.evaluate(65_800L))
    }

    @Test
    fun doesNotStealTunnelWhenForeignVpnQuicklyRestartsItsTun() {
        val tracker = ForeignVpnTracker(ownNetworks = emptySet(), startedAtMs = 0L)
        tracker.onVpnAvailable(100L, isOwn = false, nowMs = 200L)
        tracker.onVpnLost(100L, nowMs = 5_000L)
        assertEquals(ForeignVpnDecision.WAIT, tracker.evaluate(5_300L))

        // Foreign VPN switched server and opened a new TUN within the 800 ms settle window.
        assertTrue(tracker.onVpnAvailable(101L, isOwn = false, nowMs = 5_350L))
        assertEquals(ForeignVpnDecision.WAIT, tracker.evaluate(10_000L))

        // Eventually the user turns off the foreign VPN.
        tracker.onVpnLost(101L, nowMs = 12_000L)
        assertEquals(ForeignVpnDecision.RECONNECT, tracker.evaluate(12_800L))
    }

    @Test
    fun abandonsWhenNoForeignVpnAppearsWithinDetectTimeout() {
        val tracker = ForeignVpnTracker(ownNetworks = setOf(7L), startedAtMs = 1_000L)

        // Simulates user pressing "Disconnect" in Android system VPN settings:
        // onRevoke fires, only our own dying VPN may be seen, no foreign VPN appears.
        assertFalse(tracker.onVpnAvailable(7L, isOwn = true, nowMs = 1_100L))
        assertEquals(ForeignVpnDecision.WAIT, tracker.evaluate(4_999L))
        assertEquals(1L, tracker.nextCheckDelayMs(4_999L))
        assertEquals(ForeignVpnDecision.ABANDON, tracker.evaluate(5_000L))
    }

    @Test
    fun handlesForeignVpnAlreadyActiveAtRevokeTimeViaSnapshot() {
        val tracker = ForeignVpnTracker(ownNetworks = setOf(1L), startedAtMs = 500L)
        tracker.syncForeignSnapshot(setOf(1L, 99L), nowMs = 500L)
        assertTrue(tracker.sawForeignVpn)
        assertTrue(tracker.hasActiveForeignVpn)
        assertEquals(ForeignVpnDecision.WAIT, tracker.evaluate(20_000L))

        // Even if onLost was missed, snapshot sync triggers debounce -> reconnect.
        tracker.syncForeignSnapshot(emptySet(), nowMs = 25_000L)
        assertEquals(ForeignVpnDecision.WAIT, tracker.evaluate(25_500L))
        assertEquals(ForeignVpnDecision.RECONNECT, tracker.evaluate(25_800L))
    }
}
