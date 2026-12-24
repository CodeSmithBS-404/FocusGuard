package com.focusguard.app.ui.study

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.prefs.SoundscapeMode
import com.focusguard.app.data.local.entity.PomodoroPresetEntity
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.data.local.entity.TaskRecurrence
import com.focusguard.app.domain.timer.PomodoroConfig
import com.focusguard.app.domain.timer.PomodoroEngine
import com.focusguard.app.domain.timer.PomodoroPhase
import com.focusguard.app.domain.timer.PomodoroState
import com.focusguard.app.ui.components.EmptyTasksIllustration
import com.focusguard.app.ui.components.TonalCard
import androidx.compose.material.icons.rounded.AutoAwesome
import kotlinx.coroutines.launch
import com.focusguard.app.ui.theme.TabularNumeralStyle
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun StudyScreen(
    container: AppContainer,
    initialTab: Int = 0,
    initialNotesMode: Boolean = false,
    onOpenAiPlanner: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val viewModel: StudyViewModel = viewModel(
        factory = StudyViewModel.factory(
            taskRepository = container.studyTaskRepository,
            presetRepository = container.pomodoroPresetRepository,
            timerManager = container.pomodoroTimerManager,
            preferencesRepository = container.preferencesRepository,
            soundscapeEngine = container.soundscapeEngine
        )
    )
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val timerState by viewModel.pomodoroState.collectAsStateWithLifecycle()
    val guardSettings by viewModel.settings.collectAsStateWithLifecycle()
    val habits by container.habitRepository.observeActiveHabits().collectAsStateWithLifecycle(initialValue = emptyList())
    val habitLogs by container.habitRepository.observeLogsLast14Days().collectAsStateWithLifecycle(initialValue = emptyList())
    val goals by container.goalRepository.observeAllGoals().collectAsStateWithLifecycle(initialValue = emptyList())
    val milestones by container.goalRepository.observeAllMilestones().collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var showNotesInTab by remember(initialNotesMode) { mutableStateOf(initialNotesMode) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showManualPicker by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (selectedTab == 2 && !showNotesInTab) {
                FloatingActionButton(
                    onClick = { showAddTaskDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add study task")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            // Opaque pinned header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Focus",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenAiPlanner) {
                            Icon(
                                androidx.compose.material.icons.Icons.Rounded.AutoAwesome,
                                contentDescription = "AI Focus Planner",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (selectedTab == 0) {
                            IconButton(onClick = { com.focusguard.app.FocusClockActivity.launch(context) }) {
                                Icon(
                                    Icons.Rounded.Fullscreen,
                                    contentDescription = "Full-Screen Desk Clock",
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(onClick = { showManualPicker = true }) {
                                Icon(
                                    Icons.Rounded.Tune,
                                    contentDescription = "Manual Pomodoro setup",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                com.focusguard.app.ui.components.SegmentedPillBar(
                    labels = listOf(
                        "Timer",
                        "Habits",
                        "Notes & Goals"
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }

            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = if (selectedTab == 2 && showNotesInTab) 0.dp else 20.dp),
                label = "focus_tab"
            ) { tab ->
                when (tab) {
                    1 -> com.focusguard.app.ui.focus.HabitsTabContent(
                        habits = habits,
                        logsLast14Days = habitLogs,
                        anchorGateEnabled = guardSettings.habitAnchorGateEnabled,
                        onToggleAnchorGate = { enabled ->
                            scope.launch { container.preferencesRepository.setHabitAnchorGateEnabled(enabled) }
                        },
                        onToggleHabitLog = { id, dateKey, type ->
                            scope.launch { container.habitRepository.toggleCompletion(id, dateKey, type) }
                        },
                        onSaveHabit = { h ->
                            scope.launch { container.habitRepository.saveHabit(h) }
                        },
                        onDeleteHabit = { h ->
                            scope.launch { container.habitRepository.deleteHabit(h) }
                        }
                    )

                    0 -> Column(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f)) {
                            PomodoroTabContent(
                                state = timerState,
                                tasks = tasks.filter { !it.isCompleted },
                                presets = presets,
                                soundscapeMode = guardSettings.soundscapeMode,
                                soundscapeVolumePercent = guardSettings.soundscapeVolumePercent,
                                onSoundscapeChange = viewModel::setSoundscape,
                                onSoundscapeVolumeChange = { vol ->
                                    container.soundscapeEngine.setVolumePercent(vol)
                                    scope.launch { container.preferencesRepository.setSoundscapeVolumePercent(vol) }
                                },
                                studyToUnlockEnabled = guardSettings.studyToUnlockEnabled,
                                earnRatioLabel = "${guardSettings.studyEarnFocusMinutes}m → ${guardSettings.studyEarnBreakMinutes}m",
                                deskAutoEnter = guardSettings.pomodoroDeskAutoEnter,
                                deskAutoDim = guardSettings.pomodoroDeskAutoDim,
                                onToggleDeskAutoEnter = viewModel::setDeskAutoEnter,
                                onToggleDeskAutoDim = viewModel::setDeskAutoDim,
                                onOpenDeskClock = { com.focusguard.app.FocusClockActivity.launch(context) },
                                onSelectPreset = viewModel::applyPreset,
                                onDeletePreset = viewModel::deletePreset,
                                onCustomClick = { showManualPicker = true },
                                onLinkTask = viewModel::linkTask,
                                onStartOrResume = {
                                    viewModel.startOrResumeTimer()
                                    if (guardSettings.pomodoroDeskAutoEnter) {
                                        com.focusguard.app.FocusClockActivity.launch(context)
                                    }
                                },
                                onPause = viewModel::pauseTimer,
                                onReset = viewModel::resetTimer,
                                onSkip = viewModel::skipPhase,
                                onExtend5m = viewModel::extendFiveMinutes,
                                onToggleAutoBreaks = viewModel::setAutoStartBreaks,
                                onToggleAutoNextFocus = viewModel::setAutoStartNextFocus,
                                onToggleKeepBreaksLocked = viewModel::setKeepBreaksLocked,
                                onToggleAutoDnd = { enable ->
                                    if (enable && !PermissionHelper.hasNotificationPolicyAccess(context)) {
                                        PermissionHelper.launchSafely(context, PermissionHelper.notificationPolicySettingsIntent())
                                    } else {
                                        viewModel.setAutoDndEnabled(enable)
                                    }
                                },
                                onSubmitReflection = viewModel::submitReflection,
                                onDismissReflection = viewModel::dismissReflection
                            )
                        }
                        FocusQuickResetRow(
                            onOpenUrgeReset = {
                                if (PermissionHelper.hasOverlayPermission(context)) {
                                    container.overlayManager.showUrgeSurfingOverlay(
                                        pinnedMicroAction = "Take 3 slow breaths, then return to your study focus.",
                                        onCompleted = { container.pomodoroTimerManager.recordUrgeDefeated() }
                                    )
                                }
                            }
                        )
                    }

                    else -> Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (showNotesInTab) 20.dp else 0.dp,
                                    vertical = 8.dp
                                ),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = showNotesInTab,
                                onClick = { showNotesInTab = true },
                                label = { Text("Pinned Notes", maxLines = 1, softWrap = false) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                            FilterChip(
                                selected = !showNotesInTab,
                                onClick = { showNotesInTab = false },
                                label = { Text("Goals & Tasks", maxLines = 1, softWrap = false) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        if (showNotesInTab) {
                            Box(modifier = Modifier.weight(1f)) {
                                com.focusguard.app.ui.notes.NotesScreen(
                                    container = container,
                                    onOpenAiPlanner = onOpenAiPlanner
                                )
                            }
                        } else {
                            Box(modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)) {
                                com.focusguard.app.ui.focus.GoalsSectionCard(
                                    goals = goals,
                                    milestones = milestones,
                                    onCreateGoal = { title, desc, target, steps ->
                                        scope.launch {
                                            container.goalRepository.createGoalWithMilestones(title, desc, target, "Study", steps)
                                        }
                                    },
                                    onToggleMilestone = { m ->
                                        scope.launch { container.goalRepository.toggleMilestone(m) }
                                    },
                                    onDeleteGoal = { g ->
                                        scope.launch { container.goalRepository.deleteGoal(g) }
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                TasksTabContent(
                                    tasks = tasks,
                                    onToggleComplete = { viewModel.toggleTaskCompleted(context, it) },
                                    onDelete = { viewModel.deleteTask(context, it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showManualPicker) {
        ManualPomodoroDialog(
            current = PomodoroConfig(
                focusMinutes = timerState.focusMinutes,
                shortBreakMinutes = timerState.shortBreakMinutes,
                longBreakMinutes = timerState.longBreakMinutes,
                roundsBeforeLongBreak = timerState.roundsBeforeLongBreak
            ),
            onDismiss = { showManualPicker = false },
            onApply = { cfg ->
                viewModel.applyConfig(cfg.focusMinutes, cfg.shortBreakMinutes, cfg.longBreakMinutes, cfg.roundsBeforeLongBreak)
                showManualPicker = false
            },
            onSavePreset = { name, cfg ->
                viewModel.saveCustomPreset(name, cfg.focusMinutes, cfg.shortBreakMinutes, cfg.longBreakMinutes, cfg.roundsBeforeLongBreak)
                viewModel.applyConfig(cfg.focusMinutes, cfg.shortBreakMinutes, cfg.longBreakMinutes, cfg.roundsBeforeLongBreak)
                showManualPicker = false
            }
        )
    }

    if (showAddTaskDialog) {
        AddTaskDialog(
            onDismiss = { showAddTaskDialog = false },
            onSave = { title, subject, dueMillis, priority, recurrence, targetPomos ->
                viewModel.saveTask(context, title, subject, dueMillis, priority, recurrence, targetPomos)
                showAddTaskDialog = false
            }
        )
    }
}

@Composable
private fun PomodoroTabContent(
    state: PomodoroState,
    tasks: List<StudyTaskEntity>,
    presets: List<PomodoroPresetEntity>,
    soundscapeMode: SoundscapeMode,
    soundscapeVolumePercent: Int,
    onSoundscapeChange: (SoundscapeMode) -> Unit,
    onSoundscapeVolumeChange: (Int) -> Unit,
    studyToUnlockEnabled: Boolean,
    earnRatioLabel: String,
    deskAutoEnter: Boolean,
    deskAutoDim: Boolean,
    onToggleDeskAutoEnter: (Boolean) -> Unit,
    onToggleDeskAutoDim: (Boolean) -> Unit,
    onOpenDeskClock: () -> Unit,
    onSelectPreset: (PomodoroPresetEntity) -> Unit,
    onDeletePreset: (PomodoroPresetEntity) -> Unit,
    onCustomClick: () -> Unit,
    onLinkTask: (StudyTaskEntity?) -> Unit,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onSkip: () -> Unit,
    onExtend5m: () -> Unit,
    onToggleAutoBreaks: (Boolean) -> Unit,
    onToggleAutoNextFocus: (Boolean) -> Unit,
    onToggleKeepBreaksLocked: (Boolean) -> Unit,
    onToggleAutoDnd: (Boolean) -> Unit,
    onSubmitReflection: (String) -> Unit,
    onDismissReflection: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 400),
        label = "pomodoro_ring"
    )

    val ringColor = when (state.phase) {
        PomodoroPhase.SHORT_BREAK, PomodoroPhase.LONG_BREAK -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    var taskMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 8.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Post-Session Micro-Reflection strip
        if (state.pendingReflectionSessionId != null) {
            TonalCard(
                cornerRadius = 18.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Session complete! ${state.lastSessionMinutes}m · ${state.lastSessionUrges} urges defeated",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissReflection, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("DEEP" to "Deep", "GOOD" to "Good", "DISTRACTED" to "Distracted").forEach { (key, label) ->
                        OutlinedButton(
                            onClick = { onSubmitReflection(key) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Task-Linked Pomodoro Selector Pill
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { taskMenuExpanded = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (state.linkedTaskId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.linkedTaskTitle != null) {
                        "Focusing on: ${state.linkedTaskTitle} (${state.linkedTaskCompletedPomodoros}/${state.linkedTaskTargetPomodoros})"
                    } else {
                        "Focusing on: Select Task"
                    },
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumeralStyle),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DropdownMenu(
                expanded = taskMenuExpanded,
                onDismissRequest = { taskMenuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("No linked task") },
                    onClick = {
                        onLinkTask(null)
                        taskMenuExpanded = false
                    }
                )
                tasks.forEach { task ->
                    DropdownMenuItem(
                        text = { Text("${task.title} (${task.completedPomodoros}/${task.targetPomodoros})") },
                        onClick = {
                            onLinkTask(task)
                            taskMenuExpanded = false
                        }
                    )
                }
            }
        }

        // Cycle phase pills
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (state.isStrictLockActive) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = state.phaseLabel,
                    style = MaterialTheme.typography.labelMedium.merge(TabularNumeralStyle),
                    color = if (state.isStrictLockActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
            if (state.sessionUrgesDefeated > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "${state.sessionUrgesDefeated} urges defeated",
                            style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Circular Countdown Dial
        Box(
            modifier = Modifier.size(220.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 14.dp.toPx()
                drawArc(trackColor, -90f, 360f, false, style = Stroke(width = stroke, cap = StrokeCap.Round))
                drawArc(ringColor, -90f, 360f * animatedProgress, false, style = Stroke(width = stroke, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = when (state.phase) {
                        PomodoroPhase.FOCUS -> "DEEP FOCUS"
                        PomodoroPhase.SHORT_BREAK -> "SHORT BREAK"
                        PomodoroPhase.LONG_BREAK -> "LONG BREAK"
                        PomodoroPhase.IDLE -> "READY"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = ringColor
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.formattedTime,
                    style = MaterialTheme.typography.displayLarge.merge(TabularNumeralStyle),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${state.focusMinutes}/${state.shortBreakMinutes}/${state.longBreakMinutes}m · ${state.completedSessions} done",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        // Saved & built-in presets strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { preset ->
                val isSelected = state.focusMinutes == preset.focusMinutes &&
                    state.shortBreakMinutes == preset.shortBreakMinutes &&
                    state.longBreakMinutes == preset.longBreakMinutes
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectPreset(preset) },
                    enabled = !state.isRunning,
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(preset.name, maxLines = 1, softWrap = false)
                            if (!preset.isBuiltIn && !state.isRunning) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Delete preset",
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { onDeletePreset(preset) }
                                )
                            }
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
            FilterChip(
                selected = false,
                onClick = onCustomClick,
                enabled = !state.isRunning,
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Custom", maxLines = 1, softWrap = false)
                    }
                }
            )
        }

        // Primary Controls (Fixed 24.dp Skip icon matching Reset!)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onReset,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(52.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset", modifier = Modifier.size(24.dp))
            }

            Button(
                onClick = if (state.isRunning) onPause else onStartOrResume,
                modifier = Modifier
                    .height(56.dp)
                    .width(156.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ringColor,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = if (state.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.isRunning) "Pause" else "Start",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false
                )
            }

            OutlinedButton(
                onClick = onSkip,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(52.dp)
            ) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Skip phase", modifier = Modifier.size(24.dp))
            }
        }

        // Active Break Recharge Prompts (shown during Short/Long Break phases)
        if (state.isBreakPhase) {
            var waterChecked by remember(state.phase, state.currentRound) { mutableStateOf(false) }
            var postureChecked by remember(state.phase, state.currentRound) { mutableStateOf(false) }
            var eyeChecked by remember(state.phase, state.currentRound) { mutableStateOf(false) }
            TonalCard(
                cornerRadius = 20.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                contentPadding = 14.dp
            ) {
                Text("Active Break Recharge", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                RechargeCheckRow("Sip a glass of water", waterChecked) { waterChecked = it }
                RechargeCheckRow("Relax jaw & drop your shoulders", postureChecked) { postureChecked = it }
                RechargeCheckRow("Look 20 ft away for 20 seconds", eyeChecked) { eyeChecked = it }
            }
        }

        // +5 Min Flow Extension & Full-Screen Desk Clock
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onExtend5m, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("+5 min", maxLines = 1)
            }
            OutlinedButton(onClick = onOpenDeskClock, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Desk Clock", maxLines = 1)
            }
        }

        // Automation, Desk Clock & Focus DND controls
        TonalCard(contentPadding = 14.dp) {
            Text("Cycle Automation & Desk Mode", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            MiniSwitchRow("Auto-enter Full-Screen on Start", deskAutoEnter, onToggleDeskAutoEnter)
            MiniSwitchRow("Desk Clock Auto-Dim (OLED, 30s)", deskAutoDim, onToggleDeskAutoDim)
            MiniSwitchRow("Auto-start Breaks", state.autoStartBreaks, onToggleAutoBreaks)
            MiniSwitchRow("Auto-start Next Focus", state.autoStartNextFocus, onToggleAutoNextFocus)
            MiniSwitchRow("Keep Breaks Strictly Locked", state.keepBreaksLocked, onToggleKeepBreaksLocked)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.DoNotDisturbOn, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto Focus DND", style = MaterialTheme.typography.bodyMedium)
                    Text("Calls still ring; restores on break", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                com.focusguard.app.ui.components.FocusSwitch(checked = state.autoDndEnabled, onCheckedChange = onToggleAutoDnd)
            }
        }

        // Upgraded 4-Track Offline Focus Soundscape Mini-Player
        com.focusguard.app.ui.components.SoundscapePlayerCard(
            activeMode = soundscapeMode,
            volumePercent = soundscapeVolumePercent,
            onSelectMode = onSoundscapeChange,
            onChangeVolume = onSoundscapeVolumeChange
        )

        if (studyToUnlockEnabled) {
            TonalCard(
                cornerRadius = 18.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                contentPadding = 14.dp
            ) {
                Text(
                    text = "Study-to-Unlock earning: $earnRatioLabel",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun RechargeCheckRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onToggle,
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (checked) TextDecoration.LineThrough else null,
            color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MiniSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        com.focusguard.app.ui.components.FocusSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ManualPomodoroDialog(
    current: PomodoroConfig,
    onDismiss: () -> Unit,
    onApply: (PomodoroConfig) -> Unit,
    onSavePreset: (String, PomodoroConfig) -> Unit
) {
    var focusText by remember { mutableStateOf(current.focusMinutes.toString()) }
    var shortBreakText by remember { mutableStateOf(current.shortBreakMinutes.toString()) }
    var longBreakText by remember { mutableStateOf(current.longBreakMinutes.toString()) }
    var roundsText by remember { mutableStateOf(current.roundsBeforeLongBreak.toString()) }
    var presetName by remember { mutableStateOf("") }

    val focusVal = PomodoroEngine.parseBoundedInt(focusText, PomodoroConfig.MIN_FOCUS_MIN, PomodoroConfig.MAX_FOCUS_MIN)
    val shortVal = PomodoroEngine.parseBoundedInt(shortBreakText, PomodoroConfig.MIN_SHORT_BREAK_MIN, PomodoroConfig.MAX_SHORT_BREAK_MIN)
    val longVal = PomodoroEngine.parseBoundedInt(longBreakText, PomodoroConfig.MIN_LONG_BREAK_MIN, PomodoroConfig.MAX_LONG_BREAK_MIN)
    val roundsVal = PomodoroEngine.parseBoundedInt(roundsText, PomodoroConfig.MIN_ROUNDS, PomodoroConfig.MAX_ROUNDS)
    val valid = focusVal != null && shortVal != null && longVal != null && roundsVal != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Manual Pomodoro Setup") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NumberStepperField(
                    label = "Focus Duration (1–180m)",
                    valueText = focusText,
                    isError = focusVal == null,
                    quickChips = listOf(15, 25, 45, 50, 90),
                    onValueChange = { focusText = it }
                )
                NumberStepperField(
                    label = "Short Break (1–60m)",
                    valueText = shortBreakText,
                    isError = shortVal == null,
                    quickChips = listOf(3, 5, 10, 15),
                    onValueChange = { shortBreakText = it }
                )
                NumberStepperField(
                    label = "Long Break (5–90m)",
                    valueText = longBreakText,
                    isError = longVal == null,
                    quickChips = listOf(10, 15, 20, 30),
                    onValueChange = { longBreakText = it }
                )
                NumberStepperField(
                    label = "Rounds before Long Break (2–8)",
                    valueText = roundsText,
                    isError = roundsVal == null,
                    quickChips = listOf(2, 3, 4, 6),
                    onValueChange = { roundsText = it }
                )
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name (optional to save)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (presetName.isNotBlank()) {
                    OutlinedButton(
                        enabled = valid,
                        onClick = {
                            val cfg = PomodoroConfig(focusVal!!, shortVal!!, longVal!!, roundsVal!!)
                            onSavePreset(presetName, cfg)
                        }
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                }
                Button(
                    enabled = valid,
                    onClick = {
                        val cfg = PomodoroConfig(focusVal!!, shortVal!!, longVal!!, roundsVal!!)
                        onApply(cfg)
                    }
                ) { Text("Apply") }
            }
        }
    )
}

@Composable
private fun NumberStepperField(
    label: String,
    valueText: String,
    isError: Boolean,
    quickChips: List<Int>,
    onValueChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val cur = valueText.toIntOrNull() ?: 1
                    onValueChange((cur - 1).coerceAtLeast(1).toString())
                },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp)
            ) { Icon(Icons.Rounded.Remove, contentDescription = "Decrease", modifier = Modifier.size(18.dp)) }

            OutlinedTextField(
                value = valueText,
                onValueChange = { raw -> if (raw.length <= 3 && raw.all { it.isDigit() }) onValueChange(raw) },
                isError = isError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                textStyle = MaterialTheme.typography.titleMedium.merge(TabularNumeralStyle)
            )

            OutlinedButton(
                onClick = {
                    val cur = valueText.toIntOrNull() ?: 1
                    onValueChange((cur + 1).coerceAtMost(180).toString())
                },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp)
            ) { Icon(Icons.Rounded.Add, contentDescription = "Increase", modifier = Modifier.size(18.dp)) }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickChips.forEach { v ->
                FilterChip(
                    selected = valueText == v.toString(),
                    onClick = { onValueChange(v.toString()) },
                    label = { Text("$v", style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle)) }
                )
            }
        }
    }
}

@Composable
private fun TasksTabContent(
    tasks: List<StudyTaskEntity>,
    onToggleComplete: (StudyTaskEntity) -> Unit,
    onDelete: (StudyTaskEntity) -> Unit
) {
    val upcoming = tasks.filter { !it.isCompleted }
    val completed = tasks.filter { it.isCompleted }
    val formatter = remember { SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()) }

    if (tasks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EmptyTasksIllustration()
                Text("No study reminders yet", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tap + to schedule AlarmManager study reminders.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (upcoming.isNotEmpty()) {
            item(key = "upcoming_header", contentType = "section_header") {
                Text(
                    text = "Upcoming",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            items(upcoming, key = { it.id }, contentType = { "task_card" }) { task ->
                val dismissState = rememberSwipeToDismissBoxState(
                    confirmValueChange = { value ->
                        if (value == SwipeToDismissBoxValue.StartToEnd) {
                            onToggleComplete(task)
                        }
                        false
                    }
                )
                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromEndToStart = false,
                    backgroundContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 20.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text("Complete", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                ) {
                    TaskCard(
                        task = task,
                        formattedDue = formatter.format(Date(task.dueAtMillis)),
                        onToggleComplete = { onToggleComplete(task) },
                        onDelete = { onDelete(task) }
                    )
                }
            }
        }

        if (completed.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Completed",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            items(completed, key = { it.id }) { task ->
                TaskCard(
                    task = task,
                    formattedDue = formatter.format(Date(task.dueAtMillis)),
                    onToggleComplete = { onToggleComplete(task) },
                    onDelete = { onDelete(task) }
                )
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: StudyTaskEntity,
    formattedDue: String,
    onToggleComplete: () -> Unit,
    onDelete: () -> Unit
) {
    val priorityColor = when (task.priority) {
        TaskPriority.HIGH -> MaterialTheme.colorScheme.error
        TaskPriority.MEDIUM -> MaterialTheme.colorScheme.tertiary
        TaskPriority.LOW -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = task.isCompleted,
                onCheckedChange = { onToggleComplete() },
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.primary,
                    checkmarkColor = MaterialTheme.colorScheme.onPrimary
                )
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(task.priority.name, style = MaterialTheme.typography.labelSmall, color = priorityColor)
                    if (task.subject.isNotBlank()) {
                        Text("· ${task.subject}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    Text("· ${task.recurrence.name}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "· ${task.completedPomodoros}/${task.targetPomodoros} sess",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(formattedDue, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete task",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun AddTaskDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Long, TaskPriority, TaskRecurrence, Int) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var recurrence by remember { mutableStateOf(TaskRecurrence.ONCE) }
    var targetPomos by remember { mutableIntStateOf(2) }
    var dueAtMillis by remember { mutableLongStateOf(System.currentTimeMillis() + 60 * 60 * 1000L) }

    val dateFormatter = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("New Study Reminder") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Task title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject / tag") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Target Pomodoros: $targetPomos", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { targetPomos = (targetPomos - 1).coerceAtLeast(1) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        OutlinedButton(onClick = { targetPomos = (targetPomos + 1).coerceAtMost(12) }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = dueAtMillis }
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    cal.set(Calendar.YEAR, y)
                                    cal.set(Calendar.MONTH, m)
                                    cal.set(Calendar.DAY_OF_MONTH, d)
                                    dueAtMillis = cal.timeInMillis
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(dateFormatter.format(Date(dueAtMillis)), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val cal = Calendar.getInstance().apply { timeInMillis = dueAtMillis }
                            TimePickerDialog(
                                context,
                                { _, h, min ->
                                    cal.set(Calendar.HOUR_OF_DAY, h)
                                    cal.set(Calendar.MINUTE, min)
                                    cal.set(Calendar.SECOND, 0)
                                    dueAtMillis = cal.timeInMillis
                                },
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE),
                                false
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(timeFormatter.format(Date(dueAtMillis)), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                Text("Priority", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Repeat", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskRecurrence.entries.forEach { r ->
                        FilterChip(
                            selected = recurrence == r,
                            onClick = { recurrence = r },
                            label = { Text(r.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(onClick = { onSave(title, subject, dueAtMillis, priority, recurrence, targetPomos) }) {
                Text("Save")
            }
        }
    )
}

@Composable
private fun FocusQuickResetRow(onOpenUrgeReset: () -> Unit) {
    var eyeSecs by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(eyeSecs) {
        if (eyeSecs > 0) {
            kotlinx.coroutines.delay(1_000L)
            eyeSecs -= 1
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onOpenUrgeReset,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text("Urge Reset", maxLines = 1, softWrap = false)
        }
        OutlinedButton(
            onClick = { eyeSecs = if (eyeSecs > 0) 0 else 20 },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                if (eyeSecs > 0) "Eye Rest ${eyeSecs}s" else "20-20-20 Rest",
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

