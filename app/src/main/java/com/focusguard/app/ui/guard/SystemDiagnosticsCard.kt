package com.focusguard.app.ui.guard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusguard.app.core.ear.AudioHealthSnapshot
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.permissions.PermissionStatus
import com.focusguard.app.domain.monitor.LiveMonitorSnapshot

@Composable
fun SystemDiagnosticsCard(
    permissions: PermissionStatus,
    isServiceRunning: Boolean,
    liveMonitor: LiveMonitorSnapshot,
    audioSnapshot: AudioHealthSnapshot,
    syncedEventCount: Int,
    extremeModeActive: Boolean,
    antiBypassEnabled: Boolean,
    onRestartService: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "System Health & Live Monitor",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            DiagRow("Monitoring Service", isServiceRunning, if (isServiceRunning) "Active (${liveMonitor.detectionSource})" else "Stopped")
            DiagRow("Usage Access Permission", permissions.hasUsageAccess, if (permissions.hasUsageAccess) "Granted" else "Missing")
            DiagRow("Overlay Permission", permissions.hasOverlayPermission, if (permissions.hasOverlayPermission) "Granted" else "Missing")
            DiagRow(
                "Notifications & Exact Alarms",
                permissions.hasNotificationPermission && permissions.hasExactAlarmPermission,
                if (permissions.hasNotificationPermission && permissions.hasExactAlarmPermission) "Ready" else "Check Settings"
            )
            DiagRow("Battery Optimization Exempt", permissions.hasBatteryExemption, if (permissions.hasBatteryExemption) "Unrestricted" else "Restricted")

            // Live Detected App + Synced History Event Count
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Live Detected App", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = liveMonitor.currentAppName ?: "Idle / Screen Off",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${liveMonitor.currentPackageName ?: "none"} · Session ${liveMonitor.activeSessionElapsedSeconds}s · $syncedEventCount synced events",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Connected Audio Device + Live Volume % + Active Listening State
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Audio & Headphone Status", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${audioSnapshot.deviceName} (${audioSnapshot.deviceTypeLabel})",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (audioSnapshot.isHeadphonesConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Volume: ${audioSnapshot.volumePercent}% (${audioSnapshot.volumeZone.label}) · ${if (audioSnapshot.isAudioPlaying) "Playing" else "Silent"} · ${if (audioSnapshot.isAudioKillSwitchActive) "MUTED LOCK" else "${audioSnapshot.continuousListeningMinutes}m continuous"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (audioSnapshot.volumePercent >= 80 || audioSnapshot.isAudioKillSwitchActive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            DiagRow(
                "Extreme Mode / Anti-Bypass",
                extremeModeActive,
                when {
                    extremeModeActive && antiBypassEnabled && permissions.hasAccessibilityEnabled -> "HARD LOCK + SHIELD ON"
                    extremeModeActive -> "HARD LOCK ACTIVE"
                    permissions.hasDeviceAdminEnabled -> "Standby (Admin Ready)"
                    else -> "Off"
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRestartService,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isServiceRunning) "Restart Guard" else "Start Guard")
                }
                OutlinedButton(
                    onClick = {
                        if (!permissions.hasBatteryExemption) {
                            PermissionHelper.launchSafely(context, PermissionHelper.batteryOptimizationIntent(context))
                        } else {
                            onOpenPermissions()
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (!permissions.hasBatteryExemption) "Fix Battery" else "Wizard")
                }
            }
        }
    }
}

@Composable
private fun DiagRow(label: String, ok: Boolean, statusText: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(
                        if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
            )
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall,
            color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}
