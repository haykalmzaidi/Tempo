package com.example.ui.records

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GoalEventType
import com.example.data.TrackerEventType
import com.example.sleep.OfflineHeuristicSleepEngine
import com.example.sleep.SleepTrackerController
import com.example.ui.RecordItem
import com.example.util.DateTimeUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RecordDetailSheet(
    item: RecordItem,
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onSaveNote: (RecordItem, String) -> Unit,
    onDelete: (RecordItem) -> Unit,
) {
    val context = LocalContext.current
    var noteDraft by remember(item.key) { mutableStateOf(item.note) }
    var confirmDelete by remember { mutableStateOf(false) }
    val mediumHeight = ButtonDefaults.MediumContainerHeight

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmallEmphasized,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            HorizontalDivider()

            when (item) {
                is RecordItem.GoalEventItem -> {
                    DetailRow(
                        label = stringResource(R.string.detail_recorded),
                        value = DateTimeUtils.formatLocalDateTime(context, item.event.timestampMillis),
                        tabular = true,
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_event_type),
                        value = stringResource(
                            GoalEventType.valueOf(item.event.eventType).labelResource(),
                        ),
                    )
                }

                is RecordItem.TrackerEventItem -> {
                    DetailRow(
                        label = stringResource(R.string.detail_recorded),
                        value = DateTimeUtils.formatLocalDateTime(context, item.event.timestampMillis),
                        tabular = true,
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_event_type),
                        value = stringResource(
                            TrackerEventType.valueOf(item.event.eventType).labelResource(),
                        ),
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_elapsed_at_event),
                        value = DateTimeUtils.formatCompactDuration(context, item.event.elapsedMillisAtEvent),
                        tabular = true,
                    )
                }

                is RecordItem.SleepSessionItem -> {
                    val s = item.session
                    DetailRow(
                        label = stringResource(R.string.detail_tracking_started),
                        value = DateTimeUtils.formatLocalDateTime(context, s.trackingStartMillis),
                        tabular = true,
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_tracking_ended),
                        value = s.trackingEndMillis?.let { DateTimeUtils.formatLocalDateTime(context, it) }
                            ?: stringResource(R.string.detail_tracking_active),
                        tabular = true,
                    )
                    val trackedDur = (s.trackingEndMillis ?: System.currentTimeMillis()) - s.trackingStartMillis
                    DetailRow(
                        label = stringResource(R.string.detail_tracked_duration),
                        value = DateTimeUtils.formatCompactDuration(context, trackedDur),
                        tabular = true,
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_estimated_onset),
                        value = s.estimatedSleepOnsetMillis?.let { DateTimeUtils.formatLocalDateTime(context, it) }
                            ?: stringResource(R.string.sleep_onset_pending),
                        tabular = true,
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_estimated_wake),
                        value = s.estimatedWakeMillis?.let { DateTimeUtils.formatLocalDateTime(context, it) }
                            ?: stringResource(R.string.value_dash),
                        tabular = true,
                    )
                    val estEnd = s.estimatedWakeMillis ?: s.trackingEndMillis
                    if (s.estimatedSleepOnsetMillis != null && estEnd != null) {
                        DetailRow(
                            label = stringResource(R.string.detail_estimated_sleep_duration),
                            value = DateTimeUtils.formatCompactDuration(
                                context,
                                (estEnd - s.estimatedSleepOnsetMillis).coerceAtLeast(0L),
                            ),
                            tabular = true,
                        )
                    }
                    DetailRow(
                        label = stringResource(R.string.detail_estimate_confidence),
                        value = stringResource(R.string.value_percent_format, s.confidencePercent),
                        tabular = true,
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_restlessness_events),
                        value = s.restlessnessCount.toString(),
                        tabular = true,
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_inference_engine),
                        value = when (s.inferenceEngineName) {
                            "", OfflineHeuristicSleepEngine.ENGINE_ID, "OfflineHeuristicSleepEngine v1" ->
                                stringResource(R.string.detail_default_engine_name)
                            else -> error("Unknown sleep inference engine: ${s.inferenceEngineName}")
                        },
                    )
                    DetailRow(
                        label = stringResource(R.string.detail_tracking_mode),
                        value = when (s.trackingMode) {
                            SleepTrackerController.MODE_FOREGROUND_MIC -> stringResource(R.string.sleep_mode_foreground)
                            SleepTrackerController.MODE_IN_APP_SENSOR_ONLY -> stringResource(R.string.sleep_mode_sensor_only)
                            else -> error("Unknown sleep tracking mode: ${s.trackingMode}")
                        },
                    )
                    HorizontalDivider()
                    Text(
                        text = stringResource(R.string.detail_sensor_windows_title),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        modifier = Modifier.semantics { heading() },
                    )
                    DetailRow(stringResource(R.string.detail_total_windows), s.totalSensorWindows.toString(), tabular = true)
                    DetailRow(stringResource(R.string.detail_accel_windows), s.accelWindows.toString(), tabular = true)
                    DetailRow(stringResource(R.string.detail_gyro_windows), s.gyroWindows.toString(), tabular = true)
                    DetailRow(stringResource(R.string.detail_light_windows), s.lightWindows.toString(), tabular = true)
                    DetailRow(stringResource(R.string.detail_proximity_windows), s.proximityWindows.toString(), tabular = true)
                    DetailRow(stringResource(R.string.detail_audio_windows), s.audioWindows.toString(), tabular = true)
                }
            }

            OutlinedTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                label = { Text(stringResource(R.string.records_edit_note)) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("record_note_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    shapes = ButtonDefaults.shapesFor(mediumHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(mediumHeight, hasStartIcon = true),
                    modifier = Modifier
                        .weight(1f)
                        .height(mediumHeight)
                        .testTag("delete_record_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(ButtonDefaults.iconSizeFor(mediumHeight)),
                    )
                    Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(mediumHeight)))
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = { onSaveNote(item, noteDraft) },
                    shapes = ButtonDefaults.shapesFor(mediumHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(mediumHeight, hasStartIcon = false),
                    modifier = Modifier
                        .weight(1f)
                        .height(mediumHeight)
                        .testTag("save_record_note_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_save),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.action_confirm_delete)) },
            text = { Text(stringResource(R.string.records_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete(item)
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("confirm_delete_record_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDelete = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    tabular: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = if (tabular) {
                MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
