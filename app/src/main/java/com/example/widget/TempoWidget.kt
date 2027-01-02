package com.example.widget

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.wrapContentHeight
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.material3.ColorProviders
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import com.example.MainActivity
import com.example.R
import com.example.TempoApplication
import com.example.data.GoalEntity
import com.example.data.GoalStatus
import com.example.data.SleepSessionEntity
import com.example.data.TempoDatabase
import com.example.data.TempoRepository
import com.example.data.TrackerDisplayFormat
import com.example.data.TrackerEntity
import com.example.sleep.SleepTrackingService
import com.example.ui.TempoTab
import com.example.ui.theme.TempoDarkColorScheme
import com.example.ui.theme.TempoLightColorScheme
import com.example.util.DateTimeUtils
import com.example.util.GoalScheduleCalculator
import com.example.util.TrackerDurationFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private val widgetTabKey = ActionParameters.Key<String>(MainActivity.EXTRA_SHORTCUT_TAB)
private val trackerIdKey = ActionParameters.Key<String>("trackerId")
private val goalIdKey = ActionParameters.Key<String>("goalId")
private val widgetSizes = setOf(DpSize(180.dp, 110.dp), DpSize(270.dp, 180.dp))

private fun widgetColorProviders(context: Context) = ColorProviders(
    light = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicLightColorScheme(context)
    } else {
        TempoLightColorScheme
    },
    dark = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        TempoDarkColorScheme
    },
)

private fun openTabAction(tab: TempoTab) =
    actionStartActivity<MainActivity>(
        parameters = actionParametersOf(widgetTabKey to tab.name),
    )

private data class TrackerWidgetState(
    val id: Long,
    val name: String,
    val elapsed: String,
    val targetSummary: String?,
    val progress: Float?,
    val isRunning: Boolean,
    val startedAtMillis: Long?,
)

private data class GoalWidgetState(
    val id: Long,
    val name: String,
    val progressSummary: String,
    val progress: Float,
    val isOverdue: Boolean,
    val isPaused: Boolean,
)

private data class SleepWidgetState(
    val session: SleepSessionEntity?,
    val isTracking: Boolean,
    val duration: String?,
    val detail: String?,
)

class TempoWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(widgetSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetState = withContext(Dispatchers.IO) {
            val trackers = TempoDatabase.getInstance(context).trackerDao().observeAll().first()
            trackers.firstOrNull()?.let { toTrackerWidgetState(context, it) }
        }

        provideContent {
            TrackerWidgetContent(widgetState)
        }
    }

    companion object {
        suspend fun refresh(context: Context) {
            val manager = GlanceAppWidgetManager(context)

            val trackerWidget = TempoWidget()
            manager.getGlanceIds(TempoWidget::class.java).forEach { id ->
                trackerWidget.update(context, id)
            }

            val goalWidget = GoalWidget()
            manager.getGlanceIds(GoalWidget::class.java).forEach { id ->
                goalWidget.update(context, id)
            }

            val sleepWidget = SleepWidget()
            manager.getGlanceIds(SleepWidget::class.java).forEach { id ->
                sleepWidget.update(context, id)
            }
        }
    }
}

class GoalWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(widgetSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetState = withContext(Dispatchers.IO) {
            val goals = TempoDatabase.getInstance(context).goalDao().observeAll().first()
            goals.firstOrNull {
                it.status == GoalStatus.ACTIVE.name || it.status == GoalStatus.PAUSED.name
            }?.let { toGoalWidgetState(context, it, System.currentTimeMillis()) }
        }

        provideContent {
            GoalWidgetContent(widgetState)
        }
    }
}

class SleepWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(widgetSizes)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetState = withContext(Dispatchers.IO) {
            val database = TempoDatabase.getInstance(context)
            val activeSession = database.sleepSessionDao().getActiveSession()
            val latestSession = activeSession ?: database.sleepSessionDao().observeAll().first().firstOrNull()
            toSleepWidgetState(context, activeSession, latestSession)
        }

        provideContent {
            SleepWidgetContent(widgetState)
        }
    }
}

private fun toTrackerWidgetState(context: Context, tracker: TrackerEntity): TrackerWidgetState {
    val format = TrackerDisplayFormat.valueOf(tracker.displayFormat)
    val elapsedMillis = TempoRepository.computeTrackerElapsed(tracker, System.currentTimeMillis())
    val targetMillis = tracker.targetDurationMillis?.takeIf { it > 0L }
    val targetSummary = targetMillis?.let {
        context.getString(
            R.string.widget_tracker_target_format,
            TrackerDurationFormatter.format(context, elapsedMillis, format),
            TrackerDurationFormatter.format(context, it, format),
        )
    }

    return TrackerWidgetState(
        id = tracker.id,
        name = tracker.name,
        elapsed = TrackerDurationFormatter.format(context, elapsedMillis, format),
        targetSummary = targetSummary,
        progress = targetMillis?.let { (elapsedMillis.toFloat() / it).coerceIn(0f, 1f) },
        isRunning = tracker.isRunning,
        startedAtMillis = tracker.startedAtMillis,
    )
}

private fun toGoalWidgetState(context: Context, goal: GoalEntity, nowMillis: Long): GoalWidgetState {
    val snapshot = GoalScheduleCalculator.calculate(goal, nowMillis, context)
    val percent = (snapshot.progress * 100).toInt().coerceIn(0, 100)

    return GoalWidgetState(
        id = goal.id,
        name = goal.name,
        progressSummary = context.getString(
            R.string.widget_goal_progress_format,
            percent,
            snapshot.remainingLabel,
        ),
        progress = snapshot.progress.coerceIn(0f, 1f),
        isOverdue = snapshot.isOverdue,
        isPaused = goal.status == GoalStatus.PAUSED.name,
    )
}

private fun toSleepWidgetState(
    context: Context,
    activeSession: SleepSessionEntity?,
    latestSession: SleepSessionEntity?,
): SleepWidgetState {
    val session = activeSession ?: latestSession
    val durationMillis = session?.let {
        val end = if (activeSession != null) System.currentTimeMillis() else it.trackingEndMillis
        end?.let { endMillis -> (endMillis - it.trackingStartMillis).coerceAtLeast(0L) }
    }
    val detail = session?.let {
        if (activeSession != null) {
            context.getString(
                R.string.widget_sleep_started_format,
                DateTimeUtils.formatLocalTime(context, it.trackingStartMillis),
            )
        } else {
            context.getString(
                R.string.widget_sleep_last_session_format,
                DateTimeUtils.formatLocalDate(context, it.trackingStartMillis),
            )
        }
    }

    return SleepWidgetState(
        session = session,
        isTracking = activeSession != null,
        duration = durationMillis?.let { DateTimeUtils.formatCompactDuration(context, it) },
        detail = detail,
    )
}

@Composable
private fun TrackerWidgetContent(state: TrackerWidgetState?) {
    val context = LocalContext.current
    val colors = remember(context) { widgetColorProviders(context) }
    GlanceTheme(colors = colors) {
        val outerRadius = widgetBackgroundRadius(context)
        val panelRadius = (outerRadius - 12.dp).coerceAtLeast(0.dp)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(outerRadius)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state == null) {
                Text(
                    text = context.getString(R.string.widget_tracker_empty_title),
                    style = titleStyle(GlanceTheme.colors.onSurface),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(8.dp))
                Button(
                    text = context.getString(R.string.shortcut_open_trackers),
                    onClick = openTabAction(TempoTab.TRACKERS),
                    modifier = GlanceModifier.fillMaxWidth(),
                )
            } else {
                val foreground = if (state.isRunning) {
                    GlanceTheme.colors.onPrimaryContainer
                } else {
                    GlanceTheme.colors.onSurface
                }
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(
                            if (state.isRunning) {
                                GlanceTheme.colors.primaryContainer
                            } else {
                                GlanceTheme.colors.surfaceVariant
                            },
                        )
                        .cornerRadius(panelRadius)
                        .clickable(openTabAction(TempoTab.TRACKERS))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.name,
                        style = titleStyle(foreground),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    if (state.isRunning && state.startedAtMillis != null) {
                        AndroidRemoteViews(
                            remoteViews = chronometerRemoteViews(
                                context,
                                state.startedAtMillis,
                                foreground,
                            ),
                            modifier = GlanceModifier.fillMaxWidth().wrapContentHeight(),
                        )
                    } else {
                        Text(
                            text = state.elapsed,
                            style = timerStyle(foreground),
                            maxLines = 1,
                        )
                    }
                    if (state.progress != null && state.targetSummary != null) {
                        Spacer(GlanceModifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = state.progress,
                            modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                            color = GlanceTheme.colors.primary,
                            backgroundColor = GlanceTheme.colors.surfaceVariant,
                        )
                        Spacer(GlanceModifier.height(4.dp))
                        Text(
                            text = state.targetSummary,
                            style = bodyStyle(GlanceTheme.colors.onSurfaceVariant),
                            maxLines = 1,
                        )
                    }
                }
                Spacer(GlanceModifier.height(8.dp))
                Button(
                    text = context.getString(
                        if (state.isRunning) R.string.action_pause else R.string.action_resume,
                    ),
                    onClick = actionRunCallback<ToggleTrackerWidgetAction>(
                        actionParametersOf(trackerIdKey to state.id.toString()),
                    ),
                    modifier = GlanceModifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun GoalWidgetContent(state: GoalWidgetState?) {
    val context = LocalContext.current
    val colors = remember(context) { widgetColorProviders(context) }
    GlanceTheme(colors = colors) {
        val outerRadius = widgetBackgroundRadius(context)
        val panelRadius = (outerRadius - 12.dp).coerceAtLeast(0.dp)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(outerRadius)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state == null) {
                Text(
                    text = context.getString(R.string.widget_goals_empty_title),
                    style = titleStyle(GlanceTheme.colors.onSurface),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(8.dp))
                Button(
                    text = context.getString(R.string.shortcut_open_goals),
                    onClick = openTabAction(TempoTab.GOALS),
                    modifier = GlanceModifier.fillMaxWidth(),
                )
            } else {
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(GlanceTheme.colors.secondaryContainer)
                        .cornerRadius(panelRadius)
                        .clickable(openTabAction(TempoTab.GOALS))
                        .padding(12.dp),
                ) {
                    Text(
                        text = state.name,
                        style = titleStyle(GlanceTheme.colors.onSecondaryContainer),
                        maxLines = 1,
                    )
                    Spacer(GlanceModifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = state.progress,
                        modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                        color = if (state.isOverdue) {
                            GlanceTheme.colors.error
                        } else {
                            GlanceTheme.colors.secondary
                        },
                        backgroundColor = GlanceTheme.colors.surfaceVariant,
                    )
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        text = state.progressSummary,
                        style = bodyStyle(GlanceTheme.colors.onSecondaryContainer),
                        maxLines = 1,
                    )
                }
                Spacer(GlanceModifier.height(8.dp))
                Button(
                    text = context.getString(
                        if (state.isPaused) R.string.action_resume else R.string.action_pause,
                    ),
                    onClick = actionRunCallback<ToggleGoalWidgetAction>(
                        actionParametersOf(goalIdKey to state.id.toString()),
                    ),
                    modifier = GlanceModifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SleepWidgetContent(state: SleepWidgetState) {
    val context = LocalContext.current
    val colors = remember(context) { widgetColorProviders(context) }
    GlanceTheme(colors = colors) {
        val outerRadius = widgetBackgroundRadius(context)
        val panelRadius = (outerRadius - 12.dp).coerceAtLeast(0.dp)
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(outerRadius)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val session = state.session
            val foreground = if (state.isTracking) {
                GlanceTheme.colors.onPrimaryContainer
            } else {
                GlanceTheme.colors.onSurface
            }
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(
                        if (state.isTracking) {
                            GlanceTheme.colors.primaryContainer
                        } else {
                            GlanceTheme.colors.surfaceVariant
                        },
                    )
                    .cornerRadius(panelRadius)
                    .clickable(openTabAction(TempoTab.SLEEP))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = context.getString(R.string.nav_sleep),
                    style = eyebrowStyle(foreground),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.height(4.dp))
                if (state.isTracking && session != null) {
                    AndroidRemoteViews(
                        remoteViews = chronometerRemoteViews(
                            context,
                            session.trackingStartMillis,
                            foreground,
                        ),
                        modifier = GlanceModifier.fillMaxWidth().wrapContentHeight(),
                    )
                } else {
                    Text(
                        text = state.duration ?: context.getString(R.string.widget_sleep_empty_title),
                        style = timerStyle(foreground),
                        maxLines = 1,
                    )
                }
                state.detail?.let {
                    Spacer(GlanceModifier.height(4.dp))
                    Text(
                        text = it,
                        style = bodyStyle(GlanceTheme.colors.onSurfaceVariant),
                        maxLines = 1,
                    )
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            Button(
                text = context.getString(
                    if (state.isTracking) R.string.sleep_stop_tracking else R.string.sleep_start_tracking,
                ),
                onClick = actionRunCallback<SleepWidgetToggleAction>(),
                modifier = GlanceModifier.fillMaxWidth(),
            )
        }
    }
}

private fun chronometerRemoteViews(
    context: Context,
    startedAtMillis: Long,
    color: ColorProvider,
): RemoteViews = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
    val elapsedMillis = (System.currentTimeMillis() - startedAtMillis).coerceAtLeast(0L)
    setChronometer(
        R.id.widget_live_chronometer,
        SystemClock.elapsedRealtime() - elapsedMillis,
        null,
        true,
    )
    setTextColor(
        R.id.widget_live_chronometer,
        color.getColor(context).toArgb(),
    )
}

private fun widgetBackgroundRadius(context: Context): Dp =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val density = context.resources.displayMetrics.density
        (context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / density).dp
    } else {
        28.dp
    }

@Composable
private fun eyebrowStyle(color: ColorProvider) = TextStyle(
    color = color,
    fontSize = 12.sp,
    fontWeight = FontWeight.Medium,
)

@Composable
private fun titleStyle(color: ColorProvider) = TextStyle(
    color = color,
    fontSize = 16.sp,
    fontWeight = FontWeight.Bold,
)

@Composable
private fun timerStyle(color: ColorProvider) = TextStyle(
    color = color,
    fontSize = 26.sp,
    fontWeight = FontWeight.Bold,
)

@Composable
private fun bodyStyle(color: ColorProvider) = TextStyle(
    color = color,
    fontSize = 13.sp,
)

class ToggleTrackerWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val id = requireNotNull(parameters[trackerIdKey]?.toLongOrNull()) {
            "Tracker widget action is missing its tracker ID."
        }
        val container = (context.applicationContext as TempoApplication).container
        val tracker = requireNotNull(container.database.trackerDao().getById(id)) {
            "Tracker $id no longer exists."
        }
        if (tracker.isRunning) {
            container.repository.pauseTracker(tracker)
        } else {
            container.repository.startOrResumeTracker(tracker)
        }
        TempoWidget.refresh(context)
    }
}

class ToggleGoalWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val id = requireNotNull(parameters[goalIdKey]?.toLongOrNull()) {
            "Goal widget action is missing its goal ID."
        }
        val container = (context.applicationContext as TempoApplication).container
        val goal = requireNotNull(container.database.goalDao().getById(id)) {
            "Goal $id no longer exists."
        }
        container.repository.togglePauseGoal(goal)
        TempoWidget.refresh(context)
    }
}

class SleepWidgetToggleAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val container = (context.applicationContext as TempoApplication).container
        val repository = container.repository
        val activeSession = repository.getActiveSleepSession()
        if (activeSession == null) {
            SleepTrackingService.start(context)
            withTimeout(SLEEP_WIDGET_ACTION_TIMEOUT_MILLIS) {
                while (repository.getActiveSleepSession() == null) delay(100)
            }
        } else if (container.sleepTrackerController.state.value.isTracking) {
            SleepTrackingService.stop(context)
            withTimeout(SLEEP_WIDGET_ACTION_TIMEOUT_MILLIS) {
                while (repository.getActiveSleepSession() != null) delay(100)
            }
        } else {
            repository.updateSleepSession(
                activeSession.copy(
                    trackingEndMillis = System.currentTimeMillis(),
                    isActive = false,
                ),
            )
            SleepTrackingService.stop(context)
        }
        TempoWidget.refresh(context)
    }
}

private const val SLEEP_WIDGET_ACTION_TIMEOUT_MILLIS = 10_000L

class TempoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TempoWidget()
}

class GoalWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GoalWidget()
}

class SleepWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SleepWidget()
}
