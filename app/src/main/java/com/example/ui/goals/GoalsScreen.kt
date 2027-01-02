package com.example.ui.goals

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.CalendarContract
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GoalEntity
import com.example.data.GoalScheduleMode
import com.example.data.GoalStatus
import com.example.util.GoalScheduleCalculator

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GoalsScreen(
    goals: List<GoalEntity>,
    nowMillis: Long,
    openCreateDialog: Boolean,
    onDismissCreateDialog: () -> Unit,
    onSaveGoal: (
        editing: GoalEntity?,
        name: String,
        category: String,
        notes: String,
        scheduleMode: GoalScheduleMode,
        startDateUtcMillis: Long?,
        endDateUtcMillis: Long?,
        windowStartMinute: Int?,
        windowEndMinute: Int?,
        repeatDaysMask: Int,
        feedback: String,
    ) -> Unit,
    onTogglePause: (GoalEntity) -> Unit,
    onCompleteGoal: (GoalEntity, String) -> Unit,
    onDeleteGoal: (GoalEntity, String) -> Unit,
    isLoaded: Boolean = true,
) {
    var editingGoal by remember { mutableStateOf<GoalEntity?>(null) }
    var deletingGoal by remember { mutableStateOf<GoalEntity?>(null) }

    val msgUpdated = stringResource(R.string.goal_updated_snackbar)
    val msgCompleted = stringResource(R.string.goal_completed_snackbar)
    val msgDeleted = stringResource(R.string.goal_deleted_snackbar)

    val goalsByStatus = remember(goals) {
        goals.groupBy { GoalStatus.valueOf(it.status) }
    }
    val activeGoals = goalsByStatus[GoalStatus.ACTIVE].orEmpty()
    val pausedGoals = goalsByStatus[GoalStatus.PAUSED].orEmpty()
    val completedGoals = goalsByStatus[GoalStatus.COMPLETED].orEmpty()

    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    val viewState = when {
        !isLoaded -> 0
        goals.isEmpty() -> 1
        else -> 2
    }

    AnimatedContent(
        targetState = viewState,
        transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
        label = "goals_empty_toggle",
        modifier = Modifier.fillMaxSize(),
    ) { state ->
        if (state == 0) {
            Box(modifier = Modifier.fillMaxSize())
        } else if (state == 1) {
            EmptyGoalsState(modifier = Modifier.fillMaxSize())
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
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    if (activeGoals.isNotEmpty()) {
                        item(key = "header_active") {
                            GoalSectionHeader(text = stringResource(R.string.goals_section_active))
                        }
                        itemsIndexed(activeGoals, key = { _, g -> g.id }) { index, goal ->
                            GoalSegmentedItem(
                                goal = goal,
                                index = index,
                                count = activeGoals.size,
                                nowMillis = nowMillis,
                                onEdit = { editingGoal = goal },
                                onTogglePause = { onTogglePause(goal) },
                                onComplete = { onCompleteGoal(goal, msgCompleted) },
                                onDelete = { deletingGoal = goal },
                            )
                        }
                    }

                    if (pausedGoals.isNotEmpty()) {
                        item(key = "header_paused") {
                            GoalSectionHeader(
                                text = stringResource(R.string.goals_section_paused),
                                modifier = Modifier.padding(top = if (activeGoals.isNotEmpty()) 16.dp else 0.dp),
                            )
                        }
                        itemsIndexed(pausedGoals, key = { _, g -> g.id }) { index, goal ->
                            GoalSegmentedItem(
                                goal = goal,
                                index = index,
                                count = pausedGoals.size,
                                nowMillis = nowMillis,
                                onEdit = { editingGoal = goal },
                                onTogglePause = { onTogglePause(goal) },
                                onComplete = { onCompleteGoal(goal, msgCompleted) },
                                onDelete = { deletingGoal = goal },
                            )
                        }
                    }

                    if (completedGoals.isNotEmpty()) {
                        item(key = "header_completed") {
                            GoalSectionHeader(
                                text = stringResource(R.string.goals_section_completed),
                                modifier = Modifier.padding(
                                    top = if (activeGoals.isNotEmpty() || pausedGoals.isNotEmpty()) 16.dp else 0.dp,
                                ),
                            )
                        }
                        itemsIndexed(completedGoals, key = { _, g -> g.id }) { index, goal ->
                            GoalSegmentedItem(
                                goal = goal,
                                index = index,
                                count = completedGoals.size,
                                nowMillis = nowMillis,
                                onEdit = { editingGoal = goal },
                                onTogglePause = { onTogglePause(goal) },
                                onComplete = { onCompleteGoal(goal, msgCompleted) },
                                onDelete = { deletingGoal = goal },
                            )
                        }
                    }

                    item(key = "goals_bottom_spacer") {
                        Spacer(modifier = Modifier.height(96.dp))
                    }
                }
            }
        }
    }

    if (openCreateDialog || editingGoal != null) {
        GoalEditorDialog(
            editing = editingGoal,
            onDismiss = {
                editingGoal = null
                onDismissCreateDialog()
            },
            onSave = { name, category, notes, mode, startUtc, endUtc, startMin, endMin, repeatMask ->
                onSaveGoal(
                    editingGoal,
                    name,
                    category,
                    notes,
                    mode,
                    startUtc,
                    endUtc,
                    startMin,
                    endMin,
                    repeatMask,
                    if (editingGoal == null) "" else msgUpdated,
                )
                editingGoal = null
                onDismissCreateDialog()
            },
        )
    }

    deletingGoal?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingGoal = null },
            title = { Text(stringResource(R.string.action_confirm_delete)) },
            text = { Text(stringResource(R.string.goal_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteGoal(target, msgDeleted)
                        deletingGoal = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.testTag("confirm_delete_goal_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingGoal = null },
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
private fun GoalSectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmallEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GoalSegmentedItem(
    goal: GoalEntity,
    index: Int,
    count: Int,
    nowMillis: Long,
    onEdit: () -> Unit,
    onTogglePause: () -> Unit,
    onComplete: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }
    var calendarInsertUnavailable by remember { mutableStateOf(false) }

    val snapshot = remember(goal, nowMillis, context) {
        GoalScheduleCalculator.calculate(goal, nowMillis, context)
    }
    val status = GoalStatus.valueOf(goal.status)
    val mode = GoalScheduleMode.valueOf(goal.scheduleMode)
    val modeLabel = when (mode) {
        GoalScheduleMode.DATE_RANGE -> stringResource(R.string.goal_mode_label_date_range)
        GoalScheduleMode.DEADLINE -> stringResource(R.string.goal_mode_label_deadline)
        GoalScheduleMode.CLOCK_WINDOW -> stringResource(R.string.goal_mode_label_clock_window)
        GoalScheduleMode.HYBRID -> stringResource(R.string.goal_mode_label_hybrid)
    }
    val progressPercent = (snapshot.progress * 100f).toInt()

    val itemColors = ListItemDefaults.segmentedColors(
        containerColor = if (status == GoalStatus.COMPLETED) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
    )

    SegmentedListItem(
        onClick = onEdit,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = itemColors,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
            .testTag("goal_card_${goal.id}"),
        leadingContent = {
            FilledTonalIconButton(
                onClick = {
                    haptics.performHapticFeedback(
                        if (status == GoalStatus.COMPLETED) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress,
                    )
                    if (status == GoalStatus.COMPLETED) onTogglePause() else onComplete()
                },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.testTag(
                    if (status == GoalStatus.COMPLETED) "reopen_goal_${goal.id}" else "complete_goal_${goal.id}",
                ),
            ) {
                Icon(
                    imageVector = when (status) {
                        GoalStatus.COMPLETED -> Icons.Filled.CheckCircle
                        else -> Icons.Outlined.RadioButtonUnchecked
                    },
                    contentDescription = stringResource(
                        if (status == GoalStatus.COMPLETED) R.string.goal_reopen else R.string.action_complete,
                    ),
                    tint = when (status) {
                        GoalStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
            }
        },
        overlineContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = modeLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (goal.category.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = goal.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = snapshot.scheduleSummary,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { snapshot.progress },
                    modifier = Modifier.fillMaxWidth(),
                    color = when {
                        status == GoalStatus.COMPLETED -> MaterialTheme.colorScheme.secondary
                        snapshot.isOverdue -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = snapshot.remainingLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (snapshot.isOverdue) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.value_percent_elapsed_format, progressPercent),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (goal.notes.isNotBlank()) {
                    Text(
                        text = goal.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        trailingContent = {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("goal_menu_${goal.id}"),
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
                        if (status == GoalStatus.ACTIVE || status == GoalStatus.PAUSED) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (status == GoalStatus.ACTIVE) R.string.action_pause else R.string.action_resume,
                                        ),
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (status == GoalStatus.ACTIVE) Icons.Outlined.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTogglePause()
                                },
                                modifier = Modifier.testTag(
                                    if (status == GoalStatus.ACTIVE) "pause_goal_${goal.id}" else "resume_goal_${goal.id}",
                                ),
                            )
                        } else {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.goal_reopen)) },
                                leadingIcon = {
                                    Icon(imageVector = Icons.Outlined.Replay, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTogglePause()
                                },
                            )
                        }
                        if (goal.endDateUtcMillis != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.goal_add_calendar)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarMonth,
                                        contentDescription = null,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    val end = goal.endDateUtcMillis
                                    val start = goal.startDateUtcMillis ?: end
                                    val beginMillis = if (goal.scheduleMode == GoalScheduleMode.DEADLINE.name) {
                                        end
                                    } else {
                                        start
                                    }
                                    val intent = Intent(Intent.ACTION_INSERT).apply {
                                        data = CalendarContract.Events.CONTENT_URI
                                        putExtra(CalendarContract.Events.TITLE, goal.name)
                                        putExtra(CalendarContract.Events.DESCRIPTION, goal.notes)
                                        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
                                        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end + DAY_MILLIS)
                                        putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                                    }
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: ActivityNotFoundException) {
                                        calendarInsertUnavailable = true
                                    }
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_edit)) },
                            leadingIcon = {
                                Icon(imageVector = Icons.Outlined.Edit, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                            modifier = Modifier.testTag("edit_goal_${goal.id}"),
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
                            modifier = Modifier.testTag("delete_goal_${goal.id}"),
                        )
                    }
                }

            }
        },
    ) {
        Text(
            text = goal.name,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }

    if (calendarInsertUnavailable) {
        AlertDialog(
            onDismissRequest = { calendarInsertUnavailable = false },
            title = { Text(stringResource(R.string.goal_calendar_unavailable_title)) },
            text = { Text(stringResource(R.string.goal_calendar_unavailable_message)) },
            confirmButton = {
                TextButton(
                    onClick = { calendarInsertUnavailable = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

private const val DAY_MILLIS = 86_400_000L

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyGoalsState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Flag,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.goals_empty_title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            textAlign = TextAlign.Center,
        )
    }
}
