package dev.local.veil.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoutingParityTest {

    private val node = ProxyConfig(
        id = "active",
        name = "node",
        proto = ProxyProtocol.VLESS,
        address = "198.51.100.7",
        port = 443,
        uuid = "11111111-1111-1111-1111-111111111111",
    )

    private fun settings(preset: RoutingPreset, blockAds: Boolean = false) = AppSettings(
        routingPreset = preset,
        blockAds = blockAds,
        customRules = listOf(
            RoutingRule(name = "Work app", target = RuleTarget.Direct, processNames = listOf("com.slack")),
        ),
    )

    private fun List<RoutingRule>.indexOfName(name: String) = indexOfFirst { it.name == name }

    @Test
    fun defaultDnsNeverFallsBackToBootstrapOrSystem() {
        val bootstrap = DnsServerEntry(tag = "dns-bootstrap", server = "1.1.1.1", detour = "direct")
        val legacy = DnsSettings(servers = listOf(bootstrap) + DnsSettings.defaultServers())
        val raw = node.copy(rawConfigJson = """{"outbounds":[{"protocol":"vless","tag":"proxy"}],"dns":{"servers":["localhost"]}}""")
        for (server in listOf(node, raw)) {
            for (dns in listOf(DnsSettings(), legacy, DnsSettings(servers = listOf(bootstrap)), DnsSettings(servers = emptyList()))) {
                val options = AppSettings(dnsSettings = dns).toTunnelOptions()
                val resolvers = testProfile.build(server, options).getValue("dns").jsonObject.getValue("servers").jsonArray
                val fallback = resolvers.map { it.jsonObject }.filter { it["skipFallback"]?.jsonPrimitive?.content != "true" }
                assertEquals(listOf("https://1.1.1.1/dns-query"), fallback.map { it.getValue("address").jsonPrimitive.content })
                assertFalse(resolvers.any { it.jsonObject["address"]?.jsonPrimitive?.content == "1.1.1.1" })
            }
        }
    }

    @Test
    fun systemDnsRequiresAnExplicitDomainRuleOrPrimarySelection() {
        val dns = DnsSettings()
        fun servers(settings: DnsSettings) = testProfile.build(node, TunnelOptions(dnsSettings = settings))
            .getValue("dns").jsonObject.getValue("servers").jsonArray.map { it.jsonObject }
        val local = servers(dns).single { it["address"]?.jsonPrimitive?.content == "localhost" }
        assertEquals("true", local["skipFallback"]?.jsonPrimitive?.content)
        assertEquals(dns.rules.single().domains, local.getValue("domains").jsonArray.map { it.jsonPrimitive.content })
        val rule = dns.rules.single()
        val invalid = listOf(rule.copy(enabled = false), rule.copy(invert = true), rule.copy(processNames = listOf("app")))
        assertEquals(1, servers(dns.copy(rules = invalid)).size)
        val primary = servers(dns.copy(finalTag = "dns-local")).first()
        assertEquals("localhost", primary["address"]?.jsonPrimitive?.content)
        assertFalse(primary["skipFallback"]?.jsonPrimitive?.content == "true")
    }

    @Test
    fun userRulesApplyUnderEveryPreset() {
        for (preset in RoutingPreset.entries) {
            val rules = settings(preset).effectiveRoutingRules()
            assertTrue(rules.any { it.name == "Work app" }, "$preset dropped the user's rule")
        }
    }

    @Test
    fun lanBypassStaysAheadOfUserRules() {
        val rules = settings(RoutingPreset.BYPASS_LAN).effectiveRoutingRules()
        assertTrue(rules.indexOfName("LAN direct") in 0 until rules.indexOfName("Work app"))
    }

    @Test
    fun userRulesOutrankThePresetsCountryRules() {
        val rules = settings(RoutingPreset.BYPASS_CHINA).effectiveRoutingRules()
        assertTrue(rules.indexOfName("Work app") < rules.indexOfName("China sites direct"))
    }

    @Test
    fun adBlockingComesFirst() {
        val rules = settings(RoutingPreset.BYPASS_RU, blockAds = true).effectiveRoutingRules()
        assertEquals(RuleTarget.Block, rules.first().target)
        assertEquals(listOf("geosite:category-ads-all"), rules.first().domains)
    }

    @Test
    fun anAddressedRuleOutranksTheLanBypass() {
        val s = AppSettings(
            routingPreset = RoutingPreset.BYPASS_LAN,
            customRules = listOf(
                RoutingRule(name = "Office host", target = RuleTarget.server("peer"), ips = listOf("172.16.4.10/32")),
            ),
        )
        val rules = s.effectiveRoutingRules()
        assertTrue(rules.indexOfName("Office host") < rules.indexOfName("LAN direct"))
    }

    @Test
    fun anApplicationRuleStaysBehindTheLanBypass() {
        val s = AppSettings(
            routingPreset = RoutingPreset.BYPASS_LAN,
            customRules = listOf(
                RoutingRule(name = "Addressed", target = RuleTarget.Direct, domains = listOf("example.com")),
                RoutingRule(name = "Work app", target = RuleTarget.Direct, processNames = listOf("com.slack")),
            ),
        )
        val rules = s.effectiveRoutingRules()
        assertTrue(rules.indexOfName("Addressed") < rules.indexOfName("LAN direct"))
        assertTrue(rules.indexOfName("LAN direct") < rules.indexOfName("Work app"))
    }

    @Test
    fun aSourceRuleDoesNotJumpTheBypass() {
        val s = AppSettings(
            routingPreset = RoutingPreset.BYPASS_LAN,
            customRules = listOf(
                RoutingRule(
                    name = "From the NAS",
                    target = RuleTarget.Direct,
                    ips = listOf("192.168.1.9/32"),
                    direction = RuleDirection.SOURCE,
                ),
            ),
        )
        val rules = s.effectiveRoutingRules()
        assertTrue(rules.indexOfName("LAN direct") < rules.indexOfName("From the NAS"))
    }

    @Test
    fun communityListsSitBetweenUserAndPresetRules() {
        val community = RoutingRule(name = "YouTube", target = RuleTarget.Proxy, domains = listOf("youtube.com"))
        val rules = settings(RoutingPreset.BYPASS_RU).effectiveRoutingRules(listOf(community))
        assertTrue(rules.indexOfName("Work app") < rules.indexOfName("YouTube"))
        assertTrue(rules.indexOfName("YouTube") < rules.indexOfName("RU gov & category direct"))
    }

    @Test
    fun builtInRulesAreStillGuardsThenPreset() {
        for (preset in RoutingPreset.entries) {
            val combined = preset.guardRules(blockAds = true) + preset.presetRules()
            assertEquals(combined.map { it.name }, preset.builtInRules(blockAds = true).map { it.name })
        }
    }

    @Test
    fun everyRoutingEditChangesTheFingerprint() {
        val base = AppSettings()
        val edits = listOf(
            "a rule" to base.copy(customRules = listOf(RoutingRule(name = "Office", ips = listOf("172.16.4.10/32")))),
            "the preset" to base.copy(routingPreset = RoutingPreset.BYPASS_RU),
            "ad blocking" to base.copy(blockAds = !base.blockAds),
            "a group" to base.copy(groups = listOf(ServerGroup(name = "EU", memberIds = listOf("x")))),
            "a community list" to base.copy(communityLists = listOf("youtube")),
            "the resolver" to base.copy(dnsSettings = base.dnsSettings.copy(enabled = !base.dnsSettings.enabled)),
        )
        for ((what, edited) in edits) {
            assertNotEquals(base.routingFingerprint, edited.routingFingerprint, "editing $what left the fingerprint alone")
        }
        assertEquals(base.routingFingerprint, base.copy(appearance = Appearance.DARK).routingFingerprint)
    }

    @Test
    fun legacyBypassRuMigratesToBypassRussiaPreset() {
        val migrated = AppSettings(bypassRu = true).migrated()
        assertEquals(RoutingPreset.BYPASS_RU, migrated.routingPreset)
        assertFalse(migrated.bypassRu)
    }

    @Test
    fun allMacOsPresetsAreSelectableAndPreservedAcrossMigration() {
        assertEquals(
            listOf(
                RoutingPreset.GLOBAL,
                RoutingPreset.BYPASS_LAN,
                RoutingPreset.BYPASS_CHINA,
                RoutingPreset.BYPASS_RU,
                RoutingPreset.CUSTOM,
            ),
            RoutingPreset.selectable,
        )
        for (preset in RoutingPreset.entries) {
            val migrated = AppSettings(settingsVersion = 3, routingPreset = preset).migrated()
            assertEquals(preset, migrated.routingPreset)
        }
    }

    @Test
    fun geoAssetsAreNeededOnlyForGeoFeatures() {
        assertFalse(AppSettings().needsGeoAssets)
        assertTrue(AppSettings(blockAds = true).needsGeoAssets)
        assertTrue(AppSettings(routingPreset = RoutingPreset.BYPASS_RU).needsGeoAssets)
        assertTrue(AppSettings(routingPreset = RoutingPreset.BYPASS_CHINA).needsGeoAssets)
        assertTrue(
            AppSettings(customRules = listOf(RoutingRule(name = "cn", domains = listOf("geosite:cn")))).needsGeoAssets,
        )
        assertFalse(
            AppSettings(customRules = listOf(RoutingRule(name = "ex", domains = listOf("domain:example.com")))).needsGeoAssets,
        )
    }

    @Test
    fun communityCatalogMatchesMacOsWithRussiaInsideFirst() {
        val ids = CommunityCatalog.all.map { it.id }
        assertEquals("ru-inside", ids.first())
        assertEquals(13, ids.size)
        assertTrue(listOf("ru-inside", "ru-outside", "ua-inside", "youtube", "telegram", "discord", "meta", "twitter", "tiktok", "google-ai", "cloudflare", "geoblock", "block").all { it in ids })
    }

    @Test
    fun defaultCommunityTargetMatchesMacOsProxyAndPreservesStoredTarget() {
        assertEquals(RuleTarget.Proxy, AppSettings().communityListTarget)
        val direct = AppSettings(communityListTarget = RuleTarget.Direct).migrated()
        assertEquals(RuleTarget.Direct, direct.communityListTarget)
        assertEquals(3, direct.settingsVersion)
    }

    @Test
    fun quickRulePresetsToggleCleanly() {
        var rules = emptyList<RoutingRule>()
        for (preset in QuickRulePreset.all) {
            assertFalse(preset.isActive(rules), "${preset.id} should start inactive")
            rules = preset.toggle(rules)
            assertTrue(preset.isActive(rules), "${preset.id} should activate")
        }
        for (preset in QuickRulePreset.all) {
            rules = preset.toggle(rules)
            assertFalse(preset.isActive(rules), "${preset.id} should deactivate")
        }
        assertTrue(rules.isEmpty())
    }

    @Test
    fun automaticGroupQueryFiltersByCountryTagProtocolSourceNameAndHidden() {
        val nl = node.copy(id = "nl", name = "🇳🇱 Amsterdam VLESS", proto = ProxyProtocol.VLESS, source = "sub-a")
        val de = node.copy(id = "de", name = "🇩🇪 Frankfurt Trojan", proto = ProxyProtocol.TROJAN, source = "sub-a")
        val hidden = node.copy(id = "hid", name = "🇳🇱 Hidden", proto = ProxyProtocol.VLESS, source = "sub-a")
        val otherSub = node.copy(id = "us", name = "🇺🇸 New York", proto = ProxyProtocol.VLESS, source = "sub-b")
        val servers = listOf(nl, de, hidden, otherSub)
        val annotations = mapOf(
            "nl" to NodeAnnotation(tags = listOf("fast", "streaming")),
            "hid" to NodeAnnotation(hidden = true, tags = listOf("fast")),
        )

        val group = ServerGroup(
            name = "NL Fast",
            kind = GroupKind.URLTEST,
            query = GroupQuery(
                sourceIds = listOf("sub-a"),
                countries = listOf("NL"),
                tags = listOf("FAST"),
                protocols = listOf(ProxyProtocol.VLESS),
                nameContains = "amsterdam",
                excludeHidden = true,
            ),
        )
        assertEquals(listOf("nl"), group.members(servers, annotations).map { it.id })

        val includeHidden = group.copy(query = GroupQuery(countries = listOf("NL"), excludeHidden = false))
        assertEquals(listOf("nl", "hid"), includeHidden.members(servers, annotations).map { it.id })
    }

    @Test
    fun dnsFakeIpAndIpv4OnlyPropagateToTunnelOptionsAndProfile() {
        val settings = AppSettings(
            ipv6 = true,
            fakeDns = false,
            dnsSettings = DnsSettings(enabled = true, strategy = "ipv4_only", fakeIpEnabled = true),
        )
        val options = settings.toTunnelOptions()
        assertTrue(options.fakeDns)
        assertFalse(options.ipv6)
        val profile = testProfile.build(node, options)
        assertEquals("UseIPv4", profile.getValue("dns").jsonObject.getValue("queryStrategy").jsonPrimitive.content)
    }

    @Test
    fun oldStoredSettingsStillDecode() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val stored = """{"routingPreset":"BYPASS_RU","bypassRu":true,
            "customRules":[{"id":"r1","target":{"kind":"SERVER","id":"n1"},"domains":["a.com"]}],
            "communityListTarget":{"kind":"DIRECT"}}"""
        val decoded = json.decodeFromString(AppSettings.serializer(), stored)
        assertEquals(RuleTarget.server("n1"), decoded.customRules.single().target)
        assertEquals(RoutingPreset.BYPASS_RU, decoded.routingPreset)
    }

    @Test
    fun portRangesAcceptBothSeparatorsAndOpenEnds() {
        val (ports, ranges) = MatcherSyntax.ports("1000-2000, 3000:4000, :1024, 50000:")
        assertEquals(emptyList(), ports)
        assertEquals(listOf("1000:2000", "3000:4000", ":1024", "50000:"), ranges)
    }

    @Test
    fun invalidPortEntriesAreDropped() {
        val (ports, ranges) = MatcherSyntax.ports("0, 443, 70000, http, 2000-1000, 10-99999, -, :, 5-x, 8080")
        assertEquals(listOf(443, 8080), ports)
        assertEquals(emptyList(), ranges)
    }

    @Test
    fun profilePortsUseDashes() {
        assertEquals("443,1000-2000,1-1024", MatcherSyntax.corePorts("443, 1000:2000, :1024"))
    }

    private fun JsonObject.strings(key: String) = this[key]?.jsonArray?.map { it.jsonPrimitive.content }

    @Test
    fun routesApplicationToSelectedMember() {
        val a = node.copy(id = "a")
        val b = node.copy(id = "b")
        val group = ServerGroup(id = "eu", memberIds = listOf("a", "b"), selectedId = "b")
        val rule = RoutingRule(target = RuleTarget.group("eu"), processNames = listOf("com.app"))
        val options = AppSettings(customRules = listOf(rule), groups = listOf(group))
            .toTunnelOptions(servers = listOf(node, a, b))
        val rendered = profileRules(options).first { it.strings("processName") == listOf("com.app") }
        assertEquals("srv-b", rendered["outboundTag"]?.jsonPrimitive?.content)
    }

    @Test
    fun missingTargetFallsBackToProxy() {
        val rule = RoutingRule(target = RuleTarget.group("gone"), domains = listOf("example.org"))
        val rendered = profileRules(TunnelOptions(rules = listOf(rule))).first { "domain" in it }
        assertEquals("proxy", rendered["outboundTag"]?.jsonPrimitive?.content)
    }

    private fun profileRules(options: TunnelOptions): List<JsonObject> {
        val config = testProfile.build(node, options)
        return (config["routing"]!!.jsonObject["rules"] as JsonArray).map { it.jsonObject }
    }

    @Test
    fun profileWithoutGeoKeepsNationalZonesOfBypassRussia() {
        val options = AppSettings(routingPreset = RoutingPreset.BYPASS_RU).toTunnelOptions(geoAvailable = false)
        val rules = profileRules(options)
        val text = rules.toString()
        assertFalse("geosite:" in text || "geoip:ru" in text, "geo-матчеры без базы требуют базы")
        val ru = rules.first { it.strings("domain")?.contains("domain:ru") == true }
        assertEquals("direct", ru["outboundTag"]?.jsonPrimitive?.content)
    }

    @Test
    fun profileWithGeoKeepsCategories() {
        val options = AppSettings(routingPreset = RoutingPreset.BYPASS_RU).toTunnelOptions(geoAvailable = true)
        assertTrue("geosite:category-ru" in profileRules(options).toString())
    }

    @Test
    fun profileRoutesANamedServerThroughItsOwnOutbound() {
        val other = node.copy(id = "nl", name = "NL", port = 8443)
        val rule = RoutingRule(target = RuleTarget.server("nl"), domains = listOf("domain:example.org"))
        val options = AppSettings(customRules = listOf(rule)).toTunnelOptions(servers = listOf(node, other))
        val config = testProfile.build(node, options)
        val tags = (config["outbounds"] as JsonArray).map { it.jsonObject["tag"]!!.jsonPrimitive.content }
        assertTrue("srv-nl" in tags)
        val rendered = (config["routing"]!!.jsonObject["rules"] as JsonArray).map { it.jsonObject }
            .first { it.strings("domain") == listOf("domain:example.org") }
        assertEquals("srv-nl", rendered["outboundTag"]?.jsonPrimitive?.content)
    }

    @Test
    fun profileFastestGroupBecomesABalancer() {
        val a = node.copy(id = "a", name = "A")
        val b = node.copy(id = "b", name = "B", port = 8443)
        val group = ServerGroup(id = "fast", kind = GroupKind.URLTEST, memberIds = listOf("a", "b"))
        val rule = RoutingRule(target = RuleTarget.group("fast"), domains = listOf("domain:example.org"))
        val options = AppSettings(customRules = listOf(rule), groups = listOf(group))
            .toTunnelOptions(servers = listOf(node, a, b))
        val config = testProfile.build(node, options)
        val routing = config["routing"]!!.jsonObject
        val balancer = (routing["balancers"] as JsonArray).map { it.jsonObject }
            .first { it["tag"]?.jsonPrimitive?.content == "grp-fast" }
        assertEquals(listOf("srv-a", "srv-b"), balancer.strings("selector"))
        assertEquals("srv-a", balancer["fallbackTag"]?.jsonPrimitive?.content)
        val rendered = (routing["rules"] as JsonArray).map { it.jsonObject }
            .first { it.strings("domain") == listOf("domain:example.org") }
        assertEquals("grp-fast", rendered["balancerTag"]?.jsonPrimitive?.content)
        assertNotNull(config["observatory"])
    }

    @Test
    fun probeIsIndependentOfSelectedGroupAndRouting() {
        val options = TunnelOptions(
            rules = listOf(RoutingRule(domains = listOf("example.org"))),
            balancerMembers = listOf(node, node.copy(id = "second")),
        ).forProbe()
        assertTrue(options.rules.isEmpty())
        assertTrue(options.balancerMembers.isEmpty())
    }

    @Test
    fun userAgentFollowsTheVersionUnlessChanged() {
        val versioned = dev.local.veil.AppVersion.USER_AGENT
        assertEquals("Veil/${dev.local.veil.AppVersion.NAME}", versioned)
        assertEquals(versioned, AppSettings().effectiveUserAgent)

        val legacy = AppSettings(userAgent = "Veil/0.1").migrated()
        assertEquals("", legacy.userAgent)
        assertEquals(versioned, legacy.effectiveUserAgent)
        assertEquals("Happ/2.0", AppSettings(userAgent = "Happ/2.0").migrated().effectiveUserAgent)
    }

    @Test
    fun lanStaysOutsideTheTunnelInGlobalMode() {
        val rules = AppSettings(routingPreset = RoutingPreset.GLOBAL).toTunnelOptions().rules
        val exclude = rules.first()
        assertEquals(RuleTarget.Direct, exclude.target)
        assertTrue("192.168.0.0/16" in exclude.ips)
    }
}
