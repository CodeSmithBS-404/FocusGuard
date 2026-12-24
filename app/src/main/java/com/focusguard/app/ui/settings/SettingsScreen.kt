package com.focusguard.app.ui.settings

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusguard.app.BuildConfig
import com.focusguard.app.core.backup.BackupSerializer
import com.focusguard.app.core.backup.FocusGuardBackup
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.prefs.GuardSettings
import com.focusguard.app.core.prefs.OverlayBackdropStyle
import com.focusguard.app.core.prefs.SurfaceMode
import com.focusguard.app.core.prefs.ThemeAccent
import com.focusguard.app.domain.monitor.LiveMonitorBridge
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.ui.components.RestrictedSettingsGuideCard
import com.focusguard.app.ui.components.TonalCard
import com.focusguard.app.ui.guard.SystemDiagnosticsCard
import com.focusguard.app.ui.guard.TestModeSection
import com.focusguard.app.ui.theme.TabularNumeralStyle
import com.focusguard.app.ui.theme.previewSwatchColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by container.preferencesRepository.settings
        .collectAsStateWithLifecycle(initialValue = GuardSettings())
    val liveMonitor by LiveMonitorBridge.state.collectAsStateWithLifecycle()
    val audioSnapshot by container.headphoneMonitor.snapshot.collectAsStateWithLifecycle()
    val synced by container.usageHistoryRepository.snapshot.collectAsStateWithLifecycle()
    val isServiceRunning by UsageMonitorService.isRunning.collectAsStateWithLifecycle()

    var permissions by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = PermissionHelper.checkAll(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Offline JSON Backup (SAF CreateDocument)
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                val backup = FocusGuardBackup(
                    dailyRecreationalBudgetMinutes = settings.dailyRecreationalBudgetMinutes,
                    dailyStudyGoalMinutes = settings.dailyStudyGoalMinutes,
                    themeAccent = settings.themeAccent.name,
                    surfaceMode = settings.surfaceMode.name,
                    overlayBackdropStyle = settings.overlayBackdropStyle.name,
                    notes = container.studyNoteRepository.observeAllNotes().first(),
                    tasks = container.studyTaskRepository.observeAllTasks().first(),
                    presets = container.pomodoroPresetRepository.observeAllPresets().first(),
                    routines = container.scheduledRoutineRepository.getAllRoutinesOnce()
                )
                val json = BackupSerializer.encode(backup)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Could not open backup destination")
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (res.isSuccess) "Offline backup saved!" else "Export failed: ${res.exceptionOrNull()?.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Offline JSON Restore (SAF OpenDocument)
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read backup file")
                val backup = BackupSerializer.decode(json).getOrThrow()
                container.preferencesRepository.updateDailyRecreationalBudget(backup.dailyRecreationalBudgetMinutes)
                container.preferencesRepository.setDailyStudyGoalMinutes(backup.dailyStudyGoalMinutes)
                runCatching { ThemeAccent.valueOf(backup.themeAccent) }.getOrNull()?.let {
                    container.preferencesRepository.setThemeAccent(it)
                }
                runCatching { SurfaceMode.valueOf(backup.surfaceMode) }.getOrNull()?.let {
                    container.preferencesRepository.setSurfaceMode(it)
                }
                runCatching { OverlayBackdropStyle.valueOf(backup.overlayBackdropStyle) }.getOrNull()?.let {
                    container.preferencesRepository.setOverlayBackdropStyle(it)
                }
                backup.notes.forEach { container.studyNoteRepository.saveNote(it) }
                backup.tasks.forEach { container.studyTaskRepository.addTask(it) }
                backup.presets.forEach {
                    container.pomodoroPresetRepository.saveCustomPreset(
                        it.name, it.focusMinutes, it.shortBreakMinutes, it.longBreakMinutes, it.roundsBeforeLongBreak
                    )
                }
                backup.routines.forEach { container.scheduledRoutineRepository.saveRoutine(it) }
                backup
            }
            withContext(Dispatchers.Main) {
                val msg = res.fold(
                    onSuccess = { b -> "Restored ${b.notes.size} notes, ${b.tasks.size} tasks & ${b.routines.size} routines!" },
                    onFailure = { e -> "Import failed: ${e.message}" }
                )
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val extremeActive = settings.extremeModeActive && System.currentTimeMillis() < settings.extremeModeEndsAtMillis

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Opaque pinned header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(4.dp))
            Column {
                Text("Settings & Appearance", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "FocusGuard v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // OEM Battery Optimization Guidance Banner
            TonalCard(
                cornerRadius = 18.dp,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f),
                borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f),
                contentPadding = 14.dp
            ) {
                Text(
                    "Background Battery Tip",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "Choose \"Allow background activity\" (or Unrestricted) instead of Smart Mode so volume capping and overlays stay instant.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { PermissionHelper.launchSafely(context, PermissionHelper.appInfoIntent(context)) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Open App Battery Usage", maxLines = 1)
                }
            }

            // Theme Studio: 12 Curated 92/8 Accent Palettes + 4 Surface Modes
            TonalCard {
                Text("Theme Studio · 12 Palettes", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "92% neutral canvas, 8% refined accent. Over-app sheets stay frosted dark glass with calm Emerald accent.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeAccent.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { accent ->
                                val isDynamicSupported = accent != ThemeAccent.DYNAMIC_MATERIAL_YOU ||
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                                val selected = settings.themeAccent == accent
                                val swatch = previewSwatchColor(accent)
                                val secondarySwatch = com.focusguard.app.ui.theme.previewSecondarySwatchColor(accent)

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .alpha(if (isDynamicSupported) 1f else 0.45f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                            else MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable(enabled = isDynamicSupported) {
                                            scope.launch { container.preferencesRepository.setThemeAccent(accent) }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(modifier = Modifier.size(width = 30.dp, height = 22.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .align(Alignment.CenterEnd)
                                                .clip(CircleShape)
                                                .background(secondarySwatch.copy(alpha = 0.85f))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .align(Alignment.CenterStart)
                                                .clip(CircleShape)
                                                .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                                                .background(swatch),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            accent.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            if (isDynamicSupported) accent.description else "Android 12+ only",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Surface Mode", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SurfaceMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.surfaceMode == mode,
                            onClick = { scope.launch { container.preferencesRepository.setSurfaceMode(mode) } },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }

            // Daily Study Goal
            TonalCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Daily Study Goal", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${settings.dailyStudyGoalMinutes}m / day",
                        style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    "Includes 1 free Streak Freeze per week so one busy day won't reset your streak.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = settings.dailyStudyGoalMinutes.toFloat(),
                    onValueChange = { m ->
                        val stepped = ((m / 15f).toInt() * 15).coerceIn(15, 240)
                        scope.launch { container.preferencesRepository.setDailyStudyGoalMinutes(stepped) }
                    },
                    valueRange = 15f..240f
                )
            }

            // Data & Privacy: Local Offline Backup & Restore
            TonalCard {
                Text("Data & Privacy (100% Offline)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Export or restore Notes, Tasks, Presets, Routines, and Settings as a local .json file — zero cloud, zero INTERNET permission.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { exportLauncher.launch("focusguard-backup.json") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export .json", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import .json", maxLines = 1)
                    }
                }
            }

            // 1-Tap Full Self-Check Checklist
            FullSelfCheckCard(container = container)

            // Live System Health & Test Bench
            SystemDiagnosticsCard(
                container = container,
                permissions = permissions,
                isServiceRunning = isServiceRunning,
                liveMonitor = liveMonitor,
                audioSnapshot = audioSnapshot,
                syncedEventCount = synced.history.syncedEventCount,
                extremeModeActive = extremeActive,
                normalAutoForceExit = settings.normalModeAutoForceExit,
                overlayBackdropStyle = settings.overlayBackdropStyle,
                onRestartService = {
                    UsageMonitorService.stop(context)
                    UsageMonitorService.start(context)
                    scope.launch { container.usageHistoryRepository.syncFromSystem(settings.whitelistedStudyApps) }
                },
                onOpenPermissions = onOpenPermissions,
                onPermissionsChanged = { permissions = PermissionHelper.checkAll(context) }
            )

            // Android 13+ Restricted Settings Helper
            if (!permissions.hasAccessibilityEnabled) {
                RestrictedSettingsGuideCard(
                    onOpenSettingsTarget = {
                        PermissionHelper.launchSafely(context, PermissionHelper.accessibilitySettingsIntent())
                    },
                    targetLabel = "Accessibility"
                )
            }

            if (permissions.hasDeviceAdminEnabled && !extremeActive) {
                TonalCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
                    Text("Uninstall Lock Enabled", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Extreme Mode is currently inactive. Disable Uninstall Lock in 1 tap whenever you want.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val ok = PermissionHelper.disableDeviceAdmin(context)
                            permissions = PermissionHelper.checkAll(context)
                            Toast.makeText(
                                context,
                                if (ok) "Uninstall Lock disabled" else "Open Settings to disable admin",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Disable Uninstall Lock") }
                }
            }

            TestModeSection(container = container, onOpenPermissions = onOpenPermissions)

            // AI Planner & On-Device Neural Engine Settings
            TonalCard {
                var apiKeyInput by remember { mutableStateOf("") }
                var hasStoredKey by remember { mutableStateOf(container.apiKeyVault.hasApiKey()) }
                var modelInput by remember(settings.aiGeminiModel) { mutableStateOf(settings.aiGeminiModel) }

                Text("AI Planner (Optional Gemini BYO Key)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (hasStoredKey) "Encrypted API key saved in Android Keystore." else "Using Offline Smart Mode (zero internet). Paste a free-tier Google AI Studio key anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text(if (hasStoredKey) "Replace Gemini API key" else "Gemini API key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Button(
                        onClick = {
                            container.apiKeyVault.saveApiKey(apiKeyInput)
                            hasStoredKey = container.apiKeyVault.hasApiKey()
                            apiKeyInput = ""
                            Toast.makeText(context, if (hasStoredKey) "Key encrypted & saved" else "Key cleared", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Save Key", maxLines = 1, softWrap = false) }
                    if (hasStoredKey) {
                        OutlinedButton(
                            onClick = {
                                container.apiKeyVault.clearApiKey()
                                hasStoredKey = false
                                Toast.makeText(context, "Key removed — Offline Mode", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.height(42.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("Clear", maxLines = 1, softWrap = false) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Gemini Model ID", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.focusguard.app.domain.ai.GeminiRestClient.PRESET_MODELS.forEach { preset ->
                        val active = modelInput == preset
                        androidx.compose.material3.FilterChip(
                            selected = active,
                            onClick = {
                                modelInput = preset
                                scope.launch { container.preferencesRepository.setAiGeminiModel(preset) }
                            },
                            label = {
                                Text(
                                    preset.removePrefix("gemini-"),
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = modelInput,
                    onValueChange = {
                        modelInput = it
                        scope.launch { container.preferencesRepository.setAiGeminiModel(it) }
                    },
                    label = { Text("Custom model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Share Today's Focus Context", style = MaterialTheme.typography.titleSmall)
                        Text("Off by default — opt in for tailored advice", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    com.focusguard.app.ui.components.CompactSwitch(
                        checked = settings.aiShareFocusContext,
                        onCheckedChange = { scope.launch { container.preferencesRepository.setAiShareFocusContext(it) } }
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        container.neuralEngine.resetWeights()
                        scope.launch {
                            container.preferencesRepository.setNeuralWeightsJson("")
                            container.neuralFeedbackRepository.clearAll()
                        }
                        Toast.makeText(context, "Neural weights reset", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Reset Neural Weights", maxLines = 1, softWrap = false) }
            }

            TonalCard {
                Text("About FocusGuard", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "FocusGuard v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelLarge.merge(TabularNumeralStyle),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Local-first · On-device Neural Adaptive Engine · INTERNET used strictly for user-initiated Gemini AI Planner chats · allowBackup=false · Permanent JKS signing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
