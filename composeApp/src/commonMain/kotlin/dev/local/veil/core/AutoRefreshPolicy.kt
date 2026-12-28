package dev.local.veil.core

import dev.local.veil.platform.NetworkKind

/**
 * Decides which subscriptions should auto-refresh in the background, respecting
 * the configured interval, Wi-Fi-only preference, offline state, and a per-URL
 * failure cooldown so blocked networks (e.g. cellular whitelists) do not loop.
 */
class AutoRefreshPolicy(
    private val failureCooldownMs: Long = DEFAULT_FAILURE_COOLDOWN_MS,
) {
    private val failedAt = HashMap<String, Long>()

    fun dueSubscriptions(
        subscriptions: List<Subscription>,
        intervalHours: Int,
        wifiOnly: Boolean,
        network: NetworkKind,
        nowMs: Long,
        inFlightUrls: Set<String> = emptySet(),
    ): List<Subscription> {
        if (intervalHours <= 0) return emptyList()
        if (network == NetworkKind.OFFLINE) return emptyList()
        if (wifiOnly && network != NetworkKind.WIFI_OR_UNMETERED) return emptyList()

        val intervalMs = intervalHours * 3_600_000L
        return subscriptions.filter { sub ->
            if (!sub.autoUpdate) return@filter false
            if (sub.url in inFlightUrls) return@filter false
            if (nowMs - sub.lastFetched < intervalMs) return@filter false
            val lastFailure = failedAt[sub.url]
            lastFailure == null || nowMs - lastFailure >= failureCooldownMs
        }
    }

    fun recordFailure(url: String, nowMs: Long) {
        failedAt[url] = nowMs
    }

    fun recordSuccess(url: String) {
        failedAt.remove(url)
    }

    fun clearCooldowns() {
        failedAt.clear()
    }

    companion object {
        const val DEFAULT_FAILURE_COOLDOWN_MS: Long = 30 * 60_000L
    }
}
