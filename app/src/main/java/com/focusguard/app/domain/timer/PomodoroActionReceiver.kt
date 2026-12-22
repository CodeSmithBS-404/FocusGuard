package com.focusguard.app.domain.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focusguard.app.FocusGuardApplication

/**
 * Handles action button taps from the ongoing Pomodoro notification
 * (Pause/Resume, +5 Min Flow Extension, Skip Phase) using explicit FLAG_IMMUTABLE intents.
 */
class PomodoroActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? FocusGuardApplication ?: return
        val timer = app.container.pomodoroTimerManager
        when (intent.action) {
            ACTION_PAUSE_RESUME -> {
                if (timer.state.value.isRunning) timer.pause() else timer.startOrResume()
            }
            ACTION_EXTEND_5M -> timer.extendFiveMinutes()
            ACTION_SKIP_PHASE -> timer.skipPhase()
        }
    }

    companion object {
        const val ACTION_PAUSE_RESUME = "com.focusguard.app.action.POMO_PAUSE_RESUME"
        const val ACTION_EXTEND_5M = "com.focusguard.app.action.POMO_EXTEND_5M"
        const val ACTION_SKIP_PHASE = "com.focusguard.app.action.POMO_SKIP_PHASE"
    }
}
