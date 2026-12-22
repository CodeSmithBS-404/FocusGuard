package com.focusguard.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusguard.app.BuildConfig
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.prefs.GuardSettings
import com.focusguard.app.domain.monitor.LiveMonitorBridge
import com.focusguard.app.service.UsageMonitorService
import com.focusguard.app.ui.components.RestrictedSettingsGuideCard
import com.focusguard.app.ui.components.TonalCard
import com.focusguard.app.ui.guard.SystemDiagnosticsCard
import com.focusguard.app.ui.guard.TestModeSection
import kotlinx.coroutines.launch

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

    val extremeActive = settings.extremeModeActive && System.currentTimeMillis() < settings.extremeModeEndsAtMillis

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(4.dp))
            Column {
                Text("Settings & Diagnostics", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "FocusGuard v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Appearance (Crimson Dark-First + Optional Accent & Light Mode)
        TonalCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (settings.darkThemeEnabled) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Dark Mode (${settings.themeAccent.label})", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (settings.darkThemeEnabled) "Main app UI · Pop-ups stay calming Green" else "Clean daylight light theme",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = settings.darkThemeEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { container.preferencesRepository.setDarkThemeEnabled(enabled) }
                    }
                )
            }
            if (settings.darkThemeEnabled) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.focusguard.app.core.prefs.ThemeAccent.entries.forEach { accent ->
                        androidx.compose.material3.FilterChip(
                            selected = settings.themeAccent == accent,
                            onClick = { scope.launch { container.preferencesRepository.setThemeAccent(accent) } },
                            label = {
                                Text(
                                    text = accent.label.substringBefore(' '),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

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
                scope.launch { container.usageHistoryRepository.syncFromSystem() }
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

        // 1-tap Disable Uninstall Lock shortcut when Extreme Mode is inactive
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
                ) {
                    Text("Disable Uninstall Lock")
                }
            }
        }

        // Additional Test Bench (Ear Health, Audio Kill, Sample Data)
        TestModeSection(container = container, onOpenPermissions = onOpenPermissions)

        // About Card
        TonalCard {
            Text("About FocusGuard", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "FocusGuard v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "100% local-first · Zero INTERNET permission · allowBackup=false · Consistent JKS signing for seamless in-place updates.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}
