package com.focusguard.app.domain.routine

import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Pure-Kotlin Scheduled Focus Routine time-window matcher.
 * Supports same-day (e.g. 07:00-09:00) AND overnight (e.g. 22:30-06:30) windows
 * with a Monday-first weekday bitmask (Mon=1, Tue=2, Wed=4, Thu=8, Fri=16, Sat=32, Sun=64).
 */
object RoutineScheduleMatcher {

    fun bitForDay(dayOfWeek: DayOfWeek): Int = 1 shl (dayOfWeek.value - 1)

    fun isDayActive(daysMask: Int, dayOfWeek: DayOfWeek): Boolean =
        (daysMask and bitForDay(dayOfWeek)) != 0

    fun isWithinWindow(
        nowTime: LocalTime,
        today: DayOfWeek,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysMask: Int
    ): Boolean {
        val nowMin = nowTime.hour * 60 + nowTime.minute
        val startMin = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val endMin = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)

        if (startMin == endMin) return false

        return if (startMin < endMin) {
            isDayActive(daysMask, today) && nowMin in startMin until endMin
        } else {
            // Overnight window: either tonight after startMin (today active) OR this morning before endMin (yesterday active)
            val afterStartTonight = isDayActive(daysMask, today) && nowMin >= startMin
            val beforeEndMorning = isDayActive(daysMask, today.minus(1)) && nowMin < endMin
            afterStartTonight || beforeEndMorning
        }
    }

    fun formatDaysSummary(daysMask: Int): String {
        if (daysMask == 127) return "Daily"
        if (daysMask == 31) return "Weekdays"
        if (daysMask == 63) return "Mon–Sat"
        if (daysMask == 96) return "Weekends"
        val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val picked = labels.filterIndexed { idx, _ -> (daysMask and (1 shl idx)) != 0 }
        return if (picked.isEmpty()) "Never" else picked.joinToString(", ")
    }

    fun formatTimeRange(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): String {
        fun fmt(h: Int, m: Int): String {
            val h24 = h.coerceIn(0, 23)
            val suffix = if (h24 < 12) "AM" else "PM"
            val h12 = when {
                h24 == 0 -> 12
                h24 > 12 -> h24 - 12
                else -> h24
            }
            return "%d:%02d %s".format(h12, m.coerceIn(0, 59), suffix)
        }
        return "${fmt(startHour, startMinute)} – ${fmt(endHour, endMinute)}"
    }
}
