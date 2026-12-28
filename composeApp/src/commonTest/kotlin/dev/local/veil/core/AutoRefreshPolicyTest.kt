package dev.local.veil.core

import dev.local.veil.platform.NetworkKind
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AutoRefreshPolicyTest {

    private val subA = Subscription(url = "https://panel.example/a", lastFetched = 0L, autoUpdate = true)
    private val subB = Subscription(url = "https://panel.example/b", lastFetched = 0L, autoUpdate = true)
    private val manualSub = Subscription(url = "https://panel.example/manual", lastFetched = 0L, autoUpdate = false)

    @Test
    fun `default AppSettings leaves Wi-Fi-only auto-refresh disabled`() {
        assertFalse(AppSettings().autoRefreshWifiOnly)
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString<AppSettings>("""{"autoRefreshHours":12}""")
        assertEquals(12, decoded.autoRefreshHours)
        assertFalse(decoded.autoRefreshWifiOnly)
    }

    @Test
    fun `subscription requestAs resolves expected User-Agent`() {
        val base = Subscription(url = "https://panel.example/sub")
        assertEquals(null, base.effectiveRequestUserAgent())
        assertEquals(
            SubscriptionPayload.HAPP_USER_AGENT,
            base.copy(requestAs = SubscriptionRequestProfile.XRAY_JSON).effectiveRequestUserAgent(),
        )
        assertEquals(
            SubscriptionRequestProfile.SINGBOX_USER_AGENT,
            base.copy(requestAs = SubscriptionRequestProfile.SINGBOX).effectiveRequestUserAgent(),
        )
        assertEquals(
            "MyClient/2.0",
            base.copy(requestAs = SubscriptionRequestProfile.CUSTOM, userAgent = " MyClient/2.0 ").effectiveRequestUserAgent(),
        )
    }

    @Test
    fun `respects wifiOnly toggle and offline state`() {
        val policy = AutoRefreshPolicy()
        val now = 10 * 3_600_000L

        assertEquals(
            listOf(subA),
            policy.dueSubscriptions(listOf(subA, manualSub), intervalHours = 6, wifiOnly = false, network = NetworkKind.CELLULAR_OR_METERED, nowMs = now),
        )
        assertTrue(
            policy.dueSubscriptions(listOf(subA), intervalHours = 6, wifiOnly = true, network = NetworkKind.CELLULAR_OR_METERED, nowMs = now).isEmpty(),
        )
        assertTrue(
            policy.dueSubscriptions(listOf(subA), intervalHours = 6, wifiOnly = true, network = NetworkKind.UNKNOWN, nowMs = now).isEmpty(),
        )
        assertEquals(
            listOf(subA),
            policy.dueSubscriptions(listOf(subA), intervalHours = 6, wifiOnly = true, network = NetworkKind.WIFI_OR_UNMETERED, nowMs = now),
        )
        assertTrue(
            policy.dueSubscriptions(listOf(subA), intervalHours = 6, wifiOnly = false, network = NetworkKind.OFFLINE, nowMs = now).isEmpty(),
        )
        assertTrue(
            policy.dueSubscriptions(listOf(subA), intervalHours = 0, wifiOnly = false, network = NetworkKind.WIFI_OR_UNMETERED, nowMs = now).isEmpty(),
        )
    }

    @Test
    fun `applies per-URL failure cooldown and clears it on success or network reset`() {
        val cooldown = 30 * 60_000L
        val policy = AutoRefreshPolicy(failureCooldownMs = cooldown)
        val start = 10 * 3_600_000L

        policy.recordFailure(subA.url, nowMs = start)

        // Immediately and 29m later: subA is cooled down, subB is still due.
        assertEquals(
            listOf(subB),
            policy.dueSubscriptions(listOf(subA, subB), intervalHours = 6, wifiOnly = false, network = NetworkKind.CELLULAR_OR_METERED, nowMs = start + 29 * 60_000L),
        )
        // After 30m: subA is eligible again.
        assertEquals(
            listOf(subA, subB),
            policy.dueSubscriptions(listOf(subA, subB), intervalHours = 6, wifiOnly = false, network = NetworkKind.CELLULAR_OR_METERED, nowMs = start + cooldown),
        )

        // Switching to Wi-Fi / connecting VPN clears cooldowns immediately.
        policy.recordFailure(subA.url, nowMs = start + cooldown)
        policy.clearCooldowns()
        assertEquals(
            listOf(subA),
            policy.dueSubscriptions(listOf(subA), intervalHours = 6, wifiOnly = true, network = NetworkKind.WIFI_OR_UNMETERED, nowMs = start + cooldown + 1_000L),
        )

        // In-flight URLs are never re-dispatched.
        assertTrue(
            policy.dueSubscriptions(listOf(subA), intervalHours = 6, wifiOnly = false, network = NetworkKind.WIFI_OR_UNMETERED, nowMs = start + cooldown + 1_000L, inFlightUrls = setOf(subA.url)).isEmpty(),
        )
    }
}
