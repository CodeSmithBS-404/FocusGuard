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

enum class SoundscapeMode(val label: String) {
    OFF("Off"),
    BROWN_NOISE("Warm Brown"),
    GENTLE_RAIN("Gentle Rain"),
    PINK_NOISE("Soft Pink"),
    DEEP_HUM("Study Hum")
}

enum class OverlayBackdropStyle(val label: String) {
    FROSTED_PINE("Frosted Pine"),
    SOFT_DARK_DIM("Soft Dark Dim"),
    WARM_AMBER("Warm Amber")
}

enum class ThemeAccent(val label: String, val description: String) {
    OBSIDIAN_ICE_BLUE("Obsidian & Ice", "Neutral dark + crisp ice cobalt"),
    NORDIC_SLATE_MIST("Nordic Slate", "Cool slate + glacial teal"),
    WARM_ESPRESSO_HONEY("Espresso & Honey", "Charcoal + refined amber gold"),
    EUCALYPTUS_STONE("Eucalyptus", "Neutral dark + muted sage"),
    GRAPHITE_PURE_WHITE("Graphite Mono", "Minimalist pure white/silver"),
    MIDNIGHT_INDIGO("Midnight Indigo", "Deep charcoal + periwinkle"),
    TERRACOTTA_OAT("Terracotta & Oat", "Warm dark + muted coral"),
    DUSK_VIOLET("Dusk Violet", "Charcoal + soft lavender"),
    DEEP_OCEAN_CYAN("Deep Ocean", "Dark slate + marine teal"),
    CHAMPAGNE_ROSE("Champagne Rose", "Neutral dark + rose gold"),
    MATCHA_CREAM("Matcha & Cream", "Clean dark + warm olive"),
    DYNAMIC_MATERIAL_YOU("Material You", "Wallpaper accent (Android 12+)")
}

enum class SurfaceMode(val label: String) {
    FOLLOW_SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED_BLACK("AMOLED")
}

data class GuardSettings(
    val onboardingCompleted: Boolean = false,
    val dailyRecreationalBudgetMinutes: Int = 90,
    val defaultSessionSoftMinutes: Int = 20,
    val defaultSessionHardMinutes: Int = 30,
    val cooldownMinutes: Int = 5,
    val minPopupGapMinutes: Int = 15,
    val globalGuardPausedUntilMillis: Long = 0L,
    val bedtimePausedForDateKey: String = "",
    val eyeCareEnabled: Boolean = true,
    val eyeRestTrackedAppsOnly: Boolean = true,
    val intentionalLaunchEnabled: Boolean = false,
    val bedtimeGuardEnabled: Boolean = false,
    val bedtimeHour: Int = 23,
    val bedtimeMinute: Int = 0,
    val strictStudyLockActive: Boolean = false,
    val strictStudyEndsAtMillis: Long = 0L,
    val monitorServiceEnabled: Boolean = true,
    // Overlays & Call-Safe Media Auto-Pause
    val overlayBackdropStyle: OverlayBackdropStyle = OverlayBackdropStyle.SOFT_DARK_DIM,
    val softRedTintWarningEnabled: Boolean = false,
    val autoPauseMediaEnabled: Boolean = true,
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
    val reentryCooldownMinutes: Int = 5,
    val flashRecallEnabled: Boolean = false,
    val strictVolumeLockEnabled: Boolean = false,
    val applyCapToSpeaker: Boolean = false,
    val dailyDigestEnabled: Boolean = true,
    val dailyDigestHour: Int = 21,
    val dailyDigestMinute: Int = 30,
    // Study-to-Unlock (Dopamine Swap)
    val studyToUnlockEnabled: Boolean = false,
    val earnedBreakSeconds: Long = 0L,
    val studyEarnFocusMinutes: Int = 25,
    val studyEarnBreakMinutes: Int = 10,
    // Full Pomodoro Engine + Desk Clock preferences
    val pomodoroFocusMinutes: Int = 25,
    val pomodoroShortBreakMinutes: Int = 5,
    val pomodoroLongBreakMinutes: Int = 15,
    val pomodoroRoundsBeforeLongBreak: Int = 4,
    val pomodoroAutoStartBreaks: Boolean = false,
    val pomodoroAutoStartNextFocus: Boolean = false,
    val pomodoroKeepBreaksLocked: Boolean = false,
    val pomodoroAutoDndEnabled: Boolean = false,
    val pomodoroDeskAutoEnter: Boolean = false,
    val pomodoroDeskAutoDim: Boolean = true,
    val totalUrgesDefeated: Int = 0,
    // Adaptive Detox Plan & Integrated Friction Toggles (Dim Veil strictly OFF by default)
    val adaptiveDetoxEnabled: Boolean = true,
    val detoxTaperingPaused: Boolean = false,
    val detoxPaceName: String = "BALANCED",
    val preOpenSpeedBumpEnabled: Boolean = false,
    val dailyOpenTrafficCapEnabled: Boolean = true,
    val dopamineVeilEnabled: Boolean = false,
    val intentionTriggerCheckEnabled: Boolean = false,
    // On-Device Neural Engine, Habit Anchor Gate, AI Planner & Soundscape Volume
    val neuralWeightsJson: String = "",
    val habitAnchorGateEnabled: Boolean = false,
    val aiGeminiModel: String = "gemini-3.8-flash",
    val aiShareFocusContext: Boolean = false,
    val soundscapeVolumePercent: Int = 40,
    // Daily Study Goal & Weekly Streak Freeze
    val dailyStudyGoalMinutes: Int = 60,
    val streakFreezeUsedWeekKey: String = "",
    // Smart Modes, Soundscape, Theme & Streaks
    val activeSmartMode: SmartModePreset = SmartModePreset.NONE,
    val soundscapeMode: SoundscapeMode = SoundscapeMode.OFF,
    val darkThemeEnabled: Boolean = true,
    val surfaceMode: SurfaceMode = SurfaceMode.DARK,
    val themeAccent: ThemeAccent = ThemeAccent.OBSIDIAN_ICE_BLUE,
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
        val REENTRY_COOLDOWN_MIN = intPreferencesKey("reentry_cooldown_min")
        val EYE_CARE_ENABLED = booleanPreferencesKey("eye_care_enabled")
        val EYE_REST_TRACKED_ONLY = booleanPreferencesKey("eye_rest_tracked_only")
        val INTENTIONAL_LAUNCH_ENABLED = booleanPreferencesKey("intentional_launch_enabled")
        val BEDTIME_GUARD_ENABLED = booleanPreferencesKey("bedtime_guard_enabled")
        val BEDTIME_HOUR = intPreferencesKey("bedtime_hour")
        val BEDTIME_MINUTE = intPreferencesKey("bedtime_minute")
        val STRICT_STUDY_LOCK_ACTIVE = booleanPreferencesKey("strict_study_lock_active")
        val STRICT_STUDY_ENDS_AT = longPreferencesKey("strict_study_ends_at")
        val MONITOR_SERVICE_ENABLED = booleanPreferencesKey("monitor_service_enabled")

        val OVERLAY_BACKDROP_STYLE = stringPreferencesKey("overlay_backdrop_style")
        val SOFT_RED_TINT_ENABLED = booleanPreferencesKey("soft_red_tint_enabled")
        val AUTO_PAUSE_MEDIA_ENABLED = booleanPreferencesKey("auto_pause_media_enabled")
        val FLASH_RECALL_ENABLED = booleanPreferencesKey("flash_recall_enabled")

        val EAR_GUARD_ENABLED = booleanPreferencesKey("ear_guard_enabled")
        val SAFE_VOLUME_CAP_PERCENT = intPreferencesKey("safe_volume_cap_percent")
        val AUTO_SAFE_VOLUME_ENABLED = booleanPreferencesKey("auto_safe_volume_enabled")
        val STRICT_VOLUME_LOCK_ENABLED = booleanPreferencesKey("strict_volume_lock_enabled")
        val APPLY_CAP_TO_SPEAKER = booleanPreferencesKey("apply_cap_to_speaker")
        val EXTREME_EAR_GUARD_ENABLED = booleanPreferencesKey("extreme_ear_guard_enabled")
        val FORCE_EAR_REST_COOLDOWN_ENABLED = booleanPreferencesKey("force_ear_rest_cooldown_enabled")
        val EAR_REST_ENDS_AT = longPreferencesKey("ear_rest_ends_at")
        val DAILY_EAR_BUDGET_MIN = intPreferencesKey("daily_ear_budget_min")

        val DAILY_DIGEST_ENABLED = booleanPreferencesKey("daily_digest_enabled")
        val DAILY_DIGEST_HOUR = intPreferencesKey("daily_digest_hour")
        val DAILY_DIGEST_MINUTE = intPreferencesKey("daily_digest_minute")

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

        val POMO_FOCUS_MIN = intPreferencesKey("pomo_focus_min")
        val POMO_SHORT_BREAK_MIN = intPreferencesKey("pomo_short_break_min")
        val POMO_LONG_BREAK_MIN = intPreferencesKey("pomo_long_break_min")
        val POMO_ROUNDS_BEFORE_LONG = intPreferencesKey("pomo_rounds_before_long")
        val POMO_AUTO_START_BREAKS = booleanPreferencesKey("pomo_auto_start_breaks")
        val POMO_AUTO_START_NEXT_FOCUS = booleanPreferencesKey("pomo_auto_start_next_focus")
        val POMO_KEEP_BREAKS_LOCKED = booleanPreferencesKey("pomo_keep_breaks_locked")
        val POMO_AUTO_DND = booleanPreferencesKey("pomo_auto_dnd")
        val POMO_DESK_AUTO_ENTER = booleanPreferencesKey("pomo_desk_auto_enter")
        val POMO_DESK_AUTO_DIM = booleanPreferencesKey("pomo_desk_auto_dim")
        val TOTAL_URGES_DEFEATED = intPreferencesKey("total_urges_defeated")

        val ADAPTIVE_DETOX_ENABLED = booleanPreferencesKey("adaptive_detox_enabled")
        val DETOX_TAPERING_PAUSED = booleanPreferencesKey("detox_tapering_paused")
        val DETOX_PACE_NAME = stringPreferencesKey("detox_pace_name")
        val PRE_OPEN_SPEED_BUMP_ENABLED = booleanPreferencesKey("pre_open_speed_bump_enabled")
        val DAILY_OPEN_TRAFFIC_CAP_ENABLED = booleanPreferencesKey("daily_open_traffic_cap_enabled")
        val DOPAMINE_VEIL_ENABLED = booleanPreferencesKey("dopamine_veil_enabled")
        val INTENTION_TRIGGER_CHECK_ENABLED = booleanPreferencesKey("intention_trigger_check_enabled")

        val NEURAL_WEIGHTS_JSON = stringPreferencesKey("neural_weights_json")
        val HABIT_ANCHOR_GATE_ENABLED = booleanPreferencesKey("habit_anchor_gate_enabled")
        val AI_GEMINI_MODEL = stringPreferencesKey("ai_gemini_model")
        val AI_SHARE_FOCUS_CONTEXT = booleanPreferencesKey("ai_share_focus_context")
        val SOUNDSCAPE_VOLUME_PERCENT = intPreferencesKey("soundscape_volume_percent")
        val MIN_POPUP_GAP_MIN = intPreferencesKey("min_popup_gap_min")
        val GLOBAL_GUARD_PAUSED_UNTIL = longPreferencesKey("global_guard_paused_until")
        val BEDTIME_PAUSED_DATE_KEY = stringPreferencesKey("bedtime_paused_date_key")

        val DAILY_STUDY_GOAL_MIN = intPreferencesKey("daily_study_goal_min")
        val STREAK_FREEZE_WEEK_KEY = stringPreferencesKey("streak_freeze_week_key")

        val ACTIVE_SMART_MODE = stringPreferencesKey("active_smart_mode")
        val SOUNDSCAPE_MODE = stringPreferencesKey("soundscape_mode")
        val DARK_THEME_ENABLED = booleanPreferencesKey("dark_theme_enabled")
        val SURFACE_MODE = stringPreferencesKey("surface_mode")
        val THEME_ACCENT = stringPreferencesKey("theme_accent")
        val CURRENT_STREAK_DAYS = intPreferencesKey("current_streak_days")
        val LONGEST_STREAK_DAYS = intPreferencesKey("longest_streak_days")
        val LAST_STUDY_DATE_KEY = stringPreferencesKey("last_study_date_key")
    }

    val settings: Flow<GuardSettings> = context.focusGuardDataStore.data.map { prefs ->
        val legacyDark = prefs[Keys.DARK_THEME_ENABLED] ?: true
        val resolvedSurfaceMode = prefs[Keys.SURFACE_MODE]
            ?.let { runCatching { SurfaceMode.valueOf(it) }.getOrNull() }
            ?: if (legacyDark) SurfaceMode.DARK else SurfaceMode.LIGHT

        // Gracefully migrate legacy palette names onto the 12-palette 92/8 system
        val resolvedAccent = prefs[Keys.THEME_ACCENT]?.let { raw ->
            when (raw) {
                "GLACIER_COBALT", "SAPPHIRE_BLUE" -> ThemeAccent.OBSIDIAN_ICE_BLUE
                "NORDIC_SLATE" -> ThemeAccent.NORDIC_SLATE_MIST
                "WARM_AMBER", "WARM_AMBER_SAND", "WARM_CLAY_SAND" -> ThemeAccent.WARM_ESPRESSO_HONEY
                "BOTANICAL_SAGE", "EMERALD_MINT" -> ThemeAccent.EUCALYPTUS_STONE
                "FOREST_MOSS" -> ThemeAccent.MATCHA_CREAM
                "MONOCHROME_MINIMAL" -> ThemeAccent.GRAPHITE_PURE_WHITE
                "SUNSET_CORAL", "CRIMSON_RED", "RED" -> ThemeAccent.TERRACOTTA_OAT
                "AMETHYST_DUSK", "TWILIGHT_LAVENDER" -> ThemeAccent.DUSK_VIOLET
                "OCEANIC_TEAL" -> ThemeAccent.DEEP_OCEAN_CYAN
                "ROSE_CHAMPAGNE" -> ThemeAccent.CHAMPAGNE_ROSE
                else -> runCatching { ThemeAccent.valueOf(raw) }.getOrNull() ?: ThemeAccent.OBSIDIAN_ICE_BLUE
            }
        } ?: ThemeAccent.OBSIDIAN_ICE_BLUE

        val resolvedBackdrop = prefs[Keys.OVERLAY_BACKDROP_STYLE]?.let { raw ->
            when (raw) {
                "RED_STOP_WASH", "CALMING_GREEN_WASH" -> OverlayBackdropStyle.FROSTED_PINE
                "DARK_BLUR" -> OverlayBackdropStyle.SOFT_DARK_DIM
                else -> runCatching { OverlayBackdropStyle.valueOf(raw) }.getOrNull() ?: OverlayBackdropStyle.SOFT_DARK_DIM
            }
        } ?: OverlayBackdropStyle.SOFT_DARK_DIM

        GuardSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            dailyRecreationalBudgetMinutes = prefs[Keys.DAILY_RECREATIONAL_BUDGET_MIN] ?: 90,
            defaultSessionSoftMinutes = prefs[Keys.DEFAULT_SOFT_MIN] ?: 20,
            defaultSessionHardMinutes = prefs[Keys.DEFAULT_HARD_MIN] ?: 30,
            cooldownMinutes = prefs[Keys.COOLDOWN_MIN] ?: 5,
            minPopupGapMinutes = (prefs[Keys.MIN_POPUP_GAP_MIN] ?: 15).coerceIn(5, 60),
            globalGuardPausedUntilMillis = prefs[Keys.GLOBAL_GUARD_PAUSED_UNTIL] ?: 0L,
            bedtimePausedForDateKey = prefs[Keys.BEDTIME_PAUSED_DATE_KEY] ?: "",
            reentryCooldownMinutes = (prefs[Keys.REENTRY_COOLDOWN_MIN] ?: 5).coerceIn(2, 30),
            eyeCareEnabled = prefs[Keys.EYE_CARE_ENABLED] ?: true,
            eyeRestTrackedAppsOnly = prefs[Keys.EYE_REST_TRACKED_ONLY] ?: true,
            intentionalLaunchEnabled = prefs[Keys.INTENTIONAL_LAUNCH_ENABLED] ?: false,
            bedtimeGuardEnabled = prefs[Keys.BEDTIME_GUARD_ENABLED] ?: false,
            bedtimeHour = prefs[Keys.BEDTIME_HOUR] ?: 23,
            bedtimeMinute = prefs[Keys.BEDTIME_MINUTE] ?: 0,
            strictStudyLockActive = prefs[Keys.STRICT_STUDY_LOCK_ACTIVE] ?: false,
            strictStudyEndsAtMillis = prefs[Keys.STRICT_STUDY_ENDS_AT] ?: 0L,
            monitorServiceEnabled = prefs[Keys.MONITOR_SERVICE_ENABLED] ?: true,

            overlayBackdropStyle = resolvedBackdrop,
            softRedTintWarningEnabled = prefs[Keys.SOFT_RED_TINT_ENABLED] ?: false,
            autoPauseMediaEnabled = prefs[Keys.AUTO_PAUSE_MEDIA_ENABLED] ?: true,
            flashRecallEnabled = prefs[Keys.FLASH_RECALL_ENABLED] ?: false,

            earGuardEnabled = prefs[Keys.EAR_GUARD_ENABLED] ?: true,
            safeVolumeCapPercent = (prefs[Keys.SAFE_VOLUME_CAP_PERCENT] ?: 60).coerceIn(40, 85),
            autoSafeVolumeEnabled = prefs[Keys.AUTO_SAFE_VOLUME_ENABLED] ?: false,
            strictVolumeLockEnabled = prefs[Keys.STRICT_VOLUME_LOCK_ENABLED] ?: false,
            applyCapToSpeaker = prefs[Keys.APPLY_CAP_TO_SPEAKER] ?: false,
            extremeEarGuardEnabled = prefs[Keys.EXTREME_EAR_GUARD_ENABLED] ?: false,
            forceEarRestCooldownEnabled = prefs[Keys.FORCE_EAR_REST_COOLDOWN_ENABLED] ?: false,
            earRestEndsAtMillis = prefs[Keys.EAR_REST_ENDS_AT] ?: 0L,
            dailyEarBudgetMinutes = prefs[Keys.DAILY_EAR_BUDGET_MIN] ?: 120,

            dailyDigestEnabled = prefs[Keys.DAILY_DIGEST_ENABLED] ?: true,
            dailyDigestHour = (prefs[Keys.DAILY_DIGEST_HOUR] ?: 21).coerceIn(0, 23),
            dailyDigestMinute = (prefs[Keys.DAILY_DIGEST_MINUTE] ?: 30).coerceIn(0, 59),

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

            pomodoroFocusMinutes = (prefs[Keys.POMO_FOCUS_MIN] ?: 25).coerceIn(1, 180),
            pomodoroShortBreakMinutes = (prefs[Keys.POMO_SHORT_BREAK_MIN] ?: 5).coerceIn(1, 60),
            pomodoroLongBreakMinutes = (prefs[Keys.POMO_LONG_BREAK_MIN] ?: 15).coerceIn(5, 90),
            pomodoroRoundsBeforeLongBreak = (prefs[Keys.POMO_ROUNDS_BEFORE_LONG] ?: 4).coerceIn(2, 8),
            pomodoroAutoStartBreaks = prefs[Keys.POMO_AUTO_START_BREAKS] ?: false,
            pomodoroAutoStartNextFocus = prefs[Keys.POMO_AUTO_START_NEXT_FOCUS] ?: false,
            pomodoroKeepBreaksLocked = prefs[Keys.POMO_KEEP_BREAKS_LOCKED] ?: false,
            pomodoroAutoDndEnabled = prefs[Keys.POMO_AUTO_DND] ?: false,
            pomodoroDeskAutoEnter = prefs[Keys.POMO_DESK_AUTO_ENTER] ?: false,
            pomodoroDeskAutoDim = prefs[Keys.POMO_DESK_AUTO_DIM] ?: true,
            totalUrgesDefeated = prefs[Keys.TOTAL_URGES_DEFEATED] ?: 0,

            adaptiveDetoxEnabled = prefs[Keys.ADAPTIVE_DETOX_ENABLED] ?: true,
            detoxTaperingPaused = prefs[Keys.DETOX_TAPERING_PAUSED] ?: false,
            detoxPaceName = prefs[Keys.DETOX_PACE_NAME] ?: "BALANCED",
            preOpenSpeedBumpEnabled = prefs[Keys.PRE_OPEN_SPEED_BUMP_ENABLED] ?: false,
            dailyOpenTrafficCapEnabled = prefs[Keys.DAILY_OPEN_TRAFFIC_CAP_ENABLED] ?: true,
            dopamineVeilEnabled = prefs[Keys.DOPAMINE_VEIL_ENABLED] ?: false,
            intentionTriggerCheckEnabled = prefs[Keys.INTENTION_TRIGGER_CHECK_ENABLED] ?: false,

            neuralWeightsJson = prefs[Keys.NEURAL_WEIGHTS_JSON] ?: "",
            habitAnchorGateEnabled = prefs[Keys.HABIT_ANCHOR_GATE_ENABLED] ?: false,
            aiGeminiModel = prefs[Keys.AI_GEMINI_MODEL]?.takeIf { it.isNotBlank() } ?: "gemini-3.8-flash",
            aiShareFocusContext = prefs[Keys.AI_SHARE_FOCUS_CONTEXT] ?: false,
            soundscapeVolumePercent = (prefs[Keys.SOUNDSCAPE_VOLUME_PERCENT] ?: 40).coerceIn(5, 50),

            dailyStudyGoalMinutes = (prefs[Keys.DAILY_STUDY_GOAL_MIN] ?: 60).coerceIn(15, 480),
            streakFreezeUsedWeekKey = prefs[Keys.STREAK_FREEZE_WEEK_KEY] ?: "",

            activeSmartMode = prefs[Keys.ACTIVE_SMART_MODE]
                ?.let { runCatching { SmartModePreset.valueOf(it) }.getOrNull() }
                ?: SmartModePreset.NONE,
            soundscapeMode = prefs[Keys.SOUNDSCAPE_MODE]
                ?.let { runCatching { SoundscapeMode.valueOf(it) }.getOrNull() }
                ?: SoundscapeMode.OFF,
            darkThemeEnabled = resolvedSurfaceMode != SurfaceMode.LIGHT,
            surfaceMode = resolvedSurfaceMode,
            themeAccent = resolvedAccent,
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

    suspend fun setDailyStudyGoalMinutes(minutes: Int) {
        context.focusGuardDataStore.edit {
            it[Keys.DAILY_STUDY_GOAL_MIN] = minutes.coerceIn(15, 480)
        }
    }

    suspend fun setEyeCareEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.EYE_CARE_ENABLED] = enabled }
    }

    suspend fun setEyeRestTrackedAppsOnly(trackedOnly: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.EYE_REST_TRACKED_ONLY] = trackedOnly }
    }

    suspend fun setOverlayBackdropStyle(style: OverlayBackdropStyle) {
        context.focusGuardDataStore.edit { it[Keys.OVERLAY_BACKDROP_STYLE] = style.name }
    }

    suspend fun setSoftRedTintWarningEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.SOFT_RED_TINT_ENABLED] = enabled }
    }

    suspend fun setAutoPauseMediaEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.AUTO_PAUSE_MEDIA_ENABLED] = enabled }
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
            it[Keys.SAFE_VOLUME_CAP_PERCENT] = percent.coerceIn(40, 85)
        }
    }

    suspend fun setAutoSafeVolumeEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.AUTO_SAFE_VOLUME_ENABLED] = enabled }
    }

    suspend fun setStrictVolumeLockEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.STRICT_VOLUME_LOCK_ENABLED] = enabled }
    }

    suspend fun setApplyCapToSpeaker(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.APPLY_CAP_TO_SPEAKER] = enabled }
    }

    suspend fun setReentryCooldownMinutes(minutes: Int) {
        context.focusGuardDataStore.edit {
            it[Keys.REENTRY_COOLDOWN_MIN] = minutes.coerceIn(2, 30)
        }
    }

    suspend fun setFlashRecallEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.FLASH_RECALL_ENABLED] = enabled }
    }

    suspend fun setDailyDigest(enabled: Boolean, hour: Int = 21, minute: Int = 30) {
        context.focusGuardDataStore.edit {
            it[Keys.DAILY_DIGEST_ENABLED] = enabled
            it[Keys.DAILY_DIGEST_HOUR] = hour.coerceIn(0, 23)
            it[Keys.DAILY_DIGEST_MINUTE] = minute.coerceIn(0, 59)
        }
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
        context.focusGuardDataStore.edit {
            it[Keys.DARK_THEME_ENABLED] = enabled
            it[Keys.SURFACE_MODE] = if (enabled) SurfaceMode.DARK.name else SurfaceMode.LIGHT.name
        }
    }

    suspend fun setSurfaceMode(mode: SurfaceMode) {
        context.focusGuardDataStore.edit {
            it[Keys.SURFACE_MODE] = mode.name
            it[Keys.DARK_THEME_ENABLED] = mode != SurfaceMode.LIGHT
        }
    }

    suspend fun setThemeAccent(accent: ThemeAccent) {
        context.focusGuardDataStore.edit { it[Keys.THEME_ACCENT] = accent.name }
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

    suspend fun setPomodoroConfig(
        focusMinutes: Int,
        shortBreakMinutes: Int,
        longBreakMinutes: Int,
        roundsBeforeLongBreak: Int
    ) {
        context.focusGuardDataStore.edit {
            it[Keys.POMO_FOCUS_MIN] = focusMinutes.coerceIn(1, 180)
            it[Keys.POMO_SHORT_BREAK_MIN] = shortBreakMinutes.coerceIn(1, 60)
            it[Keys.POMO_LONG_BREAK_MIN] = longBreakMinutes.coerceIn(5, 90)
            it[Keys.POMO_ROUNDS_BEFORE_LONG] = roundsBeforeLongBreak.coerceIn(2, 8)
        }
    }

    suspend fun setPomodoroAutoStartBreaks(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.POMO_AUTO_START_BREAKS] = enabled }
    }

    suspend fun setPomodoroAutoStartNextFocus(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.POMO_AUTO_START_NEXT_FOCUS] = enabled }
    }

    suspend fun setPomodoroKeepBreaksLocked(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.POMO_KEEP_BREAKS_LOCKED] = enabled }
    }

    suspend fun setPomodoroAutoDndEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.POMO_AUTO_DND] = enabled }
    }

    suspend fun setPomodoroDeskAutoEnter(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.POMO_DESK_AUTO_ENTER] = enabled }
    }

    suspend fun setPomodoroDeskAutoDim(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.POMO_DESK_AUTO_DIM] = enabled }
    }

    suspend fun incrementTotalUrgesDefeated() {
        context.focusGuardDataStore.edit { prefs ->
            prefs[Keys.TOTAL_URGES_DEFEATED] = (prefs[Keys.TOTAL_URGES_DEFEATED] ?: 0) + 1
        }
    }

    suspend fun setAdaptiveDetoxEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.ADAPTIVE_DETOX_ENABLED] = enabled }
    }

    suspend fun setDetoxTaperingPaused(paused: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.DETOX_TAPERING_PAUSED] = paused }
    }

    suspend fun setDetoxPaceName(paceName: String) {
        context.focusGuardDataStore.edit { it[Keys.DETOX_PACE_NAME] = paceName }
    }

    suspend fun setPreOpenSpeedBumpEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.PRE_OPEN_SPEED_BUMP_ENABLED] = enabled }
    }

    suspend fun setDailyOpenTrafficCapEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.DAILY_OPEN_TRAFFIC_CAP_ENABLED] = enabled }
    }

    suspend fun setDopamineVeilEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.DOPAMINE_VEIL_ENABLED] = enabled }
    }

    suspend fun setIntentionTriggerCheckEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.INTENTION_TRIGGER_CHECK_ENABLED] = enabled }
    }

    suspend fun setNeuralWeightsJson(json: String) {
        context.focusGuardDataStore.edit { it[Keys.NEURAL_WEIGHTS_JSON] = json }
    }

    suspend fun setHabitAnchorGateEnabled(enabled: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.HABIT_ANCHOR_GATE_ENABLED] = enabled }
    }

    suspend fun setAiGeminiModel(model: String) {
        context.focusGuardDataStore.edit {
            it[Keys.AI_GEMINI_MODEL] = model.trim().ifBlank { "gemini-3.8-flash" }
        }
    }

    suspend fun setAiShareFocusContext(share: Boolean) {
        context.focusGuardDataStore.edit { it[Keys.AI_SHARE_FOCUS_CONTEXT] = share }
    }

    suspend fun setSoundscapeVolumePercent(percent: Int) {
        context.focusGuardDataStore.edit { it[Keys.SOUNDSCAPE_VOLUME_PERCENT] = percent.coerceIn(5, 50) }
    }

    suspend fun setMinPopupGapMinutes(minutes: Int) {
        context.focusGuardDataStore.edit { it[Keys.MIN_POPUP_GAP_MIN] = minutes.coerceIn(5, 60) }
    }

    suspend fun setGlobalGuardPausedUntil(untilMillis: Long) {
        context.focusGuardDataStore.edit { it[Keys.GLOBAL_GUARD_PAUSED_UNTIL] = untilMillis.coerceAtLeast(0L) }
    }

    suspend fun setBedtimePausedForDateKey(dateKey: String) {
        context.focusGuardDataStore.edit { it[Keys.BEDTIME_PAUSED_DATE_KEY] = dateKey }
    }

    suspend fun setActiveSmartMode(mode: SmartModePreset) {
        context.focusGuardDataStore.edit { it[Keys.ACTIVE_SMART_MODE] = mode.name }
    }

    suspend fun setSoundscapeMode(mode: SoundscapeMode) {
        context.focusGuardDataStore.edit { it[Keys.SOUNDSCAPE_MODE] = mode.name }
    }

    suspend fun recordStudyStreak(
        todayKey: String,
        yesterdayKey: String,
        twoDaysAgoKey: String = "",
        currentWeekKey: String = ""
    ) {
        context.focusGuardDataStore.edit { prefs ->
            val last = prefs[Keys.LAST_STUDY_DATE_KEY] ?: ""
            if (last == todayKey) return@edit
            val existingStreak = prefs[Keys.CURRENT_STREAK_DAYS] ?: 0
            val freezeUsedWeek = prefs[Keys.STREAK_FREEZE_WEEK_KEY] ?: ""
            val canUseFreeze = currentWeekKey.isNotBlank() &&
                freezeUsedWeek != currentWeekKey &&
                twoDaysAgoKey.isNotBlank() &&
                last == twoDaysAgoKey &&
                existingStreak > 0

            val nextStreak = when {
                last == yesterdayKey -> existingStreak + 1
                canUseFreeze -> {
                    prefs[Keys.STREAK_FREEZE_WEEK_KEY] = currentWeekKey
                    existingStreak + 1
                }
                else -> 1
            }
            val longest = maxOf(prefs[Keys.LONGEST_STREAK_DAYS] ?: 0, nextStreak)
            prefs[Keys.LAST_STUDY_DATE_KEY] = todayKey
            prefs[Keys.CURRENT_STREAK_DAYS] = nextStreak
            prefs[Keys.LONGEST_STREAK_DAYS] = longest
        }
    }
}
