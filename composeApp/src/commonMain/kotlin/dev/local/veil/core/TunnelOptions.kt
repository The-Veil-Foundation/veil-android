package dev.local.veil.core

data class TunnelOptions(
    val mtu: Int = 1500,
    val ipv6: Boolean = true,
    val logLevel: String = "warning",
    val logFile: String? = null,
    val dnsServers: List<String> = listOf("1.1.1.1", "1.0.0.1"),
    val stats: Boolean = true,
    val inboundName: String = "veil0",
    val fragment: Boolean = false,

    val rules: List<RoutingRule> = emptyList(),
    val dnsSettings: DnsSettings? = null,
    val balancerMembers: List<ProxyConfig> = emptyList(),
    val geoAvailable: Boolean = false,
    val servers: List<ProxyConfig> = emptyList(),
    val groups: List<ServerGroup> = emptyList(),
) {

    fun forProbe(): TunnelOptions = copy(
        balancerMembers = emptyList(),
        rules = emptyList(),
        servers = emptyList(),
        groups = emptyList(),
        dnsSettings = dnsSettings?.copy(rules = emptyList()),
    )
}
