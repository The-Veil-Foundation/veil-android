package dev.local.veil.platform

/** A routing refresh can restart the core without changing the selected server. */
internal class VpnSessionClock {
    private var profileId: String? = null
    var since: Long = 0L
        private set

    fun started(id: String, now: Long) {
        if (profileId != id) since = now
        profileId = id
    }

    fun reloadedWhilePaused(id: String) {
        if (profileId != id) reset()
    }

    fun reset() {
        profileId = null
        since = 0L
    }
}
