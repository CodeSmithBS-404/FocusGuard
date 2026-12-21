package com.focusguard.app

import android.app.Application
import com.focusguard.app.core.di.AppContainer

class FocusGuardApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
