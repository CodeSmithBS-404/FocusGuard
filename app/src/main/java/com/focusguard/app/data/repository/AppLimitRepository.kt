package com.focusguard.app.data.repository

import com.focusguard.app.data.local.dao.AppLimitDao
import com.focusguard.app.data.local.entity.AppLimitEntity
import kotlinx.coroutines.flow.Flow

class AppLimitRepository(private val dao: AppLimitDao) {
    fun observeAllAppLimits(): Flow<List<AppLimitEntity>> = dao.observeAllAppLimits()
    fun observeDistractionApps(): Flow<List<AppLimitEntity>> = dao.observeDistractionApps()
    suspend fun getDistractionApps(): List<AppLimitEntity> = dao.getDistractionApps()
    suspend fun getAppLimit(packageName: String): AppLimitEntity? = dao.getAppLimit(packageName)
    suspend fun upsertAppLimit(appLimit: AppLimitEntity) = dao.upsertAppLimit(appLimit)
    suspend fun insertMissingApps(apps: List<AppLimitEntity>) = dao.insertAllIgnore(apps)
    suspend fun setDistractionEnabled(packageName: String, enabled: Boolean) =
        dao.setDistractionEnabled(packageName, enabled)
}
