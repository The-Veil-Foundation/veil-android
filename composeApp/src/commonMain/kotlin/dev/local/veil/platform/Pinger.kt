package dev.local.veil.platform

import dev.local.veil.core.ProxyConfig

interface Pinger {

    suspend fun ping(server: ProxyConfig, timeoutMs: Int = 1500): Int?

    suspend fun icmp(server: ProxyConfig, timeoutMs: Int = 2000): Int? = null
}
