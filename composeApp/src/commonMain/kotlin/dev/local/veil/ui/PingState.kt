package dev.local.veil.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.local.veil.core.AppSettings
import dev.local.veil.core.PingMode
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ProxyPingRequest
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.normalizePingUrl
import dev.local.veil.platform.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal class PingState(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val showBulletin: (String, BulletinKind) -> Unit,
    private val currentSettings: () -> AppSettings,
    private val saveSettings: (AppSettings) -> Unit,
    private val servers: () -> List<ProxyConfig>,
    private val tunnelOptions: () -> TunnelOptions,
) {
    private val settings get() = currentSettings()

    var pings by mutableStateOf<Map<String, Int?>>(emptyMap())
        private set

    var pingProgress by mutableStateOf(0 to 0)
        private set
    private var pingJob: Job? = null
    var pinging by mutableStateOf(false)
        private set

    var pingingIds by mutableStateOf<Set<String>>(emptySet())
        private set

    fun record(id: String, ms: Int?) {
        pings = pings + (id to ms)
    }

    fun choosePingMode(mode: PingMode) {
        if (mode != settings.pingMode) updatePingSettings(settings.copy(pingMode = mode))
    }

    fun setPingUrl(value: String) {
        val url = normalizePingUrl(value) ?: return
        if (url != settings.pingUrl) updatePingSettings(settings.copy(pingUrl = url))
    }

    private fun updatePingSettings(next: AppSettings) {
        cancelPing()
        pings = emptyMap()
        saveSettings(next)
    }

    fun cancelPing() {
        val job = pingJob
        pingJob = null
        if (job != null) container.vpn.cancelPing()
        job?.cancel()
        pinging = false
        pingingIds = emptySet()
    }

    fun pingSource(source: String?) = pingTargets(servers().filter { it.source == source })

    fun pingOne(server: ProxyConfig) = pingTargets(listOf(server))

    internal fun pingTargets(targets: List<ProxyConfig>) {
        if (pinging || targets.isEmpty()) return
        val realTargets = targets.filterNot { it.isPlaceholder }
        if (realTargets.isEmpty()) return
        val mode = settings.pingMode
        val request = ProxyPingRequest.from(mode, settings.pingUrl)
        if (request != null && !container.vpn.coreAvailable) {
            showBulletin(tr("Для пинга через прокси нужно ядро. Выберите TCP или ICMP", "Proxy ping requires a bundled core. Choose TCP or ICMP"), BulletinKind.ERROR)
            return
        }
        pinging = true

        val ids = realTargets.map { it.id }.toSet()
        pingingIds = ids
        pings = pings.filterKeys { it !in ids }
        pingProgress = 0 to realTargets.size
        val options = tunnelOptions()

        pingJob = scope.launch(start = CoroutineStart.LAZY) {
            try {
                if (container.vpn.coreAvailable) {
                    val timeoutMs = when (mode) {
                        PingMode.TCP -> 1500
                        PingMode.ICMP -> 2000
                        PingMode.PROXY_HEAD, PingMode.PROXY_GET -> 5000
                    }
                    var done = 0
                    val updates = Channel<Pair<String, Int?>>(Channel.UNLIMITED)
                    kotlinx.coroutines.coroutineScope {
                        launch {
                            val batch = ArrayList<Pair<String, Int?>>()
                            while (true) {
                                val first = updates.receiveCatching().getOrNull() ?: break
                                batch += first
                                while (true) {
                                    val next = updates.tryReceive().getOrNull() ?: break
                                    batch += next
                                }
                                done += batch.size
                                val nextPings = pings.toMutableMap()
                                val nextPending = pingingIds.toMutableSet()
                                for ((id, value) in batch) {
                                    nextPings[id] = value
                                    nextPending.remove(id)
                                }
                                batch.clear()
                                pings = nextPings
                                pingingIds = nextPending
                                pingProgress = done to realTargets.size
                                kotlinx.coroutines.delay(80)
                            }
                        }
                        try {
                            container.vpn.pingBatch(realTargets, mode, options, request, timeoutMs) { id, value ->
                                updates.trySend(id to value)
                            }
                        } finally {
                            updates.close()
                        }
                    }
                } else {
                    val semaphore = Semaphore(8)
                    val results = realTargets.map { server ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                if (mode == PingMode.TCP) container.pinger.ping(server, timeoutMs = 1500)
                                else container.pinger.icmp(server, timeoutMs = 2000)
                            }
                        }
                    }.awaitAll()
                    pings = pings + realTargets.mapIndexed { index, server -> server.id to results[index] }.toMap()
                    pingProgress = realTargets.size to realTargets.size
                }
            } finally {
                if (pingJob === coroutineContext[Job]) {
                    pingJob = null
                    pinging = false
                    pingingIds = emptySet()
                }
            }
        }
        pingJob?.start()
    }

}
