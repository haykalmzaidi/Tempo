package com.example.ui.trackers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GoalEntity
import com.example.data.TrackerDisplayFormat
import com.example.data.TrackerEntity
import com.example.media.normalizeMediaLink
import com.example.util.TrackerDurationFormatter

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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

    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val categorySuggestions = stringArrayResource(R.array.category_suggestions)
    val formatPreview = remember(context, format) {
        TrackerDurationFormatter.format(context, 5_100_000L, format)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Text(
                text = stringResource(if (editing == null) R.string.trackers_new else R.string.trackers_edit),
                style = MaterialTheme.typography.headlineSmallEmphasized,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )

            if (scrollState.canScrollBackward) {
                HorizontalDivider()
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.tracker_field_name)) },
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    isError = error == errNameRequired,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_name_input"),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(stringResource(R.string.tracker_field_category)) },
                        shape = MaterialTheme.shapes.medium,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tracker_category_input"),
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        categorySuggestions.toList().chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { suggestion ->
                                    SuggestionChip(
                                        onClick = { category = suggestion },
                                        label = {
                                            Text(
                                                text = suggestion,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { goalMenuExpanded = true },
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(
                            text = goals.firstOrNull { it.id == linkedGoalId }?.name
                                ?: stringResource(R.string.tracker_link_goal),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Icon(
                            imageVector = Icons.Outlined.ArrowDropDown,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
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
                    shape = MaterialTheme.shapes.medium,
                    supportingText = {
                        Text(stringResource(R.string.tracker_target_supporting))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = error == errTarget,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tracker_target_minutes_input"),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.tracker_display_format_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TrackerDisplayFormat.entries.chunked(2).forEach { rowOptions ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowOptions.forEach { option ->
                                    val label = stringResource(
                                        when (option) {
                                            TrackerDisplayFormat.HMS -> R.string.tracker_format_hms
                                            TrackerDisplayFormat.DAYS -> R.string.tracker_format_days
                                            TrackerDisplayFormat.YEARS -> R.string.tracker_format_years
                                            TrackerDisplayFormat.HYBRID -> R.string.tracker_format_hybrid
                                        },
                                    )
                                    FilterChip(
                                        selected = format == option,
                                        onClick = {
                                            if (format != option) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                format = option
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowOptions.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.tracker_format_preview, formatPreview),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (editing == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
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
                    shape = MaterialTheme.shapes.medium,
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
                    shape = MaterialTheme.shapes.medium,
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

            if (scrollState.canScrollForward) {
                HorizontalDivider()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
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
                    enabled = name.isNotBlank(),
                    contentPadding = ButtonDefaults.ContentPadding,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("tracker_save_button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}
