package com.focusguard.app.core.backup

import com.focusguard.app.data.local.entity.ChecklistItem
import com.focusguard.app.data.local.entity.PomodoroPresetEntity
import com.focusguard.app.data.local.entity.RoutineActionType
import com.focusguard.app.data.local.entity.ScheduledRoutineEntity
import com.focusguard.app.data.local.entity.StudyNoteEntity
import com.focusguard.app.data.local.entity.StudyTaskEntity
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.data.local.entity.TaskRecurrence

data class FocusGuardBackup(
    val version: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val dailyRecreationalBudgetMinutes: Int = 75,
    val dailyStudyGoalMinutes: Int = 60,
    val themeAccent: String = "BOTANICAL_SAGE",
    val surfaceMode: String = "DARK",
    val overlayBackdropStyle: String = "FROSTED_PINE",
    val notes: List<StudyNoteEntity> = emptyList(),
    val tasks: List<StudyTaskEntity> = emptyList(),
    val presets: List<PomodoroPresetEntity> = emptyList(),
    val routines: List<ScheduledRoutineEntity> = emptyList()
)

/**
 * Pure-Kotlin, zero-dependency offline JSON Backup & Restore codec.
 * Works identically on Android devices and JVM unit tests (zero INTERNET, zero org.json mock issues).
 */
object BackupSerializer {

    fun encode(backup: FocusGuardBackup): String {
        val sb = StringBuilder(2048)
        sb.append("{\n")
        sb.append("  \"version\": ").append(backup.version).append(",\n")
        sb.append("  \"exportedAtMillis\": ").append(backup.exportedAtMillis).append(",\n")
        sb.append("  \"dailyRecreationalBudgetMinutes\": ").append(backup.dailyRecreationalBudgetMinutes).append(",\n")
        sb.append("  \"dailyStudyGoalMinutes\": ").append(backup.dailyStudyGoalMinutes).append(",\n")
        sb.append("  \"themeAccent\": ").append(q(backup.themeAccent)).append(",\n")
        sb.append("  \"surfaceMode\": ").append(q(backup.surfaceMode)).append(",\n")
        sb.append("  \"overlayBackdropStyle\": ").append(q(backup.overlayBackdropStyle)).append(",\n")

        sb.append("  \"notes\": [")
        backup.notes.forEachIndexed { idx, n ->
            if (idx > 0) sb.append(',')
            sb.append("{\"title\":").append(q(n.title))
                .append(",\"content\":").append(q(n.content))
                .append(",\"tag\":").append(q(n.tag))
                .append(",\"isPinnedFocus\":").append(n.isPinnedFocus)
                .append(",\"checklist\":[")
            n.checklist.forEachIndexed { ci, item ->
                if (ci > 0) sb.append(',')
                sb.append("{\"id\":").append(q(item.id))
                    .append(",\"text\":").append(q(item.text))
                    .append(",\"isChecked\":").append(item.isChecked)
                    .append('}')
            }
            sb.append("]}")
        }
        sb.append("],\n")

        sb.append("  \"tasks\": [")
        backup.tasks.forEachIndexed { idx, t ->
            if (idx > 0) sb.append(',')
            sb.append("{\"title\":").append(q(t.title))
                .append(",\"subject\":").append(q(t.subject))
                .append(",\"dueAtMillis\":").append(t.dueAtMillis)
                .append(",\"priority\":").append(q(t.priority.name))
                .append(",\"recurrence\":").append(q(t.recurrence.name))
                .append(",\"isCompleted\":").append(t.isCompleted)
                .append(",\"targetPomodoros\":").append(t.targetPomodoros)
                .append(",\"completedPomodoros\":").append(t.completedPomodoros)
                .append('}')
        }
        sb.append("],\n")

        sb.append("  \"presets\": [")
        backup.presets.filter { !it.isBuiltIn }.forEachIndexed { idx, p ->
            if (idx > 0) sb.append(',')
            sb.append("{\"name\":").append(q(p.name))
                .append(",\"focusMinutes\":").append(p.focusMinutes)
                .append(",\"shortBreakMinutes\":").append(p.shortBreakMinutes)
                .append(",\"longBreakMinutes\":").append(p.longBreakMinutes)
                .append(",\"roundsBeforeLongBreak\":").append(p.roundsBeforeLongBreak)
                .append('}')
        }
        sb.append("],\n")

        sb.append("  \"routines\": [")
        backup.routines.forEachIndexed { idx, r ->
            if (idx > 0) sb.append(',')
            sb.append("{\"name\":").append(q(r.name))
                .append(",\"startHour\":").append(r.startHour)
                .append(",\"startMinute\":").append(r.startMinute)
                .append(",\"endHour\":").append(r.endHour)
                .append(",\"endMinute\":").append(r.endMinute)
                .append(",\"daysMask\":").append(r.daysMask)
                .append(",\"actionType\":").append(q(r.actionType.name))
                .append(",\"isEnabled\":").append(r.isEnabled)
                .append('}')
        }
        sb.append("]\n")
        sb.append("}")
        return sb.toString()
    }

    @Suppress("UNCHECKED_CAST")
    fun decode(json: String): Result<FocusGuardBackup> = runCatching {
        val root = MiniJsonParser(json).parseValue() as Map<String, Any?>
        val notes = (root["notes"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            val checklist = (m["checklist"] as? List<Map<String, Any?>>).orEmpty().map { ci ->
                ChecklistItem(
                    id = ci["id"]?.toString() ?: "item",
                    text = ci["text"]?.toString() ?: "",
                    isChecked = ci["isChecked"] as? Boolean ?: false
                )
            }
            StudyNoteEntity(
                title = m["title"]?.toString() ?: "Note",
                content = m["content"]?.toString() ?: "",
                tag = m["tag"]?.toString() ?: "",
                isPinnedFocus = m["isPinnedFocus"] as? Boolean ?: false,
                checklist = checklist
            )
        }
        val tasks = (root["tasks"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            StudyTaskEntity(
                title = m["title"]?.toString() ?: "Task",
                subject = m["subject"]?.toString() ?: "",
                dueAtMillis = m["dueAtMillis"].asLong(System.currentTimeMillis()),
                priority = runCatching { TaskPriority.valueOf(m["priority"]?.toString().orEmpty()) }
                    .getOrDefault(TaskPriority.MEDIUM),
                recurrence = runCatching { TaskRecurrence.valueOf(m["recurrence"]?.toString().orEmpty()) }
                    .getOrDefault(TaskRecurrence.ONCE),
                isCompleted = m["isCompleted"] as? Boolean ?: false,
                targetPomodoros = m["targetPomodoros"].asInt(1).coerceIn(1, 20),
                completedPomodoros = m["completedPomodoros"].asInt(0).coerceAtLeast(0)
            )
        }
        val presets = (root["presets"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            PomodoroPresetEntity(
                name = m["name"]?.toString() ?: "Custom",
                focusMinutes = m["focusMinutes"].asInt(25).coerceIn(1, 180),
                shortBreakMinutes = m["shortBreakMinutes"].asInt(5).coerceIn(1, 60),
                longBreakMinutes = m["longBreakMinutes"].asInt(15).coerceIn(5, 90),
                roundsBeforeLongBreak = m["roundsBeforeLongBreak"].asInt(4).coerceIn(2, 8),
                isBuiltIn = false
            )
        }
        val routines = (root["routines"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            ScheduledRoutineEntity(
                name = m["name"]?.toString() ?: "Routine",
                startHour = m["startHour"].asInt(7).coerceIn(0, 23),
                startMinute = m["startMinute"].asInt(0).coerceIn(0, 59),
                endHour = m["endHour"].asInt(9).coerceIn(0, 23),
                endMinute = m["endMinute"].asInt(0).coerceIn(0, 59),
                daysMask = m["daysMask"].asInt(127).coerceIn(1, 127),
                actionType = runCatching { RoutineActionType.valueOf(m["actionType"]?.toString().orEmpty()) }
                    .getOrDefault(RoutineActionType.DEEP_GUARD),
                isEnabled = m["isEnabled"] as? Boolean ?: true
            )
        }

        FocusGuardBackup(
            version = root["version"].asInt(1),
            exportedAtMillis = root["exportedAtMillis"].asLong(System.currentTimeMillis()),
            dailyRecreationalBudgetMinutes = root["dailyRecreationalBudgetMinutes"].asInt(75).coerceIn(15, 240),
            dailyStudyGoalMinutes = root["dailyStudyGoalMinutes"].asInt(60).coerceIn(15, 480),
            themeAccent = root["themeAccent"]?.toString() ?: "BOTANICAL_SAGE",
            surfaceMode = root["surfaceMode"]?.toString() ?: "DARK",
            overlayBackdropStyle = root["overlayBackdropStyle"]?.toString() ?: "FROSTED_PINE",
            notes = notes,
            tasks = tasks,
            presets = presets,
            routines = routines
        )
    }

    private fun q(raw: String): String = buildString(raw.length + 2) {
        append('"')
        for (c in raw) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
        append('"')
    }

    private fun Any?.asInt(default: Int): Int = when (this) {
        is Number -> toInt()
        is String -> toIntOrNull() ?: default
        else -> default
    }

    private fun Any?.asLong(default: Long): Long = when (this) {
        is Number -> toLong()
        is String -> toLongOrNull() ?: default
        else -> default
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) error("Unexpected EOF")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { pos += 4; true }
                'f' -> { pos += 5; false }
                'n' -> { pos += 4; null }
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            val map = linkedMapOf<String, Any?>()
            pos++ // '{'
            skipWs()
            if (peek() == '}') { pos++; return map }
            while (pos < src.length) {
                skipWs()
                val key = parseString()
                skipWs()
                require(peek() == ':') { "Expected ':' at $pos" }
                pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
            error("Unterminated object")
        }

        private fun parseArray(): List<Any?> {
            val list = mutableListOf<Any?>()
            pos++ // '['
            skipWs()
            if (peek() == ']') { pos++; return list }
            while (pos < src.length) {
                list.add(parseValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
            error("Unterminated array")
        }

        private fun parseString(): String {
            require(peek() == '"') { "Expected '\"' at $pos" }
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\' && pos < src.length) {
                    val esc = src[pos++]
                    when (esc) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = src.substring(pos, (pos + 4).coerceAtMost(src.length))
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            val token = src.substring(start, pos)
            return if ('.' in token) token.toDouble() else token.toLong()
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun peek(): Char = if (pos < src.length) src[pos] else '\u0000'
    }
}
