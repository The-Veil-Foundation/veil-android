package dev.local.veil.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoutingConfigTest {

    private val node = ProxyConfig(
        name = "node",
        proto = ProxyProtocol.VLESS,
        address = "198.51.100.7",
        port = 443,
        uuid = "11111111-1111-1111-1111-111111111111",
    )

    private fun json(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun profileRendersUserRuleBeforeCatchAll() {
        val rule = RoutingRule(
            name = "direct example",
            target = RuleTarget(TargetKind.DIRECT),
            domains = listOf("domain:example.com"),
        )
        val config = json(profileJson(node, TunnelOptions(rules = listOf(rule))))
        val rules = (config["routing"]!!.jsonObject["rules"]!! as JsonArray)
            .map { it.jsonObject }

        val direct = rules.firstOrNull { it["outboundTag"]?.jsonPrimitive?.content == "direct" }
            ?: error("нет правила direct")
        assertEquals("domain:example.com", (direct["domain"] as JsonArray)[0].jsonPrimitive.content)

        val last = rules.last()
        assertEquals("proxy", last["outboundTag"]?.jsonPrimitive?.content)
    }

    @Test
    fun profileBuildsBalancerForFastestGroup() {
        val member = node.copy(id = "m1", name = "m1")
        val member2 = node.copy(id = "m2", name = "m2", port = 8443)
        val config = json(
            profileJson(
                node,
                TunnelOptions(balancerMembers = listOf(member, member2)),
            ),
        )
        val routing = config["routing"]!!.jsonObject
        val balancers = routing["balancers"] as JsonArray
        val balancer = balancers[0].jsonObject
        assertEquals("proxy", balancer["tag"]!!.jsonPrimitive.content)
        assertEquals(2, (balancer["selector"] as JsonArray).size)
        assertEquals("bal-0", balancer["fallbackTag"]!!.jsonPrimitive.content)
        assertTrue(config.containsKey("observatory"))
        assertEquals(
            "3m",
            config["observatory"]!!.jsonObject["probeInterval"]!!.jsonPrimitive.content,
        )
        val lastRule = (routing["rules"] as JsonArray).last().jsonObject
        assertEquals("proxy", lastRule["balancerTag"]!!.jsonPrimitive.content)
    }

    @Test
    fun profileUsesBatteryFriendlyKeepAlive() {
        val config = json(profileJson(node, TunnelOptions()))
        val proxy = (config["outbounds"] as JsonArray).map { it.jsonObject }
            .first { it["tag"]?.jsonPrimitive?.content == "proxy" }
        val sockopt = proxy["streamSettings"]!!.jsonObject["sockopt"]!!.jsonObject
        assertEquals("60", sockopt["tcpKeepAliveIdle"]!!.jsonPrimitive.content)
        assertEquals("30", sockopt["tcpKeepAliveInterval"]!!.jsonPrimitive.content)
    }

    @Test
    fun profileProbesLargeBalancerLessOften() {

        val members = (1..21).map { node.copy(id = "m$it", name = "m$it") }
        val config = json(profileJson(node, TunnelOptions(balancerMembers = members)))
        assertEquals(
            "5m",
            config["observatory"]!!.jsonObject["probeInterval"]!!.jsonPrimitive.content,
        )
    }
}
