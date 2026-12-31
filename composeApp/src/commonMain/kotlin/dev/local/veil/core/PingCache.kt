package dev.local.veil.core

import kotlinx.serialization.Serializable

@Serializable
data class PingCache(
    val mode: PingMode = PingMode.PROXY_GET,
    val pingUrl: String = "",
    val warm: Boolean = false,
    val results: Map<String, Int?> = emptyMap(),
) {
    fun matches(settings: AppSettings): Boolean {
        if (mode != settings.pingMode) return false
        return !mode.usesProxy || (pingUrl.trim() == settings.pingUrl.trim() && warm == settings.pingWarm)
    }

    fun pruned(validServerIds: Set<String>): PingCache {
        if (results.isEmpty()) return this
        val kept = results.filterKeys { it in validServerIds }
        return if (kept.size == results.size) this else copy(results = kept)
    }
}
