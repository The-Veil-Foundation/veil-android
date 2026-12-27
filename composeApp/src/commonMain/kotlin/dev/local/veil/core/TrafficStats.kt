package dev.local.veil.core

import kotlinx.serialization.Serializable

@Serializable
data class DailyTraffic(
    val dayEpoch: Long,
    val downBytes: Long = 0L,
    val upBytes: Long = 0L,
) {
    val totalBytes: Long get() = (downBytes + upBytes).coerceAtLeast(0L)
}

@Serializable
data class TrafficCheckpoint(
    val generation: Long = 0L,
    val startedMs: Long = 0L,
    val upBytes: Long = 0L,
    val downBytes: Long = 0L,
)

@Serializable
data class WeeklyStats(
    val days: List<DailyTraffic> = emptyList(),
    val checkpoint: TrafficCheckpoint = TrafficCheckpoint(),
) {
    fun last7Days(todayEpochDay: Long): List<DailyTraffic> {
        val byDay = days.associateBy { it.dayEpoch }
        return (6 downTo 0).map { offset ->
            val day = todayEpochDay - offset
            byDay[day] ?: DailyTraffic(dayEpoch = day)
        }
    }

    fun totalDown(todayEpochDay: Long): Long = last7Days(todayEpochDay).sumOf { it.downBytes.coerceAtLeast(0L) }

    fun totalUp(todayEpochDay: Long): Long = last7Days(todayEpochDay).sumOf { it.upBytes.coerceAtLeast(0L) }

    fun withDelta(todayEpochDay: Long, downDelta: Long, upDelta: Long): WeeklyStats {
        if (downDelta <= 0L && upDelta <= 0L) return this
        val cutoff = todayEpochDay - 13L
        val map = days.filter { it.dayEpoch >= cutoff }.associateBy { it.dayEpoch }.toMutableMap()
        val existing = map[todayEpochDay] ?: DailyTraffic(dayEpoch = todayEpochDay)
        map[todayEpochDay] = existing.copy(
            downBytes = existing.downBytes + downDelta.coerceAtLeast(0L),
            upBytes = existing.upBytes + upDelta.coerceAtLeast(0L),
        )
        return copy(days = map.values.sortedBy { it.dayEpoch })
    }

    fun syncSample(
        todayEpochDay: Long,
        generation: Long,
        upBytes: Long,
        downBytes: Long,
        startedMs: Long = 0L,
    ): WeeklyStats {
        val safeUp = upBytes.coerceAtLeast(0L)
        val safeDown = downBytes.coerceAtLeast(0L)
        val safeStarted = startedMs.coerceAtLeast(0L)
        if (generation <= 0L && safeUp == 0L && safeDown == 0L) return this

        val deltaUp: Long
        val deltaDown: Long
        val nextCheckpoint: TrafficCheckpoint

        if (generation > 0L) {
            // Reject stale samples captured before a newer session started.
            if (safeStarted > 0L && checkpoint.startedMs > 0L && safeStarted < checkpoint.startedMs) {
                return this
            }
            val sameStart = safeStarted == 0L || checkpoint.startedMs == 0L || safeStarted == checkpoint.startedMs
            if (sameStart && checkpoint.generation > 0L && generation < checkpoint.generation) {
                return this
            }
            val sameSession = checkpoint.generation == generation && sameStart
            if (sameSession) {
                deltaUp = (safeUp - checkpoint.upBytes).coerceAtLeast(0L)
                deltaDown = (safeDown - checkpoint.downBytes).coerceAtLeast(0L)
                nextCheckpoint = TrafficCheckpoint(
                    generation = generation,
                    startedMs = if (safeStarted > 0L) safeStarted else checkpoint.startedMs,
                    upBytes = maxOf(checkpoint.upBytes, safeUp),
                    downBytes = maxOf(checkpoint.downBytes, safeDown),
                )
            } else {
                deltaUp = safeUp
                deltaDown = safeDown
                nextCheckpoint = TrafficCheckpoint(
                    generation = generation,
                    startedMs = safeStarted,
                    upBytes = safeUp,
                    downBytes = safeDown,
                )
            }
        } else {
            // Fallback when mmap generation is unavailable: detect counter resets heuristically.
            val reset = checkpoint.generation != 0L || safeUp < checkpoint.upBytes || safeDown < checkpoint.downBytes
            deltaUp = if (reset) safeUp else (safeUp - checkpoint.upBytes).coerceAtLeast(0L)
            deltaDown = if (reset) safeDown else (safeDown - checkpoint.downBytes).coerceAtLeast(0L)
            nextCheckpoint = TrafficCheckpoint(
                generation = 0L,
                startedMs = safeStarted,
                upBytes = safeUp,
                downBytes = safeDown,
            )
        }

        val updated = if (deltaDown > 0L || deltaUp > 0L) {
            withDelta(todayEpochDay, downDelta = deltaDown, upDelta = deltaUp)
        } else {
            this
        }
        return if (updated.checkpoint == nextCheckpoint) updated else updated.copy(checkpoint = nextCheckpoint)
    }

    companion object {
        const val MILLIS_PER_DAY: Long = 86_400_000L

        fun epochDay(nowMillis: Long): Long = Math.floorDiv(nowMillis, MILLIS_PER_DAY)

        fun localEpochDay(nowMillis: Long, timezoneOffsetMillis: Long): Long =
            Math.floorDiv(nowMillis + timezoneOffsetMillis, MILLIS_PER_DAY)

        /** 0 = Mon, 1 = Tue, ..., 6 = Sun (1970-01-01 was Thursday = 3). */
        fun dayOfWeekIndex(epochDay: Long): Int = (((epochDay + 3L) % 7L) + 7L).toInt() % 7
    }
}

data class CoreLiveStats(
    val generation: Long = 0L,
    val startedMs: Long = 0L,
    val upBytes: Long = 0L,
    val downBytes: Long = 0L,
    val tcpActive: Long = 0L,
    val udpActive: Long = 0L,
    val tcpTotal: Long = 0L,
    val dnsQueries: Long = 0L,
    val errTimeout: Long = 0L,
    val errTls: Long = 0L,
    val errReset: Long = 0L,
    val errRefused: Long = 0L,
    val errOther: Long = 0L,
    val tunDropped: Long = 0L,
    val handshakes: Long = 0L,
    val pings: Long = 0L,
    val proxyConns: Long = 0L,
    val proxyOk: Long = 0L,
    val proxyFail: Long = 0L,
    val keepAlive: Long = 0L,
    val vpnUpBytes: Long = 0L,
    val vpnDownBytes: Long = 0L,
    val directUpBytes: Long = 0L,
    val directDownBytes: Long = 0L,
) {
    val totalErrors: Long
        get() = errTimeout + errTls + errReset + errRefused + errOther

    val proxyLossPercent: Float
        get() {
            val attempts = proxyConns.coerceAtLeast(proxyOk + proxyFail)
            if (attempts <= 0L) return 0f
            return (proxyFail.toFloat() / attempts.toFloat() * 100f).coerceIn(0f, 100f)
        }
}

data class PacketLossProbeResult(
    val sent: Int,
    val received: Int,
    val avgPingMs: Int?,
    val serverName: String,
    val timestamp: Long,
) {
    val lost: Int get() = (sent - received).coerceAtLeast(0)
    val lossPercent: Float get() = if (sent <= 0) 0f else (lost * 100f / sent).coerceIn(0f, 100f)
}
