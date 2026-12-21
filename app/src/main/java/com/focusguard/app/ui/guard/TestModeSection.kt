package com.focusguard.app.ui.guard

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.data.local.entity.UsageLogEntity
import com.focusguard.app.data.local.entity.UsageLogType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun TestModeSection(
    container: AppContainer,
    onOpenPermissions: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun requireOverlayOrHint(): Boolean {
        return if (!PermissionHelper.hasOverlayPermission(context)) {
            Toast.makeText(
                context,
                "Grant 'Display Over Other Apps' first to preview overlays.",
                Toast.LENGTH_LONG
            ).show()
            onOpenPermissions()
            false
        } else {
            true
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Debug & Test Mode",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
            Text(
                text = "Preview overlays, ear-safety warnings, and the Audio Kill Switch instantly.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = {
                    if (!requireOverlayOrHint()) return@Button
                    scope.launch {
                        val nextTask = container.studyTaskRepository.getNextUpcomingTask()
                        val pinnedNote = container.studyNoteRepository.getPinnedFocusNote()
                        container.overlayManager.showMindfulIntervention(
                            appName = "Instagram",
                            elapsedMinutes = 15,
                            reasonLabel = "Simulated 15 min continuous scroll",
                            nextTaskTitle = nextTask?.title ?: "Review key lecture notes",
                            pinnedNoteTitle = pinnedNote?.title ?: "Today's Study Focus",
                            pinnedNoteBody = pinnedNote?.content ?: "Pin any study note to display it here.",
                            allowSnooze = true,
                            onSnooze = {
                                Toast.makeText(context, "Snoozed for 5 mins (test)", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Simulate 15 mins on Instagram")
            }

            OutlinedButton(
                onClick = {
                    NotificationHelper.showEarHealthNotification(
                        context,
                        "Ear Rest Break (Simulated)",
                        "60 minutes continuous listening detected. Take a 10-minute quiet break (WHO 60/60 rule)."
                    )
                    if (PermissionHelper.hasOverlayPermission(context)) {
                        container.overlayManager.showEarSafetyOverlay(
                            title = "60-Min Headphone Overuse",
                            message = "Doctor-recommended WHO 60/60 rule: give your ears a 10-minute quiet rest.",
                            isDanger = false,
                            showBluetoothDisconnect = true
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Simulate Headphone 60-Min Overuse Alert")
            }

            OutlinedButton(
                onClick = {
                    NotificationHelper.showEarHealthNotification(
                        context,
                        "High Volume Hearing Risk (Simulated)",
                        "Listening above 80% risks hearing fatigue. Lower volume below 60%."
                    )
                    if (PermissionHelper.hasOverlayPermission(context)) {
                        container.overlayManager.showEarSafetyOverlay(
                            title = "High Volume > 80% Warning",
                            message = "Listening at 88% (Danger Zone). Step down to ≤60% to protect your hearing.",
                            isDanger = true,
                            showBluetoothDisconnect = true
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Simulate High Volume >80% Warning")
            }

            OutlinedButton(
                onClick = {
                    container.headphoneMonitor.activateAudioKillSwitch(durationMillis = 10_000L)
                    Toast.makeText(
                        context,
                        "Extreme Audio Kill Switch active for 10s (media paused & volume clamped to 0, auto-restores after).",
                        Toast.LENGTH_LONG
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Test Extreme Audio Kill Switch (10-sec test)")
            }

            OutlinedButton(
                onClick = {
                    if (!requireOverlayOrHint()) return@OutlinedButton
                    container.overlayManager.showSoftNudge(appName = "Instagram", elapsedMinutes = 10)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Test 10m Soft Nudge Pill")
            }

            OutlinedButton(
                onClick = {
                    if (!requireOverlayOrHint()) return@OutlinedButton
                    scope.launch {
                        val nextTask = container.studyTaskRepository.getNextUpcomingTask()
                        container.overlayManager.showTaskDueOverlay(
                            taskTitle = nextTask?.title ?: "Finish Chapter 4 Problems",
                            subject = nextTask?.subject?.ifBlank { "Study" } ?: "Study"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Test Task Due Pop-Up")
            }

            OutlinedButton(
                onClick = {
                    if (!requireOverlayOrHint()) return@OutlinedButton
                    container.overlayManager.showStrictStudyBlock(
                        appName = "YouTube",
                        reason = "Extreme Mode zero-snooze redirect test.",
                        allowSnooze = false,
                        isExtreme = true,
                        remainingLabel = "45m remaining"
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Test Extreme Hard-Lock Shield")
            }

            OutlinedButton(
                onClick = {
                    NotificationHelper.showEyeCareNotification(context)
                    Toast.makeText(context, "20-20-20 notification sent", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Test 20-20-20 Eye Care Notification")
            }

            OutlinedButton(
                onClick = {
                    scope.launch(Dispatchers.IO) {
                        val dao = container.database.usageLogDao()
                        val fmt = DateTimeFormatter.ISO_LOCAL_DATE
                        val sampleDoom = listOf(42, 28, 55, 19, 38, 61, 24)
                        val sampleStudy = listOf(50, 75, 40, 90, 60, 45, 55)
                        (6 downTo 0).forEachIndexed { idx, daysAgo ->
                            val key = LocalDate.now().minusDays(daysAgo.toLong()).format(fmt)
                            dao.insertLog(
                                UsageLogEntity(
                                    packageName = "com.instagram.android",
                                    dateKey = key,
                                    hourOfDay = 21,
                                    durationSeconds = sampleDoom[idx] * 60L,
                                    logType = UsageLogType.DISTRACTION
                                )
                            )
                            dao.insertLog(
                                UsageLogEntity(
                                    packageName = context.packageName,
                                    dateKey = key,
                                    hourOfDay = 16,
                                    durationSeconds = sampleStudy[idx] * 60L,
                                    logType = UsageLogType.STUDY
                                )
                            )
                        }
                    }
                    Toast.makeText(context, "Sample 7-day data added — check Home!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Load Sample 7-Day Insights Data")
            }
        }
    }
}
