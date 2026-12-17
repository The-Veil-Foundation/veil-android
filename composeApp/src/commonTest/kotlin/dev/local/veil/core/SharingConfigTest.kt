package dev.local.veil.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharingConfigTest {
    @Test
    fun onlyPrivateIpv4CanAcceptHotspotClients() {
        for (address in listOf("127.0.0.1", "0.0.0.0", "8.8.8.8", "172.32.0.1", "::", "192.168.1.256")) {
            assertFalse(SharingConfig.isPrivateIpv4(address), address)
        }
        for (address in listOf("10.0.0.1", "172.16.0.1", "172.31.255.1", "192.168.43.1")) {
            assertTrue(SharingConfig.isPrivateIpv4(address), address)
        }
    }
}
