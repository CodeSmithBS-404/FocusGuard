package com.focusguard.app.domain.monitor

data class AppSessionState(
    val packageName: String,
    val elapsedSeconds: Long = 0L,
    val lastSeenMillis: Long = 0L,
    val softNudgeShown: Boolean = false,
    val hardInterventionShown: Boolean = false,
    val snoozedUntilMillis: Long = 0L,
    val lastPopupShownMillis: Long = 0L,
    val reentryLockedUntilMillis: Long = 0L,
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
    data class ShowReentryBlocked(
        val packageName: String,
        val remainingSeconds: Long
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

    /**
     * Activates Bounce-Back Re-Entry Cooldown right when the user exits a distraction app
     * via an intervention pop-up (or Auto-Exit) so impulsive re-opens from Recents are kicked out.
     */
    fun activateReentryCooldown(
        packageName: String,
        durationMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val lockUntil = nowMillis + durationMinutes.coerceIn(1, 60) * 60_000L
        val current = sessions[packageName] ?: AppSessionState(packageName, lastSeenMillis = nowMillis)
        sessions[packageName] = current.copy(
            reentryLockedUntilMillis = lockUntil,
            lastSeenMillis = nowMillis,
            hardInterventionShown = false,
            softNudgeShown = false,
            elapsedSeconds = 0L
        )
    }

    fun getReentryRemainingSeconds(packageName: String, nowMillis: Long = System.currentTimeMillis()): Long {
        val until = sessions[packageName]?.reentryLockedUntilMillis ?: 0L
        return ((until - nowMillis) / 1000L).coerceAtLeast(0L)
    }

    fun isSnoozed(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val until = sessions[packageName]?.snoozedUntilMillis ?: 0L
        return nowMillis < until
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
        intentionalLaunchEnabled: Boolean,
        minPopupGapMinutes: Int = 15
    ): MonitorAction {
        val existing = sessions[packageName]

        // Priority 0: Bounce-Back Re-Entry Cooldown Lock!
        if (existing != null && nowMillis < existing.reentryLockedUntilMillis) {
            val remSec = ((existing.reentryLockedUntilMillis - nowMillis) / 1000L).coerceAtLeast(1L)
            sessions[packageName] = existing.copy(lastSeenMillis = nowMillis)
            return MonitorAction.ShowReentryBlocked(packageName, remSec)
        }

        val cooldownMillis = cooldownMinutes.coerceAtLeast(1) * 60_000L
        val isNewSession = existing == null || (nowMillis - existing.lastSeenMillis) > cooldownMillis

        val state = if (isNewSession) {
            AppSessionState(
                packageName = packageName,
                elapsedSeconds = deltaSeconds.coerceAtLeast(0L),
                lastSeenMillis = nowMillis,
                // Preserve active snooze/study-pass and popup gap across brief app switches
                snoozedUntilMillis = existing?.snoozedUntilMillis ?: 0L,
                lastPopupShownMillis = existing?.lastPopupShownMillis ?: 0L
            )
        } else {
            existing!!.copy(
                elapsedSeconds = existing.elapsedSeconds + deltaSeconds.coerceAtLeast(0L),
                lastSeenMillis = nowMillis,
                reentryLockedUntilMillis = 0L
            )
        }
        sessions[packageName] = state

        if (nowMillis < state.snoozedUntilMillis) {
            return MonitorAction.None
        }

        val minGapMillis = minPopupGapMinutes.coerceAtLeast(0) * 60_000L
        if (state.lastPopupShownMillis > 0L && (nowMillis - state.lastPopupShownMillis) < minGapMillis) {
            return MonitorAction.None
        }

        if (isNewSession && intentionalLaunchEnabled && !state.launchPromptShown) {
            sessions[packageName] = state.copy(
                launchPromptShown = true,
                lastPopupShownMillis = nowMillis
            )
            return MonitorAction.ShowIntentionalLaunch(packageName)
        }

        val elapsedMinutes = (state.elapsedSeconds / 60L).toInt()
        val effectiveHardSec = state.intendedLimitSeconds
            ?: (hardLimitMinutes.coerceAtLeast(1) * 60L)
        val softSec = softLimitMinutes.coerceAtLeast(1) * 60L
        val dailyCapSec = dailyCapMinutes.coerceAtLeast(1) * 60L

        if (todayTotalSeconds >= dailyCapSec && !state.hardInterventionShown) {
            sessions[packageName] = state.copy(
                hardInterventionShown = true,
                softNudgeShown = true,
                lastPopupShownMillis = nowMillis
            )
            return MonitorAction.ShowHardIntervention(
                packageName = packageName,
                elapsedMinutes = elapsedMinutes.coerceAtLeast(1),
                dailyCapReached = true
            )
        }

        if (state.elapsedSeconds >= effectiveHardSec && !state.hardInterventionShown) {
            sessions[packageName] = state.copy(
                hardInterventionShown = true,
                softNudgeShown = true,
                lastPopupShownMillis = nowMillis
            )
            return MonitorAction.ShowHardIntervention(
                packageName = packageName,
                elapsedMinutes = elapsedMinutes.coerceAtLeast(1),
                dailyCapReached = false
            )
        }

        if (state.elapsedSeconds >= softSec && !state.softNudgeShown) {
            sessions[packageName] = state.copy(
                softNudgeShown = true,
                lastPopupShownMillis = nowMillis
            )
            return MonitorAction.ShowSoftNudge(
                packageName = packageName,
                elapsedMinutes = elapsedMinutes.coerceAtLeast(1)
            )
        }

        return MonitorAction.None
    }

    fun getElapsedSeconds(packageName: String): Long =
        sessions[packageName]?.elapsedSeconds ?: 0L

    fun snooze(packageName: String, durationMinutes: Int = 10, nowMillis: Long = System.currentTimeMillis()) {
        val current = sessions[packageName] ?: AppSessionState(packageName, lastSeenMillis = nowMillis)
        sessions[packageName] = current.copy(
            snoozedUntilMillis = nowMillis + durationMinutes.coerceAtLeast(1) * 60_000L,
            lastPopupShownMillis = nowMillis,
            reentryLockedUntilMillis = 0L,
            hardInterventionShown = false,
            softNudgeShown = false
        )
    }

    fun grantStudyPass(packageName: String, durationMinutes: Int = 15, nowMillis: Long = System.currentTimeMillis()) {
        snooze(packageName, durationMinutes = durationMinutes, nowMillis = nowMillis)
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

    /**
     * Resets all in-memory per-app session timers, hard/soft flags, snoozes, and cooldowns
     * when local calendar date rolls over at 00:00 (or time/timezone changes).
     */
    fun resetAllDailyState() {
        sessions.clear()
        continuousScreenOnSeconds = 0L
        lastEyeReminderSeconds = 0L
        screenOffSinceMillis = null
    }

    fun pruneExpired(nowMillis: Long, defaultCooldownMinutes: Int = 3) {
        val maxIdle = defaultCooldownMinutes.coerceAtLeast(1) * 60_000L
        sessions.entries.removeAll { (_, st) ->
            st.lastSeenMillis > 0L &&
                (nowMillis - st.lastSeenMillis) > maxIdle &&
                nowMillis >= st.snoozedUntilMillis &&
                nowMillis >= st.reentryLockedUntilMillis
        }
    }
}
