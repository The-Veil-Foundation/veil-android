package org.veil.core

import org.veil.ui.translations.Translations
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeUxAndPingCacheTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun server(
        id: String,
        name: String = id,
        address: String = "example.com",
        port: Int = 443,
        source: String? = null,
    ) = ProxyConfig(
        id = id,
        name = name,
        proto = ProxyProtocol.VLESS,
        address = address,
        port = port,
        uuid = "11111111-1111-1111-1111-111111111111",
        source = source,
    )

    @Test
    fun pingCacheRoundTripsMeasuredAndTimedOutEntries() {
        val original = PingCache(
            mode = PingMode.PROXY_GET,
            pingUrl = "https://www.gstatic.com/generate_204",
            results = mapOf(
                "fast" to 42,
                "slow" to 280,
                "dead" to null,
            ),
        )
        val encoded = json.encodeToString(PingCache.serializer(), original)
        val restored = json.decodeFromString(PingCache.serializer(), encoded)

        assertEquals(original, restored)
        assertTrue("dead" in restored.results)
        assertNull(restored.results["dead"])
    }

    @Test
    fun pingCacheMatchesModeAndProxyUrlAndPrunesDeletedServers() {
        val proxyCache = PingCache(
            mode = PingMode.PROXY_GET,
            pingUrl = "https://example.org/204",
            warm = true,
            results = mapOf("a" to 50, "b" to null, "gone" to 90),
        )
        assertTrue(proxyCache.matches(AppSettings(pingMode = PingMode.PROXY_GET, pingUrl = " https://example.org/204 ", pingWarm = true)))
        assertFalse(proxyCache.matches(AppSettings(pingMode = PingMode.PROXY_GET, pingUrl = "https://example.org/204", pingWarm = false)))
        assertFalse(proxyCache.matches(AppSettings(pingMode = PingMode.PROXY_HEAD, pingUrl = "https://example.org/204", pingWarm = true)))
        assertFalse(proxyCache.matches(AppSettings(pingMode = PingMode.PROXY_GET, pingUrl = "https://other.org/204", pingWarm = true)))

        val tcpCache = PingCache(mode = PingMode.TCP, pingUrl = "ignored", warm = false, results = mapOf("a" to 12))
        assertTrue(tcpCache.matches(AppSettings(pingMode = PingMode.TCP, pingUrl = "https://anything.example", pingWarm = true)))

        val pruned = proxyCache.pruned(setOf("a", "b"))
        assertEquals(mapOf("a" to 50, "b" to null), pruned.results)
    }

    @Test
    fun appSettingsPersistsSortHomeSourceAndConnectionStyle() {
        val legacy = json.decodeFromString(AppSettings.serializer(), "{}")
        assertEquals(ServerSortOrder.SOURCE, legacy.serverSortOrder)
        assertNull(legacy.homeSourceKey)
        assertEquals(emptySet(), legacy.collapsedGroups)
        assertFalse(legacy.pingWarm)
        assertTrue(legacy.showSourcesTab)
        assertEquals(ConnectionStyle.CARD, legacy.connectionStyle)

        for (style in ConnectionStyle.entries) {
            val saved = AppSettings(
                serverSortOrder = ServerSortOrder.PING,
                homeSourceKey = "https://sub.example/a",
                collapsedGroups = setOf("https://sub.example/a", "manual"),
                pingWarm = true,
                connectionStyle = style,
            )
            val restored = json.decodeFromString(
                AppSettings.serializer(),
                json.encodeToString(AppSettings.serializer(), saved),
            )
            assertEquals(ServerSortOrder.PING, restored.serverSortOrder)
            assertEquals("https://sub.example/a", restored.homeSourceKey)
            assertEquals(setOf("https://sub.example/a", "manual"), restored.collapsedGroups)
            assertTrue(restored.pingWarm)
            assertEquals(style, restored.connectionStyle)
        }
    }

    @Test
    fun sortServersByPingOrdersResponsiveThenUnmeasuredThenTimedOutThenPlaceholders() {
        val placeholder = server("info", address = "0.0.0.0", port = 1)
        val dead = server("dead")
        val slow = server("slow")
        val unmeasured1 = server("unm1")
        val fast = server("fast")
        val unmeasured2 = server("unm2")
        val tied = server("tied")

        val pings = mapOf(
            "dead" to null,
            "slow" to 180,
            "fast" to 45,
            "tied" to 45,
        )

        val sorted = sortServersByPing(
            listOf(placeholder, dead, slow, unmeasured1, fast, unmeasured2, tied),
            pings,
        )
        assertEquals(
            listOf("fast", "tied", "slow", "unm1", "unm2", "dead", "info"),
            sorted.map { it.id },
        )
    }

    @Test
    fun resolveHomeSourceKeyFocusesSelectedGroupAndRespectsAllChoice() {
        val subs = listOf("https://a.example/sub", "https://b.example/sub", "https://c.example/sub")

        // Single source hides the tabs and shows all
        assertEquals(
            SOURCE_FILTER_ALL,
            resolveHomeSourceKey(null, listOf(subs[0]), hasManualServers = false, selectedServerSource = subs[0], hasSelectedServer = true),
        )

        // Multiple sources with no saved tab defaults to the selected server's subscription
        assertEquals(
            subs[1],
            resolveHomeSourceKey(null, subs, hasManualServers = true, selectedServerSource = subs[1], hasSelectedServer = true),
        )

        // Selected manual server defaults to Manual tab
        assertEquals(
            SOURCE_FILTER_MANUAL,
            resolveHomeSourceKey(null, subs, hasManualServers = true, selectedServerSource = null, hasSelectedServer = true),
        )

        // Explicit All choice is preserved
        assertEquals(
            SOURCE_FILTER_ALL,
            resolveHomeSourceKey(SOURCE_FILTER_ALL, subs, hasManualServers = true, selectedServerSource = subs[1], hasSelectedServer = true),
        )

        // Deleted saved subscription falls back cleanly to selected server's source
        assertEquals(
            subs[2],
            resolveHomeSourceKey("https://removed.example/sub", subs, hasManualServers = false, selectedServerSource = subs[2], hasSelectedServer = true),
        )

        // Deleted manual servers fall back to first subscription
        assertEquals(
            subs[0],
            resolveHomeSourceKey(SOURCE_FILTER_MANUAL, subs, hasManualServers = false, selectedServerSource = null, hasSelectedServer = false),
        )
    }

    @Test
    fun resolveHomeRefreshTargetsScopesToSelectedSubscription() {
        val subA = Subscription(url = "https://a.example/sub", name = "A")
        val subB = Subscription(url = "https://b.example/sub", name = "B")
        val subs = listOf(subA, subB)

        // Specific subscription selected: refresh only that one
        assertEquals(listOf(subB), resolveHomeRefreshTargets(subB.url, subs))
        assertEquals(listOf(subA), resolveHomeRefreshTargets(subA.url, subs))

        // All selected: refresh every subscription
        assertEquals(subs, resolveHomeRefreshTargets(SOURCE_FILTER_ALL, subs))

        // Manual tab selected: nothing to refresh
        assertEquals(emptyList(), resolveHomeRefreshTargets(SOURCE_FILTER_MANUAL, subs))

        // Unknown / deleted subscription URL: nothing to refresh
        assertEquals(emptyList(), resolveHomeRefreshTargets("https://gone.example/sub", subs))
    }

    @Test
    fun subscriptionReorderingRespectsPinnedAndUnpinnedBuckets() {
        val p1 = Subscription(url = "https://p1.example", pinned = true)
        val p2 = Subscription(url = "https://p2.example", pinned = true)
        val u1 = Subscription(url = "https://u1.example", pinned = false)
        val u2 = Subscription(url = "https://u2.example", pinned = false)
        val u3 = Subscription(url = "https://u3.example", pinned = false)

        val initial = listOf(u1, p1, u2, p2, u3)
        // Moving u1 down moves it past u2 in visual unpinned order (even though p1/p2 were interleaved)
        val movedDown = moveSubscriptionInOrder(initial, u1.url, +1)
        assertEquals(listOf(p1.url, p2.url, u2.url, u1.url, u3.url), movedDown.map { it.url })

        // Drag reorder preserves pinned items ahead of unpinned items
        val dragged = reorderSubscriptions(movedDown, listOf(p2.url, p1.url, u3.url, u1.url, u2.url))
        assertEquals(listOf(p2.url, p1.url, u3.url, u1.url, u2.url), dragged.map { it.url })
    }

    @Test
    fun placeholderZeroAddressServersAreExcludedFromGroups() {
        val info = server("info", address = "0.0.0.0", port = 443)
        val infoTrailingDot = server("info2", address = "0.0.0.0.", port = 443)
        val real = server("real", address = "de.example.com", port = 443)
        assertTrue(info.isPlaceholder)
        assertTrue(infoTrailingDot.isPlaceholder)
        assertTrue(!real.isPlaceholder)

        val manualGroup = ServerGroup(id = "g1", name = "Manual", memberIds = listOf(info.id, real.id))
        val autoGroup = ServerGroup(id = "g2", name = "Auto", kind = GroupKind.URLTEST, query = GroupQuery())
        val all = listOf(info, infoTrailingDot, real)

        assertEquals(listOf("real"), manualGroup.members(all).map { it.id })
        assertEquals(listOf("real"), autoGroup.members(all).map { it.id })
        assertEquals("de.example.com", autoGroup.representative(all)?.address)

        val onlyPlaceholdersGroup = ServerGroup(id = "g3", name = "OnlyInfo", memberIds = listOf(info.id))
        assertEquals(emptyList(), onlyPlaceholdersGroup.members(all))
        assertEquals(null, onlyPlaceholdersGroup.representative(all))
    }

    @Test
    fun newHomeUxStringsAreTranslatedAcrossAllAdditionalLanguages() {
        val keys = listOf(
            "Connection button",
            "Card",
            "Compact",
            "Bottom",
            "Floating",
            "Server sorting",
            "Choose source",
            "Stop ping",
            "Measure on warm connection",
            "Time the second request, skipping handshake",
            "Source settings",
            "Refresh subscription",
        )
        for (language in AppLanguage.entries.filter { it !in listOf(AppLanguage.SYSTEM, AppLanguage.RU, AppLanguage.EN) }) {
            for (key in keys) {
                val translated = Translations.translate(key, language)
                if (language == AppLanguage.FR && key == "Compact") continue
                assertNotEquals(key, translated, "${language.name} missing translation for '$key'")
            }
        }
    }
}
