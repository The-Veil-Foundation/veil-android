package dev.local.veil.platform

import android.content.Context
import android.os.Build
import dev.local.veil.core.SubscriptionPayload
import dev.local.veil.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class AndroidSubscriptionFetcher(context: Context) : SubscriptionFetcher {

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

    override suspend fun fetch(url: String, userAgent: String?, hwid: String?): Result<SubscriptionFetch> = withContext(Dispatchers.IO) {
        val explicit = userAgent?.trim()?.takeIf { it.isNotEmpty() }
        val stored = prefs.getString(KEY_UA, null)?.trim()?.takeUnless {
            it.isEmpty() || it in dev.local.veil.core.LEGACY_DEFAULT_USER_AGENTS
        }
        val agent = explicit ?: stored ?: SubscriptionPayload.HAPP_USER_AGENT
        if (agent == SubscriptionPayload.HAPP_USER_AGENT) {
            SubscriptionPayload.fetchWithHappFallback(
                bodyOf = { it.body },
                preferred = { fetchOnce(url, agent, hwid) },
                fallback = { fetchOnce(url, dev.local.veil.AppVersion.USER_AGENT, hwid) },
            )
        } else {
            fetchOnce(url, agent, hwid)
        }
    }

    private fun fetchOnce(url: String, agent: String, hwid: String?): Result<SubscriptionFetch> =
        runCatching {
            val headers = SubscriptionPayload.requestHeaders(
                userAgent = agent,
                hwid = hwid,
                deviceOs = "Android",
                deviceModel = Build.MODEL ?: "Android",
                osVersion = Build.VERSION.RELEASE ?: "",
            )
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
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
    }
}
