package dev.local.veil.core

import kotlinx.serialization.json.*

private val PRIVATE_NETWORKS = listOf(
    "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "169.254.0.0/16",
    "127.0.0.0/8", "fc00::/7", "fe80::/10", "::1/128",
)

private val PRIVATE_DOMAINS = listOf(
    "full:localhost", "domain:local", "domain:localdomain", "domain:lan", "domain:home.arpa",
)

private val GEO_RULE_FIELDS = listOf("domain", "domains", "ip", "source", "sourceIP", "localIP")

private fun isGeoToken(token: String) =
    token.startsWith("geoip:") || token.startsWith("geosite:") ||
        token.startsWith("ext:") || token.startsWith("ext-ip:") || token.startsWith("ext-domain:")

private fun withoutGeoTokens(list: JsonArray): JsonArray? {
    var touched = false
    val out = ArrayList<JsonElement>()
    for (item in list) {
        val token = (item as? JsonPrimitive)?.takeIf { it.isString }?.content
        when {
            token == null -> out.add(item)
            token == "geoip:private" -> {
                touched = true
                PRIVATE_NETWORKS.forEach { out.add(JsonPrimitive(it)) }
            }
            token == "geosite:private" -> {
                touched = true
                PRIVATE_DOMAINS.forEach { out.add(JsonPrimitive(it)) }
            }
            isGeoToken(token) -> touched = true
            else -> out.add(item)
        }
    }
    return if (out.isEmpty() && touched) null else JsonArray(out)
}

internal fun withoutGeoRule(rule: JsonObject): JsonObject? {
    val out = rule.toMutableMap()
    for (field in GEO_RULE_FIELDS) {
        val list = rule[field] as? JsonArray ?: continue
        out[field] = withoutGeoTokens(list) ?: return null
    }
    return JsonObject(out)
}

internal fun withoutGeoRouting(routing: JsonObject): JsonObject {
    val rules = routing["rules"] as? JsonArray ?: return routing
    val kept = rules.mapNotNull { rule -> if (rule is JsonObject) withoutGeoRule(rule) else rule }
    return JsonObject(routing.toMutableMap().apply { put("rules", JsonArray(kept)) })
}

internal fun withoutGeoDns(dns: JsonObject): JsonObject {
    val out = dns.toMutableMap()
    (dns["servers"] as? JsonArray)?.let { servers ->
        out["servers"] = JsonArray(
            servers.mapNotNull { server ->
                if (server !is JsonObject) return@mapNotNull server
                val copy = server.toMutableMap()
                for (field in listOf("domains", "expectIPs", "expectedIPs", "unexpectedIPs")) {
                    val list = server[field] as? JsonArray ?: continue

                    copy[field] = withoutGeoTokens(list) ?: return@mapNotNull null
                }
                JsonObject(copy)
            },
        )
    }
    (dns["hosts"] as? JsonObject)?.let { hosts ->
        out["hosts"] = JsonObject(hosts.filterKeys { !isGeoToken(it) })
    }
    return JsonObject(out)
}
