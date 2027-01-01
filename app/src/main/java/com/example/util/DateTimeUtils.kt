package com.example.util

import android.content.Context
import android.icu.text.DateFormat as IcuDateFormat
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.icu.util.TimeZone as IcuTimeZone
import android.icu.util.ULocale
import android.text.format.DateFormat as AndroidDateFormat
import com.example.R
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object DateTimeUtils {

    fun weekdayBits(context: Context): List<Pair<Int, String>> {
        val symbols = DateFormatSymbols.getInstance(context.resources.configuration.locales[0]).shortWeekdays
        return listOf(
            0 to symbols[Calendar.MONDAY],
            1 to symbols[Calendar.TUESDAY],
            2 to symbols[Calendar.WEDNESDAY],
            3 to symbols[Calendar.THURSDAY],
            4 to symbols[Calendar.FRIDAY],
            5 to symbols[Calendar.SATURDAY],
            6 to symbols[Calendar.SUNDAY],
        )
    }

    private fun locale(context: Context): Locale = context.resources.configuration.locales[0]

    private fun timeSkeleton(context: Context, includeSeconds: Boolean): String {
        val hour = if (AndroidDateFormat.is24HourFormat(context)) "H" else "h"
        return hour + "m" + if (includeSeconds) "s" else ""
    }

    private fun formatDateTime(
        context: Context,
        millis: Long,
        skeleton: String,
        utc: Boolean = false,
    ): String {
        val locale = locale(context)
        val formatter = IcuDateFormat.getInstanceForSkeleton(skeleton, ULocale.forLocale(locale))
        formatter.timeZone = if (utc) {
            IcuTimeZone.getTimeZone("UTC")
        } else {
            IcuTimeZone.getDefault()
        }
        return formatter.format(Date(millis))
    }

    fun formatUtcDate(context: Context, utcMillis: Long): String =
        formatDateTime(context, utcMillis, "yMMMd", utc = true)

    fun formatLocalDate(context: Context, millis: Long): String =
        formatDateTime(context, millis, "yMMMd")

    fun formatLocalDateTime(context: Context, millis: Long): String =
        formatDateTime(context, millis, "yMMMd${timeSkeleton(context, includeSeconds = false)}")

    fun formatLocalTime(context: Context, millis: Long): String =
        formatDateTime(context, millis, timeSkeleton(context, includeSeconds = false))

    fun formatLocalTimeWithSeconds(context: Context, millis: Long): String =
        formatDateTime(context, millis, timeSkeleton(context, includeSeconds = true))

    fun formatMinuteOfDay(context: Context, minuteOfDay: Int): String {
        val safe = ((minuteOfDay % 1440) + 1440) % 1440
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, safe / 60)
            set(Calendar.MINUTE, safe % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return formatLocalTime(context, calendar.timeInMillis)
    }

    /**
     * Converts a Material 3 DatePicker UTC midnight epoch millis to local start-of-day (00:00:00.000)
     * or end-of-day (23:59:59.999) without off-by-one timezone shifts.
     */
    fun utcDateToLocalDayBoundary(utcMillis: Long, endOfDay: Boolean): Long {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        val year = utcCal.get(Calendar.YEAR)
        val month = utcCal.get(Calendar.MONTH)
        val day = utcCal.get(Calendar.DAY_OF_MONTH)

        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            if (endOfDay) {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            } else {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }.timeInMillis
    }

    /** Today's local calendar date expressed as UTC midnight millis (for DatePicker initial selection). */
    fun todayAsUtcMidnightMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val local = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val year = local.get(Calendar.YEAR)
        val month = local.get(Calendar.MONTH)
        val day = local.get(Calendar.DAY_OF_MONTH)
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month, day, 0, 0, 0)
        }.timeInMillis
    }

    /** Maps Calendar.DAY_OF_WEEK to Mon=0 .. Sun=6 bit index. */
    fun calendarDayToBitIndex(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.MONDAY -> 0
        Calendar.TUESDAY -> 1
        Calendar.WEDNESDAY -> 2
        Calendar.THURSDAY -> 3
        Calendar.FRIDAY -> 4
        Calendar.SATURDAY -> 5
        Calendar.SUNDAY -> 6
        else -> 0
    }

    fun isBitSet(mask: Int, bitIndex: Int): Boolean = (mask and (1 shl bitIndex)) != 0

    fun formatRepeatDays(context: Context, mask: Int): String {
        val days = weekdayBits(context)
        if (mask == 0) return context.getString(R.string.goal_repeat_every_day)
        val labels = days.filter { isBitSet(mask, it.first) }.map { it.second }
        if (labels.size == 7) return context.getString(R.string.goal_repeat_every_day)
        return labels.joinToString(", ")
    }

    fun formatCompactDuration(context: Context, millis: Long): String {
        val totalSeconds = abs(millis / 1000L)
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        val measures = buildList {
            when {
                days > 0L -> {
                    add(Measure(days, MeasureUnit.DAY))
                    add(Measure(hours, MeasureUnit.HOUR))
                    add(Measure(minutes, MeasureUnit.MINUTE))
                }
                hours > 0L -> {
                    add(Measure(hours, MeasureUnit.HOUR))
                    add(Measure(minutes, MeasureUnit.MINUTE))
                    add(Measure(seconds, MeasureUnit.SECOND))
                }
                minutes > 0L -> {
                    add(Measure(minutes, MeasureUnit.MINUTE))
                    add(Measure(seconds, MeasureUnit.SECOND))
                }
                else -> add(Measure(seconds, MeasureUnit.SECOND))
            }
        }
        val formatted = MeasureFormat.getInstance(locale(context), MeasureFormat.FormatWidth.SHORT)
            .formatMeasures(*measures.toTypedArray())
        return if (millis < 0L) context.getString(R.string.value_negative_duration, formatted) else formatted
    }

    fun formatDateSectionLabel(
        context: Context,
        millis: Long,
        todayLabel: String,
        yesterdayLabel: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): String {
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val today = Calendar.getInstance().apply { timeInMillis = nowMillis }
        if (target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
        ) {
            return todayLabel
        }
        val yesterday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        if (target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
        ) {
            return yesterdayLabel
        }
        return formatLocalDate(context, millis)
    }

    fun formatHoursMinutes(context: Context, millis: Long): String {
        val totalMinutes = abs(millis / 60_000L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        val measures = buildList {
            if (hours > 0L) add(Measure(hours, MeasureUnit.HOUR))
            if (minutes > 0L || hours == 0L) add(Measure(minutes, MeasureUnit.MINUTE))
        }
        return MeasureFormat.getInstance(locale(context), MeasureFormat.FormatWidth.SHORT)
            .formatMeasures(*measures.toTypedArray())
    }
}
