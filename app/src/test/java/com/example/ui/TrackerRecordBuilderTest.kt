package com.example.ui

import com.example.data.TrackerEventEntity
import com.example.data.TrackerEventType
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackerRecordBuilderTest {

    @Test
    fun trackerHistoryPairsSessionsAndOmitsSetupNoise() {
        val records = buildTrackerRecordItems(
            listOf(
                event(1, TrackerEventType.CREATED, elapsed = 0L, time = 10L),
                event(2, TrackerEventType.STARTED, elapsed = 50_000L, time = 20L),
                event(3, TrackerEventType.PAUSED, elapsed = 65_000L, time = 30L),
                event(4, TrackerEventType.STARTED, elapsed = 65_000L, time = 40L),
                event(5, TrackerEventType.RESET, elapsed = 0L, time = 50L),
                event(6, TrackerEventType.MILESTONE, elapsed = 0L, time = 60L),
            ),
        )

        assertEquals(listOf("tracker_session_2", "tracker_5", "tracker_6"), records.map { it.key })
        val session = records[0] as RecordItem.TrackerSessionItem
        assertEquals(15_000L, session.elapsedMillis)
    }

    private fun event(
        id: Long,
        type: TrackerEventType,
        elapsed: Long,
        time: Long,
    ) = TrackerEventEntity(
        id = id,
        trackerId = 1L,
        trackerNameSnapshot = "Focus",
        eventType = type.name,
        elapsedMillisAtEvent = elapsed,
        timestampMillis = time,
    )
}
