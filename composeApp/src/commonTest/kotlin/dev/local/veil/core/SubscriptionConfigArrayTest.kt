package dev.local.veil.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SubscriptionConfigArrayTest {

    private val body = """
    [
      {
        "remarks": "Тест · Эстония",
        "observatory": {
          "subjectSelector": ["A-REALITY", "A-TLS"],
          "probeUrl": "https://www.gstatic.com/generate_204",
          "probeInterval": "30s"
        },
        "routing": {
          "domainStrategy": "IPIfNonMatch",
          "rules": [
            { "type": "field", "ip": ["geoip:private"], "outboundTag": "direct" },
            { "type": "field", "domain": ["geosite:private"], "outboundTag": "direct" },
            { "type": "field", "domain": ["geosite:category-ads-all"], "outboundTag": "block" },
            { "type": "field", "network": "tcp,udp", "balancerTag": "auto" }
          ],
          "balancers": [
            { "tag": "auto", "selector": ["A-REALITY", "A-TLS"], "strategy": { "type": "leastLoad" } }
          ]
        },
        "outbounds": [
          {
            "tag": "A-REALITY", "protocol": "vless",
            "settings": { "vnext": [ { "address": "192.0.2.10", "port": 2443,
              "users": [ { "id": "0f1e2d3c-4b5a-6978-8a9b-0c1d2e3f4a5b", "encryption": "none", "flow": "xtls-rprx-vision" } ] } ] },
            "streamSettings": { "network": "tcp", "security": "reality",
              "realitySettings": { "serverName": "example.com", "fingerprint": "firefox",
                "publicKey": "J8a3kL9mN2pQ4rS6tU8vW0xY2zA4bC6dE8fG0hI2jK0", "shortId": "ab12cd34" } }
          },
          {
            "tag": "A-TLS", "protocol": "vless",
            "settings": { "vnext": [ { "address": "192.0.2.10", "port": 1443,
              "users": [ { "id": "0f1e2d3c-4b5a-6978-8a9b-0c1d2e3f4a5b", "encryption": "none" } ] } ] },
            "streamSettings": { "network": "tcp", "security": "tls",
              "tlsSettings": { "serverName": "example.org", "fingerprint": "firefox" } }
          },
          { "tag": "direct", "protocol": "freedom" },
          { "tag": "block", "protocol": "blackhole" }
        ]
      }
    ]
    """.trimIndent()

    private fun node(): ProxyConfig {
        val result = SubscriptionPayload.classify(body)
        assertIs<SubscriptionPayload.Body.Ok>(result)
        assertEquals(SubscriptionPayload.Format.XRAY_CONFIGS, result.format)
        assertEquals(1, result.nodes.size)
        return result.nodes.single()
    }

    @Test
    fun userRulesAreAppliedToImportedConfigs() {
        val options = TunnelOptions(rules = listOf(
            RoutingRule(target = RuleTarget.Direct, domains = listOf("domain:example.org")),
            RoutingRule(target = RuleTarget.Proxy, domains = listOf("domain:example.net")),
        ))
        val result = testProfile.build(node(), options)
        val routing = result["routing"]!!.jsonObject
        val rules = routing["rules"]!!.jsonArray
        assertEquals("domain:example.org", rules[0].jsonObject["domain"]!!.jsonArray[0].jsonPrimitive.content)
        val directTag = rules[0].jsonObject["outboundTag"]!!.jsonPrimitive.content
        assertTrue(result["outbounds"]!!.jsonArray.any {
            it.jsonObject["tag"]?.jsonPrimitive?.content == directTag &&
                it.jsonObject["protocol"]?.jsonPrimitive?.content == "freedom"
        })
        assertEquals("auto", rules[1].jsonObject["balancerTag"]!!.jsonPrimitive.content)
        assertEquals("auto", rules.last().jsonObject["balancerTag"]!!.jsonPrimitive.content)
        assertEquals(2, result["outbounds"]!!.jsonArray.count {
            it.jsonObject["tag"]?.jsonPrimitive?.content in listOf("A-REALITY", "A-TLS")
        })
    }

    @Test
    fun `config array becomes one balanced node`() {
        val node = node()
        assertEquals("Тест · Эстония", node.name)
        assertEquals(2, node.balanced)
    }

    @Test
    fun `geo matchers are stripped because the app ships no geo database`() {
        val text = profileJson(node(), TunnelOptions(geoAvailable = false))
        assertFalse("geoip:" in text, "geoip: оставил бы ядро без запуска")
        assertFalse("geosite:" in text, "geosite: оставил бы ядро без запуска")

        assertTrue("10.0.0.0/8" in text)
        assertTrue("domain:local" in text)

        assertFalse("category-ads" in text)
        val rules = Json.parseToJsonElement(text).jsonObject["routing"]!!.jsonObject["rules"]!!.jsonArray
        assertEquals(3, rules.size)

        assertTrue("balancerTag" in text)
        assertTrue("leastLoad" in text)
    }

    @Test
    fun `geo matchers are kept when the database is present`() {
        val text = profileJson(node(), TunnelOptions(geoAvailable = true))
        assertTrue("geoip:private" in text)
        assertTrue("geosite:category-ads-all" in text)
    }

    @Test
    fun `inbounds are replaced by the tunnel`() {
        val text = profileJson(node(), TunnelOptions())
        assertTrue("\"protocol\":\"tun\"" in text)
    }

    @Test
    fun `provider balancer gets a fallback tag`() {
        val config = Json.parseToJsonElement(profileJson(node(), TunnelOptions())).jsonObject
        val balancer = config["routing"]!!.jsonObject["balancers"]!!.jsonArray.single().jsonObject

        assertEquals("A-REALITY", balancer["fallbackTag"]?.jsonPrimitive?.content)
    }

    @Test
    fun `provider probes are slowed down for battery`() {
        val config = Json.parseToJsonElement(profileJson(node(), TunnelOptions())).jsonObject
        val observatory = config["observatory"]!!.jsonObject

        assertEquals("3m", observatory["probeInterval"]!!.jsonPrimitive.content)
        assertEquals(2, observatory["subjectSelector"]!!.jsonArray.size)
    }

    @Test
    fun `provider burst probes are slowed down for battery`() {
        val withBurst = body.replace(
            "\"remarks\": \"Тест · Эстония\",",
            "\"burstObservatory\": { \"subjectSelector\": [\"A-REALITY\"], " +
                "\"pingConfig\": { \"destination\": \"https://www.gstatic.com/generate_204\", " +
                "\"interval\": \"10s\", \"sampling\": 3, \"timeout\": \"5s\" } },\n        " +
                "\"remarks\": \"Тест · Эстония\",",
        )
        val parsed = SubscriptionPayload.classify(withBurst)
        assertIs<SubscriptionPayload.Body.Ok>(parsed)
        val config = Json.parseToJsonElement(
            profileJson(parsed.nodes.single(), TunnelOptions()),
        ).jsonObject
        val ping = config["burstObservatory"]!!.jsonObject["pingConfig"]!!.jsonObject

        assertEquals("60s", ping["interval"]!!.jsonPrimitive.content)
    }

    @Test
    fun `provider tcp keepalive is relaxed for mobile networks`() {
        val config = Json.parseToJsonElement(profileJson(node(), TunnelOptions())).jsonObject
        val outbounds = config["outbounds"]!!.jsonArray.map { it.jsonObject }
        val reality = outbounds.first { it["tag"]?.jsonPrimitive?.content == "A-REALITY" }
        val sockopt = reality["streamSettings"]!!.jsonObject["sockopt"]!!.jsonObject
        assertEquals("60", sockopt["tcpKeepAliveIdle"]!!.jsonPrimitive.content)
        assertEquals("30", sockopt["tcpKeepAliveInterval"]!!.jsonPrimitive.content)

        val direct = outbounds.first { it["tag"]?.jsonPrimitive?.content == "direct" }
        assertTrue(direct["streamSettings"] == null)
    }

    @Test
    fun `provider policy keeps its levels and gets outbound counters`() {
        val withPolicy = body.replace(
            "\"remarks\": \"Тест · Эстония\",",
            "\"policy\": { \"levels\": { \"0\": { \"connIdle\": 300 } }, " +
                "\"system\": { \"statsInboundUplink\": true } },\n        " +
                "\"remarks\": \"Тест · Эстония\",",
        )
        val parsed = SubscriptionPayload.classify(withPolicy)
        assertIs<SubscriptionPayload.Body.Ok>(parsed)
        val config = Json.parseToJsonElement(
            profileJson(parsed.nodes.single(), TunnelOptions()),
        ).jsonObject
        val policy = config["policy"]!!.jsonObject
        assertEquals(
            "300",
            policy["levels"]!!.jsonObject["0"]!!.jsonObject["connIdle"]!!.jsonPrimitive.content,
        )
        val system = policy["system"]!!.jsonObject
        assertTrue(system["statsInboundUplink"]!!.jsonPrimitive.content.toBoolean())
        assertTrue(system["statsOutboundUplink"]!!.jsonPrimitive.content.toBoolean())
        assertTrue(system["statsOutboundDownlink"]!!.jsonPrimitive.content.toBoolean())
    }

    @Test
    fun `fetchWithHappFallback prefers full config from Happ and falls back otherwise`() {
        kotlinx.coroutines.runBlocking {
            var fallbackCalled = false
            val full = SubscriptionPayload.fetchWithHappFallback(
                bodyOf = { it },
                preferred = { Result.success(body) },
                fallback = {
                    fallbackCalled = true
                    Result.success("vless://11111111-2222-3333-4444-555555555555@1.2.3.4:443?type=tcp#NL")
                },
            )
            assertTrue(full.isSuccess)
            assertEquals(false, fallbackCalled)

            val linksFallback = "vless://11111111-2222-3333-4444-555555555555@1.2.3.4:443?type=tcp#Fallback"
            val afterLinks = SubscriptionPayload.fetchWithHappFallback(
                bodyOf = { it },
                preferred = { Result.success("vless://11111111-2222-3333-4444-555555555555@1.2.3.4:443?type=tcp#Happ") },
                fallback = { Result.success(linksFallback) },
            )
            assertEquals(linksFallback, afterLinks.getOrNull())

            val afterError = SubscriptionPayload.fetchWithHappFallback(
                bodyOf = { it },
                preferred = { Result.failure(IllegalStateException("HTTP 403")) },
                fallback = { Result.success(linksFallback) },
            )
            assertEquals(linksFallback, afterError.getOrNull())

            var transportFallbackCalled = false
            val afterTransportError = SubscriptionPayload.fetchWithHappFallback(
                bodyOf = { it },
                preferred = { Result.failure(SubscriptionPayload.SubscriptionTransportException("timeout")) },
                fallback = {
                    transportFallbackCalled = true
                    Result.success(linksFallback)
                },
            )
            assertTrue(afterTransportError.isFailure)
            assertEquals(false, transportFallbackCalled)
        }
    }
}
