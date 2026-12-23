package com.focusguard.app.domain.ear

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeGuardPolicyTest {

    @Test
    fun selfClampSuppressesCallbacksFor1000ms() {
        val policy = VolumeGuardPolicy()
        policy.recordSelfClamp(clampedIndex = 9, elapsedMs = 1_000L)

        assertTrue(policy.shouldIgnoreVolumeCallback(elapsedMs = 1_100L))
        assertTrue(policy.shouldIgnoreVolumeCallback(elapsedMs = 1_999L))
        assertFalse(policy.shouldIgnoreVolumeCallback(elapsedMs = 2_000L))
    }

    @Test
    fun toastRateLimiterAllowsOnePer60Seconds() {
        val policy = VolumeGuardPolicy()
        assertTrue(policy.shouldShowCapToast(elapsedMs = 10_000L))
        assertFalse(policy.shouldShowCapToast(elapsedMs = 15_000L))
        assertFalse(policy.shouldShowCapToast(elapsedMs = 69_999L))
        assertTrue(policy.shouldShowCapToast(elapsedMs = 70_000L))
    }

    @Test
    fun disconnectedRoutingReturnsFalseForSpeakerAndEarpiece() {
        val earpiece = 1
        val speaker = 2
        val btA2dp = 8
        val headphoneSet = setOf(3, 4, 7, 8, 26)

        // Active media routed to built-in speaker even though BT device exists in output list
        assertFalse(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(speaker),
                allOutputDeviceTypes = listOf(speaker, btA2dp),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker,
                earpieceType = earpiece
            )
        )

        // Active media routed to built-in earpiece
        assertFalse(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(earpiece),
                allOutputDeviceTypes = listOf(earpiece, btA2dp),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker,
                earpieceType = earpiece
            )
        )

        // Generic USB device (not in headphoneSet) must never trigger Ear Cap
        assertFalse(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(11),
                allOutputDeviceTypes = listOf(11),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker,
                earpieceType = earpiece
            )
        )

        // Active media routed to Bluetooth A2DP headphones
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
