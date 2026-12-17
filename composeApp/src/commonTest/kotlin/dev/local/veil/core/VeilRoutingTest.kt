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
            rule.copy(direction = RuleDirection.SOURCE, port = "443"),
            rule.copy(port = "not-a-port"),
        )) {
            assertFailsWith<IllegalArgumentException> { invalid.veilRule("direct", balancer = false) }
            assertNull(invalid.copy(enabled = false).veilRule("direct", balancer = false))
        }
    }

    @Test
    fun usesNativeOutboundForAdditionalProtocols() {
        for (proto in listOf(ProxyProtocol.HYSTERIA2, ProxyProtocol.TUIC, ProxyProtocol.ANYTLS)) {
            val server = ProxyConfig(name = "test", proto = proto, address = "example.org", port = 443)
            val config = XrayConfig.build(server) { node, tag ->
                assertEquals(server, node)
                buildJsonObject { put("tag", tag); put("protocol", node.proto.wire) }
            }
            val first = config.getValue("outbounds").jsonArray.first().jsonObject
            assertEquals("proxy", first.getValue("tag").jsonPrimitive.content)
            assertEquals(proto.wire, first.getValue("protocol").jsonPrimitive.content)
        }
    }
}
