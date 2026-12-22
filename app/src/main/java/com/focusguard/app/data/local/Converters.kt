package com.focusguard.app.data.local

import androidx.room.TypeConverter
import com.focusguard.app.data.local.entity.ChecklistItem
import com.focusguard.app.data.local.entity.RoutineActionType
import com.focusguard.app.data.local.entity.TaskPriority
import com.focusguard.app.data.local.entity.TaskRecurrence
import com.focusguard.app.data.local.entity.UsageLogType
import org.json.JSONArray
import org.json.JSONObject

class Converters {

    @TypeConverter
    fun fromTaskPriority(value: TaskPriority): String = value.name

    @TypeConverter
    fun toTaskPriority(value: String): TaskPriority =
        runCatching { TaskPriority.valueOf(value) }.getOrDefault(TaskPriority.MEDIUM)

    @TypeConverter
    fun fromTaskRecurrence(value: TaskRecurrence): String = value.name

    @TypeConverter
    fun toTaskRecurrence(value: String): TaskRecurrence =
        runCatching { TaskRecurrence.valueOf(value) }.getOrDefault(TaskRecurrence.ONCE)

    @TypeConverter
    fun fromUsageLogType(value: UsageLogType): String = value.name

    @TypeConverter
    fun toUsageLogType(value: String): UsageLogType =
        runCatching { UsageLogType.valueOf(value) }.getOrDefault(UsageLogType.DISTRACTION)

    @TypeConverter
    fun fromRoutineActionType(value: RoutineActionType): String = value.name

    @TypeConverter
    fun toRoutineActionType(value: String): RoutineActionType =
        runCatching { RoutineActionType.valueOf(value) }.getOrDefault(RoutineActionType.DEEP_GUARD)

    @TypeConverter
    fun fromChecklist(items: List<ChecklistItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("text", item.text)
            obj.put("isChecked", item.isChecked)
            array.put(obj)
        }
        return array.toString()
    }

    @TypeConverter
    fun toChecklist(json: String): List<ChecklistItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        ChecklistItem(
                            id = obj.optString("id", i.toString()),
                            text = obj.optString("text", ""),
                            isChecked = obj.optBoolean("isChecked", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
