package com.example.ui.trackers

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GoalEntity
import com.example.data.TempoRepository
import com.example.data.TrackerDisplayFormat
import com.example.data.TrackerEntity
import com.example.media.createMediaLinkIntent
import com.example.util.DateTimeUtils
import com.example.util.TrackerDurationFormatter

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrackersScreen(
    trackers: List<TrackerEntity>,
    goals: List<GoalEntity>,
    nowMillis: Long,
    openCreateDialog: Boolean,
    onDismissCreateDialog: () -> Unit,
    onSaveTracker: (
        editing: TrackerEntity?,
        name: String,
        category: String,
        notes: String,
        displayFormat: TrackerDisplayFormat,
        mediaLink: String,
        linkedGoalId: Long?,
        targetDurationMillis: Long?,
        startImmediately: Boolean,
        feedback: String,
    ) -> Unit,
    onUpdateFormat: (TrackerEntity, TrackerDisplayFormat) -> Unit,
    onToggleRunning: (TrackerEntity) -> Unit,
    onResetTracker: (TrackerEntity, String) -> Unit,
    onLogMilestone: (TrackerEntity, String, String) -> Unit,
    onDeleteTracker: (TrackerEntity, String) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var editingTracker by remember { mutableStateOf<TrackerEntity?>(null) }
    var deletingTracker by remember { mutableStateOf<TrackerEntity?>(null) }
    var resettingTracker by remember { mutableStateOf<TrackerEntity?>(null) }
    var milestoneTracker by remember { mutableStateOf<TrackerEntity?>(null) }

    val msgSaved = stringResource(R.string.tracker_saved_snackbar)
    val msgMilestone = stringResource(R.string.tracker_milestone_snackbar)
    val msgReset = stringResource(R.string.tracker_reset_snackbar)
    val msgDeleted = stringResource(R.string.tracker_deleted_snackbar)

    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    AnimatedContent(
        targetState = trackers.isEmpty(),
        transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
        label = "trackers_empty_toggle",
        modifier = Modifier.fillMaxSize(),
    ) { isEmpty ->
        if (isEmpty) {
            EmptyTrackersState(modifier = Modifier.fillMaxSize())
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(trackers, key = { _, t -> t.id }) { _, tracker ->
                        TrackerHeroModule(
                            tracker = tracker,
                            goals = goals,
                            nowMillis = nowMillis,
                            onFormatSelected = { fmt -> onUpdateFormat(tracker, fmt) },
                            onToggleRunning = { onToggleRunning(tracker) },
                            onMilestone = { milestoneTracker = tracker },
                            onReset = { resettingTracker = tracker },
                            onEdit = { editingTracker = tracker },
                            onDelete = { deletingTracker = tracker },
                        )
                    }
                    item(key = "trackers_bottom_spacer") {
                        Spacer(modifier = Modifier.height(96.dp))
                    }
                }
            }
        }
    }

    if (openCreateDialog || editingTracker != null) {
        TrackerEditorDialog(
            editing = editingTracker,
            goals = goals,
            onDismiss = {
                editingTracker = null
                onDismissCreateDialog()
            },
            onSave = { name, category, notes, format, mediaLink, linkedGoalId, targetDurationMillis, startImmediately ->
                onSaveTracker(
                    editingTracker,
                    name,
                    category,
                    notes,
                    format,
                    mediaLink,
                    linkedGoalId,
                    targetDurationMillis,
                    startImmediately,
                    msgSaved,
                )
                editingTracker = null
                onDismissCreateDialog()
            },
        )
    }

    milestoneTracker?.let { target ->
        var note by remember(target) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { milestoneTracker = null },
            title = { Text(stringResource(R.string.tracker_milestone_dialog_title)) },
            text = {
                Column(
                    modifier = Modifier.imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val elapsed = TempoRepository.computeTrackerElapsed(target, nowMillis)
                    val format = TrackerDisplayFormat.valueOf(target.displayFormat)
                    Text(
                        text = stringResource(
                            R.string.tracker_milestone_header_format,
                            target.name,
                            TrackerDurationFormatter.format(context, elapsed, format),
                        ),
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(stringResource(R.string.tracker_milestone_note_label)) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("milestone_note_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLogMilestone(target, note, msgMilestone)
                        milestoneTracker = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("confirm_milestone_button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { milestoneTracker = null },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    resettingTracker?.let { target ->
        AlertDialog(
            onDismissRequest = { resettingTracker = null },
            title = { Text(stringResource(R.string.tracker_reset_title)) },
            text = { Text(stringResource(R.string.tracker_reset_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onResetTracker(target, msgReset)
                        resettingTracker = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("confirm_reset_tracker_button"),
                ) {
                    Text(stringResource(R.string.action_reset))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { resettingTracker = null },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deletingTracker?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingTracker = null },
            title = { Text(stringResource(R.string.action_confirm_delete)) },
            text = { Text(stringResource(R.string.tracker_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTracker(target, msgDeleted)
                        deletingTracker = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("confirm_delete_tracker_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingTracker = null },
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
private fun TrackerHeroModule(
    tracker: TrackerEntity,
    goals: List<GoalEntity>,
    nowMillis: Long,
    onFormatSelected: (TrackerDisplayFormat) -> Unit,
    onToggleRunning: () -> Unit,
    onMilestone: () -> Unit,
    onReset: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }
    var showMediaOpenError by remember { mutableStateOf(false) }

    val format = TrackerDisplayFormat.valueOf(tracker.displayFormat)
    val elapsedMillis = TempoRepository.computeTrackerElapsed(tracker, nowMillis)
    val formatted = remember(context, elapsedMillis, format) {
        TrackerDurationFormatter.format(context, elapsedMillis, format)
    }
    val linkedGoal = goals.firstOrNull { it.id == tracker.linkedGoalId }

    val containerShape = ListItemDefaults.segmentedShapes(index = 0, count = 1).shape
    val mediumHeight = ButtonDefaults.MediumContainerHeight

    Surface(
        shape = containerShape,
        color = if (tracker.isRunning) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
            .testTag("tracker_card_${tracker.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top metadata row + overflow menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = tracker.name,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val statusLabel = stringResource(
                        if (tracker.isRunning) R.string.tracker_status_running else R.string.tracker_status_paused,
                    )
                    val meta = if (tracker.category.isNotBlank()) {
                        stringResource(R.string.tracker_meta_format, statusLabel, tracker.category)
                    } else {
                        statusLabel
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (tracker.isRunning) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("tracker_menu_${tracker.id}"),
                    ) {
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
                                leadingIcon = {
                                    Icon(imageVector = Icons.Outlined.Edit, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                },
                                modifier = Modifier.testTag("edit_tracker_${tracker.id}"),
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
                                modifier = Modifier.testTag("delete_tracker_${tracker.id}"),
                            )
                        }
                    }
                }
            }

            // Hero elapsed readout
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = formatted,
                    style = (if (format == TrackerDisplayFormat.HYBRID) {
                        MaterialTheme.typography.displaySmallEmphasized
                    } else {
                        MaterialTheme.typography.displayMediumEmphasized
                    }).copy(fontFeatureSettings = "tnum"),
                    color = if (tracker.isRunning) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                tracker.startedAtMillis?.takeIf { tracker.isRunning }?.let { start ->
                    Text(
                        text = stringResource(
                            R.string.tracker_started_at,
                            DateTimeUtils.formatLocalDateTime(context, start),
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            tracker.targetDurationMillis?.takeIf { it > 0L }?.let { targetMillis ->
                val progress = (elapsedMillis.toFloat() / targetMillis).coerceIn(0f, 1f)
                val targetLabel = if (linkedGoal == null) {
                    stringResource(R.string.tracker_target_label)
                } else {
                    linkedGoal.name
                }
                LinearWavyProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Text(
                    text = if (elapsedMillis >= targetMillis) {
                        stringResource(R.string.tracker_goal_target_reached, targetLabel)
                    } else {
                        stringResource(
                            R.string.tracker_goal_target_format,
                            targetLabel,
                            TrackerDurationFormatter.format(context, targetMillis - elapsedMillis, format),
                        )
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (elapsedMillis >= targetMillis) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Connected Expressive ButtonGroup for format selection
            val formats = TrackerDisplayFormat.entries
            val formatLabels = formats.map { option ->
                stringResource(
                    when (option) {
                        TrackerDisplayFormat.HMS -> R.string.tracker_format_hms
                        TrackerDisplayFormat.DAYS -> R.string.tracker_format_days
                        TrackerDisplayFormat.YEARS -> R.string.tracker_format_years
                        TrackerDisplayFormat.HYBRID -> R.string.tracker_format_hybrid
                    },
                )
            }
            val leadingShapes = ButtonGroupDefaults.connectedLeadingButtonShapes()
            val middleShapes = ButtonGroupDefaults.connectedMiddleButtonShapes()
            val trailingShapes = ButtonGroupDefaults.connectedTrailingButtonShapes()
            ButtonGroup(
                overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                modifier = Modifier.fillMaxWidth(),
            ) {
                formats.forEachIndexed { index, option ->
                    val label = formatLabels[index]
                    val shapes = when (index) {
                        0 -> leadingShapes
                        formats.lastIndex -> trailingShapes
                        else -> middleShapes
                    }
                    customItem(
                        buttonGroupContent = {
                            ToggleButton(
                                checked = format == option,
                                onCheckedChange = {
                                    if (format != option) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onFormatSelected(option)
                                    }
                                },
                                shapes = shapes,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp),
                            ) {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        },
                        menuContent = { state ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onFormatSelected(option)
                                    state.dismiss()
                                },
                            )
                        },
                    )
                }
            }

            if (tracker.notes.isNotBlank()) {
                Text(
                    text = tracker.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (tracker.mediaLink.isNotBlank()) {
                FilledTonalButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        try {
                            context.startActivity(createMediaLinkIntent(tracker.mediaLink))
                        } catch (_: android.content.ActivityNotFoundException) {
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
                    Text(
                        text = stringResource(R.string.media_open_link),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Dominant Expressive Play/Pause pill + compact tonal icon actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggleRunning()
                    },
                    shapes = ButtonDefaults.shapesFor(mediumHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(mediumHeight, hasStartIcon = true),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = mediumHeight)
                        .testTag("toggle_tracker_${tracker.id}"),
                ) {
                    Icon(
                        imageVector = if (tracker.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.iconSizeFor(mediumHeight)),
                    )
                    Spacer(Modifier.size(ButtonDefaults.iconSpacingFor(mediumHeight)))
                    Text(
                        text = stringResource(
                            when {
                                tracker.isRunning -> R.string.action_pause
                                elapsedMillis > 0L -> R.string.action_resume
                                else -> R.string.action_start
                            },
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMilestone()
                    },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier
                        .size(mediumHeight)
                        .testTag("milestone_tracker_${tracker.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = stringResource(R.string.tracker_log_milestone),
                    )
                }

                FilledTonalIconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onReset()
                    },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier
                        .size(mediumHeight)
                        .testTag("reset_tracker_${tracker.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.action_reset),
                    )
                }
            }

            if (showMediaOpenError) {
                AlertDialog(
                    onDismissRequest = { showMediaOpenError = false },
                    title = { Text(stringResource(R.string.media_open_failed_title)) },
                    text = { Text(stringResource(R.string.media_open_failed_message)) },
                    confirmButton = {
                        TextButton(onClick = { showMediaOpenError = false }, shapes = ButtonDefaults.shapes()) {
                            Text(stringResource(R.string.action_close))
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyTrackersState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Timer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.trackers_empty_title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
    }
}
