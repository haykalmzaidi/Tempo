package com.example.util

import android.content.Context
import com.example.R
import com.example.data.GoalEntity
import com.example.data.GoalScheduleMode
import com.example.data.GoalStatus
import java.util.Calendar

data class GoalProgressSnapshot(
    val progress: Float,
    val remainingLabel: String,
    val scheduleSummary: String,
    val isOverdue: Boolean,
    val isInActiveWindow: Boolean,
)

object GoalScheduleCalculator {

    fun calculate(goal: GoalEntity, nowMillis: Long, context: Context): GoalProgressSnapshot {
        val mode = GoalScheduleMode.valueOf(goal.scheduleMode)
        val status = GoalStatus.valueOf(goal.status)

        val effectiveNow = when (status) {
            GoalStatus.PAUSED -> goal.pausedAtMillis ?: nowMillis
            GoalStatus.COMPLETED -> goal.completedAtMillis ?: nowMillis
            GoalStatus.ACTIVE -> nowMillis
        }

        val summary = buildScheduleSummary(goal, mode, context)

        if (status == GoalStatus.COMPLETED) {
            val doneTime = goal.completedAtMillis?.let { DateTimeUtils.formatLocalDateTime(context, it) }
                ?: context.getString(R.string.goal_completed_without_time)
            return GoalProgressSnapshot(
                progress = 1f,
                remainingLabel = context.getString(R.string.goal_completed_at_format, doneTime),
                scheduleSummary = summary,
                isOverdue = false,
                isInActiveWindow = false,
            )
        }

        val raw = when (mode) {
            GoalScheduleMode.DATE_RANGE -> calculateDateSpan(
                startMillis = goal.startDateUtcMillis?.let { DateTimeUtils.utcDateToLocalDayBoundary(it, endOfDay = false) }
                    ?: goal.createdAtMillis,
                endMillis = goal.endDateUtcMillis?.let { DateTimeUtils.utcDateToLocalDayBoundary(it, endOfDay = true) }
                    ?: (goal.createdAtMillis + 86_400_000L),
                nowMillis = effectiveNow,
                summary = summary,
                context = context,
            )

            GoalScheduleMode.DEADLINE -> calculateDateSpan(
                startMillis = goal.createdAtMillis,
                endMillis = goal.endDateUtcMillis?.let { DateTimeUtils.utcDateToLocalDayBoundary(it, endOfDay = true) }
                    ?: (goal.createdAtMillis + 86_400_000L),
                nowMillis = effectiveNow,
                summary = summary,
                context = context,
            )

            GoalScheduleMode.CLOCK_WINDOW -> calculateClockWindow(
                startMinute = goal.windowStartMinute ?: 540,
                endMinute = goal.windowEndMinute ?: 1020,
                repeatDaysMask = 0,
                nowMillis = effectiveNow,
                summary = summary,
                context = context,
            )

            GoalScheduleMode.HYBRID -> calculateHybrid(
                goal = goal,
                nowMillis = effectiveNow,
                summary = summary,
                context = context,
            )
        }

        return if (status == GoalStatus.PAUSED) {
            raw.copy(remainingLabel = context.getString(R.string.goal_paused_format, raw.remainingLabel))
        } else {
            raw
        }
    }

    private fun calculateDateSpan(
        startMillis: Long,
        endMillis: Long,
        nowMillis: Long,
        summary: String,
        context: Context,
    ): GoalProgressSnapshot {
        val total = (endMillis - startMillis).coerceAtLeast(1L)
        return when {
            nowMillis < startMillis -> GoalProgressSnapshot(
                progress = 0f,
                remainingLabel = context.getString(
                    R.string.goal_starts_in_format,
                    DateTimeUtils.formatCompactDuration(context, startMillis - nowMillis),
                ),
                scheduleSummary = summary,
                isOverdue = false,
                isInActiveWindow = false,
            )
            nowMillis >= endMillis -> GoalProgressSnapshot(
                progress = 1f,
                remainingLabel = context.getString(
                    R.string.goal_ended_ago_format,
                    DateTimeUtils.formatCompactDuration(context, nowMillis - endMillis),
                ),
                scheduleSummary = summary,
                isOverdue = true,
                isInActiveWindow = false,
            )
            else -> {
                val elapsed = nowMillis - startMillis
                val remaining = endMillis - nowMillis
                GoalProgressSnapshot(
                    progress = (elapsed.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f),
                    remainingLabel = context.getString(
                        R.string.goal_time_left_format,
                        DateTimeUtils.formatCompactDuration(context, remaining),
                    ),
                    scheduleSummary = summary,
                    isOverdue = false,
                    isInActiveWindow = true,
                )
            }
        }
    }

    private fun calculateClockWindow(
        startMinute: Int,
        endMinute: Int,
        repeatDaysMask: Int,
        nowMillis: Long,
        summary: String,
        context: Context,
    ): GoalProgressSnapshot {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val isOvernight = endMinute <= startMinute
        val todayBit = DateTimeUtils.calendarDayToBitIndex(cal.get(Calendar.DAY_OF_WEEK))
        val yesterdayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterdayBit = DateTimeUtils.calendarDayToBitIndex(yesterdayCal.get(Calendar.DAY_OF_WEEK))

        fun dayAllowed(bit: Int): Boolean = repeatDaysMask == 0 || DateTimeUtils.isBitSet(repeatDaysMask, bit)

        val todayStart = atMinuteOfDay(cal, startMinute)
        val todayEnd = atMinuteOfDay(cal, endMinute).let {
            if (isOvernight) it + 86_400_000L else it
        }

        // Check if currently inside yesterday's overnight span.
        if (isOvernight && dayAllowed(yesterdayBit)) {
            val yStart = atMinuteOfDay(yesterdayCal, startMinute)
            val yEnd = atMinuteOfDay(yesterdayCal, endMinute) + 86_400_000L
            if (nowMillis in yStart..yEnd) {
                val total = (yEnd - yStart).coerceAtLeast(1L)
                val progress = ((nowMillis - yStart).toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
                return GoalProgressSnapshot(
                    progress = progress,
                    remainingLabel = context.getString(
                        R.string.goal_window_left_format,
                        DateTimeUtils.formatCompactDuration(context, yEnd - nowMillis),
                    ),
                    scheduleSummary = summary,
                    isOverdue = false,
                    isInActiveWindow = true,
                )
            }
        }

        // Check if currently inside today's span.
        if (dayAllowed(todayBit) && nowMillis in todayStart..todayEnd) {
            val total = (todayEnd - todayStart).coerceAtLeast(1L)
            val progress = ((nowMillis - todayStart).toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
            return GoalProgressSnapshot(
                progress = progress,
                remainingLabel = context.getString(
                    R.string.goal_window_left_format,
                    DateTimeUtils.formatCompactDuration(context, todayEnd - nowMillis),
                ),
                scheduleSummary = summary,
                isOverdue = false,
                isInActiveWindow = true,
            )
        }

        // Otherwise find next valid upcoming start.
        for (offsetDays in 0..7) {
            val probe = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, offsetDays)
            }
            val bit = DateTimeUtils.calendarDayToBitIndex(probe.get(Calendar.DAY_OF_WEEK))
            if (!dayAllowed(bit)) continue
            val candidateStart = atMinuteOfDay(probe, startMinute)
            if (candidateStart > nowMillis) {
                return GoalProgressSnapshot(
                    progress = 0f,
                    remainingLabel = context.getString(
                        R.string.goal_next_window_format,
                        DateTimeUtils.formatCompactDuration(context, candidateStart - nowMillis),
                    ),
                    scheduleSummary = summary,
                    isOverdue = false,
                    isInActiveWindow = false,
                )
            }
        }

        return GoalProgressSnapshot(
            progress = 0f,
            remainingLabel = context.getString(R.string.goal_no_repeat_days),
            scheduleSummary = summary,
            isOverdue = false,
            isInActiveWindow = false,
        )
    }

    private fun calculateHybrid(
        goal: GoalEntity,
        nowMillis: Long,
        summary: String,
        context: Context,
    ): GoalProgressSnapshot {
        val startDateMillis = goal.startDateUtcMillis?.let { DateTimeUtils.utcDateToLocalDayBoundary(it, endOfDay = false) }
            ?: goal.createdAtMillis
        val endDateMillis = goal.endDateUtcMillis?.let { DateTimeUtils.utcDateToLocalDayBoundary(it, endOfDay = true) }

        if (nowMillis < startDateMillis) {
            return GoalProgressSnapshot(
                progress = 0f,
                remainingLabel = context.getString(
                    R.string.goal_starts_in_format,
                    DateTimeUtils.formatCompactDuration(context, startDateMillis - nowMillis),
                ),
                scheduleSummary = summary,
                isOverdue = false,
                isInActiveWindow = false,
            )
        }
        if (endDateMillis != null && nowMillis > endDateMillis) {
            return GoalProgressSnapshot(
                progress = 1f,
                remainingLabel = context.getString(
                    R.string.goal_ended_ago_format,
                    DateTimeUtils.formatCompactDuration(context, nowMillis - endDateMillis),
                ),
                scheduleSummary = summary,
                isOverdue = true,
                isInActiveWindow = false,
            )
        }

        val clockSnapshot = calculateClockWindow(
            startMinute = goal.windowStartMinute ?: 540,
            endMinute = goal.windowEndMinute ?: 1020,
            repeatDaysMask = goal.repeatDaysMask,
            nowMillis = nowMillis,
            summary = summary,
            context = context,
        )

        val dateSuffix = if (endDateMillis != null) {
            context.getString(
                R.string.goal_end_remaining_format,
                DateTimeUtils.formatCompactDuration(context, endDateMillis - nowMillis),
            )
        } else {
            ""
        }
        return clockSnapshot.copy(
            remainingLabel = clockSnapshot.remainingLabel + dateSuffix,
            progress = if (clockSnapshot.isInActiveWindow) {
                clockSnapshot.progress
            } else if (endDateMillis != null) {
                val span = (endDateMillis - startDateMillis).coerceAtLeast(1L)
                ((nowMillis - startDateMillis).toDouble() / span.toDouble()).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            },
        )
    }

    private fun atMinuteOfDay(baseCal: Calendar, minuteOfDay: Int): Long {
        val safe = ((minuteOfDay % 1440) + 1440) % 1440
        return (baseCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, safe / 60)
            set(Calendar.MINUTE, safe % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun buildScheduleSummary(goal: GoalEntity, mode: GoalScheduleMode, context: Context): String {
        val startDate = goal.startDateUtcMillis?.let { DateTimeUtils.formatUtcDate(context, it) }
        val endDate = goal.endDateUtcMillis?.let { DateTimeUtils.formatUtcDate(context, it) }
        val windowText = if (goal.windowStartMinute != null && goal.windowEndMinute != null) {
            val range = context.getString(
                R.string.goal_schedule_range_format,
                DateTimeUtils.formatMinuteOfDay(context, goal.windowStartMinute),
                DateTimeUtils.formatMinuteOfDay(context, goal.windowEndMinute),
            )
            range + if (goal.windowEndMinute <= goal.windowStartMinute) {
                context.getString(R.string.goal_overnight_suffix)
            } else {
                ""
            }
        } else null

        return when (mode) {
            GoalScheduleMode.DATE_RANGE -> context.getString(
                R.string.goal_schedule_range_format,
                startDate ?: context.getString(R.string.goal_schedule_start),
                endDate ?: context.getString(R.string.goal_schedule_end),
            )
            GoalScheduleMode.DEADLINE -> context.getString(
                R.string.goal_schedule_due_format,
                endDate ?: context.getString(R.string.goal_schedule_unset),
            )
            GoalScheduleMode.CLOCK_WINDOW -> windowText ?: context.getString(R.string.goal_schedule_daily_window)
            GoalScheduleMode.HYBRID -> buildString {
                if (startDate != null && endDate != null) {
                    append(context.getString(R.string.goal_schedule_range_format, startDate, endDate))
                } else if (endDate != null) {
                    append(context.getString(R.string.goal_schedule_due_format, endDate))
                }
                if (windowText != null) {
                    if (isNotEmpty()) append(" · ")
                    append(windowText)
                }
                if (goal.repeatDaysMask != 0) {
                    if (isNotEmpty()) append(" · ")
                    append(DateTimeUtils.formatRepeatDays(context, goal.repeatDaysMask))
                }
            }.ifBlank { context.getString(R.string.goal_schedule_hybrid) }
        }
    }
}
