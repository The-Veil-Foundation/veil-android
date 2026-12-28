package dev.local.veil.platform

import dev.local.veil.core.SubscriptionPayload
import dev.local.veil.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class DesktopSubscriptionFetcher : SubscriptionFetcher {
    private val idFile = File(System.getProperty("user.home"), ".veil/hwid.txt")

    override val deviceId: String
        get() {
            val stored = runCatching { idFile.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return regenerateDeviceId()
            val upper = stored.uppercase()
            return if (upper != stored) write(upper) else upper
        }

    override fun regenerateDeviceId(): String = write(dev.local.veil.core.DeviceIds.mint())

    override fun setDeviceId(raw: String): String? =
        dev.local.veil.core.DeviceIds.normalizedManual(raw)?.let(::write)

    private fun write(value: String): String {
        runCatching {
            idFile.parentFile?.mkdirs()
            idFile.writeText(value)
        }
        return value
    }

    private val uaFile = File(System.getProperty("user.home"), ".veil/user-agent.txt")

    override var userAgent: String
        get() = dev.local.veil.core.effectiveUserAgent(runCatching { uaFile.readText() }.getOrNull())
        set(value) {
            runCatching {
                val custom = value.trim()
                if (custom.isEmpty() || custom in dev.local.veil.core.LEGACY_DEFAULT_USER_AGENTS) {
                    uaFile.delete()
                } else {
                    uaFile.parentFile?.mkdirs()
                    uaFile.writeText(custom)
                }
            }
        }

    override suspend fun fetch(
        url: String,
        userAgent: String?,
        hwid: String?,
        background: Boolean,
    ): Result<SubscriptionFetch> = withContext(Dispatchers.IO) {
        val explicit = userAgent?.trim()?.takeIf { it.isNotEmpty() }
        val stored = runCatching { uaFile.readText() }.getOrNull()?.trim()?.takeUnless {
            it.isEmpty() || it in dev.local.veil.core.LEGACY_DEFAULT_USER_AGENTS
        }
        val agent = explicit ?: stored ?: SubscriptionPayload.HAPP_USER_AGENT
        val connectTimeoutMs = if (background) 6_000 else 12_000
        val readTimeoutMs = if (background) 10_000 else 20_000
        if (agent == SubscriptionPayload.HAPP_USER_AGENT) {
            SubscriptionPayload.fetchWithHappFallback(
                bodyOf = { it.body },
                preferred = { fetchOnce(url, agent, hwid, connectTimeoutMs, readTimeoutMs) },
                fallback = { fetchOnce(url, dev.local.veil.AppVersion.USER_AGENT, hwid, connectTimeoutMs, readTimeoutMs) },
                shouldFallbackOnError = { it !is java.io.IOException && it !is SubscriptionPayload.SubscriptionTransportException },
            )
        } else {
            fetchOnce(url, agent, hwid, connectTimeoutMs, readTimeoutMs)
        }
    }

    private fun fetchOnce(
        url: String,
        agent: String,
        hwid: String?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): Result<SubscriptionFetch> =
        runCatching {
            val headers = SubscriptionPayload.requestHeaders(
                userAgent = agent,
                hwid = hwid,
                deviceOs = "Linux",
                deviceModel = System.getProperty("os.arch") ?: "desktop",
                osVersion = System.getProperty("os.version") ?: "",
            )
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException(tr("Подписка ответила HTTP $code", "Subscription returned HTTP $code"))
                }
                SubscriptionFetch(
                    body = connection.inputStream.bufferedReader().use { it.readText() },
                    title = SubscriptionPayload.decodeHeader(connection.getHeaderField("profile-title")),
                    description = SubscriptionPayload.decodeHeader(connection.getHeaderField("announce")),
                    supportUrl = connection.getHeaderField("support-url").orEmpty(),
                    webUrl = connection.getHeaderField("profile-web-page-url").orEmpty(),
                )
            } finally {
                connection.disconnect()
            }
        }
}
