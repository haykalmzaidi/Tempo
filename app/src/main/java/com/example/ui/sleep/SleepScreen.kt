package com.example.ui.sleep

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.R
import com.example.data.SleepSessionEntity
import com.example.sleep.LiveSleepState
import com.example.sleep.SleepTrackingService
import com.example.sleep.StreamAvailability
import com.example.util.DateTimeUtils

private data class SensorRowData(
    val icon: ImageVector,
    val label: String,
    val availability: StreamAvailability,
    val reading: String?,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SleepScreen(
    liveState: LiveSleepState,
    sessions: List<SleepSessionEntity>,
    nowMillis: Long,
    onStartInAppSensorOnly: () -> Unit,
    onStopInApp: (String) -> Unit,
    onFinalizeInterrupted: (SleepSessionEntity, String) -> Unit,
    onUpdateNotes: (Long, String, String) -> Unit,
    onDeleteSession: (Long, String) -> Unit,
    onRefreshAvailability: () -> Unit,
    onClearError: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    fun checkMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun checkNotifPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true

    var micGranted by remember { mutableStateOf(checkMicPermission()) }
    var notifGranted by remember { mutableStateOf(checkNotifPermission()) }
    var pendingStartAfterPermission by remember { mutableStateOf(false) }

    var editingSession by remember { mutableStateOf<SleepSessionEntity?>(null) }
    var deletingSession by remember { mutableStateOf<SleepSessionEntity?>(null) }

    val msgSaved = stringResource(R.string.sleep_saved_snackbar)
    val msgUpdated = stringResource(R.string.sleep_updated_snackbar)
    val msgDeleted = stringResource(R.string.sleep_deleted_snackbar)

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val micNowGranted = result[Manifest.permission.RECORD_AUDIO] ?: checkMicPermission()
        micGranted = micNowGranted
        notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result[Manifest.permission.POST_NOTIFICATIONS] ?: checkNotifPermission()
        } else true
        onRefreshAvailability()

        if (pendingStartAfterPermission && micNowGranted && !liveState.isTracking) {
            pendingStartAfterPermission = false
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            SleepTrackingService.start(context)
        } else {
            pendingStartAfterPermission = false
        }
    }

    LifecycleResumeEffect(Unit) {
        micGranted = checkMicPermission()
        notifGranted = checkNotifPermission()
        onRefreshAvailability()
        onPauseOrDispose { }
    }

    val interruptedSession = remember(sessions, liveState.isTracking, liveState.activeSessionId) {
        if (liveState.isTracking) null
        else sessions.firstOrNull { it.isActive }
    }
    val savedSessions = remember(sessions) {
        sessions.filter { !it.isActive }
    }

    val sensorRows = listOf(
        SensorRowData(
            icon = Icons.Outlined.Sensors,
            label = stringResource(R.string.sleep_sensor_accel),
            availability = liveState.availability.accelerometer,
            reading = liveState.latestReadings.latestAccelMagnitude?.let {
                stringResource(R.string.sleep_sensor_reading_accel, it)
            },
        ),
        SensorRowData(
            icon = Icons.Outlined.Sensors,
            label = stringResource(R.string.sleep_sensor_gyro),
            availability = liveState.availability.gyroscope,
            reading = liveState.latestReadings.latestGyroMagnitude?.let {
                stringResource(R.string.sleep_sensor_reading_gyro, it)
            },
        ),
        SensorRowData(
            icon = Icons.Outlined.LightMode,
            label = stringResource(R.string.sleep_sensor_light),
            availability = liveState.availability.light,
            reading = liveState.latestReadings.latestLightLux?.let {
                stringResource(R.string.sleep_sensor_reading_light, it)
            },
        ),
        SensorRowData(
            icon = Icons.Outlined.Sensors,
            label = stringResource(R.string.sleep_sensor_proximity),
            availability = liveState.availability.proximity,
            reading = liveState.latestReadings.latestProximityNear?.let {
                stringResource(if (it) R.string.sleep_proximity_near else R.string.sleep_proximity_far)
            },
        ),
        SensorRowData(
            icon = Icons.Outlined.GraphicEq,
            label = stringResource(R.string.sleep_sensor_mic),
            availability = liveState.availability.microphone,
            reading = liveState.latestReadings.latestAudioRmsDb?.let {
                stringResource(R.string.sleep_sensor_reading_mic, it)
            },
        ),
    )

    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val spatialFloatSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val largeHeight = ButtonDefaults.LargeContainerHeight
    val heroShape = ListItemDefaults.segmentedShapes(index = 0, count = 1).shape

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
            // Permission alert (only when actually missing)
            item(key = "sleep_permissions") {
                AnimatedVisibility(
                    visible = !micGranted || !notifGranted,
                    enter = fadeIn(effectsSpec) + scaleIn(spatialFloatSpec),
                    exit = fadeOut(effectsSpec) + scaleOut(spatialFloatSpec),
                ) {
                    Surface(
                        shape = heroShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = stringResource(R.string.sleep_permission_banner_title),
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            if (!micGranted) {
                                Text(
                                    text = stringResource(R.string.sleep_permission_mic_missing),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            if (!notifGranted) {
                                Text(
                                    text = stringResource(R.string.sleep_permission_notif_missing),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                            Button(
                                onClick = {
                                    pendingStartAfterPermission = false
                                    val toRequest = buildList {
                                        if (!micGranted) add(Manifest.permission.RECORD_AUDIO)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                                            add(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    if (toRequest.isNotEmpty()) {
                                        permissionsLauncher.launch(toRequest.toTypedArray())
                                    }
                                },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.testTag("grant_sleep_permissions_button"),
                            ) {
                                Text(stringResource(R.string.action_grant_permission))
                            }
                        }
                    }
                }
            }

            // Runtime error banner (only when non-null)
            item(key = "sleep_error") {
                AnimatedVisibility(
                    visible = liveState.statusError != null,
                    enter = fadeIn(effectsSpec),
                    exit = fadeOut(effectsSpec),
                ) {
                    liveState.statusError?.let { err ->
                        Surface(
                            shape = heroShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onClearError,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text(stringResource(R.string.action_close))
                                }
                            }
                        }
                    }
                }
            }

            // Interrupted session recovery (only when orphaned session exists)
            item(key = "sleep_interrupted") {
                AnimatedVisibility(
                    visible = interruptedSession != null,
                    enter = fadeIn(effectsSpec),
                    exit = fadeOut(effectsSpec),
                ) {
                    interruptedSession?.let { orphan ->
                        Surface(
                            shape = heroShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.sleep_interrupted_title),
                                        style = MaterialTheme.typography.titleSmallEmphasized,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.sleep_interrupted_started_at,
                                            DateTimeUtils.formatLocalDateTime(context, orphan.trackingStartMillis),
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onFinalizeInterrupted(orphan, msgSaved)
                                    },
                                    shapes = ButtonDefaults.shapes(),
                                    modifier = Modifier.testTag("finalize_interrupted_sleep_button"),
                                ) {
                                    Text(stringResource(R.string.sleep_finalize))
                                }
                            }
                        }
                    }
                }
            }

            // Single dominant centered hero control (Pixel Clock / Wellbeing style)
            item(key = "sleep_hero") {
                Surface(
                    shape = heroShape,
                    color = if (liveState.isTracking) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AnimatedContent(
                            targetState = liveState.isTracking,
                            transitionSpec = {
                                (fadeIn(effectsSpec) + scaleIn(spatialFloatSpec)) togetherWith
                                    (fadeOut(effectsSpec) + scaleOut(spatialFloatSpec))
                            },
                            label = "sleep_hero_icon",
                        ) { tracking ->
                            if (tracking) {
                                CircularWavyProgressIndicator(modifier = Modifier.size(56.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Bedtime,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                        }

                        AnimatedContent(
                            targetState = liveState.isTracking && liveState.trackingStartMillis != null,
                            transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                            label = "sleep_hero_readout",
                        ) { active ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (active && liveState.trackingStartMillis != null) {
                                    val elapsed = (nowMillis - liveState.trackingStartMillis).coerceAtLeast(0L)
                                    Text(
                                        text = DateTimeUtils.formatCompactDuration(context, elapsed),
                                        style = MaterialTheme.typography.displayMediumEmphasized.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.sleep_tracking_started_value,
                                            DateTimeUtils.formatLocalTimeWithSeconds(context, liveState.trackingStartMillis),
                                        ),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    val onsetText = liveState.latestInference?.estimatedSleepOnsetMillis?.let {
                                        stringResource(
                                            R.string.sleep_estimated_onset_conf_value,
                                            DateTimeUtils.formatLocalTimeWithSeconds(context, it),
                                            liveState.latestInference.confidencePercent,
                                        )
                                    } ?: stringResource(R.string.sleep_onset_pending)
                                    Text(
                                        text = stringResource(R.string.sleep_estimated_onset_value, onsetText) +
                                            " · " +
                                            pluralStringResource(
                                                R.plurals.sleep_windows_recorded,
                                                liveState.windowsRecorded,
                                                liveState.windowsRecorded,
                                            ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        textAlign = TextAlign.Center,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.sleep_idle_title),
                                        style = MaterialTheme.typography.headlineMediumEmphasized,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.sleep_idle_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        // Dominant pill-shaped Expressive Start/Stop button
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (liveState.isTracking) {
                                    if (liveState.isForegroundServiceActive) {
                                        SleepTrackingService.stop(context)
                                    } else {
                                        onStopInApp(msgSaved)
                                    }
                                } else if (micGranted) {
                                    SleepTrackingService.start(context)
                                } else {
                                    pendingStartAfterPermission = true
                                    val toRequest = buildList {
                                        add(Manifest.permission.RECORD_AUDIO)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                                            add(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    }
                                    permissionsLauncher.launch(toRequest.toTypedArray())
                                }
                            },
                            shapes = ButtonDefaults.shapesFor(largeHeight),
                            contentPadding = ButtonDefaults.contentPaddingFor(largeHeight, hasStartIcon = true),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(largeHeight)
                                .testTag(if (liveState.isTracking) "stop_sleep_button" else "start_sleep_button"),
                        ) {
                            Icon(
                                imageVector = if (liveState.isTracking) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.iconSizeFor(largeHeight)),
                            )
                            Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(largeHeight)))
                            Text(
                                text = stringResource(
                                    if (liveState.isTracking) R.string.sleep_stop_tracking else R.string.sleep_start_tracking,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (!liveState.isTracking && !micGranted) {
                            TextButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onStartInAppSensorOnly()
                                },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.testTag("start_sleep_sensor_only_button"),
                            ) {
                                Text(stringResource(R.string.sleep_sensor_only_mode))
                            }
                        }
                    }
                }
            }

            // Android 16 Settings-style segmented sensor group
            item(key = "header_sensors") {
                Text(
                    text = stringResource(R.string.sleep_sensor_status_title),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
                        .semantics { heading() },
                )
            }

            itemsIndexed(sensorRows, key = { _, r -> r.label }) { index, row ->
                SensorSegmentedRow(
                    row = row,
                    index = index,
                    count = sensorRows.size,
                )
            }

            if (liveState.availability.detailNote.isNotBlank()) {
                item(key = "sensor_detail_note") {
                    Text(
                        text = liveState.availability.detailNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            // History segmented group
            item(key = "header_sessions") {
                Text(
                    text = stringResource(R.string.sleep_sessions_title),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
                        .semantics { heading() },
                )
            }

            if (savedSessions.isEmpty()) {
                item(key = "sessions_empty") {
                    Text(
                        text = stringResource(R.string.sleep_sessions_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            } else {
                itemsIndexed(savedSessions, key = { _, s -> s.id }) { index, session ->
                    SleepSessionSegmentedRow(
                        session = session,
                        index = index,
                        count = savedSessions.size,
                        onEdit = { editingSession = session },
                        onDelete = { deletingSession = session },
                    )
                }
            }

            item(key = "sleep_bottom_spacer") {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    editingSession?.let { target ->
        var notes by remember(target) { mutableStateOf(target.notes) }
        AlertDialog(
            onDismissRequest = { editingSession = null },
            title = { Text(stringResource(R.string.sleep_edit_session)) },
            text = {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.sleep_session_notes)) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .testTag("sleep_notes_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateNotes(target.id, notes, msgUpdated)
                        editingSession = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("save_sleep_notes_button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingSession = null },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deletingSession?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            title = { Text(stringResource(R.string.action_confirm_delete)) },
            text = { Text(stringResource(R.string.sleep_delete_session_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSession(target.id, msgDeleted)
                        deletingSession = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("confirm_delete_sleep_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingSession = null },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SensorSegmentedRow(
    row: SensorRowData,
    index: Int,
    count: Int,
) {
    val statusText = when (row.availability) {
        StreamAvailability.ACTIVE -> row.reading ?: stringResource(R.string.sleep_status_listening)
        StreamAvailability.AVAILABLE -> stringResource(R.string.sleep_status_available)
        StreamAvailability.MISSING_HARDWARE -> stringResource(R.string.sleep_status_missing)
        StreamAvailability.PERMISSION_DENIED -> stringResource(R.string.sleep_status_denied)
        StreamAvailability.UNAVAILABLE -> stringResource(R.string.sleep_status_unavailable)
    }
    val statusColor = when (row.availability) {
        StreamAvailability.ACTIVE -> MaterialTheme.colorScheme.primary
        StreamAvailability.AVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
        StreamAvailability.MISSING_HARDWARE,
        StreamAvailability.PERMISSION_DENIED,
        StreamAvailability.UNAVAILABLE,
        -> MaterialTheme.colorScheme.error
    }

    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        leadingContent = {
            Icon(
                imageVector = row.icon,
                contentDescription = null,
                tint = statusColor,
            )
        },
        trailingContent = {
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) {
        Text(
            text = row.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepSessionSegmentedRow(
    session: SleepSessionEntity,
    index: Int,
    count: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    val timeRange = session.trackingEndMillis?.let { end ->
        stringResource(
            R.string.sleep_tracking_range_value,
            DateTimeUtils.formatLocalTime(context, session.trackingStartMillis),
            DateTimeUtils.formatLocalTime(context, end),
        )
    } ?: stringResource(
        R.string.sleep_tracking_started_value,
        DateTimeUtils.formatLocalTime(context, session.trackingStartMillis),
    )

    val onsetText = session.estimatedSleepOnsetMillis?.let {
        DateTimeUtils.formatLocalTime(context, it)
    } ?: stringResource(R.string.sleep_onset_pending)

    SegmentedListItem(
        onClick = onEdit,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.testTag("sleep_session_card_${session.id}"),
        overlineContent = {
            Text(
                text = timeRange,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.sleep_estimated_onset_value, onsetText) +
                        (session.estimatedWakeMillis?.let { wake ->
                            " · " + stringResource(
                                R.string.sleep_estimated_wake_value,
                                DateTimeUtils.formatLocalTime(context, wake),
                            )
                        } ?: ""),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.sleep_session_stats_format,
                        session.totalSensorWindows,
                        session.confidencePercent,
                        session.restlessnessCount,
                        session.totalSensorWindows,
                    ),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (session.notes.isNotBlank()) {
                    Text(
                        text = session.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.action_more),
                    )
                }
                DropdownMenuPopup(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuGroup(shapes = MenuDefaults.groupShapes()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.action_delete),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        },
    ) {
        Text(
            text = DateTimeUtils.formatLocalDate(context, session.trackingStartMillis),
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
