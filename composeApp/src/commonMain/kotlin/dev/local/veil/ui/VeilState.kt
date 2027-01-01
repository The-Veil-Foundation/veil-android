package dev.local.veil.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.local.veil.core.AddInput
import dev.local.veil.core.AppSettings
import dev.local.veil.core.AutoRefreshPolicy
import dev.local.veil.core.DnsSettings
import dev.local.veil.core.GroupKind
import dev.local.veil.core.NodeAnnotation
import dev.local.veil.core.Pairing
import dev.local.veil.core.PingMode
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.ProxyPingRequest
import dev.local.veil.core.RoutingPreset
import dev.local.veil.core.RoutingRule
import dev.local.veil.core.ServerGroup
import dev.local.veil.core.ShareLink
import dev.local.veil.core.SplitMode
import dev.local.veil.core.Subscription
import dev.local.veil.core.SubscriptionPayload
import dev.local.veil.core.TransferPayload
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.newId
import dev.local.veil.platform.AppContainer
import dev.local.veil.platform.AppEntry
import dev.local.veil.platform.NetworkKind
import dev.local.veil.platform.ReceiveSession
import dev.local.veil.platform.SubscriptionFetch
import dev.local.veil.platform.SubscriptionUsage
import dev.local.veil.platform.VpnPhase
import dev.local.veil.platform.VpnStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class VeilState(
    private val container: AppContainer,
    private val scope: CoroutineScope,
) {
    val openNotificationSettings: (() -> Unit)? get() = container.openNotificationSettings
    val supportsAppRules: Boolean get() = container.supportsAppRules

    var settings by mutableStateOf(container.settings.load().migrated())
        private set
    var servers by mutableStateOf<List<ProxyConfig>>(emptyList())
        private set
    var subscriptions by mutableStateOf<List<Subscription>>(emptyList())
        private set
    var subscriptionsLoaded by mutableStateOf(false)
        private set
    var selectedId by mutableStateOf<String?>(null)
        private set

    var homeFavoritesOnly by mutableStateOf(false)
    var homeAliveOnly by mutableStateOf(false)
    var homeSelectedTags by mutableStateOf<Set<String>>(emptySet())
    var homeSelectedCountries by mutableStateOf<Set<String>>(emptySet())

    fun clearHomeFilters() {
        homeFavoritesOnly = false
        homeAliveOnly = false
        homeSelectedTags = emptySet()
        homeSelectedCountries = emptySet()
    }

    fun setCollapsedGroups(next: Set<String>) {
        if (next != settings.collapsedGroups) {
            saveSettings(settings.copy(collapsedGroups = next))
        }
    }

    private val notify: (String, BulletinKind) -> Unit = { text, kind -> showBulletin(text, kind) }
    internal val community = CommunityState(container, scope, notify, { settings }, ::saveSettings, ::applyRouting)
    internal val ping = PingState(container, scope, notify, { settings }, ::saveSettings, { servers }, { tunnelOptions() })
    internal val updates = UpdateState(container, scope, notify)
    internal val tools = CoreToolsState(container, scope, notify, { settings }, ::saveSettings, { tunnelOptions() })

    private fun syncCoreLanguage(language: dev.local.veil.core.AppLanguage) {
        val effective = if (language == dev.local.veil.core.AppLanguage.SYSTEM) systemLanguage() else language
        AppLocale.language = effective
        container.vpn.setCoreEnglish(effective != dev.local.veil.core.AppLanguage.RU)
    }

    private fun syncUserAgent(s: AppSettings) {
        container.subscriptions.userAgent = when (s.spoofPreset) {
            dev.local.veil.core.SpoofPreset.HAPP -> SubscriptionPayload.HAPP_USER_AGENT
            dev.local.veil.core.SpoofPreset.VEIL -> dev.local.veil.AppVersion.USER_AGENT
            dev.local.veil.core.SpoofPreset.CUSTOM -> s.userAgent.trim()
        }
    }

    init {
        syncCoreLanguage(settings.language)
        syncUserAgent(settings)
        scope.launch(Dispatchers.IO) {

            val loadedSettings = container.settings.load()
            val s = container.store.load()
            val subs = container.store.loadSubscriptions()
            val storedSel = container.store.loadSelectedId()
            val validStored = storedSel?.takeIf { id ->
                loadedSettings.groups.any { it.id == id } ||
                    s.firstOrNull { it.id == id }?.isPlaceholder == false
            }
            val sel = validStored ?: s.firstOrNull { !it.isPlaceholder }?.id
            val pingCache = container.store.loadPingCache()
            community.load(loadedSettings.communityLists)
            withContext(Dispatchers.Main) {
                servers = s
                subscriptions = subs
                selectedId = sel
                ping.restore(pingCache, s.mapTo(HashSet()) { it.id })
                subscriptionsLoaded = true
                container.store.selectionChanges.collect { id ->
                    if (id != null && id != selectedId) selectedId = id
                }
            }
        }
    }
    private var operationBusy by mutableStateOf(false)
    private val subscriptionRefreshJobs = mutableStateMapOf<String, Job>()
    private val backgroundRefreshJobs = HashMap<String, Job>()
    private val autoRefreshPolicy = AutoRefreshPolicy()
    val busy: Boolean get() = operationBusy || subscriptionRefreshJobs.isNotEmpty()
    private var connectJob: Job? = null
    private var switchJob: kotlinx.coroutines.Job? = null

    var checking by mutableStateOf(false)
        private set

    var checkingServer by mutableStateOf<ProxyConfig?>(null)
        private set

    var bulletin by mutableStateOf<Bulletin?>(null)
        private set
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set

    var geoAvailable by mutableStateOf(container.geo.hasAssets)
        private set
    var geoBusy by mutableStateOf(false)
        private set
    var geoProgress by mutableStateOf<dev.local.veil.platform.GeoDownloadProgress?>(null)
        private set
    var geoError by mutableStateOf<String?>(null)
        private set
    var routingError by mutableStateOf<String?>(null)
        private set
    private var routingApplyJob: Job? = null
    private var routingApplyPending = false

    fun applyRouting() {
        routingApplyPending = true
        if (routingApplyJob?.isActive == true) return
        routingApplyJob = scope.launch {
            while (routingApplyPending) {
                routingApplyPending = false
                kotlinx.coroutines.delay(400)
                switchJob?.join()
                connectJob?.join()

                kotlinx.coroutines.withTimeoutOrNull(30_000) {
                    while (container.vpn.status.value.isBusy) kotlinx.coroutines.delay(100)
                }
                if (!container.vpn.status.value.isConnected) return@launch
                val server = selected ?: return@launch
                routingError = null
                container.vpn.reconnect(server, tunnelOptions()).onFailure {
                    routingError = it.message ?: tr("Не удалось применить правила", "Could not apply rules")
                    showBulletin(routingError!!, BulletinKind.ERROR)
                }
            }
        }
    }
    var appsLoading by mutableStateOf(false)
        private set

    val activeGroup: ServerGroup?
        get() = settings.groups.firstOrNull { it.id == selectedId }

    val selected: ProxyConfig?
        get() {
            activeGroup?.representative(servers, settings.annotations)?.takeIf { !it.isPlaceholder }?.let { return it }
            return servers.firstOrNull { it.id == selectedId && !it.isPlaceholder }
                ?: servers.firstOrNull { !it.isPlaceholder }
        }

    val visibleServers: List<ProxyConfig>
        get() = servers.filter { settings.annotations[it.id]?.hidden != true }

    val orderedSubscriptions: List<Subscription>
        get() = subscriptions.filter { it.pinned } + subscriptions.filterNot { it.pinned }

    private fun tunnelOptions(logFile: String? = null): TunnelOptions =
        settings.toTunnelOptions(
            logFile = logFile,
            servers = servers,
            group = activeGroup,
            communityRules = community.communityRules(),
            geoAvailable = geoAvailable,
        )

    val coreAvailable: Boolean get() = container.vpn.coreAvailable

    var deviceId by mutableStateOf(container.subscriptions.deviceId)
        private set

    fun hwidFor(subscription: Subscription?): String? {
        val send = subscription?.sendHwid ?: settings.sendHwid
        if (!send) return null
        return subscription?.hwid?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: deviceId
    }

    fun regenerateDeviceId() {
        deviceId = container.subscriptions.regenerateDeviceId()
        showBulletin(tr("Новый ID устройства: $deviceId", "New device ID: $deviceId"), BulletinKind.SUCCESS)
    }

    fun setDeviceId(raw: String): Boolean {
        val value = container.subscriptions.setDeviceId(raw) ?: return false
        deviceId = value
        return true
    }
    val coreVersion: String? get() = container.vpn.coreVersion

    fun autoConnectOnLaunch(status: VpnStatus) {
        if (!settings.autoConnect) return
        if (selected == null) return
        if (status.phase != VpnPhase.DISCONNECTED && status.phase != VpnPhase.ERROR) return
        connect()
    }

    fun select(id: String, status: VpnStatus? = null) {
        val clickedServer = servers.firstOrNull { it.id == id }
        if (clickedServer?.isPlaceholder == true) return
        val previous = selectedId
        if (id == previous || status?.isBusy == true || switchJob?.isActive == true) return
        val switching = status?.let { it.isConnected || it.isPaused } == true
        val target = if (switching) {
            val server = settings.groups.firstOrNull { it.id == id }?.representative(servers, settings.annotations)
                ?: clickedServer
                ?: return
            if (server.isPlaceholder) return
            if (!server.isUsable) {
                showBulletin(tr("Протокол ${server.proto.displayName} недоступен", "Protocol ${server.proto.displayName} is unavailable"), BulletinKind.ERROR)
                return
            }
            server
        } else null

        selectedId = id
        container.store.saveSelectedId(id)
        if (target == null) return
        switchJob = scope.launch {
            val options = tunnelOptions()
            container.vpn.reconnect(target, options).onFailure {
                ensureActive()
                val back = servers.firstOrNull { it.id == previous }
                if (back != null && back.id != target.id) {
                    selectedId = back.id
                    container.store.saveSelectedId(back.id)
                    container.vpn.reconnect(back, options)
                    showBulletin(tr("«${target.name}» не поднялся — вернули «${back.name}»", "“${target.name}” did not come up — reverted to “${back.name}”"), BulletinKind.ERROR)
                } else {
                    showBulletin(it.message ?: tr("Не удалось переключить сервер", "Could not switch server"), BulletinKind.ERROR)
                }
            }
        }
    }

    val sharing get() = container.sharing
    val statsStore get() = container.stats
    val supportsAppIconSwitch get() = container.supportsAppIconSwitch

    var cachedWeeklyStats by mutableStateOf(dev.local.veil.core.WeeklyStats())
        private set
    var cachedLiveStats by mutableStateOf<dev.local.veil.core.CoreLiveStats?>(null)
        private set

    fun updateCachedStats(weekly: dev.local.veil.core.WeeklyStats, live: dev.local.veil.core.CoreLiveStats?) {
        cachedWeeklyStats = weekly
        cachedLiveStats = live
    }

    var packetLossResult by mutableStateOf<dev.local.veil.core.PacketLossProbeResult?>(null)
        private set
    var probingPacketLoss by mutableStateOf(false)
        private set
    private var packetLossJob: Job? = null

    fun selectAppIcon(style: dev.local.veil.core.AppIconStyle) {
        if (settings.appIcon == style) return
        saveSettings(settings.copy(appIcon = style))
        container.applyAppIcon(style)
        showBulletin(tr("Иконка обновлена", "App icon updated"), BulletinKind.SUCCESS)
    }

    fun runPacketLossProbe(server: ProxyConfig? = selected) {
        if (server == null || server.isPlaceholder) {
            showBulletin(tr("Сначала выберите сервер", "Select a server first"), BulletinKind.INFO)
            return
        }
        if (probingPacketLoss) return
        probingPacketLoss = true
        packetLossJob?.cancel()
        packetLossJob = scope.launch {
            try {
                val attempts = 5
                var received = 0
                var sumMs = 0
                val options = tunnelOptions()
                val req = ProxyPingRequest.from(settings.pingMode, settings.pingUrl, settings.pingWarm)
                    ?: ProxyPingRequest.DEFAULT
                val proxyTimeoutMs = if (req.warm) 6000 else 4000
                repeat(attempts) {
                    ensureActive()
                    val ms = if (container.vpn.coreAvailable && settings.pingMode.usesProxy) {
                        container.vpn.realPing(server, options, req, timeoutMs = proxyTimeoutMs)
                    } else if (settings.pingMode == PingMode.ICMP) {
                        container.pinger.icmp(server, timeoutMs = 3000)
                    } else {
                        container.pinger.ping(server, timeoutMs = 3000)
                    }
                    if (ms != null) {
                        received++
                        sumMs += ms
                    }
                    kotlinx.coroutines.delay(150)
                }
                packetLossResult = dev.local.veil.core.PacketLossProbeResult(
                    sent = attempts,
                    received = received,
                    avgPingMs = if (received > 0) sumMs / received else null,
                    serverName = displayName(server),
                    timestamp = currentTimeMillis(),
                )
            } finally {
                probingPacketLoss = false
            }
        }
    }

    fun saveSettings(next: AppSettings) {
        dev.local.veil.core.AppLog.event("Settings saved")
        val routingChanged = settings.routingFingerprint != next.routingFingerprint
        val languageChanged = settings.language != next.language
        settings = next
        container.settings.save(next)
        syncUserAgent(next)
        if (languageChanged) syncCoreLanguage(next.language)
        ensureGeo()
        if (routingChanged) applyRouting()
    }

    fun saveRouting(preset: RoutingPreset, rules: List<RoutingRule>, blockAds: Boolean) {
        saveSettings(settings.copy(routingPreset = preset, customRules = rules, blockAds = blockAds))
    }

    fun saveDns(dns: DnsSettings) {
        saveSettings(settings.copy(dnsSettings = dns, fakeDns = dns.fakeIpEnabled))
    }

    fun saveGeoSource(source: dev.local.veil.core.GeoAssetSource, customGeoip: String = settings.customGeoipUrl, customGeosite: String = settings.customGeositeUrl) {
        saveSettings(
            settings.copy(
                geoSource = source,
                customGeoipUrl = customGeoip,
                customGeositeUrl = customGeosite,
            ),
        )
    }

    fun moveSubscription(url: String, delta: Int) {
        val next = dev.local.veil.core.moveSubscriptionInOrder(subscriptions, url, delta)
        if (next != subscriptions) {
            subscriptions = next
            container.store.saveSubscriptions(next)
        }
    }

    fun reorderSubscriptions(orderedUrls: List<String>) {
        val next = dev.local.veil.core.reorderSubscriptions(subscriptions, orderedUrls)
        if (next != subscriptions) {
            subscriptions = next
            container.store.saveSubscriptions(next)
        }
    }

    fun saveGroups(groups: List<ServerGroup>) {
        saveSettings(settings.copy(groups = groups))
    }

    fun upsertGroup(group: ServerGroup) {
        val next = settings.groups.toMutableList()
        val index = next.indexOfFirst { it.id == group.id }
        if (index >= 0) next[index] = group else next += group
        saveGroups(next)
    }

    fun selectGroupMember(groupId: String, serverId: String) {
        if (servers.firstOrNull { it.id == serverId }?.isPlaceholder == true) return
        val group = settings.groups.firstOrNull { it.id == groupId } ?: return
        if (group.kind != GroupKind.SELECTOR) return
        upsertGroup(group.copy(selectedId = serverId))
        if (selectedId == groupId) {
            connect()
        }
    }

    fun removeGroup(id: String) {
        saveGroups(settings.groups.filterNot { it.id == id })
        if (selectedId == id) {
            val fallback = servers.firstOrNull()?.id
            selectedId = fallback
            fallback?.let { container.store.saveSelectedId(it) }
        }
    }

    fun annotationFor(serverId: String): NodeAnnotation =
        settings.annotations[serverId] ?: NodeAnnotation()

    fun displayName(server: ProxyConfig): String =
        annotationFor(server.id).nameOverride.ifBlank { server.name }

    fun toggleFavorite(serverId: String) {
        val annotation = annotationFor(serverId)
        saveAnnotation(serverId, annotation.copy(pinned = !annotation.pinned))
    }

    fun setFavoriteBulk(serverIds: Set<String>, favorite: Boolean) {
        if (serverIds.isEmpty()) return
        val updated = settings.annotations.toMutableMap()
        for (id in serverIds) {
            val next = (updated[id] ?: NodeAnnotation()).copy(pinned = favorite)
            if (next == NodeAnnotation()) updated.remove(id) else updated[id] = next
        }
        saveSettings(settings.copy(annotations = updated))
    }

    fun saveAnnotation(serverId: String, annotation: NodeAnnotation) {
        val next = settings.annotations.toMutableMap()
        if (annotation == NodeAnnotation()) next.remove(serverId) else next[serverId] = annotation
        saveSettings(settings.copy(annotations = next))
    }

    fun setHidden(serverId: String, hidden: Boolean) {
        saveAnnotation(serverId, annotationFor(serverId).copy(hidden = hidden))
    }

    fun ensureGeo() {
        if (settings.needsGeoAssets && !geoAvailable && !geoBusy && !geoAutoFailed) downloadGeo()
    }

    private var geoAutoFailed = false

    fun downloadGeo() {
        if (geoBusy) return
        geoBusy = true
        geoError = null
        geoProgress = null
        geoAutoFailed = false
        val requested = settings
        scope.launch {
            try {
            container.geo.downloadWithProgress(requested.geoSource, requested.customGeoipUrl, requested.customGeositeUrl) { progress ->
                scope.launch { geoProgress = progress }
            }
                .onSuccess {
                    geoAvailable = container.geo.hasAssets
                    applyRouting()
                }
                .onFailure { error ->
                    geoAutoFailed = true
                    geoError = error.message ?: tr("Не удалось скачать базу правил", "Could not download the rule database")
                    showBulletin(geoError!!, BulletinKind.ERROR)
                }
            } finally {
                geoBusy = false
                geoAvailable = container.geo.hasAssets
            }
        }
    }

    fun dismissBulletin(id: Long? = null) {
        if (id == null || bulletin?.id == id) bulletin = null
    }

    private var bulletinSeq = 0L

    fun showBulletin(
        text: String,
        kind: BulletinKind = BulletinKind.INFO,
        subscriptionRefresh: Boolean = false,
    ) {
        bulletin = Bulletin(++bulletinSeq, text, kind, subscriptionRefresh)
    }

    fun clearError() = container.vpn.clearError()

    fun loadApps() {
        if (apps.isNotEmpty() || appsLoading) return
        appsLoading = true
        scope.launch {
            apps = runCatching { container.packages.installedApps() }.getOrDefault(emptyList())
            appsLoading = false
        }
    }

    fun setSplitMode(mode: SplitMode) {
        saveSettings(settings.copy(splitMode = mode))
    }

    private val iconCache = androidx.collection.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(120)
    private val missingIcons = HashSet<String>()

    fun hasCachedIcon(packageName: String): Boolean =
        iconCache[packageName] != null || packageName in missingIcons

    fun cachedIcon(packageName: String): androidx.compose.ui.graphics.ImageBitmap? = iconCache[packageName]

    suspend fun appIcon(packageName: String): androidx.compose.ui.graphics.ImageBitmap? {
        iconCache[packageName]?.let { return it }
        if (packageName in missingIcons) return null
        val icon = runCatching { container.packages.icon(packageName) }.getOrNull()
        if (icon != null) iconCache.put(packageName, icon) else missingIcons.add(packageName)
        return icon
    }

    fun clearSplitPackages() {
        saveSettings(settings.copy(splitPackages = emptySet()))
    }

    private var splitSnapshot: Pair<SplitMode, Set<String>>? = null

    fun beginSplitEdit() {
        splitSnapshot = settings.splitMode to settings.splitPackages
    }

    fun finishSplitEdit() {
        val before = splitSnapshot ?: return
        splitSnapshot = null
        if (before == (settings.splitMode to settings.splitPackages)) return
        if (!container.vpn.status.value.isConnected) return
        val server = selected ?: return
        if (settings.splitMode == SplitMode.INCLUDE && settings.splitPackages.isEmpty()) {
            showBulletin(tr("Режим «Только»: выберите хотя бы одно приложение", "“Only” mode: select at least one app"), BulletinKind.ERROR)
            return
        }
        if (switchJob?.isActive == true) return
        showBulletin(tr("Применяем раздельный туннель…", "Applying split tunneling…"), BulletinKind.INFO)
        switchJob = scope.launch {
            container.vpn.reconnect(server, tunnelOptions()).onFailure {
                showBulletin(it.message ?: tr("Не удалось применить раздельный туннель", "Could not apply split tunneling"), BulletinKind.ERROR)
            }
        }
    }

    fun toggleSplitPackage(packageName: String) {
        val next = if (packageName in settings.splitPackages) {
            settings.splitPackages - packageName
        } else {
            settings.splitPackages + packageName
        }
        saveSettings(settings.copy(splitPackages = next))
    }

    suspend fun submitAdd(
        input: String,
        name: String = "",
        sendHwid: Boolean? = null,
        separateHwid: Boolean = false,
    ): String? {
        val text = input.trim()
        Pairing.parse(text)?.let {
            pendingPairing = it
            return null
        }
        return when (val kind = AddInput.classify(text)) {
            is AddInput.Kind.Subscription -> {
                operationBusy = true
                bulletin = null
                val error = fetchAndAdd(
                    url = kind.url,
                    name = name.trim(),
                    sendHwidChoice = sendHwid,
                    separateHwid = separateHwid,
                )
                operationBusy = false
                error
            }
            is AddInput.Kind.Servers -> applyBody(kind.body, source = null, usage = null)
            is AddInput.Kind.Invalid -> tr("Это не ссылка и не адрес подписки", "Not a link or subscription URL")
            AddInput.Kind.Empty -> null
        }
    }

    private val serverSaveMutex = Mutex()

    private fun saveServersAsync(snapshot: List<ProxyConfig>) {
        scope.launch(Dispatchers.IO) {
            serverSaveMutex.withLock { container.store.save(snapshot) }
        }
    }

    fun addInput(input: String) {
        val text = input.trim()

        Pairing.parse(text)?.let {
            pendingPairing = it
            return
        }
        when (val kind = AddInput.classify(text)) {
            is AddInput.Kind.Subscription -> addSubscription(kind.url)
            is AddInput.Kind.Servers -> applyBody(kind.body, source = null, usage = null)
            else -> applyBody(SubscriptionPayload.classify(text), source = null, usage = null)
        }
    }

    private fun addSubscription(url: String) {
        scope.launch {
            operationBusy = true
            bulletin = null
            fetchAndAdd(url)
            operationBusy = false
        }
    }

    private suspend fun fetchAndAdd(
        url: String,
        name: String = "",
        sendHwidChoice: Boolean? = null,
        separateHwid: Boolean = false,
    ): String? {
        val existing = subscriptions.firstOrNull { it.url == url }
        val newPlan = if (existing == null) {
            dev.local.veil.core.DeviceIds.planForNewSubscription(
                globalSendHwid = settings.sendHwid,
                defaultDeviceId = deviceId,
                sendHwidChoice = sendHwidChoice,
                separateHwid = separateHwid,
            )
        } else null
        val requestHwid = if (existing != null) hwidFor(existing) else newPlan?.requestHwid
        return container.subscriptions.fetch(url, existing?.effectiveRequestUserAgent(), requestHwid)
            .fold(
                onSuccess = { fetched ->
                    val parsed = withContext(Dispatchers.Default) { SubscriptionPayload.classify(fetched.body) }
                    applyBody(
                        parsed,
                        source = url,
                        usage = fetched.usage,
                        fetched = fetched,
                        name = name,
                        newHwidPlan = newPlan,
                    )
                },
                onFailure = {
                    val message = it.message ?: tr("Не удалось скачать подписку", "Could not download the subscription")
                    showBulletin(message, BulletinKind.ERROR)
                    message
                },
            )
    }

    fun updateSubscription(url: String, transform: (Subscription) -> Subscription) {
        subscriptions = subscriptions.map { if (it.url == url) transform(it) else it }
        container.store.saveSubscriptions(subscriptions)
    }

    fun duplicateToManual(server: ProxyConfig) {
        val copy = server.copy(id = newId(), source = null, name = server.name + tr(" (копия)", " (copy)"))
        servers = servers + copy
        saveServersAsync(servers)
        showBulletin(tr("Копия добавлена во «Вручную»", "Copy added to Manual"), BulletinKind.SUCCESS)
    }

    sealed interface NodeCheck {
        data object Ok : NodeCheck

        data class Failed(val message: String) : NodeCheck

        data object Unavailable : NodeCheck
    }

    suspend fun checkNode(node: ProxyConfig): NodeCheck {
        dev.local.veil.core.NodeRepresentation.missingCredential(node)?.let { (ru, en) ->
            return NodeCheck.Failed(tr(ru, en))
        }
        val result = withContext(Dispatchers.Default) { container.checkNodeConfig(node) } ?: return NodeCheck.Unavailable
        return result.fold(
            onSuccess = { NodeCheck.Ok },
            onFailure = { NodeCheck.Failed(it.message ?: it.toString()) },
        )
    }

    fun replaceServer(node: ProxyConfig) {
        servers = servers.map { if (it.id == node.id) node else it }
        saveServersAsync(servers)
    }

    val isTv: Boolean = container.transfer.isTelevision

    var pendingPairing by mutableStateOf<String?>(null)
        private set

    fun dismissTransfer() {
        pendingPairing = null
    }

    sealed interface TransferProgress {
        data class Sending(val subscriptions: Int, val servers: Int) : TransferProgress
        data class Receiving(val done: Int, val total: Int) : TransferProgress
        data class Finished(val ok: Boolean, val title: String, val message: String) : TransferProgress
    }

    var transferProgress by mutableStateOf<TransferProgress?>(null)
        private set

    fun closeTransferProgress() {
        if (transferProgress is TransferProgress.Finished) transferProgress = null
    }

    fun startReceiving(): ReceiveSession? = container.transfer.startReceiving { receiveTransfer(it) }

    fun receiveTransfer(payload: TransferPayload) {
        scope.launch {
            operationBusy = true
            bulletin = null
            val before = servers.size
            val urls = payload.subscriptions.filter { it.startsWith("http://") || it.startsWith("https://") }
            transferProgress = TransferProgress.Receiving(done = 0, total = urls.size)
            var failed = 0
            urls.forEachIndexed { index, url ->
                if (fetchAndAdd(url) != null) failed++
                transferProgress = TransferProgress.Receiving(done = index + 1, total = urls.size)
            }
            if (payload.servers.isNotEmpty()) {
                applyBody(
                    SubscriptionPayload.classify(payload.servers.joinToString("\n")),
                    source = null,
                    usage = null,
                )
            }
            operationBusy = false
            val added = servers.size - before
            transferProgress = TransferProgress.Finished(
                ok = failed < urls.size || added > 0,
                title = tr("Подписки получены", "Subscriptions received"),
                message = tr("Подписок: ${urls.size - failed}, новых серверов: $added.", "Subscriptions: ${urls.size - failed}, new servers: $added.") +
                    if (failed > 0) tr(" Не загрузилось: $failed — обновите их позже.", " Failed to load: $failed — refresh them later.") else "",
            )
        }
    }

    fun confirmTransfer(subscriptionUrls: Set<String>, manualServers: Boolean) {
        val address = pendingPairing ?: return
        pendingPairing = null
        val payload = TransferPayload(
            subscriptions = subscriptions.map { it.url }.filter { it in subscriptionUrls },
            servers = if (manualServers) servers.filter { it.source == null }.mapNotNull { ShareLink.encode(it) } else emptyList(),
        )
        if (payload.isEmpty) {
            showBulletin(tr("Нечего отправлять: добавьте подписку или сервер", "Nothing to send: add a subscription or server"), BulletinKind.ERROR)
            return
        }
        scope.launch {
            operationBusy = true
            transferProgress = TransferProgress.Sending(payload.subscriptions.size, payload.servers.size)
            container.transfer.send(address, payload)
                .onSuccess {
                    transferProgress = TransferProgress.Finished(
                        ok = true,
                        title = tr("Отправлено", "Sent"),
                        message = tr(
                            "Подписок: ${payload.subscriptions.size}, серверов: ${payload.servers.size}. Приставка сейчас их загрузит — посмотрите на телевизор.",
                            "Subscriptions: ${payload.subscriptions.size}, servers: ${payload.servers.size}. The TV box is loading them now — check the TV.",
                        ),
                    )
                }
                .onFailure {
                    transferProgress = TransferProgress.Finished(
                        ok = false,
                        title = tr("Не удалось отправить", "Could not send"),
                        message = it.message ?: tr("Проверьте, что телефон и приставка в одной сети Wi-Fi.", "Make sure the phone and the TV box are on the same Wi-Fi."),
                    )
                }
            operationBusy = false
        }
    }

    fun linkFor(server: ProxyConfig): String? = ShareLink.encode(server)

    fun exportLinks(serverIds: Set<String>): Pair<String, Int> {
        val exported = servers
            .asSequence()
            .filter { it.id in serverIds && !it.isPlaceholder }
            .mapNotNull { server -> ShareLink.encode(server) ?: server.rawConfigJson?.trim()?.takeIf { it.isNotEmpty() } }
            .toList()
        return exported.joinToString("\n") to exported.size
    }

    fun share(text: String) = container.transfer.shareText(text)

    fun refreshDueSubscriptions(network: NetworkKind = container.network.network.value) {
        if (!subscriptionsLoaded) return
        val inFlight = subscriptionRefreshJobs.keys + backgroundRefreshJobs.keys
        val due = autoRefreshPolicy.dueSubscriptions(
            subscriptions = subscriptions,
            intervalHours = settings.autoRefreshHours,
            wifiOnly = settings.autoRefreshWifiOnly,
            network = network,
            nowMs = currentTimeMillis(),
            inFlightUrls = inFlight,
        )
        due.forEach { refreshSubscriptionQuiet(it) }
    }

    fun onNetworkChanged(previous: NetworkKind?, current: NetworkKind) {
        if (current == NetworkKind.WIFI_OR_UNMETERED && previous != NetworkKind.WIFI_OR_UNMETERED) {
            autoRefreshPolicy.clearCooldowns()
        }
        refreshDueSubscriptions(current)
    }

    fun onVpnConnected() {
        autoRefreshPolicy.clearCooldowns()
        refreshDueSubscriptions()
    }

    private fun refreshSubscriptionQuiet(subscription: Subscription) {
        val url = subscription.url
        if (url in subscriptionRefreshJobs || url in backgroundRefreshJobs || subscriptions.none { it.url == url }) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                val result = container.subscriptions.fetch(
                    url = url,
                    userAgent = subscription.effectiveRequestUserAgent(),
                    hwid = hwidFor(subscription),
                    background = true,
                )
                ensureActive()
                result
                    .onSuccess { fetched ->
                        val parsed = withContext(Dispatchers.Default) { SubscriptionPayload.classify(fetched.body) }
                        val failure = applyBody(
                            parsed,
                            source = url,
                            replaceSource = true,
                            usage = fetched.usage,
                            fetched = fetched,
                            silent = true,
                        )
                        if (failure == null) {
                            autoRefreshPolicy.recordSuccess(url)
                        } else {
                            autoRefreshPolicy.recordFailure(url, currentTimeMillis())
                            dev.local.veil.core.AppLog.event("Auto-refresh parse failed: $failure")
                        }
                    }
                    .onFailure {
                        autoRefreshPolicy.recordFailure(url, currentTimeMillis())
                        dev.local.veil.core.AppLog.event("Auto-refresh skipped (${it.message ?: it::class.simpleName})")
                    }
            } finally {
                if (backgroundRefreshJobs[url] === coroutineContext[Job]) {
                    backgroundRefreshJobs.remove(url)
                }
            }
        }
        backgroundRefreshJobs[url] = job
        job.start()
    }

    fun createAutoGroupForSource(subscription: Subscription?, manualNodes: List<ProxyConfig>) {
        val group = if (subscription != null) {
            dev.local.veil.core.ServerGroup(
                name = subscription.displayName,
                kind = GroupKind.URLTEST,
                query = dev.local.veil.core.GroupQuery(sourceIds = listOf(subscription.url)),
            )
        } else {
            if (manualNodes.isEmpty()) return
            dev.local.veil.core.ServerGroup(
                name = tr("Вручную", "Manual"),
                kind = GroupKind.URLTEST,
                memberIds = manualNodes.map { it.id },
            )
        }
        upsertGroup(group)
        showBulletin(
            tr("Автогруппа «${group.name}» создана", "Fastest-node group “${group.name}” created"),
            BulletinKind.SUCCESS,
        )
    }

    fun isSubscriptionRefreshing(url: String): Boolean = url in subscriptionRefreshJobs

    fun refreshSubscription(subscription: Subscription) {
        val url = subscription.url
        if (url in subscriptionRefreshJobs || subscriptions.none { it.url == url }) return
        backgroundRefreshJobs.remove(url)?.cancel()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            bulletin = null
            try {
                val result = container.subscriptions.fetch(
                    url = url,
                    userAgent = subscription.effectiveRequestUserAgent(),
                    hwid = hwidFor(subscription),
                    background = false,
                )
                ensureActive()
                result
                    .onSuccess { fetched ->
                        val parsed = withContext(Dispatchers.Default) { SubscriptionPayload.classify(fetched.body) }
                        val failure = applyBody(
                            parsed,
                            source = url,
                            replaceSource = true,
                            usage = fetched.usage,
                            fetched = fetched,
                        )
                        if (failure == null) autoRefreshPolicy.recordSuccess(url)
                    }
                    .onFailure {
                        showBulletin(
                            it.message ?: tr("Подписка недоступна", "Subscription unavailable"),
                            BulletinKind.ERROR,
                            subscriptionRefresh = true,
                        )
                    }
            } finally {
                if (subscriptionRefreshJobs[url] === coroutineContext[Job]) {
                    subscriptionRefreshJobs.remove(url)
                }
            }
        }
        subscriptionRefreshJobs[url] = job
        job.start()
    }

    fun refreshAll() {
        subscriptions.forEach { refreshSubscription(it) }
    }

    fun removeSubscription(subscription: Subscription) {
        val url = subscription.url
        val status = container.vpn.status.value
        val selectedProfileUsesSubscription = selected?.source == url || activeGroup?.let { group ->
            group.source == url || (group.kind == GroupKind.URLTEST && group.members(servers, settings.annotations).any { it.source == url })
        } == true
        val pendingConnection = connectJob?.isActive == true || switchJob?.isActive == true
        val disconnect = url in status.profileSubscriptionUrls ||
            (selectedProfileUsesSubscription && (pendingConnection || status.isBusy))

        subscriptionRefreshJobs.remove(url)?.cancel()
        backgroundRefreshJobs.remove(url)?.cancel()
        autoRefreshPolicy.recordSuccess(url)
        saveSettings(
            settings.copy(
                groups = settings.groups.filterNot { it.source == url },
                collapsedGroups = settings.collapsedGroups - url,
            ),
        )
        servers = servers.filterNot { it.source == url }
        subscriptions = subscriptions.filterNot { it.url == url }
        ping.prune(servers.mapTo(HashSet()) { it.id })
        saveServersAsync(servers)
        container.store.saveSubscriptions(subscriptions)
        if (servers.none { it.id == selectedId && !it.isPlaceholder } && activeGroup?.representative(servers, settings.annotations) == null) {
            selectedId = servers.firstOrNull { !it.isPlaceholder }?.id
            container.store.saveSelectedId(selectedId)
        }
        if (disconnect) {
            connectJob?.cancel()
            switchJob?.cancel()
            routingApplyPending = false
            routingApplyJob?.cancel()
            scope.launch { container.vpn.disconnect() }
        }
    }

    private fun applyBody(
        body: SubscriptionPayload.Body,
        source: String?,
        replaceSource: Boolean = false,
        usage: SubscriptionUsage? = null,
        fetched: SubscriptionFetch? = null,
        name: String = "",
        newHwidPlan: dev.local.veil.core.DeviceIds.SubscriptionPlan? = null,
        silent: Boolean = false,
    ): String? {
        if (body is SubscriptionPayload.Body.Failure) {
            if (!silent) showBulletin(body.message, BulletinKind.ERROR, subscriptionRefresh = replaceSource)
            return body.message
        }
        body as SubscriptionPayload.Body.Ok

        val next = dev.local.veil.core.mergeImportedNodes(servers, body.nodes, source, replaceSource)
        val previousIds = servers.mapTo(HashSet()) { it.id }
        val added = next.count { it.id !in previousIds }

        servers = next
        ping.prune(next.mapTo(HashSet()) { it.id })
        saveServersAsync(next)
        if (body.format == SubscriptionPayload.Format.MIHOMO || (replaceSource && source != null)) {
            saveSettings(settings.copy(groups = dev.local.veil.core.mergeImportedGroups(
                settings.groups, body.groups, source, body.nodes, next,
            )))
        }

        if (source != null) {
            val existing = subscriptions.firstOrNull { it.url == source }
            fun clean(value: String?): String? =
                value?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("base64:", ignoreCase = true) }
            val base0 = existing ?: Subscription(
                url = source,
                sendHwid = newHwidPlan?.storedSendHwid,
                hwid = newHwidPlan?.storedHwid.orEmpty(),
            )
            val entry = base0.copy(
                url = source,
                title = clean(fetched?.title)
                    ?: clean(existing?.title)
                    ?: source.substringAfter("://").substringBefore('/'),
                lastFetched = currentTimeMillis(),
                nodeCount = next.count { it.source == source },
                usedBytes = (usage?.used ?: existing?.usedBytes ?: 0L).takeIf { it > 0 } ?: 0L,
                totalBytes = usage?.total ?: existing?.totalBytes ?: 0L,
                expireAt = usage?.expireAt?.takeIf { it > 0 } ?: existing?.expireAt ?: 0L,
                description = clean(fetched?.description)
                    ?: clean(existing?.description).orEmpty(),
                supportUrl = fetched?.supportUrl?.takeIf { it.isNotBlank() }
                    ?: existing?.supportUrl.orEmpty(),
                webUrl = fetched?.webUrl?.takeIf { it.isNotBlank() }
                    ?: existing?.webUrl.orEmpty(),
                name = name.ifBlank { existing?.name.orEmpty() },
                lastFormat = body.format.label,
                skipped = body.skipped,
            )

            subscriptions = if (existing != null) {
                subscriptions.map { if (it.url == source) entry else it }
            } else {
                subscriptions + entry
            }
            container.store.saveSubscriptions(subscriptions)
            if (existing == null && settings.homeSourceKey != dev.local.veil.core.SOURCE_FILTER_ALL) {
                saveSettings(settings.copy(homeSourceKey = source))
            }
        }

        if (next.none { it.id == selectedId && !it.isPlaceholder } && activeGroup?.representative(next, settings.annotations) == null) {
            selectedId = next.firstOrNull { !it.isPlaceholder }?.id
            container.store.saveSelectedId(selectedId)
        }

        if (!silent) {
            showBulletin(when {
                added > 0 -> buildString {
                    append(body.format.label).append(": +").append(added)
                    if (body.skipped.isNotEmpty()) append(" (").append(body.skipped.first()).append(')')
                }
                source != null -> {
                    val count = next.count { it.source == source }
                    tr("Подписка обновлена: ${formatServerCount(count)}", "Subscription refreshed: ${formatServerCount(count)}")
                }
                else -> tr("Новых серверов нет — эти уже добавлены", "No new servers — these are already added")
            }, if (source != null) BulletinKind.SUCCESS else BulletinKind.INFO, subscriptionRefresh = replaceSource)
        }
        if (!replaceSource) operationBusy = false
        return null
    }

    fun toggleTunnel(status: VpnStatus) {
        when (status.phase) {
            VpnPhase.CONNECTED -> scope.launch { container.vpn.disconnect() }
            VpnPhase.PAUSED -> connect()
            VpnPhase.CONNECTING -> if (status.reconnecting) scope.launch { container.vpn.disconnect() }
            VpnPhase.DISCONNECTED, VpnPhase.ERROR -> connect()
        }
    }

    private fun connect() {
        dev.local.veil.core.AppLog.event("Connection requested")
        if (connectJob?.isActive == true) return
        val server = selected
        if (server == null || server.isPlaceholder) {
            showBulletin(
                if (servers.isEmpty()) tr("Сначала добавьте сервер", "Add a server first")
                else tr("Нет доступных серверов для подключения", "No connectable servers available"),
                BulletinKind.ERROR,
            )
            return
        }
        if (!server.isUsable) {
            showBulletin(tr("Протокол ${server.proto.displayName} недоступен", "Protocol ${server.proto.displayName} is unavailable"), BulletinKind.ERROR)
            return
        }
        if (!coreAvailable) {
            showBulletin(tr("veil-core недоступно в этой сборке", "veil-core is unavailable in this build"), BulletinKind.ERROR)
            return
        }
        if (settings.splitMode == SplitMode.INCLUDE && settings.splitPackages.isEmpty()) {
            showBulletin(tr("Режим «Только»: выберите приложения в разделе «Раздельный туннель»", "“Only” mode: choose apps in “Split tunneling”"), BulletinKind.ERROR)
            return
        }
        bulletin = null
        connectJob = scope.launch {
            val options = tunnelOptions()

            val target = server
            container.vpn.connect(target, options).onFailure {
                ensureActive()
                showBulletin(it.message ?: tr("Не удалось подключиться", "Could not connect"), BulletinKind.ERROR)
            }
        }
    }

    fun checkConnection() {
        val server = selected
        if (server == null || server.isPlaceholder) {
            showBulletin(tr("Сначала выберите сервер", "Select a server first"), BulletinKind.ERROR)
            return
        }
        val mode = settings.pingMode
        val url = settings.pingUrl
        val warm = settings.pingWarm
        val request = ProxyPingRequest.from(mode, url, warm) ?: ProxyPingRequest.DEFAULT
        scope.launch {
            checking = true
            checkingServer = server
            val tcp: Int?
            val real: Int?
            try {
                val options = tunnelOptions()
                if (container.vpn.coreAvailable) {
                    var tcpResult: Int? = null
                    container.vpn.pingBatch(listOf(server), PingMode.TCP, options, timeoutMs = 4000) { _, ms -> tcpResult = ms }
                    tcp = tcpResult
                    real = container.vpn.realPing(server, options, request, timeoutMs = if (request.warm) 7500 else 6000)
                } else {
                    tcp = withContext(Dispatchers.IO) { container.pinger.ping(server, timeoutMs = 4000) }
                    real = null
                }
            } finally {
                checking = false
                checkingServer = null
            }
            when {
                real != null -> {
                    if (mode.usesProxy && settings.pingMode == mode && settings.pingUrl == url && settings.pingWarm == warm) {
                        ping.record(server.id, real)
                    }
                    val tcpPart = tcp?.let { tr(" (TCP $it мс)", " (TCP $it ms)") }.orEmpty()
                    showBulletin(
                        tr(
                            "«${server.name}» отвечает: Proxy ${request.method} $real мс$tcpPart",
                            "“${server.name}” responds: Proxy ${request.method} $real ms$tcpPart",
                        ),
                        BulletinKind.SUCCESS,
                    )
                }
                tcp != null -> {
                    if (settings.pingMode == PingMode.TCP) ping.record(server.id, tcp)
                    val note = if (container.vpn.coreAvailable) {
                        tr("порт открыт ($tcp мс), но через сервер трафик не идёт", "port is open ($tcp ms), but traffic does not pass through the server")
                    } else {
                        tr("порт открыт (TCP $tcp мс)", "port open (TCP $tcp ms)")
                    }
                    showBulletin("«${server.name}»: $note", if (container.vpn.coreAvailable) BulletinKind.ERROR else BulletinKind.SUCCESS)
                }
                else -> showBulletin(tr("«${server.name}» не отвечает", "“${server.name}” is not responding"), BulletinKind.ERROR)
            }
        }
    }

    fun removeServer(id: String) {
        removeServers(setOf(id))
    }

    fun removeServers(ids: Set<String>) {
        if (ids.isEmpty()) return
        val next = servers.filterNot { it.id in ids }
        if (next.size == servers.size) return
        servers = next
        ping.prune(next.mapTo(HashSet()) { it.id })
        saveServersAsync(next)
        if (selectedId != null && selectedId in ids) {
            selectedId = next.firstOrNull { !it.isPlaceholder }?.id
            container.store.saveSelectedId(selectedId)
        }
    }
}

enum class BulletinKind { INFO, SUCCESS, ERROR }

data class Bulletin(
    val id: Long,
    val text: String,
    val kind: BulletinKind,
    val subscriptionRefresh: Boolean = false,
)

expect fun currentTimeMillis(): Long

expect fun currentTimezoneOffsetMillis(nowMillis: Long = currentTimeMillis()): Long
