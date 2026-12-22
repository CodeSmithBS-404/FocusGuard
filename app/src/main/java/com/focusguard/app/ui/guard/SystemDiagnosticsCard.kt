package com.focusguard.app.ui.guard

import android.Manifest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusguard.app.BuildConfig
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.ear.AudioHealthSnapshot
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.permissions.PermissionStatus
import com.focusguard.app.domain.alarm.StudyAlarmScheduler
import com.focusguard.app.domain.monitor.LiveMonitorSnapshot
import kotlinx.coroutines.launch

@Composable
fun SystemDiagnosticsCard(
    container: AppContainer,
    permissions: PermissionStatus,
    isServiceRunning: Boolean,
    liveMonitor: LiveMonitorSnapshot,
    audioSnapshot: AudioHealthSnapshot,
    syncedEventCount: Int,
    extremeModeActive: Boolean,
    normalAutoForceExit: Boolean,
    overlayBackdropStyle: com.focusguard.app.core.prefs.OverlayBackdropStyle = com.focusguard.app.core.prefs.OverlayBackdropStyle.RED_STOP_WASH,
    onRestartService: () -> Unit,
    onOpenPermissions: () -> Unit,
    onPermissionsChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onPermissionsChanged() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "System Health & Live Monitor",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // Explicit in-app version banner
            Text(
                text = "FocusGuard v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            DiagRow("Monitoring Service", isServiceRunning, if (isServiceRunning) "Active (${liveMonitor.detectionSource})" else "Stopped")
            DiagRow("Usage Access Permission", permissions.hasUsageAccess, if (permissions.hasUsageAccess) "Granted" else "Missing")
            DiagRow("Overlay Permission", permissions.hasOverlayPermission, if (permissions.hasOverlayPermission) "Granted" else "Missing")
            DiagRow(
                "Notifications & Exact Alarms",
                permissions.hasNotificationPermission && permissions.hasExactAlarmPermission,
                when {
                    !permissions.hasNotificationPermission -> "Notifications Denied"
                    !permissions.hasExactAlarmPermission -> "Inexact Fallback"
                    else -> "Ready"
                }
            )
            DiagRow("Battery Optimization Exempt", permissions.hasBatteryExemption, if (permissions.hasBatteryExemption) "Unrestricted" else "Restricted")

            if (!permissions.hasNotificationPermission) {
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PermissionHelper.launchSafely(context, PermissionHelper.notificationSettingsIntent(context))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Allow Notifications (Required for Alerts)")
                }
            }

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
                    text = "${liveMonitor.currentPackageName ?: "none"} · Session ${liveMonitor.activeSessionElapsedSeconds}s · ${java.text.NumberFormat.getIntegerInstance().format(syncedEventCount)} synced events",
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
                Text("Audio & Call-Safe Guard", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${audioSnapshot.deviceName} (${audioSnapshot.deviceTypeLabel})",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (audioSnapshot.isHeadphonesConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Volume: ${audioSnapshot.volumePercent}% (${audioSnapshot.volumeZone.label}) · ${if (audioSnapshot.isCallActive) "CALL ACTIVE (Protected)" else if (audioSnapshot.isMediaPausedByGuard) "MEDIA PAUSED" else if (audioSnapshot.isAudioPlaying) "Playing" else "Silent"} · ${if (audioSnapshot.isAudioKillSwitchActive) "MUTED LOCK" else "${audioSnapshot.continuousListeningMinutes}m continuous"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (audioSnapshot.volumePercent >= 80 || audioSnapshot.isAudioKillSwitchActive) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            DiagRow(
                "Enforcement Mode",
                extremeModeActive || normalAutoForceExit,
                when {
                    extremeModeActive -> "EXTREME HARD LOCK"
                    normalAutoForceExit -> "Auto Force-Exit (5s)"
                    else -> "Normal (Pop-Up + Manual Exit)"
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

            // 3 Instant Verification Buttons requested for live on-device testing
            Text(
                text = "Instant Live Verification",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(top = 6.dp)
            )

            Button(
                onClick = {
                    if (!PermissionHelper.hasNotificationPermission(context)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PermissionHelper.launchSafely(context, PermissionHelper.notificationSettingsIntent(context))
                        }
                        return@Button
                    }
                    NotificationHelper.showTestNotification(
                        context = context,
                        title = "Instant Notification Passed!",
                        body = "High-priority heads-up channel works. 10s AlarmManager reminder scheduled."
                    )
                    val exact = StudyAlarmScheduler.scheduleTestReminder(context, delaySeconds = 10L)
                    Toast.makeText(
                        context,
                        if (exact) "Fired now + exact alarm in 10s!" else "Fired now + fallback alarm in ~10s (grant Exact Alarms for precision).",
                        Toast.LENGTH_LONG
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text("Test Notification (Now & in 10s)")
            }

            OutlinedButton(
                onClick = {
                    if (!PermissionHelper.hasOverlayPermission(context)) {
                        Toast.makeText(context, "Grant 'Display Over Other Apps' first.", Toast.LENGTH_LONG).show()
                        PermissionHelper.launchSafely(context, PermissionHelper.overlayPermissionIntent(context))
                        return@OutlinedButton
                    }
                    Toast.makeText(context, "Start music & open Instagram — Red Shield + Media Pause in 5s!", Toast.LENGTH_LONG).show()
                    Handler(Looper.getMainLooper()).postDelayed({
                        val paused = container.headphoneMonitor.pauseMediaSafely()
                        scope.launch {
                            val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                            container.overlayManager.showEyeRestShield(
                                appName = "Instagram",
                                pinnedNoteTitle = pinnedNote?.title ?: "Today's Study Focus",
                                backdropStyle = com.focusguard.app.core.prefs.OverlayBackdropStyle.RED_STOP_WASH,
                                countdownSeconds = 20,
                                onDismissed = { container.headphoneMonitor.releaseMediaPause() }
                            )
                            if (!paused) {
                                Toast.makeText(context, "Call active — audio untouched (Call-Safe Guard)!", Toast.LENGTH_LONG).show()
                            }
                        }
                    }, 5_000L)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Test Red Screen + Media Pause (5s delay)")
            }

            OutlinedButton(
                onClick = {
                    if (!PermissionHelper.hasOverlayPermission(context)) {
                        Toast.makeText(context, "Grant 'Display Over Other Apps' first.", Toast.LENGTH_LONG).show()
                        PermissionHelper.launchSafely(context, PermissionHelper.overlayPermissionIntent(context))
                        return@OutlinedButton
                    }
                    Toast.makeText(context, "Switch to Instagram now — overlay pops in 5s!", Toast.LENGTH_LONG).show()
                    Handler(Looper.getMainLooper()).postDelayed({
                        scope.launch {
                            val nextTask = container.studyTaskRepository.getNextUpcomingTask()
                            val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                            container.overlayManager.showMindfulIntervention(
                                appName = "Instagram",
                                elapsedMinutes = 15,
                                reasonLabel = "Live Normal Mode over-app pop-up test",
                                nextTaskTitle = nextTask?.title ?: "Review key lecture notes",
                                pinnedNoteTitle = pinnedNote?.title ?: "Today's Study Focus",
                                pinnedNoteBody = pinnedNote?.content ?: "Tap Close & Study Now to kick out of Instagram.",
                                backdropStyle = overlayBackdropStyle,
                                allowSnooze = true
                            )
                        }
                    }, 5_000L)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Test Over-App Pop-Up (5s delay)")
            }

            OutlinedButton(
                onClick = {
                    if (!PermissionHelper.hasOverlayPermission(context)) {
                        Toast.makeText(context, "Grant 'Display Over Other Apps' first.", Toast.LENGTH_LONG).show()
                        PermissionHelper.launchSafely(context, PermissionHelper.overlayPermissionIntent(context))
                        return@OutlinedButton
                    }
                    Toast.makeText(context, "Switch to Instagram now — Auto Force-Exit runs in 5s!", Toast.LENGTH_LONG).show()
                    Handler(Looper.getMainLooper()).postDelayed({
                        scope.launch {
                            val nextTask = container.studyTaskRepository.getNextUpcomingTask()
                            val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                            container.overlayManager.showAutoForceExitCountdown(
                                appName = "Instagram",
                                reasonLabel = "Live Auto Force-Exit countdown test",
                                nextTaskTitle = nextTask?.title ?: "Review key lecture notes",
                                pinnedNoteTitle = pinnedNote?.title ?: "Today's Study Focus",
                                backdropStyle = overlayBackdropStyle,
                                countdownSeconds = 5
                            )
                        }
                    }, 5_000L)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Test Auto Force-Exit (5s delay)")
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
