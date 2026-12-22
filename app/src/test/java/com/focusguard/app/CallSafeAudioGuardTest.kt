package com.focusguard.app

import com.focusguard.app.core.ear.CallSafeAudioGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallSafeAudioGuardTest {

    @Test
    fun allowsMediaPauseOnlyWhenNoCallOrVoiceActive() {
        assertTrue(CallSafeAudioGuard.isSafeToPauseMedia(CallSafeAudioGuard.MODE_NORMAL, emptyList()))
        assertTrue(
            CallSafeAudioGuard.isSafeToPauseMedia(
                CallSafeAudioGuard.MODE_NORMAL,
                listOf(CallSafeAudioGuard.USAGE_MEDIA)
            )
        )
    }

    @Test
    fun blocksAudioActionDuringEveryCallMode() {
        listOf(
            CallSafeAudioGuard.MODE_IN_CALL,
            CallSafeAudioGuard.MODE_IN_COMMUNICATION,
            CallSafeAudioGuard.MODE_RINGTONE,
            CallSafeAudioGuard.MODE_CALL_SCREENING
        ).forEach { mode ->
            assertTrue("Expected call mode $mode to block", CallSafeAudioGuard.isCallOrVoiceActive(mode, emptyList()))
            assertFalse("Expected call mode $mode to forbid pause", CallSafeAudioGuard.isSafeToPauseMedia(mode, emptyList()))
        }
    }

    @Test
    fun blocksAudioActionWhenVoiceOrRingtoneUsagePresent() {
        listOf(
            CallSafeAudioGuard.USAGE_VOICE_COMMUNICATION,
            CallSafeAudioGuard.USAGE_VOICE_COMMUNICATION_SIGNALLING,
            CallSafeAudioGuard.USAGE_NOTIFICATION_RINGTONE
        ).forEach { usage ->
            assertTrue(
                "Expected usage $usage to block",
                CallSafeAudioGuard.isCallOrVoiceActive(CallSafeAudioGuard.MODE_NORMAL, listOf(CallSafeAudioGuard.USAGE_MEDIA, usage))
            )
        }
    }
}
