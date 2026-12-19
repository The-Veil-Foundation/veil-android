package dev.local.veil.platform

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.ParcelFileDescriptor
import dev.local.veil.core.SharingConfig
import dev.yzewe.rynet.core.Native
import kotlinx.serialization.json.*
import java.io.File
import java.security.KeyStore

internal object VeilCore {
    val version: String by lazy { "veil-core ${Native.version()}" }
    private var handle = 0L
    @Volatile
    private var activeService: VeilVpnService? = null
    private var networkMonitor: NetworkMonitor? = null

    fun activeService(): VeilVpnService? = activeService

    private fun LinkProperties?.dnsJson() = buildJsonArray {
        this@dnsJson?.dnsServers?.forEach { server -> server.hostAddress?.let { add(it) } }
    }

    private class NetworkMonitor(
        private val manager: ConnectivityManager,
        private var current: Network?,
        private var dns: JsonArray,
    ) : ConnectivityManager.NetworkCallback() {
        fun register() = manager.registerDefaultNetworkCallback(this)
        fun unregister() = manager.unregisterNetworkCallback(this)

        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            val next = properties.dnsJson()
            synchronized(VeilCore) {
                if (this !== networkMonitor || handle == 0L || (network == current && next == dns)) return
                current = network
                dns = next
                Native.networkChanged(handle, next.toString())
            }
        }
    }

    private data class SharingEndpoint(val fd: Int, val address: String, val password: String)
    private var sharing: SharingEndpoint? = null
    private val roots by lazy {
        check(Native.available) { "Не удалось загрузить librynet.so" }
        val store = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val certificates = store.aliases().asSequence().mapNotNull { store.getCertificate(it)?.encoded }.toList()
        check(Native.setRoots(certificates.toTypedArray()) > 0) { "Нет доступных корневых сертификатов Android" }
    }

    fun initialize() { roots }

    @Synchronized
    fun start(service: VeilVpnService, tun: ParcelFileDescriptor, config: String, mtu: Int, ipv6: Boolean, geoDir: String): String {
        initialize()
        check(handle == 0L) { "veil-core already running" }
        val json = Json.parseToJsonElement(config).jsonObject
        val connectivity = service.getSystemService(ConnectivityManager::class.java)
        val network = connectivity?.activeNetwork
        val systemDns = connectivity?.getLinkProperties(network).dnsJson()
        val options = buildJsonObject {
            put("ipv4Only", !ipv6)
            put("systemDns", systemDns)
            put("statsPath", File(service.cacheDir, "veil-stats").path)
            val level = json["log"]?.jsonObject?.get("loglevel")?.jsonPrimitive?.content ?: "warning"
            put("debugLog", level == "debug")
            put("logLevel", level)
            put("logDir", AndroidTunnelConfig.logFile(service).parent)
        }
        val profileId = AndroidTunnelConfig.profileId(json)
        handle = Native.start(service, tun.fd, config, profileId,
            "{}", mtu, geoDir, options.toString())
        check(handle != 0L) { "veil-core failed to start" }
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
    fun stop(reconnecting: Boolean = false) {
        networkMonitor?.let { runCatching { it.unregister() } }
        networkMonitor = null
        if (!reconnecting) sharing = null
        if (handle != 0L) Native.stop(handle)
        handle = 0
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
