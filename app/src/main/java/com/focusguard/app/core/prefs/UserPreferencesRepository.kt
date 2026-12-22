package com.focusguard.app.core.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.focusGuardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "focusguard_prefs"
)

enum class ExtremeUnlockMethod {
    PURE_TIMER,
    PLEDGE_CHALLENGE,
    STUDY_QUIZ
}

enum class SmartModePreset {
    NONE,
    DEEP_STUDY,
    EXAM_CRUNCH,
    SAFE_LISTENING,
    SLEEP_SHIELD
}

enum class SoundscapeMode {
    OFF,
    BROWN_NOISE,
    GENTLE_RAIN
}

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
    val monitorServiceEnabled: Boolean = true,
    // Ear Health (WHO 60/60)
    val earGuardEnabled: Boolean = true,
    val safeVolumeCapPercent: Int = 60,
    val autoSafeVolumeEnabled: Boolean = false,
    val extremeEarGuardEnabled: Boolean = false,
    val forceEarRestCooldownEnabled: Boolean = false,
    val earRestEndsAtMillis: Long = 0L,
    val dailyEarBudgetMinutes: Int = 120,
    // Extreme Measures Mode
    val extremeModeActive: Boolean = false,
    val extremeModeEndsAtMillis: Long = 0L,
    val extremeUnlockMethod: ExtremeUnlockMethod = ExtremeUnlockMethod.PLEDGE_CHALLENGE,
    val antiBypassEnabled: Boolean = false,
    val normalModeAutoForceExit: Boolean = false,
    val whitelistedStudyApps: Set<String> = emptySet(),
    val extremeAudioKillEnabled: Boolean = true,
    // Study-to-Unlock (Dopamine Swap)
    val studyToUnlockEnabled: Boolean = false,
    val earnedBreakSeconds: Long = 0L,
    val studyEarnFocusMinutes: Int = 25,
    val studyEarnBreakMinutes: Int = 10,
    // Smart Modes, Soundscape, Theme & Streaks
    val activeSmartMode: SmartModePreset = SmartModePreset.NONE,
    val soundscapeMode: SoundscapeMode = SoundscapeMode.OFF,
    val darkThemeEnabled: Boolean = true,
    val currentStudyStreakDays: Int = 0,
    val longestStudyStreakDays: Int = 0,
    val lastStudyDateKey: String = ""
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

        val EAR_GUARD_ENABLED = booleanPreferencesKey("ear_guard_enabled")
        val SAFE_VOLUME_CAP_PERCENT = intPreferencesKey("safe_volume_cap_percent")
        val AUTO_SAFE_VOLUME_ENABLED = booleanPreferencesKey("auto_safe_volume_enabled")
        val EXTREME_EAR_GUARD_ENABLED = booleanPreferencesKey("extreme_ear_guard_enabled")
        val FORCE_EAR_REST_COOLDOWN_ENABLED = booleanPreferencesKey("force_ear_rest_cooldown_enabled")
        val EAR_REST_ENDS_AT = longPreferencesKey("ear_rest_ends_at")
        val DAILY_EAR_BUDGET_MIN = intPreferencesKey("daily_ear_budget_min")

        val EXTREME_MODE_ACTIVE = booleanPreferencesKey("extreme_mode_active")
        val EXTREME_MODE_ENDS_AT = longPreferencesKey("extreme_mode_ends_at")
        val EXTREME_UNLOCK_METHOD = stringPreferencesKey("extreme_unlock_method")
        val ANTI_BYPASS_ENABLED = booleanPreferencesKey("anti_bypass_enabled")
        val NORMAL_MODE_AUTO_FORCE_EXIT = booleanPreferencesKey("normal_mode_auto_force_exit")
        val WHITELISTED_STUDY_APPS = stringSetPreferencesKey("whitelisted_study_apps")
        val EXTREME_AUDIO_KILL_ENABLED = booleanPreferencesKey("extreme_audio_kill_enabled")

        val STUDY_TO_UNLOCK_ENABLED = booleanPreferencesKey("study_to_unlock_enabled")
        val EARNED_BREAK_SECONDS = longPreferencesKey("earned_break_seconds")
        val STUDY_EARN_FOCUS_MIN = intPreferencesKey("study_earn_focus_min")
        val STUDY_EARN_BREAK_MIN = intPreferencesKey("study_earn_break_min")

        val ACTIVE_SMART_MODE = stringPreferencesKey("active_smart_mode")
        val SOUNDSCAPE_MODE = stringPreferencesKey("soundscape_mode")
        val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
        val CURRENT_STREAK_DAYS = intPreferencesKey("current_streak_days")
        val LONGEST_STREAK_DAYS = intPreferencesKey("longest_streak_days")
        val LAST_STUDY_DATE_KEY = stringPreferencesKey("last_study_date_key")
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
            monitorServiceEnabled = prefs[Keys.MONITOR_SERVICE_ENABLED] ?: true,

            earGuardEnabled = prefs[Keys.EAR_GUARD_ENABLED] ?: true,
            safeVolumeCapPercent = prefs[Keys.SAFE_VOLUME_CAP_PERCENT] ?: 60,
            autoSafeVolumeEnabled = prefs[Keys.AUTO_SAFE_VOLUME_ENABLED] ?: false,
            extremeEarGuardEnabled = prefs[Keys.EXTREME_EAR_GUARD_ENABLED] ?: false,
            forceEarRestCooldownEnabled = prefs[Keys.FORCE_EAR_REST_COOLDOWN_ENABLED] ?: false,
            earRestEndsAtMillis = prefs[Keys.EAR_REST_ENDS_AT] ?: 0L,
            dailyEarBudgetMinutes = prefs[Keys.DAILY_EAR_BUDGET_MIN] ?: 120,

            extremeModeActive = prefs[Keys.EXTREME_MODE_ACTIVE] ?: false,
            extremeModeEndsAtMillis = prefs[Keys.EXTREME_MODE_ENDS_AT] ?: 0L,
            extremeUnlockMethod = prefs[Keys.EXTREME_UNLOCK_METHOD]
                ?.let { runCatching { ExtremeUnlockMethod.valueOf(it) }.getOrNull() }
                ?: ExtremeUnlockMethod.PLEDGE_CHALLENGE,
            antiBypassEnabled = prefs[Keys.ANTI_BYPASS_ENABLED] ?: false,
            normalModeAutoForceExit = prefs[Keys.NORMAL_MODE_AUTO_FORCE_EXIT] ?: false,
            whitelistedStudyApps = prefs[Keys.WHITELISTED_STUDY_APPS] ?: emptySet(),
            extremeAudioKillEnabled = prefs[Keys.EXTREME_AUDIO_KILL_ENABLED] ?: true,

            studyToUnlockEnabled = prefs[Keys.STUDY_TO_UNLOCK_ENABLED] ?: false,
            earnedBreakSeconds = prefs[Keys.EARNED_BREAK_SECONDS] ?: 0L,
            studyEarnFocusMinutes = prefs[Keys.STUDY_EARN_FOCUS_MIN] ?: 25,
            studyEarnBreakMinutes = prefs[Keys.STUDY_EARN_BREAK_MIN] ?: 10,

            activeSmartMode = prefs[Keys.ACTIVE_SMART_MODE]
                ?.let { runCatching { SmartModePreset.valueOf(it) }.getOrNull() }
                ?: SmartModePreset.NONE,
            soundscapeMode = prefs[Keys.SOUNDSCAPE_MODE]
                ?.let { runCatching { SoundscapeMode.valueOf(it) }.getOrNull() }
                ?: SoundscapeMode.OFF,
            darkThemeEnabled = prefs[Keys.DARK_THEME_ENABLED] ?: true,
            currentStudyStreakDays = prefs[Keys.CURRENT_STREAK_DAYS] ?: 0,
            longestStudyStreakDays = prefs[Keys.LONGEST_STREAK_DAYS] ?: 0,
            lastStudyDateKey = prefs[Keys.LAST_STUDY_DATE_KEY] ?: ""
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setMonitorServiceEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.MONITOR_SERVICE_ENABLED] = enabled }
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

    suspend fun setEarGuardEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.EAR_GUARD_ENABLED] = enabled }
    }

    suspend fun setSafeVolumeCapPercent(percent: Int) {
        context.focusGuardDataStore.edit {
            it[Keys.SAFE_VOLUME_CAP_PERCENT] = percent.coerceIn(40, 80)
        }
    }

    suspend fun setAutoSafeVolumeEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.AUTO_SAFE_VOLUME_ENABLED] = enabled }
    }

    suspend fun setExtremeEarGuardEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.EXTREME_EAR_GUARD_ENABLED] = enabled }
    }

    suspend fun setForceEarRestCooldownEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.FORCE_EAR_REST_COOLDOWN_ENABLED] = enabled }
    }

    suspend fun setEarRestEndsAt(endsAtMillis: Long) {
        context.focusGuardDataStore.edit { it[Keys.EAR_REST_ENDS_AT] = endsAtMillis }
    }

    suspend fun setExtremeMode(
        active: Boolean,
        endsAtMillis: Long = 0L,
        unlockMethod: ExtremeUnlockMethod? = null,
        antiBypass: Boolean? = null,
        audioKill: Boolean? = null
    ) {
        context.focusGuardDataStore.edit { prefs ->
            prefs[Keys.EXTREME_MODE_ACTIVE] = active
            prefs[Keys.EXTREME_MODE_ENDS_AT] = if (active) endsAtMillis else 0L
            if (unlockMethod != null) prefs[Keys.EXTREME_UNLOCK_METHOD] = unlockMethod.name
            if (antiBypass != null) prefs[Keys.ANTI_BYPASS_ENABLED] = antiBypass
            if (audioKill != null) prefs[Keys.EXTREME_AUDIO_KILL_ENABLED] = audioKill
        }
    }

    suspend fun setDarkThemeEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.DARK_THEME_ENABLED] = enabled }
    }

    suspend fun setNormalModeAutoForceExit(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.NORMAL_MODE_AUTO_FORCE_EXIT] = enabled }
    }

    suspend fun setExtremeAudioKillEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.EXTREME_AUDIO_KILL_ENABLED] = enabled }
    }

    suspend fun toggleWhitelistedStudyApp(packageName: String) {
        context.focusGuardDataStore.edit { prefs ->
            val current = prefs[Keys.WHITELISTED_STUDY_APPS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(packageName)) current.remove(packageName)
            prefs[Keys.WHITELISTED_STUDY_APPS] = current
        }
    }

    suspend fun setStudyToUnlockEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.STUDY_TO_UNLOCK_ENABLED] = enabled }
    }

    suspend fun adjustEarnedBreakSeconds(deltaSeconds: Long) {
        context.focusGuardDataStore.edit { prefs ->
            val current = prefs[Keys.EARNED_BREAK_SECONDS] ?: 0L
            prefs[Keys.EARNED_BREAK_SECONDS] = (current + deltaSeconds).coerceIn(0L, 4 * 3600L)
        }
    }

    suspend fun setStudyToUnlockRatio(focusMinutes: Int, breakMinutes: Int) {
        context.focusGuardDataStore.edit {
            it[Keys.STUDY_EARN_FOCUS_MIN] = focusMinutes.coerceIn(10, 90)
            it[Keys.STUDY_EARN_BREAK_MIN] = breakMinutes.coerceIn(2, 30)
        }
    }

    suspend fun setActiveSmartMode(mode: SmartModePreset) {
        context.focusGuardDataStore.edit { it[Keys.ACTIVE_SMART_MODE] = mode.name }
    }

    suspend fun setSoundscapeMode(mode: SoundscapeMode) {
        context.focusGuardDataStore.edit { it[Keys.SOUNDSCAPE_MODE] = mode.name }
    }

    suspend fun recordStudyStreak(todayKey: String, yesterdayKey: String) {
        context.focusGuardDataStore.edit { prefs ->
            val last = prefs[Keys.LAST_STUDY_DATE_KEY] ?: ""
            if (last == todayKey) return@edit
            val nextStreak = if (last == yesterdayKey) {
                (prefs[Keys.CURRENT_STREAK_DAYS] ?: 0) + 1
            } else {
                1
            }
            val longest = maxOf(prefs[Keys.LONGEST_STREAK_DAYS] ?: 0, nextStreak)
            prefs[Keys.LAST_STUDY_DATE_KEY] = todayKey
            prefs[Keys.CURRENT_STREAK_DAYS] = nextStreak
            prefs[Keys.LONGEST_STREAK_DAYS] = longest
        }
    }
}
