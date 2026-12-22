package com.focusguard.app.core.ear

/**
 * Pure-Kotlin Call-Safe Audio Guard.
 * Strictly ensures FocusGuard NEVER pauses, ducks, or modifies audio while a cellular
 * or VoIP call / ringtone / call-screening session is active.
 */
object CallSafeAudioGuard {

    // Mirror android.media.AudioManager constants so unit tests run cleanly on JVM without Robolectric
    const val MODE_NORMAL = 0
    const val MODE_RINGTONE = 1
    const val MODE_IN_CALL = 2
    const val MODE_IN_COMMUNICATION = 3
    const val MODE_CALL_SCREENING = 4

    // Mirror android.media.AudioAttributes usage constants
    const val USAGE_MEDIA = 1
    const val USAGE_VOICE_COMMUNICATION = 2
    const val USAGE_VOICE_COMMUNICATION_SIGNALLING = 3
    const val USAGE_NOTIFICATION_RINGTONE = 6

    private val blockedCallModes = setOf(
        MODE_RINGTONE,
        MODE_IN_CALL,
        MODE_IN_COMMUNICATION,
        MODE_CALL_SCREENING
    )

    private val blockedVoiceUsages = setOf(
        USAGE_VOICE_COMMUNICATION,
        USAGE_VOICE_COMMUNICATION_SIGNALLING,
        USAGE_NOTIFICATION_RINGTONE
    )

    /**
     * Returns true if ANY call, ringtone, VoIP communication, or call-screening signal is active.
     * When true, ALL audio focus requests and volume adjustments MUST abort immediately.
     */
    fun isCallOrVoiceActive(
        audioMode: Int,
        activePlaybackUsages: Collection<Int>
    ): Boolean {
        if (audioMode in blockedCallModes) return true
        return activePlaybackUsages.any { it in blockedVoiceUsages }
    }

    /**
     * Safe gate: returns true strictly when no call/voice/ringtone is active.
     */
    fun isSafeToPauseMedia(
        audioMode: Int,
        activePlaybackUsages: Collection<Int>
    ): Boolean = !isCallOrVoiceActive(audioMode, activePlaybackUsages)
}
