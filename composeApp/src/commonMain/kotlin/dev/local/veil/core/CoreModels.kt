package dev.local.veil.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
enum class TcpStack(val wire: String) {
    @SerialName("user") USER("user"),
    @SerialName("system") SYSTEM("system"),
}

@Serializable
enum class ServerDnsMode(val wire: String) {
    @SerialName("auto") AUTO("auto"),
    @SerialName("system") SYSTEM("system"),
    @SerialName("cloudflare") CLOUDFLARE("cloudflare"),
    @SerialName("google") GOOGLE("google"),
    @SerialName("custom") CUSTOM("custom"),
}

enum class SpeedtestPhase(val code: Int) {
    SERVERS(0),
    PING(1),
    DOWNLOAD(2),
    UPLOAD(3),
    ;

    companion object {
        fun fromCode(code: Int): SpeedtestPhase = entries.firstOrNull { it.code == code } ?: SERVERS
    }
}

data class SpeedtestServer(
    val id: String = "",
    val name: String = "",
    val country: String = "",
    val sponsor: String = "",
    val host: String = "",
    val distance: Double = 0.0,
)

data class SpeedtestProgress(
    val phase: SpeedtestPhase,
    val value: Double,
    val fraction: Double,
    val server: SpeedtestServer? = null,
    val via: String = "",
)

data class SpeedtestReport(
    val server: SpeedtestServer,
    val via: String,
    val pingMs: Double,
    val jitterMs: Double,
    val downloadBps: Double,
    val uploadBps: Double,
)

enum class ServiceAccess(val wire: String) {
    OPEN("ok"),
    BLOCKED("blocked"),
    UNKNOWN("unknown"),
    ;

    companion object {
        fun fromWire(value: String?): ServiceAccess = entries.firstOrNull { it.wire == value?.lowercase() } ?: UNKNOWN
    }
}

data class ImportedCoreRules(
    val rules: List<RoutingRule>,
    val skipped: List<String> = emptyList(),
    val rawText: String = "",
)

internal fun parseSpeedtestServer(obj: JsonObject?): SpeedtestServer {
    if (obj == null) return SpeedtestServer()
    return SpeedtestServer(
        id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        country = obj["country"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        sponsor = obj["sponsor"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        host = obj["host"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        distance = obj["distance"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
    )
}

internal fun parseSpeedtestReport(json: JsonObject): SpeedtestReport = SpeedtestReport(
    server = parseSpeedtestServer(json["server"] as? JsonObject),
    via = json["via"]?.jsonPrimitive?.contentOrNull.orEmpty(),
    pingMs = json["ping"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
    jitterMs = json["jitter"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
    downloadBps = json["download"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
    uploadBps = json["upload"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
)

internal fun buildCoreTuneJson(options: TunnelOptions, excludeServerId: String? = null, includeFragment: Boolean = false): JsonObject =
    buildJsonObject {
        put("serverDns", options.serverDns)
        if (!options.ipv6) put("ipv4Only", true)
        if (options.keepalive) put("keepalive", true)
        if (includeFragment && options.fragment) {
            put("fragment", buildJsonObject {
                put("length", "100-200")
                put("interval", "10-20")
            })
        }
        val entry = options.chainServer?.takeIf { it.id != excludeServerId }
        if (entry != null) {
            runCatching { entry.coreInput() }.getOrNull()?.let { input ->
                val cfgStr = if (input is JsonPrimitive) input.content else input.toString()
                put("chain", buildJsonObject {
                    put("config", cfgStr)
                    put("profile", entry.id)
                })
            }
        }
    }

internal fun collectBootstrapHostnames(
    server: ProxyConfig,
    options: TunnelOptions,
): List<String> = buildList {
    fun addHost(raw: String) {
        val host = raw.trim().removePrefix("[").removeSuffix("]")
        if (host.isEmpty() || isIpLiteral(host)) return
        if (host !in this) add(host)
    }
    addHost(server.address)
    options.chainServer?.let { addHost(it.address) }
    options.balancerMembers.forEach { addHost(it.address) }
    options.servers.forEach { candidate ->
        if (options.rules.any { it.enabled && it.target.id == candidate.id }) addHost(candidate.address)
    }
}

private fun isIpLiteral(host: String): Boolean {
    if (':' in host) return true
    val parts = host.split('.')
    return parts.size == 4 && parts.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }
}

fun parseCoreRulesText(text: String, prefixName: String = "Imported"): List<RoutingRule> {
    val domainBuckets = LinkedHashMap<RuleTarget, MutableList<String>>()
    val ipBuckets = LinkedHashMap<RuleTarget, MutableList<String>>()
    val processBuckets = LinkedHashMap<RuleTarget, MutableList<String>>()
    val portRules = mutableListOf<RoutingRule>()

    fun parseTarget(raw: String): RuleTarget? = when (raw.trim().uppercase()) {
        "DIRECT" -> RuleTarget.Direct
        "PROXY" -> RuleTarget.Proxy
        "REJECT", "BLOCK" -> RuleTarget.Block
        else -> null
    }

    for (rawLine in text.lineSequence()) {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith('#') || line.startsWith("//")) continue
        val parts = line.split(',')
        if (parts.size < 2) continue
        val kind = parts[0].trim().uppercase()
        if (kind == "MATCH" || kind == "FINAL") continue
        if (parts.size < 3) continue
        val value = parts[1].trim()
        val target = parseTarget(parts[2]) ?: continue
        if (value.isEmpty()) continue
        when (kind) {
            "GEOSITE" -> domainBuckets.getOrPut(target) { mutableListOf() }.add("geosite:$value")
            "DOMAIN-SUFFIX" -> domainBuckets.getOrPut(target) { mutableListOf() }.add("domain:$value")
            "DOMAIN" -> domainBuckets.getOrPut(target) { mutableListOf() }.add("full:$value")
            "DOMAIN-KEYWORD" -> domainBuckets.getOrPut(target) { mutableListOf() }.add("keyword:$value")
            "DOMAIN-REGEX" -> domainBuckets.getOrPut(target) { mutableListOf() }.add("regexp:$value")
            "GEOIP" -> ipBuckets.getOrPut(target) { mutableListOf() }.add("geoip:$value")
            "IP-CIDR", "IP-CIDR6" -> ipBuckets.getOrPut(target) { mutableListOf() }.add(value)
            "PROCESS-NAME" -> processBuckets.getOrPut(target) { mutableListOf() }.add(value)
            "DST-PORT" -> portRules += RoutingRule(name = "$prefixName ($kind)", target = target, port = value)
            "SRC-PORT" -> portRules += RoutingRule(name = "$prefixName ($kind)", target = target, port = value, direction = RuleDirection.SOURCE)
        }
    }

    val targets = (domainBuckets.keys + ipBuckets.keys + processBuckets.keys).distinct()
    val out = mutableListOf<RoutingRule>()
    for (target in targets) {
        val label = when (target.kind) {
            TargetKind.DIRECT -> "Direct"
            TargetKind.PROXY -> "Proxy"
            TargetKind.BLOCK -> "Block"
            else -> target.tag()
        }
        val domains = domainBuckets[target].orEmpty().distinct()
        val ips = ipBuckets[target].orEmpty().distinct()
        val procs = processBuckets[target].orEmpty().distinct()
        if (domains.isNotEmpty() || ips.isNotEmpty()) {
            out += RoutingRule(
                name = "$prefixName ($label)",
                target = target,
                domains = domains,
                ips = ips,
            )
        }
        if (procs.isNotEmpty()) {
            out += RoutingRule(
                name = "$prefixName Apps ($label)",
                target = target,
                processNames = procs,
            )
        }
    }
    out += portRules
    return out
}

internal fun parseSmartRulesJson(raw: JsonObject): List<RoutingRule> {
    val rulesArr = raw["rules"] as? JsonArray ?: return emptyList()
    val out = mutableListOf<RoutingRule>()
    for ((idx, item) in rulesArr.withIndex()) {
        val obj = item as? JsonObject ?: continue
        val tag = obj["outboundTag"]?.jsonPrimitive?.contentOrNull ?: continue
        val target = when (tag.lowercase()) {
            "direct" -> RuleTarget.Direct
            "block" -> RuleTarget.Block
            "proxy" -> RuleTarget.Proxy
            else -> continue
        }
        val domains = (obj["domain"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        val ips = (obj["ip"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        if (domains.isEmpty() && ips.isEmpty()) continue
        out += RoutingRule(
            name = "Smart #${idx + 1}",
            target = target,
            domains = domains,
            ips = ips,
        )
    }
    return out
}

internal fun hostNamesJsonArray(hosts: List<String>): String = buildJsonArray {
    hosts.forEach { add(JsonPrimitive(it)) }
}.toString()
