package com.focusguard.app.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.prefs.SmartModePreset
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.domain.rewards.StudyUnlockEngine
import com.focusguard.app.ui.components.EyeRestIllustration
import com.focusguard.app.ui.components.TonalCard
import com.focusguard.app.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateToStudy: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onNavigateToInsights: () -> Unit = {},
    onNavigateToGuard: () -> Unit = {},
    onOpenAiPlanner: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(container))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var permissions by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    DisposableEffect(lifecycleOwner, context) {
        viewModel.refreshHistory()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = PermissionHelper.checkAll(context)
                viewModel.refreshHistory()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var eyeBreakSecondsLeft by remember { mutableIntStateOf(0) }
    LaunchedEffect(eyeBreakSecondsLeft) {
        if (eyeBreakSecondsLeft > 0) {
            delay(1_000L)
            eyeBreakSecondsLeft -= 1
        }
    }

    val screenScoreAnim by animateFloatAsState(state.screenHealthScore / 100f, tween(600), label = "scr_ring")
    val earScoreAnim by animateFloatAsState(state.earHealthScore / 100f, tween(600), label = "ear_ring")
    val screenColor = when {
        state.screenHealthScore >= 80 -> MaterialTheme.colorScheme.primary
        state.screenHealthScore >= 55 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    val earColor = when {
        state.earHealthScore >= 80 -> MaterialTheme.colorScheme.secondary
        state.earHealthScore >= 55 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val timeFormatter = remember { SimpleDateFormat("EEE, h:mm a", Locale.getDefault()) }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.getDefault()) }
    val statusPrefix = if (state.isServiceRunning) "Guard Active" else "Monitor Paused"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Opaque pinned top header (zero status-bar bleed on scroll)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "FocusGuard",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$statusPrefix · ${numFmt.format(state.syncedEventCount)} events synced",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                    color = if (state.isServiceRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenAiPlanner,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                ) {
                    Icon(
                        androidx.compose.material.icons.Icons.Rounded.AutoAwesome,
                        contentDescription = "AI Focus Planner",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Split Ring Card — fixed ring + non-wrapping tabular metric values
            TonalCard(cornerRadius = 28.dp, contentPadding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(118.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val outerStroke = 10.dp.toPx()
                            val gap = 6.dp.toPx()
                            val innerStroke = 8.dp.toPx()

                            drawArc(trackColor, -90f, 360f, false, style = Stroke(outerStroke, cap = StrokeCap.Round))
                            drawArc(screenColor, -90f, 360f * screenScoreAnim, false, style = Stroke(outerStroke, cap = StrokeCap.Round))

                            val inset = outerStroke / 2f + gap + innerStroke / 2f
                            val innerTopLeft = Offset(inset, inset)
                            val innerSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                            drawArc(trackColor, -90f, 360f, false, innerTopLeft, innerSize, style = Stroke(innerStroke, cap = StrokeCap.Round))
                            drawArc(earColor, -90f, 360f * earScoreAnim, false, innerTopLeft, innerSize, style = Stroke(innerStroke, cap = StrokeCap.Round))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${state.combinedHealthScore}",
                                style = MaterialTheme.typography.headlineMedium.merge(TabularNumeralStyle),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = state.healthLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = screenColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SplitMetric("Screen Health", "${state.screenHealthScore}/100", screenColor)
                        SplitMetric("Ear Health", "${state.earHealthScore}/100", earColor)
                        SplitMetric("Scroll Budget", "${state.recreationalMinutesToday}/${state.dailyBudgetMinutes}m", MaterialTheme.colorScheme.tertiary)
                        SplitMetric("Study Today", "${state.studyMinutesToday}m", MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Prominent Today's Activity (Digital Wellbeing) Card
            TonalCard(cornerRadius = 22.dp, contentPadding = 16.dp, onClick = onNavigateToInsights) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Today's Activity",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            com.focusguard.app.domain.history.TodayActivityAggregator.formatDurationCompact(state.todayTotalScreenSeconds),
                            style = MaterialTheme.typography.headlineMedium.merge(TabularNumeralStyle),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${state.todayUnlockCount}",
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumeralStyle),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text("Unlocks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${state.todayAppOpens}",
                                style = MaterialTheme.typography.titleMedium.merge(TabularNumeralStyle),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text("Opens", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (state.todayTotalScreenSeconds > 0L) {
                    Spacer(Modifier.height(6.dp))
                    val deltaText = com.focusguard.app.domain.history.TodayActivityAggregator.formatDeltaVsYesterday(
                        state.todayDeltaVsYesterdaySeconds
                    )
                    val isDownOrSame = state.todayDeltaVsYesterdaySeconds <= 0L
                    Text(
                        text = "$deltaText · Tap for apps & timeline",
                        style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                        color = if (isDownOrSame) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Daily Study Goal & Weekly Streak Freeze Bar
            TonalCard(cornerRadius = 20.dp, contentPadding = 14.dp) {
                val goal = state.dailyStudyGoalMinutes.coerceAtLeast(15)
                val frac = (state.studyMinutesToday.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Daily Study Goal · ${state.studyMinutesToday}/${goal}m",
                        style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        if (state.streakFreezeAvailable) "1 Freeze Ready" else "Freeze Used",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.streakFreezeAvailable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { frac },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            }

            // Earned Break Balance pill (Study-to-Unlock)
            if (state.studyToUnlockEnabled) {
                TonalCard(
                    cornerRadius = 18.dp,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Earned Break Balance", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            text = StudyUnlockEngine.formatBalance(state.earnedBreakSeconds),
                            style = MaterialTheme.typography.titleMedium.merge(TabularNumeralStyle),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Smart Modes Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    SmartModePreset.DEEP_STUDY to "Deep Study",
                    SmartModePreset.EXAM_CRUNCH to "Exam Crunch",
                    SmartModePreset.SAFE_LISTENING to "Safe Listening",
                    SmartModePreset.SLEEP_SHIELD to "Sleep Shield"
                ).forEach { (preset, label) ->
                    FilterChip(
                        selected = state.activeSmartMode == preset,
                        onClick = { viewModel.applySmartMode(context, preset) },
                        label = { Text(label, maxLines = 1, softWrap = false) },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (preset == SmartModePreset.EXAM_CRUNCH) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            selectedLabelColor = if (preset == SmartModePreset.EXAM_CRUNCH) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    )
                }
            }

            if (!permissions.allGranted) {
                TonalCard(
                    cornerRadius = 18.dp,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                    borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f),
                    onClick = onOpenPermissions,
                    contentPadding = 14.dp
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${permissions.grantedCount}/4 core permissions ready — tap to finish Setup",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            // Quick Focus Card (isolated 1s timer leaf composable, crisp non-clipping controls)
            QuickFocusCard(
                timerManager = container.pomodoroTimerManager,
                streakDays = state.currentStreakDays,
                onToggle = viewModel::togglePomodoro,
                onOpenStudy = onNavigateToStudy
            )

            // Compact Detox Progress Card (taps straight to Adaptive Detox Plan in Guard)
            TonalCard(
                cornerRadius = 18.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                onClick = onNavigateToGuard,
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.detoxEnabled) {
                                val stage = com.focusguard.app.domain.recovery.RecoveryStage.fromLevel(state.detoxStageLevel)
                                "Detox Progress · Stage ${stage.level} (${stage.title})"
                            } else {
                                "Detox Progress · Paused"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (state.detoxPlanCount > 0) {
                                "↓ ${state.detoxMinutesReductionPct}% time · ↓ ${state.detoxOpensReductionPct}% opens · ${state.detoxCleanStreakDays}d clean"
                            } else {
                                "Tap to set up your 7-day baseline & tapering plan"
                            },
                            style = MaterialTheme.typography.bodySmall.merge(TabularNumeralStyle),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            "Plan",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 60-Second Urge Surfing Panic Reset (4-7-8 breathing + pinned micro-action)
            TonalCard(
                cornerRadius = 18.dp,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                onClick = {
                    val micro = state.pinnedNote?.checklist?.firstOrNull { !it.isChecked }?.text
                        ?: state.pinnedNote?.title
                        ?: "Open your notes & complete one tiny sentence"
                    container.overlayManager.showUrgeSurfingOverlay(
                        pinnedMicroAction = micro,
                        onCompleted = { container.pomodoroTimerManager.recordUrgeDefeated() }
                    )
                },
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Surf an Urge · 60s Reset", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "4-7-8 breathing to outlast cravings",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Start", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
                    }
                }
            }

            // 20-20-20 Animated Eye Rest Card
            TonalCard(
                cornerRadius = 20.dp,
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                onClick = { eyeBreakSecondsLeft = if (eyeBreakSecondsLeft > 0) 0 else 20 },
                contentPadding = 14.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EyeRestIllustration(active = eyeBreakSecondsLeft > 0, sizeDp = 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (eyeBreakSecondsLeft > 0) "Look 20 ft away · ${eyeBreakSecondsLeft}s left" else "20-20-20 Eye Break",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            if (eyeBreakSecondsLeft > 0) "Relax your blink & soften your gaze" else "Tap to start a gentle 20-second eye rest",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Pinned Study Note Card
            TonalCard(
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                onClick = onNavigateToNotes
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pinned to Pop-Up", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(6.dp))
                val pinned = state.pinnedNote
                Text(
                    pinned?.title ?: "Tap to pin a Study Focus note",
                    style = MaterialTheme.typography.titleMedium
                )
                if (pinned != null && pinned.content.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        pinned.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Today's Next 3 Reminders
            TonalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Next Reminders", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "See all",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { onNavigateToStudy() }
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (state.upcomingTasks.isEmpty()) {
                    Text("All caught up for today.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    state.upcomingTasks.forEach { task ->
                        val dotColor = when (task.priority) {
                            TaskPriority.HIGH -> MaterialTheme.colorScheme.error
                            TaskPriority.MEDIUM -> MaterialTheme.colorScheme.tertiary
                            TaskPriority.LOW -> MaterialTheme.colorScheme.primary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(dotColor))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${task.subject.ifBlank { "Study" }} · ${timeFormatter.format(Date(task.dueAtMillis))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (task.completedPomodoros > 0 || task.targetPomodoros > 1) {
                                Text(
                                    "${task.completedPomodoros}/${task.targetPomodoros}",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun QuickFocusCard(
    timerManager: com.focusguard.app.domain.timer.PomodoroTimerManager,
    streakDays: Int,
    onToggle: () -> Unit,
    onOpenStudy: () -> Unit
) {
    val pomo by timerManager.state.collectAsStateWithLifecycle()
    TonalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (pomo.isRunning) "Focus Active" else "Quick Focus",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${pomo.formattedTime} · ${streakDays}d streak",
                    style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onToggle,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        if (pomo.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (pomo.isRunning) "Pause" else "Start", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onOpenStudy,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("Open", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun SplitMetric(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle).copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}
