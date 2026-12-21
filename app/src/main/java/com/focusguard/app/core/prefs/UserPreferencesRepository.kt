package com.focusguard.app.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.focusGuardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focusguard_prefs"
)

data class GuardSettings(
    val onboardingCompleted: Boolean = false,
    val dailyRecreationalBudgetMinutes: Int = 75,
    val defaultSessionSoftMinutes: Int = 10,
    val defaultSessionHardMinutes: Int = 15,
    val cooldownMinutes: Int = 3,
    val eyeCareEnabled: Boolean = true,
    val intentionalLaunchEnabled: Boolean = false,
    val bedtimeGuardEnabled: Boolean = true,
    val bedtimeHour: Int = 23,
    val bedtimeMinute: Int = 0,
    val strictStudyLockActive: Boolean = false,
    val strictStudyEndsAtMillis: Long = 0L,
    val monitorServiceEnabled: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DAILY_RECREATIONAL_BUDGET_MIN = intPreferencesKey("daily_recreational_budget_min")
        val DEFAULT_SOFT_MIN = intPreferencesKey("default_soft_min")
        val DEFAULT_HARD_MIN = intPreferencesKey("default_hard_min")
        val COOLDOWN_MIN = intPreferencesKey("cooldown_min")
        val EYE_CARE_ENABLED = booleanPreferencesKey("eye_care_enabled")
        val INTENTIONAL_LAUNCH_ENABLED = booleanPreferencesKey("intentional_launch_enabled")
        val BEDTIME_GUARD_ENABLED = booleanPreferencesKey("bedtime_guard_enabled")
        val BEDTIME_HOUR = intPreferencesKey("bedtime_hour")
        val BEDTIME_MINUTE = intPreferencesKey("bedtime_minute")
        val STRICT_STUDY_LOCK_ACTIVE = booleanPreferencesKey("strict_study_lock_active")
        val STRICT_STUDY_ENDS_AT = longPreferencesKey("strict_study_ends_at")
        val MONITOR_SERVICE_ENABLED = booleanPreferencesKey("monitor_service_enabled")
    }

    val settings: Flow<GuardSettings> = context.focusGuardDataStore.data.map { prefs ->
        GuardSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            dailyRecreationalBudgetMinutes = prefs[Keys.DAILY_RECREATIONAL_BUDGET_MIN] ?: 75,
            defaultSessionSoftMinutes = prefs[Keys.DEFAULT_SOFT_MIN] ?: 10,
            defaultSessionHardMinutes = prefs[Keys.DEFAULT_HARD_MIN] ?: 15,
            cooldownMinutes = prefs[Keys.COOLDOWN_MIN] ?: 3,
            eyeCareEnabled = prefs[Keys.EYE_CARE_ENABLED] ?: true,
            intentionalLaunchEnabled = prefs[Keys.INTENTIONAL_LAUNCH_ENABLED] ?: false,
            bedtimeGuardEnabled = prefs[Keys.BEDTIME_GUARD_ENABLED] ?: true,
            bedtimeHour = prefs[Keys.BEDTIME_HOUR] ?: 23,
            bedtimeMinute = prefs[Keys.BEDTIME_MINUTE] ?: 0,
            strictStudyLockActive = prefs[Keys.STRICT_STUDY_LOCK_ACTIVE] ?: false,
            strictStudyEndsAtMillis = prefs[Keys.STRICT_STUDY_ENDS_AT] ?: 0L,
            monitorServiceEnabled = prefs[Keys.MONITOR_SERVICE_ENABLED] ?: true
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun updateDailyRecreationalBudget(minutes: Int) {
        context.focusGuardDataStore.edit {
            it[Keys.DAILY_RECREATIONAL_BUDGET_MIN] = minutes.coerceIn(15, 240)
        }
    }

    suspend fun setEyeCareEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.EYE_CARE_ENABLED] = enabled }
    }

    suspend fun setIntentionalLaunchEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.INTENTIONAL_LAUNCH_ENABLED] = enabled }
    }

    suspend fun setBedtimeGuard(enabled: Boolean, hour: Int, minute: Int) {
        context.focusGuardDataStore.edit {
            it[Keys.BEDTIME_GUARD_ENABLED] = enabled
            it[Keys.BEDTIME_HOUR] = hour.coerceIn(0, 23)
            it[Keys.BEDTIME_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setStrictStudyLock(active: Boolean, endsAtMillis: Long = 0L) {
        context.focusGuardDataStore.edit {
            it[Keys.STRICT_STUDY_LOCK_ACTIVE] = active
            it[Keys.STRICT_STUDY_ENDS_AT] = if (active) endsAtMillis else 0L
        }
    }
}
