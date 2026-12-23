package com.focusguard.app.ui.focus

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusguard.app.data.local.entity.HabitEntity
import com.focusguard.app.data.local.entity.HabitLogEntity
import com.focusguard.app.domain.habits.HabitStrengthMath
import com.focusguard.app.ui.components.CompactSwitch
import com.focusguard.app.ui.components.SegmentedPillBar
import com.focusguard.app.ui.components.TonalCard
import com.focusguard.app.ui.theme.TabularNumeralStyle
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HabitsTabContent(
    habits: List<HabitEntity>,
    logsLast14Days: List<HabitLogEntity>,
    anchorGateEnabled: Boolean,
    onToggleAnchorGate: (Boolean) -> Unit,
    onToggleHabitLog: (habitId: Long, dateKey: String, completionType: String) -> Unit,
    onSaveHabit: (HabitEntity) -> Unit,
    onDeleteHabit: (HabitEntity) -> Unit
) {
    var showWizard by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val fmt = remember { DateTimeFormatter.ISO_LOCAL_DATE }
    val today = remember { LocalDate.now() }
    val todayKey = remember(today) { today.format(fmt) }
    val last7Days = remember(today) { (6 downTo 0).map { today.minusDays(it.toLong()).format(fmt) } }
    val logsByHabit = remember(logsLast14Days) {
        logsLast14Days.groupBy { it.habitId }.mapValues { (_, list) ->
            list.associateBy { it.dateKey }
        }
    }

    val groupOrder = listOf("Morning", "Study/Work", "Evening", "Anytime")
    val grouped = remember(habits) {
        habits.groupBy { it.timeOfDay }.toSortedMap(compareBy { groupOrder.indexOf(it).let { idx -> if (idx == -1) 99 else idx } })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "habits_header") {
            TonalCard(cornerRadius = 20.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Habit-to-Unlock (Anchor Gate)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Lock distraction apps until daily Anchor Habit is checked off",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                    CompactSwitch(checked = anchorGateEnabled, onCheckedChange = onToggleAnchorGate)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { showWizard = true },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Build New Habit (4-Step Wizard)", maxLines = 1, softWrap = false)
                }
            }
        }

        if (habits.isEmpty()) {
            item(key = "habits_empty") {
                TonalCard {
                    Text("Start with one tiny 2-minute habit", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Habits appear inside over-app interventions so you replace scrolling with action.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            grouped.forEach { (slot, list) ->
                item(key = "slot_$slot") {
                    Text(
                        text = slot,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }
                items(list, key = { it.id }) { habit ->
                    val dayMap = logsByHabit[habit.id].orEmpty()
                    val todayLog = dayMap[todayKey]
                    val strength = HabitStrengthMath.computeFormationStrengthPercent(habit.formationWeightedCount)
                    TonalCard(cornerRadius = 20.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleHabitLog(habit.id, todayKey, "FULL")
                                }
                            ) {
                                Icon(
                                    imageVector = if (todayLog != null) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Complete habit",
                                    tint = if (todayLog != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        habit.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (habit.isAnchorGate) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            Icons.Rounded.Lock,
                                            contentDescription = "Anchor Gate",
                                            tint = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    "2-min starter: ${habit.twoMinStarter}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteHabit(habit) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                            }
                        }

                        // 66-day strength bar + streak
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "66-Day Strength: $strength%",
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    "${habit.currentStreak}d",
                                    style = MaterialTheme.typography.labelSmall.merge(TabularNumeralStyle),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { strength / 100f },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            drawStopIndicator = {}
                        )

                        Spacer(Modifier.height(10.dp))
                        // 7-day interactive dot strip + 2-Min Starter quick toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                last7Days.forEach { dKey ->
                                    val entry = dayMap[dKey]
                                    val bg = when (entry?.completionType) {
                                        "FULL" -> MaterialTheme.colorScheme.primary
                                        "STARTER_2MIN" -> MaterialTheme.colorScheme.tertiary
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(bg)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onToggleHabitLog(habit.id, dKey, "FULL")
                                            }
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleHabitLog(habit.id, todayKey, "STARTER_2MIN")
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(
                                    if (todayLog?.completionType == "STARTER_2MIN") "2m Done ✓" else "Done 2-Min",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWizard) {
        HabitWizardDialog(
            onDismiss = { showWizard = false },
            onSave = { habit ->
                onSaveHabit(habit)
                showWizard = false
            }
        )
    }
}

@Composable
private fun HabitWizardDialog(
    onDismiss: () -> Unit,
    onSave: (HabitEntity) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var identity by remember { mutableStateOf("") }
    var twoMin by remember { mutableStateOf("") }
    var cue by remember { mutableStateOf("") }
    var timeOfDayIdx by remember { mutableIntStateOf(0) }
    var anchorGate by remember { mutableStateOf(false) }
    val slots = listOf("Morning", "Study/Work", "Evening", "Anytime")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                when (step) {
                    0 -> "Step 1/4 · Identity & Habit"
                    1 -> "Step 2/4 · 2-Min Starter"
                    2 -> "Step 3/4 · Cue & Stack"
                    else -> "Step 4/4 · Guard Link"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (step) {
                    0 -> {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text("Habit name") },
                            placeholder = { Text("e.g., Solve 1 DSA problem") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = identity,
                            onValueChange = { identity = it },
                            label = { Text("Identity statement (optional)") },
                            placeholder = { Text("e.g., Consistent programmer") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    1 -> {
                        Text(
                            "Shrink it to under 2 minutes so you never skip on tired days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = twoMin,
                            onValueChange = { twoMin = it },
                            label = { Text("Mandatory 2-Minute Starter") },
                            placeholder = { Text("e.g., Open IDE & read 1 problem") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    2 -> {
                        OutlinedTextField(
                            value = cue,
                            onValueChange = { cue = it },
                            label = { Text("After I...") },
                            placeholder = { Text("e.g., finish breakfast") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        SegmentedPillBar(
                            labels = listOf("AM", "Study", "PM", "Any"),
                            selectedIndex = timeOfDayIdx,
                            onSelect = { timeOfDayIdx = it }
                        )
                    }
                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Morning Anchor Gate", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Require before unlocking social apps each morning",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            CompactSwitch(checked = anchorGate, onCheckedChange = { anchorGate = it })
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (step > 0) step-- else onDismiss() }) {
                Text(if (step > 0) "Back" else "Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (step < 3) {
                        step++
                    } else {
                        val safeTitle = title.trim().ifBlank { "Daily Focus Habit" }
                        onSave(
                            HabitEntity(
                                title = safeTitle,
                                identityStatement = identity.trim(),
                                twoMinStarter = twoMin.trim().ifBlank { "Start for 2 minutes: $safeTitle" },
                                cueStatement = cue.trim(),
                                timeOfDay = slots[timeOfDayIdx],
                                isAnchorGate = anchorGate
                            )
                        )
                    }
                }
            ) {
                Text(if (step < 3) "Next" else "Create", maxLines = 1, softWrap = false)
            }
        }
    )
}
