package dev.local.veil.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoreFeaturesTest {

    @Test
    fun parsesAndEncodesSocksHttpAndTelegramLinks() {
        val socks = LinkParser.parse("socks5://alice:secret@socks.example:1080#MySocks")
        assertEquals(ProxyProtocol.SOCKS, socks.proto)
        assertEquals("5", socks.socksVersion)
        assertEquals("alice", socks.username)
        assertEquals("secret", socks.password)
        assertEquals(1080, socks.port)
        val encodedSocks = assertNotNull(ShareLink.encode(socks))
        val reparsedSocks = LinkParser.parse(encodedSocks)
        assertEquals(socks.copy(id = reparsedSocks.id), reparsedSocks)

        val tg = LinkParser.parse("tg://socks?server=tg.example&port=1081&user=u&pass=p&remarks=TG")
        assertEquals(ProxyProtocol.SOCKS, tg.proto)
        assertEquals("tg.example", tg.address)
        assertEquals(1081, tg.port)
        assertEquals("u", tg.username)
        assertEquals("p", tg.password)
        assertEquals("TG", tg.name)

        val http = LinkParser.parse("https-proxy://u:p@proxy.example#Corp")
        assertEquals(ProxyProtocol.HTTP, http.proto)
        assertEquals(443, http.port)
        assertEquals(StreamSecurity.TLS, http.security)
        assertEquals("u", http.username)
        assertEquals("p", http.password)
        val encodedHttp = assertNotNull(ShareLink.encode(http))
        assertTrue(encodedHttp.startsWith("https://"))
        assertNull(NodeRepresentation.missingCredential(socks))
        assertNull(NodeRepresentation.missingCredential(http))
    }

    @Test
    fun parsesAdvancedTransportAndSecurityFields() {
        val vless = LinkParser.parse(
            "vless://9205c503-358f-4d8d-a081-20c98eddf64a@edge.example:443" +
                "?type=httpupgrade&path=%2Fws&host=cdn.example&ed=2048&headerType=http" +
                "&security=reality&sni=www.example.com&fp=chrome&pbk=PUBKEY&pqv=MLDSA65&sid=ab12" +
                "&pcs=deadbeef&vcn=alt.example&fm=%7B%22tcp%22%3A%5B%5D%7D#Adv",
        )
        assertEquals(TransportNetwork.HTTPUPGRADE, vless.network)
        assertEquals(2048, vless.wsEarlyData)
        assertEquals("http", vless.headerType)
        assertEquals("MLDSA65", vless.mldsa65Verify)
        assertEquals("deadbeef", vless.pinnedCertSha256)
        assertEquals("alt.example", vless.verifyPeerCertByName)
        assertEquals("""{"tcp":[]}""", vless.finalmask)
        val roundTrip = LinkParser.parse(assertNotNull(ShareLink.encode(vless)))
        assertEquals(vless.network, roundTrip.network)
        assertEquals(vless.wsEarlyData, roundTrip.wsEarlyData)
        assertEquals(vless.mldsa65Verify, roundTrip.mldsa65Verify)
        assertEquals(vless.pinnedCertSha256, roundTrip.pinnedCertSha256)
        assertEquals(vless.verifyPeerCertByName, roundTrip.verifyPeerCertByName)
        assertEquals(vless.finalmask, roundTrip.finalmask)

        val hy2 = LinkParser.parse("hy2://pw@h.example:20000-30000?sni=h.example&mportHopInt=30s&pinSHA256=abc123#HyHop")
        assertEquals(ProxyProtocol.HYSTERIA2, hy2.proto)
        assertEquals(20000, hy2.port)
        assertEquals("20000-30000", hy2.portHopping)
        assertEquals("30s", hy2.hopInterval)
        assertEquals("abc123", hy2.pinnedCertSha256)
        val hy2RoundTrip = LinkParser.parse(assertNotNull(ShareLink.encode(hy2)))
        assertEquals("20000-30000", hy2RoundTrip.portHopping)
        assertEquals("30s", hy2RoundTrip.hopInterval)
        assertEquals("abc123", hy2RoundTrip.pinnedCertSha256)

        val ss = LinkParser.parse("ss://YWVzLTI1Ni1nY206cHc@ss.example:8388?plugin=v2ray-plugin%3Bmode%3Dwebsocket%3Btls#SSPlug")
        assertEquals(ProxyProtocol.SHADOWSOCKS, ss.proto)
        assertEquals("v2ray-plugin;mode=websocket;tls", ss.plugin)
        val ssRoundTrip = LinkParser.parse(assertNotNull(ShareLink.encode(ss)))
        assertEquals(ss.plugin, ssRoundTrip.plugin)
    }

    @Test
    fun addInputKeepsSubscriptionUrlsSeparateFromProxyLinks() {
        assertIs<AddInput.Kind.Subscription>(AddInput.classify("https://sub.example.com/profile"))
        assertIs<AddInput.Kind.Servers>(AddInput.classify("socks5://user:pass@proxy.example:1080#S5"))
        assertIs<AddInput.Kind.Servers>(AddInput.classify("tg://socks?server=1.2.3.4&port=1080"))
        assertIs<AddInput.Kind.Servers>(AddInput.classify("http-proxy://proxy.example:8080#H"))
    }

    @Test
    fun buildsCoreTuneAndBootstrapHosts() {
        val entry = ProxyConfig(id = "entry", name = "Entry", proto = ProxyProtocol.TROJAN, address = "entry.example", port = 443, password = "pw")
        val exit = ProxyConfig(id = "exit", name = "Exit", proto = ProxyProtocol.VLESS, address = "exit.example", port = 443, uuid = "11111111-1111-1111-1111-111111111111")
        val ipServer = ProxyConfig(id = "ip", name = "IP", proto = ProxyProtocol.TROJAN, address = "1.2.3.4", port = 443, password = "pw")
        val options = TunnelOptions(
            ipv6 = false,
            fragment = true,
            keepalive = true,
            serverDns = "cloudflare",
            chainServer = entry,
            servers = listOf(entry, exit, ipServer),
        )

        val tune = buildCoreTuneJson(options, excludeServerId = exit.id, includeFragment = true)
        assertEquals("cloudflare", tune["serverDns"]?.jsonPrimitive?.content)
        assertEquals("true", tune["ipv4Only"]?.jsonPrimitive?.content)
        assertEquals("true", tune["keepalive"]?.jsonPrimitive?.content)
        assertEquals("entry", tune["chain"]?.jsonObject?.get("profile")?.jsonPrimitive?.content)
        assertNotNull(tune["fragment"]?.jsonObject)

        val selfExcluded = buildCoreTuneJson(options, excludeServerId = entry.id)
        assertNull(selfExcluded["chain"])

        val hosts = collectBootstrapHostnames(exit, options)
        assertEquals(listOf("exit.example", "entry.example"), hosts)
        assertEquals(listOf("entry.example"), collectBootstrapHostnames(ipServer, options))
    }

    @Test
    fun parsesCoreRulesAndSpeedtestReport() {
        val rules = parseCoreRulesText(
            """
            GEOSITE,ru,DIRECT
            DOMAIN-SUFFIX,example.com,PROXY
            DOMAIN,exact.test,REJECT
            IP-CIDR,10.0.0.0/8,DIRECT
            PROCESS-NAME,org.telegram.messenger,PROXY
            DST-PORT,443,PROXY
            MATCH,PROXY
            """.trimIndent(),
            prefixName = "Happ",
        )
        assertTrue(rules.any { it.target == RuleTarget.Direct && "geosite:ru" in it.domains && "10.0.0.0/8" in it.ips })
        assertTrue(rules.any { it.target == RuleTarget.Proxy && "domain:example.com" in it.domains })
        assertTrue(rules.any { it.target == RuleTarget.Block && "full:exact.test" in it.domains })
        assertTrue(rules.any { it.target == RuleTarget.Proxy && "org.telegram.messenger" in it.processNames })
        assertTrue(rules.any { it.target == RuleTarget.Proxy && it.port == "443" })

        val reportJson = Json.parseToJsonElement(
            """{"server":{"id":"1","name":"Frankfurt","country":"DE","sponsor":"ISP","host":"st.example:8080","distance":12.5},"via":"proxy","ping":14.2,"jitter":1.3,"download":12500000.0,"upload":6250000.0}""",
        ).jsonObject
        val report = parseSpeedtestReport(reportJson)
        assertEquals("Frankfurt", report.server.name)
        assertEquals(14.2, report.pingMs)
        assertEquals(12_500_000.0, report.downloadBps)
        assertEquals(ServiceAccess.OPEN, ServiceAccess.fromWire("ok"))
        assertEquals(ServiceAccess.BLOCKED, ServiceAccess.fromWire("blocked"))
        assertEquals(ServiceAccess.UNKNOWN, ServiceAccess.fromWire("other"))
    }

    @Test
    fun settingsBackwardsCompatibilityAndServerDns() {
        val json = Json { ignoreUnknownKeys = true }
        val legacy = json.decodeFromString(AppSettings.serializer(), """{"mtu":1400,"ipv6":false}""")
        assertEquals(1400, legacy.mtu)
        assertFalse(legacy.fakeDns)
        assertEquals(TcpStack.USER, legacy.tcpStack)
        assertEquals("auto", legacy.effectiveServerDns)
        assertFalse(legacy.proxyOnly)
        assertEquals(10808, legacy.proxyPort)

        val custom = legacy.copy(serverDns = ServerDnsMode.CUSTOM, customServerDns = "https://1.1.1.1/dns-query")
        assertEquals("custom:https://1.1.1.1/dns-query", custom.effectiveServerDns)
        val blankCustom = legacy.copy(serverDns = ServerDnsMode.CUSTOM, customServerDns = "   ")
        assertEquals("auto", blankCustom.effectiveServerDns)
    }
}
