package com.example.data

enum class GoalScheduleMode {
    DATE_RANGE,
    DEADLINE,
    CLOCK_WINDOW,
    HYBRID,
}

enum class GoalStatus {
    ACTIVE,
    PAUSED,
    COMPLETED,
}

enum class TrackerDisplayFormat {
    HMS,
    DAYS,
    YEARS,
    HYBRID,
}

enum class GoalEventType {
    CREATED,
    EDITED,
    PAUSED,
    RESUMED,
    COMPLETED,
    REOPENED,
}

enum class TrackerEventType {
    CREATED,
    STARTED,
    PAUSED,
    MILESTONE,
    RESET,
}

enum class RecordFilter {
    ALL,
    GOALS,
    TRACKERS,
    SLEEP,
}

enum class RecordScope {
    ALL_TIME,
    LAST_7_DAYS,
    LAST_30_DAYS,
}
