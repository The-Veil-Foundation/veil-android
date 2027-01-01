package dev.local.veil.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NetworkInfoTest {
    @Test
    fun parsesIpWhoIsPayload() {
        val raw = """
            {
              "ip": "203.0.113.42",
              "success": true,
              "country": "Netherlands",
              "country_code": "NL",
              "region": "North Holland",
              "city": "Amsterdam",
              "connection": {
                "asn": 24940,
                "org": "Hetzner Online GmbH",
                "isp": "Hetzner"
              },
              "timezone": {
                "id": "Europe/Amsterdam"
              }
            }
        """.trimIndent()

        val parsed = IpInfoParser.parse(raw, viaVpn = true, latencyMs = 85)
        assertNotNull(parsed)
        assertEquals("203.0.113.42", parsed.ip)
        assertEquals("Netherlands", parsed.country)
        assertEquals("NL", parsed.countryCode)
        assertEquals("Amsterdam", parsed.city)
        assertEquals("North Holland", parsed.region)
        assertEquals("Hetzner", parsed.isp)
        assertEquals("AS24940", parsed.asn)
        assertEquals("Europe/Amsterdam", parsed.timezone)
        assertEquals(true, parsed.viaVpn)
        assertEquals(85, parsed.latencyMs)
        assertEquals("Amsterdam, North Holland, Netherlands", parsed.locationLine)
        assertEquals("AS24940 Hetzner", parsed.providerLine)
    }

    @Test
    fun parsesIpInfoIoPayload() {
        val raw = """
            {
              "ip": "198.51.100.7",
              "city": "Frankfurt",
              "region": "Hesse",
              "country": "DE",
              "org": "AS13335 Cloudflare, Inc.",
              "timezone": "Europe/Berlin"
            }
        """.trimIndent()

        val parsed = IpInfoParser.parse(raw, viaVpn = false, latencyMs = 31)
        assertNotNull(parsed)
        assertEquals("198.51.100.7", parsed.ip)
        assertEquals("DE", parsed.countryCode)
        assertEquals("Frankfurt", parsed.city)
        assertEquals("Cloudflare, Inc.", parsed.isp)
        assertEquals("AS13335", parsed.asn)
        assertEquals("Europe/Berlin", parsed.timezone)
        assertEquals(false, parsed.viaVpn)
    }

    @Test
    fun rejectsFailedOrEmptyPayload() {
        assertNull(IpInfoParser.parse("""{"success":false,"message":"rate limit"}""", viaVpn = false, latencyMs = 10))
        assertNull(IpInfoParser.parse("""{"error":true,"reason":"Quota"}""", viaVpn = false, latencyMs = 10))
        assertNull(IpInfoParser.parse("not json", viaVpn = false, latencyMs = 10))
    }
}
