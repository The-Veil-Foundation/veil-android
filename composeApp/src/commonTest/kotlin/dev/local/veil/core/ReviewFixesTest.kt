package dev.local.veil.core

import dev.local.veil.platform.VpnPhase
import dev.local.veil.platform.VpnStatus
import dev.local.veil.ui.AppLocale
import dev.local.veil.ui.phaseLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReviewFixesTest {

    @Test
    fun decodeHeaderPreservesPlainTextAndDecodesValidBase64OnlyWithPrefix() {
        assertEquals("Test-Sub", SubscriptionPayload.decodeHeader("Test-Sub"))
        assertEquals("Premium", SubscriptionPayload.decodeHeader("Premium"))
        assertEquals("FastVPN2", SubscriptionPayload.decodeHeader("FastVPN2"))
        assertEquals("My VPN", SubscriptionPayload.decodeHeader("My VPN"))
        assertEquals("R09P", SubscriptionPayload.decodeHeader("R09P"))

        assertEquals("Test-Sub", SubscriptionPayload.decodeHeader("base64:VGVzdC1TdWI="))
        assertEquals("Test-Sub", SubscriptionPayload.decodeHeader("BASE64:VGVzdC1TdWI"))
        assertEquals("Привет", SubscriptionPayload.decodeHeader("base64:0J/RgNC40LLQtdGC"))

        // Invalid UTF-8 bytes or invalid base64 under base64: prefix must not emit replacement chars.
        assertEquals("", SubscriptionPayload.decodeHeader("base64:Test-Sub"))
        assertEquals("", SubscriptionPayload.decodeHeader("base64:Premium"))
        assertEquals("", SubscriptionPayload.decodeHeader("base64:"))
        assertEquals("", SubscriptionPayload.decodeHeader("base64:!!!"))
        assertEquals("", SubscriptionPayload.decodeHeader("base64:VGVzdA==!!!"))
        assertEquals("", SubscriptionPayload.decodeHeader(null))
    }

    @Test
    fun subscriptionHeadersOmitDeviceInfoUnlessHwidIsEnabled() {
        val defaults = AppSettings()
        assertFalse(defaults.sendHwid)
        assertEquals(SpoofPreset.HAPP, defaults.spoofPreset)
        assertEquals(SubscriptionPayload.HAPP_USER_AGENT, defaults.resolvedSpoofUserAgent)

        val privateHeaders = SubscriptionPayload.requestHeaders(
            userAgent = defaults.resolvedSpoofUserAgent,
            hwid = null,
            deviceOs = "Android",
            deviceModel = "Pixel 9",
            osVersion = "15",
        )
        assertEquals(SubscriptionPayload.HAPP_USER_AGENT, privateHeaders["User-Agent"])
        assertNull(privateHeaders["X-Hwid"])
        assertNull(privateHeaders["X-Device-OS"])
        assertNull(privateHeaders["X-Device-Model"])
        assertNull(privateHeaders["X-Ver-OS"])

        val identifiedHeaders = SubscriptionPayload.requestHeaders(
            userAgent = SubscriptionPayload.HAPP_USER_AGENT,
            hwid = "0123456789ABCDEF",
            deviceOs = "Android",
            deviceModel = "Pixel 9",
            osVersion = "15",
        )
        assertEquals("0123456789ABCDEF", identifiedHeaders["X-Hwid"])
        assertEquals("Android", identifiedHeaders["X-Device-OS"])
        assertEquals("Pixel 9", identifiedHeaders["X-Device-Model"])
        assertEquals("15", identifiedHeaders["X-Ver-OS"])
    }

    @Test
    fun migratedSettingsDropsLegacyBootstrapDns() {
        val legacy = AppSettings(
            settingsVersion = 2,
            dnsSettings = DnsSettings(
                servers = DnsSettings.defaultServers() + DnsServerEntry(
                    tag = "dns-bootstrap",
                    kind = DnsServerKind.UDP,
                    server = "1.1.1.1",
                    detour = "direct",
                ),
            ),
        ).migrated()
        assertFalse(legacy.dnsSettings.servers.any { it.tag == "dns-bootstrap" })
    }

    @Test
    fun connectionStatusDoesNotClaimProtectedWhenOfflineOrServerFailing() {
        val saved = AppLocale.language
        try {
            AppLocale.language = AppLanguage.EN

            val healthy = VpnStatus(phase = VpnPhase.CONNECTED, serverName = "Test")
            assertFalse(healthy.isDegraded)
            assertEquals("Protected", phaseLabel(healthy, checking = false))

            val offline = healthy.copy(noNetwork = true)
            assertTrue(offline.isDegraded)
            assertEquals("No network", phaseLabel(offline, checking = false))

            val failing = healthy.copy(serverFailing = true)
            assertTrue(failing.isDegraded)
            assertEquals("Server unreachable", phaseLabel(failing, checking = false))

            AppLocale.language = AppLanguage.RU
            assertEquals("Нет сети", phaseLabel(offline, checking = false))
            assertEquals("Сервер не отвечает", phaseLabel(failing, checking = false))
            assertEquals("Защищено", phaseLabel(healthy, checking = false))
        } finally {
            AppLocale.language = saved
        }
    }

    @Test
    fun coreErrorMessagesFollowSelectedLanguage() {
        val saved = AppLocale.language
        val cyrillic = Regex("[А-Яа-яЁё]")
        try {
            AppLocale.language = AppLanguage.EN
            val empty = SubscriptionPayload.classify("") as SubscriptionPayload.Body.Failure
            assertFalse(cyrillic.containsMatchIn(empty.message), "Expected English: ${empty.message}")

            val unknown = SubscriptionPayload.classify("not a valid subscription") as SubscriptionPayload.Body.Failure
            assertFalse(cyrillic.containsMatchIn(unknown.message), "Expected English: ${unknown.message}")

            val linkErr = runCatching { LinkParser.parse("not-a-link") }.exceptionOrNull()?.message.orEmpty()
            assertTrue(linkErr.isNotBlank())
            assertFalse(cyrillic.containsMatchIn(linkErr), "Expected English: $linkErr")

            AppLocale.language = AppLanguage.RU
            val emptyRu = SubscriptionPayload.classify("") as SubscriptionPayload.Body.Failure
            assertTrue(cyrillic.containsMatchIn(emptyRu.message), "Expected Russian: ${emptyRu.message}")
        } finally {
            AppLocale.language = saved
        }
    }
}
