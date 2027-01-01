package com.example.util

import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object DateTimeUtils {

    val WEEKDAY_BITS: List<Pair<Int, String>>
        get() {
            val symbols = DateFormatSymbols.getInstance(Locale.getDefault()).shortWeekdays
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

    private fun dateFormat(pattern: String, utc: Boolean = false): SimpleDateFormat {
        return SimpleDateFormat(pattern, Locale.getDefault()).apply {
            if (utc) timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    fun formatUtcDate(utcMillis: Long): String {
        return dateFormat("MMM d, yyyy", utc = true).format(Date(utcMillis))
    }

    fun formatLocalDate(millis: Long): String {
        return dateFormat("MMM d, yyyy", utc = false).format(Date(millis))
    }

    fun formatLocalDateTime(millis: Long): String {
        return dateFormat("MMM d, yyyy · HH:mm", utc = false).format(Date(millis))
    }

    fun formatLocalTime(millis: Long): String {
        return dateFormat("HH:mm", utc = false).format(Date(millis))
    }

    fun formatLocalTimeWithSeconds(millis: Long): String {
        return dateFormat("HH:mm:ss", utc = false).format(Date(millis))
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val safe = ((minuteOfDay % 1440) + 1440) % 1440
        val h = safe / 60
        val m = safe % 60
        return String.format(Locale.getDefault(), "%02d:%02d", h, m)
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

    fun formatRepeatDays(mask: Int): String {
        if (mask == 0) return "Every day"
        val labels = WEEKDAY_BITS.filter { isBitSet(mask, it.first) }.map { it.second }
        if (labels.size == 7) return "Every day"
        return labels.joinToString(", ")
    }

    fun formatCompactDuration(millis: Long): String {
        val isNegative = millis < 0L
        val totalSeconds = abs(millis) / 1000L
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L

        val core = when {
            days > 0L -> String.format(Locale.getDefault(), "%dd %02dh %02dm", days, hours, minutes)
            hours > 0L -> String.format(Locale.getDefault(), "%dh %02dm %02ds", hours, minutes, seconds)
            minutes > 0L -> String.format(Locale.getDefault(), "%dm %02ds", minutes, seconds)
            else -> String.format(Locale.getDefault(), "%ds", seconds)
        }
        return if (isNegative) "-$core" else core
    }

    fun formatDateSectionLabel(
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
        return formatLocalDate(millis)
    }

    fun formatHoursMinutes(millis: Long): String {
        val totalMinutes = (abs(millis) / 60_000L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0L) {
            String.format(Locale.getDefault(), "%dh %02dm", hours, minutes)
        } else {
            String.format(Locale.getDefault(), "%dm", minutes)
        }
    }
}
