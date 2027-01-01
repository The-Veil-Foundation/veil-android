package dev.local.veil.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.local.veil.core.AppSettings
import dev.local.veil.core.PingCache
import dev.local.veil.core.PingMode
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ProxyPingRequest
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.normalizePingConcurrency
import dev.local.veil.core.normalizePingUrl
import dev.local.veil.core.resolvePingTimeoutMs
import dev.local.veil.platform.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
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
    private val persistMutex = Mutex()
    @kotlin.concurrent.Volatile
    private var persistSeq = 0L

    var pings by mutableStateOf<Map<String, Int?>>(emptyMap())
        private set

    var pingProgress by mutableStateOf(0 to 0)
        private set
    private var pingJob: Job? = null
    var pinging by mutableStateOf(false)
        private set

    var pingingIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var quickPingingId by mutableStateOf<String?>(null)
        private set
    private var quickPingJob: Job? = null

    private fun persistAsync(mode: PingMode, pingUrl: String, warm: Boolean, results: Map<String, Int?>) {
        val seq = ++persistSeq
        val snapshot = PingCache(mode = mode, pingUrl = pingUrl.trim(), warm = warm, results = results)
        scope.launch(Dispatchers.IO) {
            persistMutex.withLock {
                if (seq == persistSeq) {
                    container.store.savePingCache(snapshot)
                }
            }
        }
    }

    fun restore(cache: PingCache?, validIds: Set<String>) {
        if (cache == null) return
        if (!cache.matches(settings)) {
            if (cache.results.isNotEmpty()) {
                persistAsync(settings.pingMode, settings.pingUrl, settings.pingWarm, emptyMap())
            }
            return
        }
        val pruned = cache.pruned(validIds)
        pings = pruned.results
        if (pruned.results.size != cache.results.size) {
            persistAsync(settings.pingMode, settings.pingUrl, settings.pingWarm, pruned.results)
        }
    }

    fun prune(validIds: Set<String>) {
        val kept = pings.filterKeys { it in validIds }
        if (kept.size != pings.size) {
            pings = kept
            persistAsync(settings.pingMode, settings.pingUrl, settings.pingWarm, kept)
        }
    }

    fun record(id: String, ms: Int?) {
        val next = pings + (id to ms)
        pings = next
        persistAsync(settings.pingMode, settings.pingUrl, settings.pingWarm, next)
    }

    fun choosePingMode(mode: PingMode) {
        if (mode != settings.pingMode) updatePingSettings(settings.copy(pingMode = mode))
    }

    fun setPingUrl(value: String) {
        val url = normalizePingUrl(value) ?: return
        if (url != settings.pingUrl) updatePingSettings(settings.copy(pingUrl = url))
    }

    fun setPingWarm(warm: Boolean) {
        if (warm != settings.pingWarm) updatePingSettings(settings.copy(pingWarm = warm))
    }

    fun setPingTimeoutSeconds(seconds: Int) {
        val normalized = if (seconds <= 0) 0 else seconds.coerceIn(1, 15)
        if (normalized != settings.pingTimeoutSeconds) {
            saveSettings(settings.copy(pingTimeoutSeconds = normalized))
        }
    }

    fun setPingConcurrency(concurrency: Int) {
        val normalized = normalizePingConcurrency(concurrency)
        if (normalized != settings.pingConcurrency) {
            saveSettings(settings.copy(pingConcurrency = normalized))
        }
    }

    private fun updatePingSettings(next: AppSettings) {
        cancelPing(persistPartial = false)
        pings = emptyMap()
        saveSettings(next)
        persistAsync(next.pingMode, next.pingUrl, next.pingWarm, emptyMap())
    }

    fun cancelPing(persistPartial: Boolean = true) {
        val job = pingJob
        pingJob = null
        if (job != null) container.vpn.cancelPing()
        job?.cancel()
        pinging = false
        pingingIds = emptySet()
        if (persistPartial && job != null) {
            persistAsync(settings.pingMode, settings.pingUrl, settings.pingWarm, pings)
        }
    }

    fun pingSource(source: String?) = pingTargets(servers().filter { it.source == source })

    fun pingOne(server: ProxyConfig) = pingTargets(listOf(server))

    fun quickPing(server: ProxyConfig) {
        if (server.isPlaceholder) return
        val mode = settings.pingMode
        val pingUrl = settings.pingUrl
        val warm = settings.pingWarm
        val request = ProxyPingRequest.from(mode, pingUrl, warm)
        if (request != null && !container.vpn.coreAvailable) {
            showBulletin(
                tr("Для пинга через прокси нужно ядро. Выберите TCP или ICMP", "Proxy ping requires a bundled core. Choose TCP or ICMP"),
                BulletinKind.ERROR,
            )
            return
        }
        val timeoutMs = resolvePingTimeoutMs(mode, warm, settings.pingTimeoutSeconds)
        val options = tunnelOptions()
        quickPingJob?.cancel()
        quickPingingId = server.id
        quickPingJob = scope.launch {
            try {
                val ms: Int? = if (container.vpn.coreAvailable) {
                    if (request != null) {
                        container.vpn.realPing(server, options, request, timeoutMs)
                    } else {
                        var result: Int? = null
                        container.vpn.pingBatch(listOf(server), mode, options, null, timeoutMs, concurrency = 1) { _, value ->
                            result = value
                        }
                        result
                    }
                } else {
                    if (mode == PingMode.TCP) container.pinger.ping(server, timeoutMs)
                    else container.pinger.icmp(server, timeoutMs)
                }
                if (settings.pingMode == mode &&
                    settings.pingUrl.trim() == pingUrl.trim() &&
                    (!mode.usesProxy || settings.pingWarm == warm)
                ) {
                    record(server.id, ms)
                }
            } finally {
                if (quickPingingId == server.id) quickPingingId = null
            }
        }
    }

    internal fun pingTargets(targets: List<ProxyConfig>) {
        if (pinging || targets.isEmpty()) return
        val realTargets = targets.filterNot { it.isPlaceholder }
        if (realTargets.isEmpty()) return
        val mode = settings.pingMode
        val pingUrl = settings.pingUrl
        val warm = settings.pingWarm
        val request = ProxyPingRequest.from(mode, pingUrl, warm)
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
                val timeoutMs = resolvePingTimeoutMs(mode, warm, settings.pingTimeoutSeconds)
                val concurrency = normalizePingConcurrency(settings.pingConcurrency)
                if (container.vpn.coreAvailable) {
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
                            container.vpn.pingBatch(realTargets, mode, options, request, timeoutMs, concurrency) { id, value ->
                                updates.trySend(id to value)
                            }
                        } finally {
                            updates.close()
                        }
                    }
                } else {
                    val semaphore = Semaphore(concurrency)
                    val results = realTargets.map { server ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                if (mode == PingMode.TCP) container.pinger.ping(server, timeoutMs = timeoutMs)
                                else container.pinger.icmp(server, timeoutMs = timeoutMs)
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
                    if (settings.pingMode == mode &&
                        settings.pingUrl.trim() == pingUrl.trim() &&
                        (!mode.usesProxy || settings.pingWarm == warm)
                    ) {
                        persistAsync(mode, pingUrl, warm, pings)
                    }
                }
            }
        }
        pingJob?.start()
    }
}
