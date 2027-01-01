package dev.local.veil.platform

import android.content.Context
import android.content.SharedPreferences
import dev.local.veil.controls.VeilVpnWidget
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import android.content.res.Configuration
import android.net.VpnService
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import dev.local.veil.core.ImportedCoreRules
import dev.local.veil.core.PingCache
import dev.local.veil.core.PingMode
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ProxyPingRequest
import dev.local.veil.core.RoutingRule
import dev.local.veil.core.ServiceAccess
import dev.local.veil.core.SpeedtestPhase
import dev.local.veil.core.SpeedtestProgress
import dev.local.veil.core.SpeedtestReport
import dev.local.veil.core.SpeedtestServer
import dev.local.veil.core.Subscription
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.buildCoreTuneJson
import dev.local.veil.core.coreInput
import dev.local.veil.core.parseCoreRulesText
import dev.local.veil.core.parseSmartRulesJson
import dev.local.veil.core.parseSpeedtestReport
import dev.local.veil.core.parseSpeedtestServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import dev.local.veil.core.ProxyPingMethod
import dev.local.veil.ui.tr
import dev.yzewe.rynet.core.Native
import kotlinx.serialization.json.*
import java.io.File

class AndroidVpnController(
    private val activity: ComponentActivity,
    private val geoDirectory: String,
    private val logFile: String = "",
    private val settingsStore: SettingsStore,
    private val statsStore: AndroidStatsStore,
) : VpnController {

    private val isTelevision =
        (activity.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
            Configuration.UI_MODE_TYPE_TELEVISION

    private val isLowRamAndroid =
        (activity.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)
            ?.isLowRamDevice == true

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _status = MutableStateFlow(VpnStatus())
    override val status: StateFlow<VpnStatus> = _status.asStateFlow()
    private val _foreground = MutableStateFlow(false)
    override val foreground: StateFlow<Boolean> = _foreground.asStateFlow()

    override val coreAvailable get() = Native.available
    override val coreVersion get() = if (coreAvailable) VeilCore.version else null

    private var pollJob: Job? = null
    private var pendingPermission: CompletableDeferred<Boolean>? = null

    private val tunnelConfig = AndroidTunnelConfig(geoDirectory, logFile)

    private val permissionLauncher =
        activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            pendingPermission?.complete(result.resultCode == android.app.Activity.RESULT_OK)
            pendingPermission = null
        }

    init {

        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {

                _foreground.value = true
                VeilCore.setQuiet(false)
                if (_status.value.isConnected) startPolling()
            }

            override fun onStop(owner: LifecycleOwner) {
                _foreground.value = false
                VeilCore.setQuiet(true)
                stopPolling()
            }
        })
        scope.launch {
            VeilVpnService.status.collect { service ->
                _status.value = service.withCounters()
                if (service.isConnected && _foreground.value) startPolling() else stopPolling()
            }
        }
    }

    override suspend fun connect(server: ProxyConfig, options: TunnelOptions): Result<Unit> =
        runCatching {
            val config = tunnelConfig.build(server, options)
            if (!options.proxyOnly && !ensurePermission()) error(tr("Разрешение на VPN не выдано", "VPN permission was not granted"))

            val settings = settingsStore.load()
            VeilVpnService.start(
                context = activity.applicationContext,
                configJson = config,
                serverId = server.id,
                serverName = server.name,
                subscriptionUrls = options.subscriptionUrlsFor(server),
                options = options,
                geoDirectory = geoDirectory,
                splitMode = settings.splitMode,
                splitPackages = settings.splitPackages,
                liveNotification = settings.liveNotification,
                bootstrapHostsJson = "{}",
            )
        }

    private fun upTotal(): Long = Native.total(true)
    private fun downTotal(): Long = Native.total(false)

    override suspend fun probe(server: ProxyConfig, options: TunnelOptions): Boolean =
        realPing(server, options, ProxyPingRequest.DEFAULT, 5000) != null

    override suspend fun realPing(server: ProxyConfig, options: TunnelOptions, request: ProxyPingRequest, timeoutMs: Int): Int? {
        var result: Int? = null
        val mode = if (request.method == ProxyPingMethod.GET) PingMode.PROXY_GET else PingMode.PROXY_HEAD
        pingBatch(listOf(server), mode, options, request, timeoutMs) { _, ms -> result = ms }
        return result
    }

    override fun cancelPing() {
        if (Native.available) Native.pingCancel()
    }

    override fun setCoreEnglish(english: Boolean) {
        VeilCore.setEnglish(english)
    }

    override suspend fun runSpeedtest(
        server: ProxyConfig,
        options: TunnelOptions,
        onProgress: (SpeedtestProgress) -> Unit,
    ): Result<SpeedtestReport> = withContext(Dispatchers.IO) {
        runCatching {
            check(Native.available) { "veil-core unavailable" }
            VeilCore.initialize()
            Native.speedtestReset()
            val input = server.coreInput()
            val configStr = if (input is JsonPrimitive) input.content else input.toString()
            val tune = buildCoreTuneJson(options.forProbe(), excludeServerId = server.id, includeFragment = true).toString()
            var chosenServer: SpeedtestServer? = null
            var chosenVia = ""
            val sink = NativeSpeedtestSink(
                onProgress = { phase, value, fraction ->
                    onProgress(SpeedtestProgress(SpeedtestPhase.fromCode(phase), value, fraction, chosenServer, chosenVia))
                },
                onServer = { raw ->
                    runCatching {
                        val obj = Json.parseToJsonElement(raw).jsonObject
                        chosenServer = parseSpeedtestServer(obj["server"] as? JsonObject)
                        chosenVia = obj["via"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        onProgress(SpeedtestProgress(SpeedtestPhase.PING, 0.0, 0.0, chosenServer, chosenVia))
                    }
                },
            )
            val rawReport = Native.speedtest(VeilCore.activeService(), configStr, server.id, tune, sink)
            parseSpeedtestReport(Json.parseToJsonElement(rawReport).jsonObject)
        }
    }

    override fun cancelSpeedtest() {
        if (Native.available) Native.speedtestCancel()
    }

    override suspend fun detectCountries(
        servers: List<ProxyConfig>,
        options: TunnelOptions,
        timeoutMs: Int,
    ): Map<String, String> = withContext(Dispatchers.IO) {
        if (servers.isEmpty() || !Native.available) return@withContext emptyMap()
        VeilCore.initialize()
        val effective = options.forProbe()
        val tune = buildCoreTuneJson(effective, includeFragment = true).toString()
        val out = LinkedHashMap<String, String>(servers.size)
        for (chunk in servers.chunked(COUNTRY_CHUNK_SIZE)) {
            if (!isActive) break
            val chunkIds = ArrayList<String>(chunk.size)
            val profiles = buildJsonArray {
                for (server in chunk) {
                    val input = runCatching { server.coreInput() }.getOrNull() ?: continue
                    add(input)
                    chunkIds += server.id
                }
            }
            if (profiles.isEmpty()) continue
            val validNames = buildJsonArray { chunkIds.forEach { add(it) } }
            runCatching {
                val raw = Native.countries(
                    VeilCore.activeService(),
                    profiles.toString(),
                    validNames.toString(),
                    minOf(8, validNames.size),
                    timeoutMs,
                    tune,
                )
                val obj = Json.parseToJsonElement(raw).jsonObject
                obj.forEach { (k, v) ->
                    val code = v.jsonPrimitive.contentOrNull.orEmpty()
                    if (code.isNotEmpty()) out[k] = code
                }
            }
        }
        out
    }

    override suspend fun checkServices(
        server: ProxyConfig,
        options: TunnelOptions,
        timeoutMs: Int,
    ): Map<String, ServiceAccess> = withContext(Dispatchers.IO) {
        if (!Native.available) return@withContext emptyMap()
        VeilCore.initialize()
        val input = runCatching { server.coreInput() }.getOrNull() ?: return@withContext emptyMap()
        val configStr = if (input is JsonPrimitive) input.content else input.toString()
        val tune = buildCoreTuneJson(options.forProbe(), excludeServerId = server.id, includeFragment = true).toString()
        runCatching {
            val raw = Native.services(VeilCore.activeService(), configStr, server.id, timeoutMs, tune)
            Json.parseToJsonElement(raw).jsonObject.mapValues { (_, v) ->
                ServiceAccess.fromWire(v.jsonPrimitive.contentOrNull)
            }
        }.getOrDefault(emptyMap())
    }

    override suspend fun resolveHost(name: String): String? = withContext(Dispatchers.IO) {
        VeilCore.resolveHost(name.trim())
    }

    override suspend fun inspectRouting(server: ProxyConfig, options: TunnelOptions): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            check(Native.available) { "veil-core unavailable" }
            VeilCore.initialize()
            val config = tunnelConfig.build(server, options)
            val opts = buildJsonObject {
                put("geoDir", geoDirectory)
                put("ipv4Only", !options.ipv6)
                val chain = options.chainServer?.takeIf { it.id != server.id }
                if (chain != null) {
                    val input = chain.coreInput()
                    put("chain", buildJsonObject {
                        put("config", if (input is JsonPrimitive) input.content else input.toString())
                        put("profile", chain.id)
                    })
                }
            }.toString()
            Native.routing(config, server.id, opts)
        }
    }

    override suspend fun pingBatch(
        servers: List<ProxyConfig>,
        mode: PingMode,
        options: TunnelOptions,
        request: ProxyPingRequest?,
        timeoutMs: Int,
        concurrency: Int,
        report: (id: String, ms: Int?) -> Unit,
    ) = withContext(Dispatchers.IO) {
        if (servers.isEmpty() || !Native.available) {
            servers.forEach { report(it.id, null) }
            return@withContext
        }
        VeilCore.initialize()
        val effective = options.forProbe()
        val reported = HashSet<String>(servers.size)
        val modeCode = when (mode) {
            PingMode.TCP -> 0
            PingMode.PROXY_HEAD, PingMode.PROXY_GET -> if (request?.warm == true) 3 else 1
            PingMode.ICMP -> 2
        }
        val url = request?.let {
            it.url.substringBefore('#') + if (it.method == ProxyPingMethod.GET) "#get=1" else ""
        }.orEmpty()
        val tune = buildCoreTuneJson(effective, includeFragment = true).toString()
        val sink = NativePingSink { id, ms ->
            if (reported.add(id)) report(id, ms)
        }
        for (chunk in servers.chunked(PING_CHUNK_SIZE)) {
            if (!isActive) break
            val chunkIds = ArrayList<String>(chunk.size)
            val profiles = buildJsonArray {
                for (server in chunk) {
                    val config = try {
                        server.coreInput()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        if (reported.add(server.id)) report(server.id, null)
                        continue
                    }
                    add(config)
                    chunkIds += server.id
                }
            }
            if (profiles.isEmpty()) continue
            val names = buildJsonArray { chunkIds.forEach { add(it) } }
            runCatching {
                Native.ping(
                    VeilCore.activeService(),
                    profiles.toString(),
                    names.toString(),
                    modeCode,
                    minOf(dev.local.veil.core.normalizePingConcurrency(concurrency), chunkIds.size),
                    timeoutMs,
                    sink,
                    url,
                    tune,
                )
            }
            for (id in chunkIds) {
                if (reported.add(id)) report(id, null)
            }
        }
        if (isActive) {
            for (server in servers) {
                if (reported.add(server.id)) report(server.id, null)
            }
        }
    }

    override suspend fun disconnect() {
        VeilVpnService.stop(activity.applicationContext)
    }

    override suspend fun resume() {
        VeilVpnService.togglePause(activity.applicationContext)
    }

    override suspend fun reconnect(server: ProxyConfig, options: TunnelOptions): Result<Unit> =
        runCatching {
            val config = tunnelConfig.build(server, options)

            if (_status.value.let { it.isConnected || it.isPaused }) {
                val settings = settingsStore.load()
                VeilVpnService.reload(
                    context = activity.applicationContext,
                    configJson = config,
                    serverId = server.id,
                    serverName = server.name,
                    subscriptionUrls = options.subscriptionUrlsFor(server),
                    options = options,
                    splitMode = settings.splitMode,
                    splitPackages = settings.splitPackages,
                    bootstrapHostsJson = "{}",
                )
            } else {
                if (!options.proxyOnly && !ensurePermission()) error(tr("Разрешение на VPN не выдано", "VPN permission was not granted"))
                val settings = settingsStore.load()
                VeilVpnService.start(
                    context = activity.applicationContext,
                    configJson = config,
                    serverId = server.id,
                    serverName = server.name,
                    subscriptionUrls = options.subscriptionUrlsFor(server),
                    options = options,
                    geoDirectory = geoDirectory,
                    splitMode = settings.splitMode,
                    splitPackages = settings.splitPackages,
                    liveNotification = settings.liveNotification,
                    bootstrapHostsJson = "{}",
                )
            }
        }

    override fun clearError() {
        if (_status.value.phase == VpnPhase.ERROR) VeilVpnService.reset(activity.applicationContext)
    }

    private fun VpnStatus.withCounters(): VpnStatus =
        if (isConnected) copy(
            coreVersion = coreVersion ?: this@AndroidVpnController.coreVersion,
            uplink = upTotal(),
            downlink = downTotal(),
        ) else copy(uplink = 0, downlink = 0)

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            withContext(Dispatchers.IO) { statsStore.syncFromCore() }
            var lastUp = upTotal()
            var lastDown = downTotal()
            var lastAt = android.os.SystemClock.elapsedRealtime()
            while (isActive) {

                delay(
                    when {
                        isTelevision -> 2000
                        isLowRamAndroid -> 2000
                        else -> 1000
                    },
                )
                val up = upTotal()
                val down = downTotal()
                val now = android.os.SystemClock.elapsedRealtime()
                val seconds = ((now - lastAt) / 1000.0).coerceAtLeast(0.2)
                val upDelta = (up - lastUp).coerceAtLeast(0L)
                val downDelta = (down - lastDown).coerceAtLeast(0L)
                val upSpeed = (upDelta / seconds).toLong()
                val downSpeed = (downDelta / seconds).toLong()
                withContext(Dispatchers.IO) { statsStore.syncFromCore() }

                _status.update {
                    it.copy(
                        uplink = up,
                        downlink = down,
                        uplinkSpeed = upSpeed,
                        downlinkSpeed = downSpeed,
                    )
                }
                lastUp = up
                lastDown = down
                lastAt = now
            }
        }
    }

    private fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
        scope.launch(Dispatchers.IO) { statsStore.syncFromCore(flushNow = true) }
    }

    private suspend fun ensurePermission(): Boolean {
        val intent = VpnService.prepare(activity) ?: return true
        val deferred = CompletableDeferred<Boolean>()
        pendingPermission = deferred
        permissionLauncher.launch(intent)
        return deferred.await()
    }
}

class AndroidServerStore(context: Context) : ServerStore {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("veil", Context.MODE_PRIVATE)
    private val serversFile = java.io.File(appContext.filesDir, SERVERS_FILE_NAME)
    private val pingCacheFile = java.io.File(appContext.filesDir, PING_CACHE_FILE_NAME)
    private val serializer = ListSerializer(ProxyConfig.serializer())
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val pingJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val subscriptionStore = AndroidSubscriptionStore(context)

    override fun load(): List<ProxyConfig> {
        synchronized(fileLock) {
            if (serversFile.exists()) {
                val decoded = runCatching {
                    json.decodeFromString(serializer, serversFile.readText(Charsets.UTF_8))
                }.getOrNull()
                if (decoded != null) return decoded
            }
            val legacy = prefs.getString(KEY_SERVERS, null) ?: return emptyList()
            val decoded = runCatching {
                json.decodeFromString(serializer, legacy)
            }.getOrNull().orEmpty()
            if (writeAtomically(decoded)) {
                prefs.edit().remove(KEY_SERVERS).apply()
            }
            return decoded
        }
    }

    override fun save(servers: List<ProxyConfig>) {
        synchronized(fileLock) {
            if (writeAtomically(servers) && prefs.contains(KEY_SERVERS)) {
                prefs.edit().remove(KEY_SERVERS).apply()
            }
        }
        VeilVpnWidget.refresh(appContext)
    }

    private fun writeAtomically(servers: List<ProxyConfig>): Boolean = runCatching {
        serversFile.parentFile?.mkdirs()
        val tmp = java.io.File(serversFile.parentFile, "$SERVERS_FILE_NAME.tmp")
        tmp.writeText(json.encodeToString(serializer, servers), Charsets.UTF_8)
        if (!tmp.renameTo(serversFile)) {
            serversFile.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmp.delete()
        }
    }.isSuccess

    override val selectionChanges = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_SELECTED) trySend(loadSelectedId())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(loadSelectedId())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    override fun loadSelectedId(): String? = prefs.getString(KEY_SELECTED, null)

    override fun saveSelectedId(id: String?) {
        prefs.edit().putString(KEY_SELECTED, id).apply()
        VeilVpnWidget.refresh(appContext)
    }

    override fun loadSubscriptions(): List<Subscription> = subscriptionStore.load()

    override fun saveSubscriptions(subscriptions: List<Subscription>) =
        subscriptionStore.save(subscriptions)

    override fun loadPingCache(): PingCache? = synchronized(pingLock) {
        if (!pingCacheFile.exists()) return null
        runCatching {
            pingJson.decodeFromString(PingCache.serializer(), pingCacheFile.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    override fun savePingCache(cache: PingCache) {
        synchronized(pingLock) {
            runCatching {
                pingCacheFile.parentFile?.mkdirs()
                val tmp = java.io.File(pingCacheFile.parentFile, "$PING_CACHE_FILE_NAME.tmp")
                tmp.writeText(pingJson.encodeToString(PingCache.serializer(), cache), Charsets.UTF_8)
                if (!tmp.renameTo(pingCacheFile)) {
                    pingCacheFile.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    private companion object {
        const val KEY_SERVERS = "servers"
        const val KEY_SELECTED = "selected"
        const val SERVERS_FILE_NAME = "servers.json"
        const val PING_CACHE_FILE_NAME = "pings.json"
        val fileLock = Any()
        val pingLock = Any()
    }
}

private const val PING_CHUNK_SIZE = 128
private const val COUNTRY_CHUNK_SIZE = 64

internal class NativePingSink(private val onResult: (id: String, ms: Int?) -> Unit) {
    fun result(name: String, ms: Int, error: String?) {
        onResult(name, ms.takeIf { it > 0 })
    }
}

internal class NativeSpeedtestSink(
    private val onProgress: (phase: Int, value: Double, fraction: Double) -> Unit,
    private val onServer: (json: String) -> Unit,
) {
    fun progress(phase: Int, value: Double, fraction: Double) {
        onProgress(phase, value, fraction)
    }

    fun server(json: String) {
        onServer(json)
    }
}

class AndroidLogProvider(private val file: java.io.File) : LogProvider {
    override val path: String get() = file.absolutePath

    private val checks = java.io.File(file.path + ".probe")

    override suspend fun read(): String {
        if (Native.available) Native.flushLog()
        return tail(file)
    }

    override fun clear() {
        runCatching { file.writeText("") }
    }

    override suspend fun readChecks(): String = tail(checks)

    override fun clearChecks() {
        runCatching { checks.writeText("") }
    }

    private suspend fun tail(source: java.io.File): String = withContext(Dispatchers.IO) {
        runCatching {
            if (!source.exists()) return@runCatching ""
            val maxTailBytes = 1024L * 1024L
            val maxLines = 2000
            val raw = java.io.RandomAccessFile(source, "r").use { raf ->
                val length = raf.length()
                if (length <= 0L) return@runCatching ""
                val startOffset = (length - maxTailBytes).coerceAtLeast(0L)
                raf.seek(startOffset)
                val toRead = (length - startOffset).toInt()
                val buffer = ByteArray(toRead)
                var readTotal = 0
                while (readTotal < toRead) {
                    val read = raf.read(buffer, readTotal, toRead - readTotal)
                    if (read <= 0) break
                    readTotal += read
                }
                val decoded = String(buffer, 0, readTotal, Charsets.UTF_8)
                if (startOffset > 0L) {
                    val firstNewline = decoded.indexOf('\n')
                    if (firstNewline >= 0) decoded.substring(firstNewline + 1) else decoded
                } else {
                    decoded
                }
            }
            var end = raw.length
            if (end > 0 && raw[end - 1] == '\n') {
                end--
                if (end > 0 && raw[end - 1] == '\r') end--
            }
            var linesFound = 0
            var idx = end - 1
            while (idx >= 0) {
                if (raw[idx] == '\n') {
                    linesFound++
                    if (linesFound == maxLines) {
                        return@runCatching raw.substring(idx + 1, end)
                    }
                }
                idx--
            }
            raw.substring(0, end)
        }.getOrElse { tr("Не удалось прочитать лог: ${it.message}", "Could not read log: ${it.message}") }
    }
}

class AndroidContainer(activity: ComponentActivity) : AppContainer {
    override val sharing = dev.local.veil.sharing.AndroidInternetSharing.get(activity.applicationContext)
    override val openNotificationSettings: () -> Unit = {
        val settingsIntent = android.content.Intent(
            if (android.os.Build.VERSION.SDK_INT >= 36) "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS"
            else android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS,
        ).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, activity.packageName)
        try {
            activity.startActivity(settingsIntent)
        } catch (_: android.content.ActivityNotFoundException) {
            activity.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(android.net.Uri.parse("package:${activity.packageName}")),
            )
        }
    }

    private val geoDir = AndroidTunnelConfig.geoDirectory(activity).absolutePath
    private val logPath = AndroidTunnelConfig.logFile(activity).absolutePath

    private val appContext = activity.applicationContext
    private val androidStats = AndroidStatsStore.get(appContext)
    override val stats: StatsStore = androidStats
    override val supportsAppIconSwitch: Boolean = true
    override val supportsAppRules: Boolean get() = android.os.Build.VERSION.SDK_INT >= 29
    override fun applyAppIcon(style: dev.local.veil.core.AppIconStyle) {
        AndroidAppIconManager.apply(appContext, style)
    }

    override val store: ServerStore = AndroidServerStore(appContext)
    override val settings: SettingsStore = AndroidSettingsStore(appContext)
    override val vpn: VpnController = AndroidVpnController(activity, geoDir, logPath, settings, androidStats)

    override suspend fun checkNodeConfig(node: ProxyConfig): Result<Unit>? {
        if (!Native.available) return null
        return runCatching {
            VeilCore.initialize()
            val input = node.coreInput()
            Native.validate(if (input is JsonPrimitive) input.content else input.toString(), geoDir)
        }
    }

    override suspend fun importCoreRules(text: String): Result<ImportedCoreRules>? {
        if (!Native.available) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                VeilCore.initialize()
                val raw = Native.importRules(text)
                val obj = Json.parseToJsonElement(raw).jsonObject
                val rulesText = obj["rules"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val skipped = (obj["skipped"] as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                    .orEmpty()
                ImportedCoreRules(
                    rules = parseCoreRulesText(rulesText, prefixName = "Happ"),
                    skipped = skipped,
                    rawText = rulesText,
                )
            }
        }
    }

    override suspend fun smartCoreRules(): Result<List<RoutingRule>>? {
        if (!Native.available) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                VeilCore.initialize()
                val obj = Json.parseToJsonElement(Native.smartRules()).jsonObject
                parseSmartRulesJson(obj)
            }
        }
    }

    override suspend fun describeProfile(text: String): Result<String>? {
        if (!Native.available) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                VeilCore.initialize()
                Native.describe(text)
            }
        }
    }
    override val logs: LogProvider = AndroidLogProvider(java.io.File(logPath))
    override val transfer: TransferService = AndroidTransferService(activity.applicationContext)
    override val update: UpdateService = AndroidUpdateService(activity)
    override val geoDirectory: String = geoDir
    override val geo: GeoService = AndroidGeoService(File(geoDir))
    override val subscriptions: SubscriptionFetcher = AndroidSubscriptionFetcher(activity.applicationContext)
    override val network: NetworkMonitor = AndroidNetworkMonitor(activity)
    override val packages: PackageLister = AndroidPackageLister(activity.applicationContext)
    override val pinger: Pinger = AndroidPinger()
    override val networkCheck: NetworkCheckService = AndroidNetworkCheckService()
}
