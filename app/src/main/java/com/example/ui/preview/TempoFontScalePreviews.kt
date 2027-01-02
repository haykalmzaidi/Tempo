package com.example.ui.preview

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewFontScale
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import com.example.data.GoalEntity
import com.example.data.GoalEventEntity
import com.example.data.GoalEventType
import com.example.data.GoalScheduleMode
import com.example.data.GoalStatus
import com.example.data.RecordFilter
import com.example.data.RecordScope
import com.example.data.SleepSessionEntity
import com.example.data.TrackerDisplayFormat
import com.example.data.TrackerEntity
import com.example.sleep.LiveSleepState
import com.example.ui.RecordItem
import com.example.ui.RecordsSummary
import com.example.ui.goals.GoalsScreen
import com.example.ui.records.RecordsScreen
import com.example.ui.sleep.SleepScreen
import com.example.ui.theme.TempoTheme
import com.example.ui.trackers.TrackersScreen

private const val PIXEL_VIEWPORT = "spec:width=412dp,height=915dp,dpi=420"
private const val PREVIEW_NOW_MILLIS = 1_767_324_790_000L
private const val DAY_MILLIS = 86_400_000L

@Preview(name = "Pixel 100%", device = PIXEL_VIEWPORT, fontScale = 1.0f, showBackground = true)
@Preview(name = "Pixel 150%", device = PIXEL_VIEWPORT, fontScale = 1.5f, showBackground = true)
@Preview(name = "Pixel 200%", device = PIXEL_VIEWPORT, fontScale = 2.0f, showBackground = true)
private annotation class PixelFontScalePreviews

@PreviewFontScale
@PreviewScreenSizes
@PreviewLightDark
@PixelFontScalePreviews
@Composable
private fun GoalsScreenFontScalePreview() {
    val goals = listOf(
        GoalEntity(
            id = 1L,
            name = "Morning mobility routine",
            category = "Health",
            notes = "Keep shoulders relaxed and focus on breathing.",
            scheduleMode = GoalScheduleMode.DATE_RANGE.name,
            startDateUtcMillis = PREVIEW_NOW_MILLIS - 2L * DAY_MILLIS,
            endDateUtcMillis = PREVIEW_NOW_MILLIS + 5L * DAY_MILLIS,
            status = GoalStatus.ACTIVE.name,
        ),
        GoalEntity(
            id = 2L,
            name = "Ship offline backup review",
            category = "Work",
            scheduleMode = GoalScheduleMode.DEADLINE.name,
            endDateUtcMillis = PREVIEW_NOW_MILLIS + 3L * DAY_MILLIS,
            status = GoalStatus.ACTIVE.name,
        ),
    )
    TempoTheme(dynamicColor = false) {
        Surface {
            GoalsScreen(
                goals = goals,
                nowMillis = PREVIEW_NOW_MILLIS,
                openCreateDialog = false,
                onDismissCreateDialog = {},
                onSaveGoal = { _, _, _, _, _, _, _, _, _, _, _ -> },
                onTogglePause = {},
                onCompleteGoal = { _, _ -> },
                onDeleteGoal = { _, _ -> },
            )
        }
    }
}

@PreviewFontScale
@PreviewScreenSizes
@PreviewLightDark
@PixelFontScalePreviews
@Composable
private fun TrackersScreenFontScalePreview() {
    val trackers = listOf(
        TrackerEntity(
            id = 1L,
            name = "Deep focus session",
            category = "Work",
            notes = "Keep notifications muted until the target completes.",
            displayFormat = TrackerDisplayFormat.HMS.name,
            isRunning = true,
            startedAtMillis = PREVIEW_NOW_MILLIS - 2_745_000L,
            accumulatedMillis = 0L,
            targetDurationMillis = 3_600_000L,
        ),
    )
    TempoTheme(dynamicColor = false) {
        Surface {
            TrackersScreen(
                trackers = trackers,
                goals = emptyList(),
                nowMillis = PREVIEW_NOW_MILLIS,
                openCreateDialog = false,
                onDismissCreateDialog = {},
                onSaveTracker = { _, _, _, _, _, _, _, _, _, _ -> },
                onUpdateFormat = { _, _ -> },
                onToggleRunning = {},
                onResetTracker = { _, _ -> },
                onLogMilestone = { _, _, _ -> },
                onDeleteTracker = { _, _ -> },
            )
        }
    }
}

@PreviewFontScale
@PreviewScreenSizes
@PreviewLightDark
@PixelFontScalePreviews
@Composable
private fun SleepScreenFontScalePreview() {
    val sessions = listOf(
        SleepSessionEntity(
            id = 1L,
            trackingStartMillis = PREVIEW_NOW_MILLIS - 10L * 3_600_000L,
            trackingEndMillis = PREVIEW_NOW_MILLIS - 2L * 3_600_000L,
            notes = "Quiet room, phone placed on nightstand.",
        ),
    )
    TempoTheme(dynamicColor = false) {
        Surface {
            SleepScreen(
                liveState = LiveSleepState(
                    isTracking = true,
                    trackingStartMillis = PREVIEW_NOW_MILLIS - 1_240_000L,
                ),
                sessions = sessions,
                nowMillis = PREVIEW_NOW_MILLIS,
                onFinalizeInterrupted = { _, _ -> },
                onUpdateNotes = { _, _, _ -> },
                onDeleteSession = { _, _ -> },
                onRefreshAvailability = {},
                onClearError = {},
            )
        }
    }
}

@PreviewFontScale
@PreviewScreenSizes
@PreviewLightDark
@PixelFontScalePreviews
@Composable
private fun RecordsScreenFontScalePreview() {
    val records = listOf(
        RecordItem.GoalEventItem(
            GoalEventEntity(
                id = 1L,
                goalId = 1L,
                goalNameSnapshot = "Morning mobility routine",
                eventType = GoalEventType.COMPLETED.name,
                note = "Completed ahead of schedule.",
                timestampMillis = PREVIEW_NOW_MILLIS - 1_800_000L,
            ),
        ),
        RecordItem.SleepSessionItem(
            SleepSessionEntity(
                id = 2L,
                trackingStartMillis = PREVIEW_NOW_MILLIS - 9L * 3_600_000L,
                trackingEndMillis = PREVIEW_NOW_MILLIS - 3_600_000L,
                notes = "Steady overnight session.",
            ),
        ),
    )
    TempoTheme(dynamicColor = false) {
        Surface {
            RecordsScreen(
                records = records,
                summary = RecordsSummary(
                    activeGoals = 3,
                    completedGoals = 8,
                    trackerCount = 2,
                    averageSleepStartMinuteOfDay = 23 * 60 + 15,
                    sleepStartSpreadMinutes = 24,
                ),
                activeFilter = RecordFilter.ALL,
                activeScope = RecordScope.LAST_7_DAYS,
                onSelectFilter = {},
                onSelectScope = {},
                onUpdateNote = { _, _, _ -> },
                onDeleteRecord = { _, _ -> },
            )
        }
    }
}
