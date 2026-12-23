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
}
