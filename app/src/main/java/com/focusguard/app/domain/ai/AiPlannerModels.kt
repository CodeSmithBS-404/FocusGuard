package com.focusguard.app.domain.ai

import androidx.annotation.Keep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Keep
enum class AiActionType(val label: String, val destinationTab: String) {
    NOTE("NOTE", "notes"),
    GOAL("GOAL", "study"),
    HABIT("HABIT", "study"),
    TASK("TASK", "study");

    companion object {
        fun fromRaw(raw: String): AiActionType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: TASK
    }
}

@Keep
data class AiTransferAction(
    val type: AiActionType,
    val title: String,
    val content: String = "",
    val checklistOrMilestones: List<String> = emptyList(),
    val tagOrSubject: String = "Study",
    val twoMinStarter: String = "",
    val cue: String = "",
    val timeOfDay: String = "Morning",
    val targetDays: Int = 14,
    val priority: String = "MEDIUM",
    val estimatedPomodoros: Int = 1,
    val pinToPopup: Boolean = false
)

@Keep
data class AiPlannerResponse(
    val replyText: String,
    val actions: List<AiTransferAction>,
    val sourceLabel: String
)

object AiActionParser {

    fun actionsToJson(actions: List<AiTransferAction>): String {
        val arr = JSONArray()
        actions.forEach { a ->
            val obj = JSONObject()
            obj.put("type", a.type.name)
            obj.put("title", a.title)
            obj.put("content", a.content)
            obj.put("items", JSONArray(a.checklistOrMilestones))
            obj.put("tag", a.tagOrSubject)
            obj.put("twoMinStarter", a.twoMinStarter)
            obj.put("cue", a.cue)
            obj.put("timeOfDay", a.timeOfDay)
            obj.put("targetDays", a.targetDays)
            obj.put("priority", a.priority)
            obj.put("estimatedPomodoros", a.estimatedPomodoros)
            obj.put("pinToPopup", a.pinToPopup)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun parseActionsFromJsonArray(raw: String): List<AiTransferAction> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw.trim())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val type = AiActionType.fromRaw(o.optString("type", "TASK"))
                    val title = o.optString("title").trim()
                    if (title.isBlank()) continue
                    val itemsArr = o.optJSONArray("items")
                        ?: o.optJSONArray("checklistItems")
                        ?: o.optJSONArray("milestones")
                    val items = mutableListOf<String>()
                    if (itemsArr != null) {
                        for (j in 0 until itemsArr.length()) {
                            itemsArr.optString(j).trim().takeIf { it.isNotEmpty() }?.let(items::add)
                        }
                    }
                    add(
                        AiTransferAction(
                            type = type,
                            title = title,
                            content = o.optString("content", o.optString("description", "")).trim(),
                            checklistOrMilestones = items,
                            tagOrSubject = o.optString("tag", o.optString("subject", "Study")).trim().ifBlank { "Study" },
                            twoMinStarter = o.optString("twoMinStarter", "").trim(),
                            cue = o.optString("cue", "").trim(),
                            timeOfDay = o.optString("timeOfDay", "Morning").trim().ifBlank { "Morning" },
                            targetDays = o.optInt("targetDays", 14).coerceIn(1, 365),
                            priority = o.optString("priority", "MEDIUM").trim().uppercase(),
                            estimatedPomodoros = o.optInt("estimatedPomodoros", 1).coerceIn(1, 12),
                            pinToPopup = o.optBoolean("pinToPopup", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Splits a Gemini reply into clean prose + parsed typed Transfer Actions extracted from
     * a fenced ```json ... ``` block (or top-level JSON object with "actions").
     */
    fun extractReplyAndActions(rawModelOutput: String): Pair<String, List<AiTransferAction>> {
        val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        val match = fenceRegex.find(rawModelOutput)
        if (match != null) {
            val jsonCandidate = match.groupValues[1].trim()
            val cleanText = rawModelOutput.removeRange(match.range).trim()
            val actions = parseJsonEnvelope(jsonCandidate)
            if (actions.isNotEmpty()) {
                return cleanText.ifBlank { "Here's your ready-to-transfer plan:" } to actions
            }
        }
        val trimmed = rawModelOutput.trim()
        if (trimmed.startsWith("[")) {
            val actions = parseActionsFromJsonArray(trimmed)
            if (actions.isNotEmpty()) return "Ready to transfer:" to actions
        } else if (trimmed.startsWith("{")) {
            val actions = parseJsonEnvelope(trimmed)
            if (actions.isNotEmpty()) return "Ready to transfer:" to actions
        }
        return trimmed to emptyList()
    }

    private fun parseJsonEnvelope(jsonText: String): List<AiTransferAction> = runCatching {
        if (jsonText.startsWith("[")) {
            parseActionsFromJsonArray(jsonText)
        } else {
            val obj = JSONObject(jsonText)
            val arr = obj.optJSONArray("actions") ?: JSONArray()
            parseActionsFromJsonArray(arr.toString())
        }
    }.getOrDefault(emptyList())
}

/**
 * Built-In Offline Smart Planner (Default / Zero Internet Required).
 * Recognizes natural planning prompts and outputs typed 1-tap Transfer Cards immediately.
 */
object OfflineSmartPlanner {

    fun plan(userPrompt: String): AiPlannerResponse {
        val lower = userPrompt.trim().lowercase()
        val actions = mutableListOf<AiTransferAction>()

        val reply = when {
            lower.contains("scroll") || lower.contains("doomscroll") || lower.contains("late-night") || lower.contains("sleep") -> {
                actions.add(
                    AiTransferAction(
                        type = AiActionType.HABIT,
                        title = "Phone-Free Wind-Down",
                        twoMinStarter = "Put phone on desk charger 1 hour before bed",
                        cue = "After brushing teeth",
                        timeOfDay = "Evening"
                    )
                )
                actions.add(
                    AiTransferAction(
                        type = AiActionType.NOTE,
                        title = "Night Reset Anchor",
                        content = "When late-night scrolling hits: take 3 slow breaths, drink water, and read 2 pages instead.",
                        checklistOrMilestones = listOf("Enable Bedtime Wind-Down", "Charge phone out of reach", "Plug in 2-min starter"),
                        tagOrSubject = "Health",
                        pinToPopup = true
                    )
                )
                actions.add(
                    AiTransferAction(
                        type = AiActionType.TASK,
                        title = "Set Bedtime Guard & Charge Station",
                        tagOrSubject = "Routine",
                        priority = "HIGH",
                        estimatedPomodoros = 1
                    )
                )
                "Here is a calm anti-doomscroll reset you can transfer straight into Habits, Notes (pinned to pop-ups), and Tasks:"
            }

            lower.contains("habit") || lower.contains("morning") || lower.contains("wake") -> {
                val cleaned = userPrompt.replace(Regex("(?i)(build|create|make|start)\\s+(a\\s+)?habit\\s+(to|for)?"), "").trim()
                    .ifBlank { "Morning Focus Launch" }
                val niceTitle = cleaned.replaceFirstChar { it.uppercase() }.take(40)
                actions.add(
                    AiTransferAction(
                        type = AiActionType.HABIT,
                        title = niceTitle,
                        twoMinStarter = "Spend just 2 focused minutes starting: $niceTitle",
                        cue = "After waking up and drinking water",
                        timeOfDay = if (lower.contains("night") || lower.contains("evening")) "Evening" else "Morning"
                    )
                )
                actions.add(
                    AiTransferAction(
                        type = AiActionType.GOAL,
                        title = "14-Day $niceTitle Streak",
                        content = "Build consistency with the 2-minute rule before scaling up.",
                        checklistOrMilestones = listOf("Hit 3-day starter streak", "Hit 7-day full habit week", "Reach 14 days consistent"),
                        targetDays = 14
                    )
                )
                "Built a 2-minute starter habit + 14-day consistency goal ready to transfer:"
            }

            lower.contains("note") || lower.contains("dijkstra") || lower.contains("summary") || lower.contains("formula") -> {
                val topic = userPrompt.replace(Regex("(?i)(save|create|turn|write|make)\\s+(my\\s+|a\\s+)?(topic\\s+into\\s+|study\\s+)?note(s)?\\s*(on|about|for)?"), "").trim()
                    .ifBlank { "Study Notes" }
                    .replaceFirstChar { it.uppercase() }
                val body = if (lower.contains("dijkstra")) {
                    "Shortest path for non-negative edge weights using a min-priority queue.\nTime: O((V + E) log V) · Space: O(V)."
                } else {
                    "Key concepts & active recall checklist for $topic. Pin this note so FocusGuard surfaces it during scroll breaks."
                }
                val checklist = if (lower.contains("dijkstra")) {
                    listOf("Init dist[src]=0, others=∞", "Pop min-dist vertex from heap", "Relax outgoing edges", "Skip stale heap entries")
                } else {
                    listOf("Write 3 core definitions", "Solve 2 practice questions", "Summarize from memory")
                }
                actions.add(
                    AiTransferAction(
                        type = AiActionType.NOTE,
                        title = topic.take(44),
                        content = body,
                        checklistOrMilestones = checklist,
                        tagOrSubject = "Study",
                        pinToPopup = true
                    )
                )
                "Created an editable study note with an active-recall checklist. Tap Transfer or Save & Pin:"
            }

            lower.contains("goal") || lower.contains("course") || lower.contains("month") -> {
                val title = userPrompt.replace(Regex("(?i)(set|create|make)\\s+(a\\s+)?goal\\s*(to|for)?"), "").trim()
                    .ifBlank { "Complete Study Goal" }
                    .replaceFirstChar { it.uppercase() }
                    .take(48)
                actions.add(
                    AiTransferAction(
                        type = AiActionType.GOAL,
                        title = title,
                        content = "Structured milestone plan generated offline.",
                        checklistOrMilestones = listOf(
                            "Scope syllabus & gather core notes",
                            "Finish first 50% with daily Pomodoro blocks",
                            "Complete practice set & review weak spots",
                            "Final revision & self-test"
                        ),
                        targetDays = 30
                    )
                )
                actions.add(
                    AiTransferAction(
                        type = AiActionType.HABIT,
                        title = "Daily Progress Block",
                        twoMinStarter = "Open course material & review yesterday's summary for 2m",
                        cue = "After lunch",
                        timeOfDay = "Study/Work"
                    )
                )
                "Here's your structured goal with 4 measurable milestones + a daily supporting habit:"
            }

            else -> {
                val subject = userPrompt.replace(Regex("(?i)(plan|create|make)\\s+(my|a)?\\s*(\\d+-day)?\\s*(study|exam|week)?\\s*(plan|for|about)?"), "").trim()
                    .ifBlank { "Core Subject" }
                    .replaceFirstChar { it.uppercase() }
                    .take(36)
                actions.add(
                    AiTransferAction(
                        type = AiActionType.GOAL,
                        title = "Master $subject (7-Day Sprint)",
                        content = "Balanced weekly sprint with active recall & low doomscroll friction.",
                        checklistOrMilestones = listOf(
                            "Days 1–2: Core concepts & outline notes",
                            "Days 3–4: Practice problems & weak topics",
                            "Days 5–6: Timed mock test & flashcards",
                            "Day 7: Light recall review & rest"
                        ),
                        targetDays = 7
                    )
                )
                actions.add(
                    AiTransferAction(
                        type = AiActionType.TASK,
                        title = "$subject: Active Recall Session",
                        tagOrSubject = subject,
                        priority = "HIGH",
                        estimatedPomodoros = 2
                    )
                )
                actions.add(
                    AiTransferAction(
                        type = AiActionType.HABIT,
                        title = "Start With 1 Focus Block",
                        twoMinStarter = "Open $subject notes & start 25/5 Pomodoro",
                        cue = "After sitting at desk",
                        timeOfDay = "Study/Work"
                    )
                )
                actions.add(
                    AiTransferAction(
                        type = AiActionType.NOTE,
                        title = "$subject Key Takeaways",
                        content = "Pin your hardest formula or concept here so FocusGuard reminds you whenever you pause scrolling.",
                        checklistOrMilestones = listOf("Top 3 formulas", "Common mistakes to avoid"),
                        tagOrSubject = subject,
                        pinToPopup = true
                    )
                )
                "I built a complete offline 7-day plan for **$subject** across Goal, Task, Habit, and Note. Tap any card or **Transfer All**:"
            }
        }

        return AiPlannerResponse(
            replyText = reply,
            actions = actions,
            sourceLabel = "Offline Smart"
        )
    }
}

/**
 * Lightweight Gemini REST client using standard HttpURLConnection (zero heavy SDK bloat).
 * Strictly user-initiated only; API key is passed via X-goog-api-key header (never in URL).
 */
object GeminiRestClient {

    const val DEFAULT_MODEL = "gemini-3.8-flash"
    val PRESET_MODELS = listOf("gemini-3.8-flash", "gemini-4-hydrogen", "gemini-3.5-flash-lite")

    private const val SYSTEM_PROMPT = """
You are Focus AI Planner inside FocusGuard (an offline-first study & screen-health app).
Give a short, encouraging reply (2-4 lines max), then include a fenced ```json block with an object:
{"actions":[...]} where each item has:
- type: "NOTE" | "GOAL" | "HABIT" | "TASK"
- title: concise title
- content: body/description
- items: array of short checklist/milestone strings
- tag: subject or category
- twoMinStarter: required for HABIT (<2 min tiny start)
- cue: for HABIT (e.g., "After breakfast")
- timeOfDay: "Morning" | "Study/Work" | "Evening" | "Anytime"
- targetDays: integer for GOAL
- priority: "HIGH" | "MEDIUM" | "LOW" for TASK
- estimatedPomodoros: integer 1..6 for TASK
- pinToPopup: boolean (true for key focus note)
Keep outputs concise and directly actionable.
"""

    suspend fun sendChat(
        apiKey: String,
        model: String,
        userPrompt: String,
        optionalContext: String? = null
    ): Result<AiPlannerResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val safeModel = model.trim().ifBlank { DEFAULT_MODEL }
            val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
            val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 25_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("X-goog-api-key", apiKey.trim())
            }

            try {
                val promptWithContext = if (!optionalContext.isNullOrBlank()) {
                    "Today's Focus Context (user opted in): $optionalContext\n\nUser request: $userPrompt"
                } else {
                    userPrompt
                }
                val payload = JSONObject().apply {
                    put(
                        "system_instruction",
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT)))
                    )
                    put(
                        "contents",
                        JSONArray().put(
                            JSONObject()
                                .put("role", "user")
                                .put("parts", JSONArray().put(JSONObject().put("text", promptWithContext)))
                        )
                    )
                }

                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }

                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val rawBody = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }

                if (code !in 200..299) {
                    error("Gemini HTTP $code — check API key or model ($safeModel).")
                }

                val root = JSONObject(rawBody)
                val candidates = root.optJSONArray("candidates")
                val text = candidates
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    .orEmpty()
                    .ifBlank { "No response received." }

                val (reply, actions) = AiActionParser.extractReplyAndActions(text)
                AiPlannerResponse(
                    replyText = reply,
                    actions = actions,
                    sourceLabel = "Gemini · $safeModel"
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    fun targetDateFromDays(days: Int): String =
        LocalDate.now().plusDays(days.coerceIn(1, 365).toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
}
