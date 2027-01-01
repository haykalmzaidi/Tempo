package com.example.ui.records

import androidx.annotation.StringRes
import com.example.R
import com.example.data.GoalEventType
import com.example.data.TrackerEventType

@StringRes
internal fun GoalEventType.labelResource(): Int = when (this) {
    GoalEventType.CREATED -> R.string.goal_event_created
    GoalEventType.EDITED -> R.string.goal_event_edited
    GoalEventType.PAUSED -> R.string.goal_event_paused
    GoalEventType.RESUMED -> R.string.goal_event_resumed
    GoalEventType.COMPLETED -> R.string.goal_event_completed
    GoalEventType.REOPENED -> R.string.goal_event_reopened
}

@StringRes
internal fun TrackerEventType.labelResource(): Int = when (this) {
    TrackerEventType.CREATED -> R.string.tracker_event_created
    TrackerEventType.STARTED -> R.string.tracker_event_started
    TrackerEventType.PAUSED -> R.string.tracker_event_paused
    TrackerEventType.MILESTONE -> R.string.tracker_event_milestone
    TrackerEventType.RESET -> R.string.tracker_event_reset
}
