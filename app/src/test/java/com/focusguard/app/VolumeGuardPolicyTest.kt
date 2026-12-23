package com.focusguard.app.domain.ear

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeGuardPolicyTest {

    @Test
    fun selfClampSuppressesCallbacksFor600ms() {
        val policy = VolumeGuardPolicy(selfClampSuppressMs = 600L, toastRateLimitMs = 5_000L)
        policy.recordSelfClamp(clampedIndex = 9, elapsedMs = 1_000L)

        assertTrue(policy.shouldIgnoreVolumeCallback(elapsedMs = 1_100L))
        assertTrue(policy.shouldIgnoreVolumeCallback(elapsedMs = 1_599L))
        assertFalse(policy.shouldIgnoreVolumeCallback(elapsedMs = 1_600L))
    }

    @Test
    fun toastRateLimiterAllowsOnePer5Seconds() {
        val policy = VolumeGuardPolicy(selfClampSuppressMs = 600L, toastRateLimitMs = 5_000L)
        assertTrue(policy.shouldShowCapToast(elapsedMs = 10_000L))
        assertFalse(policy.shouldShowCapToast(elapsedMs = 12_000L))
        assertFalse(policy.shouldShowCapToast(elapsedMs = 14_999L))
        assertTrue(policy.shouldShowCapToast(elapsedMs = 15_000L))
    }

    @Test
    fun disconnectedRoutingReturnsFalseWhenMediaUsesSpeaker() {
        val speaker = 2
        val btA2dp = 8
        val headphoneSet = setOf(3, 4, 7, 8, 22, 26)

        // Active media routed to built-in speaker even though BT device exists in output list
        assertFalse(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(speaker),
                allOutputDeviceTypes = listOf(speaker, btA2dp),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker
            )
        )

        // Active media routed to Bluetooth A2DP headphones
        assertTrue(
            VolumeGuardPolicy.isHeadphoneAudioRouted(
                activeMediaDeviceTypes = listOf(btA2dp),
                allOutputDeviceTypes = listOf(speaker, btA2dp),
                headphoneTypeSet = headphoneSet,
                speakerType = speaker
            )
        )
    }
}
