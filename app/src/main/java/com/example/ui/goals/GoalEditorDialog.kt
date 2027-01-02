package com.example.ui.goals

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GoalEntity
import com.example.data.GoalScheduleMode
import com.example.util.DateTimeUtils

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun GoalEditorDialog(
    editing: GoalEntity?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        category: String,
        notes: String,
        scheduleMode: GoalScheduleMode,
        startDateUtcMillis: Long?,
        endDateUtcMillis: Long?,
        windowStartMinute: Int?,
        windowEndMinute: Int?,
        repeatDaysMask: Int,
    ) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val todayUtc = remember { DateTimeUtils.todayAsUtcMidnightMillis() }
    val defaultEndUtc = remember { todayUtc + 7L * 86_400_000L }

    var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
    var category by remember(editing) { mutableStateOf(editing?.category.orEmpty()) }
    var notes by remember(editing) { mutableStateOf(editing?.notes.orEmpty()) }
    var mode by remember(editing) {
        mutableStateOf(
            editing?.let { GoalScheduleMode.valueOf(it.scheduleMode) }
                ?: GoalScheduleMode.DEADLINE,
        )
    }
    var useDateRangeInHybrid by remember(editing) {
        mutableStateOf(editing?.startDateUtcMillis != null && editing.endDateUtcMillis != null)
    }
    var startDateUtc by remember(editing) { mutableLongStateOf(editing?.startDateUtcMillis ?: todayUtc) }
    var endDateUtc by remember(editing) { mutableLongStateOf(editing?.endDateUtcMillis ?: defaultEndUtc) }
    var startMinute by remember(editing) { mutableIntStateOf(editing?.windowStartMinute ?: 23 * 60) }
    var endMinute by remember(editing) { mutableIntStateOf(editing?.windowEndMinute ?: 7 * 60) }
    var repeatDaysMask by remember(editing) { mutableIntStateOf(editing?.repeatDaysMask ?: 0) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showRangePicker by remember { mutableStateOf(false) }
    var showDeadlinePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    val errNameRequired = stringResource(R.string.goal_error_name_required)
    val errDatesRequired = stringResource(R.string.goal_error_dates_required)
    val errSameTime = stringResource(R.string.goal_error_same_time)

    val needsRangePicker = mode == GoalScheduleMode.DATE_RANGE ||
        (mode == GoalScheduleMode.HYBRID && useDateRangeInHybrid)
    val needsDeadlinePicker = mode == GoalScheduleMode.DEADLINE ||
        (mode == GoalScheduleMode.HYBRID && !useDateRangeInHybrid)
    val needsClockWindow = mode == GoalScheduleMode.CLOCK_WINDOW ||
        mode == GoalScheduleMode.HYBRID

    val scrollState = rememberScrollState()
    val categorySuggestions = stringArrayResource(R.array.category_suggestions)
    val scheduleModeHelp = stringResource(
        when (mode) {
            GoalScheduleMode.DATE_RANGE -> R.string.goal_mode_help_date_range
            GoalScheduleMode.DEADLINE -> R.string.goal_mode_help_deadline
            GoalScheduleMode.CLOCK_WINDOW -> R.string.goal_mode_help_clock_window
            GoalScheduleMode.HYBRID -> R.string.goal_mode_help_hybrid
        },
    )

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
                text = stringResource(if (editing == null) R.string.goals_new else R.string.goals_edit),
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
                        validationError = null
                    },
                    label = { Text(stringResource(R.string.goal_field_name)) },
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    isError = validationError == errNameRequired,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_name_input"),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(stringResource(R.string.goal_field_category)) },
                        shape = MaterialTheme.shapes.medium,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("goal_category_input"),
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

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.goal_schedule_mode_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoalScheduleMode.entries.chunked(2).forEach { rowOptions ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowOptions.forEach { option ->
                                    val label = stringResource(
                                        when (option) {
                                            GoalScheduleMode.DATE_RANGE -> R.string.goal_mode_date_range
                                            GoalScheduleMode.DEADLINE -> R.string.goal_mode_deadline
                                            GoalScheduleMode.CLOCK_WINDOW -> R.string.goal_mode_clock_window
                                            GoalScheduleMode.HYBRID -> R.string.goal_mode_hybrid
                                        },
                                    )
                                    FilterChip(
                                        selected = mode == option,
                                        onClick = {
                                            if (mode != option) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                mode = option
                                                validationError = null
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
                        text = scheduleModeHelp,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (mode == GoalScheduleMode.HYBRID) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.goal_use_date_range),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = useDateRangeInHybrid,
                            onCheckedChange = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                useDateRangeInHybrid = it
                            },
                            modifier = Modifier.testTag("goal_hybrid_range_switch"),
                        )
                    }
                }

                if (needsRangePicker) {
                    OutlinedButton(
                        onClick = { showRangePicker = true },
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("goal_pick_range_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(
                            text = stringResource(
                                R.string.goal_date_range_value,
                                DateTimeUtils.formatUtcDate(context, startDateUtc),
                                DateTimeUtils.formatUtcDate(context, endDateUtc),
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (needsDeadlinePicker) {
                    OutlinedButton(
                        onClick = { showDeadlinePicker = true },
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("goal_pick_deadline_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize),
                        )
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text(
                            text = stringResource(
                                R.string.goal_deadline_value,
                                DateTimeUtils.formatUtcDate(context, endDateUtc),
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (needsClockWindow) {
                    val stackTimeButtons = LocalDensity.current.fontScale >= 1.5f
                    if (stackTimeButtons) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showStartTimePicker = true },
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("goal_pick_start_time_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.IconSize),
                                )
                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                Text(
                                    text = DateTimeUtils.formatMinuteOfDay(context, startMinute),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = { showEndTimePicker = true },
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("goal_pick_end_time_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.IconSize),
                                )
                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                Text(
                                    text = DateTimeUtils.formatMinuteOfDay(context, endMinute),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showStartTimePicker = true },
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("goal_pick_start_time_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.IconSize),
                                )
                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                Text(
                                    text = DateTimeUtils.formatMinuteOfDay(context, startMinute),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = { showEndTimePicker = true },
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("goal_pick_end_time_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.IconSize),
                                )
                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                Text(
                                    text = DateTimeUtils.formatMinuteOfDay(context, endMinute),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (endMinute <= startMinute) {
                        Text(
                            text = stringResource(R.string.goal_overnight_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }

                if (mode == GoalScheduleMode.HYBRID) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.goal_repeat_days),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            DateTimeUtils.weekdayBits(context).forEach { (bit, label) ->
                                val selected = DateTimeUtils.isBitSet(repeatDaysMask, bit)
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        repeatDaysMask = repeatDaysMask xor (1 shl bit)
                                    },
                                    label = { Text(text = label, maxLines = 1) },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.goal_field_notes)) },
                    shape = MaterialTheme.shapes.medium,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_notes_input"),
                )

                validationError?.let { error ->
                    Text(
                        text = error,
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
                        val trimmedName = name.trim()
                        if (trimmedName.isEmpty()) {
                            validationError = errNameRequired
                            return@Button
                        }
                        if ((mode == GoalScheduleMode.DATE_RANGE || (mode == GoalScheduleMode.HYBRID && useDateRangeInHybrid)) &&
                            endDateUtc < startDateUtc
                        ) {
                            validationError = errDatesRequired
                            return@Button
                        }
                        if ((mode == GoalScheduleMode.CLOCK_WINDOW || mode == GoalScheduleMode.HYBRID) &&
                            startMinute == endMinute
                        ) {
                            validationError = errSameTime
                            return@Button
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSave(
                            trimmedName,
                            category,
                            notes,
                            mode,
                            if (needsRangePicker) startDateUtc else null,
                            if (needsRangePicker || needsDeadlinePicker) endDateUtc else null,
                            if (needsClockWindow) startMinute else null,
                            if (needsClockWindow) endMinute else null,
                            if (mode == GoalScheduleMode.HYBRID) repeatDaysMask else 0,
                        )
                    },
                    enabled = name.isNotBlank(),
                    contentPadding = ButtonDefaults.ContentPadding,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("goal_save_button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showRangePicker) {
        val rangeState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = startDateUtc,
            initialSelectedEndDateMillis = endDateUtc,
        )
        DatePickerDialog(
            onDismissRequest = { showRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = rangeState.selectedStartDateMillis
                        val e = rangeState.selectedEndDateMillis
                        if (s != null && e != null) {
                            startDateUtc = s
                            endDateUtc = e
                            validationError = null
                        }
                        showRangePicker = false
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRangePicker = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DateRangePicker(
                state = rangeState,
                title = {
                    Text(
                        text = stringResource(R.string.goal_pick_date_range),
                        modifier = Modifier.padding(16.dp),
                    )
                },
            )
        }
    }

    if (showDeadlinePicker) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = endDateUtc)
        DatePickerDialog(
            onDismissRequest = { showDeadlinePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateState.selectedDateMillis?.let {
                            endDateUtc = it
                            validationError = null
                        }
                        showDeadlinePicker = false
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeadlinePicker = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(
                state = dateState,
                title = {
                    Text(
                        text = stringResource(R.string.goal_pick_deadline),
                        modifier = Modifier.padding(16.dp),
                    )
                },
            )
        }
    }

    if (showStartTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = startMinute / 60,
            initialMinute = startMinute % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showStartTimePicker = false },
            title = { Text(stringResource(R.string.goal_pick_start_time)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        startMinute = timeState.hour * 60 + timeState.minute
                        showStartTimePicker = false
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showStartTimePicker = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showEndTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = endMinute / 60,
            initialMinute = endMinute % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showEndTimePicker = false },
            title = { Text(stringResource(R.string.goal_pick_end_time)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        endMinute = timeState.hour * 60 + timeState.minute
                        showEndTimePicker = false
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEndTimePicker = false },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
