package dev.local.veil.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PingSettingsTest {
    @Test
    fun legacySettingsKeepGetAndDefaultUrl() {
        val settings = Json.decodeFromString<AppSettings>("{}")

        assertEquals(ProxyPingRequest.DEFAULT, ProxyPingRequest.from(settings.pingMode, settings.pingUrl))
    }

    @Test
    fun savedHeadModeUsesTheCustomUrl() {
        val url = "https://example.org:8443/check?probe=1"
        val settings = AppSettings(pingMode = PingMode.PROXY_HEAD, pingUrl = url)
        val restored = Json.decodeFromString<AppSettings>(Json.encodeToString(settings))

        assertEquals(ProxyPingRequest(ProxyPingMethod.HEAD, url), ProxyPingRequest.from(restored.pingMode, restored.pingUrl))
        assertEquals(ProxyPingRequest(ProxyPingMethod.GET, url), ProxyPingRequest.from(PingMode.PROXY_GET, url))
        assertEquals(
            ProxyPingRequest(ProxyPingMethod.GET, url, warm = true),
            ProxyPingRequest.from(PingMode.PROXY_GET, url, warm = true),
        )
        assertEquals(
            ProxyPingRequest(ProxyPingMethod.HEAD, url, warm = true),
            ProxyPingRequest.from(PingMode.PROXY_HEAD, url, warm = true),
        )
    }

    @Test
    fun onlyProxyModesCreateARequest() {
        assertNull(ProxyPingRequest.from(PingMode.TCP, DEFAULT_PING_URL))
        assertNull(ProxyPingRequest.from(PingMode.ICMP, DEFAULT_PING_URL))
        assertNull(ProxyPingRequest.from(PingMode.TCP, DEFAULT_PING_URL, warm = true))
        assertNull(ProxyPingRequest.from(PingMode.ICMP, DEFAULT_PING_URL, warm = true))
    }

    @Test
    fun invalidUrlsDoNotReplaceTheSavedTarget() {
        assertNull(normalizePingUrl("https://"))
        assertNull(normalizePingUrl("https://example.org:99999/"))
        assertNull(normalizePingUrl("http://example.org/"))
        assertNull(normalizePingUrl("https://test@example.org/"))
        assertEquals("", normalizePingUrl("  "))
        assertEquals("https://[2001:db8::1]/ping", normalizePingUrl(" https://[2001:db8::1]/ping "))
        assertEquals(ProxyPingRequest.DEFAULT, ProxyPingRequest.from(PingMode.PROXY_GET, "invalid"))
    }

    @Test
    fun pingTimeoutAndConcurrencyNormalizeCleanly() {
        assertEquals(5000, resolvePingTimeoutMs(PingMode.PROXY_GET, warm = false, timeoutSeconds = 0))
        assertEquals(7000, resolvePingTimeoutMs(PingMode.PROXY_HEAD, warm = true, timeoutSeconds = 0))
        assertEquals(1500, resolvePingTimeoutMs(PingMode.TCP, warm = false, timeoutSeconds = 0))
        assertEquals(2000, resolvePingTimeoutMs(PingMode.ICMP, warm = false, timeoutSeconds = 0))
        assertEquals(2000, resolvePingTimeoutMs(PingMode.PROXY_GET, warm = false, timeoutSeconds = 2))
        assertEquals(2000, resolvePingTimeoutMs(PingMode.PROXY_GET, warm = true, timeoutSeconds = 2))
        assertEquals(15000, resolvePingTimeoutMs(PingMode.PROXY_GET, warm = true, timeoutSeconds = 99))
        assertEquals(1, normalizePingConcurrency(0))
        assertEquals(12, normalizePingConcurrency(12))
        assertEquals(32, normalizePingConcurrency(99))
    }
}
