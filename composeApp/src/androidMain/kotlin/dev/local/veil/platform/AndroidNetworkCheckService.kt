package dev.local.veil.platform

import dev.local.veil.core.IpInfoParser
import dev.local.veil.core.IpInfoResult
import dev.local.veil.core.ServiceAccess
import dev.local.veil.core.ServiceProbeItem
import dev.local.veil.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI

class AndroidNetworkCheckService(
    private val vpnProxyPort: () -> Int? = { VeilVpnService.activeLocalProxyPort() },
) : NetworkCheckService {

    private data class ServiceTarget(
        val id: String,
        val name: String,
        val url: String,
        val method: String = "HEAD",
    )

    private fun currentProxy(): Pair<Proxy, Boolean> {
        val port = vpnProxyPort()?.takeIf { it in 1..65535 }
        return if (port != null) {
            Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port)) to true
        } else {
            Proxy.NO_PROXY to false
        }
    }

    override suspend fun fetchIpInfo(): Result<IpInfoResult> = withContext(Dispatchers.IO) {
        val (proxy, viaVpn) = currentProxy()
        var lastError: Throwable? = null
        for (endpoint in IP_ENDPOINTS) {
            val started = System.nanoTime()
            val attempt = runCatching {
                val conn = (URI(endpoint).toURL().openConnection(proxy) as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = IP_TIMEOUT_MS
                    readTimeout = IP_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", dev.local.veil.AppVersion.USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) error("HTTP $code")
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1)
                    IpInfoParser.parse(body, viaVpn = viaVpn, latencyMs = elapsedMs)
                        ?: error("Invalid IP response")
                } finally {
                    conn.disconnect()
                }
            }
            attempt.getOrNull()?.let { return@withContext Result.success(it) }
            lastError = attempt.exceptionOrNull()
        }
        Result.failure(
            lastError ?: IllegalStateException(tr("Не удалось определить IP", "Could not detect IP")),
        )
    }

    override suspend fun checkPopularServices(): List<ServiceProbeItem> = coroutineScope {
        val (proxy, _) = currentProxy()
        POPULAR_SERVICES.map { target ->
            async(Dispatchers.IO) { probeService(target, proxy) }
        }.awaitAll()
    }

    private fun probeService(target: ServiceTarget, proxy: Proxy): ServiceProbeItem {
        val started = System.nanoTime()
        return runCatching {
            val conn = (URI(target.url).toURL().openConnection(proxy) as HttpURLConnection).apply {
                requestMethod = target.method
                connectTimeout = SERVICE_TIMEOUT_MS
                readTimeout = SERVICE_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                )
            }
            try {
                val code = conn.responseCode
                val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).toInt().coerceAtLeast(1)
                val access = when (code) {
                    in 200..399 -> ServiceAccess.OPEN
                    403, 451 -> ServiceAccess.BLOCKED
                    else -> ServiceAccess.UNKNOWN
                }
                ServiceProbeItem(
                    id = target.id,
                    name = target.name,
                    access = access,
                    latencyMs = elapsedMs,
                )
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            ServiceProbeItem(
                id = target.id,
                name = target.name,
                access = ServiceAccess.UNKNOWN,
                latencyMs = null,
            )
        }
    }

    private companion object {
        const val IP_TIMEOUT_MS = 4500
        const val SERVICE_TIMEOUT_MS = 3500
        val IP_ENDPOINTS = listOf(
            "https://ipwho.is/",
            "https://ipapi.co/json/",
            "https://ipinfo.io/json",
        )
        val POPULAR_SERVICES = listOf(
            ServiceTarget("google", "Google", "https://www.google.com/generate_204", method = "GET"),
            ServiceTarget("youtube", "YouTube", "https://www.youtube.com/generate_204", method = "GET"),
            ServiceTarget("telegram", "Telegram", "https://core.telegram.org/", method = "HEAD"),
            ServiceTarget("instagram", "Instagram", "https://www.instagram.com/", method = "HEAD"),
            ServiceTarget("netflix", "Netflix", "https://www.netflix.com/title/81280792", method = "HEAD"),
        )
    }
}
