package dev.local.veil.core

import dev.local.veil.ui.tr

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

@Serializable
enum class TargetKind { PROXY, DIRECT, BLOCK, SERVER, GROUP }

@Serializable
data class RuleTarget(
    val kind: TargetKind = TargetKind.PROXY,
    val id: String? = null,
) {
    val title: String
        get() = when (kind) {
            TargetKind.PROXY -> "Proxy"
            TargetKind.DIRECT -> "Direct"
            TargetKind.BLOCK -> "Block"
            TargetKind.SERVER -> "Server"
            TargetKind.GROUP -> "Group"
        }

    fun tag(): String = when (kind) {
        TargetKind.PROXY -> ProfileTags.DEFAULT_SELECTOR
        TargetKind.DIRECT -> ProfileTags.DIRECT
        TargetKind.BLOCK -> ProfileTags.BLOCK
        TargetKind.SERVER -> ProfileTags.server(id.orEmpty())
        TargetKind.GROUP -> ProfileTags.group(id.orEmpty())
    }

    val needsProfile: Boolean
        get() = (kind == TargetKind.SERVER || kind == TargetKind.GROUP) && !id.isNullOrBlank()

    val isDirectOrBlock: Boolean
        get() = kind == TargetKind.DIRECT || kind == TargetKind.BLOCK

    companion object {
        val Proxy = RuleTarget(TargetKind.PROXY)
        val Direct = RuleTarget(TargetKind.DIRECT)
        val Block = RuleTarget(TargetKind.BLOCK)
        fun server(id: String) = RuleTarget(TargetKind.SERVER, id)
        fun group(id: String) = RuleTarget(TargetKind.GROUP, id)
    }
}

@Serializable
enum class RuleDirection { DESTINATION, SOURCE }

fun communityRoutingRules(
    id: String,
    name: String,
    target: RuleTarget,
    domains: List<String>,
    ips: List<String>,
): List<RoutingRule> = buildList {
    if (domains.isNotEmpty()) add(RoutingRule(id = "$id:domains", name = name, target = target, domains = domains))
    if (ips.isNotEmpty()) add(RoutingRule(id = "$id:ips", name = name, target = target, ips = ips))
}

@Serializable
data class RoutingRule(
    val id: String = newId(),
    val name: String = "",
    val target: RuleTarget = RuleTarget(),
    val enabled: Boolean = true,

    val domains: List<String> = emptyList(),
    val ips: List<String> = emptyList(),

    val port: String = "",
    val direction: RuleDirection = RuleDirection.DESTINATION,

    val processNames: List<String> = emptyList(),

    val network: String = "",

    val protocols: List<String> = emptyList(),

    val ruleSets: List<String> = emptyList(),

    val clashMode: String = "",
    val invert: Boolean = false,
) {

    val hasMatcher: Boolean
        get() = domains.isNotEmpty() || ips.isNotEmpty() || processNames.isNotEmpty() ||
            ruleSets.isNotEmpty() || protocols.isNotEmpty() || network.isNotBlank() ||
            clashMode.isNotBlank() || port.isNotBlank()

    val needsProcessMatching: Boolean
        get() = processNames.isNotEmpty()

    val namesItsOwnDestinations: Boolean
        get() = direction == RuleDirection.DESTINATION && (domains.isNotEmpty() || ips.isNotEmpty())

    val destinationCIDRs: List<String>
        get() = if (direction != RuleDirection.DESTINATION) {
            emptyList()
        } else {
            ips.filter { !it.startsWith("geoip:") && !it.startsWith("ext:") }
        }

    internal val hasUnsupportedVeilMatcher: Boolean
        get() = invert || ruleSets.isNotEmpty() || clashMode.isNotBlank() ||
            (direction == RuleDirection.SOURCE && ips.isNotEmpty())

    internal fun veilRule(tag: String, balancer: Boolean): JsonObject? {
        if (!enabled || !hasMatcher) return null
        require(!hasUnsupportedVeilMatcher) {
            tr(
                "veil-core: проверьте правило «$name» (адрес источника, инверсия, rule-set, Clash mode)",
                "veil-core: check rule “$name” (source IP, invert, rule-set, Clash mode)",
            )
        }
        val portRange = MatcherSyntax.corePorts(port)
        require(port.isBlank() || portRange != null) {
            tr("veil-core: недопустимый порт в правиле «$name»", "veil-core: invalid port in rule “$name”")
        }
        val normalizedDomains = domains.mapNotNull { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) null
            else if (':' in trimmed) trimmed
            else "domain:$trimmed"
        }
        val normalizedIps = ips.map { it.trim() }.filter { it.isNotEmpty() }
        val normalizedProcs = processNames.map { it.trim() }.filter { it.isNotEmpty() }
        val normalizedProtocols = protocols.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val normalizedNetwork = network.trim().lowercase()
        if (normalizedDomains.isEmpty() && normalizedIps.isEmpty() && normalizedProcs.isEmpty() &&
            normalizedProtocols.isEmpty() && portRange == null && normalizedNetwork.isEmpty()
        ) return null
        return buildJsonObject {
            put("type", "field")
            put(if (balancer) "balancerTag" else "outboundTag", tag)
            if (normalizedProcs.isNotEmpty()) putJsonArray("processName") { normalizedProcs.forEach { add(it) } }
            if (normalizedProtocols.isNotEmpty()) putJsonArray("protocol") { normalizedProtocols.forEach { add(it) } }
            if (normalizedDomains.isNotEmpty()) {
                putJsonArray("domain") { normalizedDomains.forEach { add(it) } }
            }
            if (normalizedIps.isNotEmpty()) {
                putJsonArray(if (direction == RuleDirection.SOURCE) "source" else "ip") {
                    normalizedIps.forEach { add(it) }
                }
            }
            if (portRange != null) {
                put(if (direction == RuleDirection.SOURCE) "sourcePort" else "port", portRange)
            }
            if (normalizedNetwork.isNotEmpty()) put("network", normalizedNetwork)
        }
    }

    companion object {
        fun needsProfile(rules: List<RoutingRule>): Boolean =
            rules.any { it.enabled && it.target.needsProfile }
    }
}

@Serializable
enum class RoutingPreset {
    GLOBAL,
    BYPASS_LAN,
    BYPASS_CHINA,
    BYPASS_RU,
    CUSTOM,
    ;

    val title: String
        get() = when (this) {
            GLOBAL -> "Global"
            BYPASS_LAN -> "Bypass LAN"
            BYPASS_CHINA -> "Bypass China"
            BYPASS_RU -> "Bypass Russia"
            CUSTOM -> "Custom"
        }

    val needsGeoAssets: Boolean
        get() = this == BYPASS_CHINA || this == BYPASS_RU

    val bypassesLAN: Boolean
        get() = this == BYPASS_LAN || this == BYPASS_CHINA || this == BYPASS_RU

    fun builtInRules(blockAds: Boolean): List<RoutingRule> = guardRules(blockAds) + presetRules()

    fun guardRules(blockAds: Boolean): List<RoutingRule> = buildList {
        if (blockAds) {
            add(
                RoutingRule(
                    id = "preset:block-ads",
                    name = "Block ads",
                    target = RuleTarget.Block,
                    domains = listOf("geosite:category-ads-all"),
                ),
            )
        }
        when (this@RoutingPreset) {
            GLOBAL, CUSTOM -> Unit
            BYPASS_LAN -> add(
                RoutingRule(id = "preset:lan", name = "LAN direct", target = RuleTarget.Direct, ips = PRIVATE_CIDRS),
            )
            BYPASS_CHINA, BYPASS_RU -> add(
                RoutingRule(
                    id = "preset:lan",
                    name = "LAN direct",
                    target = RuleTarget.Direct,
                    ips = PRIVATE_CIDRS + "geoip:private",
                ),
            )
        }
    }

    fun presetRules(): List<RoutingRule> = when (this) {
        GLOBAL, BYPASS_LAN, CUSTOM -> emptyList()
        BYPASS_CHINA -> listOf(
            RoutingRule(
                id = "preset:cn-sites",
                name = "China sites direct",
                target = RuleTarget.Direct,
                domains = listOf("geosite:cn"),
            ),
            RoutingRule(id = "preset:cn-ips", name = "China IPs direct", target = RuleTarget.Direct, ips = listOf("geoip:cn")),
        )
        BYPASS_RU -> listOf(
            RoutingRule(
                id = "preset:ru-sites",
                name = "RU gov & category direct",
                target = RuleTarget.Direct,
                domains = listOf(
                    "geosite:category-gov-ru",
                    "geosite:category-ru",
                    "domain:ru",
                    "domain:su",
                    "domain:xn--p1ai",
                ),
            ),
            RoutingRule(id = "preset:ru-ips", name = "RU IPs direct", target = RuleTarget.Direct, ips = listOf("geoip:ru")),
        )
    }

    companion object {
        val selectable: List<RoutingPreset> = entries.toList()

        val PRIVATE_CIDRS = listOf(
            "127.0.0.0/8", "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16",
            "169.254.0.0/16", "::1/128", "fc00::/7", "fe80::/10",
        )
    }
}

@Serializable
enum class GeoAssetSource {
    LOYALSOILDIER,
    RUNETFREEDOM,
    V2FLY,
    CUSTOM,
    ;

    val title: String
        get() = when (this) {
            LOYALSOILDIER -> "Loyalsoldier (global + CN)"
            RUNETFREEDOM -> "runetfreedom (RU)"
            V2FLY -> "v2fly (official)"
            CUSTOM -> "Custom URLs"
        }

    fun geoipUrl(custom: String = ""): String = when (this) {
        LOYALSOILDIER -> "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/geoip.dat"
        RUNETFREEDOM -> "https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geoip.dat"
        V2FLY -> "https://github.com/v2fly/geoip/releases/latest/download/geoip.dat"
        CUSTOM -> custom.trim()
    }

    fun geositeUrl(custom: String = ""): String = when (this) {
        LOYALSOILDIER -> "https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download/geosite.dat"
        RUNETFREEDOM -> "https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geosite.dat"
        V2FLY -> "https://github.com/v2fly/domain-list-community/releases/latest/download/dlc.dat"
        CUSTOM -> custom.trim()
    }
}

@Serializable
enum class GroupKind {
    SELECTOR,
    URLTEST,
    ;

    val title: String
        get() = if (this == SELECTOR) "Ручной выбор" else "Самый быстрый"
    val subtitle: String
        get() = if (this == SELECTOR) "Всегда выбранный участник" else "Замер и выбор быстрейшего"
}

@Serializable
data class GroupQuery(
    val sourceIds: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val protocols: List<ProxyProtocol> = emptyList(),
    val nameContains: String = "",
    val excludeHidden: Boolean = true,
)

@Serializable
data class ServerGroup(
    val id: String = newId(),
    val name: String = "",
    val kind: GroupKind = GroupKind.SELECTOR,
    val memberIds: List<String> = emptyList(),
    val selectedId: String? = null,
    val query: GroupQuery? = null,
    val testUrl: String = "https://www.gstatic.com/generate_204",
    val interval: String = "3m",
    val tolerance: Int = 50,
    val source: String? = null,
    val sourceName: String? = null,
) {
    val isAutomatic: Boolean get() = query != null

    fun members(
        servers: List<ProxyConfig>,
        annotations: Map<String, NodeAnnotation> = emptyMap(),
    ): List<ProxyConfig> {
        val byId = servers.associateBy { it.id }
        if (query == null) return memberIds.mapNotNull { byId[it] }.filterNot { it.isPlaceholder }
        return servers.filter { server -> !server.isPlaceholder && matches(server, annotations[server.id]) }
    }

    private fun matches(server: ProxyConfig, annotation: NodeAnnotation?): Boolean {
        val q = query ?: return true
        val ann = annotation ?: NodeAnnotation()
        if (q.excludeHidden && ann.hidden) return false
        if (q.sourceIds.isNotEmpty() && server.source !in q.sourceIds) return false
        if (q.protocols.isNotEmpty() && server.proto !in q.protocols) return false
        if (q.tags.isNotEmpty()) {
            val wanted = q.tags.map { it.lowercase() }.toSet()
            val held = ann.tags.map { it.lowercase() }.toSet()
            if (held.none { it in wanted }) return false
        }
        val displayName = ann.nameOverride.ifBlank { server.name }
        if (q.countries.isNotEmpty()) {
            val code = NodeFacets.country(displayName, server.proto) ?: return false
            if (q.countries.none { it.equals(code, ignoreCase = true) }) return false
        }
        val fragment = q.nameContains.trim()
        if (fragment.isNotEmpty() && !displayName.contains(fragment, ignoreCase = true)) {
            return false
        }
        return true
    }

    fun representative(
        servers: List<ProxyConfig>,
        annotations: Map<String, NodeAnnotation> = emptyMap(),
    ): ProxyConfig? {
        val members = members(servers, annotations)
        val chosen = members.firstOrNull { it.id == selectedId } ?: members.firstOrNull() ?: return null
        return chosen.copy(id = id, name = name, balanced = members.size)
    }
}

@Serializable
data class NodeAnnotation(
    val nameOverride: String = "",
    val note: String = "",
    val tags: List<String> = emptyList(),
    val pinned: Boolean = false,
    val hidden: Boolean = false,
)
