package dev.local.veil.platform

import dev.local.veil.ui.tr

import dev.local.veil.core.AppSettings
import dev.local.veil.core.PingCache
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.Subscription
import dev.local.veil.core.TunnelOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

class DesktopServerStore : ServerStore {
    private val file = File(System.getProperty("user.home"), ".veil/servers.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    override fun load(): List<ProxyConfig> = runCatching {
        if (file.exists()) json.decodeFromString(ListSerializer(ProxyConfig.serializer()), file.readText())
        else emptyList()
    }.getOrDefault(emptyList())

    override fun save(servers: List<ProxyConfig>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(ListSerializer(ProxyConfig.serializer()), servers))
        }
    }

    override fun loadSelectedId(): String? = runCatching {
        File(System.getProperty("user.home"), ".veil/selected.txt").readText().trim().ifEmpty { null }
    }.getOrNull()

    override fun loadSubscriptions(): List<Subscription> = runCatching {
        val f = File(System.getProperty("user.home"), ".veil/subscriptions.json")
        if (f.exists()) json.decodeFromString(ListSerializer(Subscription.serializer()), f.readText()) else emptyList()
    }.getOrDefault(emptyList())

    override fun saveSubscriptions(subscriptions: List<Subscription>) {
        runCatching {
            val f = File(System.getProperty("user.home"), ".veil/subscriptions.json")
            f.parentFile?.mkdirs()
            f.writeText(json.encodeToString(ListSerializer(Subscription.serializer()), subscriptions))
        }
    }

    override fun saveSelectedId(id: String?) {
        runCatching {
            val f = File(System.getProperty("user.home"), ".veil/selected.txt")
            f.parentFile?.mkdirs()
            f.writeText(id ?: "")
        }
    }

    override fun loadPingCache(): PingCache? = runCatching {
        val f = File(System.getProperty("user.home"), ".veil/pings.json")
        if (f.exists()) json.decodeFromString(PingCache.serializer(), f.readText()) else null
    }.getOrNull()

    override fun savePingCache(cache: PingCache) {
        runCatching {
            val f = File(System.getProperty("user.home"), ".veil/pings.json")
            f.parentFile?.mkdirs()
            f.writeText(json.encodeToString(PingCache.serializer(), cache))
        }
    }
}

class DesktopVpnController : VpnController {
    private val _status = MutableStateFlow(VpnStatus())
    override val status: StateFlow<VpnStatus> = _status.asStateFlow()
    override val foreground: StateFlow<Boolean> = MutableStateFlow(true)
    override val coreAvailable: Boolean = false
    override val coreVersion: String? = null

    override suspend fun probe(server: ProxyConfig, options: TunnelOptions): Boolean = true

    override suspend fun connect(server: ProxyConfig, options: TunnelOptions): Result<Unit> =
        Result.failure(UnsupportedOperationException(tr("На десктопе ядро ещё не подключено", "Core is not integrated on desktop yet")))

    override suspend fun disconnect() {
        _status.value = VpnStatus()
    }

    override suspend fun reconnect(server: ProxyConfig, options: TunnelOptions): Result<Unit> =
        connect(server, options)

    override fun clearError() {
        _status.value = VpnStatus()
    }
}

class DesktopSettingsStore : SettingsStore {
    private val file = File(System.getProperty("user.home"), ".veil/settings.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    override fun load(): AppSettings = runCatching {
        if (file.exists()) json.decodeFromString(AppSettings.serializer(), file.readText()) else AppSettings()
    }.getOrDefault(AppSettings())

    override fun save(settings: AppSettings) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(json.encodeToString(AppSettings.serializer(), settings))
        }
    }
}

class DesktopPackageLister : PackageLister {
    override suspend fun installedApps(): List<AppEntry> = emptyList()
}

class DesktopPinger : Pinger {
    override suspend fun ping(server: ProxyConfig, timeoutMs: Int): Int? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val started = System.nanoTime()
            runCatching {
                java.net.Socket().use { it.connect(java.net.InetSocketAddress(server.address, server.port), timeoutMs) }
                ((System.nanoTime() - started) / 1_000_000L).toInt()
            }.getOrNull()
        }

    override suspend fun icmp(server: ProxyConfig, timeoutMs: Int): Int? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val started = System.nanoTime()
                val reachable = java.net.InetAddress.getByName(server.address).isReachable(timeoutMs)
                if (reachable) ((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1) else null
            }.getOrNull()
        }
}

class DesktopLogProvider : LogProvider {
    private val file = java.io.File(System.getProperty("user.home"), ".veil/core.log")
    override val path: String get() = file.absolutePath
    override suspend fun read(): String = runCatching {
        if (!file.exists()) tr("На десктопе ядро не запускалось — лога нет.", "Core has not run on desktop — no log yet.") else file.readText()
    }.getOrElse { tr("Не удалось прочитать лог: ${it.message}", "Could not read log: ${it.message}") }
    override fun clear() {
        runCatching { file.writeText("") }
    }
}

class DesktopUpdateService : UpdateService {
    override val currentVersion: String = dev.local.veil.AppVersion.NAME
    override suspend fun latest(): Result<AppRelease?> =
        Result.failure(UnsupportedOperationException(tr("Обновления доступны только на Android", "Updates are only available on Android")))
    override suspend fun download(release: AppRelease, onProgress: (Float) -> Unit): Result<String> =
        Result.failure(UnsupportedOperationException(tr("Обновления доступны только на Android", "Updates are only available on Android")))
    override suspend fun install(path: String): Result<UpdateInstallResult> =
        Result.failure(UnsupportedOperationException(tr("Обновления доступны только на Android", "Updates are only available on Android")))
    override fun openSource() = openUrl("https://github.com/The-Veil-Foundation/veil-android")
    override fun openUrl(url: String) {
        runCatching {
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(java.net.URI(url))
            }
        }
    }
}

class DesktopContainer : AppContainer {
    override val store: ServerStore = DesktopServerStore()
    override val vpn: VpnController = DesktopVpnController()
    override val logs: LogProvider = DesktopLogProvider()
    override val update: UpdateService = DesktopUpdateService()
    override val geoDirectory: String =
        File(System.getProperty("user.home"), ".veil/geo").apply { mkdirs() }.absolutePath
    override val geo: GeoService = DesktopGeoService()
    override val subscriptions: SubscriptionFetcher = DesktopSubscriptionFetcher()
    override val settings: SettingsStore = DesktopSettingsStore()
    override val packages: PackageLister = DesktopPackageLister()
    override val pinger: Pinger = DesktopPinger()
}

private class DesktopGeoService : GeoService {
    override val directory: String = ""
    override val hasAssets: Boolean = false
    override suspend fun download(
        source: dev.local.veil.core.GeoAssetSource,
        customGeoip: String,
        customGeosite: String,
    ): Result<Unit> =
        Result.failure(UnsupportedOperationException(tr("Geo-базы доступны только на Android", "Geo databases are only available on Android")))
}
