package dev.local.veil.platform

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AndroidNetworkMonitor(
    activity: ComponentActivity,
) : NetworkMonitor {

    private val context: Context = activity.applicationContext
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val _network = MutableStateFlow(readCurrentNetworkKind())
    override val network: StateFlow<NetworkKind> = _network.asStateFlow()

    private var callback: ConnectivityManager.NetworkCallback? = null

    init {
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                register()
                refresh()
            }

            override fun onStop(owner: LifecycleOwner) {
                unregister()
            }
        })
    }

    private fun register() {
        val cm = connectivity ?: return
        if (callback != null) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = refresh()
        }
        runCatching {
            cm.registerNetworkCallback(request, cb)
            callback = cb
        }
    }

    private fun unregister() {
        val cb = callback ?: return
        callback = null
        val cm = connectivity ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun refresh() {
        _network.value = readCurrentNetworkKind()
    }

    @Suppress("DEPRECATION")
    private fun readCurrentNetworkKind(): NetworkKind {
        val cm = connectivity ?: return NetworkKind.UNKNOWN
        val active = cm.activeNetwork
        val activeCaps = active?.let { cm.getNetworkCapabilities(it) }
        if (activeCaps != null && activeCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) {
            if (!activeCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return NetworkKind.OFFLINE
            return classify(activeCaps)
        }

        // VPN is active (or no default network yet): inspect underlying non-VPN networks.
        val underlying = cm.allNetworks.mapNotNull { net ->
            val caps = cm.getNetworkCapabilities(net) ?: return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return@mapNotNull null
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return@mapNotNull null
            caps
        }
        if (underlying.isNotEmpty()) {
            val validated = underlying.filter { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) }
            val candidates = validated.ifEmpty { underlying }
            if (candidates.any { classify(it) == NetworkKind.WIFI_OR_UNMETERED }) {
                return NetworkKind.WIFI_OR_UNMETERED
            }
            return NetworkKind.CELLULAR_OR_METERED
        }

        if (activeCaps == null || !activeCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkKind.OFFLINE
        }
        return classify(activeCaps)
    }

    private fun classify(caps: NetworkCapabilities): NetworkKind = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> NetworkKind.WIFI_OR_UNMETERED
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkKind.CELLULAR_OR_METERED
        else -> NetworkKind.UNKNOWN
    }
}
