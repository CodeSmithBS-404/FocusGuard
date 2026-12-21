package com.focusguard.app.core.di

import android.content.Context
import com.focusguard.app.core.prefs.UserPreferencesRepository
import com.focusguard.app.data.local.FocusGuardDatabase
import com.focusguard.app.data.repository.AppLimitRepository
import com.focusguard.app.data.repository.StudyNoteRepository
import com.focusguard.app.data.repository.StudyTaskRepository
import com.focusguard.app.data.repository.UsageLogRepository

class AppContainer(context: Context) {
    val database: FocusGuardDatabase by lazy { FocusGuardDatabase.getInstance(context) }
    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(context.applicationContext)
    }
    val studyTaskRepository: StudyTaskRepository by lazy {
        StudyTaskRepository(database.studyTaskDao())
    }
    val studyNoteRepository: StudyNoteRepository by lazy {
        StudyNoteRepository(database.studyNoteDao())
    }
    val appLimitRepository: AppLimitRepository by lazy {
        AppLimitRepository(database.appLimitDao())
    }
    val usageLogRepository: UsageLogRepository by lazy {
        UsageLogRepository(database.usageLogDao())
    }
}
