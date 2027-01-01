package com.example.util

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.text.NumberFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import com.example.data.TrackerDisplayFormat
import java.util.Locale

object TrackerDurationFormatter {

    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L
    private const val SECONDS_PER_DAY = 86_400L
    private const val SECONDS_PER_YEAR = 365L * SECONDS_PER_DAY

    fun format(context: Context, elapsedMillis: Long, format: TrackerDisplayFormat): String {
        val safeMillis = elapsedMillis.coerceAtLeast(0L)
        val totalSeconds = safeMillis / 1000L
        val locale = context.resources.configuration.locales[0]
        val measureFormat = MeasureFormat.getInstance(
            locale,
            MeasureFormat.FormatWidth.SHORT,
        )

        return when (format) {
            TrackerDisplayFormat.HMS -> {
                val hours = totalSeconds / SECONDS_PER_HOUR
                val minutes = (totalSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
                val seconds = totalSeconds % SECONDS_PER_MINUTE
                String.format(locale, "%02d:%02d:%02d", hours, minutes, seconds)
            }

            TrackerDisplayFormat.DAYS -> {
                val days = safeMillis.toDouble() / (SECONDS_PER_DAY * 1000.0)
                val digits = if (days < 10.0) 4 else 2
                MeasureFormat.getInstance(
                    locale,
                    MeasureFormat.FormatWidth.SHORT,
                    NumberFormat.getInstance(locale).apply {
                        minimumFractionDigits = digits
                        maximumFractionDigits = digits
                    },
                ).format(Measure(days, MeasureUnit.DAY))
            }

            TrackerDisplayFormat.YEARS -> {
                val years = safeMillis.toDouble() / (SECONDS_PER_YEAR * 1000.0)
                MeasureFormat.getInstance(
                    locale,
                    MeasureFormat.FormatWidth.SHORT,
                    NumberFormat.getInstance(locale).apply {
                        minimumFractionDigits = 6
                        maximumFractionDigits = 6
                    },
                ).format(Measure(years, MeasureUnit.YEAR))
            }

            TrackerDisplayFormat.HYBRID -> {
                val years = totalSeconds / SECONDS_PER_YEAR
                val remAfterYears = totalSeconds % SECONDS_PER_YEAR
                val days = remAfterYears / SECONDS_PER_DAY
                val remAfterDays = remAfterYears % SECONDS_PER_DAY
                val hours = remAfterDays / SECONDS_PER_HOUR
                val minutes = (remAfterDays % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
                val seconds = remAfterDays % SECONDS_PER_MINUTE
                val time = String.format(
                    locale,
                    "%02d:%02d:%02d",
                    hours,
                    minutes,
                    seconds,
                )
                context.getString(
                    com.example.R.string.tracker_hybrid_format,
                    measureFormat.formatMeasures(
                        Measure(years, MeasureUnit.YEAR),
                        Measure(days, MeasureUnit.DAY),
                    ),
                    time,
                )
            }
        }
    }
}
