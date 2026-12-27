package dev.local.veil.ui

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun currentTimezoneOffsetMillis(nowMillis: Long): Long =
    java.util.TimeZone.getDefault().getOffset(nowMillis).toLong()
