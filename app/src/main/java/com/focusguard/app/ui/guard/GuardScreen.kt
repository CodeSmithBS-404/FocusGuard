package com.focusguard.app.ui.guard

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.focusguard.app.data.local.entity.AppLimitEntity
import com.focusguard.app.ui.components.AppIconImage
import com.focusguard.app.ui.components.HeadphoneSafeMeter
import com.focusguard.app.ui.components.TonalCard
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuardScreen(
    container: AppContainer,
    onOpenPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: GuardViewModel = viewModel(factory = GuardViewModel.factory(container))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings

    var permissions by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissions = PermissionHelper.checkAll(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var editingApp by remember { mutableStateOf<AppLimitEntity?>(null) }
    var showUninstalled by remember { mutableStateOf(false) }
    var showAddAppsSheet by remember { mutableStateOf(false) }
    var showWhitelistSheet by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var testCapFeedback by remember { mutableStateOf<String?>(null) }
    val appGroups by container.appGroupDao.observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val todaySnapshot by container.usageHistoryRepository.snapshot.collectAsStateWithLifecycle()
    val todaySecondsByPkg = remember(todaySnapshot) {
        todaySnapshot.todayActivity.usedApps.associate { it.packageName to it.durationSeconds }
    }
    var expandTrackedApps by remember { mutableStateOf(true) }
    var expandDetoxSchedules by remember { mutableStateOf(false) }
    var expandEarHealth by remember(uiState.audioSnapshot.isHeadphonesConnected) {
        mutableStateOf(uiState.audioSnapshot.isHeadphonesConnected)
    }
    var expandExtremePass by remember { mutableStateOf(false) }

    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm a") }
    val bedtime = LocalTime.of(settings.bedtimeHour, settings.bedtimeMinute)
    val windDownStart = bedtime.minusMinutes(60)
    val nowMs = System.currentTimeMillis()
    val allPopupsPaused = settings.globalGuardPausedUntilMillis > nowMs
    val pauseMinsLeft = if (allPopupsPaused) {
        ((settings.globalGuardPausedUntilMillis - nowMs + 59_999L) / 60_000L).coerceAtLeast(1L)
    } else 0L
    val quickBlockActive = settings.strictStudyLockActive &&
        (settings.strictStudyEndsAtMillis == 0L || settings.strictStudyEndsAtMillis > nowMs)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Guard", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = when {
                            quickBlockActive -> "Focus Shield active"
                            allPopupsPaused -> "All pop-ups paused · ${pauseMinsLeft}m left"
                            uiState.isServiceRunning -> "Protection active"
                            else -> "Monitor paused"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            quickBlockActive -> MaterialTheme.colorScheme.primary
                            allPopupsPaused -> MaterialTheme.colorScheme.tertiary
                            uiState.isServiceRunning -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings & Diagnostics")
                }
            }
        }

        // Global Pause All Pop-Ups Toggle + Instant Quick Block
        item(key = "global_pause_toggle") {
            TonalCard(cornerRadius = 20.dp, contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pause All Pop-Ups",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (allPopupsPaused) "Muted for ${pauseMinsLeft}m more" else "Temporarily mute all alerts for 2 hours",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    com.focusguard.app.ui.components.FocusSwitch(
                        checked = allPopupsPaused,
                        onCheckedChange = { pause -> viewModel.toggleGlobalPausePopups(pause, durationMinutes = 120) }
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (quickBlockActive) {
                        Button(
                            onClick = { viewModel.stopQuickBlockNow() },
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Stop Focus Shield", maxLines = 1, softWrap = false)
                        }
                    } else {
                        Text(
                            "Block Now:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(15, 30, 60).forEach { mins ->
                            OutlinedButton(
                                onClick = { viewModel.activateQuickBlockNow(mins) },
                                modifier = Modifier.weight(1f).height(38.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                            ) {
                                Text(if (mins == 60) "1h" else "${mins}m", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // CARD 1 — Tracked Apps & Limits (Expanded by default)
        item(key = "card_tracked_apps_header") {
            CollapsibleGuardHeader(
                icon = Icons.Rounded.Timer,
                title = "Tracked Apps & Limits",
                subtitle = "${(uiState.installedApps.ifEmpty { uiState.apps }).count { it.isDistractionApp }} tracked · ${appGroups.count { it.isEnabled }} groups · ${settings.whitelistedStudyApps.size} study",
                expanded = expandTrackedApps,
                onToggle = { expandTrackedApps = !expandTrackedApps }
            )
        }

        if (expandTrackedApps) {
            item(key = "tracked_apps_search") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { showAddAppsSheet = true },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("+ Add Apps", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { showWhitelistSheet = true },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("Study Apps (${settings.whitelistedStudyApps.size})", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { viewModel.scanInstalledApps(context) },
                            enabled = !uiState.isScanningApps,
                            modifier = Modifier.height(40.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            if (uiState.isScanningApps) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Rounded.Refresh, contentDescription = "Scan", modifier = Modifier.size(16.dp))
                        }
                    }

                    // Compact App Groups (Shared Daily Budgets) summary card
                    TonalCard(cornerRadius = 16.dp, contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("App Groups (Shared Budgets)", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    if (appGroups.isEmpty()) "Group apps (e.g. IG + X) under one daily cap"
                                    else "${appGroups.size} active group(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { showCreateGroupDialog = true }) {
                                Text("+ Group", maxLines = 1, softWrap = false)
                            }
                        }
                        appGroups.forEach { grp ->
                            val usedMin = (grp.memberPackages().sumOf { todaySecondsByPkg[it] ?: 0L } / 60L).toInt()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(grp.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Text(
                                        "${grp.memberPackages().size} apps · ${usedMin}/${grp.dailyBudgetMinutes}m today",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                com.focusguard.app.ui.components.FocusSwitch(
                                    checked = grp.isEnabled,
                                    onCheckedChange = { viewModel.toggleAppGroup(grp.id, it) }
                                )
                                IconButton(onClick = { viewModel.deleteAppGroup(grp) }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove group", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::onSearchChange,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Filter tracked apps...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onSearchChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }

            items(
                items = uiState.installedApps.ifEmpty { uiState.apps },
                key = { it.packageName },
                contentType = { "tracked_app" }
            ) { app ->
                TrackedAppCard(
                    app = app,
                    isWhitelisted = app.packageName in settings.whitelistedStudyApps,
                    onToggle = { enabled -> viewModel.toggleDistractionApp(app, enabled) },
                    onClick = { editingApp = app }
                )
            }

            if (uiState.uninstalledApps.isNotEmpty()) {
                item(key = "uninstalled_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable { showUninstalled = !showUninstalled }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Not installed (${uiState.uninstalledApps.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (showUninstalled) "Hide" else "Show",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (showUninstalled) {
                    items(
                        items = uiState.uninstalledApps,
                        key = { "u_${it.packageName}" },
                        contentType = { "uninstalled_app" }
                    ) { app ->
                        TrackedAppCard(
                            app = app,
                            isWhitelisted = app.packageName in settings.whitelistedStudyApps,
                            onToggle = { enabled -> viewModel.toggleDistractionApp(app, enabled) },
                            onClick = { editingApp = app }
                        )
                    }
                }
            }
        }

        // CARD 2 — Adaptive Detox & Schedules (Collapsible)
        item(key = "card_detox_schedules_header") {
            CollapsibleGuardHeader(
                icon = Icons.Rounded.Bedtime,
                title = "Adaptive Detox & Schedules",
                subtitle = "Detox ${if (settings.adaptiveDetoxEnabled && !settings.detoxTaperingPaused) "ON" else "OFF"} · Bedtime ${if (settings.bedtimeGuardEnabled) bedtime.format(timeFormatter) else "OFF"} · ${uiState.routines.count { it.isEnabled }} routines",
                expanded = expandDetoxSchedules,
                onToggle = { expandDetoxSchedules = !expandDetoxSchedules }
            )
        }

        if (expandDetoxSchedules) {
            item(key = "adaptive_detox_plan") {
                AdaptiveDetoxPlanCard(
                    settings = settings,
                    plans = uiState.recoveryPlans,
                    isRecalculating = uiState.isRecalculatingDetox,
                    onToggleMaster = viewModel::toggleAdaptiveDetox,
                    onSelectPace = viewModel::selectDetoxPace,
                    onSelectStage = viewModel::selectDetoxStage,
                    onRecalculateBaseline = viewModel::recalculateDetoxBaseline,
                    onToggleSpeedBump = viewModel::setPreOpenSpeedBumpEnabled,
                    onToggleTrafficCaps = viewModel::setDailyOpenTrafficCapEnabled,
                    onToggleDimVeil = viewModel::setDopamineVeilEnabled,
                    onToggleIntentionCheck = viewModel::setIntentionTriggerCheckEnabled
                )
            }

            item(key = "neural_brain_card") {
                val nowHour = java.time.LocalTime.now().hour
                val pred = remember(uiState.syncedEventCount, settings.neuralWeightsJson, nowHour) {
                    container.neuralEngine.predict(
                        com.focusguard.app.domain.neural.NeuralFeatures(
                            hourOfDay = nowHour,
                            historicalRelapseRateAtHour = container.neuralEngine.getHistoricalRelapseRate(nowHour),
                            fatigueOrBedtimeProximity = if (nowHour >= 22 || nowHour <= 5) 0.7f else 0.15f
                        )
                    )
                }
                val (bestStrategy, bestPct) = remember(settings.neuralWeightsJson) {
                    container.neuralEngine.getMostEffectiveStrategy()
                }
                val riskHours = remember(settings.neuralWeightsJson) {
                    container.neuralEngine.getHighRiskHours(2)
                }
                val riskColor = when (pred.riskLabel) {
                    "High" -> MaterialTheme.colorScheme.error
                    "Moderate" -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.primary
                }
                TonalCard(cornerRadius = 22.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Neural Brain (On-Device)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(riskColor.copy(alpha = 0.18f))
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "${pred.riskLabel} · ${pred.relapseRiskPercent}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = riskColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Samples: ${pred.trainingSamples} · Best: ${bestStrategy.shortLabel} ($bestPct%) · Pause: ${pred.recommendedPauseSeconds}s",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (riskHours.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Learned peak-risk hours: ${riskHours.joinToString(", ") { h -> "%02d:00".format(h) }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }

            item(key = "routines_card") {
                ScheduledRoutinesCard(
                    routines = uiState.routines,
                    onAddRoutine = viewModel::saveRoutine,
                    onToggleRoutine = viewModel::toggleRoutine,
                    onDeleteRoutine = viewModel::deleteRoutine
                )
            }

            item(key = "health_rules_card") {
                TonalCard {
                    Text("Pop-Up & Screen Health Rules", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Overlay Backdrop Style",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    val backdropEntries = com.focusguard.app.core.prefs.OverlayBackdropStyle.entries
                    com.focusguard.app.ui.components.SegmentedPillBar(
                        labels = listOf("Pine", "Soft Dim", "Amber"),
                        selectedIndex = backdropEntries.indexOf(settings.overlayBackdropStyle).coerceAtLeast(0),
                        onSelect = { idx -> viewModel.setOverlayBackdropStyle(backdropEntries[idx]) }
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Min Gap Between Pop-Ups", style = MaterialTheme.typography.titleSmall)
                        Text("${settings.minPopupGapMinutes} min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = settings.minPopupGapMinutes.toFloat(),
                        onValueChange = { viewModel.setMinPopupGapMinutes(((it / 5).toInt() * 5).coerceIn(5, 60)) },
                        valueRange = 5f..60f,
                        track = { sliderState ->
                            SliderDefaults.Track(sliderState = sliderState, drawStopIndicator = {}, thumbTrackGapSize = 0.dp)
                        }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Daily Recreational Budget", style = MaterialTheme.typography.titleSmall)
                        Text("${settings.dailyRecreationalBudgetMinutes} min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Slider(
                        value = settings.dailyRecreationalBudgetMinutes.toFloat(),
                        onValueChange = { viewModel.setDailyBudget((it / 5).toInt() * 5) },
                        valueRange = 30f..180f,
                        track = { sliderState ->
                            SliderDefaults.Track(sliderState = sliderState, drawStopIndicator = {}, thumbTrackGapSize = 0.dp)
                        }
                    )
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(
                        icon = Icons.Rounded.Headphones,
                        title = "Auto-Pause Media (Call-Safe)",
                        subtitle = "Pauses music/reels on shields; never touches calls",
                        checked = settings.autoPauseMediaEnabled,
                        onCheckedChange = viewModel::setAutoPauseMediaEnabled
                    )
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(
                        icon = Icons.Rounded.TouchApp,
                        title = "Auto Force-Exit (Strict Normal)",
                        subtitle = if (settings.normalModeAutoForceExit) "5s countdown → auto-exit" else "Manual 'Close & Study'",
                        checked = settings.normalModeAutoForceExit,
                        onCheckedChange = viewModel::setNormalModeAutoForceExit
                    )
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(Icons.Rounded.RemoveRedEye, "20-20-20 Eye Rule", "Gentle eye break every 20m", settings.eyeCareEnabled) {
                        viewModel.setEyeCareEnabled(context, it)
                    }
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(
                        icon = Icons.Rounded.RemoveRedEye,
                        title = "Eye Rest: Tracked Apps & Study Only",
                        subtitle = if (settings.eyeRestTrackedAppsOnly) "Default — stops spam during normal use" else "All active screen time",
                        checked = settings.eyeRestTrackedAppsOnly,
                        onCheckedChange = viewModel::setEyeRestTrackedAppsOnly
                    )
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(Icons.Rounded.TouchApp, "Intentional Launch Prompt", "Ask 5m / 10m / 15m on app open", settings.intentionalLaunchEnabled, viewModel::setIntentionalLaunchEnabled)
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(Icons.Rounded.Bedtime, "Bedtime Wind-Down", "Starts ${windDownStart.format(timeFormatter)}", settings.bedtimeGuardEnabled) {
                        viewModel.setBedtimeGuard(context, it, settings.bedtimeHour, settings.bedtimeMinute)
                    }
                    TextButton(
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> viewModel.setBedtimeGuard(context, settings.bedtimeGuardEnabled, h, m) },
                                settings.bedtimeHour,
                                settings.bedtimeMinute,
                                false
                            ).show()
                        }
                    ) { Text("Target Bedtime: ${bedtime.format(timeFormatter)} — Change") }
                }
            }
        }

        // CARD 3 — Ear Health (60/60) (Auto-expands when headphones connected; 1-line status when unplugged)
        item(key = "card_ear_health_header") {
            val earSub = if (uiState.audioSnapshot.isHeadphonesConnected) {
                "${uiState.audioSnapshot.deviceName} · ${uiState.audioSnapshot.volumePercent}% vol"
            } else {
                "No headphones connected · Cap ${settings.safeVolumeCapPercent}%"
            }
            CollapsibleGuardHeader(
                icon = Icons.Rounded.Headphones,
                title = "Ear Health (60/60)",
                subtitle = earSub,
                expanded = expandEarHealth,
                onToggle = { expandEarHealth = !expandEarHealth }
            )
        }

        if (expandEarHealth) {
            item(key = "ear_health_body") {
                TonalCard {
                    val outLabel = if (uiState.audioSnapshot.isHeadphonesConnected) uiState.audioSnapshot.deviceName else "Speaker"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Output: $outLabel",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Media Vol: ${uiState.audioSnapshot.volumePercent}% (Cap ${settings.safeVolumeCapPercent}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.audioSnapshot.volumePercent > settings.safeVolumeCapPercent &&
                                    (uiState.audioSnapshot.isHeadphonesConnected || settings.applyCapToSpeaker)
                                ) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        OutlinedButton(
                            onClick = { testCapFeedback = viewModel.testVolumeCapNow() },
                            modifier = Modifier.height(38.dp),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Test Cap", maxLines = 1, softWrap = false)
                        }
                    }
                    testCapFeedback?.let { msg ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (uiState.audioSnapshot.isHeadphonesConnected) {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            HeadphoneSafeMeter(volumePercent = uiState.audioSnapshot.volumePercent)
                        }
                        val earMin = (uiState.earToday.totalListeningSeconds / 60L).toInt()
                        Text(
                            text = "${uiState.audioSnapshot.deviceName} · ${if (uiState.audioSnapshot.isAudioPlaying) "Playing" else "Silent"} · ${earMin}m today · ${uiState.audioSnapshot.continuousListeningMinutes}m continuous",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    HealthToggleRow(Icons.Rounded.Timer, "60/60 Ear Rule Guard", "Rest break after 60m continuous", settings.earGuardEnabled, viewModel::setEarGuardEnabled)
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.VolumeDown, "Auto-Safe Volume Limiter", "Headphone cap: ${settings.safeVolumeCapPercent}%", settings.autoSafeVolumeEnabled, viewModel::setAutoSafeVolumeEnabled)
                    Spacer(Modifier.height(2.dp))
                    com.focusguard.app.ui.components.SlimPercentSlider(
                        valuePercent = settings.safeVolumeCapPercent,
                        range = 40f..85f,
                        onValueChangePercent = viewModel::setSafeVolumeCapPercent
                    )
                    Spacer(Modifier.height(4.dp))
                    HealthToggleRow(Icons.Rounded.Lock, "Strict Volume Lock", "Blocks Volume-Up key above cap (requires Accessibility)", settings.strictVolumeLockEnabled, viewModel::setStrictVolumeLockEnabled)
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(Icons.Rounded.Speaker, "Apply Cap to Built-in Speaker", "Default off — headphones & earbuds only", settings.applyCapToSpeaker, viewModel::setApplyCapToSpeaker)
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(Icons.Rounded.WarningAmber, "Extreme Ear Guard", "Warn instantly at ≥80%", settings.extremeEarGuardEnabled, viewModel::setExtremeEarGuardEnabled)
                    Spacer(Modifier.height(6.dp))
                    HealthToggleRow(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.VolumeOff, "Force 10-Min Ear Rest Cutoff", "Audio Kill Switch on overuse", settings.forceEarRestCooldownEnabled, viewModel::setForceEarRestCooldownEnabled)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { PermissionHelper.launchSafely(context, PermissionHelper.bluetoothSettingsIntent()) },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Bluetooth Settings", maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        // CARD 4 — Extreme Mode & Focus Pass (Collapsible)
        item(key = "card_extreme_header") {
            val extremeActive = settings.extremeModeActive && settings.extremeModeEndsAtMillis > nowMs
            CollapsibleGuardHeader(
                icon = Icons.Rounded.Lock,
                title = "Extreme Mode & Focus Pass",
                subtitle = if (extremeActive) "Extreme Lock ACTIVE" else "Optional strict lock, Study-to-Unlock & diagnostics",
                expanded = expandExtremePass,
                onToggle = { expandExtremePass = !expandExtremePass }
            )
        }

        if (expandExtremePass) {
            item(key = "study_pass_quick") {
                TonalCard {
                    Text("Quick Pass & Rewards", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(8.dp))
                    HealthToggleRow(Icons.Rounded.TouchApp, "Study-to-Unlock Mode", "Earn ${settings.studyEarnBreakMinutes}m break per ${settings.studyEarnFocusMinutes}m study", settings.studyToUnlockEnabled, viewModel::setStudyToUnlockEnabled)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.toggleGlobalPausePopups(true, durationMinutes = 15) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Need App for Study (15m Pass)", maxLines = 1, softWrap = false)
                    }
                }
            }

            item(key = "extreme_mode_section") {
                ExtremeModeSection(
                    settings = settings,
                    permissions = permissions,
                    notes = uiState.allNotes,
                    onActivate = { mins, method, antiBypass, audioKill ->
                        viewModel.activateExtremeMode(context, mins, method, antiBypass, audioKill)
                    },
                    onUnlockConfirmed = viewModel::deactivateExtremeMode,
                    onPermissionsChanged = { permissions = PermissionHelper.checkAll(context) }
                )
            }

            item(key = "diagnostics_btn", contentType = "footer") {
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open System Health, Diagnostics & Test Bench")
                }
            }
        }
    }

    editingApp?.let { target ->
        AppLimitEditorDialog(
            app = target,
            isWhitelisted = target.packageName in settings.whitelistedStudyApps,
            onToggleWhitelist = { viewModel.toggleWhitelistedStudyApp(target.packageName) },
            onDismiss = { editingApp = null },
            onSave = { soft, hard, daily, cooldown, reentry, behavior ->
                viewModel.updateAppLimits(target, soft, hard, daily, cooldown, reentry, behavior)
                editingApp = null
            }
        )
    }

    if (showAddAppsSheet) {
        val trackedSet = remember(uiState.apps) {
            uiState.apps.filter { it.isDistractionApp }.map { it.packageName }.toSet()
        }
        AppPickerBottomSheet(
            title = "Select Distraction Apps",
            subtitle = "Choose any installed app to monitor & limit",
            selectedPackages = trackedSet,
            todaySecondsByPackage = todaySecondsByPkg,
            onTogglePackage = { info, enabled -> viewModel.togglePickedDistractionApp(info, enabled) },
            onDismiss = { showAddAppsSheet = false }
        )
    }

    if (showWhitelistSheet) {
        AppPickerBottomSheet(
            title = "Always Allowed (Study Apps)",
            subtitle = "Never blocked during Focus Lock, Extreme Mode or Bedtime",
            selectedPackages = settings.whitelistedStudyApps,
            todaySecondsByPackage = todaySecondsByPkg,
            onTogglePackage = { info, _ -> viewModel.toggleWhitelistedStudyApp(info.packageName) },
            onDismiss = { showWhitelistSheet = false }
        )
    }

    if (showCreateGroupDialog) {
        CreateAppGroupDialog(
            apps = uiState.installedApps.ifEmpty { uiState.apps },
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { name, pkgs, mins ->
                viewModel.saveAppGroup(name, pkgs, mins)
                showCreateGroupDialog = false
            }
        )
    }
}

@Composable
private fun HealthToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        Spacer(Modifier.width(8.dp))
        com.focusguard.app.ui.components.CompactSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TrackedAppCard(
    app: AppLimitEntity,
    isWhitelisted: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val borderMod = if (app.isDistractionApp) {
        Modifier.border(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(borderMod)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconImage(packageName = app.packageName, appName = app.appName, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isWhitelisted) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) { Text("Study Safe", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false) }
                }
            }
            Text(
                "${app.softLimitMinutes}m / ${app.hardLimitMinutes}m · Cap ${app.dailyCapMinutes}m · ${app.reentryCooldownMinutes}m lock",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        com.focusguard.app.ui.components.FocusSwitch(checked = app.isDistractionApp, onCheckedChange = onToggle)
    }
}

@Composable
private fun AppLimitEditorDialog(
    app: AppLimitEntity,
    isWhitelisted: Boolean,
    onToggleWhitelist: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int, Int, Int, String) -> Unit
) {
    var soft by remember(app) { mutableIntStateOf(app.softLimitMinutes) }
    var hard by remember(app) { mutableIntStateOf(app.hardLimitMinutes) }
    var daily by remember(app) { mutableIntStateOf(app.dailyCapMinutes) }
    var cooldown by remember(app) { mutableIntStateOf(app.cooldownMinutes) }
    var reentry by remember(app) { mutableIntStateOf(app.reentryCooldownMinutes) }
    var closeBehavior by remember(app) { mutableStateOf(app.closeBehavior) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconImage(app.packageName, app.appName, size = 32.dp)
                Spacer(Modifier.width(10.dp))
                Text("${app.appName} Rules")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Soft nudge: ${soft}m", style = MaterialTheme.typography.titleSmall)
                Slider(value = soft.toFloat(), onValueChange = { soft = it.toInt() }, valueRange = 1f..45f)
                Text("Hard intervention: ${hard.coerceAtLeast(soft)}m", style = MaterialTheme.typography.titleSmall)
                Slider(value = hard.toFloat(), onValueChange = { hard = it.toInt() }, valueRange = 5f..60f)
                Text("Daily cap: ${daily.coerceAtLeast(hard)}m", style = MaterialTheme.typography.titleSmall)
                Slider(value = daily.toFloat(), onValueChange = { daily = (it / 5).toInt() * 5 }, valueRange = 10f..180f)
                Text("Session reset: ${cooldown}m off-app", style = MaterialTheme.typography.titleSmall)
                Slider(value = cooldown.toFloat(), onValueChange = { cooldown = it.toInt() }, valueRange = 1f..15f)
                Text("Re-entry bounce lock: ${reentry}m", style = MaterialTheme.typography.titleSmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 5, 10, 15).forEach { mins ->
                        androidx.compose.material3.FilterChip(
                            selected = reentry == mins,
                            onClick = { reentry = mins },
                            label = { Text("${mins}m", maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text("Close behavior", style = MaterialTheme.typography.titleSmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        com.focusguard.app.data.local.entity.AppCloseBehavior.POPUP to "Pop-Up",
                        com.focusguard.app.data.local.entity.AppCloseBehavior.AUTO_EXIT to "Auto-Exit",
                        com.focusguard.app.data.local.entity.AppCloseBehavior.STUDY_LOCK_ONLY to "Lock Only"
                    ).forEach { (key, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = closeBehavior == key,
                            onClick = { closeBehavior = key },
                            label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Whitelist as Study App", style = MaterialTheme.typography.bodyMedium)
                    com.focusguard.app.ui.components.FocusSwitch(checked = isWhitelisted, onCheckedChange = { onToggleWhitelist() })
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = { onSave(soft, hard.coerceAtLeast(soft), daily.coerceAtLeast(hard), cooldown, reentry, closeBehavior) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
            ) { Text("Save") }
        }
    )
}

@Composable
private fun CollapsibleGuardHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    TonalCard(cornerRadius = 20.dp, contentPadding = 16.dp, onClick = onToggle) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (expanded) "Hide" else "Open",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

