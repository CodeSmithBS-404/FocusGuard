package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.EarHealthDao
import com.focusguard.app.data.local.entity.EarHealthSummaryEntity
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class EarHealthRepository(private val dao: EarHealthDao) {

    fun todayKey(): String = LocalDate.now().format(DATE_FORMATTER)

    fun observeToday(): Flow<EarHealthSummaryEntity?> = dao.observeForDate(todayKey())

    fun observeLast7Days(): Flow<List<EarHealthSummaryEntity>> {
        val start = LocalDate.now().minusDays(6).format(DATE_FORMATTER)
        return dao.observeSince(start)
    }

    suspend fun getToday(): EarHealthSummaryEntity =
        dao.getForDate(todayKey()) ?: EarHealthSummaryEntity(dateKey = todayKey())

    suspend fun addListeningDelta(
        safeDeltaSec: Long,
        cautionDeltaSec: Long,
        dangerDeltaSec: Long,
        continuousSessionSec: Long,
        highVolumeAlertTriggered: Boolean = false
    ) {
        if (safeDeltaSec <= 0L && cautionDeltaSec <= 0L && dangerDeltaSec <= 0L && !highVolumeAlertTriggered) {
            return
        }
        val key = todayKey()
        val current = dao.getForDate(key) ?: EarHealthSummaryEntity(dateKey = key)
        val updated = current.copy(
            safeSeconds = current.safeSeconds + safeDeltaSec.coerceAtLeast(0L),
            cautionSeconds = current.cautionSeconds + cautionDeltaSec.coerceAtLeast(0L),
            dangerSeconds = current.dangerSeconds + dangerDeltaSec.coerceAtLeast(0L),
            highVolumeAlertCount = current.highVolumeAlertCount + if (highVolumeAlertTriggered) 1 else 0,
            longestContinuousSeconds = maxOf(current.longestContinuousSeconds, continuousSessionSec),
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsert(updated)
    }

    suspend fun pruneOld(retainDays: Long = 30) {
        dao.pruneOlderThan(LocalDate.now().minusDays(retainDays).format(DATE_FORMATTER))
    }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    }
}
