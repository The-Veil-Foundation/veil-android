package dev.local.veil.core

import kotlinx.serialization.Serializable

@Serializable
enum class AppStyle {
    MATERIAL,
    IOS,
    ;

    val label: String
        get() = when (this) {
            MATERIAL -> "Material 3"
            IOS -> "iOS"
        }
}

@Serializable
enum class AppLanguage {

    SYSTEM,
    RU,
    EN,
    ZH,
    ES,
    HI,
    AR,
    FR,
    PT,
    DE,
    JA,
    ID,
    TR,
    ;

    val nativeLabel: String
        get() = when (this) {
            SYSTEM -> "Системный"
            RU -> "Русский"
            EN -> "English"
            ZH -> "中文"
            ES -> "Español"
            HI -> "हिन्दी"
            AR -> "العربية"
            FR -> "Français"
            PT -> "Português"
            DE -> "Deutsch"
            JA -> "日本語"
            ID -> "Bahasa Indonesia"
            TR -> "Türkçe"
        }

    companion object {
        fun fromCode(code: String): AppLanguage = entries.firstOrNull {
            it != SYSTEM && it.name.equals(code.substringBefore('-').substringBefore('_'), ignoreCase = true)
        } ?: EN
    }
}

@Serializable
enum class BackgroundMode { COUNTRY, VEIL, PHOTO }

@Serializable
enum class ColorTheme {
    MATERIAL_YOU,
    DEFAULT,
    OCEAN,
    FOREST,
    SUNSET,
    LAVENDER,
    MONOCHROME,
}

@Serializable
enum class AppIconStyle {
    CLASSIC,
    DARK,
    LIGHT,
    MONOCHROME,
}

@Serializable
enum class SpoofPreset {
    HAPP,
    VEIL,
    CUSTOM,
}

@Serializable
enum class Appearance {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    val label: String
        get() = when (this) {
            SYSTEM -> "Системная"
            LIGHT -> "Светлая"
            DARK -> "Тёмная"
        }
}

@Serializable
enum class SplitMode {

    OFF,

    EXCLUDE,

    INCLUDE,
}

@Serializable
enum class ListGrouping {
    SUBSCRIPTION,
    TAG,
    COUNTRY,
    PROTOCOL,
    NONE,
}

@Serializable
enum class ServerSortOrder {
    SOURCE,
    PING,
}

@Serializable
enum class ConnectionStyle {
    CARD,
    COMPACT,
    BOTTOM_BAR,
    FLOATING,
}

@Serializable
enum class DockStyle {
    BAR,
    FLOATING,
}

const val SOURCE_FILTER_ALL = "__all__"
const val SOURCE_FILTER_MANUAL = "__manual__"

@Serializable
data class AppSettings(

    val settingsVersion: Int = 1,
    val pingMode: PingMode = PingMode.PROXY_GET,
    val pingUrl: String = "",
    val pingWarm: Boolean = false,
    val pingTimeoutSeconds: Int = 0,
    val pingConcurrency: Int = DEFAULT_PING_CONCURRENCY,
    val mtu: Int = 1500,
    val ipv6: Boolean = true,
    val dns: List<String> = listOf("1.1.1.1", "1.0.0.1"),

    val userAgent: String = "",
    val spoofPreset: SpoofPreset = SpoofPreset.HAPP,

    val sendHwid: Boolean = false,
    val splitMode: SplitMode = SplitMode.OFF,
    val splitPackages: Set<String> = emptySet(),
    val liveNotification: Boolean = false,

    val showStatsTab: Boolean = true,
    val showSourcesTab: Boolean = true,
    val showRoutingTab: Boolean = true,
    val showSharingTab: Boolean = false,
    val dockStyle: DockStyle = DockStyle.FLOATING,

    val autoRefreshHours: Int = 6,
    val autoRefreshWifiOnly: Boolean = false,
    val logLevel: String = "warning",

    val fragment: Boolean = false,

    val fakeDns: Boolean = false,
    val tcpStack: TcpStack = TcpStack.USER,
    val serverDns: ServerDnsMode = ServerDnsMode.AUTO,
    val customServerDns: String = "",
    val chainServerId: String? = null,
    val proxyOnly: Boolean = false,
    val proxyPort: Int = 10808,
    val randomLocalPort: Boolean = false,
    val autoReconnect: Boolean = true,
    val keepalive: Boolean = false,
    val balancerBackgroundProbes: Boolean = false,
    val proxyHosts: List<String> = emptyList(),

    val bypassRu: Boolean = false,

    val language: AppLanguage = AppLanguage.SYSTEM,

    val appearance: Appearance = Appearance.SYSTEM,
    val colorTheme: ColorTheme = ColorTheme.MATERIAL_YOU,
    val appIcon: AppIconStyle = AppIconStyle.CLASSIC,
    val backgroundMode: BackgroundMode = BackgroundMode.COUNTRY,
    val backgroundPhotoVersion: Long = 0L,

    val dockActiveLabelOnly: Boolean = true,
    val swipeTabs: Boolean = false,
    val animateTabTransitions: Boolean = true,
    val listGrouping: ListGrouping = ListGrouping.SUBSCRIPTION,
    val serverSortOrder: ServerSortOrder = ServerSortOrder.SOURCE,
    val homeSourceKey: String? = null,
    val collapsedGroups: Set<String> = emptySet(),
    val connectionStyle: ConnectionStyle = ConnectionStyle.CARD,

    val pitchBlack: Boolean = false,

    val autoConnect: Boolean = false,

    val routingPreset: RoutingPreset = RoutingPreset.BYPASS_LAN,
    val customRules: List<RoutingRule> = emptyList(),
    val blockAds: Boolean = false,
    val groups: List<ServerGroup> = emptyList(),
    val dnsSettings: DnsSettings = DnsSettings(),

    val annotations: Map<String, NodeAnnotation> = emptyMap(),

    val geoSource: GeoAssetSource = GeoAssetSource.LOYALSOILDIER,

    val customGeoipUrl: String = "",
    val customGeositeUrl: String = "",

    val communityLists: List<String> = emptyList(),

    val communityListTarget: RuleTarget = RuleTarget.Proxy,
) {

    fun effectiveRoutingRules(communityRules: List<RoutingRule> = emptyList()): List<RoutingRule> {
        val addressed = customRules.filter { it.namesItsOwnDestinations }
        val rest = customRules.filter { !it.namesItsOwnDestinations }
        return addressed +
            routingPreset.guardRules(blockAds) +
            rest +
            communityRules +
            routingPreset.presetRules()
    }

    private fun withTunnelExcludes(rules: List<RoutingRule>): List<RoutingRule> {
        val addressed = customRules.count { it.namesItsOwnDestinations }
        val head = rules.take(addressed)
        return head + TUNNEL_EXCLUDE + rules.drop(addressed)
    }

    val needsGeoAssets: Boolean
        get() = blockAds || routingPreset.needsGeoAssets || customRules.any { rule ->
            rule.enabled && (rule.domains.any { it.startsWith("geosite:", ignoreCase = true) } ||
                rule.ips.any { it.startsWith("geoip:", ignoreCase = true) })
        }

    val effectiveUserAgent: String
        get() = effectiveUserAgent(userAgent)

    val resolvedSpoofUserAgent: String
        get() = when {
            spoofPreset == SpoofPreset.CUSTOM && userAgent.trim().isNotEmpty() -> userAgent.trim()
            spoofPreset == SpoofPreset.HAPP -> SubscriptionPayload.HAPP_USER_AGENT
            else -> dev.local.veil.AppVersion.USER_AGENT
        }

    val effectiveServerDns: String
        get() = if (serverDns == ServerDnsMode.CUSTOM) {
            val clean = customServerDns.trim()
            if (clean.isNotEmpty()) "custom:$clean" else ServerDnsMode.AUTO.wire
        } else {
            serverDns.wire
        }

    fun migrated(): AppSettings {

        if (userAgent in LEGACY_DEFAULT_USER_AGENTS) return copy(userAgent = "").migrated()

        if (settingsVersion < 3) {
            return copy(settingsVersion = 3).migrated()
        }

        if (dnsSettings.servers.any { it.tag == "dns-bootstrap" }) {
            return copy(dnsSettings = dnsSettings.sanitized()).migrated()
        }

        val cleanUa = userAgent.trim()
        if (cleanUa.isNotEmpty() && spoofPreset != SpoofPreset.CUSTOM &&
            cleanUa != SubscriptionPayload.HAPP_USER_AGENT &&
            cleanUa != dev.local.veil.AppVersion.USER_AGENT
        ) {
            return copy(spoofPreset = SpoofPreset.CUSTOM).migrated()
        }

        if (bypassRu) {
            val preset = when (routingPreset) {
                RoutingPreset.GLOBAL, RoutingPreset.BYPASS_LAN -> RoutingPreset.BYPASS_RU
                else -> routingPreset
            }
            return copy(bypassRu = false, routingPreset = preset).migrated()
        }
        return this
    }

    val routingFingerprint: RoutingFingerprint
        get() = RoutingFingerprint(
            preset = routingPreset,
            blockAds = blockAds,
            customRules = customRules,
            groups = groups,
            communityLists = communityLists,
            communityListTarget = communityListTarget,
            dns = dnsSettings,
            fragment = fragment,
            fakeDns = fakeDns,
            tcpStack = tcpStack,
            serverDns = effectiveServerDns,
            chainServerId = chainServerId,
            proxyOnly = proxyOnly,
            proxyPort = proxyPort,
            randomLocalPort = randomLocalPort,
            autoReconnect = autoReconnect,
            keepalive = keepalive,
            balancerBackgroundProbes = balancerBackgroundProbes,
            proxyHosts = proxyHosts,
            ipv6 = ipv6,
            mtu = mtu,
            dnsServers = dns,
            logLevel = logLevel,
        )

    fun toTunnelOptions(
        logFile: String? = null,
        servers: List<ProxyConfig> = emptyList(),
        group: ServerGroup? = null,
        communityRules: List<RoutingRule> = emptyList(),
        geoAvailable: Boolean = false,
    ): TunnelOptions {
        val members = group?.members(servers, annotations).orEmpty()
        val chainServer = chainServerId?.let { id -> servers.firstOrNull { it.id == id && it.isUsable && !it.isPlaceholder } }
        val effectiveFakeDns = fakeDns || (dnsSettings.enabled && dnsSettings.fakeIpEnabled)
        val effectiveIpv6 = ipv6 && !(dnsSettings.enabled && dnsSettings.strategy == "ipv4_only")
        return TunnelOptions(
            mtu = mtu,
            ipv6 = effectiveIpv6,
            logLevel = logLevel,
            logFile = logFile,
            dnsServers = dns,
            fragment = fragment,
            fakeDns = effectiveFakeDns,
            tcpStack = tcpStack,
            serverDns = effectiveServerDns,
            chainServer = chainServer,
            proxyOnly = proxyOnly,
            proxyPort = proxyPort.coerceIn(1024, 65535),
            randomLocalPort = randomLocalPort,
            autoReconnect = autoReconnect,
            keepalive = keepalive,
            balancerBackgroundProbes = balancerBackgroundProbes,
            proxyHosts = proxyHosts,

            rules = withTunnelExcludes(effectiveRoutingRules(communityRules)),
            dnsSettings = dnsSettings,
            balancerMembers = if (group?.kind == GroupKind.URLTEST) members else emptyList(),
            geoAvailable = geoAvailable,
            servers = servers,
            groups = groups,
            annotations = annotations,
        )
    }
}

const val RU_INSIDE_LIST = "ru-inside"

val LEGACY_DEFAULT_USER_AGENTS = setOf("Veil/0.1")

fun effectiveUserAgent(stored: String?): String {
    val value = stored?.trim().orEmpty()
    return if (value.isEmpty() || value in LEGACY_DEFAULT_USER_AGENTS) dev.local.veil.AppVersion.USER_AGENT else value
}

private val TUNNEL_EXCLUDE = RoutingRule(
    id = "tun:exclude",
    name = "LAN outside the tunnel",
    target = RuleTarget.Direct,
    ips = listOf(
        "192.168.0.0/16", "10.0.0.0/8", "172.16.0.0/12", "169.254.0.0/16",
        "224.0.0.0/4", "255.255.255.255/32", "fe80::/10", "ff00::/8",
    ),
)

data class RoutingFingerprint(
    val preset: RoutingPreset,
    val blockAds: Boolean,
    val customRules: List<RoutingRule>,
    val groups: List<ServerGroup>,
    val communityLists: List<String>,
    val communityListTarget: RuleTarget,
    val dns: DnsSettings,
    val fragment: Boolean = false,
    val fakeDns: Boolean = false,
    val tcpStack: TcpStack = TcpStack.USER,
    val serverDns: String = ServerDnsMode.AUTO.wire,
    val chainServerId: String? = null,
    val proxyOnly: Boolean = false,
    val proxyPort: Int = 10808,
    val randomLocalPort: Boolean = false,
    val autoReconnect: Boolean = true,
    val keepalive: Boolean = false,
    val balancerBackgroundProbes: Boolean = false,
    val proxyHosts: List<String> = emptyList(),
    val ipv6: Boolean = true,
    val mtu: Int = 1500,
    val dnsServers: List<String> = listOf("1.1.1.1", "1.0.0.1"),
    val logLevel: String = "warning",
)

@Serializable
enum class SubscriptionRequestProfile {
    AUTOMATIC,
    XRAY_JSON,
    SINGBOX,
    CUSTOM,
    ;

    val presetUserAgent: String?
        get() = when (this) {
            XRAY_JSON -> SubscriptionPayload.HAPP_USER_AGENT
            SINGBOX -> SINGBOX_USER_AGENT
            AUTOMATIC, CUSTOM -> null
        }

    companion object {
        const val SINGBOX_USER_AGENT = "SFM/1.14.0"
    }
}

@Serializable
data class Subscription(
    val url: String,
    val title: String = "",
    val lastFetched: Long = 0L,
    val nodeCount: Int = 0,

    val usedBytes: Long = 0L,

    val totalBytes: Long = 0L,

    val expireAt: Long = 0L,

    val description: String = "",

    val supportUrl: String = "",
    val webUrl: String = "",

    val name: String = "",

    val pinned: Boolean = false,

    val hidden: Boolean = false,

    val autoUpdate: Boolean = true,

    val userAgent: String = "",

    val requestAs: SubscriptionRequestProfile = SubscriptionRequestProfile.AUTOMATIC,

    val sendHwid: Boolean? = null,

    val hwid: String = "",

    val lastFormat: String = "",

    val skipped: List<String> = emptyList(),
) {
    val host: String
        get() = url.substringAfter("://").substringBefore('/').ifBlank { url.take(24) }

    val displayName: String
        get() = name.ifBlank { title }.ifBlank { host }

    fun effectiveRequestUserAgent(): String? = when (requestAs) {
        SubscriptionRequestProfile.AUTOMATIC, SubscriptionRequestProfile.CUSTOM ->
            userAgent.trim().takeIf { it.isNotEmpty() }
        SubscriptionRequestProfile.XRAY_JSON, SubscriptionRequestProfile.SINGBOX ->
            requestAs.presetUserAgent
    }
}
