package dev.local.veil.platform

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import dev.local.veil.R
import dev.local.veil.controls.VeilVpnWidget
import dev.local.veil.core.ProxyConfig
import dev.local.veil.core.SplitMode
import dev.local.veil.core.TunnelOptions
import dev.local.veil.core.TunAddress
import dev.local.veil.core.coreInput
import dev.local.veil.ui.AppLocale
import dev.local.veil.ui.systemLanguage
import dev.local.veil.ui.tr
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class VeilVpnService : VpnService() {

    companion object {
        private const val ACTION_FAVORITE = "dev.local.veil.FAVORITE"
        private const val EXTRA_FAVORITE = "favorite"
        private const val ACTION_CONNECT_SELECTED = "dev.local.veil.CONNECT_SELECTED"
        const val ACTION_START = "dev.local.veil.START"
        const val ACTION_STOP = "dev.local.veil.STOP"
        const val ACTION_RELOAD = "dev.local.veil.RELOAD"
        const val ACTION_PAUSE = "dev.local.veil.PAUSE"
        const val ACTION_UPDATE_NOTIFICATION = "dev.local.veil.UPDATE_NOTIFICATION"
        const val ACTION_DISMISS_NOTIFICATION = "dev.local.veil.DISMISS_NOTIFICATION"
        const val EXTRA_CONFIG = "config"
        const val EXTRA_MTU = "mtu"
        const val EXTRA_IPV6 = "ipv6"
        const val EXTRA_DNS = "dns"
        const val EXTRA_GEO = "geo"
        const val EXTRA_SERVER = "server"
        private const val EXTRA_SUBSCRIPTION_URLS = "subscription_urls"
        const val EXTRA_SPLIT_MODE = "split_mode"
        const val EXTRA_SPLIT_PACKAGES = "split_packages"
        const val EXTRA_LIVE_NOTIFICATION = "live_notification"
        const val EXTRA_FAKE_DNS = "fake_dns"
        const val EXTRA_TCP_STACK = "tcp_stack"
        const val EXTRA_SERVER_DNS = "server_dns"
        const val EXTRA_PROXY_ONLY = "proxy_only"
        const val EXTRA_PROXY_PORT = "proxy_port"
        const val EXTRA_RANDOM_LOCAL_PORT = "random_local_port"
        const val EXTRA_AUTO_RECONNECT = "auto_reconnect"
        const val EXTRA_KEEPALIVE = "keepalive"
        const val EXTRA_BACKGROUND = "background"
        const val EXTRA_PROXY_HOSTS = "proxy_hosts"
        const val EXTRA_CHAIN_CONFIG = "chain_config"
        const val EXTRA_CHAIN_PROFILE = "chain_profile"
        const val EXTRA_BOOTSTRAP_HOSTS = "bootstrap_hosts"

        private val _status = MutableStateFlow(VpnStatus())
        val status: StateFlow<VpnStatus> = _status.asStateFlow()

        internal fun activeLocalProxyPort(): Int? {
            val current = _status.value
            if (!current.isConnected || current.noNetwork) return null
            return VeilCore.localProxyPort()
        }

        fun reset(context: Context) {
            publish(context, VpnStatus())
        }

        private fun publish(context: Context, next: VpnStatus) {
            val previous = _status.value
            _status.value = next
            if (previous != next) VeilVpnWidget.refresh(context)
        }

        internal fun switchFavorite(context: Context, id: String) {
            context.startService(Intent(context, VeilVpnService::class.java)
                .setAction(ACTION_FAVORITE).putExtra(EXTRA_FAVORITE, id))
        }

        internal fun toggleFromControl(context: Context) {
            val current = status.value
            if (current.isBusy) return
            if (current.isConnected) {
                stop(context)
                return
            }
            val intent = Intent(context, VeilVpnService::class.java).setAction(ACTION_CONNECT_SELECTED)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                context.startService(intent)
            } else {
                context.startForegroundService(intent)
            }
        }

        private fun Intent.putCoreExtras(
            options: TunnelOptions,
            serverId: String,
            bootstrapHostsJson: String,
        ) {
            putExtra(EXTRA_MTU, options.mtu)
            putExtra(EXTRA_IPV6, options.ipv6)
            putExtra(EXTRA_DNS, options.dnsServers.toTypedArray())
            putExtra(EXTRA_FAKE_DNS, options.fakeDns)
            putExtra(EXTRA_TCP_STACK, options.tcpStack.wire)
            putExtra(EXTRA_SERVER_DNS, options.serverDns)
            putExtra(EXTRA_PROXY_ONLY, options.proxyOnly)
            putExtra(EXTRA_PROXY_PORT, options.proxyPort)
            putExtra(EXTRA_RANDOM_LOCAL_PORT, options.randomLocalPort)
            putExtra(EXTRA_AUTO_RECONNECT, options.autoReconnect)
            putExtra(EXTRA_KEEPALIVE, options.keepalive)
            putExtra(EXTRA_BACKGROUND, options.balancerBackgroundProbes)
            putExtra(EXTRA_PROXY_HOSTS, options.proxyHosts.toTypedArray())
            putExtra(EXTRA_BOOTSTRAP_HOSTS, bootstrapHostsJson)
            val chain = options.chainServer?.takeIf { it.id != serverId }
            if (chain != null) {
                runCatching { chain.coreInput() }.getOrNull()?.let { input ->
                    val cfgStr = if (input is JsonPrimitive) input.content else input.toString()
                    putExtra(EXTRA_CHAIN_CONFIG, cfgStr)
                    putExtra(EXTRA_CHAIN_PROFILE, chain.id)
                }
            }
        }

        fun start(
            context: Context,
            configJson: String,
            serverId: String,
            serverName: String,
            subscriptionUrls: Set<String>,
            options: TunnelOptions,
            geoDirectory: String,
            splitMode: SplitMode = SplitMode.OFF,
            splitPackages: Set<String> = emptySet(),
            liveNotification: Boolean = false,
            bootstrapHostsJson: String = "{}",
        ) {
            val intent = Intent(context, VeilVpnService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CONFIG, configJson)
                putExtra(EXTRA_SERVER, serverName)
                putExtra(EXTRA_SUBSCRIPTION_URLS, subscriptionUrls.toTypedArray())
                putExtra(EXTRA_GEO, geoDirectory)
                putExtra(EXTRA_SPLIT_MODE, splitMode.name)
                putExtra(EXTRA_SPLIT_PACKAGES, splitPackages.toTypedArray())
                putExtra(EXTRA_LIVE_NOTIFICATION, liveNotification)
                putCoreExtras(options, serverId, bootstrapHostsJson)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun reload(
            context: Context,
            configJson: String,
            serverId: String,
            serverName: String,
            subscriptionUrls: Set<String>,
            options: TunnelOptions? = null,
            splitMode: SplitMode? = null,
            splitPackages: Set<String>? = null,
            bootstrapHostsJson: String = "{}",
        ) {
            context.startService(
                Intent(context, VeilVpnService::class.java).apply {
                    action = ACTION_RELOAD
                    putExtra(EXTRA_CONFIG, configJson)
                    putExtra(EXTRA_SERVER, serverName)
                    putExtra(EXTRA_SUBSCRIPTION_URLS, subscriptionUrls.toTypedArray())
                    if (options != null) putCoreExtras(options, serverId, bootstrapHostsJson)
                    if (splitMode != null && splitPackages != null) {
                        putExtra(EXTRA_SPLIT_MODE, splitMode.name)
                        putExtra(EXTRA_SPLIT_PACKAGES, splitPackages.toTypedArray())
                    }
                },
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, VeilVpnService::class.java).apply { action = ACTION_STOP },
            )
        }

        fun togglePause(context: Context) {
            context.startService(
                Intent(context, VeilVpnService::class.java).apply { action = ACTION_PAUSE },
            )
        }

        fun updateNotification(context: Context, enabled: Boolean) {
            if (status.value.phase !in setOf(VpnPhase.CONNECTED, VpnPhase.PAUSED)) return
            context.startService(
                Intent(context, VeilVpnService::class.java).apply {
                    action = ACTION_UPDATE_NOTIFICATION
                    putExtra(EXTRA_LIVE_NOTIFICATION, enabled)
                },
            )
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var profileJob: Job? = null
    private var reconnectJob: Job? = null
    private var foreignVpnTimerJob: Job? = null
    @Volatile
    private var statsSyncJob: Job? = null
    private var profileSubscriptionUrls = emptySet<String>()
    private var foreignVpnCallback: ConnectivityManager.NetworkCallback? = null
    private var foreignVpnTracker: ForeignVpnTracker? = null
    private val ownVpnNetworkHandles = LinkedHashSet<Long>()
    @Volatile
    private var waitingForForeignVpn = false
    @Volatile
    private var manualStopping = false

    private fun syncTrafficStats(flushNow: Boolean = false) {
        runCatching { AndroidStatsStore.get(applicationContext).syncFromCore(flushNow = flushNow) }
    }

    private fun startStatsSync() {
        if (statsSyncJob?.isActive == true) return
        statsSyncJob = serviceScope.launch(Dispatchers.IO) {
            while (true) {
                kotlinx.coroutines.delay(60_000L)
                syncTrafficStats(flushNow = true)
            }
        }
    }

    private fun stopStatsSync() {
        statsSyncJob?.cancel()
        statsSyncJob = null
    }

    private fun publish(next: VpnStatus) {
        publish(this, next.copy(profileSubscriptionUrls = profileSubscriptionUrls))
    }

    private var tun: ParcelFileDescriptor? = null
    private var geoDirectory: String = ""
    private val session = VpnSessionClock()
    private var underlyingNetworkCallback: ConnectivityManager.NetworkCallback? = null

    private fun syncLocaleFromSettings() {
        val lang = runCatching { AndroidSettingsStore(applicationContext).load().language }.getOrNull() ?: return
        AppLocale.language = if (lang == dev.local.veil.core.AppLanguage.SYSTEM) systemLanguage() else lang
    }

    @Suppress("DEPRECATION")
    private fun hasUnderlyingNetwork(excluding: Network? = null): Boolean {
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return true
        val networks = connectivity.allNetworks
        if (networks.isEmpty()) return false
        return networks.any { network ->
            if (network == excluding) return@any false
            val caps = connectivity.getNetworkCapabilities(network) ?: return@any false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
    }

    private fun startForegroundVpn(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, VpnNotifications.ID, notification, type)
    }

    private fun isOwnVpnCapabilities(caps: NetworkCapabilities): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val owner = caps.ownerUid
            if (owner != Process.INVALID_UID && owner == Process.myUid()) return true
        }
        return false
    }

    @Suppress("DEPRECATION")
    private fun recordOwnVpnNetworks() {
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return
        for (network in connectivity.allNetworks) {
            val caps = connectivity.getNetworkCapabilities(network) ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (isOwnVpnCapabilities(caps)) ownVpnNetworkHandles.add(network.networkHandle)
            } else {
                ownVpnNetworkHandles.add(network.networkHandle)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun currentForeignVpnHandles(ownHandles: Set<Long> = ownVpnNetworkHandles): Set<Long> {
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return emptySet()
        val result = LinkedHashSet<Long>()
        for (network in connectivity.allNetworks) {
            val caps = connectivity.getNetworkCapabilities(network) ?: continue
            if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            if (isOwnVpnCapabilities(caps)) continue
            val handle = network.networkHandle
            if (handle !in ownHandles) result.add(handle)
        }
        return result
    }

    private fun hasForeignVpn(): Boolean = currentForeignVpnHandles().isNotEmpty()

    private fun stopForeignVpnWatch() {
        foreignVpnTimerJob?.cancel()
        foreignVpnTimerJob = null
        foreignVpnTracker = null
        val callback = foreignVpnCallback ?: return
        foreignVpnCallback = null
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { connectivity.unregisterNetworkCallback(callback) }
    }

    private fun scheduleForeignVpnCheck() {
        foreignVpnTimerJob?.cancel()
        val tracker = foreignVpnTracker ?: return
        val now = SystemClock.elapsedRealtime()
        when (tracker.evaluate(now)) {
            ForeignVpnDecision.ABANDON -> {
                android.util.Log.i("VeilVpn", "No foreign VPN appeared after revoke; stopping service")
                teardown(resetStatus = true)
                stopSelf()
                return
            }
            ForeignVpnDecision.RECONNECT -> {
                reconnectAfterForeignVpn()
                return
            }
            ForeignVpnDecision.WAIT -> Unit
        }
        val delayMs = tracker.nextCheckDelayMs(now) ?: return
        foreignVpnTimerJob = serviceScope.launch {
            kotlinx.coroutines.delay(delayMs.coerceAtLeast(50L))
            val current = foreignVpnTracker ?: return@launch
            val checkNow = SystemClock.elapsedRealtime()
            current.syncForeignSnapshot(currentForeignVpnHandles(ownVpnNetworkHandles), checkNow)
            scheduleForeignVpnCheck()
        }
    }

    private fun waitForForeignVpn() {
        if (waitingForForeignVpn) return
        val savedParams = params
        if (savedParams == null || !savedParams.autoReconnect || savedParams.proxyOnly || lastConfig.isBlank()) {
            teardown(resetStatus = true)
            stopSelf()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            recordOwnVpnNetworks()
        }
        val ownSnapshot = ownVpnNetworkHandles.toSet()

        waitingForForeignVpn = true
        paused = true
        stopNetworkWatch()
        reconnectJob?.cancel()
        reconnectJob = null
        profileJob?.cancel()
        profileJob = null
        stopForeignVpnWatch()

        val waitingStatus = VpnStatus(
            phase = VpnPhase.PAUSED,
            serverName = activeServerName,
            connectedSince = session.since,
            waitingForVpn = true,
        )
        publish(waitingStatus)
        startForegroundVpn(VpnNotifications.build(this, waitingStatus, lastLiveNotification))

        profileJob = serviceScope.launch {
            withContext(Dispatchers.IO) {
                stopCore(reconnecting = false)
                runCatching { tun?.close() }
                tun = null
            }
            if (!waitingForForeignVpn || manualStopping) return@launch

            val now = SystemClock.elapsedRealtime()
            val tracker = ForeignVpnTracker(ownNetworks = ownSnapshot, startedAtMs = now)
            tracker.syncForeignSnapshot(currentForeignVpnHandles(ownSnapshot), now)
            foreignVpnTracker = tracker

            val connectivity = getSystemService(ConnectivityManager::class.java)
            if (connectivity != null) {
                val request = NetworkRequest.Builder()
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .build()
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val caps = connectivity.getNetworkCapabilities(network)
                        val isOwn = caps != null && isOwnVpnCapabilities(caps)
                        val handle = network.networkHandle
                        serviceScope.launch {
                            val active = foreignVpnTracker ?: return@launch
                            if (active.onVpnAvailable(handle, isOwn, SystemClock.elapsedRealtime())) {
                                android.util.Log.i("VeilVpn", "Detected foreign VPN ($handle); waiting for it to stop")
                                scheduleForeignVpnCheck()
                            }
                        }
                    }

                    override fun onLost(network: Network) {
                        val handle = network.networkHandle
                        serviceScope.launch {
                            val active = foreignVpnTracker ?: return@launch
                            active.onVpnLost(handle, SystemClock.elapsedRealtime())
                            scheduleForeignVpnCheck()
                        }
                    }
                }
                val registered = runCatching {
                    connectivity.registerNetworkCallback(request, callback)
                    foreignVpnCallback = callback
                }.isSuccess
                if (!registered) {
                    teardown(resetStatus = true)
                    stopSelf()
                    return@launch
                }
            }
            scheduleForeignVpnCheck()
        }
    }

    private fun reconnectAfterForeignVpn() {
        val savedConfig = lastConfig
        val savedServer = activeServerName
        val savedParams = params
        val savedLive = lastLiveNotification
        stopForeignVpnWatch()
        waitingForForeignVpn = false
        paused = false
        if (savedParams == null || savedConfig.isBlank()) {
            teardown(resetStatus = true)
            stopSelf()
            return
        }
        android.util.Log.i("VeilVpn", "Foreign VPN disconnected; auto-reconnecting Veil")
        publish(
            VpnStatus(
                phase = VpnPhase.CONNECTING,
                serverName = savedServer,
                reconnecting = true,
                reconnectAttempt = 1,
            ),
        )
        notifyState()
        profileJob?.cancel()
        profileJob = serviceScope.launch {
            if (VpnService.prepare(this@VeilVpnService) != null) {
                fail(tr("Нет разрешения VPN — откройте Veil для подключения", "VPN permission required — open Veil to connect"))
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    stopCore(reconnecting = true)
                    runCatching { tun?.close() }
                    tun = null
                    val resolved = savedParams.withResolvedPort()
                    params = resolved
                    if (!resolved.proxyOnly) {
                        tun = prepareAndOpenTun(resolved)
                            ?: error(tr("Система не выдала TUN", "System did not grant a TUN interface"))
                    }
                    startCore(savedConfig).getOrThrow()
                    resolved
                }
            }
            result.onSuccess { resolved ->
                ownVpnNetworkHandles.clear()
                recordOwnVpnNetworks()
                startNetworkWatch()
                publish(
                    VpnStatus(
                        phase = VpnPhase.CONNECTED,
                        serverName = savedServer,
                        coreVersion = VeilCore.version,
                        connectedSince = session.since,
                        noNetwork = !hasUnderlyingNetwork(),
                        proxyEndpoint = resolved.proxyEndpoint,
                    ),
                )
                lastLiveNotification = savedLive
                notifyState()
            }.onFailure { err ->
                if (hasForeignVpn()) {
                    waitForForeignVpn()
                } else if (VpnService.prepare(this@VeilVpnService) != null) {
                    fail(tr("Нет разрешения VPN — откройте Veil для подключения", "VPN permission required — open Veil to connect"))
                } else {
                    scheduleReconnect(err.message ?: tr("Переподключение…", "Reconnecting…"))
                }
            }
        }
    }

    private fun updateNetworkAvailability(lost: Network? = null) {
        val offline = !hasUnderlyingNetwork(excluding = lost)
        serviceScope.launch {
            val current = status.value
            if (!current.isConnected || current.noNetwork == offline) return@launch
            val recovered = !offline && current.noNetwork
            publish(
                current.copy(
                    noNetwork = offline,
                    serverFailing = if (recovered) false else current.serverFailing,
                ),
            )
            notifyState()
            if (recovered) {
                withContext(Dispatchers.IO) { VeilCore.notifyNetworkChanged(this@VeilVpnService) }
            }
        }
    }

    private fun startNetworkWatch() {
        if (underlyingNetworkCallback != null) return
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = updateNetworkAvailability()
            override fun onLost(network: Network) = updateNetworkAvailability(lost = network)
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = updateNetworkAvailability()
        }
        runCatching {
            connectivity.registerNetworkCallback(request, callback)
            underlyingNetworkCallback = callback
        }
    }

    private fun stopNetworkWatch() {
        val callback = underlyingNetworkCallback ?: return
        underlyingNetworkCallback = null
        val connectivity = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { connectivity.unregisterNetworkCallback(callback) }
    }

    private fun launchOptions(settings: TunnelParams): CoreLaunchOptions = CoreLaunchOptions(
        mtu = settings.mtu,
        ipv6 = settings.ipv6,
        geoDir = geoDirectory,
        fakeDns = settings.fakeDns,
        tcpStack = settings.tcpStack,
        serverDns = settings.serverDns,
        proxyOnly = settings.proxyOnly,
        proxyPort = settings.proxyPort,
        localProxyPort = settings.localProxyPort,
        keepalive = settings.keepalive,
        background = settings.background,
        proxyHosts = settings.proxyHosts,
        chainConfig = settings.chainConfig,
        chainProfile = settings.chainProfile,
        bootstrapHostsJson = settings.bootstrapHostsJson,
    )

    private fun startCore(configJson: String): Result<Unit> = runCatching {
        syncTrafficStats(flushNow = true)
        val settings = checkNotNull(params)
        val fd = if (settings.proxyOnly) -1 else checkNotNull(tun) { tr("TUN не создан", "TUN interface was not created") }.fd
        val profileId = VeilCore.start(this, fd, configJson, launchOptions(settings))
        session.started(profileId, System.currentTimeMillis())
        startStatsSync()
        dev.local.veil.sharing.AndroidInternetSharing.get(applicationContext).onCoreReady()
    }

    private fun reconfigureCore(configJson: String): Result<Unit> = runCatching {
        syncTrafficStats(flushNow = true)
        val settings = checkNotNull(params)
        val profileId = VeilCore.reconfigure(this, configJson, launchOptions(settings))
        session.started(profileId, System.currentTimeMillis())
    }

    private fun stopCore(reconnecting: Boolean = false) {
        stopStatsSync()
        syncTrafficStats(flushNow = true)
        dev.local.veil.sharing.AndroidInternetSharing.get(applicationContext).onCoreStopping(reconnecting)
        VeilCore.stop(reconnecting)
    }

    // Called on the Rust worker. Stop and join it from the service thread.
    fun onCoreExit(tid: Int, reason: String) {
        serviceScope.launch {
            if (paused || waitingForForeignVpn || manualStopping) return@launch
            if (!VeilCore.isCurrentThread(tid)) return@launch
            val currentParams = params
            if (currentParams != null && currentParams.autoReconnect && lastConfig.isNotBlank()) {
                scheduleReconnect(reason)
            } else {
                fail(reason)
            }
        }
    }

    private fun scheduleReconnect(reason: String) {
        if (reconnectJob?.isActive == true) return
        val savedConfig = lastConfig
        val savedServer = activeServerName
        val savedParams = params ?: run { fail(reason); return }
        val savedLive = lastLiveNotification
        reconnectJob = serviceScope.launch {
            val delays = longArrayOf(2_000L, 4_000L, 8_000L, 12_000L, 15_000L)
            for (attempt in 1..delays.size) {
                publish(
                    VpnStatus(
                        phase = VpnPhase.CONNECTING,
                        serverName = savedServer,
                        message = reason,
                        reconnecting = true,
                        reconnectAttempt = attempt,
                    ),
                )
                notifyState()
                kotlinx.coroutines.delay(delays[attempt - 1])
                if (paused || waitingForForeignVpn || manualStopping) return@launch
                if (!savedParams.proxyOnly && hasForeignVpn()) {
                    waitForForeignVpn()
                    return@launch
                }
                if (!savedParams.proxyOnly && VpnService.prepare(this@VeilVpnService) != null) {
                    fail(tr("Нет разрешения VPN — откройте Veil для подключения", "VPN permission required — open Veil to connect"))
                    return@launch
                }
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        stopCore(reconnecting = true)
                        runCatching { tun?.close() }
                        tun = null
                        val resolved = savedParams.withResolvedPort()
                        params = resolved
                        if (!resolved.proxyOnly) {
                            tun = prepareAndOpenTun(resolved)
                                ?: error(tr("Система не выдала TUN", "System did not grant a TUN interface"))
                        }
                        startCore(savedConfig).getOrThrow()
                    }.isSuccess
                }
                if (ok) {
                    val activeParams = params ?: savedParams
                    ownVpnNetworkHandles.clear()
                    recordOwnVpnNetworks()
                    startNetworkWatch()
                    publish(
                        VpnStatus(
                            phase = VpnPhase.CONNECTED,
                            serverName = savedServer,
                            coreVersion = VeilCore.version,
                            connectedSince = session.since,
                            noNetwork = !hasUnderlyingNetwork(),
                            proxyEndpoint = activeParams.proxyEndpoint,
                        ),
                    )
                    lastLiveNotification = savedLive
                    notifyState()
                    return@launch
                }
            }
            fail(reason)
        }
    }

    private fun pickAvailableLocalPort(fallback: Int): Int {
        repeat(8) {
            val candidate = kotlin.random.Random.nextInt(10_240, 60_000)
            val free = runCatching {
                java.net.ServerSocket().use { socket ->
                    socket.reuseAddress = true
                    socket.bind(java.net.InetSocketAddress("127.0.0.1", candidate))
                }
            }.isSuccess
            if (free) return candidate
        }
        return runCatching { java.net.ServerSocket(0).use { it.localPort } }.getOrDefault(fallback)
    }

    private fun TunnelParams.withResolvedPort(): TunnelParams = when {
        proxyOnly && randomLocalPort -> copy(proxyPort = pickAvailableLocalPort(proxyPort), localProxyPort = 0)
        proxyOnly -> copy(localProxyPort = 0)
        else -> copy(localProxyPort = pickAvailableLocalPort(0))
    }

    fun onServerFailing() {
        android.util.Log.w("VeilCore", "Server connection is failing")
        serviceScope.launch {
            val current = status.value
            if (current.isConnected && !current.noNetwork && !current.serverFailing) {
                publish(current.copy(serverFailing = true))
                notifyState()
            }
        }
    }

    fun onKeepAlive(enabled: Boolean) {
        android.util.Log.d("VeilCore", "keepalive=$enabled")
    }

    fun ownerPackage(tcp: Boolean, source: String, sourcePort: Int, destination: String, destinationPort: Int): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val connectivity = getSystemService(android.net.ConnectivityManager::class.java) ?: return null
        val uid = connectivity.getConnectionOwnerUid(
            if (tcp) android.system.OsConstants.IPPROTO_TCP else android.system.OsConstants.IPPROTO_UDP,
            java.net.InetSocketAddress(source, sourcePort), java.net.InetSocketAddress(destination, destinationPort),
        )
        return packageManager.getPackagesForUid(uid)?.firstOrNull()
    }

    private data class TunnelParams(
        val mtu: Int,
        val ipv6: Boolean,
        val dns: List<String>,
        val splitMode: SplitMode,
        val splitPackages: Set<String>,
        val fakeDns: Boolean = false,
        val tcpStack: String = "user",
        val serverDns: String = "auto",
        val proxyOnly: Boolean = false,
        val proxyPort: Int = 10808,
        val localProxyPort: Int = 0,
        val randomLocalPort: Boolean = false,
        val autoReconnect: Boolean = true,
        val keepalive: Boolean = false,
        val background: Boolean = false,
        val proxyHosts: List<String> = emptyList(),
        val chainConfig: String? = null,
        val chainProfile: String? = null,
        val bootstrapHostsJson: String = "{}",
    ) {
        fun requiresTunRestart(other: TunnelParams): Boolean =
            mtu != other.mtu ||
                ipv6 != other.ipv6 ||
                dns != other.dns ||
                splitMode != other.splitMode ||
                splitPackages != other.splitPackages ||
                proxyOnly != other.proxyOnly ||
                tcpStack != other.tcpStack ||
                (proxyOnly && (proxyPort != other.proxyPort || randomLocalPort != other.randomLocalPort))

        val proxyEndpoint: String? get() = if (proxyOnly) "127.0.0.1:$proxyPort" else null
    }

    private var params: TunnelParams? = null

    private fun prepareAndOpenTun(params: TunnelParams): ParcelFileDescriptor? {
        if (VpnService.prepare(this) != null) return null
        return openTun(params)
    }

    private fun openTun(params: TunnelParams): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession("Veil")
            .setMtu(params.mtu)
            .addAddress(TunAddress.IPV4, TunAddress.IPV4_PREFIX)
            .addRoute("0.0.0.0", 0)

        if (params.ipv6) {
            builder.addAddress(TunAddress.IPV6, TunAddress.IPV6_PREFIX)
            builder.addRoute("::", 0)
        }

        params.dns.forEach { builder.addDnsServer(it) }

        val others = params.splitPackages.filter { it != packageName }
        when (params.splitMode) {
            SplitMode.OFF -> runCatching { builder.addDisallowedApplication(packageName) }
            SplitMode.EXCLUDE -> {
                runCatching { builder.addDisallowedApplication(packageName) }
                others.forEach { pkg -> runCatching { builder.addDisallowedApplication(pkg) } }
            }
            SplitMode.INCLUDE -> {
                val added = others.count { pkg -> runCatching { builder.addAllowedApplication(pkg) }.isSuccess }

                if (added == 0) {
                    throw IllegalStateException(
                        tr("Режим «Только»: не выбрано ни одного установленного приложения", "“Only” mode: no installed apps selected"),
                    )
                }
            }
        }

        return builder.establish()
    }

    private var activeServerName: String = ""

    private var paused = false

    private var lastConfig: String = ""
    private var lastLiveNotification: Boolean = false
    private var notificationDismissed = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        syncLocaleFromSettings()
        if (intent?.action == ACTION_DISMISS_NOTIFICATION || intent?.action == ACTION_UPDATE_NOTIFICATION) {
            if (lastConfig.isBlank()) {
                stopSelf(startId)
                return START_NOT_STICKY
            }
            if (intent.action == ACTION_DISMISS_NOTIFICATION) {
                notificationDismissed = true
            } else {
                lastLiveNotification = intent.getBooleanExtra(EXTRA_LIVE_NOTIFICATION, false)
                notificationDismissed = false
                notifyState()
            }
            return START_STICKY
        }

        if (intent?.action == ACTION_FAVORITE) {
            val current = status.value
            if (current.isConnected || current.isPaused) {
                intent.getStringExtra(EXTRA_FAVORITE)?.let { switchFavorite(it, current) }
            } else if (!current.isBusy) {
                stopSelf(startId)
            }
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_CONNECT_SELECTED) {
            if (!status.value.isConnected && !status.value.isBusy) connectSavedProfile()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_STOP) {
            manualStopping = true
            teardown(resetStatus = true)
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_PAUSE) {
            if (paused) resume() else pause()
            return START_STICKY
        }

        if (intent?.action == ACTION_RELOAD) {
            val config = intent.getStringExtra(EXTRA_CONFIG).orEmpty()
            val serverName = intent.getStringExtra(EXTRA_SERVER).orEmpty()
            val previous = params
            val nextParams = previous?.let { prev ->
                val newMode = intent.getStringExtra(EXTRA_SPLIT_MODE)
                    ?.let { runCatching { SplitMode.valueOf(it) }.getOrNull() } ?: prev.splitMode
                val newPackages = intent.getStringArrayExtra(EXTRA_SPLIT_PACKAGES)?.toSet() ?: prev.splitPackages
                val hasCore = intent.hasExtra(EXTRA_MTU)
                if (hasCore) {
                    val newProxyOnly = intent.getBooleanExtra(EXTRA_PROXY_ONLY, prev.proxyOnly)
                    val newRandomLocalPort = intent.getBooleanExtra(EXTRA_RANDOM_LOCAL_PORT, prev.randomLocalPort)
                    val requestedPort = intent.getIntExtra(EXTRA_PROXY_PORT, prev.proxyPort)
                    val effectivePort = if (prev.proxyOnly && newProxyOnly && prev.randomLocalPort && newRandomLocalPort) {
                        prev.proxyPort
                    } else {
                        requestedPort
                    }
                    prev.copy(
                        mtu = intent.getIntExtra(EXTRA_MTU, prev.mtu),
                        ipv6 = intent.getBooleanExtra(EXTRA_IPV6, prev.ipv6),
                        dns = intent.getStringArrayExtra(EXTRA_DNS)?.toList() ?: prev.dns,
                        splitMode = newMode,
                        splitPackages = newPackages,
                        fakeDns = intent.getBooleanExtra(EXTRA_FAKE_DNS, prev.fakeDns),
                        tcpStack = intent.getStringExtra(EXTRA_TCP_STACK) ?: prev.tcpStack,
                        serverDns = intent.getStringExtra(EXTRA_SERVER_DNS) ?: prev.serverDns,
                        proxyOnly = newProxyOnly,
                        proxyPort = effectivePort,
                        randomLocalPort = newRandomLocalPort,
                        autoReconnect = intent.getBooleanExtra(EXTRA_AUTO_RECONNECT, prev.autoReconnect),
                        keepalive = intent.getBooleanExtra(EXTRA_KEEPALIVE, prev.keepalive),
                        background = intent.getBooleanExtra(EXTRA_BACKGROUND, prev.background),
                        proxyHosts = intent.getStringArrayExtra(EXTRA_PROXY_HOSTS)?.toList() ?: prev.proxyHosts,
                        chainConfig = intent.getStringExtra(EXTRA_CHAIN_CONFIG),
                        chainProfile = intent.getStringExtra(EXTRA_CHAIN_PROFILE),
                        bootstrapHostsJson = intent.getStringExtra(EXTRA_BOOTSTRAP_HOSTS) ?: "{}",
                    )
                } else {
                    prev.copy(splitMode = newMode, splitPackages = newPackages)
                }
            }
            val needsRestart = previous == null || nextParams == null || previous.requiresTunRestart(nextParams)
            if (nextParams != null) params = nextParams
            if (config.isNotBlank()) {
                profileSubscriptionUrls = intent.getStringArrayExtra(EXTRA_SUBSCRIPTION_URLS).orEmpty().toSet()
            }
            reload(config, serverName, needsRestart)
            return START_STICKY
        }

        manualStopping = false
        stopForeignVpnWatch()
        waitingForForeignVpn = false
        profileJob?.cancel()
        notificationDismissed = false
        lastLiveNotification = intent?.getBooleanExtra(EXTRA_LIVE_NOTIFICATION, false) ?: false
        startForegroundVpn(
            VpnNotifications.build(
                this,
                VpnStatus(VpnPhase.CONNECTING, serverName = intent?.getStringExtra(EXTRA_SERVER).orEmpty()),
                liveUpdates = lastLiveNotification,
            ),
        )

        val config = intent?.getStringExtra(EXTRA_CONFIG).orEmpty()
        val serverName = intent?.getStringExtra(EXTRA_SERVER).orEmpty()
        geoDirectory = intent?.getStringExtra(EXTRA_GEO).orEmpty()
        val splitMode = runCatching {
            SplitMode.valueOf(intent?.getStringExtra(EXTRA_SPLIT_MODE) ?: SplitMode.OFF.name)
        }.getOrDefault(SplitMode.OFF)
        val splitPackages = intent?.getStringArrayExtra(EXTRA_SPLIT_PACKAGES)?.toSet().orEmpty()
        val liveNotification = intent?.getBooleanExtra(EXTRA_LIVE_NOTIFICATION, false) ?: false
        profileSubscriptionUrls = intent?.getStringArrayExtra(EXTRA_SUBSCRIPTION_URLS).orEmpty().toSet()
        val tunnelParams = TunnelParams(
            mtu = intent?.getIntExtra(EXTRA_MTU, 1500) ?: 1500,
            ipv6 = intent?.getBooleanExtra(EXTRA_IPV6, true) ?: true,
            dns = intent?.getStringArrayExtra(EXTRA_DNS)?.toList().orEmpty(),
            splitMode = splitMode,
            splitPackages = splitPackages,
            fakeDns = intent?.getBooleanExtra(EXTRA_FAKE_DNS, false) ?: false,
            tcpStack = intent?.getStringExtra(EXTRA_TCP_STACK) ?: "user",
            serverDns = intent?.getStringExtra(EXTRA_SERVER_DNS) ?: "auto",
            proxyOnly = intent?.getBooleanExtra(EXTRA_PROXY_ONLY, false) ?: false,
            proxyPort = intent?.getIntExtra(EXTRA_PROXY_PORT, 10808) ?: 10808,
            randomLocalPort = intent?.getBooleanExtra(EXTRA_RANDOM_LOCAL_PORT, false) ?: false,
            autoReconnect = intent?.getBooleanExtra(EXTRA_AUTO_RECONNECT, true) ?: true,
            keepalive = intent?.getBooleanExtra(EXTRA_KEEPALIVE, false) ?: false,
            background = intent?.getBooleanExtra(EXTRA_BACKGROUND, false) ?: false,
            proxyHosts = intent?.getStringArrayExtra(EXTRA_PROXY_HOSTS)?.toList().orEmpty(),
            chainConfig = intent?.getStringExtra(EXTRA_CHAIN_CONFIG),
            chainProfile = intent?.getStringExtra(EXTRA_CHAIN_PROFILE),
            bootstrapHostsJson = intent?.getStringExtra(EXTRA_BOOTSTRAP_HOSTS) ?: "{}",
        )
        connect(config, serverName, tunnelParams, liveNotification)
        return START_STICKY
    }

    private fun SavedVpnProfile.toTunnelParams(): TunnelParams {
        val chain = options.chainServer?.takeIf { it.id != server.id }
        val chainConfig = chain?.let { runCatching { it.coreInput() }.getOrNull() }?.let {
            if (it is JsonPrimitive) it.content else it.toString()
        }
        return TunnelParams(
            mtu = options.mtu,
            ipv6 = options.ipv6,
            dns = options.dnsServers,
            splitMode = settings.splitMode,
            splitPackages = settings.splitPackages,
            fakeDns = options.fakeDns,
            tcpStack = options.tcpStack.wire,
            serverDns = options.serverDns,
            proxyOnly = options.proxyOnly,
            proxyPort = options.proxyPort,
            randomLocalPort = options.randomLocalPort,
            autoReconnect = options.autoReconnect,
            keepalive = options.keepalive,
            background = options.balancerBackgroundProbes,
            proxyHosts = options.proxyHosts,
            chainConfig = chainConfig,
            chainProfile = chain?.id,
            bootstrapHostsJson = bootstrapHostsJson,
        )
    }

    private fun switchFavorite(id: String, current: VpnStatus) {
        if (profileJob?.isActive == true) return
        val store = AndroidServerStore(applicationContext)
        val before = store.loadSelectedId()
        profileJob = serviceScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) { loadSavedVpnProfile(applicationContext, id) }
                // A manual change, pause or stop takes priority while building the new profile.
                if (status.value !== current || store.loadSelectedId() != before) return@launch
                profileSubscriptionUrls = profile.options.subscriptionUrlsFor(profile.server)
                val rawNext = profile.toTunnelParams()
                val prev = params
                val nextParams = when {
                    prev != null && prev.proxyOnly && rawNext.proxyOnly && prev.randomLocalPort && rawNext.randomLocalPort ->
                        rawNext.copy(proxyPort = prev.proxyPort)
                    prev != null && !prev.proxyOnly && !rawNext.proxyOnly ->
                        rawNext.copy(localProxyPort = prev.localProxyPort)
                    else -> rawNext
                }
                val needsRestart = prev?.requiresTunRestart(nextParams) ?: true
                params = nextParams
                reload(profile.config, profile.server.name, needsRestart)
                if (status.value.isConnected || status.value.isPaused) store.saveSelectedId(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                android.widget.Toast.makeText(applicationContext, R.string.vpn_widget_switch_error, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun connectSavedProfile() {
        manualStopping = false
        stopForeignVpnWatch()
        waitingForForeignVpn = false
        notificationDismissed = false
        val connecting = VpnStatus(VpnPhase.CONNECTING)
        startForegroundVpn(VpnNotifications.build(this, connecting, liveUpdates = false))
        publish(connecting)
        profileJob = serviceScope.launch {
            try {
                val profile = withContext(Dispatchers.IO) { loadSavedVpnProfile(applicationContext) }
                if (!profile.options.proxyOnly) {
                    check(VpnService.prepare(this@VeilVpnService) == null) { getString(R.string.vpn_controls_permission) }
                }
                geoDirectory = profile.geoDirectory
                lastLiveNotification = profile.settings.liveNotification
                profileSubscriptionUrls = profile.options.subscriptionUrlsFor(profile.server)
                connect(
                    profile.config,
                    profile.server.name,
                    profile.toTunnelParams(),
                    profile.settings.liveNotification,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                fail(error.message ?: getString(R.string.vpn_controls_error))
            }
        }
    }

    private fun connect(
        configJson: String,
        serverName: String,
        tunnelParams: TunnelParams,
        liveNotification: Boolean,
    ) {
        publish(VpnStatus(VpnPhase.CONNECTING, serverName = serverName))
        notifyState()

        if (configJson.isBlank()) {
            fail(tr("Пустой конфиг", "Empty configuration"))
            return
        }
        if (!dev.yzewe.rynet.core.Native.available) {
            fail(tr("Не удалось загрузить veil-core", "Could not load veil-core"))
            return
        }

        manualStopping = false
        stopForeignVpnWatch()
        waitingForForeignVpn = false
        reconnectJob?.cancel()
        reconnectJob = null
        profileJob?.cancel()
        profileJob = serviceScope.launch {
            try {
                val resolvedParams = withContext(Dispatchers.IO) {
                    if (tun != null || VeilCore.isRunning) {
                        stopCore()
                        tun?.close()
                        tun = null
                    }
                    session.reset()
                    val resolved = tunnelParams.withResolvedPort()
                    params = resolved

                    if (!resolved.proxyOnly) {
                        val fd = prepareAndOpenTun(resolved)
                            ?: error(tr("Система не выдала TUN — нет разрешения VPN", "System did not grant a TUN interface — VPN permission missing"))
                        tun = fd
                    }

                    startCore(configJson)
                        .getOrElse {
                            error(tr("veil-core не запустился: ${it.message}", "veil-core failed to start: ${it.message}"))
                        }
                    resolved
                }

                activeServerName = serverName
                lastConfig = configJson
                lastLiveNotification = liveNotification
                paused = false
                ownVpnNetworkHandles.clear()
                recordOwnVpnNetworks()
                startNetworkWatch()
                publish(
                    VpnStatus(
                        phase = VpnPhase.CONNECTED,
                        serverName = serverName,
                        coreVersion = VeilCore.version,
                        connectedSince = session.since,
                        noNetwork = !hasUnderlyingNetwork(),
                        proxyEndpoint = resolvedParams.proxyEndpoint,
                    ),
                )
                notifyState()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Throwable) {
                fail(e.message ?: tr("Ошибка запуска ядра", "Core startup error"))
            }
        }
    }

    private fun reload(configJson: String, serverName: String, needsRestart: Boolean = true) {

        if (paused) {
            if (configJson.isNotBlank()) {
                session.reloadedWhilePaused(AndroidTunnelConfig.profileId(configJson))
                lastConfig = configJson
                activeServerName = serverName
            }
            publish(
                VpnStatus(
                    VpnPhase.PAUSED,
                    serverName = activeServerName,
                    connectedSince = session.since,
                    waitingForVpn = waitingForForeignVpn,
                ),
            )
            notifyState()
            return
        }
        val tunnelParams = params
        if (tunnelParams == null || (!tunnelParams.proxyOnly && tun == null) || configJson.isBlank()) {
            stop(this)
            return
        }

        // Fast path: hot-reconfigure in place without dropping the TUN interface or restarting core.
        if (!needsRestart && VeilCore.isRunning) {
            val reconf = reconfigureCore(configJson)
            if (reconf.isSuccess) {
                activeServerName = serverName
                lastConfig = configJson
                paused = false
                startNetworkWatch()
                publish(
                    VpnStatus(
                        phase = VpnPhase.CONNECTED,
                        serverName = serverName,
                        coreVersion = VeilCore.version,
                        connectedSince = session.since,
                        serverFailing = false,
                        noNetwork = !hasUnderlyingNetwork(),
                        proxyEndpoint = tunnelParams.proxyEndpoint,
                    ),
                )
                notifyState()
                return
            }
            android.util.Log.w("VeilCore", "Hot reconfigure failed, falling back to restart: ${reconf.exceptionOrNull()?.message}")
        }

        publish(VpnStatus(VpnPhase.CONNECTING, serverName = serverName))
        notifyState()
        try {
            stopCore(reconnecting = true)
            runCatching { tun?.close() }
            tun = null

            val resolvedParams = tunnelParams.withResolvedPort()
            params = resolvedParams

            if (!resolvedParams.proxyOnly) {
                val fresh = prepareAndOpenTun(resolvedParams)
                if (fresh == null) {
                    fail(tr("Не удалось пересоздать TUN при смене узла", "Could not recreate TUN while switching server"))
                    return
                }
                tun = fresh
            }

            startCore(configJson)
                .getOrElse {
                    fail(tr("veil-core не запустился: ${it.message}", "veil-core failed to start: ${it.message}"))
                    return
                }

            activeServerName = serverName
            lastConfig = configJson
            paused = false
            startNetworkWatch()
            publish(
                VpnStatus(
                    phase = VpnPhase.CONNECTED,
                    serverName = serverName,
                    coreVersion = VeilCore.version,
                    connectedSince = session.since,
                    serverFailing = false,
                    noNetwork = !hasUnderlyingNetwork(),
                    proxyEndpoint = resolvedParams.proxyEndpoint,
                ),
            )
            notifyState()
        } catch (e: Throwable) {
            fail(e.message ?: tr("Перезапуск ядра не удался", "Core restart failed"))
        }
    }

    private fun pause() {
        if (paused) return
        paused = true
        stopNetworkWatch()
        stopCore()
        runCatching { tun?.close() }
        tun = null
        publish(VpnStatus(VpnPhase.PAUSED, serverName = activeServerName, connectedSince = session.since))
        notifyState()
    }

    private fun resume() {
        if (!paused) return
        stopForeignVpnWatch()
        waitingForForeignVpn = false
        val tunnelParams = params
        if (tunnelParams == null || lastConfig.isBlank()) {
            teardown(resetStatus = true)
            stopSelf()
            return
        }
        publish(VpnStatus(VpnPhase.CONNECTING, serverName = activeServerName))
        notifyState()
        val resolvedParams = tunnelParams.withResolvedPort()
        params = resolvedParams
        if (!resolvedParams.proxyOnly) {
            val fresh = runCatching { prepareAndOpenTun(resolvedParams) }.getOrNull()
            if (fresh == null) {
                paused = false
                fail(tr("Не удалось вернуть VPN: проверьте разрешение на VPN", "Could not resume VPN: check VPN permission"))
                return
            }
            tun = fresh
        }
        startCore(lastConfig).onFailure {
            paused = false
            fail(tr("Возобновление не удалось: ${it.message}", "Resume failed: ${it.message}"))
            return
        }
        paused = false
        ownVpnNetworkHandles.clear()
        recordOwnVpnNetworks()
        startNetworkWatch()
        publish(
            VpnStatus(
                phase = VpnPhase.CONNECTED,
                serverName = activeServerName,
                coreVersion = VeilCore.version,
                connectedSince = session.since,
                noNetwork = !hasUnderlyingNetwork(),
                proxyEndpoint = resolvedParams.proxyEndpoint,
            ),
        )
        notifyState()
    }

    private fun teardown(resetStatus: Boolean) {
        stopForeignVpnWatch()
        waitingForForeignVpn = false
        paused = false
        stopNetworkWatch()
        reconnectJob?.cancel()
        reconnectJob = null
        profileJob?.cancel()
        profileJob = null
        profileSubscriptionUrls = emptySet()
        ownVpnNetworkHandles.clear()
        session.reset()
        stopCore()
        runCatching { tun?.close() }
        tun = null
        if (resetStatus) {
            reset(this)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
                else @Suppress("DEPRECATION") stopForeground(true)
            }
        }
    }

    private fun fail(message: String) {
        teardown(resetStatus = false)
        publish(VpnStatus(VpnPhase.ERROR, message))
        notifyState()
        stopSelf()
    }

    override fun onRevoke() {
        serviceScope.launch {
            if (manualStopping) return@launch
            val currentParams = params
            val shouldWait = currentParams != null &&
                currentParams.autoReconnect &&
                !currentParams.proxyOnly &&
                lastConfig.isNotBlank() &&
                (!paused || waitingForForeignVpn)
            if (shouldWait) {
                waitForForeignVpn()
            } else {
                teardown(resetStatus = true)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        manualStopping = true
        teardown(resetStatus = status.value.phase != VpnPhase.ERROR)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun notifyState() {
        if (notificationDismissed) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(VpnNotifications.ID, VpnNotifications.build(this, status.value, lastLiveNotification))
    }
}

internal fun TunnelOptions.subscriptionUrlsFor(server: ProxyConfig): Set<String> = buildSet {
    server.source?.let(::add)
    groups.firstOrNull { it.id == server.id }?.source?.let(::add)
    balancerMembers.mapNotNullTo(this) { it.source }
}
