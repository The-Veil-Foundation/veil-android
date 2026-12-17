package dev.local.veil.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class VpnSessionClockTest {
    @Test fun changingServersStartsANewTimerEvenWhenSwitchingBack() {
        val clock = VpnSessionClock()
        clock.started("a", 1000)
        clock.started("b", 2000)
        assertEquals(2000L, clock.since)
        clock.started("a", 3000)
        assertEquals(3000L, clock.since)
    }

    @Test fun refreshPreservesStartButReconnectResetsIt() {
        val clock = VpnSessionClock()
        clock.started("a", 1000)
        clock.started("a", 2000)
        assertEquals(1000L, clock.since)
        clock.reset()
        assertEquals(0L, clock.since)
        clock.started("a", 3000)
        assertEquals(3000L, clock.since)
    }

    @Test fun changingServerDuringPauseDefersTheNewTimerUntilResume() {
        val clock = VpnSessionClock()
        clock.started("a", 1000)
        clock.reloadedWhilePaused(AndroidTunnelConfig.profileId("""{"remarks":"a","routing":{}}"""))
        assertEquals(1000L, clock.since)
        clock.reloadedWhilePaused(AndroidTunnelConfig.profileId("""{"remarks":"b"}"""))
        assertEquals(0L, clock.since)
        clock.started("b", 5000)
        assertEquals(5000L, clock.since)
    }
}
