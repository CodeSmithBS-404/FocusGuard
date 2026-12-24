package com.focusguard.app.domain.ear

enum class VolumeZone(val label: String) {
    SAFE("Safe"),
    CAUTION("Caution"),
    DANGER("Danger")
}

sealed interface EarAction {
    data object None : EarAction
    data class HighVolumeWarning(val volumePercent: Int, val dangerSeconds: Long) : EarAction
    data class EarRestBreakAlert(val continuousMinutes: Int) : EarAction
    data class ForceEarCooldownCutoff(val reason: String, val cooldownMinutes: Int = 10) : EarAction
}

data class EarTickResult(
    val zone: VolumeZone,
    val safeDeltaSec: Long,
    val cautionDeltaSec: Long,
    val dangerDeltaSec: Long,
    val continuousListeningSec: Long,
    val action: EarAction
)

/**
 * Pure-Kotlin WHO 60/60 Rule ear safety engine.
 * - Safe (<=60%): normal counter, gentle Ear Rest Break after 60 continuous minutes.
 * - Caution (61-79%): weighted exposure counter (1.25x toward rest break) + amber zone.
 * - Danger (>=80%): High Volume Warning after 3 continuous minutes (or instant in Extreme Ear Guard).
 */
class EarSafetyEngine {

    private var continuousListeningSec: Double = 0.0
    private var continuousDangerSec: Long = 0L
    private var quietSinceMillis: Long = 0L
    private var restBreakAlerted: Boolean = false
    private var highVolumeAlerted: Boolean = false

    fun classifyVolume(volumePercent: Int): VolumeZone = when {
        volumePercent <= 60 -> VolumeZone.SAFE
        volumePercent <= 79 -> VolumeZone.CAUTION
        else -> VolumeZone.DANGER
    }

    fun onAudioTick(
        nowMillis: Long,
        deltaSeconds: Long,
        headphonesConnected: Boolean,
        isAudioPlaying: Boolean,
        volumePercent: Int,
        extremeEarGuardEnabled: Boolean,
        forceCooldownEnabled: Boolean
    ): EarTickResult {
        if (!headphonesConnected || !isAudioPlaying) {
            if (quietSinceMillis == 0L) {
                quietSinceMillis = nowMillis
            } else if ((nowMillis - quietSinceMillis) >= REST_RESET_MILLIS) {
                continuousListeningSec = 0.0
                continuousDangerSec = 0L
                restBreakAlerted = false
                highVolumeAlerted = false
            }
            if (volumePercent < 80) {
                continuousDangerSec = 0L
                highVolumeAlerted = false
            }
            return EarTickResult(
                zone = classifyVolume(volumePercent),
                safeDeltaSec = 0L,
                cautionDeltaSec = 0L,
                dangerDeltaSec = 0L,
                continuousListeningSec = continuousListeningSec.toLong(),
                action = EarAction.None
            )
        }

        quietSinceMillis = 0L
        val safeDelta = deltaSeconds.coerceAtLeast(0L)
        val zone = classifyVolume(volumePercent)

        val (sSec, cSec, dSec) = when (zone) {
            VolumeZone.SAFE -> {
                continuousListeningSec += safeDelta
                continuousDangerSec = 0L
                highVolumeAlerted = false
                Triple(safeDelta, 0L, 0L)
            }

            VolumeZone.CAUTION -> {
                continuousListeningSec += safeDelta * 1.25
                continuousDangerSec = 0L
                highVolumeAlerted = false
                Triple(0L, safeDelta, 0L)
            }

            VolumeZone.DANGER -> {
                continuousListeningSec += safeDelta * 1.75
                continuousDangerSec += safeDelta
                Triple(0L, 0L, safeDelta)
            }
        }

        val currentContinuousSec = continuousListeningSec.toLong()
        val action: EarAction = when {
            zone == VolumeZone.DANGER &&
                (extremeEarGuardEnabled || continuousDangerSec >= DANGER_WARNING_SECONDS) &&
                !highVolumeAlerted -> {
                highVolumeAlerted = true
                if (forceCooldownEnabled && extremeEarGuardEnabled) {
                    EarAction.ForceEarCooldownCutoff(
                        reason = "Volume hit $volumePercent% (Danger Zone). 10-minute ear protection active.",
                        cooldownMinutes = 10
                    )
                } else {
                    EarAction.HighVolumeWarning(volumePercent, continuousDangerSec)
                }
            }

            currentContinuousSec >= CONTINUOUS_LIMIT_SECONDS && !restBreakAlerted -> {
                restBreakAlerted = true
                if (forceCooldownEnabled) {
                    EarAction.ForceEarCooldownCutoff(
                        reason = "60 minutes of continuous headphone use reached. Take a 10-minute quiet ear break.",
                        cooldownMinutes = 10
                    )
                } else {
                    EarAction.EarRestBreakAlert((currentContinuousSec / 60L).toInt())
                }
            }

            else -> EarAction.None
        }

        return EarTickResult(
            zone = zone,
            safeDeltaSec = sSec,
            cautionDeltaSec = cSec,
            dangerDeltaSec = dSec,
            continuousListeningSec = currentContinuousSec,
            action = action
        )
    }

    fun getContinuousMinutes(): Int = (continuousListeningSec / 60.0).toInt()

    fun resetSession() {
        continuousListeningSec = 0.0
        continuousDangerSec = 0L
        quietSinceMillis = 0L
        restBreakAlerted = false
        highVolumeAlerted = false
    }

    companion object {
        const val CONTINUOUS_LIMIT_SECONDS = 60 * 60L // 60 minutes (WHO 60/60 rule)
        const val DANGER_WARNING_SECONDS = 3 * 60L    // 3 minutes at >= 80%
        const val REST_RESET_MILLIS = 10 * 60_000L    // 10-minute quiet reset

        fun computeEarHealthScore(
            safeSeconds: Long,
            cautionSeconds: Long,
            dangerSeconds: Long,
            dailyBudgetMinutes: Int = 120
        ): Int {
            val totalMin = ((safeSeconds + cautionSeconds + dangerSeconds) / 60L).toInt()
            if (totalMin <= 60 && cautionSeconds <= 0L && dangerSeconds <= 0L) return 100
            val dangerMin = (dangerSeconds / 60L).toInt()
            val cautionMin = (cautionSeconds / 60L).toInt()
            val safeBudget = dailyBudgetMinutes.coerceAtLeast(60)
            val overBudgetPenalty = ((totalMin - safeBudget).coerceAtLeast(0) * 0.4f).toInt()
            val cautionPenalty = (cautionMin / 5).coerceAtMost(20)
            val dangerPenalty = (dangerMin * 3).coerceAtMost(50)
            return (100 - overBudgetPenalty - cautionPenalty - dangerPenalty).coerceIn(15, 100)
        }
    }
}

/**
 * Pure-Kotlin smooth Screen & Ear Health score calculator (never falsely slams to 0/100).
 */
object HealthScoreCalculator {
    const val MIN_SCORE_FLOOR = 15

    fun computeScreenHealthScore(
        trackedDistractionMinutes: Int,
        dailyBudgetMinutes: Int,
        studyMinutesToday: Int
    ): Int {
        val safeDistraction = trackedDistractionMinutes.coerceAtLeast(0)
        if (safeDistraction == 0) return 100
        val safeBudget = dailyBudgetMinutes.coerceAtLeast(30)
        val ratio = safeDistraction.toFloat() / safeBudget.toFloat()
        val budgetPenalty = when {
            ratio <= 0.5f -> (ratio * 12f).toInt()
            ratio <= 1.0f -> (6f + (ratio - 0.5f) * 32f).toInt()
            else -> (22f + (ratio - 1.0f) * 35f).toInt().coerceAtMost(75)
        }
        val studyBonus = (studyMinutesToday.coerceAtLeast(0) / 10).coerceAtMost(15)
        return (100 - budgetPenalty + studyBonus).coerceIn(MIN_SCORE_FLOOR, 100)
    }

    fun computeEarHealthScore(
        safeSeconds: Long,
        cautionSeconds: Long,
        dangerSeconds: Long,
        dailyBudgetMinutes: Int = 120
    ): Int = EarSafetyEngine.computeEarHealthScore(
        safeSeconds = safeSeconds,
        cautionSeconds = cautionSeconds,
        dangerSeconds = dangerSeconds,
        dailyBudgetMinutes = dailyBudgetMinutes
    )
}

/**
 * Pure-Kotlin exact integer ceiling calculation for safe volume limiting.
 * Prevents rounding bugs across 15-step, 25-step, and 100-step Bluetooth/wired streams.
 */
object VolumeCeilingMath {
    fun maxAllowedIndex(maxStreamVolume: Int, capPercent: Int): Int {
        val safeMax = maxStreamVolume.coerceAtLeast(1)
        val safeCap = capPercent.coerceIn(10, 100)
        return kotlin.math.floor(safeMax * (safeCap / 100f)).toInt().coerceIn(1, safeMax)
    }

    /**
     * Single source of truth used by BOTH UsageMonitorService and FocusAccessibilityService.
     */
    fun shouldClampNow(
        limiterEnabled: Boolean,
        isHeadphonesConnected: Boolean,
        applyCapToSpeaker: Boolean,
        isCallActive: Boolean
    ): Boolean {
        if (isCallActive || !limiterEnabled) return false
        return applyCapToSpeaker || isHeadphonesConnected
    }

    fun shouldClamp(
        currentVolumeIndex: Int,
        maxStreamVolume: Int,
        capPercent: Int,
        isHeadphonesConnected: Boolean,
        applyCapToSpeaker: Boolean,
        autoSafeVolumeEnabled: Boolean,
        isCallActive: Boolean
    ): Boolean {
        if (!shouldClampNow(autoSafeVolumeEnabled, isHeadphonesConnected, applyCapToSpeaker, isCallActive)) {
            return false
        }
        return currentVolumeIndex > maxAllowedIndex(maxStreamVolume, capPercent)
    }

    fun shouldInterceptVolumeUpKey(
        currentVolumeIndex: Int,
        maxStreamVolume: Int,
        capPercent: Int,
        isHeadphonesConnected: Boolean,
        strictVolumeLockEnabled: Boolean,
        autoSafeVolumeEnabled: Boolean,
        isCallActive: Boolean,
        applyCapToSpeaker: Boolean = false
    ): Boolean {
        if (!strictVolumeLockEnabled) return false
        if (!shouldClampNow(autoSafeVolumeEnabled, isHeadphonesConnected, applyCapToSpeaker, isCallActive)) {
            return false
        }
        return currentVolumeIndex >= maxAllowedIndex(maxStreamVolume, capPercent)
    }
}

/**
 * Pure-Kotlin state guard eliminating self-triggering volume clamp/toast loops
 * and false-positive enforcement when audio routes to speaker/earpiece.
 */
class VolumeGuardPolicy(
    private val selfClampSuppressMs: Long = SELF_CLAMP_SUPPRESS_MS,
    private val toastRateLimitMs: Long = TOAST_RATE_LIMIT_MS
) {
    @Volatile
    private var lastSelfClampElapsedMs: Long = -120_000L
    @Volatile
    private var lastClampedIndex: Int = -1
    @Volatile
    private var lastToastElapsedMs: Long = -120_000L

    fun recordSelfClamp(clampedIndex: Int, elapsedMs: Long) {
        lastClampedIndex = clampedIndex
        lastSelfClampElapsedMs = elapsedMs
    }

    fun shouldIgnoreVolumeCallback(elapsedMs: Long): Boolean {
        return lastSelfClampElapsedMs >= 0L && (elapsedMs - lastSelfClampElapsedMs) < selfClampSuppressMs
    }

    fun lastClampedVolumeIndex(): Int = lastClampedIndex

    fun shouldShowCapToast(elapsedMs: Long): Boolean {
        if (lastToastElapsedMs >= 0L && (elapsedMs - lastToastElapsedMs) < toastRateLimitMs) {
            return false
        }
        lastToastElapsedMs = elapsedMs
        return true
    }

    fun resetDisconnectState() {
        lastSelfClampElapsedMs = -120_000L
        lastClampedIndex = -1
    }

    companion object {
        const val SELF_CLAMP_SUPPRESS_MS = 700L
        const val TOAST_RATE_LIMIT_MS = 45_000L

        /**
         * Strict active headphone check:
         * On API 33+, if activeMediaDeviceTypes contains BUILTIN_SPEAKER or BUILTIN_EARPIECE,
         * returns false IMMEDIATELY (even if Bluetooth radio or a smartwatch is connected).
         */
        fun isHeadphoneAudioRouted(
            activeMediaDeviceTypes: List<Int>,
            allOutputDeviceTypes: List<Int>,
            headphoneTypeSet: Set<Int>,
            speakerType: Int,
            earpieceType: Int = 1
        ): Boolean {
            if (activeMediaDeviceTypes.isNotEmpty()) {
                val activeHasHeadphone = activeMediaDeviceTypes.any { it in headphoneTypeSet }
                if (activeHasHeadphone) return true
                if (speakerType in activeMediaDeviceTypes || earpieceType in activeMediaDeviceTypes) return false
                return false
            }
            return allOutputDeviceTypes.any { it in headphoneTypeSet }
        }
    }
}

