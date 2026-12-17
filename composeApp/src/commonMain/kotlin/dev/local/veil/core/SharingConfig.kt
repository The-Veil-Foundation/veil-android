package dev.local.veil.core

object SharingConfig {
    const val PROXY_PORT = 10880
    const val IPV4 = "198.18.10.1/30"
    const val IPV6 = "fdfe:dcba:9876::1/64"

    fun isPrivateIpv4(address: String): Boolean {
        val octets = address.split('.').map { it.toIntOrNull() ?: return false }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return false
        return octets[0] == 10 || (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168)
    }
}
