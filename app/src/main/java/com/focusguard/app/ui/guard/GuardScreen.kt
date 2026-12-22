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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.data.local.entity.AppLimitEntity
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun GuardScreen(
    container: AppContainer,
    onOpenPermissions: () -> Unit,
    extraBottomContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: GuardViewModel = viewModel(factory = GuardViewModel.factory(container))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings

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

    var editingApp by remember { mutableStateOf<AppLimitEntity?>(null) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm a") }
    val bedtime = LocalTime.of(settings.bedtimeHour, settings.bedtimeMinute)
    val windDownStart = bedtime.minusMinutes(60)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Guard & Health",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Live diagnostics, ear safety, Extreme Mode & app limits.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // System Health & Live Monitor Diagnostics Card
        item {
            SystemDiagnosticsCard(
                container = container,
                permissions = permissions,
                isServiceRunning = uiState.isServiceRunning,
                liveMonitor = uiState.liveMonitor,
                audioSnapshot = uiState.audioSnapshot,
                syncedEventCount = uiState.syncedEventCount,
                extremeModeActive = settings.extremeModeActive && System.currentTimeMillis() < settings.extremeModeEndsAtMillis,
                normalAutoForceExit = settings.normalModeAutoForceExit,
                onRestartService = { viewModel.restartMonitorService(context) },
                onOpenPermissions = onOpenPermissions,
                onPermissionsChanged = { permissions = PermissionHelper.checkAll(context) }
            )
        }

        // Normal Mode Force-Exit Behavior
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Normal Mode Force-Exit",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    HealthToggleRow(
                        icon = Icons.Rounded.TouchApp,
                        title = "Auto Force-Exit (Strict Normal)",
                        subtitle = if (settings.normalModeAutoForceExit) {
                            "5s countdown over Instagram, then auto-exits to FocusGuard."
                        } else {
                            "Off (Default): Pop-up with manual 'Force Exit & Study' + 10s snooze wait."
                        },
                        checked = settings.normalModeAutoForceExit,
                        onCheckedChange = viewModel::setNormalModeAutoForceExit
                    )
                }
            }
        }

        // Headphone & Ear Health Guard (WHO 60/60 Rule)
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Headphone & Ear Health (WHO 60/60)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    val earMin = (uiState.earToday.totalListeningSeconds / 60L).toInt()
                    val dangerMin = (uiState.earToday.dangerSeconds / 60L).toInt()
                    Text(
                        text = "Today: ${earMin}m listening · ${dangerMin}m high-vol (≥80%) · ${uiState.audioSnapshot.continuousListeningMinutes}m continuous",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (dangerMin > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HealthToggleRow(Icons.Rounded.Headphones, "60/60 Ear Rule Guard", "Alert after 60m continuous or 3m at ≥80%", settings.earGuardEnabled, viewModel::setEarGuardEnabled)
                    HealthToggleRow(Icons.Rounded.Headphones, "Auto-Safe Volume Limiter", "Auto-cap headphones at ${settings.safeVolumeCapPercent}%", settings.autoSafeVolumeEnabled, viewModel::setAutoSafeVolumeEnabled)

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Safe Volume Cap", style = MaterialTheme.typography.labelLarge)
                            Text("${settings.safeVolumeCapPercent}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        }
                        Slider(
                            value = settings.safeVolumeCapPercent.toFloat(),
                            onValueChange = { viewModel.setSafeVolumeCapPercent((it / 5).toInt() * 5) },
                            valueRange = 45f..75f
                        )
                    }

                    HealthToggleRow(Icons.Rounded.Headphones, "Extreme Ear Guard", "Warn instantly when volume hits ≥80%", settings.extremeEarGuardEnabled, viewModel::setExtremeEarGuardEnabled)
                    HealthToggleRow(Icons.Rounded.Headphones, "Force 10-Min Ear Rest Cutoff", "Use Audio Kill Switch on overuse", settings.forceEarRestCooldownEnabled, viewModel::setForceEarRestCooldownEnabled)

                    OutlinedButton(
                        onClick = { PermissionHelper.launchSafely(context, PermissionHelper.bluetoothSettingsIntent()) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Bluetooth Settings to Disconnect")
                    }
                }
            }
        }

        // Extreme Measures Mode
        item {
            ExtremeModeSection(
                settings = settings,
                notes = uiState.allNotes,
                onActivate = { mins, method, audioKill ->
                    viewModel.activateExtremeMode(context, mins, method, audioKill)
                },
                onUnlockConfirmed = viewModel::deactivateExtremeMode
            )
        }

        // Screen Health & Study-to-Unlock Rules
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Screen Health & Dopamine Swap", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Daily Recreational Budget", style = MaterialTheme.typography.titleSmall)
                            Text("${settings.dailyRecreationalBudgetMinutes} min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = settings.dailyRecreationalBudgetMinutes.toFloat(),
                            onValueChange = { viewModel.setDailyBudget((it / 5).toInt() * 5) },
                            valueRange = 30f..180f
                        )
                    }

                    HealthToggleRow(
                        icon = Icons.Rounded.TouchApp,
                        title = "Study-to-Unlock Mode",
                        subtitle = "Earn ${settings.studyEarnBreakMinutes}m social per ${settings.studyEarnFocusMinutes}m study",
                        checked = settings.studyToUnlockEnabled,
                        onCheckedChange = viewModel::setStudyToUnlockEnabled
                    )
                    HealthToggleRow(Icons.Rounded.RemoveRedEye, "20-20-20 Eye Rule", "Remind every 20m of active screen time", settings.eyeCareEnabled) {
                        viewModel.setEyeCareEnabled(context, it)
                    }
                    HealthToggleRow(Icons.Rounded.TouchApp, "Intentional Launch Prompt", "Ask 5m / 10m / 15m on distraction open", settings.intentionalLaunchEnabled, viewModel::setIntentionalLaunchEnabled)

                    Column {
                        HealthToggleRow(
                            icon = Icons.Rounded.Bedtime,
                            title = "Bedtime Wind-Down Guard",
                            subtitle = "Strict block starts ${windDownStart.format(timeFormatter)}",
                            checked = settings.bedtimeGuardEnabled,
                            onCheckedChange = { viewModel.setBedtimeGuard(context, it, settings.bedtimeHour, settings.bedtimeMinute) }
                        )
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
                        ) {
                            Text("Target Bedtime: ${bedtime.format(timeFormatter)} — Change")
                        }
                    }
                }
            }
        }

        // Distraction Apps header + Scan + Search
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Distraction Apps", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(
                        onClick = { viewModel.scanInstalledApps(context) },
                        enabled = !uiState.isScanningApps,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (uiState.isScanningApps) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Apps")
                    }
                }

                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::onSearchChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Filter apps...") },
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

        items(uiState.apps, key = { it.packageName }) { app ->
            AppLimitCard(
                app = app,
                isWhitelisted = app.packageName in settings.whitelistedStudyApps,
                onToggle = { enabled -> viewModel.toggleDistractionApp(app, enabled) },
                onClick = { editingApp = app }
            )
        }

        if (extraBottomContent != null) {
            item { extraBottomContent() }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }

    editingApp?.let { target ->
        AppLimitEditorDialog(
            app = target,
            isWhitelisted = target.packageName in settings.whitelistedStudyApps,
            onToggleWhitelist = { viewModel.toggleWhitelistedStudyApp(target.packageName) },
            onDismiss = { editingApp = null },
            onSave = { soft, hard, daily, cooldown ->
                viewModel.updateAppLimits(target, soft, hard, daily, cooldown)
                editingApp = null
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
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AppLimitCard(
    app: AppLimitEntity,
    isWhitelisted: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val borderMod = if (app.isDistractionApp) {
        Modifier.border(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
    } else Modifier
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(borderMod)
            .clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(app.appName, style = MaterialTheme.typography.titleMedium)
                    if (isWhitelisted) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("Study Safe", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    } else if (app.isPreHighlighted) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.tertiaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("Social", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                }
                Text(
                    "Soft ${app.softLimitMinutes}m · Hard ${app.hardLimitMinutes}m · Cap ${app.dailyCapMinutes}m · Cooldown ${app.cooldownMinutes}m",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = app.isDistractionApp, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun AppLimitEditorDialog(
    app: AppLimitEntity,
    isWhitelisted: Boolean,
    onToggleWhitelist: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int, Int) -> Unit
) {
    var soft by remember(app) { mutableIntStateOf(app.softLimitMinutes) }
    var hard by remember(app) { mutableIntStateOf(app.hardLimitMinutes) }
    var daily by remember(app) { mutableIntStateOf(app.dailyCapMinutes) }
    var cooldown by remember(app) { mutableIntStateOf(app.cooldownMinutes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("${app.appName} Limits") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Soft nudge: ${soft}m", style = MaterialTheme.typography.titleSmall)
                Slider(value = soft.toFloat(), onValueChange = { soft = it.toInt() }, valueRange = 1f..45f)
                Text("Hard intervention: ${hard.coerceAtLeast(soft)}m", style = MaterialTheme.typography.titleSmall)
                Slider(value = hard.toFloat(), onValueChange = { hard = it.toInt() }, valueRange = 5f..60f)
                Text("Daily cap: ${daily.coerceAtLeast(hard)}m", style = MaterialTheme.typography.titleSmall)
                Slider(value = daily.toFloat(), onValueChange = { daily = (it / 5).toInt() * 5 }, valueRange = 10f..180f)
                Text("Cooldown reset: ${cooldown}m off-app", style = MaterialTheme.typography.titleSmall)
                Slider(value = cooldown.toFloat(), onValueChange = { cooldown = it.toInt() }, valueRange = 1f..15f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Whitelist as Study App", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isWhitelisted, onCheckedChange = { onToggleWhitelist() })
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = { onSave(soft, hard.coerceAtLeast(soft), daily.coerceAtLeast(hard), cooldown) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Save")
            }
        }
    )
}
