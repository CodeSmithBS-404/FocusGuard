package com.focusguard.app.ui.guard

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusguard.app.core.permissions.PermissionHelper
import com.focusguard.app.core.permissions.PermissionStatus
import com.focusguard.app.core.prefs.ExtremeUnlockMethod
import com.focusguard.app.core.prefs.GuardSettings
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.domain.extreme.ExtremeSafetyPolicy
import com.focusguard.app.ui.components.ExtremeShieldIllustration
import com.focusguard.app.ui.components.RestrictedSettingsGuideCard
import com.focusguard.app.ui.components.TonalCard
import kotlinx.coroutines.delay

@Composable
fun ExtremeModeSection(
    settings: GuardSettings,
    permissions: PermissionStatus,
    notes: List<StudyNoteEntity>,
    onActivate: (durationMinutes: Int, method: ExtremeUnlockMethod, antiBypass: Boolean, audioKill: Boolean) -> Unit,
    onUnlockConfirmed: () -> Unit,
    onPermissionsChanged: () -> Unit
) {
    val context = LocalContext.current
    var showSetupDialog by remember { mutableStateOf(false) }
    var showUnlockDialog by remember { mutableStateOf(false) }
    var showRestrictedGuide by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val isActive = settings.extremeModeActive && now < settings.extremeModeEndsAtMillis
    val minsRemaining = if (isActive) {
        ((settings.extremeModeEndsAtMillis - now) / 60_000L).coerceAtLeast(1L)
    } else 0L

    TonalCard(
        cornerRadius = 26.dp,
        containerColor = if (isActive) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        borderColor = if (isActive) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExtremeShieldIllustration(active = isActive)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isActive) "EXTREME LOCK (${minsRemaining}m left)" else "Extreme Mode Control Deck",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = if (isActive) {
                        "Zero snooze + Instant Home Exit + Audio Kill Switch active."
                    } else {
                        "Opt-in Hard Lock, Audio Cutoff, Instant Guard & Uninstall Lock."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // Opt-in Power-User Toolkit buttons
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (!permissions.hasAccessibilityEnabled) {
                        showRestrictedGuide = true
                    }
                    PermissionHelper.launchSafely(context, PermissionHelper.accessibilitySettingsIntent())
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text(
                    if (permissions.hasAccessibilityEnabled) "Instant Guard ON" else "Instant Guard",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false
                )
            }

            OutlinedButton(
                onClick = {
                    if (permissions.hasDeviceAdminEnabled && !isActive) {
                        val disabled = PermissionHelper.disableDeviceAdmin(context)
                        onPermissionsChanged()
                        Toast.makeText(
                            context,
                            if (disabled) "Uninstall Lock disabled" else "Disable in Device Admin settings",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else if (!permissions.hasDeviceAdminEnabled) {
                        showRestrictedGuide = true
                        PermissionHelper.launchSafely(context, PermissionHelper.deviceAdminIntent(context))
                    } else {
                        Toast.makeText(context, "Uninstall Lock stays active until Extreme Mode ends.", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text(
                    when {
                        permissions.hasDeviceAdminEnabled && !isActive -> "Disable Lock"
                        permissions.hasDeviceAdminEnabled -> "Uninstall Lock ON"
                        else -> "Uninstall Lock"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (showRestrictedGuide && (!permissions.hasAccessibilityEnabled || !permissions.hasDeviceAdminEnabled)) {
            Spacer(Modifier.height(10.dp))
            RestrictedSettingsGuideCard(
                onOpenSettingsTarget = {
                    PermissionHelper.launchSafely(context, PermissionHelper.accessibilitySettingsIntent())
                },
                targetLabel = "Accessibility"
            )
        }

        Spacer(Modifier.height(12.dp))

        if (isActive) {
            Button(
                onClick = { showUnlockDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text("Unlock Challenge (${settings.extremeUnlockMethod.name.replace('_', ' ')})")
            }
        } else {
            Button(
                onClick = { showSetupDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Activate Extreme Mode")
            }
        }
    }

    if (showSetupDialog) {
        ExtremeActivateDialog(
            defaultMethod = settings.extremeUnlockMethod,
            onDismiss = { showSetupDialog = false },
            onConfirm = { mins, method, antiBypass, audioKill ->
                onActivate(mins, method, antiBypass, audioKill)
                showSetupDialog = false
            }
        )
    }

    if (showUnlockDialog) {
        ExtremeUnlockChallengeDialog(
            method = settings.extremeUnlockMethod,
            endsAtMillis = settings.extremeModeEndsAtMillis,
            notes = notes,
            onDismiss = { showUnlockDialog = false },
            onUnlocked = {
                onUnlockConfirmed()
                showUnlockDialog = false
            }
        )
    }
}

@Composable
private fun ExtremeActivateDialog(
    defaultMethod: ExtremeUnlockMethod,
    onDismiss: () -> Unit,
    onConfirm: (Int, ExtremeUnlockMethod, Boolean, Boolean) -> Unit
) {
    var durationMinutes by remember { mutableIntStateOf(60) }
    var method by remember { mutableStateOf(defaultMethod) }
    var antiBypass by remember { mutableStateOf(true) }
    var audioKill by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Activate Extreme Mode?") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Duration", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30 to "30m", 60 to "1h", 120 to "2h", 180 to "3h").forEach { (mins, label) ->
                        FilterChip(
                            selected = durationMinutes == mins,
                            onClick = { durationMinutes = mins },
                            label = { Text(label) }
                        )
                    }
                }
                Text("Unlock Friction", style = MaterialTheme.typography.titleSmall)
                ExtremeUnlockMethod.entries.forEach { m ->
                    val label = when (m) {
                        ExtremeUnlockMethod.PURE_TIMER -> "Pure Timer Lock"
                        ExtremeUnlockMethod.PLEDGE_CHALLENGE -> "Pledge Challenge (120 chars + 30s)"
                        ExtremeUnlockMethod.STUDY_QUIZ -> "Study Quiz (3 note questions)"
                    }
                    FilterChip(selected = method == m, onClick = { method = m }, label = { Text(label) })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Audio Kill Switch on block", style = MaterialTheme.typography.bodyMedium)
                    com.focusguard.app.ui.components.FocusSwitch(checked = audioKill, onCheckedChange = { audioKill = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Anti-Bypass Settings Shield", style = MaterialTheme.typography.bodyMedium)
                    com.focusguard.app.ui.components.FocusSwitch(checked = antiBypass, onCheckedChange = { antiBypass = it })
                }
                Text(
                    "Phone dialer, Contacts, SMS, Clock, and whitelisted Study Apps are NEVER blocked.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = { onConfirm(durationMinutes, method, antiBypass, audioKill) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text("Lock In") }
        }
    )
}

@Composable
private fun ExtremeUnlockChallengeDialog(
    method: ExtremeUnlockMethod,
    endsAtMillis: Long,
    notes: List<StudyNoteEntity>,
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    var pledgeInput by remember { mutableStateOf("") }
    var cooldownLeft by remember { mutableIntStateOf(30) }
    var showEmergency by remember { mutableStateOf(false) }
    var isHoldingEmergency by remember { mutableStateOf(false) }
    var emergencyHoldSec by remember { mutableIntStateOf(0) }
    var emergencyWaitLeft by remember { mutableIntStateOf(0) }

    val quizQuestions = remember(notes) { ExtremeSafetyPolicy.buildQuizFromNotes(notes) }
    var a0 by remember { mutableStateOf("") }
    var a1 by remember { mutableStateOf("") }
    var a2 by remember { mutableStateOf("") }

    LaunchedEffect(method) {
        if (method == ExtremeUnlockMethod.PLEDGE_CHALLENGE) {
            while (cooldownLeft > 0) {
                delay(1_000L)
                cooldownLeft -= 1
            }
        }
    }
    LaunchedEffect(isHoldingEmergency) {
        while (isHoldingEmergency && emergencyHoldSec < 60) {
            delay(1_000L)
            emergencyHoldSec += 1
        }
        if (emergencyHoldSec >= 60 && emergencyWaitLeft == 0) emergencyWaitLeft = 120
    }
    LaunchedEffect(emergencyWaitLeft) {
        if (emergencyWaitLeft > 0) {
            delay(1_000L)
            emergencyWaitLeft -= 1
        }
    }

    val targetPledge = ExtremeSafetyPolicy.PLEDGE_SENTENCE
    val pledgeMatches = pledgeInput.trim() == targetPledge && cooldownLeft == 0
    val quizPassed = listOf(a0, a1, a2).zip(quizQuestions).all { (ans, q) ->
        val norm = ans.trim().lowercase()
        q.expectedKeywords.any { kw -> norm.contains(kw) }
    }
    val timerExpired = System.currentTimeMillis() >= endsAtMillis
    val emergencyReady = emergencyHoldSec >= 60 && emergencyWaitLeft == 0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text("Extreme Mode Unlock") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (method) {
                    ExtremeUnlockMethod.PURE_TIMER -> {
                        val mins = ((endsAtMillis - System.currentTimeMillis()).coerceAtLeast(0L) / 60_000L)
                        Text("Pure Timer Lock active — ${mins}m remaining.")
                    }
                    ExtremeUnlockMethod.PLEDGE_CHALLENGE -> {
                        Text("Type this reflection (paste disabled):", style = MaterialTheme.typography.bodyMedium)
                        Text(targetPledge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        OutlinedTextField(
                            value = pledgeInput,
                            onValueChange = { if (it.length <= pledgeInput.length + 2) pledgeInput = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("${pledgeInput.length}/${targetPledge.length}") },
                            minLines = 3
                        )
                        if (cooldownLeft > 0) Text("Cooldown: ${cooldownLeft}s left", color = MaterialTheme.colorScheme.tertiary)
                    }
                    ExtremeUnlockMethod.STUDY_QUIZ -> {
                        val answers = listOf(a0, a1, a2)
                        val setters = listOf({ v: String -> a0 = v }, { v: String -> a1 = v }, { v: String -> a2 = v })
                        quizQuestions.forEachIndexed { i, q ->
                            Text("${i + 1}. ${q.prompt}", style = MaterialTheme.typography.bodyMedium)
                            Text(q.hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            OutlinedTextField(value = answers[i], onValueChange = setters[i], singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { showEmergency = !showEmergency }) {
                    Text("Emergency Escape Valve", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (showEmergency) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Hold continuously for 60s, then wait 2 minutes.", style = MaterialTheme.typography.labelSmall)
                        if (emergencyHoldSec < 60) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .pointerInput(Unit) {
                                        detectTapGestures(onPress = {
                                            isHoldingEmergency = true
                                            tryAwaitRelease()
                                            isHoldingEmergency = false
                                            if (emergencyHoldSec < 60) emergencyHoldSec = 0
                                        })
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) { Text("Hold Here (${emergencyHoldSec}/60s)") }
                        } else if (emergencyWaitLeft > 0) {
                            Text("Safety timer: ${emergencyWaitLeft}s left", color = MaterialTheme.colorScheme.tertiary)
                        } else {
                            Text("Emergency exit unlocked.", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Stay Locked") } },
        confirmButton = {
            val ok = timerExpired || emergencyReady ||
                (method == ExtremeUnlockMethod.PLEDGE_CHALLENGE && pledgeMatches) ||
                (method == ExtremeUnlockMethod.STUDY_QUIZ && quizPassed)
            Button(onClick = onUnlocked, enabled = ok) { Text("Unlock") }
        }
    )
}
