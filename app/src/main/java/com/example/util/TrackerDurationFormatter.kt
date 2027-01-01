package com.example.util

import com.example.data.TrackerDisplayFormat
import java.util.Locale

object TrackerDurationFormatter {

    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L
    private const val SECONDS_PER_DAY = 86_400L
    private const val SECONDS_PER_YEAR = 365L * SECONDS_PER_DAY

    fun format(elapsedMillis: Long, format: TrackerDisplayFormat): String {
        val safeMillis = elapsedMillis.coerceAtLeast(0L)
        val totalSeconds = safeMillis / 1000L

        return when (format) {
            TrackerDisplayFormat.HMS -> {
                val hours = totalSeconds / SECONDS_PER_HOUR
                val minutes = (totalSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
                val seconds = totalSeconds % SECONDS_PER_MINUTE
                String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
            }

            TrackerDisplayFormat.DAYS -> {
                val days = safeMillis.toDouble() / (SECONDS_PER_DAY * 1000.0)
                if (days < 10.0) {
                    String.format(Locale.getDefault(), "%.4f d", days)
                } else {
                    String.format(Locale.getDefault(), "%.2f d", days)
                }
            }

            TrackerDisplayFormat.YEARS -> {
                val years = safeMillis.toDouble() / (SECONDS_PER_YEAR * 1000.0)
                String.format(Locale.getDefault(), "%.6f y", years)
            }

            TrackerDisplayFormat.HYBRID -> {
                val years = totalSeconds / SECONDS_PER_YEAR
                val remAfterYears = totalSeconds % SECONDS_PER_YEAR
                val days = remAfterYears / SECONDS_PER_DAY
                val remAfterDays = remAfterYears % SECONDS_PER_DAY
                val hours = remAfterDays / SECONDS_PER_HOUR
                val minutes = (remAfterDays % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
                val seconds = remAfterDays % SECONDS_PER_MINUTE
                String.format(
                    Locale.getDefault(),
                    "%dy %dd %02d:%02d:%02d",
                    years,
                    days,
                    hours,
                    minutes,
                    seconds,
                )
            }
        }
    }
}
