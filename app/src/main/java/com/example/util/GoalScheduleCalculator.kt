package com.example.util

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

    fun calculate(goal: GoalEntity, nowMillis: Long): GoalProgressSnapshot {
        val mode = runCatching { GoalScheduleMode.valueOf(goal.scheduleMode) }
            .getOrDefault(GoalScheduleMode.DEADLINE)
        val status = runCatching { GoalStatus.valueOf(goal.status) }
            .getOrDefault(GoalStatus.ACTIVE)

        val effectiveNow = when (status) {
            GoalStatus.PAUSED -> goal.pausedAtMillis ?: nowMillis
            GoalStatus.COMPLETED -> goal.completedAtMillis ?: nowMillis
            GoalStatus.ACTIVE -> nowMillis
        }

        val summary = buildScheduleSummary(goal, mode)

        if (status == GoalStatus.COMPLETED) {
            val doneTime = goal.completedAtMillis?.let { DateTimeUtils.formatLocalDateTime(it) } ?: "Completed"
            return GoalProgressSnapshot(
                progress = 1f,
                remainingLabel = "Completed · $doneTime",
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
            )

            GoalScheduleMode.DEADLINE -> calculateDateSpan(
                startMillis = goal.createdAtMillis,
                endMillis = goal.endDateUtcMillis?.let { DateTimeUtils.utcDateToLocalDayBoundary(it, endOfDay = true) }
                    ?: (goal.createdAtMillis + 86_400_000L),
                nowMillis = effectiveNow,
                summary = summary,
            )

            GoalScheduleMode.CLOCK_WINDOW -> calculateClockWindow(
                startMinute = goal.windowStartMinute ?: 540,
                endMinute = goal.windowEndMinute ?: 1020,
                repeatDaysMask = 0,
                nowMillis = effectiveNow,
                summary = summary,
            )

            GoalScheduleMode.HYBRID -> calculateHybrid(
                goal = goal,
                nowMillis = effectiveNow,
                summary = summary,
            )
        }

        return if (status == GoalStatus.PAUSED) {
            raw.copy(remainingLabel = "Paused · ${raw.remainingLabel}")
        } else {
            raw
        }
    }

    private fun calculateDateSpan(
        startMillis: Long,
        endMillis: Long,
        nowMillis: Long,
        summary: String,
    ): GoalProgressSnapshot {
        val total = (endMillis - startMillis).coerceAtLeast(1L)
        return when {
            nowMillis < startMillis -> GoalProgressSnapshot(
                progress = 0f,
                remainingLabel = "Starts in ${DateTimeUtils.formatCompactDuration(startMillis - nowMillis)}",
                scheduleSummary = summary,
                isOverdue = false,
                isInActiveWindow = false,
            )
            nowMillis >= endMillis -> GoalProgressSnapshot(
                progress = 1f,
                remainingLabel = "Ended ${DateTimeUtils.formatCompactDuration(nowMillis - endMillis)} ago",
                scheduleSummary = summary,
                isOverdue = true,
                isInActiveWindow = false,
            )
            else -> {
                val elapsed = nowMillis - startMillis
                val remaining = endMillis - nowMillis
                GoalProgressSnapshot(
                    progress = (elapsed.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f),
                    remainingLabel = "${DateTimeUtils.formatCompactDuration(remaining)} remaining",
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
                    remainingLabel = "${DateTimeUtils.formatCompactDuration(yEnd - nowMillis)} left in window",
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
                remainingLabel = "${DateTimeUtils.formatCompactDuration(todayEnd - nowMillis)} left in window",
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
                    remainingLabel = "Next window in ${DateTimeUtils.formatCompactDuration(candidateStart - nowMillis)}",
                    scheduleSummary = summary,
                    isOverdue = false,
                    isInActiveWindow = false,
                )
            }
        }

        return GoalProgressSnapshot(
            progress = 0f,
            remainingLabel = "No repeat days selected",
            scheduleSummary = summary,
            isOverdue = false,
            isInActiveWindow = false,
        )
    }

    private fun calculateHybrid(
        goal: GoalEntity,
        nowMillis: Long,
        summary: String,
    ): GoalProgressSnapshot {
        val startDateMillis = goal.startDateUtcMillis?.let { DateTimeUtils.utcDateToLocalDayBoundary(it, endOfDay = false) }
            ?: goal.createdAtMillis
        val endDateMillis = goal.endDateUtcMillis?.let { DateTimeUtils.utcDateToLocalDayBoundary(it, endOfDay = true) }

        if (nowMillis < startDateMillis) {
            return GoalProgressSnapshot(
                progress = 0f,
                remainingLabel = "Starts in ${DateTimeUtils.formatCompactDuration(startDateMillis - nowMillis)}",
                scheduleSummary = summary,
                isOverdue = false,
                isInActiveWindow = false,
            )
        }
        if (endDateMillis != null && nowMillis > endDateMillis) {
            return GoalProgressSnapshot(
                progress = 1f,
                remainingLabel = "Ended ${DateTimeUtils.formatCompactDuration(nowMillis - endDateMillis)} ago",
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
        )

        val dateSuffix = if (endDateMillis != null) {
            " · ${DateTimeUtils.formatCompactDuration(endDateMillis - nowMillis)} to end"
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

    private fun buildScheduleSummary(goal: GoalEntity, mode: GoalScheduleMode): String {
        val startDate = goal.startDateUtcMillis?.let { DateTimeUtils.formatUtcDate(it) }
        val endDate = goal.endDateUtcMillis?.let { DateTimeUtils.formatUtcDate(it) }
        val windowText = if (goal.windowStartMinute != null && goal.windowEndMinute != null) {
            val overnight = if (goal.windowEndMinute <= goal.windowStartMinute) " (+1d)" else ""
            "${DateTimeUtils.formatMinuteOfDay(goal.windowStartMinute)} → ${DateTimeUtils.formatMinuteOfDay(goal.windowEndMinute)}$overnight"
        } else null

        return when (mode) {
            GoalScheduleMode.DATE_RANGE -> "${startDate ?: "Start"} → ${endDate ?: "End"}"
            GoalScheduleMode.DEADLINE -> "Due ${endDate ?: "unset"}"
            GoalScheduleMode.CLOCK_WINDOW -> windowText ?: "Daily window"
            GoalScheduleMode.HYBRID -> buildString {
                if (startDate != null && endDate != null) append("$startDate → $endDate")
                else if (endDate != null) append("Due $endDate")
                if (windowText != null) {
                    if (isNotEmpty()) append(" · ")
                    append(windowText)
                }
                if (goal.repeatDaysMask != 0) {
                    if (isNotEmpty()) append(" · ")
                    append(DateTimeUtils.formatRepeatDays(goal.repeatDaysMask))
                }
            }.ifBlank { "Hybrid schedule" }
        }
    }
}
