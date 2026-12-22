package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.DailyStudySeconds
import com.focusguard.app.data.local.dao.FocusSessionDao
import com.focusguard.app.data.local.entity.FocusSessionEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class FocusSessionRepository(private val dao: FocusSessionDao) {

    fun observeTotalUrgesDefeated(): Flow<Int> = dao.observeTotalUrgesDefeated()

    fun observeTodayUrgesDefeated(): Flow<Int> =
        dao.observeTodayUrgesDefeated(LocalDate.now().format(DATE_FORMATTER))

    fun observeLast30DaysStudy(): Flow<List<DailyStudySeconds>> {
        val start = LocalDate.now().minusDays(29).format(DATE_FORMATTER)
        return dao.observeDailyStudySince(start)
    }

    fun observeRecentSessions(): Flow<List<FocusSessionEntity>> = dao.observeRecentSessions()

    suspend fun recordCompletedSession(
        durationSeconds: Long,
        urgesDefeated: Int,
        linkedTaskId: Long?
    ): Long {
        val today = LocalDate.now().format(DATE_FORMATTER)
        return dao.insertSession(
            FocusSessionEntity(
                dateKey = today,
                durationSeconds = durationSeconds.coerceAtLeast(0L),
                qualityRating = "",
                urgesDefeated = urgesDefeated.coerceAtLeast(0),
                linkedTaskId = linkedTaskId
            )
        )
    }

    suspend fun setSessionQuality(sessionId: Long, rating: String) {
        if (sessionId > 0L) {
            dao.updateQualityRating(sessionId, rating)
        }
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    }
}
