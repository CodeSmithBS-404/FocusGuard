package com.focusguard.app.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.data.local.entity.AiChatMessageEntity
import com.focusguard.app.data.local.entity.ChecklistItem
import com.focusguard.app.data.local.entity.HabitEntity
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.domain.ai.AiActionParser
import com.focusguard.app.domain.ai.AiActionType
import com.focusguard.app.domain.ai.AiTransferAction
import com.focusguard.app.domain.ai.GeminiRestClient
import com.focusguard.app.domain.ai.OfflineSmartPlanner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiPlannerSheet(
    container: AppContainer,
    onDismiss: () -> Unit,
    onNavigateToDestination: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val messages by container.aiChatRepository.observeMessages().collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by container.preferencesRepository.settings.collectAsStateWithLifecycle(
        initialValue = com.focusguard.app.core.prefs.GuardSettings()
    )
    val hasGeminiKey = remember { container.apiKeyVault.hasApiKey() }

    var input by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    fun sendPrompt(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || isSending) return
        input = ""
        isSending = true
        scope.launch {
            try {
                container.aiChatRepository.addMessage(role = "user", text = clean)
                val key = container.apiKeyVault.getApiKey()
                val response = if (!key.isNullOrBlank()) {
                    val ctx = if (settings.aiShareFocusContext) {
                        val studyMin = (container.usageLogRepository.getTodayStudySeconds() / 60L).toInt()
                        val risk = container.neuralEngine.getTrainingSamples()
                        "Study today: ${studyMin}m; neural samples: $risk"
                    } else null
                    GeminiRestClient.sendChat(key, settings.aiGeminiModel, clean, ctx)
                        .getOrElse { err ->
                            val fallback = OfflineSmartPlanner.plan(clean)
                            fallback.copy(replyText = "Gemini unavailable (${err.message}). Switched to Offline Smart:\n\n${fallback.replyText}")
                        }
                } else {
                    OfflineSmartPlanner.plan(clean)
                }
                container.aiChatRepository.addMessage(
                    role = "assistant",
                    text = response.replyText,
                    actionsJson = AiActionParser.actionsToJson(response.actions)
                )
            } finally {
                isSending = false
            }
        }
    }

    suspend fun transferAction(msg: AiChatMessageEntity, idx: Int, action: AiTransferAction, forcePin: Boolean = false) {
        when (action.type) {
            AiActionType.NOTE -> {
                val checklist = action.checklistOrMilestones.mapIndexed { i, t ->
                    ChecklistItem(id = "${System.currentTimeMillis()}_$i", text = t, isChecked = false)
                }
                val noteEntity = StudyNoteEntity(
                    title = action.title,
                    content = action.content,
                    checklist = checklist,
                    tag = action.tagOrSubject,
                    isPinnedFocus = forcePin || action.pinToPopup
                )
                container.studyNoteRepository.saveNote(noteEntity)
            }

            AiActionType.GOAL -> {
                container.goalRepository.createGoalWithMilestones(
                    title = action.title,
                    description = action.content,
                    targetDateKey = GeminiRestClient.targetDateFromDays(action.targetDays),
                    category = action.tagOrSubject,
                    milestones = action.checklistOrMilestones
                )
            }

            AiActionType.HABIT -> {
                container.habitRepository.saveHabit(
                    HabitEntity(
                        title = action.title,
                        category = action.tagOrSubject,
                        twoMinStarter = action.twoMinStarter.ifBlank { "Start 2 mins: ${action.title}" },
                        cueStatement = action.cue,
                        timeOfDay = action.timeOfDay.ifBlank { "Morning" }
                    )
                )
            }

            AiActionType.TASK -> {
                val prio = runCatching { TaskPriority.valueOf(action.priority) }.getOrDefault(TaskPriority.MEDIUM)
                container.studyTaskRepository.addTask(
                    StudyTaskEntity(
                        title = action.title,
                        subject = action.tagOrSubject,
                        dueAtMillis = System.currentTimeMillis() + 3_600_000L,
                        priority = prio,
                        targetPomodoros = action.estimatedPomodoros.coerceIn(1, 12)
                    )
                )
            }
        }
        container.aiChatRepository.markActionTransferred(msg.id, msg.transferredIdsCsv, idx)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Focus AI Planner", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (hasGeminiKey) "Gemini · ${settings.aiGeminiModel}" else "Offline Smart Mode · Zero Internet",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Row {
                    if (messages.isNotEmpty()) {
                        IconButton(onClick = { scope.launch { container.aiChatRepository.clearAll() } }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear chat", modifier = Modifier.size(19.dp))
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                if (messages.isEmpty()) {
                    item(key = "starters") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Ask for a study plan, note, habit, or goal — every card transfers directly into FocusGuard in 1 tap.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val starters = listOf(
                                "Plan my study week",
                                "Build a morning habit",
                                "Turn my topic into study notes",
                                "Fix my late-night scrolling"
                            )
                            starters.forEach { prompt ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                        .clickable { sendPrompt(prompt) }
                                        .padding(horizontal = 14.dp, vertical = 11.dp)
                                ) {
                                    Text(prompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                } else {
                    items(messages, key = { it.id }) { msg ->
                        val isUser = msg.role == "user"
                        val actions = remember(msg.actionsJson) { AiActionParser.parseActionsFromJsonArray(msg.actionsJson) }
                        val transferredSet = remember(msg.transferredIdsCsv) {
                            msg.transferredIdsCsv.split(",").filter { it.isNotBlank() }.toSet()
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (isUser) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (!isUser && actions.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    actions.forEachIndexed { idx, action ->
                                        val isDone = idx.toString() in transferredSet
                                        AiTransferActionCard(
                                            action = action,
                                            isTransferred = isDone,
                                            onTransfer = { pin ->
                                                scope.launch { transferAction(msg, idx, action, pin) }
                                            },
                                            onView = {
                                                onDismiss()
                                                onNavigateToDestination(action.type.destinationTab)
                                            }
                                        )
                                    }
                                    val remainingCount = actions.indices.count { it.toString() !in transferredSet }
                                    if (actions.size > 1 && remainingCount > 1) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    var csv = msg.transferredIdsCsv
                                                    actions.forEachIndexed { idx, a ->
                                                        if (idx.toString() !in csv.split(",")) {
                                                            transferAction(msg.copy(transferredIdsCsv = csv), idx, a, false)
                                                            val s = csv.split(",").filter { it.isNotBlank() }.toMutableSet()
                                                            s.add(idx.toString())
                                                            csv = s.sorted().joinToString(",")
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().height(42.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Transfer All ($remainingCount)", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask for a plan, note, habit...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(enabled = !isSending && input.isNotBlank()) { sendPrompt(input) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiTransferActionCard(
    action: AiTransferAction,
    isTransferred: Boolean,
    onTransfer: (Boolean) -> Unit,
    onView: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    action.type.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                action.tagOrSubject,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(action.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val preview = when {
            action.type == AiActionType.HABIT && action.twoMinStarter.isNotBlank() -> "2m: ${action.twoMinStarter}"
            action.content.isNotBlank() -> action.content
            action.checklistOrMilestones.isNotEmpty() -> action.checklistOrMilestones.joinToString(" · ")
            else -> ""
        }
        if (preview.isNotBlank()) {
            Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        if (isTransferred) {
            OutlinedButton(
                onClick = onView,
                modifier = Modifier.fillMaxWidth().height(38.dp),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Transferred ✓ · View", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onTransfer(false) },
                    modifier = Modifier.weight(1f).height(38.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        "Transfer to ${action.type.label.lowercase().replaceFirstChar { it.uppercase() }}s",
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (action.type == AiActionType.NOTE) {
                    OutlinedButton(
                        onClick = { onTransfer(true) },
                        modifier = Modifier.height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pin", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
