package dev.local.veil.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.local.veil.core.AppSettings
import dev.local.veil.core.IpInfoResult
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ServiceAccess
import dev.local.veil.core.ServiceProbeItem
import dev.local.veil.core.SpeedtestProgress
import dev.local.veil.core.SpeedtestReport
import dev.local.veil.core.TunnelOptions
import dev.local.veil.platform.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

internal class CoreToolsState(
    private val container: AppContainer,
    private val scope: CoroutineScope,
    private val notify: (String, BulletinKind) -> Unit,
    private val settings: () -> AppSettings,
    private val saveSettings: (AppSettings) -> Unit,
    private val tunnelOptions: () -> TunnelOptions,
) {
    // Speedtest
    var speedtestServer by mutableStateOf<ProxyConfig?>(null)
        private set
    var speedtestRunning by mutableStateOf(false)
        private set
    var speedtestProgress by mutableStateOf<SpeedtestProgress?>(null)
        private set
    var speedtestReport by mutableStateOf<SpeedtestReport?>(null)
        private set
    var speedtestError by mutableStateOf<String?>(null)
        private set
    private var speedtestJob: Job? = null

    // Service availability (ChatGPT / Claude / Gemini)
    var servicesServer by mutableStateOf<ProxyConfig?>(null)
        private set
    var servicesLoading by mutableStateOf(false)
        private set
    var servicesResult by mutableStateOf<Map<String, ServiceAccess>?>(null)
        private set
    private var servicesJob: Job? = null

    // IP Info & combined Service Checker
    var ipInfo by mutableStateOf<IpInfoResult?>(null)
        private set
    var ipInfoLoading by mutableStateOf(false)
        private set
    var ipInfoError by mutableStateOf<String?>(null)
        private set
    var serviceChecks by mutableStateOf<List<ServiceProbeItem>>(emptyList())
        private set
    var serviceChecksLoading by mutableStateOf(false)
        private set
    private var ipServicesJob: Job? = null

    // Country detection
    var countriesBusy by mutableStateOf(false)
        private set
    val detectedCountries = mutableStateMapOf<String, String>()
    private var countriesJob: Job? = null

    // Routing inspection
    var routingInspection by mutableStateOf<String?>(null)
        private set
    var routingInspectBusy by mutableStateOf(false)
        private set

    // Active tunnel DNS resolve
    var resolveDialogOpen by mutableStateOf(false)
        private set
    var resolveBusy by mutableStateOf(false)
        private set
    var resolveIp by mutableStateOf<String?>(null)
        private set
    var resolveError by mutableStateOf<String?>(null)
        private set

    fun startSpeedtest(server: ProxyConfig) {
        if (!container.vpn.coreAvailable) {
            notify(tr("Тест скорости требует veil-core", "Speedtest requires veil-core"), BulletinKind.ERROR)
            return
        }
        cancelSpeedtest()
        speedtestServer = server
        speedtestRunning = true
        speedtestProgress = null
        speedtestReport = null
        speedtestError = null
        val options = tunnelOptions()
        speedtestJob = scope.launch {
            container.vpn.runSpeedtest(server, options) { progress ->
                scope.launch { speedtestProgress = progress }
            }.onSuccess { report ->
                speedtestReport = report
                speedtestRunning = false
            }.onFailure { err ->
                speedtestError = err.message ?: tr("Тест скорости не удался", "Speedtest failed")
                speedtestRunning = false
            }
        }
    }

    fun cancelSpeedtest() {
        container.vpn.cancelSpeedtest()
        speedtestJob?.cancel()
        speedtestJob = null
        speedtestRunning = false
    }

    fun dismissSpeedtest() {
        cancelSpeedtest()
        speedtestServer = null
        speedtestProgress = null
        speedtestReport = null
        speedtestError = null
    }

    fun checkServices(server: ProxyConfig) {
        if (!container.vpn.coreAvailable) {
            notify(tr("Проверка сервисов требует veil-core", "Service check requires veil-core"), BulletinKind.ERROR)
            return
        }
        servicesJob?.cancel()
        servicesServer = server
        servicesLoading = true
        servicesResult = null
        val options = tunnelOptions()
        servicesJob = scope.launch {
            val res = container.vpn.checkServices(server, options)
            servicesResult = res
            servicesLoading = false
        }
    }

    fun dismissServices() {
        servicesJob?.cancel()
        servicesJob = null
        servicesServer = null
        servicesLoading = false
        servicesResult = null
    }

    fun refreshIpAndServices(server: ProxyConfig?) {
        ipServicesJob?.cancel()
        ipInfoLoading = true
        ipInfoError = null
        serviceChecksLoading = true
        val options = tunnelOptions()
        ipServicesJob = scope.launch {
            val ipDeferred = async { container.networkCheck.fetchIpInfo() }
            val aiDeferred = async {
                if (server != null && container.vpn.coreAvailable) {
                    runCatching { container.vpn.checkServices(server, options) }.getOrDefault(emptyMap())
                } else {
                    emptyMap()
                }
            }
            val popularDeferred = async {
                runCatching { container.networkCheck.checkPopularServices() }.getOrDefault(emptyList())
            }

            ipDeferred.await()
                .onSuccess {
                    ipInfo = it
                    ipInfoError = null
                }
                .onFailure {
                    ipInfoError = it.message ?: tr("Не удалось определить IP", "Could not detect IP")
                }
            ipInfoLoading = false

            val aiItems = aiDeferred.await().entries.map { (key, access) ->
                val displayName = when (key.lowercase()) {
                    "chatgpt", "openai" -> "ChatGPT"
                    "claude" -> "Claude"
                    "gemini" -> "Gemini"
                    else -> key.replaceFirstChar { it.uppercase() }
                }
                ServiceProbeItem(id = key.lowercase(), name = displayName, access = access)
            }
            val popular = popularDeferred.await()
            serviceChecks = aiItems + popular
            serviceChecksLoading = false
        }
    }

    fun detectCountries(servers: List<ProxyConfig>) {
        if (!container.vpn.coreAvailable) {
            notify(tr("Определение стран требует veil-core", "Country detection requires veil-core"), BulletinKind.ERROR)
            return
        }
        if (servers.isEmpty()) {
            notify(tr("Нет серверов для проверки", "No servers to check"), BulletinKind.INFO)
            return
        }
        if (countriesBusy) return
        countriesBusy = true
        val options = tunnelOptions()
        countriesJob = scope.launch {
            try {
                val found = container.vpn.detectCountries(servers, options)
                found.forEach { (id, code) -> detectedCountries[id] = code }
                notify(
                    tr("Определены страны: ${found.size} из ${servers.size}", "Detected countries: ${found.size} of ${servers.size}"),
                    if (found.isNotEmpty()) BulletinKind.SUCCESS else BulletinKind.INFO,
                )
            } finally {
                countriesBusy = false
            }
        }
    }

    fun inspectRouting(server: ProxyConfig) {
        if (!container.vpn.coreAvailable) {
            notify(tr("Инспектор требует veil-core", "Inspector requires veil-core"), BulletinKind.ERROR)
            return
        }
        if (routingInspectBusy) return
        routingInspectBusy = true
        val options = tunnelOptions()
        scope.launch {
            try {
                container.vpn.inspectRouting(server, options)
                    .onSuccess { routingInspection = it }
                    .onFailure {
                        notify(it.message ?: tr("Не удалось проверить маршрутизацию", "Routing inspection failed"), BulletinKind.ERROR)
                    }
            } finally {
                routingInspectBusy = false
            }
        }
    }

    fun dismissRoutingInspection() {
        routingInspection = null
    }

    fun openResolveDialog() {
        resolveIp = null
        resolveError = null
        resolveDialogOpen = true
    }

    fun dismissResolveDialog() {
        resolveDialogOpen = false
        resolveBusy = false
        resolveIp = null
        resolveError = null
    }

    fun resolveHost(host: String) {
        val clean = host.trim()
        if (clean.isEmpty()) return
        resolveBusy = true
        resolveIp = null
        resolveError = null
        scope.launch {
            try {
                val ip = container.vpn.resolveHost(clean)
                if (ip != null) {
                    resolveIp = ip
                } else {
                    resolveError = tr(
                        "Не удалось разрешить домен. Проверьте, что туннель активен.",
                        "Could not resolve hostname. Check that the tunnel is active.",
                    )
                }
            } finally {
                resolveBusy = false
            }
        }
    }

    fun importHappRules(raw: String, onDone: () -> Unit = {}) {
        val text = raw.trim()
        if (text.isEmpty()) return
        scope.launch {
            val result = container.importCoreRules(text)
            if (result == null) {
                notify(tr("Импорт правил требует veil-core", "Rule import requires veil-core"), BulletinKind.ERROR)
                return@launch
            }
            result.onSuccess { imported ->
                if (imported.rules.isEmpty()) {
                    notify(tr("В профиле не найдено правил", "No rules found in profile"), BulletinKind.ERROR)
                    return@onSuccess
                }
                val cur = settings()
                saveSettings(cur.copy(customRules = cur.customRules + imported.rules))
                val msg = if (imported.skipped.isEmpty()) {
                    tr("Импортировано правил: ${imported.rules.size}", "Imported rules: ${imported.rules.size}")
                } else {
                    tr(
                        "Импортировано правил: ${imported.rules.size} (пропущено записей: ${imported.skipped.size})",
                        "Imported rules: ${imported.rules.size} (skipped entries: ${imported.skipped.size})",
                    )
                }
                notify(msg, BulletinKind.SUCCESS)
                onDone()
            }.onFailure { err ->
                notify(err.message ?: tr("Не удалось импортировать правила", "Could not import rules"), BulletinKind.ERROR)
            }
        }
    }

    fun importSmartRules() {
        scope.launch {
            val result = container.smartCoreRules()
            if (result == null) {
                notify(tr("Умные правила требуют veil-core", "Smart rules require veil-core"), BulletinKind.ERROR)
                return@launch
            }
            result.onSuccess { rules ->
                if (rules.isEmpty()) {
                    notify(tr("Список умных правил пуст", "Smart rules list is empty"), BulletinKind.INFO)
                    return@onSuccess
                }
                val cur = settings()
                saveSettings(cur.copy(customRules = cur.customRules + rules))
                notify(tr("Добавлено умных правил: ${rules.size}", "Added smart rules: ${rules.size}"), BulletinKind.SUCCESS)
            }.onFailure { err ->
                notify(err.message ?: tr("Не удалось загрузить умные правила", "Could not load smart rules"), BulletinKind.ERROR)
            }
        }
    }
}
