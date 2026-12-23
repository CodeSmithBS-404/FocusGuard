package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.DailyTypeTotal
import com.focusguard.app.data.local.dao.HourlyTotal
import com.focusguard.app.data.local.dao.UsageLogDao
import com.focusguard.app.data.local.entity.UsageLogEntity
import com.focusguard.app.data.local.entity.UsageLogType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class UsageLogRepository(private val dao: UsageLogDao) {

    fun todayKey(): String = LocalDate.now().format(DATE_FORMATTER)

    fun dateKeyDaysAgo(daysAgo: Long): String =
        LocalDate.now().minusDays(daysAgo).format(DATE_FORMATTER)

    fun observeTotalSecondsToday(type: UsageLogType): Flow<Long> =
        dao.observeTotalSecondsForDate(todayKey(), type)

    fun observeWeeklyTotals(): Flow<List<DailyTypeTotal>> =
        dao.observeDailyTotalsSince(dateKeyDaysAgo(6))

    fun observeLast30DaysTotals(): Flow<List<DailyTypeTotal>> =
        dao.observeDailyTotalsSince(dateKeyDaysAgo(29))

    fun observePeakDistractionHour(): Flow<HourlyTotal?> =
        dao.observePeakDistractionHourSince(dateKeyDaysAgo(6))

    suspend fun getTodayAppDistractionSeconds(packageName: String): Long =
        dao.getTodayAppDistractionSeconds(todayKey(), packageName)

    suspend fun getTodayStudySeconds(): Long =
        dao.observeTotalSecondsForDate(todayKey(), UsageLogType.STUDY).first()

    suspend fun recordUsage(
        packageName: String,
        durationSeconds: Long,
        logType: UsageLogType,
        hourOfDay: Int = LocalTime.now().hour
    ) {
        if (durationSeconds <= 0L) return
        dao.insertLog(
            UsageLogEntity(
                packageName = packageName,
                dateKey = todayKey(),
                hourOfDay = hourOfDay,
                durationSeconds = durationSeconds,
                logType = logType
            )
        )
    }

    suspend fun pruneOldLogs(retainDays: Long = 30) {
        dao.pruneOlderThan(dateKeyDaysAgo(retainDays))
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    }
}
