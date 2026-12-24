package com.focusguard.app.domain.ear

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeGuardPolicyTest {

    @Test
    fun selfClampSuppressesCallbacksFor700ms() {
        val policy = VolumeGuardPolicy()
        policy.recordSelfClamp(clampedIndex = 9, elapsedMs = 1_000L)

        assertTrue(policy.shouldIgnoreVolumeCallback(elapsedMs = 1_100L))
        assertTrue(policy.shouldIgnoreVolumeCallback(elapsedMs = 1_699L))
        assertFalse(policy.shouldIgnoreVolumeCallback(elapsedMs = 1_700L))
    }

    @Test
    fun toastRateLimiterAllowsOnePer45Seconds() {
        val policy = VolumeGuardPolicy()
        assertTrue(policy.shouldShowCapToast(elapsedMs = 10_000L))
        assertFalse(policy.shouldShowCapToast(elapsedMs = 15_000L))
        assertFalse(policy.shouldShowCapToast(elapsedMs = 54_999L))
        assertTrue(policy.shouldShowCapToast(elapsedMs = 55_000L))
    }

    @Test
    fun shouldClampNowWorksForHeadphonesAndSpeakerWithCallSafeAbort() {
        // Headphones connected, speaker cap OFF -> clamp
        assertTrue(VolumeCeilingMath.shouldClampNow(limiterEnabled = true, isHeadphonesConnected = true, applyCapToSpeaker = false, isCallActive = false))
        // Speaker only, speaker cap OFF -> do NOT clamp
        assertFalse(VolumeCeilingMath.shouldClampNow(limiterEnabled = true, isHeadphonesConnected = false, applyCapToSpeaker = false, isCallActive = false))
        // Speaker only, speaker cap ON -> clamp!
        assertTrue(VolumeCeilingMath.shouldClampNow(limiterEnabled = true, isHeadphonesConnected = false, applyCapToSpeaker = true, isCallActive = false))
        // Active call -> NEVER clamp even if both headphones & speaker cap ON
        assertFalse(VolumeCeilingMath.shouldClampNow(limiterEnabled = true, isHeadphonesConnected = true, applyCapToSpeaker = true, isCallActive = true))
        // Strict Volume-Up intercept works on speaker when applyCapToSpeaker = true
        assertTrue(
            VolumeCeilingMath.shouldInterceptVolumeUpKey(
                currentVolumeIndex = 9,
                maxStreamVolume = 15,
                capPercent = 60,
                isHeadphonesConnected = false,
                strictVolumeLockEnabled = true,
                autoSafeVolumeEnabled = true,
                isCallActive = false,
                applyCapToSpeaker = true
            )
        )
    }

    @Test
    fun disconnectedRoutingReturnsFalseForSpeakerAndEarpiece() {
        val earpiece = 1
        val speaker = 2
        val btA2dp = 8
        val headphoneSet = setOf(3, 4, 7, 8, 26)

        assertFalse(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(speaker),
                allOutputDeviceTypes = listOf(speaker, btA2dp),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker,
                earpieceType = earpiece
            )
        )
        assertFalse(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(earpiece),
                allOutputDeviceTypes = listOf(earpiece, btA2dp),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker,
                earpieceType = earpiece
            )
        )
        assertFalse(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(11),
                allOutputDeviceTypes = listOf(11),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker,
                earpieceType = earpiece
            )
        )
        assertTrue(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(btA2dp),
                allOutputDeviceTypes = listOf(speaker, btA2dp),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker,
                earpieceType = earpiece
            )
        )
    }
}
