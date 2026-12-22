package com.focusguard.app

import android.app.Application
import com.focusguard.app.core.di.AppContainer
import com.focusguard.app.core.notifications.NotificationHelper
import com.focusguard.app.worker.HealthWorkScheduler

class FocusGuardApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannels(this)
        HealthWorkScheduler.scheduleAll(this)
        com.focusguard.app.domain.routine.RoutineAlarmReceiver.scheduleNextCheck(this)
    }
}
