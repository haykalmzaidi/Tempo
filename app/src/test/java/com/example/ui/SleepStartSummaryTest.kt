package com.example.ui

import com.example.data.SleepSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class SleepStartSummaryTest {

    @Test
    fun summaryUsesCompletedTenMinuteSessionsFromTheLastSevenDaysAndWrapsMidnight() {
        val now = Calendar.getInstance().apply {
            clear()
            set(2026, Calendar.JUNE, 10, 12, 0)
        }.timeInMillis
        val recentLateStart = timestamp(now, daysAgo = 2, hour = 23, minute = 55)
        val recentEarlyStart = timestamp(now, daysAgo = 1, hour = 0, minute = 5)
        val tooShort = timestamp(now, daysAgo = 1, hour = 22, minute = 0)
        val tooOld = timestamp(now, daysAgo = 8, hour = 23, minute = 55)

        val result = calculateSleepStartSummary(
            sessions = listOf(
                session(recentLateStart, durationMillis = 600_000L),
                session(recentEarlyStart, durationMillis = 600_000L),
                session(tooShort, durationMillis = 599_999L),
                session(tooOld, durationMillis = 600_000L),
                SleepSessionEntity(
                    trackingStartMillis = timestamp(now, daysAgo = 0, hour = 1, minute = 0),
                    isActive = true,
                ),
            ),
            nowMillis = now,
        )

        assertEquals(0 to 5, result)
    }

    private fun session(startMillis: Long, durationMillis: Long) = SleepSessionEntity(
        trackingStartMillis = startMillis,
        trackingEndMillis = startMillis + durationMillis,
    )

    private fun timestamp(
        nowMillis: Long,
        daysAgo: Int,
        hour: Int,
        minute: Int,
    ): Long = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -daysAgo)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
    }.timeInMillis
}
