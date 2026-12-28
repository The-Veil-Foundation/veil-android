package dev.local.veil.platform

import android.content.SharedPreferences
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * Tracks which UTC calendar periods (day, ISO 8601 week, month) this
 * installation has already been counted in by the update proxy, without any
 * device ID.
 *
 * The proxy receives only period flags (`X-Veil-Ping: d,w,m`) and increments
 * anonymous aggregate counters (`dau`, `wau`, `mau`). Two requests from the
 * same device carry no shared identifier and cannot be correlated server-side.
 *
 * Never called on F-Droid builds (`AppVersion.SELF_UPDATE_ENABLED == false`).
 */
internal class UpdatePingTracker(private val store: Store) {

    constructor(prefs: SharedPreferences) : this(SharedPrefsStore(prefs))

    data class Periods(
        val day: String,   // "2026-12-19" (UTC)
        val week: String,  // "2026-W51" (ISO 8601 week, UTC)
        val month: String, // "2026-12" (UTC)
    )

    interface Store {
        fun getString(key: String): String?
        fun putStrings(entries: Map<String, String>)
    }

    private class SharedPrefsStore(private val prefs: SharedPreferences) : Store {
        override fun getString(key: String): String? = prefs.getString(key, null)
        override fun putStrings(entries: Map<String, String>) {
            prefs.edit().apply {
                for ((key, value) in entries) {
                    putString(key, value)
                }
            }.apply()
        }
    }

    /**
     * Returns the `X-Veil-Ping` header value (e.g. `"d,w,m"`, `"d,w"`, `"d"`)
     * for periods not yet counted, or `null` when all three are already counted.
     */
    fun pendingHeader(periods: Periods): String? {
        val flags = mutableListOf<String>()
        if (store.getString(KEY_DAY) != periods.day) flags += "d"
        if (store.getString(KEY_WEEK) != periods.week) flags += "w"
        if (store.getString(KEY_MONTH) != periods.month) flags += "m"
        return if (flags.isEmpty()) null else flags.joinToString(",")
    }

    /**
     * Marks the given UTC day, ISO week, and month as counted.
     * Call only after the update proxy answers HTTP 200, passing the exact
     * [Periods] snapshot used to build [pendingHeader].
     */
    fun markCounted(periods: Periods) {
        store.putStrings(
            mapOf(
                KEY_DAY to periods.day,
                KEY_WEEK to periods.week,
                KEY_MONTH to periods.month,
            ),
        )
    }

    companion object {
        const val HEADER_NAME = "X-Veil-Ping"

        private const val KEY_DAY = "update.ping.day"
        private const val KEY_WEEK = "update.ping.week"
        private const val KEY_MONTH = "update.ping.month"
        private val UTC: TimeZone = TimeZone.getTimeZone("UTC")

        /** Computes UTC day, ISO 8601 week, and month labels for an epoch timestamp. */
        fun periods(epochMillis: Long): Periods {
            val cal = GregorianCalendar(UTC, Locale.US).apply {
                firstDayOfWeek = Calendar.MONDAY
                minimalDaysInFirstWeek = 4
                timeInMillis = epochMillis
            }
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            val day = cal.get(Calendar.DAY_OF_MONTH)
            val isoYear = cal.weekYear
            val isoWeek = cal.get(Calendar.WEEK_OF_YEAR)
            return Periods(
                day = String.format(Locale.US, "%04d-%02d-%02d", year, month, day),
                week = String.format(Locale.US, "%04d-W%02d", isoYear, isoWeek),
                month = String.format(Locale.US, "%04d-%02d", year, month),
            )
        }
    }
}
