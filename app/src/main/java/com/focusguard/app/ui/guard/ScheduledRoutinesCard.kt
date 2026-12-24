package com.focusguard.app.ui.guard

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.focusguard.app.data.local.entity.RoutineActionType
import com.focusguard.app.data.local.entity.ScheduledRoutineEntity
import com.focusguard.app.domain.routine.RoutineScheduleMatcher
import com.focusguard.app.ui.components.TonalCard

@Composable
fun ScheduledRoutinesCard(
    routines: List<ScheduledRoutineEntity>,
    onAddRoutine: (ScheduledRoutineEntity) -> Unit,
    onToggleRoutine: (Long, Boolean) -> Unit,
    onDeleteRoutine: (ScheduledRoutineEntity) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    TonalCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Scheduled Focus Routines",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add", maxLines = 1, softWrap = false)
            }
        }
        Spacer(Modifier.height(6.dp))
        if (routines.isEmpty()) {
            Text(
                "Auto-Pilot schedules like Morning Study (7–9 AM) or Night Shield (10:30 PM–6:30 AM) automatically guard distraction apps.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                routines.forEach { routine ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(routine.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${RoutineScheduleMatcher.formatTimeRange(routine.startHour, routine.startMinute, routine.endHour, routine.endMinute)} · ${RoutineScheduleMatcher.formatDaysSummary(routine.daysMask)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        com.focusguard.app.ui.components.FocusSwitch(
                            checked = routine.isEnabled,
                            onCheckedChange = { onToggleRoutine(routine.id, it) }
                        )
                        IconButton(onClick = { onDeleteRoutine(routine) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete routine", modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val context = LocalContext.current
        var name by remember { mutableStateOf("Morning Study") }
        var startH by remember { mutableIntStateOf(7) }
        var startM by remember { mutableIntStateOf(0) }
        var endH by remember { mutableIntStateOf(9) }
        var endM by remember { mutableIntStateOf(0) }
        var daysMask by remember { mutableIntStateOf(63) } // Mon-Sat
        var actionType by remember { mutableStateOf(RoutineActionType.DEEP_GUARD) }
        val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("New Focus Routine") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Routine name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                TimePickerDialog(context, { _, h, m -> startH = h; startM = m }, startH, startM, false).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Start %02d:%02d".format(startH, startM)) }
                        OutlinedButton(
                            onClick = {
                                TimePickerDialog(context, { _, h, m -> endH = h; endM = m }, endH, endM, false).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("End %02d:%02d".format(endH, endM)) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        dayLabels.forEachIndexed { idx, label ->
                            val bit = 1 shl idx
                            val selected = (daysMask and bit) != 0
                            FilterChip(
                                selected = selected,
                                onClick = { daysMask = daysMask xor bit },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = actionType == RoutineActionType.DEEP_GUARD,
                            onClick = { actionType = RoutineActionType.DEEP_GUARD },
                            label = { Text("Deep Guard") }
                        )
                        FilterChip(
                            selected = actionType == RoutineActionType.BEDTIME_SHIELD,
                            onClick = { actionType = RoutineActionType.BEDTIME_SHIELD },
                            label = { Text("Night Shield") }
                        )
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onAddRoutine(
                            ScheduledRoutineEntity(
                                name = name.trim().ifEmpty { "Focus Routine" },
                                startHour = startH,
                                startMinute = startM,
                                endHour = endH,
                                endMinute = endM,
                                daysMask = if (daysMask == 0) 127 else daysMask,
                                actionType = actionType,
                                isEnabled = true
                            )
                        )
                        showAddDialog = false
                    }
                ) { Text("Save") }
            }
        )
    }
}
