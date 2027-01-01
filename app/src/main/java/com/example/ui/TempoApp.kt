package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.goals.GoalsScreen
import com.example.ui.records.RecordsScreen
import com.example.ui.sleep.SleepScreen
import com.example.ui.trackers.TrackersScreen

enum class TempoTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    GOALS(R.string.nav_goals, Icons.Filled.Flag, Icons.Outlined.Flag, "nav_goals"),
    TRACKERS(R.string.nav_trackers, Icons.Filled.Timer, Icons.Outlined.Timer, "nav_trackers"),
    SLEEP(R.string.nav_sleep, Icons.Filled.Bedtime, Icons.Outlined.Bedtime, "nav_sleep"),
    RECORDS(R.string.nav_records, Icons.Filled.History, Icons.Outlined.History, "nav_records"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TempoApp(viewModel: MainViewModel) {
    var currentTab by rememberSaveable { mutableStateOf(TempoTab.GOALS) }
    var showGoalEditor by rememberSaveable { mutableStateOf(false) }
    var showTrackerEditor by rememberSaveable { mutableStateOf(false) }
    var showSleepInfoSheet by rememberSaveable { mutableStateOf(false) }

    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LaunchedEffect(currentTab) {
        scrollBehavior.state.heightOffset = 0f
        scrollBehavior.state.contentOffset = 0f
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val trackers by viewModel.trackers.collectAsStateWithLifecycle()
    val sleepSessions by viewModel.sleepSessions.collectAsStateWithLifecycle()
    val liveSleepState by viewModel.liveSleepState.collectAsStateWithLifecycle()
    val combinedRecords by viewModel.combinedRecords.collectAsStateWithLifecycle()
    val recordsSummary by viewModel.recordsSummary.collectAsStateWithLifecycle()
    val recordFilter by viewModel.recordFilter.collectAsStateWithLifecycle()
    val nowMillis by viewModel.nowMillis.collectAsStateWithLifecycle()

    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val spatialOffsetSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val spatialFloatSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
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
                                    contentDescription = stringResource(tab.labelRes),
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
            }

            Scaffold(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    MediumFlexibleTopAppBar(
                        title = {
                            Text(
                                text = stringResource(currentTab.labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        actions = {
                            if (currentTab == TempoTab.SLEEP) {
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
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        scrollBehavior = scrollBehavior,
                    )
                },
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(snackbarData = data)
                    }
                },
                floatingActionButton = {
                    val showFab = currentTab == TempoTab.GOALS || currentTab == TempoTab.TRACKERS
                    AnimatedVisibility(
                        visible = showFab,
                        enter = scaleIn(spatialFloatSpec) + fadeIn(effectsSpec),
                        exit = scaleOut(spatialFloatSpec) + fadeOut(effectsSpec),
                    ) {
                        val isGoals = currentTab == TempoTab.GOALS
                        MediumExtendedFloatingActionButton(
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
                                    softWrap = false,
                                )
                            },
                            modifier = Modifier.testTag(if (isGoals) "add_goal_fab" else "add_tracker_fab"),
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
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
                                            contentDescription = stringResource(tab.labelRes),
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
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        val enterOffset = if (forward) { full: Int -> full / 16 } else { full: Int -> -full / 16 }
                        val exitOffset = if (forward) { full: Int -> -full / 16 } else { full: Int -> full / 16 }
                        (fadeIn(effectsSpec) + slideInHorizontally(spatialOffsetSpec, enterOffset)) togetherWith
                            (fadeOut(effectsSpec) + slideOutHorizontally(spatialOffsetSpec, exitOffset))
                    },
                    label = "tab_animated_content",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) { tab ->
                    when (tab) {
                        TempoTab.GOALS -> {
                            GoalsScreen(
                                goals = goals,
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
                                onStartInAppSensorOnly = viewModel::startInAppSensorOnlySleep,
                                onStopInApp = viewModel::stopInAppSleep,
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
                                summary = recordsSummary,
                                activeFilter = recordFilter,
                                onSelectFilter = viewModel::setRecordFilter,
                                onUpdateNote = viewModel::updateRecordNote,
                                onDeleteRecord = viewModel::deleteRecord,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSleepInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showSleepInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
}
