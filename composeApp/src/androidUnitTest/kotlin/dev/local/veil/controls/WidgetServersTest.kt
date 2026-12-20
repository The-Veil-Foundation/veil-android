package dev.local.veil.controls

import dev.local.veil.core.AppSettings
import dev.local.veil.core.NodeAnnotation
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ProxyProtocol
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetServersTest {
    private val servers = listOf("a", "b", "c", "d").map {
        ProxyConfig(id = it, name = "Same label", proto = ProxyProtocol.VLESS, address = "$it.example.org", port = 443)
    }
    private val settings = AppSettings(annotations = mapOf(
        "a" to NodeAnnotation(pinned = true, nameOverride = "Paris"),
        "b" to NodeAnnotation(pinned = true, hidden = true),
        "c" to NodeAnnotation(pinned = true),
        "gone" to NodeAnnotation(pinned = true),
    ))

    @Test fun wrapsAndSkipsMissingOrHiddenServers() {
        val first = WidgetServers(servers, settings, "a")
        assertEquals("Paris", first.name)
        assertEquals(2, first.count)
        assertEquals("c", first.neighbor(next = false)?.id)
        assertEquals("c", first.neighbor(next = true)?.id)
        assertEquals("a", WidgetServers(servers, settings, "c").neighbor(next = true)?.id)
    }

    @Test fun nonFavoriteCanEnterTheListFromEitherEnd() {
        val current = WidgetServers(servers, settings, "d")
        assertEquals(-1, current.index)
        assertEquals("a", current.neighbor(next = true)?.id)
        assertEquals("c", current.neighbor(next = false)?.id)
    }

    @Test fun noRestartWithZeroOrOneFavorite() {
        val empty = WidgetServers(emptyList(), settings, null)
        assertFalse(empty.canSwitch)
        assertNull(empty.neighbor(true))
        val one = WidgetServers(servers.drop(1), settings, "c")
        assertNull(one.neighbor(false))
        assertTrue(WidgetServers(servers.drop(1), settings, "d").canSwitch)
    }

    @Test fun ignoresPlaceholdersAndPreservesSavedOrder() {
        val ordered = servers.map { if (it.id == "b") it.copy(address = "0.0.0.0") else it }
        val all = AppSettings(annotations = servers.associate { it.id to NodeAnnotation(pinned = true) })
        val current = WidgetServers(ordered, all, "c")
        assertEquals("a", current.neighbor(false)?.id)
        assertEquals("d", current.neighbor(true)?.id)
    }
}
