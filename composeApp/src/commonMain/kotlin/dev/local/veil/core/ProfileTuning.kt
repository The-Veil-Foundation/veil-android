package dev.local.veil.core

import kotlinx.serialization.json.*

internal fun withStatsPolicy(policy: JsonObject?): JsonObject {
    val out = policy?.toMutableMap() ?: LinkedHashMap()
    val system = (out["system"] as? JsonObject)?.toMutableMap() ?: LinkedHashMap()
    system["statsOutboundUplink"] = JsonPrimitive(true)
    system["statsOutboundDownlink"] = JsonPrimitive(true)
    out["system"] = JsonObject(system)
    return JsonObject(out)
}

private val PROBE_DURATION_PART = Regex("(\\d+)(ms|h|m|s)")

private fun parseProbeMillis(value: String?): Long? {
    if (value.isNullOrBlank()) return null
    if (value.trim() == "0") return 0
    var total = 0L
    var matched = false
    for (match in PROBE_DURATION_PART.findAll(value)) {
        matched = true
        val n = match.groupValues[1].toLongOrNull() ?: return null
        total += when (match.groupValues[2]) {
            "h" -> n * 3_600_000
            "m" -> n * 60_000
            "s" -> n * 1_000
            else -> n
        }
    }
    return if (matched) total else null
}

internal fun withBatteryFriendlyProbes(observatory: JsonObject, outbounds: JsonArray?): JsonObject {
    val selectors = (observatory["subjectSelector"] as? JsonArray).orEmpty()
        .mapNotNull { (it as? JsonPrimitive)?.takeIf { value -> value.isString }?.content }

    val matched = if (selectors.isEmpty()) 0 else {
        proxyTags(outbounds).count { tag -> selectors.any { tag.startsWith(it) } }
    }
    val subjects = matched.takeIf { it > 0 } ?: selectors.size
    val minimum = probeIntervalSecondsFor(subjects) * 1_000
    val current = parseProbeMillis((observatory["probeInterval"] as? JsonPrimitive)?.content)
    if (current != null && current >= minimum) return observatory
    return JsonObject(
        observatory.toMutableMap().apply {
            put("probeInterval", JsonPrimitive(probeIntervalFor(subjects)))
        },
    )
}

internal fun withBatteryFriendlyBurst(observatory: JsonObject): JsonObject {
    val ping = observatory["pingConfig"] as? JsonObject ?: return observatory

    val interval = parseProbeMillis((ping["interval"] as? JsonPrimitive)?.content)
        ?.takeIf { it > 0 } ?: return observatory
    val sampling = (ping["sampling"] as? JsonPrimitive)?.content?.toIntOrNull()
        ?.takeIf { it > 0 } ?: 10
    if (interval * sampling >= 180_000) return observatory
    val seconds = ((180 + sampling - 1) / sampling).coerceAtLeast(30)
    return JsonObject(
        observatory.toMutableMap().apply {
            put(
                "pingConfig",
                JsonObject(ping.toMutableMap().apply {
                    put("interval", JsonPrimitive("${seconds}s"))
                }),
            )
        },
    )
}

private fun proxyTags(outbounds: JsonArray?): List<String> = outbounds.orEmpty().mapNotNull { element ->
    val outbound = element as? JsonObject ?: return@mapNotNull null
    val tag = (outbound["tag"] as? JsonPrimitive)?.content ?: return@mapNotNull null
    val protocol = (outbound["protocol"] as? JsonPrimitive)?.content?.lowercase()
    if (protocol in NON_PROXY_PROTOCOLS) null else tag
}

internal fun withBatteryFriendlyKeepAlive(outbounds: JsonArray): JsonArray {
    return JsonArray(outbounds.map { element ->
        val outbound = element as? JsonObject ?: return@map element
        if (outbound["protocol"]?.jsonPrimitive?.content?.lowercase() in NON_PROXY_PROTOCOLS) outbound
        else withKeepAlive(outbound)
    })
}

private fun withKeepAlive(outbound: JsonObject): JsonObject {
    val stream = (outbound["streamSettings"] as? JsonObject).orEmpty()
    val sockopt = (stream["sockopt"] as? JsonObject).orEmpty().toMutableMap()
    fun minimum(key: String, value: Int) {
        val existing = (sockopt[key] as? JsonPrimitive)?.intOrNull ?: 0
        if (existing < value) sockopt[key] = JsonPrimitive(value)
    }
    minimum("tcpKeepAliveIdle", 60)
    minimum("tcpKeepAliveInterval", 30)
    val tuned = JsonObject(stream + ("sockopt" to JsonObject(sockopt)))
    return JsonObject(outbound + ("streamSettings" to tuned))
}

private val NON_PROXY_PROTOCOLS = setOf("freedom", "blackhole", "dns", "loopback")

internal fun withBalancerFallback(routing: JsonObject, outbounds: JsonArray?): JsonObject {
    val balancers = routing["balancers"] as? JsonArray ?: return routing
    val proxyTags = proxyTags(outbounds)
    if (proxyTags.isEmpty()) return routing

    var changed = false
    val patched = balancers.map { element ->
        val balancer = element as? JsonObject ?: return@map element
        val existing = (balancer["fallbackTag"] as? JsonPrimitive)?.content
        if (!existing.isNullOrEmpty()) return@map element
        val selectors = (balancer["selector"] as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        if (selectors.isEmpty()) return@map element

        val fallback = proxyTags.firstOrNull { tag -> selectors.any { tag.startsWith(it) } }
            ?: proxyTags.first()
        changed = true
        JsonObject(balancer.toMutableMap().apply { put("fallbackTag", JsonPrimitive(fallback)) })
    }
    return if (!changed) routing
    else JsonObject(routing.toMutableMap().apply { put("balancers", JsonArray(patched)) })
}

internal fun tuneOutbound(outbound: JsonObject, fragment: Boolean): JsonObject {
    val tuned = withKeepAlive(outbound)
    if (!fragment) return tuned
    val stream = tuned.getValue("streamSettings").jsonObject
    if (stream["security"]?.jsonPrimitive?.content !in listOf("tls", "reality")) return tuned
    val mask = buildJsonObject {
        (stream["finalmask"] as? JsonObject)?.forEach { (key, value) -> put(key, value) }
        putJsonArray("tcp") {
            addJsonObject {
                put("type", "fragment")
                putJsonObject("settings") {
                    put("packets", "tlshello")
                    put("length", "100-200")
                    put("delay", "10-20")
                }
            }
        }
    }
    return JsonObject(tuned + ("streamSettings" to JsonObject(stream + ("finalmask" to mask))))
}
