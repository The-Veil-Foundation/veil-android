package dev.local.veil.platform

internal enum class ForeignVpnDecision {
    /** Still waiting for the foreign VPN to appear or finish disconnecting. */
    WAIT,
    /** Foreign VPN appeared and has stayed gone for the settle debounce — reconnect Veil. */
    RECONNECT,
    /** No foreign VPN appeared within the detect window — respect the revoke and stop. */
    ABANDON,
}

/**
 * Pure state machine that distinguishes "another VPN took over the Android VPN slot"
 * from "the user disconnected Veil via Android system VPN settings", and debounces
 * foreign VPN TUN restarts before reconnecting Veil.
 */
internal class ForeignVpnTracker(
    private val ownNetworks: Set<Long>,
    private val startedAtMs: Long,
    private val detectTimeoutMs: Long = DEFAULT_DETECT_TIMEOUT_MS,
    private val reconnectDebounceMs: Long = DEFAULT_RECONNECT_DEBOUNCE_MS,
) {
    companion object {
        const val DEFAULT_DETECT_TIMEOUT_MS = 4_000L
        const val DEFAULT_RECONNECT_DEBOUNCE_MS = 800L
    }

    private val activeForeign = LinkedHashSet<Long>()
    var sawForeignVpn: Boolean = false
        private set
    private var clearedAtMs: Long? = null

    val hasActiveForeignVpn: Boolean get() = activeForeign.isNotEmpty()

    fun onVpnAvailable(networkId: Long, isOwn: Boolean, nowMs: Long): Boolean {
        if (isOwn || networkId in ownNetworks) return false
        activeForeign.add(networkId)
        sawForeignVpn = true
        clearedAtMs = null
        return true
    }

    fun onVpnLost(networkId: Long, nowMs: Long) {
        if (activeForeign.remove(networkId) && activeForeign.isEmpty() && sawForeignVpn) {
            clearedAtMs = nowMs
        }
    }

    fun syncForeignSnapshot(currentForeignIds: Set<Long>, nowMs: Long) {
        val cleaned = currentForeignIds.filterTo(LinkedHashSet()) { it !in ownNetworks }
        if (cleaned.isNotEmpty()) {
            activeForeign.clear()
            activeForeign.addAll(cleaned)
            sawForeignVpn = true
            clearedAtMs = null
        } else if (activeForeign.isNotEmpty()) {
            activeForeign.clear()
            if (sawForeignVpn) clearedAtMs = nowMs
        }
    }

    fun evaluate(nowMs: Long): ForeignVpnDecision {
        if (activeForeign.isNotEmpty()) return ForeignVpnDecision.WAIT
        if (!sawForeignVpn) {
            return if (nowMs - startedAtMs >= detectTimeoutMs) {
                ForeignVpnDecision.ABANDON
            } else {
                ForeignVpnDecision.WAIT
            }
        }
        val cleared = clearedAtMs ?: return ForeignVpnDecision.WAIT
        return if (nowMs - cleared >= reconnectDebounceMs) {
            ForeignVpnDecision.RECONNECT
        } else {
            ForeignVpnDecision.WAIT
        }
    }

    fun nextCheckDelayMs(nowMs: Long): Long? {
        if (activeForeign.isNotEmpty()) return null
        return if (!sawForeignVpn) {
            (startedAtMs + detectTimeoutMs - nowMs).coerceAtLeast(0L)
        } else {
            val cleared = clearedAtMs ?: return null
            (cleared + reconnectDebounceMs - nowMs).coerceAtLeast(0L)
        }
    }
}
