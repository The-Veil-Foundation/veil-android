package dev.local.veil.core

import kotlinx.serialization.json.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class VeilRoutingTest {
    @Test
    fun keepsApplicationAndProtocolAlongsideDestination() {
        val rule = RoutingRule(
            processNames = listOf("org.example.app"),
            protocols = listOf("tls"),
            domains = listOf("domain:example.org"),
            port = "443",
        )
        val expected = Json.parseToJsonElement("""
            {"type":"field","balancerTag":"group","processName":["org.example.app"],
             "protocol":["tls"],"domain":["domain:example.org"],"port":"443"}
        """)
        assertEquals(expected.jsonObject, requireNotNull(rule.veilRule("group", balancer = true)))
    }

    @Test
    fun neverWidensUnsupportedRules() {
        val rule = RoutingRule(domains = listOf("domain:example.org"))
        for (invalid in listOf(
            rule.copy(invert = true),
            rule.copy(ruleSets = listOf("external")),
            rule.copy(clashMode = "direct"),
            rule.copy(direction = RuleDirection.SOURCE, ips = listOf("192.168.1.0/24")),
            rule.copy(port = "not-a-port"),
        )) {
            assertFailsWith<IllegalArgumentException> { invalid.veilRule("direct", balancer = false) }
            assertNull(invalid.copy(enabled = false).veilRule("direct", balancer = false))
        }
    }

    @Test
    fun bareDomainsGetDomainPrefixMatchingMacOs() {
        val rule = RoutingRule(
            domains = listOf("youtube.com", "full:exact.org", "keyword:news", "geosite:netflix"),
        )
        val rendered = requireNotNull(rule.veilRule("proxy", balancer = false))
        assertEquals(
            listOf("domain:youtube.com", "full:exact.org", "keyword:news", "geosite:netflix"),
            rendered.getValue("domain").jsonArray.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun supportsSourcePort() {
        val rule = RoutingRule(direction = RuleDirection.SOURCE, port = "1000:2000")
        val rendered = requireNotNull(rule.veilRule("direct", false))
        assertEquals("1000-2000", rendered.getValue("sourcePort").jsonPrimitive.content)
        assertNull(rendered["port"])
    }

    @Test
    fun nativeOutboundIsRetaggedWithoutLosingSettings() {
        val server = ProxyConfig(id = "stable", name = "test", proto = ProxyProtocol.ANYTLS,
            address = "example.org", port = 443, password = "pw")
        val profile = TunnelProfile { node ->
            node.coreOutbound { link, id ->
                assertEquals("stable", id)
                assertEquals("pw", LinkParser.parse(link).password)
                buildJsonObject { put("json", """{"protocol":"anytls","settings":{"password":"pw"}}""") }.toString()
            }
        }.build(server)
        val first = profile.getValue("outbounds").jsonArray.first().jsonObject
        assertEquals("proxy", first.getValue("tag").jsonPrimitive.content)
        assertEquals("pw", first.getValue("settings").jsonObject.getValue("password").jsonPrimitive.content)
    }
}
