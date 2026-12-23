package dev.local.veil.platform

import android.content.Context
import dev.local.veil.core.CoreLiveStats
import dev.local.veil.core.WeeklyStats
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AndroidStatsStore(context: Context) : StatsStore {
    private val appContext = context.applicationContext
    private val weeklyFile = File(appContext.filesDir, "traffic-stats.json")
    private val statsMmapFile = File(appContext.cacheDir, "veil-stats")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Volatile
    private var cachedWeekly: WeeklyStats? = null
    private var pendingDown: Long = 0L
    private var pendingUp: Long = 0L
    private var lastFlushAt: Long = 0L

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
            val today = WeeklyStats.epochDay(System.currentTimeMillis())
            val updated = loadWeekly().withDelta(today, downDelta, upDelta)
            cachedWeekly = updated
            pendingDown += downDelta
            pendingUp += upDelta
            val now = System.currentTimeMillis()
            if (now - lastFlushAt >= FLUSH_INTERVAL_MS || pendingDown + pendingUp >= FLUSH_BYTES) {
                writeAtomically(updated)
                pendingDown = 0L
                pendingUp = 0L
                lastFlushAt = now
            }
        }
    }

    fun flush() {
        synchronized(lock) {
            val current = cachedWeekly ?: return
            if (pendingDown > 0L || pendingUp > 0L) {
                writeAtomically(current)
                pendingDown = 0L
                pendingUp = 0L
                lastFlushAt = System.currentTimeMillis()
            }
        }
    }

    override fun clearWeekly() {
        synchronized(lock) {
            val empty = WeeklyStats()
            cachedWeekly = empty
            pendingDown = 0L
            pendingUp = 0L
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

    private companion object {
        val lock = Any()
        val MAGIC_BYTES = "RYNETST1".toByteArray(Charsets.US_ASCII)
        const val SLOT_COUNT = 26
        const val FLUSH_INTERVAL_MS = 5_000L
        const val FLUSH_BYTES = 128L * 1024L
    }
}
