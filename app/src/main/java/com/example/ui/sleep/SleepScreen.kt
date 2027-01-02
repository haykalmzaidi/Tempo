package com.example.ui.sleep

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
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
import com.example.media.MediaPreferences
import com.example.media.MediaSessionReader
import com.example.media.createMediaLinkIntent
import com.example.media.createNotificationListenerSettingsIntent
import com.example.util.DateTimeUtils

private data class SensorRowData(
    val icon: ImageVector,
    val label: String,
    val availability: StreamAvailability,
    val reading: String?,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SleepScreen(
    liveState: LiveSleepState,
    sessions: List<SleepSessionEntity>,
    nowMillis: Long,
    onFinalizeInterrupted: (SleepSessionEntity, String) -> Unit,
    onUpdateNotes: (Long, String, String) -> Unit,
    onDeleteSession: (Long, String) -> Unit,
    onRefreshAvailability: () -> Unit,
    onClearError: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val mediaPreferences = remember(context) { MediaPreferences(context) }
    val mediaSessionReader = remember(context) { MediaSessionReader(context) }

    fun checkNotifPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true

    var notifGranted by remember { mutableStateOf(checkNotifPermission()) }
    var notifPrompted by remember { mutableStateOf(false) }
    var pendingStartAfterPermission by remember { mutableStateOf(false) }
    var mediaAccessGranted by remember { mutableStateOf(mediaSessionReader.hasNotificationAccess()) }
    var mediaAutoPauseEnabled by remember { mutableStateOf(mediaPreferences.autoPauseEnabled) }
    var quietDelayMinutes by remember { mutableIntStateOf(mediaPreferences.quietDelayMinutes) }
    var pauseRemotePlayback by remember { mutableStateOf(mediaPreferences.pauseRemotePlayback) }
    var sleepMediaLink by remember { mutableStateOf(mediaPreferences.sleepMediaLink) }
    var showMediaSettingsSheet by remember { mutableStateOf(false) }
    var showMediaExplanation by remember { mutableStateOf(false) }
    var showMediaOpenError by remember { mutableStateOf(false) }
    var mediaLinkInvalid by remember { mutableStateOf(false) }

    var editingSession by remember { mutableStateOf<SleepSessionEntity?>(null) }
    var deletingSession by remember { mutableStateOf<SleepSessionEntity?>(null) }

    val msgSaved = stringResource(R.string.sleep_saved_snackbar)
    val msgUpdated = stringResource(R.string.sleep_updated_snackbar)
    val msgDeleted = stringResource(R.string.sleep_deleted_snackbar)

    fun openMediaAccessSettings() {
        context.startActivity(createNotificationListenerSettingsIntent())
    }

    fun openAppNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No settings activity available.
        }
    }

    fun requestMediaAutoPause(enabled: Boolean) {
        if (!enabled) {
            mediaAutoPauseEnabled = false
            mediaPreferences.autoPauseEnabled = false
        } else if (mediaPreferences.explanationAccepted) {
            mediaAutoPauseEnabled = true
            mediaPreferences.autoPauseEnabled = true
            if (!mediaAccessGranted) openMediaAccessSettings()
        } else {
            showMediaExplanation = true
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result[Manifest.permission.POST_NOTIFICATIONS] ?: checkNotifPermission()
        } else true
        notifPrompted = true
        if (pendingStartAfterPermission) {
            pendingStartAfterPermission = false
            SleepTrackingService.start(context)
        }
        onRefreshAvailability()
    }

    LifecycleResumeEffect(Unit) {
        notifGranted = checkNotifPermission()
        mediaAccessGranted = mediaSessionReader.hasNotificationAccess()
        mediaAutoPauseEnabled = mediaPreferences.autoPauseEnabled
        quietDelayMinutes = mediaPreferences.quietDelayMinutes
        pauseRemotePlayback = mediaPreferences.pauseRemotePlayback
        sleepMediaLink = mediaPreferences.sleepMediaLink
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
    )

    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val spatialFloatSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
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
            // Calm contextual notification notice (only shown after user declines or returns missing)
            item(key = "sleep_permissions") {
                AnimatedVisibility(
                    visible = !notifGranted && notifPrompted,
                    enter = fadeIn(effectsSpec) + scaleIn(spatialFloatSpec),
                    exit = fadeOut(effectsSpec) + scaleOut(spatialFloatSpec),
                ) {
                    Surface(
                        shape = heroShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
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
                                    imageVector = Icons.Outlined.NotificationsNone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = stringResource(R.string.sleep_permission_banner_title),
                                    style = MaterialTheme.typography.titleSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            Text(
                                text = stringResource(R.string.sleep_permission_notif_missing),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            TextButton(
                                onClick = ::openAppNotificationSettings,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("grant_sleep_permissions_button"),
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
                            val largeFont = LocalDensity.current.fontScale >= 1.3f
                            if (largeFont) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .testTag("finalize_interrupted_sleep_button"),
                                    ) {
                                        Text(stringResource(R.string.sleep_finalize))
                                    }
                                }
                            } else {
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
            }

            // Single dominant centered hero control (Pixel Clock / Wellbeing style)
            item(key = "sleep_hero") {
                Surface(
                    shape = heroShape,
                    color = if (liveState.isTracking) {
                        MaterialTheme.colorScheme.surfaceContainerLow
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
                            .padding(
                                horizontal = 24.dp,
                                vertical = if (liveState.isTracking) 16.dp else 32.dp,
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (liveState.isTracking) 12.dp else 16.dp),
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
                                Box(
                                    modifier = Modifier.size(56.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularWavyProgressIndicator(
                                        modifier = Modifier.size(56.dp),
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.Bedtime,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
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
                                        color = MaterialTheme.colorScheme.onSurface,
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.sleep_idle_title),
                                        style = MaterialTheme.typography.headlineMediumEmphasized,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }

                        // Balanced standard M3 Start/Stop button
                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (liveState.isTracking) {
                                    SleepTrackingService.stop(context)
                                } else if (
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !notifGranted &&
                                    !notifPrompted
                                ) {
                                    pendingStartAfterPermission = true
                                    permissionsLauncher.launch(
                                        arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                                    )
                                } else {
                                    SleepTrackingService.start(context)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (liveState.isTracking) {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = if (liveState.isTracking) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                },
                            ),
                            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag(if (liveState.isTracking) "stop_sleep_button" else "start_sleep_button"),
                        ) {
                            Icon(
                                imageVector = if (liveState.isTracking) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(ButtonDefaults.IconSize),
                            )
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text(
                                text = stringResource(
                                    if (liveState.isTracking) R.string.sleep_stop_tracking else R.string.sleep_start_tracking,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                    }
                }
            }

            // Playback section (separated from hardware live sensors)
            item(key = "header_playback") {
                Text(
                    text = stringResource(R.string.sleep_playback_title),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
                        .semantics { heading() },
                )
            }

            item(key = "media_auto_pause") {
                val mediaStatus = stringResource(
                    when {
                        !mediaAutoPauseEnabled -> R.string.media_status_off
                        mediaAccessGranted -> R.string.media_status_ready
                        else -> R.string.media_status_needs_access
                    },
                )
                val mediaDesc = stringResource(R.string.media_auto_pause_desc)
                SegmentedListItem(
                    onClick = { showMediaSettingsSheet = true },
                    shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                    colors = ListItemDefaults.segmentedColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    supportingContent = {
                        Text(
                            text = "$mediaStatus • $mediaDesc",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (mediaAutoPauseEnabled && !mediaAccessGranted) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = mediaAutoPauseEnabled,
                            onCheckedChange = ::requestMediaAutoPause,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.media_auto_pause_title),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Android 16 Settings-style segmented sensor group
            item(key = "header_sensors") {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sleep_sensor_status_title),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.sleep_bedside_sensor_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            itemsIndexed(sensorRows, key = { _, r -> r.label }) { index, row ->
                SensorSegmentedRow(
                    row = row,
                    index = index,
                    count = sensorRows.size,
                )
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Bedtime,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            text = stringResource(R.string.sleep_sessions_empty),
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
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

    if (showMediaSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showMediaSettingsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.media_settings_title),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.media_explanation_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.media_auto_pause_toggle),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = mediaAutoPauseEnabled,
                        onCheckedChange = ::requestMediaAutoPause,
                    )
                }

                Text(
                    text = stringResource(
                        R.string.media_quiet_delay_value,
                        quietDelayMinutes,
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                )
                val quietDelaySliderState = rememberSliderState(
                    value = quietDelayMinutes.toFloat(),
                    steps = MediaPreferences.MAX_QUIET_DELAY_MINUTES -
                        MediaPreferences.MIN_QUIET_DELAY_MINUTES - 1,
                    trackRange = MediaPreferences.MIN_QUIET_DELAY_MINUTES.toFloat()..
                        MediaPreferences.MAX_QUIET_DELAY_MINUTES.toFloat(),
                )
                Slider(
                    state = quietDelaySliderState,
                    onValueChange = { value ->
                        quietDelaySliderState.value = value
                        quietDelayMinutes = value.toInt()
                        mediaPreferences.quietDelayMinutes = quietDelayMinutes
                    },
                    enabled = mediaAutoPauseEnabled,
                    modifier = Modifier.testTag("media_quiet_delay_slider"),
                )

                if (mediaAutoPauseEnabled && !mediaAccessGranted) {
                    Text(
                        text = stringResource(R.string.media_notification_access_missing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(
                        onClick = {
                            openMediaAccessSettings()
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(stringResource(R.string.media_notification_access))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.media_remote_playback_toggle),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = pauseRemotePlayback,
                        onCheckedChange = {
                            pauseRemotePlayback = it
                            mediaPreferences.pauseRemotePlayback = it
                        },
                    )
                }

                OutlinedTextField(
                    value = sleepMediaLink,
                    onValueChange = {
                        sleepMediaLink = it
                        mediaLinkInvalid = false
                    },
                    label = { Text(stringResource(R.string.media_link_label)) },
                    supportingText = {
                        Text(
                            stringResource(
                                if (mediaLinkInvalid) {
                                    R.string.media_link_invalid
                                } else {
                                    R.string.media_link_supporting
                                },
                            ),
                        )
                    },
                    isError = mediaLinkInvalid,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sleep_media_link_input"),
                )
                Button(
                    onClick = {
                        if (mediaPreferences.saveSleepMediaLink(sleepMediaLink)) {
                            sleepMediaLink = mediaPreferences.sleepMediaLink
                            mediaLinkInvalid = false
                        } else {
                            mediaLinkInvalid = true
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("save_sleep_media_link_button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }

                if (sleepMediaLink.isNotBlank()) {
                    FilledTonalButton(
                        onClick = {
                            try {
                                context.startActivity(createMediaLinkIntent(sleepMediaLink))
                            } catch (_: ActivityNotFoundException) {
                                showMediaOpenError = true
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.media_open_link))
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showMediaExplanation) {
        AlertDialog(
            onDismissRequest = { showMediaExplanation = false },
            title = { Text(stringResource(R.string.media_explanation_title)) },
            text = { Text(stringResource(R.string.media_explanation_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showMediaExplanation = false
                        mediaPreferences.explanationAccepted = true
                        mediaPreferences.autoPauseEnabled = true
                        mediaAutoPauseEnabled = true
                        if (!mediaAccessGranted) {
                            openMediaAccessSettings()
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_continue))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMediaExplanation = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showMediaOpenError) {
        AlertDialog(
            onDismissRequest = { showMediaOpenError = false },
            title = { Text(stringResource(R.string.media_open_failed_title)) },
            text = { Text(stringResource(R.string.media_open_failed_message)) },
            confirmButton = {
                TextButton(
                    onClick = { showMediaOpenError = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_close))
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
        StreamAvailability.ACTIVE -> row.reading ?: stringResource(R.string.sleep_status_active)
        StreamAvailability.AVAILABLE -> stringResource(R.string.sleep_status_available)
        StreamAvailability.MISSING_HARDWARE -> stringResource(R.string.sleep_status_missing)
        StreamAvailability.UNAVAILABLE -> stringResource(R.string.sleep_status_unavailable)
    }
    val statusColor = when (row.availability) {
        StreamAvailability.ACTIVE -> MaterialTheme.colorScheme.primary
        StreamAvailability.AVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
        StreamAvailability.MISSING_HARDWARE,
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
            maxLines = 2,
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

    val duration = session.trackingEndMillis?.let {
        DateTimeUtils.formatCompactDuration(
            context,
            (it - session.trackingStartMillis).coerceAtLeast(0L),
        )
    }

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
                    text = duration ?: stringResource(R.string.detail_tracking_active),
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
