package com.example.ui.trackers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GoalEntity
import com.example.data.TrackerDisplayFormat
import com.example.data.TrackerEntity
import com.example.media.normalizeMediaLink

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrackerEditorDialog(
    editing: TrackerEntity?,
    goals: List<GoalEntity>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        category: String,
        notes: String,
        displayFormat: TrackerDisplayFormat,
        mediaLink: String,
        linkedGoalId: Long?,
        targetDurationMillis: Long?,
        startImmediately: Boolean,
    ) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var category by remember(editing) { mutableStateOf(editing?.category.orEmpty()) }
    var notes by remember(editing) { mutableStateOf(editing?.notes.orEmpty()) }
    var mediaLink by remember(editing) { mutableStateOf(editing?.mediaLink.orEmpty()) }
    var linkedGoalId by remember(editing) { mutableStateOf(editing?.linkedGoalId) }
    var targetMinutes by remember(editing) {
        mutableStateOf(
            editing?.targetDurationMillis?.let {
                it / 60_000L + if (it % 60_000L == 0L) 0L else 1L
            }?.toString().orEmpty(),
        )
    }
    var format by remember(editing) {
        mutableStateOf(
            editing?.let { TrackerDisplayFormat.valueOf(it.displayFormat) }
                ?: TrackerDisplayFormat.HMS,
        )
    }
    var startImmediately by remember(editing) { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var goalMenuExpanded by remember { mutableStateOf(false) }

    val errNameRequired = stringResource(R.string.tracker_error_name_required)
    val errMediaLink = stringResource(R.string.media_link_invalid)
    val errTarget = stringResource(R.string.tracker_error_invalid_target)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(if (editing == null) R.string.trackers_new else R.string.trackers_edit),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.tracker_field_name)) },
                    singleLine = true,
                    isError = error == errNameRequired,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_name_input"),
                )

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(stringResource(R.string.tracker_field_category)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_category_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    stringArrayResource(R.array.category_suggestions).forEach { suggestion ->
                        SuggestionChip(
                            onClick = { category = suggestion },
                            label = {
                                Text(
                                    text = suggestion,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }

                Column {
                    Button(
                        onClick = { goalMenuExpanded = true },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = goals.firstOrNull { it.id == linkedGoalId }?.name
                                ?: stringResource(R.string.tracker_link_goal),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    DropdownMenuPopup(
                        expanded = goalMenuExpanded,
                        onDismissRequest = { goalMenuExpanded = false },
                    ) {
                        DropdownMenuGroup(shapes = MenuDefaults.groupShapes()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tracker_no_linked_goal)) },
                                onClick = {
                                    linkedGoalId = null
                                    goalMenuExpanded = false
                                },
                            )
                            goals.forEach { goal ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = goal.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    onClick = {
                                        linkedGoalId = goal.id
                                        goalMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = targetMinutes,
                    onValueChange = { value ->
                        if (value.all(Char::isDigit)) {
                            targetMinutes = value
                            error = null
                        }
                    },
                    label = { Text(stringResource(R.string.tracker_target_minutes)) },
                    supportingText = {
                        Text(stringResource(R.string.tracker_target_supporting))
                    },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                    ),
                    singleLine = true,
                    isError = error == errTarget,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_target_minutes_input"),
                )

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
                                            format = option
                                        }
                                    },
                                    shapes = shapes,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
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
                                        format = option
                                        state.dismiss()
                                    },
                                )
                            },
                        )
                    }
                }

                if (editing == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.tracker_start_immediately),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = startImmediately,
                            onCheckedChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                startImmediately = it
                            },
                            modifier = Modifier.testTag("tracker_start_switch"),
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.tracker_field_notes)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_notes_input"),
                )

                OutlinedTextField(
                    value = mediaLink,
                    onValueChange = { mediaLink = it },
                    label = { Text(stringResource(R.string.media_link_label)) },
                    singleLine = true,
                    isError = mediaLink.isNotBlank() && normalizeMediaLink(mediaLink) == null,
                    supportingText = {
                        Text(stringResource(R.string.media_link_supporting))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_media_link_input"),
                )

                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        error = errNameRequired
                        return@Button
                    }
                    val normalizedMediaLink = normalizeMediaLink(mediaLink)
                    if (normalizedMediaLink == null) {
                        error = errMediaLink
                        return@Button
                    }
                    val targetMinutesValue = targetMinutes.toLongOrNull()
                    if (targetMinutes.isNotBlank() &&
                        (targetMinutesValue == null || targetMinutesValue <= 0L ||
                            targetMinutesValue > Long.MAX_VALUE / 60_000L)
                    ) {
                        error = errTarget
                        return@Button
                    }
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSave(
                        trimmed,
                        category,
                        notes,
                        format,
                        normalizedMediaLink,
                        linkedGoalId,
                        targetMinutesValue?.times(60_000L),
                        startImmediately,
                    )
                },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.testTag("tracker_save_button"),
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
