package com.example.ui.records

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RecordFilter
import com.example.data.RecordScope
import com.example.data.GoalEventType
import com.example.data.TrackerEventType
import com.example.ui.RecordItem
import com.example.ui.RecordsSummary
import com.example.util.DateTimeUtils

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RecordsScreen(
    records: List<RecordItem>,
    summary: RecordsSummary,
    activeFilter: RecordFilter,
    activeScope: RecordScope,
    onSelectFilter: (RecordFilter) -> Unit,
    onSelectScope: (RecordScope) -> Unit,
    onUpdateNote: (RecordItem, String, String) -> Unit,
    onDeleteRecord: (RecordItem, String) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var selectedItem by remember { mutableStateOf<RecordItem?>(null) }

    val msgUpdated = stringResource(R.string.records_updated_snackbar)
    val msgDeleted = stringResource(R.string.records_deleted_snackbar)
    val todayLabel = stringResource(R.string.records_section_today)
    val yesterdayLabel = stringResource(R.string.records_section_yesterday)

    val grouped = remember(records, todayLabel, yesterdayLabel, context) {
        records.groupBy { item ->
            DateTimeUtils.formatDateSectionLabel(context, item.timestampMillis, todayLabel, yesterdayLabel)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            // Single calm horizontal metric strip (replaces 2x2 boxy dashboard grid)
            item(key = "records_summary_strip") {
                Surface(
                    shape = ListItemDefaults.segmentedShapes(index = 0, count = 1).shape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    val activeGoalsLabel = stringResource(R.string.records_summary_active_goals)
                    val completedGoalsLabel = stringResource(R.string.records_summary_completed_goals)
                    val trackersLabel = stringResource(R.string.records_summary_trackers)
                    val avgSleepLabel = stringResource(R.string.records_summary_avg_sleep_start)
                    val avgSleepValue = summary.averageSleepStartMinuteOfDay?.let {
                        DateTimeUtils.formatMinuteOfDay(context, it)
                    } ?: stringResource(R.string.value_no_data)
                    val fontScale = LocalDensity.current.fontScale

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                    ) {
                        if (maxWidth < 360.dp || fontScale >= 1.3f) {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MetricColumn(
                                        label = activeGoalsLabel,
                                        value = summary.activeGoals.toString(),
                                        modifier = Modifier.weight(1f),
                                    )
                                    MetricColumn(
                                        label = completedGoalsLabel,
                                        value = summary.completedGoals.toString(),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MetricColumn(
                                        label = trackersLabel,
                                        value = summary.trackerCount.toString(),
                                        modifier = Modifier.weight(1f),
                                    )
                                    MetricColumn(
                                        label = avgSleepLabel,
                                        value = avgSleepValue,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MetricColumn(
                                    label = activeGoalsLabel,
                                    value = summary.activeGoals.toString(),
                                    modifier = Modifier.weight(1f),
                                )
                                MetricColumn(
                                    label = completedGoalsLabel,
                                    value = summary.completedGoals.toString(),
                                    modifier = Modifier.weight(1f),
                                )
                                MetricColumn(
                                    label = trackersLabel,
                                    value = summary.trackerCount.toString(),
                                    modifier = Modifier.weight(1f),
                                )
                                MetricColumn(
                                    label = avgSleepLabel,
                                    value = avgSleepValue,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            summary.sleepStartSpreadMinutes?.let { variation ->
                item(key = "records_bedtime_variation") {
                    Text(
                        text = stringResource(R.string.records_sleep_start_spread, variation),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            // Clean filter chip strip
            item(key = "records_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RecordFilter.entries.forEach { filter ->
                        val labelRes = when (filter) {
                            RecordFilter.ALL -> R.string.records_filter_all
                            RecordFilter.GOALS -> R.string.records_filter_goals
                            RecordFilter.TRACKERS -> R.string.records_filter_trackers
                            RecordFilter.SLEEP -> R.string.records_filter_sleep
                        }
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = {
                                if (activeFilter != filter) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectFilter(filter)
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                        )
                    }
                }
            }

            item(key = "records_scope_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RecordScope.entries.forEach { scope ->
                        val labelRes = when (scope) {
                            RecordScope.ALL_TIME -> R.string.records_scope_all_time
                            RecordScope.LAST_7_DAYS -> R.string.records_scope_7_days
                            RecordScope.LAST_30_DAYS -> R.string.records_scope_30_days
                        }
                        FilterChip(
                            selected = activeScope == scope,
                            onClick = {
                                if (activeScope != scope) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectScope(scope)
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(labelRes),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            modifier = Modifier.testTag("scope_chip_${scope.name.lowercase()}"),
                        )
                    }
                }
            }

            if (records.isEmpty()) {
                item(key = "records_empty") {
                    EmptyRecordsState(modifier = Modifier.animateItem())
                }
            } else {
                grouped.entries.forEachIndexed { groupIndex, (dateLabel, itemsInDay) ->
                    item(key = "header_$dateLabel") {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = if (groupIndex == 0) 8.dp else 16.dp,
                                    bottom = 8.dp,
                                )
                                .semantics { heading() },
                        )
                    }

                    itemsIndexed(itemsInDay, key = { _, it -> it.key }) { index, item ->
                        val title = resolveRecordTitle(item)
                        val subtitle = resolveRecordSubtitle(item)
                        val icon = when (item) {
                            is RecordItem.GoalEventItem -> Icons.Outlined.Flag
                            is RecordItem.TrackerEventItem -> Icons.Outlined.Timer
                            is RecordItem.TrackerSessionItem -> Icons.Outlined.Timer
                            is RecordItem.SleepSessionItem -> Icons.Outlined.Bedtime
                        }

                        SegmentedListItem(
                            onClick = { selectedItem = item },
                            shapes = ListItemDefaults.segmentedShapes(index = index, count = itemsInDay.size),
                            colors = ListItemDefaults.segmentedColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            leadingContent = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            },
                            supportingContent = {
                                Column {
                                    Text(
                                        text = subtitle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    mediaSummary(item, context)?.let { mediaText ->
                                        Text(
                                            text = mediaText,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (item.note.isNotBlank()) {
                                        Text(
                                            text = item.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            },
                            trailingContent = {
                                Text(
                                    text = DateTimeUtils.formatLocalTime(context, item.timestampMillis),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            modifier = Modifier.testTag("record_item_${item.key}"),
                        ) {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item(key = "records_bottom_spacer") {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    selectedItem?.let { item ->
        RecordDetailSheet(
            item = item,
            title = resolveRecordTitle(item),
            subtitle = resolveRecordSubtitle(item),
            onDismiss = { selectedItem = null },
            onSaveNote = { target, note ->
                onUpdateNote(target, note, msgUpdated)
                selectedItem = null
            },
            onDelete = { target ->
                onDeleteRecord(target, msgDeleted)
                selectedItem = null
            },
        )
    }

}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLargeEmphasized.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun resolveRecordTitle(item: RecordItem): String = when (item) {
    is RecordItem.GoalEventItem -> item.event.goalNameSnapshot
    is RecordItem.TrackerEventItem -> item.event.trackerNameSnapshot
    is RecordItem.TrackerSessionItem -> item.startedEvent.trackerNameSnapshot
    is RecordItem.SleepSessionItem -> stringResource(R.string.sleep_session_title)
}

@Composable
private fun resolveRecordSubtitle(item: RecordItem): String = when (item) {
    is RecordItem.GoalEventItem -> {
        val label = stringResource(GoalEventType.valueOf(item.event.eventType).labelResource())
        stringResource(R.string.records_subtitle_goal, label)
    }
    is RecordItem.TrackerEventItem -> {
        val label = stringResource(TrackerEventType.valueOf(item.event.eventType).labelResource())
        stringResource(R.string.records_subtitle_tracker, label)
    }
    is RecordItem.TrackerSessionItem -> stringResource(R.string.records_subtitle_tracker_session)
    is RecordItem.SleepSessionItem -> {
        val s = item.session
        when {
            s.isActive -> stringResource(R.string.sleep_record_active)
            else -> stringResource(R.string.sleep_record_complete)
        }
    }
}

@Composable
private fun mediaSummary(item: RecordItem, context: android.content.Context): String? = when (item) {
    is RecordItem.GoalEventItem -> null
    is RecordItem.TrackerEventItem -> null
    is RecordItem.TrackerSessionItem -> null
    is RecordItem.SleepSessionItem -> item.session.mediaDurationMillis?.let { playbackMillis ->
        if (playbackMillis == 0L) {
            stringResource(R.string.media_not_played)
        } else {
            val autoPausedAfter = item.session.mediaPausedAfterMillis
            stringResource(
                if (autoPausedAfter != null) {
                    R.string.media_auto_paused_summary
                } else {
                    R.string.media_playback_summary
                },
                DateTimeUtils.formatCompactDuration(context, autoPausedAfter ?: playbackMillis),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyRecordsState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.History,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.records_empty_title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
    }
}
