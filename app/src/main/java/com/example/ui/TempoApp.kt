package com.example.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.GoalStatus
import com.example.security.AppThemeMode
import com.example.ui.goals.GoalsScreen
import com.example.ui.records.RecordsScreen
import com.example.ui.sleep.SleepScreen
import com.example.ui.trackers.TrackersScreen
import com.example.widget.TempoWidget

enum class TempoTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    GOALS(R.string.nav_goals, Icons.Filled.Flag, Icons.Outlined.Flag, "nav_goals"),
    TRACKERS(R.string.nav_trackers, Icons.Filled.WatchLater, Icons.Outlined.WatchLater, "nav_trackers"),
    SLEEP(R.string.nav_sleep, Icons.Filled.Bedtime, Icons.Outlined.Bedtime, "nav_sleep"),
    RECORDS(R.string.nav_records, Icons.Filled.Article, Icons.Outlined.Article, "nav_records"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TempoApp(
    viewModel: MainViewModel,
    initialTab: TempoTab = TempoTab.GOALS,
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColorEnabled: Boolean = true,
    onThemeModeChange: (AppThemeMode) -> Unit = {},
    onDynamicColorChange: (Boolean) -> Unit = {},
    biometricLockEnabled: Boolean = false,
    biometricUnlocked: Boolean = true,
    biometricAvailable: Boolean = true,
    onBiometricLockChange: (Boolean) -> Unit = {},
    onUnlockRequested: () -> Unit = {},
) {
    if (biometricLockEnabled && !biometricUnlocked) {
        BiometricLockScreen(onUnlockRequested = onUnlockRequested)
        return
    }

    var currentTab by rememberSaveable { mutableStateOf(initialTab) }
    var showGoalEditor by rememberSaveable { mutableStateOf(false) }
    var showTrackerEditor by rememberSaveable { mutableStateOf(false) }
    var showSleepInfoSheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }

    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val goalsLoaded by viewModel.goalsLoaded.collectAsStateWithLifecycle()
    val trackers by viewModel.trackers.collectAsStateWithLifecycle()
    val trackersLoaded by viewModel.trackersLoaded.collectAsStateWithLifecycle()
    val sleepSessions by viewModel.sleepSessions.collectAsStateWithLifecycle()
    val liveSleepState by viewModel.liveSleepState.collectAsStateWithLifecycle()
    val combinedRecords by viewModel.combinedRecords.collectAsStateWithLifecycle()
    val recordsLoaded by viewModel.recordsLoaded.collectAsStateWithLifecycle()
    val recordsSummary by viewModel.recordsSummary.collectAsStateWithLifecycle()
    val recordFilter by viewModel.recordFilter.collectAsStateWithLifecycle()
    val recordScope by viewModel.recordScope.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()

    LaunchedEffect(initialTab) {
        currentTab = initialTab
    }

    val anyLoaded = goalsLoaded || trackersLoaded
    val widgetGoalKey = goals.map { it.id to it.updatedAtMillis }
    val widgetTrackerKey = trackers.map { it.id to it.updatedAtMillis }
    val widgetSleepKey = sleepSessions.firstOrNull()?.let { session ->
        listOf(
            session.id,
            session.trackingStartMillis,
            session.trackingEndMillis ?: 0L,
            session.mediaDurationMillis ?: 0L,
            session.mediaPausedAfterMillis ?: 0L,
            if (session.isActive) 1L else 0L,
        )
    }
    val hasClockSensitiveWidgetState = liveSleepState.isTracking ||
        trackers.any { it.isRunning } ||
        goals.any { it.status == GoalStatus.ACTIVE.name }
    val widgetClockMinute = if (hasClockSensitiveWidgetState) nowMillis / 60_000L else null

    LaunchedEffect(
        anyLoaded,
        widgetGoalKey,
        widgetTrackerKey,
        widgetSleepKey,
        liveSleepState.isTracking,
        widgetClockMinute,
    ) {
        if (anyLoaded) {
            TempoWidget.refresh(context)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useDrawer = maxWidth >= 840.dp
        val useRail = maxWidth >= 600.dp && !useDrawer
        val hasSideNav = useDrawer || useRail

        val mainScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
            Scaffold(
                modifier = scaffoldModifier.fillMaxHeight(),
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = if (hasSideNav) {
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                } else {
                    WindowInsets.safeDrawing
                },
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = MaterialTheme.shapes.medium,
                        )
                    }
                },
                floatingActionButton = {
                    if (currentTab == TempoTab.GOALS || currentTab == TempoTab.TRACKERS) {
                        val isGoals = currentTab == TempoTab.GOALS
                        ExtendedFloatingActionButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (isGoals) showGoalEditor = true else showTrackerEditor = true
                            },
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(if (isGoals) R.string.goals_new else R.string.trackers_new),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            modifier = Modifier.testTag(if (isGoals) "add_goal_fab" else "add_tracker_fab"),
                        )
                    }
                },
                bottomBar = {
                    if (!hasSideNav) {
                        ShortNavigationBar {
                            TempoTab.entries.forEach { tab ->
                                val selected = tab == currentTab
                                ShortNavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (!selected) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentTab = tab
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = null,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                // Bind each destination's TopAppBar and body strictly to the same `tab` state
                // so header title, actions, and scrolled content can never desynchronize.
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                    },
                    label = "tab_destination",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) { tab ->
                    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                    ) {
                        TopAppBar(
                            title = {
                                Text(
                                    text = stringResource(tab.labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            actions = {
                                if (tab == TempoTab.SLEEP) {
                                    IconButton(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            showSleepInfoSheet = true
                                        },
                                        modifier = Modifier.testTag("sleep_info_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = stringResource(R.string.sleep_info_action),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showSettingsSheet = true
                                    },
                                    modifier = Modifier.testTag("app_security_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = stringResource(R.string.app_security_action),
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            scrollBehavior = scrollBehavior,
                        )

                        when (tab) {
                            TempoTab.GOALS -> {
                                GoalsScreen(
                                    goals = goals,
                                    isLoaded = goalsLoaded,
                                    nowMillis = nowMillis,
                                    openCreateDialog = showGoalEditor,
                                    onDismissCreateDialog = { showGoalEditor = false },
                                    onSaveGoal = viewModel::saveGoal,
                                    onTogglePause = viewModel::togglePauseGoal,
                                    onCompleteGoal = viewModel::completeGoal,
                                    onDeleteGoal = viewModel::deleteGoal,
                                )
                            }
                            TempoTab.TRACKERS -> {
                                TrackersScreen(
                                    trackers = trackers,
                                    goals = goals,
                                    isLoaded = trackersLoaded,
                                    nowMillis = nowMillis,
                                    openCreateDialog = showTrackerEditor,
                                    onDismissCreateDialog = { showTrackerEditor = false },
                                    onSaveTracker = viewModel::saveTracker,
                                    onUpdateFormat = viewModel::updateTrackerFormat,
                                    onToggleRunning = viewModel::toggleTrackerRunning,
                                    onResetTracker = viewModel::resetTracker,
                                    onLogMilestone = viewModel::logTrackerMilestone,
                                    onDeleteTracker = viewModel::deleteTracker,
                                )
                            }
                            TempoTab.SLEEP -> {
                                SleepScreen(
                                    liveState = liveSleepState,
                                    sessions = sleepSessions,
                                    nowMillis = nowMillis,
                                    onFinalizeInterrupted = viewModel::finalizeInterruptedSleep,
                                    onUpdateNotes = viewModel::updateSleepNotes,
                                    onDeleteSession = viewModel::deleteSleepSession,
                                    onRefreshAvailability = viewModel::refreshSensorAvailability,
                                    onClearError = viewModel::clearSleepError,
                                )
                            }
                            TempoTab.RECORDS -> {
                                RecordsScreen(
                                    records = combinedRecords,
                                    isLoaded = recordsLoaded,
                                    summary = recordsSummary,
                                    activeFilter = recordFilter,
                                    activeScope = recordScope,
                                    onSelectFilter = viewModel::setRecordFilter,
                                    onSelectScope = viewModel::setRecordScope,
                                    onUpdateNote = viewModel::updateRecordNote,
                                    onDeleteRecord = viewModel::deleteRecord,
                                )
                            }
                        }
                    }
                }
            }
        }

        when {
            useDrawer -> {
                PermanentNavigationDrawer(
                    drawerContent = {
                        PermanentDrawerSheet(
                            windowInsets = WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Vertical + WindowInsetsSides.Start,
                            ),
                            modifier = Modifier.width(240.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                            )
                            TempoTab.entries.forEach { tab ->
                                val selected = tab == currentTab
                                NavigationDrawerItem(
                                    selected = selected,
                                    onClick = {
                                        if (!selected) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            currentTab = tab
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = null,
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier
                                        .padding(horizontal = 12.dp)
                                        .testTag(tab.testTag),
                                )
                            }
                        }
                    },
                ) {
                    mainScaffold(Modifier.fillMaxSize())
                }
            }
            useRail -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        windowInsets = WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Vertical + WindowInsetsSides.Start,
                        ),
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        TempoTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentTab = tab
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = null,
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                alwaysShowLabel = true,
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    mainScaffold(Modifier.weight(1f))
                }
            }
            else -> {
                mainScaffold(Modifier.fillMaxSize())
            }
        }
    }

    if (showSleepInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showSleepInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.sleep_info_title),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                )
                Text(
                    text = stringResource(R.string.sleep_disclaimer),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showSettingsSheet) {
        val settingsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = settingsSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_security_title),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                )

                Text(
                    text = stringResource(R.string.settings_section_appearance),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_theme_label),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    val modes = AppThemeMode.entries
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { index, mode ->
                            val labelRes = when (mode) {
                                AppThemeMode.SYSTEM -> R.string.settings_theme_system
                                AppThemeMode.LIGHT -> R.string.settings_theme_light
                                AppThemeMode.DARK -> R.string.settings_theme_dark
                            }
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onThemeModeChange(mode)
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                                label = {
                                    Text(
                                        text = stringResource(labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_dynamic_color),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = stringResource(R.string.settings_dynamic_color_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = dynamicColorEnabled,
                            onCheckedChange = { enabled ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDynamicColorChange(enabled)
                            },
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = stringResource(R.string.settings_section_security),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.app_lock_toggle),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = biometricLockEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled || biometricAvailable) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBiometricLockChange(enabled)
                            }
                        },
                        enabled = biometricAvailable || biometricLockEnabled,
                    )
                }
                if (!biometricAvailable) {
                    Text(
                        text = stringResource(R.string.app_lock_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                HorizontalDivider()

                Text(
                    text = stringResource(R.string.settings_section_about),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.settings_about_offline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun BiometricLockScreen(onUnlockRequested: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 16.dp),
        )
        Text(
            text = stringResource(R.string.app_lock_required),
            style = MaterialTheme.typography.titleLarge,
        )
        Button(
            onClick = onUnlockRequested,
            modifier = Modifier.padding(top = 24.dp),
        ) {
            Text(stringResource(R.string.app_lock_unlock))
        }
    }
}
