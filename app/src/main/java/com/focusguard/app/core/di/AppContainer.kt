package com.focusguard.app.core.di

import android.content.Context
import com.focusguard.app.core.ear.HeadphoneMonitor
import com.focusguard.app.core.prefs.UserPreferencesRepository
import com.focusguard.app.data.local.FocusGuardDatabase
import com.focusguard.app.data.repository.AppLimitRepository
import com.focusguard.app.data.repository.EarHealthRepository
import com.focusguard.app.data.repository.FocusSessionRepository
import com.focusguard.app.data.repository.PomodoroPresetRepository
import com.focusguard.app.data.repository.StudyNoteRepository
import com.focusguard.app.data.repository.StudyTaskRepository
import com.focusguard.app.data.repository.UsageHistoryRepository
import com.focusguard.app.data.repository.UsageLogRepository
import com.focusguard.app.domain.soundscape.OfflineSoundscapeEngine
import com.focusguard.app.domain.timer.PomodoroTimerManager
import com.focusguard.app.overlay.OverlayManager

class AppContainer(private val appContext: Context) {
    val applicationContext: Context get() = appContext.applicationContext
    val database: FocusGuardDatabase by lazy { FocusGuardDatabase.getInstance(appContext) }
    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext.applicationContext)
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
    val earHealthRepository: EarHealthRepository by lazy {
        EarHealthRepository(database.earHealthDao())
    }
    val pomodoroPresetRepository: PomodoroPresetRepository by lazy {
        PomodoroPresetRepository(database.pomodoroPresetDao())
    }
    val focusSessionRepository: FocusSessionRepository by lazy {
        FocusSessionRepository(database.focusSessionDao())
    }
    val scheduledRoutineRepository: com.focusguard.app.data.repository.ScheduledRoutineRepository by lazy {
        com.focusguard.app.data.repository.ScheduledRoutineRepository(database.scheduledRoutineDao())
    }
    val recoveryRepository: com.focusguard.app.data.repository.RecoveryRepository by lazy {
        com.focusguard.app.data.repository.RecoveryRepository(
            planDao = database.appRecoveryPlanDao(),
            triggerDao = database.cravingTriggerDao()
        )
    }
    val habitRepository: com.focusguard.app.data.repository.HabitRepository by lazy {
        com.focusguard.app.data.repository.HabitRepository(database.habitDao())
    }
    val goalRepository: com.focusguard.app.data.repository.GoalRepository by lazy {
        com.focusguard.app.data.repository.GoalRepository(database.goalDao())
    }
    val neuralFeedbackRepository: com.focusguard.app.data.repository.NeuralFeedbackRepository by lazy {
        com.focusguard.app.data.repository.NeuralFeedbackRepository(database.neuralFeedbackDao())
    }
    val aiChatRepository: com.focusguard.app.data.repository.AiChatRepository by lazy {
        com.focusguard.app.data.repository.AiChatRepository(database.aiChatDao())
    }
    val apiKeyVault: com.focusguard.app.core.security.ApiKeyVault by lazy {
        com.focusguard.app.core.security.ApiKeyVault(appContext.applicationContext)
    }
    val neuralEngine: com.focusguard.app.domain.neural.NeuralAdaptiveEngine by lazy {
        com.focusguard.app.domain.neural.NeuralAdaptiveEngine()
    }
    val appGroupDao: com.focusguard.app.data.local.dao.AppGroupDao by lazy {
        database.appGroupDao()
    }
    val impulseBurstDetector: com.focusguard.app.domain.recovery.ImpulseBurstDetector by lazy {
        com.focusguard.app.domain.recovery.ImpulseBurstDetector()
    }
    val usageHistoryRepository: UsageHistoryRepository by lazy {
        UsageHistoryRepository(
            context = appContext.applicationContext,
            appLimitRepository = appLimitRepository,
            cachedDailyUsageDao = database.cachedDailyUsageDao()
        )
    }
    val headphoneMonitor: HeadphoneMonitor by lazy {
        HeadphoneMonitor(appContext.applicationContext)
    }
    val soundscapeEngine: OfflineSoundscapeEngine by lazy {
        OfflineSoundscapeEngine()
    }
    val pomodoroTimerManager: PomodoroTimerManager by lazy {
        PomodoroTimerManager(
            context = appContext.applicationContext,
            preferencesRepository = preferencesRepository,
            usageLogRepository = usageLogRepository,
            studyTaskRepository = studyTaskRepository,
            focusSessionRepository = focusSessionRepository,
            headphoneMonitor = headphoneMonitor,
            overlayManager = overlayManager
        )
    }
    val overlayManager: OverlayManager by lazy {
        OverlayManager(appContext.applicationContext)
    }
}
