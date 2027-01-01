package dev.local.veil.ui

import dev.local.veil.core.AppSettings
import dev.local.veil.core.DEFAULT_PING_CONCURRENCY
import dev.local.veil.core.GeoAssetSource
import dev.local.veil.core.PingCache
import dev.local.veil.core.PingMode
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ProxyPingRequest
import dev.local.veil.core.ProxyProtocol
import dev.local.veil.core.Subscription
import dev.local.veil.core.TunnelOptions
import dev.local.veil.platform.AppContainer
import dev.local.veil.platform.AppEntry
import dev.local.veil.platform.AppRelease
import dev.local.veil.platform.GeoService
import dev.local.veil.platform.LogProvider
import dev.local.veil.platform.PackageLister
import dev.local.veil.platform.Pinger
import dev.local.veil.platform.ServerStore
import dev.local.veil.platform.SettingsStore
import dev.local.veil.platform.SubscriptionFetch
import dev.local.veil.platform.SubscriptionFetcher
import dev.local.veil.platform.UpdateInstallResult
import dev.local.veil.platform.UpdateService
import dev.local.veil.platform.VpnController
import dev.local.veil.platform.VpnStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PingStatePersistenceTest {
    private class MemoryServerStore(
        initialCache: PingCache? = null,
    ) : ServerStore {
        @kotlin.concurrent.Volatile
        var savedCache: PingCache? = initialCache

        override fun load(): List<ProxyConfig> = emptyList()
        override fun save(servers: List<ProxyConfig>) {}
        override fun loadSelectedId(): String? = null
        override fun saveSelectedId(id: String?) {}
        override fun loadSubscriptions(): List<Subscription> = emptyList()
        override fun saveSubscriptions(subscriptions: List<Subscription>) {}
        override fun loadPingCache(): PingCache? = savedCache
        override fun savePingCache(cache: PingCache) {
            savedCache = cache
        }
    }

    private class FakeContainer(
        override val store: MemoryServerStore,
        private val pingImpl: suspend (ProxyConfig) -> Int? = { null },
        private val realPingImpl: (suspend (ProxyConfig, ProxyPingRequest, Int) -> Int?)? = null,
        private val coreReady: Boolean = false,
        private val onBatch: ((PingMode, ProxyPingRequest?, Int, Int) -> Map<String, Int?>)? = null,
    ) : AppContainer {
        override val vpn: VpnController = object : VpnController {
            override val status: StateFlow<VpnStatus> = MutableStateFlow(VpnStatus())
            override val foreground: StateFlow<Boolean> = MutableStateFlow(true)
            override val coreVersion: String? = null
            override val coreAvailable: Boolean = coreReady
            override suspend fun probe(server: ProxyConfig, options: TunnelOptions): Boolean = false
            override suspend fun realPing(
                server: ProxyConfig,
                options: TunnelOptions,
                request: ProxyPingRequest,
                timeoutMs: Int,
            ): Int? = realPingImpl?.invoke(server, request, timeoutMs)
            override suspend fun pingBatch(
                servers: List<ProxyConfig>,
                mode: PingMode,
                options: TunnelOptions,
                request: ProxyPingRequest?,
                timeoutMs: Int,
                concurrency: Int,
                report: (id: String, ms: Int?) -> Unit,
            ) {
                val results = onBatch?.invoke(mode, request, timeoutMs, concurrency).orEmpty()
                servers.forEach { report(it.id, results[it.id]) }
            }
            override suspend fun connect(server: ProxyConfig, options: TunnelOptions): Result<Unit> = Result.success(Unit)
            override suspend fun disconnect() {}
            override suspend fun reconnect(server: ProxyConfig, options: TunnelOptions): Result<Unit> = Result.success(Unit)
            override fun clearError() {}
        }
        override val logs: LogProvider = object : LogProvider {
            override val path: String = ""
            override suspend fun read(): String = ""
            override fun clear() {}
        }
        override val update: UpdateService = object : UpdateService {
            override val currentVersion: String = "0.0.0"
            override suspend fun latest(): Result<AppRelease?> = Result.success(null)
            override suspend fun download(release: AppRelease, onProgress: (Float) -> Unit): Result<String> = Result.failure(Exception())
            override suspend fun install(path: String): Result<UpdateInstallResult> = Result.failure(Exception())
            override fun openSource() {}
        }
        override val settings: SettingsStore = object : SettingsStore {
            override fun load(): AppSettings = AppSettings()
            override fun save(settings: AppSettings) {}
        }
        override val geoDirectory: String = ""
        override val geo: GeoService = object : GeoService {
            override val directory: String = ""
            override val hasAssets: Boolean = false
            override suspend fun download(source: GeoAssetSource, customGeoip: String, customGeosite: String): Result<Unit> = Result.success(Unit)
        }
        override val subscriptions: SubscriptionFetcher = object : SubscriptionFetcher {
            override suspend fun fetch(url: String, userAgent: String?, hwid: String?, background: Boolean): Result<SubscriptionFetch> = Result.failure(Exception())
            override val deviceId: String = "TEST"
            override fun regenerateDeviceId(): String = "TEST"
            override fun setDeviceId(raw: String): String? = raw
            override var userAgent: String = "Veil"
        }
        override val packages: PackageLister = object : PackageLister {
            override suspend fun installedApps(): List<AppEntry> = emptyList()
        }
        override val pinger: Pinger = object : Pinger {
            override suspend fun ping(server: ProxyConfig, timeoutMs: Int): Int? = pingImpl(server)
        }
    }

    private fun server(id: String) = ProxyConfig(
        id = id,
        name = id,
        proto = ProxyProtocol.VLESS,
        address = "example.com",
        port = 443,
        uuid = "11111111-1111-1111-1111-111111111111",
    )

    private fun awaitCondition(timeoutMs: Long = 2000L, predicate: () -> Boolean) {
        val deadline = currentTimeMillis() + timeoutMs
        while (!predicate() && currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        assertTrue(predicate(), "Timed out waiting for async persistence condition")
    }

    @Test
    fun pingResultsPersistAndRestoreAcrossRestartsAndClearOnModeChange() = runBlocking {
        val store = MemoryServerStore()
        var currentSettings = AppSettings(pingMode = PingMode.TCP)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val s1 = server("s1")
            val s2 = server("s2")
            val container = FakeContainer(store, pingImpl = { srv ->
                when (srv.id) {
                    "s1" -> 35
                    else -> null
                }
            })

            val ping1 = PingState(
                container = container,
                scope = scope,
                showBulletin = { _, _ -> },
                currentSettings = { currentSettings },
                saveSettings = { currentSettings = it },
                servers = { listOf(s1, s2) },
                tunnelOptions = { TunnelOptions() },
            )

            ping1.pingTargets(listOf(s1, s2))
            awaitCondition { !ping1.pinging && store.savedCache?.results?.size == 2 }

            assertEquals(mapOf("s1" to 35, "s2" to null), store.savedCache?.results)
            assertEquals(PingMode.TCP, store.savedCache?.mode)

            // Simulate closing and reopening the app
            val ping2 = PingState(
                container = container,
                scope = scope,
                showBulletin = { _, _ -> },
                currentSettings = { currentSettings },
                saveSettings = { currentSettings = it },
                servers = { listOf(s1, s2) },
                tunnelOptions = { TunnelOptions() },
            )
            ping2.restore(store.loadPingCache(), validIds = setOf("s1", "s2"))
            assertEquals(mapOf("s1" to 35, "s2" to null), ping2.pings)
            assertTrue("s2" in ping2.pings)
            assertNull(ping2.pings["s2"])

            // Pruning removed server updates state and disk cache
            ping2.prune(setOf("s1"))
            assertEquals(mapOf("s1" to 35), ping2.pings)
            awaitCondition { store.savedCache?.results == mapOf("s1" to 35) }

            // Changing ping mode invalidates and clears the persisted cache
            ping2.choosePingMode(PingMode.ICMP)
            assertTrue(ping2.pings.isEmpty())
            awaitCondition { store.savedCache?.mode == PingMode.ICMP && store.savedCache?.results?.isEmpty() == true }

            // Toggling warm ping on proxy mode invalidates and persists the warm flag
            ping2.choosePingMode(PingMode.PROXY_GET)
            ping2.record("s1", 190)
            awaitCondition { store.savedCache?.results == mapOf("s1" to 190) && store.savedCache?.warm == false }

            ping2.setPingWarm(true)
            assertTrue(ping2.pings.isEmpty())
            awaitCondition { store.savedCache?.warm == true && store.savedCache?.results?.isEmpty() == true }

            ping2.record("s1", 48)
            awaitCondition { store.savedCache?.warm == true && store.savedCache?.results == mapOf("s1" to 48) }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun warmProxyPingPassesWarmFlagAndExtendedTimeoutToCoreBatch() = runBlocking {
        val store = MemoryServerStore()
        var currentSettings = AppSettings(pingMode = PingMode.PROXY_GET, pingWarm = true)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var seenRequest: ProxyPingRequest? = null
            var seenTimeout = 0
            var seenConcurrency = 0
            val s1 = server("s1")
            val container = FakeContainer(
                store = store,
                coreReady = true,
                onBatch = { _, request, timeoutMs, concurrency ->
                    seenRequest = request
                    seenTimeout = timeoutMs
                    seenConcurrency = concurrency
                    mapOf("s1" to 64)
                },
            )
            val ping = PingState(
                container = container,
                scope = scope,
                showBulletin = { _, _ -> },
                currentSettings = { currentSettings },
                saveSettings = { currentSettings = it },
                servers = { listOf(s1) },
                tunnelOptions = { TunnelOptions() },
            )

            ping.pingTargets(listOf(s1))
            awaitCondition { !ping.pinging && store.savedCache?.results == mapOf("s1" to 64) }

            assertEquals(true, seenRequest?.warm)
            assertEquals(7000, seenTimeout)
            assertEquals(DEFAULT_PING_CONCURRENCY, seenConcurrency)
            assertEquals(true, store.savedCache?.warm)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun customPingTimeoutConcurrencyAndQuickPingWork() = runBlocking {
        val store = MemoryServerStore()
        var currentSettings = AppSettings(
            pingMode = PingMode.PROXY_HEAD,
            pingWarm = false,
            pingTimeoutSeconds = 2,
            pingConcurrency = 24,
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            var seenBatchTimeout = 0
            var seenBatchConcurrency = 0
            var seenQuickTimeout = 0
            val s1 = server("s1")
            val container = FakeContainer(
                store = store,
                coreReady = true,
                realPingImpl = { _, _, timeoutMs ->
                    seenQuickTimeout = timeoutMs
                    42
                },
                onBatch = { _, _, timeoutMs, concurrency ->
                    seenBatchTimeout = timeoutMs
                    seenBatchConcurrency = concurrency
                    mapOf("s1" to 88)
                },
            )
            val ping = PingState(
                container = container,
                scope = scope,
                showBulletin = { _, _ -> },
                currentSettings = { currentSettings },
                saveSettings = { currentSettings = it },
                servers = { listOf(s1) },
                tunnelOptions = { TunnelOptions() },
            )

            ping.pingTargets(listOf(s1))
            awaitCondition { !ping.pinging && ping.pings["s1"] == 88 }
            assertEquals(2000, seenBatchTimeout)
            assertEquals(24, seenBatchConcurrency)

            ping.quickPing(s1)
            awaitCondition { ping.quickPingingId == null && ping.pings["s1"] == 42 }
            assertEquals(2000, seenQuickTimeout)
            awaitCondition { store.savedCache?.results == mapOf("s1" to 42) }
        } finally {
            scope.cancel()
        }
    }
}
