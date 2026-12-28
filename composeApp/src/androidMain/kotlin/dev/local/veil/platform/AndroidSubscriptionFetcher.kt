package dev.local.veil.platform

import android.content.Context
import android.os.Build
import dev.local.veil.core.SubscriptionPayload
import dev.local.veil.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

class AndroidSubscriptionFetcher(
    context: Context,
    private val vpnProxyPort: () -> Int? = { VeilVpnService.activeLocalProxyPort() },
) : SubscriptionFetcher {

    private data class Timeouts(val connectMs: Int, val readMs: Int)

    private val prefs = context.getSharedPreferences("veil", Context.MODE_PRIVATE)

    override val deviceId: String
        get() {
            val stored = prefs.getString(KEY_HWID, null)?.takeIf { it.isNotBlank() } ?: return regenerateDeviceId()
            val upper = stored.uppercase()
            if (upper != stored) prefs.edit().putString(KEY_HWID, upper).apply()
            return upper
        }

    override fun regenerateDeviceId(): String {
        val minted = dev.local.veil.core.DeviceIds.mint()
        prefs.edit().putString(KEY_HWID, minted).apply()
        return minted
    }

    override fun setDeviceId(raw: String): String? {
        val value = dev.local.veil.core.DeviceIds.normalizedManual(raw) ?: return null
        prefs.edit().putString(KEY_HWID, value).apply()
        return value
    }

    override var userAgent: String
        get() = dev.local.veil.core.effectiveUserAgent(prefs.getString(KEY_UA, null))
        set(value) {

            val custom = value.trim().takeUnless { it.isEmpty() || it in dev.local.veil.core.LEGACY_DEFAULT_USER_AGENTS }
            prefs.edit().apply { if (custom == null) remove(KEY_UA) else putString(KEY_UA, custom) }.apply()
        }

    override suspend fun fetch(
        url: String,
        userAgent: String?,
        hwid: String?,
        background: Boolean,
    ): Result<SubscriptionFetch> = withContext(Dispatchers.IO) {
        val timeouts = if (background) BACKGROUND_TIMEOUTS else MANUAL_TIMEOUTS
        val proxyPort = vpnProxyPort()?.takeIf { it in 1..65535 }
        if (proxyPort != null) {
            val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
            val viaVpn = fetchWithAgentFallback(url, userAgent, hwid, proxy, timeouts)
            if (viaVpn.isSuccess) return@withContext viaVpn

            // Proxy may be unavailable (e.g. older veil-core without localProxyPort)
            // or the subscription host may reject VPN exit IPs: fall back to direct.
            val directTimeouts = if (background) BACKGROUND_FALLBACK_TIMEOUTS else timeouts
            val direct = fetchWithAgentFallback(url, userAgent, hwid, Proxy.NO_PROXY, directTimeouts)
            return@withContext if (direct.isSuccess || viaVpn.exceptionOrNull() is ConnectException) direct else viaVpn
        }
        fetchWithAgentFallback(url, userAgent, hwid, Proxy.NO_PROXY, timeouts)
    }

    private suspend fun fetchWithAgentFallback(
        url: String,
        userAgent: String?,
        hwid: String?,
        proxy: Proxy,
        timeouts: Timeouts,
    ): Result<SubscriptionFetch> {
        val explicit = userAgent?.trim()?.takeIf { it.isNotEmpty() }
        val stored = prefs.getString(KEY_UA, null)?.trim()?.takeUnless {
            it.isEmpty() || it in dev.local.veil.core.LEGACY_DEFAULT_USER_AGENTS
        }
        val agent = explicit ?: stored ?: SubscriptionPayload.HAPP_USER_AGENT
        return if (agent == SubscriptionPayload.HAPP_USER_AGENT) {
            SubscriptionPayload.fetchWithHappFallback(
                bodyOf = { it.body },
                preferred = { fetchOnce(url, agent, hwid, proxy, timeouts) },
                fallback = { fetchOnce(url, dev.local.veil.AppVersion.USER_AGENT, hwid, proxy, timeouts) },
                shouldFallbackOnError = { it !is IOException && it !is SubscriptionPayload.SubscriptionTransportException },
            )
        } else {
            fetchOnce(url, agent, hwid, proxy, timeouts)
        }
    }

    private fun fetchOnce(
        url: String,
        agent: String,
        hwid: String?,
        proxy: Proxy,
        timeouts: Timeouts,
    ): Result<SubscriptionFetch> =
        runCatching {
            val headers = SubscriptionPayload.requestHeaders(
                userAgent = agent,
                hwid = hwid,
                deviceOs = "Android",
                deviceModel = Build.MODEL ?: "Android",
                osVersion = Build.VERSION.RELEASE ?: "",
            )
            val connection = (URL(url).openConnection(proxy) as HttpURLConnection).apply {
                connectTimeout = timeouts.connectMs
                readTimeout = timeouts.readMs
                instanceFollowRedirects = true
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }

            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException(tr("Подписка ответила HTTP $code", "Subscription returned HTTP $code"))
                }
                val declaredLength = connection.contentLengthLong
                if (declaredLength > MAX_BODY_BYTES) {
                    throw IllegalStateException(tr("Подписка слишком большая ($declaredLength байт)", "Subscription is too large ($declaredLength bytes)"))
                }
                val body = readBodyLimited(connection.inputStream, MAX_BODY_BYTES)
                SubscriptionFetch(
                    body = body,
                    usage = parseUsage(connection.getHeaderField("subscription-userinfo")),
                    title = SubscriptionPayload.decodeHeader(connection.getHeaderField("profile-title")),
                    description = SubscriptionPayload.decodeHeader(connection.getHeaderField("announce")),
                    supportUrl = connection.getHeaderField("support-url").orEmpty(),
                    webUrl = connection.getHeaderField("profile-web-page-url").orEmpty(),
                )
            } finally {
                connection.disconnect()
            }
        }

    private fun parseUsage(header: String?): SubscriptionUsage? {
        val raw = header?.takeIf { it.isNotBlank() } ?: return null
        val values = raw.split(';')
            .mapNotNull { part ->
                val key = part.substringBefore('=').trim().lowercase()
                val value = part.substringAfter('=', "").trim().toLongOrNull()
                if (key.isEmpty() || value == null) null else key to value
            }
            .toMap()
        if (values.isEmpty()) return null
        return SubscriptionUsage(
            upload = values["upload"] ?: 0L,
            download = values["download"] ?: 0L,
            total = values["total"] ?: 0L,
            expireAt = values["expire"] ?: 0L,
        )
    }

    private fun readBodyLimited(stream: java.io.InputStream, limit: Long): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        stream.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > limit) {
                    throw IllegalStateException(tr("Подписка слишком большая (> $limit байт)", "Subscription is too large (> $limit bytes)"))
                }
                out.write(buf, 0, n)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private companion object {
        const val KEY_HWID = "hwid"
        const val KEY_UA = "user_agent"
        const val MAX_BODY_BYTES = 16L * 1024 * 1024
        val MANUAL_TIMEOUTS = Timeouts(connectMs = 12_000, readMs = 20_000)
        val BACKGROUND_TIMEOUTS = Timeouts(connectMs = 6_000, readMs = 10_000)
        val BACKGROUND_FALLBACK_TIMEOUTS = Timeouts(connectMs = 5_000, readMs = 8_000)
    }
}
