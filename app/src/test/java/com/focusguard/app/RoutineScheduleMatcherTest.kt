package com.focusguard.app

import com.focusguard.app.domain.routine.RoutineScheduleMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class RoutineScheduleMatcherTest {

    @Test
    fun sameDayWindowRespectsWeekdayMask() {
        val monToFri = 31 // bits 0..4
        assertTrue(
            RoutineScheduleMatcher.isWithinWindow(
                nowTime = LocalTime.of(8, 15),
                today = DayOfWeek.MONDAY,
                startHour = 7, startMinute = 0,
                endHour = 9, endMinute = 0,
                daysMask = monToFri
            )
        )
        assertFalse(
            RoutineScheduleMatcher.isWithinWindow(
                nowTime = LocalTime.of(8, 15),
                today = DayOfWeek.SUNDAY,
                startHour = 7, startMinute = 0,
                endHour = 9, endMinute = 0,
                daysMask = monToFri
            )
        )
        assertEquals("Weekdays", RoutineScheduleMatcher.formatDaysSummary(monToFri))
    }

    @Test
    fun overnightWindowSpansMidnightProperly() {
        val daily = 127
        assertTrue(
            RoutineScheduleMatcher.isWithinWindow(
                nowTime = LocalTime.of(23, 15),
                today = DayOfWeek.TUESDAY,
                startHour = 22, startMinute = 30,
                endHour = 6, endMinute = 30,
                daysMask = daily
            )
        )
        assertTrue(
            RoutineScheduleMatcher.isWithinWindow(
                nowTime = LocalTime.of(5, 45),
                today = DayOfWeek.WEDNESDAY,
                startHour = 22, startMinute = 30,
                endHour = 6, endMinute = 30,
                daysMask = daily
            )
        )
        assertFalse(
            RoutineScheduleMatcher.isWithinWindow(
                nowTime = LocalTime.of(12, 0),
                today = DayOfWeek.WEDNESDAY,
                startHour = 22, startMinute = 30,
                endHour = 6, endMinute = 30,
                daysMask = daily
            )
        )
        assertEquals("Daily", RoutineScheduleMatcher.formatDaysSummary(daily))
    }
}
