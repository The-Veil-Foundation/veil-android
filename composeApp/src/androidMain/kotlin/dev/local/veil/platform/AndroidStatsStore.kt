package dev.local.veil.platform

import android.content.Context
import dev.local.veil.core.CoreLiveStats
import dev.local.veil.core.TrafficCheckpoint
import dev.local.veil.core.WeeklyStats
import dev.yzewe.rynet.core.Native
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.TimeZone

class AndroidStatsStore(context: Context) : StatsStore {
    private val appContext = context.applicationContext
    private val weeklyFile = File(appContext.filesDir, "traffic-stats.json")
    private val statsMmapFile = File(appContext.cacheDir, "veil-stats")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Volatile
    private var cachedWeekly: WeeklyStats? = null
    private var dirty = false
    private var pendingBytes: Long = 0L
    private var lastFlushAt: Long = 0L

    private fun todayLocalEpochDay(nowMillis: Long = System.currentTimeMillis()): Long =
        WeeklyStats.localEpochDay(nowMillis, TimeZone.getDefault().getOffset(nowMillis).toLong())

    override fun loadWeekly(): WeeklyStats {
        synchronized(lock) {
            cachedWeekly?.let { return it }
            val loaded = runCatching {
                if (weeklyFile.isFile) json.decodeFromString(WeeklyStats.serializer(), weeklyFile.readText(Charsets.UTF_8))
                else WeeklyStats()
            }.getOrDefault(WeeklyStats())
            cachedWeekly = loaded
            return loaded
        }
    }

    override fun recordDelta(downDelta: Long, upDelta: Long) {
        if (downDelta <= 0L && upDelta <= 0L) return
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val updated = loadWeekly().withDelta(todayLocalEpochDay(now), downDelta, upDelta)
            cachedWeekly = updated
            dirty = true
            pendingBytes += downDelta.coerceAtLeast(0L) + upDelta.coerceAtLeast(0L)
            maybeFlushLocked(updated, now, force = false)
        }
    }

    override fun syncFromCore(flushNow: Boolean): WeeklyStats {
        synchronized(lock) {
            val live = readLive()
            val coreRunning = Native.available && VeilCore.isRunning
            val nativeUp = if (coreRunning) runCatching { Native.total(true) }.getOrDefault(0L) else 0L
            val nativeDown = if (coreRunning) runCatching { Native.total(false) }.getOrDefault(0L) else 0L

            val generation = live?.generation ?: 0L
            val startedMs = live?.startedMs ?: 0L
            val upBytes = maxOf(live?.upBytes ?: 0L, nativeUp)
            val downBytes = maxOf(live?.downBytes ?: 0L, nativeDown)

            val current = loadWeekly()
            val now = System.currentTimeMillis()
            val today = todayLocalEpochDay(now)
            val updated = if (generation > 0L || coreRunning) {
                current.syncSample(
                    today,
                    generation = generation,
                    upBytes = upBytes,
                    downBytes = downBytes,
                    startedMs = startedMs,
                )
            } else {
                current
            }
            if (updated != current) {
                val addedBytes = (updated.totalDown(today) - current.totalDown(today)).coerceAtLeast(0L) +
                    (updated.totalUp(today) - current.totalUp(today)).coerceAtLeast(0L)
                cachedWeekly = updated
                dirty = true
                pendingBytes += addedBytes
            }
            maybeFlushLocked(updated, now, force = flushNow)
            return updated
        }
    }

    private fun maybeFlushLocked(stats: WeeklyStats, now: Long, force: Boolean) {
        if (!dirty) return
        if (force || now - lastFlushAt >= FLUSH_INTERVAL_MS || pendingBytes >= FLUSH_BYTES) {
            writeAtomically(stats)
            dirty = false
            pendingBytes = 0L
            lastFlushAt = now
        }
    }

    fun flush() {
        synchronized(lock) {
            val current = cachedWeekly ?: return
            maybeFlushLocked(current, System.currentTimeMillis(), force = true)
        }
    }

    override fun clearWeekly() {
        synchronized(lock) {
            val live = readLive()
            val coreRunning = Native.available && VeilCore.isRunning
            val up = maxOf(live?.upBytes ?: 0L, if (coreRunning) runCatching { Native.total(true) }.getOrDefault(0L) else 0L)
            val down = maxOf(live?.downBytes ?: 0L, if (coreRunning) runCatching { Native.total(false) }.getOrDefault(0L) else 0L)
            val baseline = TrafficCheckpoint(
                generation = live?.generation ?: 0L,
                startedMs = live?.startedMs ?: 0L,
                upBytes = up,
                downBytes = down,
            )
            val empty = WeeklyStats(days = emptyList(), checkpoint = baseline)
            cachedWeekly = empty
            dirty = false
            pendingBytes = 0L
            lastFlushAt = System.currentTimeMillis()
            writeAtomically(empty)
        }
    }

    override fun readLive(): CoreLiveStats? {
        return runCatching {
            if (!statsMmapFile.isFile || statsMmapFile.length() < SLOT_COUNT * 8L) return null
            val bytes = statsMmapFile.inputStream().use { input ->
                val buf = ByteArray(SLOT_COUNT * 8)
                var read = 0
                while (read < buf.size) {
                    val n = input.read(buf, read, buf.size - read)
                    if (n <= 0) break
                    read += n
                }
                if (read < buf.size) return null
                buf
            }
            if (!bytes.copyOfRange(0, 8).contentEquals(MAGIC_BYTES)) return null
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            fun slot(index: Int): Long = bb.getLong(index * 8)
            CoreLiveStats(
                generation = slot(1),
                startedMs = slot(2),
                upBytes = slot(3),
                downBytes = slot(4),
                tcpActive = slot(5),
                udpActive = slot(6),
                tcpTotal = slot(7),
                dnsQueries = slot(8),
                errTimeout = slot(9),
                errTls = slot(10),
                errReset = slot(11),
                errRefused = slot(12),
                errOther = slot(13),
                tunDropped = slot(14),
                handshakes = slot(15),
                pings = slot(16),
                proxyConns = slot(17),
                proxyOk = slot(18),
                proxyFail = slot(19),
                keepAlive = slot(20),
                vpnUpBytes = slot(21),
                vpnDownBytes = slot(22),
                directUpBytes = slot(23),
                directDownBytes = slot(24),
            )
        }.getOrNull()
    }

    private fun writeAtomically(stats: WeeklyStats) {
        runCatching {
            weeklyFile.parentFile?.mkdirs()
            val tmp = File(weeklyFile.parentFile, "traffic-stats.json.tmp")
            tmp.writeText(json.encodeToString(WeeklyStats.serializer(), stats), Charsets.UTF_8)
            if (!tmp.renameTo(weeklyFile)) {
                weeklyFile.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        private val lock = Any()
        @Volatile
        private var instance: AndroidStatsStore? = null

        fun get(context: Context): AndroidStatsStore =
            instance ?: synchronized(lock) {
                instance ?: AndroidStatsStore(context.applicationContext).also { instance = it }
            }

        private val MAGIC_BYTES = "RYNETST1".toByteArray(Charsets.US_ASCII)
        private const val SLOT_COUNT = 26
        private const val FLUSH_INTERVAL_MS = 5_000L
        private const val FLUSH_BYTES = 128L * 1024L
    }
}
