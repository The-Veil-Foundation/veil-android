package dev.local.veil.platform

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import dev.local.veil.core.SharingConfig
import dev.local.veil.core.hostNamesJsonArray
import dev.local.veil.ui.tr
import dev.yzewe.rynet.core.Native
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.security.KeyStore

internal data class CoreLaunchOptions(
    val mtu: Int = 1500,
    val ipv6: Boolean = true,
    val geoDir: String = "",
    val fakeDns: Boolean = false,
    val tcpStack: String = "user",
    val serverDns: String = "auto",
    val proxyOnly: Boolean = false,
    val proxyPort: Int = 10808,
    val localProxyPort: Int = 0,
    val keepalive: Boolean = false,
    val background: Boolean = false,
    val proxyHosts: List<String> = emptyList(),
    val chainConfig: String? = null,
    val chainProfile: String? = null,
    val bootstrapHostsJson: String = "{}",
)

internal object VeilCore {
    val version: String by lazy { "veil-core ${Native.version()}" }
    private var handle = 0L
    @Volatile
    private var activeService: VeilVpnService? = null
    @Volatile
    private var activeLocalProxyPort: Int = 0
    private var networkMonitor: NetworkMonitor? = null

    val isRunning: Boolean
        @Synchronized get() = handle != 0L

    fun localProxyPort(): Int? = activeLocalProxyPort.takeIf { it > 0 && isRunning }

    fun activeService(): VeilVpnService? = activeService

    private fun LinkProperties?.dnsJson() = buildJsonArray {
        this@dnsJson?.dnsServers?.forEach { server -> server.hostAddress?.let { add(it) } }
    }

    @Suppress("DEPRECATION")
    private fun activeUnderlyingNetwork(connectivity: ConnectivityManager?): Network? {
        if (connectivity == null) return null
        val active = connectivity.activeNetwork
        if (active != null) {
            val caps = connectivity.getNetworkCapabilities(active)
            if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
                return active
            }
        }
        return connectivity.allNetworks.firstOrNull { network ->
            val caps = connectivity.getNetworkCapabilities(network) ?: return@firstOrNull false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        } ?: active
    }

    private class NetworkMonitor(
        private val manager: ConnectivityManager,
        private var current: Network?,
        private var dns: JsonArray,
    ) : ConnectivityManager.NetworkCallback() {
        fun register() = manager.registerDefaultNetworkCallback(this)
        fun unregister() = manager.unregisterNetworkCallback(this)

        private fun handleChange(network: Network, properties: LinkProperties?) {
            val caps = manager.getNetworkCapabilities(network)
            if (caps != null && !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return
            val next = properties.dnsJson()
            synchronized(VeilCore) {
                if (this !== networkMonitor || handle == 0L || (network == current && next == dns)) return
                current = network
                dns = next
                Native.networkChanged(handle, next.toString())
            }
        }

        override fun onAvailable(network: Network) {
            handleChange(network, manager.getLinkProperties(network))
        }

        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            handleChange(network, properties)
        }
    }

    fun notifyNetworkChanged(service: VeilVpnService) {
        val connectivity = service.getSystemService(ConnectivityManager::class.java)
        val network = activeUnderlyingNetwork(connectivity)
        val next = connectivity?.getLinkProperties(network).dnsJson()
        synchronized(this) {
            if (handle == 0L) return
            Native.networkChanged(handle, next.toString())
        }
    }

    private data class SharingEndpoint(val fd: Int, val address: String, val password: String)
    private var sharing: SharingEndpoint? = null
    private val roots by lazy {
        check(Native.available) { tr("Не удалось загрузить librynet.so", "Could not load librynet.so") }
        val store = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val certificates = store.aliases().asSequence().mapNotNull { store.getCertificate(it)?.encoded }.toList()
        check(Native.setRoots(certificates.toTypedArray()) > 0) { tr("Нет доступных корневых сертификатов Android", "No Android root certificates available") }
    }

    fun initialize() { roots }

    fun setQuiet(quiet: Boolean) {
        if (Native.available) runCatching { Native.setQuiet(quiet) }
    }

    fun setEnglish(english: Boolean) {
        if (Native.available) runCatching { Native.setEnglish(english) }
    }

    fun bootstrapHosts(hostnames: List<String>, mode: String): String {
        if (!Native.available || hostnames.isEmpty() || mode == "system") return "{}"
        return runCatching {
            initialize()
            val resolved = Native.bootstrapHosts(activeService, hostNamesJsonArray(hostnames), mode)
            if (resolved.isNotBlank() && resolved != "{}") {
                Native.addHosts(resolved)
                resolved
            } else {
                "{}"
            }
        }.getOrDefault("{}")
    }

    fun resolveHost(name: String): String? {
        if (!Native.available || name.isBlank()) return null
        val resolverHandle = synchronized(this) {
            if (handle == 0L) 0L else Native.resolver(handle)
        }
        if (resolverHandle == 0L) return null
        return try {
            Native.resolve(resolverHandle, name)
        } finally {
            Native.freeResolver(resolverHandle)
        }
    }

    fun plugins(op: String, argJson: String = "{}", bytes: ByteArray? = null): String {
        initialize()
        return Native.plugins(op, argJson, bytes)
    }

    private fun buildOptionsJson(
        service: VeilVpnService,
        json: JsonObject,
        systemDns: JsonArray,
        launch: CoreLaunchOptions,
    ): String = buildJsonObject {
        put("ipv4Only", !launch.ipv6)
        put("systemDns", systemDns)
        put("statsPath", File(service.cacheDir, "veil-stats").path)
        val level = json["log"]?.jsonObject?.get("loglevel")?.jsonPrimitive?.content ?: "warning"
        put("debugLog", level == "debug")
        put("logLevel", level)
        put("logDir", AndroidTunnelConfig.logFile(service).parent)
        put("serverDns", launch.serverDns)
        put("tcpStack", launch.tcpStack)
        put("fakeDns", launch.fakeDns)
        if (launch.fakeDns) {
            put("fakeDnsPath", File(service.filesDir, "fakedns.bin").path)
        }
        if (launch.proxyOnly) {
            put("proxyPort", launch.proxyPort)
        } else if (launch.localProxyPort > 0) {
            put("localProxyPort", launch.localProxyPort)
        }
        if (launch.keepalive) put("keepalive", true)
        if (launch.background) put("background", true)
        if (launch.proxyHosts.isNotEmpty()) {
            put("proxyHosts", buildJsonArray { launch.proxyHosts.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
        }
        if (!launch.chainConfig.isNullOrBlank() && !launch.chainProfile.isNullOrBlank()) {
            put("chain", buildJsonObject {
                put("config", launch.chainConfig)
                put("profile", launch.chainProfile)
            })
        }
    }.toString()

    @Synchronized
    fun start(service: VeilVpnService, tunFd: Int, config: String, launch: CoreLaunchOptions): String {
        initialize()
        check(handle == 0L) { "veil-core already running" }
        val json = Json.parseToJsonElement(config).jsonObject
        val connectivity = service.getSystemService(ConnectivityManager::class.java)
        val network = activeUnderlyingNetwork(connectivity)
        val systemDns = connectivity?.getLinkProperties(network).dnsJson()
        val optionsJson = buildOptionsJson(service, json, systemDns, launch)
        val profileId = AndroidTunnelConfig.profileId(json)
        val hosts = launch.bootstrapHostsJson.ifBlank { "{}" }
        if (hosts != "{}") runCatching { Native.addHosts(hosts) }
        handle = Native.start(service, tunFd, config, profileId, hosts, launch.mtu, launch.geoDir, optionsJson)
        check(handle != 0L) { "veil-core failed to start" }
        activeLocalProxyPort = if (launch.proxyOnly) launch.proxyPort else launch.localProxyPort
        activeService = service
        if (connectivity != null) {
            val monitor = NetworkMonitor(connectivity, network, systemDns)
            monitor.register()
            networkMonitor = monitor
        }
        sharing?.let { Native.sharing(handle, it.fd, it.address, SharingConfig.PROXY_PORT, it.password) }
        return profileId
    }

    @Synchronized
    fun reconfigure(service: VeilVpnService, config: String, launch: CoreLaunchOptions): String {
        initialize()
        check(handle != 0L) { "veil-core is not running" }
        val json = Json.parseToJsonElement(config).jsonObject
        val connectivity = service.getSystemService(ConnectivityManager::class.java)
        val network = activeUnderlyingNetwork(connectivity)
        val systemDns = connectivity?.getLinkProperties(network).dnsJson()
        val optionsJson = buildOptionsJson(service, json, systemDns, launch)
        val profileId = AndroidTunnelConfig.profileId(json)
        val hosts = launch.bootstrapHostsJson.ifBlank { "{}" }
        if (hosts != "{}") runCatching { Native.addHosts(hosts) }
        Native.reconfigure(service, handle, config, profileId, hosts, launch.geoDir, optionsJson)
        return profileId
    }

    @Synchronized
    fun stop(reconnecting: Boolean = false) {
        networkMonitor?.let { runCatching { it.unregister() } }
        networkMonitor = null
        if (!reconnecting) sharing = null
        if (handle != 0L) Native.stop(handle)
        handle = 0
        activeLocalProxyPort = 0
        activeService = null
    }

    @Synchronized
    fun isCurrentThread(tid: Int) = handle != 0L && Native.coreTid(handle) == tid

    @Synchronized
    fun startSharing(fd: Int, address: String = "", password: String = "") {
        check(handle != 0L) { "VPN disconnected" }
        Native.sharing(handle, fd, address, SharingConfig.PROXY_PORT, password)
        sharing = SharingEndpoint(fd, address, password)
    }

    @Synchronized
    fun stopSharing() {
        sharing = null
        if (handle != 0L) Native.sharing(handle, -2, "", 0, "")
    }
}
