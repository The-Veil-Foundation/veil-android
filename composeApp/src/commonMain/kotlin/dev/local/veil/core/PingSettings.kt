package dev.local.veil.core

import kotlinx.serialization.Serializable

@Serializable
enum class PingMode(val label: String, val proxyMethod: ProxyPingMethod? = null) {
    TCP("TCP"),
    ICMP("ICMP"),
    PROXY_HEAD("Proxy HEAD", ProxyPingMethod.HEAD),
    PROXY_GET("Proxy GET", ProxyPingMethod.GET),
    ;

    val usesProxy: Boolean get() = proxyMethod != null
}

enum class ProxyPingMethod { HEAD, GET }

const val DEFAULT_PING_URL = "https://www.gstatic.com/generate_204"

data class ProxyPingRequest(
    val method: ProxyPingMethod,
    val url: String,
    val warm: Boolean = false,
) {
    companion object {
        val DEFAULT = ProxyPingRequest(ProxyPingMethod.GET, DEFAULT_PING_URL)

        fun from(mode: PingMode, url: String, warm: Boolean = false): ProxyPingRequest? = mode.proxyMethod?.let { method ->
            val normalized = normalizePingUrl(url).orEmpty()
            ProxyPingRequest(method, normalized.ifBlank { DEFAULT_PING_URL }, warm)
        }
    }
}

private val httpsPingUrl = Regex(
    """https://(?:\[[a-f0-9:.]+\]|[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?)(?::([0-9]+))?(?:[/?#][^\s\\]*)?""",
    RegexOption.IGNORE_CASE,
)

/** Empty input restores the default. Invalid edits leave the saved URL intact. */
fun normalizePingUrl(raw: String): String? {
    val value = raw.trim()
    if (value.isEmpty() || value == DEFAULT_PING_URL) return ""
    val match = httpsPingUrl.matchEntire(value) ?: return null
    val port = match.groupValues[1]
    if (port.isNotEmpty() && (port.toIntOrNull() ?: 0) !in 1..65535) return null
    return value
}
