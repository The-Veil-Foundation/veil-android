package dev.local.veil.core

import kotlinx.serialization.Serializable

@Serializable
enum class DnsServerKind {
    LOCAL,
    UDP,
    TCP,
    TLS,
    HTTPS,
    QUIC,
    H3,
    ;

    val title: String
        get() = when (this) {
            LOCAL -> "Системный"
            UDP -> "UDP"
            TCP -> "TCP"
            TLS -> "DNS over TLS"
            HTTPS -> "DNS over HTTPS"
            QUIC -> "DNS over QUIC"
            H3 -> "DNS over HTTP/3"
        }

    val needsServer: Boolean get() = this != LOCAL
    val needsPath: Boolean get() = this == HTTPS || this == H3

    fun address(server: String): String = when (this) {
        LOCAL -> "localhost"
        UDP -> server
        TCP -> "tcp://$server"
        TLS -> "tls://$server"
        HTTPS -> "https://$server"
        QUIC -> "quic://$server"
        H3 -> "h3://$server"
    }
}

@Serializable
data class DnsServerEntry(
    val id: String = newId(),
    val tag: String,
    val kind: DnsServerKind = DnsServerKind.UDP,
    val server: String = "",
    val port: Int? = null,
    val path: String = "",
    val detour: String = "",
    val strategy: String = "",
)

@Serializable
data class DnsRule(
    val id: String = newId(),
    val name: String = "",
    val enabled: Boolean = true,
    val serverTag: String = "",
    val domains: List<String> = emptyList(),

    val processNames: List<String> = emptyList(),
    val ruleSets: List<String> = emptyList(),

    val reject: Boolean = false,
    val invert: Boolean = false,
) {
    val hasMatcher: Boolean
        get() = domains.isNotEmpty() || processNames.isNotEmpty() || ruleSets.isNotEmpty()
}

@Serializable
data class DnsSettings(
    val enabled: Boolean = true,
    val servers: List<DnsServerEntry> = defaultServers(),
    val rules: List<DnsRule> = defaultRules(),
    val finalTag: String = "dns-remote",

    val strategy: String = "prefer_ipv4",
    val reverseMapping: Boolean = true,
    val fakeIpEnabled: Boolean = false,
    val fakeIpv4Range: String = "198.18.0.0/15",
    val fakeIpv6Range: String = "fc00::/18",
) {
    fun sanitized(): DnsSettings {
        // Proxy hostnames are resolved separately via serverDns. Old profiles also
        // stored a direct bootstrap resolver alongside the user's DNS servers.
        val repaired = servers.filterNot {
            it.tag == "dns-bootstrap" || (it.kind.needsServer && it.server.isBlank())
        }.toMutableList()
        val primary = repaired.firstOrNull { it.tag == finalTag && finalTag.isNotBlank() }
            ?: repaired.firstOrNull { it.tag == "dns-remote" }
            ?: repaired.firstOrNull { it.kind != DnsServerKind.LOCAL && it.detour != "direct" }
            ?: remoteServer().also { repaired.add(0, it) }
        val tags = repaired.map { it.tag }.toSet()
        return copy(
            servers = repaired,
            finalTag = primary.tag,
            rules = rules.filter { it.reject || it.serverTag in tags },
        )
    }

    companion object {
        private fun remoteServer() = DnsServerEntry(
            tag = "dns-remote",
            kind = DnsServerKind.HTTPS,
            server = "1.1.1.1",
            path = "/dns-query",
            detour = "proxy",
        )

        fun defaultServers(): List<DnsServerEntry> = listOf(
            remoteServer(),
            DnsServerEntry(tag = "dns-local", kind = DnsServerKind.LOCAL, detour = "direct"),
        )

        fun defaultRules(): List<DnsRule> = listOf(
            DnsRule(
                name = "Локальные имена",
                serverTag = "dns-local",
                domains = listOf("domain:local", "domain:lan", "domain:internal", "domain:home.arpa"),
            ),
        )
    }
}
