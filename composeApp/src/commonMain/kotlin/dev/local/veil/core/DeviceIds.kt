package dev.local.veil.core

import kotlin.random.Random

object DeviceIds {
    const val LENGTH = 16

    fun mint(random: Random = Random.Default): String =
        buildString(LENGTH) { repeat(LENGTH) { append("0123456789ABCDEF"[random.nextInt(16)]) } }

    fun normalizedManual(raw: String): String? = raw.trim().uppercase().takeIf { it.isNotEmpty() }

    data class SubscriptionPlan(
        val requestHwid: String?,
        val storedSendHwid: Boolean?,
        val storedHwid: String,
    )

    fun planForNewSubscription(
        globalSendHwid: Boolean,
        defaultDeviceId: String,
        sendHwidChoice: Boolean?,
        separateHwid: Boolean,
        mint: () -> String = { DeviceIds.mint() },
    ): SubscriptionPlan {
        val sends = sendHwidChoice ?: globalSendHwid
        val storedSendHwid = if (sends == globalSendHwid) null else sends
        if (!sends) {
            return SubscriptionPlan(
                requestHwid = null,
                storedSendHwid = storedSendHwid,
                storedHwid = "",
            )
        }
        val customHwid = if (separateHwid) mint() else ""
        return SubscriptionPlan(
            requestHwid = customHwid.ifEmpty { defaultDeviceId },
            storedSendHwid = storedSendHwid,
            storedHwid = customHwid,
        )
    }
}
