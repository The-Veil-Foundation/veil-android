package dev.local.veil.platform

import dev.local.veil.core.AppIconStyle
import dev.local.veil.core.AppSettings
import dev.local.veil.core.CoreLiveStats
import dev.local.veil.core.DEFAULT_PING_CONCURRENCY
import dev.local.veil.core.GeoAssetSource
import dev.local.veil.core.ImportedCoreRules
import dev.local.veil.core.IpInfoResult
import dev.local.veil.core.PingCache
import dev.local.veil.core.PingMode
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ProxyPingRequest
import dev.local.veil.core.RoutingRule
import dev.local.veil.core.ServiceAccess
import dev.local.veil.core.ServiceProbeItem
import dev.local.veil.core.SpeedtestProgress
import dev.local.veil.core.SpeedtestReport
import dev.local.veil.core.Subscription
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.WeeklyStats
import kotlinx.coroutines.flow.StateFlow

enum class VpnPhase { DISCONNECTED, CONNECTING, CONNECTED, PAUSED, ERROR }

data class VpnStatus(
    val phase: VpnPhase = VpnPhase.DISCONNECTED,
    val message: String? = null,
    val serverName: String = "",
    val coreVersion: String? = null,
    val uplink: Long = 0,
    val downlink: Long = 0,

    val uplinkSpeed: Long = 0,
    val downlinkSpeed: Long = 0,
    val connectedSince: Long = 0,
    val profileSubscriptionUrls: Set<String> = emptySet(),
    val serverFailing: Boolean = false,
    val noNetwork: Boolean = false,
    val proxyEndpoint: String? = null,
    val reconnecting: Boolean = false,
    val reconnectAttempt: Int = 0,
    val waitingForVpn: Boolean = false,
) {
    val isConnected: Boolean get() = phase == VpnPhase.CONNECTED
    val isDegraded: Boolean get() = isConnected && (noNetwork || serverFailing)
    val isPaused: Boolean get() = phase == VpnPhase.PAUSED
    val isBusy: Boolean get() = phase == VpnPhase.CONNECTING
}

interface VpnController {
    val status: StateFlow<VpnStatus>

    val foreground: StateFlow<Boolean>

    val coreVersion: String?
    val coreAvailable: Boolean

    suspend fun probe(server: ProxyConfig, options: TunnelOptions): Boolean

    suspend fun realPing(
        server: ProxyConfig,
        options: TunnelOptions,
        request: ProxyPingRequest,
        timeoutMs: Int = 5000,
    ): Int? = null

    suspend fun pingBatch(
        servers: List<ProxyConfig>,
        mode: PingMode,
        options: TunnelOptions,
        request: ProxyPingRequest? = null,
        timeoutMs: Int = 5000,
        concurrency: Int = DEFAULT_PING_CONCURRENCY,
        report: (id: String, ms: Int?) -> Unit,
    ) {
        val req = request ?: ProxyPingRequest.DEFAULT
        servers.forEach { report(it.id, realPing(it, options, req, timeoutMs)) }
    }

    fun cancelPing() {}

    fun setCoreEnglish(english: Boolean) {}

    suspend fun runSpeedtest(
        server: ProxyConfig,
        options: TunnelOptions,
        onProgress: (SpeedtestProgress) -> Unit = {},
    ): Result<SpeedtestReport> = Result.failure(UnsupportedOperationException("Speedtest requires veil-core"))

    fun cancelSpeedtest() {}

    suspend fun detectCountries(
        servers: List<ProxyConfig>,
        options: TunnelOptions,
        timeoutMs: Int = 6000,
    ): Map<String, String> = emptyMap()

    suspend fun checkServices(
        server: ProxyConfig,
        options: TunnelOptions,
        timeoutMs: Int = 10_000,
    ): Map<String, ServiceAccess> = emptyMap()

    suspend fun resolveHost(name: String): String? = null

    suspend fun inspectRouting(server: ProxyConfig, options: TunnelOptions): Result<String> =
        Result.failure(UnsupportedOperationException("Routing inspection requires veil-core"))

    suspend fun connect(server: ProxyConfig, options: TunnelOptions): Result<Unit>
    suspend fun disconnect()
    suspend fun resume() {}
    suspend fun reconnect(server: ProxyConfig, options: TunnelOptions): Result<Unit>
    fun clearError()
}

interface ServerStore {
    val selectionChanges: kotlinx.coroutines.flow.Flow<String?> get() = kotlinx.coroutines.flow.emptyFlow()
    fun load(): List<ProxyConfig>
    fun save(servers: List<ProxyConfig>)
    fun loadSelectedId(): String?
    fun saveSelectedId(id: String?)
    fun loadSubscriptions(): List<Subscription>
    fun saveSubscriptions(subscriptions: List<Subscription>)
    fun loadPingCache(): PingCache? = null
    fun savePingCache(cache: PingCache) {}
}

interface SettingsStore {
    fun load(): AppSettings
    fun save(settings: AppSettings)
}

data class SubscriptionUsage(
    val upload: Long = 0,
    val download: Long = 0,
    val total: Long = 0,
    val expireAt: Long = 0,
) {
    val used: Long get() = upload + download
    val remaining: Long get() = if (total > 0) (total - used).coerceAtLeast(0) else 0
}

data class SubscriptionFetch(
    val body: String,
    val usage: SubscriptionUsage? = null,
    val title: String = "",
    val description: String = "",
    val supportUrl: String = "",
    val webUrl: String = "",
)

interface SubscriptionFetcher {

    suspend fun fetch(
        url: String,
        userAgent: String? = null,
        hwid: String? = deviceId,
        background: Boolean = false,
    ): Result<SubscriptionFetch>

    val deviceId: String

    fun regenerateDeviceId(): String

    fun setDeviceId(raw: String): String?

    var userAgent: String
}

enum class NetworkKind {
    WIFI_OR_UNMETERED,
    CELLULAR_OR_METERED,
    OFFLINE,
    UNKNOWN,
}

interface NetworkMonitor {
    val network: StateFlow<NetworkKind>
}

object AlwaysUnmeteredNetworkMonitor : NetworkMonitor {
    private val state = kotlinx.coroutines.flow.MutableStateFlow(NetworkKind.WIFI_OR_UNMETERED)
    override val network: StateFlow<NetworkKind> = state
}

data class GeoDownloadProgress(val file: String, val bytes: Long, val total: Long?)

interface GeoService {
    val directory: String
    val hasAssets: Boolean

    suspend fun download(source: GeoAssetSource, customGeoip: String = "", customGeosite: String = ""): Result<Unit>
    suspend fun downloadWithProgress(source: GeoAssetSource, customGeoip: String, customGeosite: String,
        onProgress: (GeoDownloadProgress) -> Unit): Result<Unit> = download(source, customGeoip, customGeosite)
}

interface LogProvider {

    val path: String
    suspend fun read(): String
    fun clear()

    suspend fun readChecks(): String = ""
    fun clearChecks() {}
}

data class AppRelease(
    val version: String,
    val notes: String,
    val downloadUrl: String,
    val pageUrl: String,
    val downloadSize: Long? = null,
)

enum class UpdateInstallResult { STARTED, PERMISSION_DENIED }

interface UpdateService {
    val currentVersion: String

    suspend fun latest(): Result<AppRelease?>
    suspend fun download(release: AppRelease, onProgress: (Float) -> Unit): Result<String>
    suspend fun install(path: String): Result<UpdateInstallResult>
    fun openSource(): Unit
    fun openUrl(url: String): Unit = Unit
}

interface StatsStore {
    fun loadWeekly(): WeeklyStats = WeeklyStats()
    fun recordDelta(downDelta: Long, upDelta: Long) {}
    fun syncFromCore(flushNow: Boolean = false): WeeklyStats = loadWeekly()
    fun readLive(): CoreLiveStats? = null
    fun clearWeekly() {}
}

object NoStatsStore : StatsStore

interface NetworkCheckService {
    suspend fun fetchIpInfo(): Result<IpInfoResult>
    suspend fun checkPopularServices(): List<ServiceProbeItem>
}

object NoopNetworkCheckService : NetworkCheckService {
    override suspend fun fetchIpInfo(): Result<IpInfoResult> =
        Result.failure(UnsupportedOperationException("Unavailable"))

    override suspend fun checkPopularServices(): List<ServiceProbeItem> = emptyList()
}

interface AppContainer {
    val vpn: VpnController
    val logs: LogProvider
    val update: UpdateService
    val store: ServerStore
    val settings: SettingsStore
    val geoDirectory: String
    val geo: GeoService
    val subscriptions: SubscriptionFetcher
    val network: NetworkMonitor get() = AlwaysUnmeteredNetworkMonitor
    val packages: PackageLister
    val pinger: Pinger
    val networkCheck: NetworkCheckService get() = NoopNetworkCheckService

    val sharing: InternetSharing? get() = null

    val openNotificationSettings: (() -> Unit)? get() = null

    val transfer: TransferService get() = NoTransferService

    val stats: StatsStore get() = NoStatsStore

    val supportsAppIconSwitch: Boolean get() = false

    val supportsAppRules: Boolean get() = true

    fun applyAppIcon(style: AppIconStyle) {}

    suspend fun checkNodeConfig(node: ProxyConfig): Result<Unit>? = null

    suspend fun importCoreRules(text: String): Result<ImportedCoreRules>? = null

    suspend fun smartCoreRules(): Result<List<RoutingRule>>? = null

    suspend fun describeProfile(text: String): Result<String>? = null
}
