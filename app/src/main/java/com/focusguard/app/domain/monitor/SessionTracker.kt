package com.focusguard.app.domain.monitor

data class AppSessionState(
    val packageName: String,
    val elapsedSeconds: Long = 0L,
    val lastSeenMillis: Long = 0L,
    val softNudgeShown: Boolean = false,
    val hardInterventionShown: Boolean = false,
    val snoozedUntilMillis: Long = 0L,
    val intendedLimitSeconds: Long? = null,
    val launchPromptShown: Boolean = false
)

sealed interface MonitorAction {
    data object None : MonitorAction
    data class ShowIntentionalLaunch(val packageName: String) : MonitorAction
    data class ShowSoftNudge(val packageName: String, val elapsedMinutes: Int) : MonitorAction
    data class ShowHardIntervention(
        val packageName: String,
        val elapsedMinutes: Int,
        val dailyCapReached: Boolean
    ) : MonitorAction
}

class SessionTracker {
    private val sessions = mutableMapOf<String, AppSessionState>()
    private var continuousScreenOnSeconds: Long = 0L
    private var lastEyeReminderSeconds: Long = 0L
    private var screenOffSinceMillis: Long? = null

    fun onScreenStateChanged(isInteractive: Boolean, nowMillis: Long) {
        if (!isInteractive) {
            if (screenOffSinceMillis == null) {
                screenOffSinceMillis = nowMillis
            }
        } else {
            // Reset 20-20-20 continuous-use clock after a genuine >= 60s screen-off break
            val offAt = screenOffSinceMillis
            if (offAt != null && (nowMillis - offAt) >= 60_000L) {
                continuousScreenOnSeconds = 0L
                lastEyeReminderSeconds = 0L
            }
            screenOffSinceMillis = null
        }
    }

    fun onScreenTick(deltaSeconds: Long, isScreenOn: Boolean): Boolean {
        if (!isScreenOn) {
            return false
        }
        continuousScreenOnSeconds += deltaSeconds
        // 20-20-20 eye rule: every 20 minutes (1200s) of continuous screen-on time
        if (continuousScreenOnSeconds - lastEyeReminderSeconds >= 20 * 60L) {
            lastEyeReminderSeconds = continuousScreenOnSeconds
            return true
        }
        return false
    }

    fun onDistractionForeground(
        packageName: String,
        nowMillis: Long,
        deltaSeconds: Long,
        softLimitMinutes: Int,
        hardLimitMinutes: Int,
        dailyCapMinutes: Int,
        todayTotalSeconds: Long,
        cooldownMinutes: Int,
        intentionalLaunchEnabled: Boolean
    ): MonitorAction {
        val cooldownMillis = cooldownMinutes.coerceAtLeast(1) * 60_000L
        val existing = sessions[packageName]
        val isNewSession = existing == null || (nowMillis - existing.lastSeenMillis) > cooldownMillis

        val state = if (isNewSession) {
            AppSessionState(
                packageName = packageName,
                elapsedSeconds = deltaSeconds.coerceAtLeast(0L),
                lastSeenMillis = nowMillis
            )
        } else {
            existing!!.copy(
                elapsedSeconds = existing.elapsedSeconds + deltaSeconds.coerceAtLeast(0L),
                lastSeenMillis = nowMillis
            )
        }
        sessions[packageName] = state

        if (isNewSession && intentionalLaunchEnabled && !state.launchPromptShown) {
            sessions[packageName] = state.copy(launchPromptShown = true)
            return MonitorAction.ShowIntentionalLaunch(packageName)
        }

        if (nowMillis < state.snoozedUntilMillis) {
            return MonitorAction.None
        }

        val elapsedMinutes = (state.elapsedSeconds / 60L).toInt()
        val effectiveHardSec = state.intendedLimitSeconds
            ?: (hardLimitMinutes.coerceAtLeast(1) * 60L)
        val softSec = softLimitMinutes.coerceAtLeast(1) * 60L
        val dailyCapSec = dailyCapMinutes.coerceAtLeast(1) * 60L

        if (todayTotalSeconds >= dailyCapSec && !state.hardInterventionShown) {
            sessions[packageName] = state.copy(hardInterventionShown = true, softNudgeShown = true)
            return MonitorAction.ShowHardIntervention(
                packageName = packageName,
                elapsedMinutes = elapsedMinutes.coerceAtLeast(1),
                dailyCapReached = true
            )
        }

        if (state.elapsedSeconds >= effectiveHardSec && !state.hardInterventionShown) {
            sessions[packageName] = state.copy(hardInterventionShown = true, softNudgeShown = true)
            return MonitorAction.ShowHardIntervention(
                packageName = packageName,
                elapsedMinutes = elapsedMinutes.coerceAtLeast(1),
                dailyCapReached = false
            )
        }

        if (state.elapsedSeconds >= softSec && !state.softNudgeShown) {
            sessions[packageName] = state.copy(softNudgeShown = true)
            return MonitorAction.ShowSoftNudge(
                packageName = packageName,
                elapsedMinutes = elapsedMinutes.coerceAtLeast(1)
            )
        }

        return MonitorAction.None
    }

    fun getElapsedSeconds(packageName: String): Long =
        sessions[packageName]?.elapsedSeconds ?: 0L

    fun snooze(packageName: String, durationMinutes: Int = 5, nowMillis: Long = System.currentTimeMillis()) {
        val current = sessions[packageName] ?: AppSessionState(packageName, lastSeenMillis = nowMillis)
        sessions[packageName] = current.copy(
            snoozedUntilMillis = nowMillis + durationMinutes * 60_000L,
            hardInterventionShown = false
        )
    }

    fun setIntendedLimit(packageName: String, limitMinutes: Int) {
        val current = sessions[packageName] ?: AppSessionState(packageName)
        sessions[packageName] = current.copy(
            intendedLimitSeconds = limitMinutes.coerceAtLeast(1) * 60L,
            launchPromptShown = true,
            hardInterventionShown = false
        )
    }

    fun resetSession(packageName: String) {
        sessions.remove(packageName)
    }

    fun pruneExpired(nowMillis: Long, defaultCooldownMinutes: Int = 3) {
        val maxIdle = defaultCooldownMinutes.coerceAtLeast(1) * 60_000L
        sessions.entries.removeAll { (_, st) ->
            st.lastSeenMillis > 0L && (nowMillis - st.lastSeenMillis) > maxIdle && nowMillis >= st.snoozedUntilMillis
        }
    }
}
