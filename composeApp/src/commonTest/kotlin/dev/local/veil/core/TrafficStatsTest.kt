package dev.local.veil.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrafficStatsTest {

    @Test
    fun weeklyStatsAccumulatesAndCapsRollingWindow() {
        val today = 20_500L
        var stats = WeeklyStats()
        stats = stats.withDelta(today - 10, downDelta = 100, upDelta = 50)
        stats = stats.withDelta(today - 2, downDelta = 1_000, upDelta = 250)
        stats = stats.withDelta(today, downDelta = 2_000, upDelta = 500)
        stats = stats.withDelta(today, downDelta = 500, upDelta = 100)

        val window = stats.last7Days(today)
        assertEquals(7, window.size)
        assertEquals(today - 6, window.first().dayEpoch)
        assertEquals(today, window.last().dayEpoch)
        assertEquals(2_500L, window.last().downBytes)
        assertEquals(600L, window.last().upBytes)
        assertEquals(3_500L, stats.totalDown(today))
        assertEquals(850L, stats.totalUp(today))
    }

    @Test
    fun dayOfWeekIndexMatchesEpochThursday() {
        // 1970-01-01 (epochDay 0) was Thursday -> index 3 (Mon=0..Sun=6).
        assertEquals(3, WeeklyStats.dayOfWeekIndex(0L))
        assertEquals(4, WeeklyStats.dayOfWeekIndex(1L))
        assertEquals(6, WeeklyStats.dayOfWeekIndex(3L))
        assertEquals(0, WeeklyStats.dayOfWeekIndex(4L))
    }

    @Test
    fun coreLiveStatsComputesLossAndErrors() {
        val live = CoreLiveStats(
            proxyConns = 20,
            proxyOk = 18,
            proxyFail = 2,
            errTimeout = 1,
            errTls = 1,
            errReset = 2,
            tunDropped = 3,
        )
        assertEquals(4L, live.totalErrors)
        assertEquals(10f, live.proxyLossPercent)
    }

    @Test
    fun settingsMigrationInfersSpoofPresetAndSerializesNewFields() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacyCustom = AppSettings(settingsVersion = 2, userAgent = "MyCustomClient/1.0").migrated()
        assertEquals(SpoofPreset.CUSTOM, legacyCustom.spoofPreset)
        assertEquals("MyCustomClient/1.0", legacyCustom.resolvedSpoofUserAgent)

        val legacyDefault = AppSettings(settingsVersion = 2, userAgent = "").migrated()
        assertEquals(SpoofPreset.HAPP, legacyDefault.spoofPreset)
        assertEquals(SubscriptionPayload.HAPP_USER_AGENT, legacyDefault.resolvedSpoofUserAgent)
        assertEquals(false, legacyDefault.sendHwid)

        val configured = AppSettings(
            colorTheme = ColorTheme.OCEAN,
            appIcon = AppIconStyle.DARK,
            autoReconnect = true,
            randomLocalPort = true,
            spoofPreset = SpoofPreset.HAPP,
        )
        val roundTrip = json.decodeFromString(AppSettings.serializer(), json.encodeToString(AppSettings.serializer(), configured))
        assertEquals(ColorTheme.OCEAN, roundTrip.colorTheme)
        assertEquals(AppIconStyle.DARK, roundTrip.appIcon)
        assertTrue(roundTrip.autoReconnect)
        assertTrue(roundTrip.randomLocalPort)
        assertEquals(SpoofPreset.HAPP, roundTrip.spoofPreset)
    }

    @Test
    fun syncSampleCapturesBackgroundTrafficAndCoreRestartsWithoutDoubleCounting() {
        val today = 20_500L
        var stats = WeeklyStats()

        // First foreground tick right after connecting
        stats = stats.syncSample(today, generation = 1L, upBytes = 10_000L, downBytes = 50_000L, startedMs = 1_000L)
        assertEquals(50_000L, stats.totalDown(today))
        assertEquals(10_000L, stats.totalUp(today))

        // App goes to background, user streams 200 MB, then returns to app
        stats = stats.syncSample(today, generation = 1L, upBytes = 5_000_000L, downBytes = 200_050_000L, startedMs = 1_000L)
        assertEquals(200_050_000L, stats.totalDown(today))
        assertEquals(5_000_000L, stats.totalUp(today))

        // Polling again with unchanged counters must not double-count
        stats = stats.syncSample(today, generation = 1L, upBytes = 5_000_000L, downBytes = 200_050_000L, startedMs = 1_000L)
        assertEquals(200_050_000L, stats.totalDown(today))
        assertEquals(5_000_000L, stats.totalUp(today))

        // Server switch / reconnect starts generation 2 from 0
        stats = stats.syncSample(today, generation = 2L, upBytes = 1_000L, downBytes = 4_000L, startedMs = 2_000L)
        assertEquals(200_054_000L, stats.totalDown(today))
        assertEquals(5_001_000L, stats.totalUp(today))

        // Stale sample from older generation / startedMs must be ignored (no double-count or rewind)
        val afterStale = stats.syncSample(today, generation = 1L, upBytes = 5_000_000L, downBytes = 200_050_000L, startedMs = 1_000L)
        assertEquals(stats, afterStale)

        // Cache eviction resets mmap generation back to 1 with a newer startedMs -> treated as new session
        val afterEviction = stats.syncSample(today, generation = 1L, upBytes = 500L, downBytes = 2_000L, startedMs = 3_000L)
        assertEquals(200_056_000L, afterEviction.totalDown(today))
        assertEquals(5_001_500L, afterEviction.totalUp(today))

        // Clearing weekly stats while keeping baseline checkpoint avoids re-crediting old session bytes
        val cleared = WeeklyStats(days = emptyList(), checkpoint = afterEviction.checkpoint)
        val afterClear = cleared.syncSample(today, generation = 1L, upBytes = 800L, downBytes = 3_000L, startedMs = 3_000L)
        assertEquals(1_000L, afterClear.totalDown(today))
        assertEquals(300L, afterClear.totalUp(today))
    }

    @Test
    fun localEpochDayRespectsTimezoneOffset() {
        // 2026-12-26 22:30:00 UTC
        val utcMillis = 20_813L * WeeklyStats.MILLIS_PER_DAY + (22L * 3600L + 30L * 60L) * 1000L
        assertEquals(20_813L, WeeklyStats.epochDay(utcMillis))
        // In UTC+3 it is already 2026-12-27 01:30:00 local time
        assertEquals(20_814L, WeeklyStats.localEpochDay(utcMillis, timezoneOffsetMillis = 3L * 3600L * 1000L))
        // In UTC-5 it is still 2026-12-26 17:30:00 local time
        assertEquals(20_813L, WeeklyStats.localEpochDay(utcMillis, timezoneOffsetMillis = -5L * 3600L * 1000L))
    }
}
