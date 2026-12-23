package com.focusguard.app.domain.monitor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundAppCoordinatorTest {

    @Test
    fun exitGraceWindowSuppressesDuplicateTriggersFor4Seconds() {
        val coord = ForegroundAppCoordinator()
        coord.onForegroundDetected("com.instagram.android", elapsedMs = 1_000L, fromAccessibility = true, accessibilityActive = true)
        coord.beginExit("com.instagram.android", elapsedMs = 2_000L, graceMs = 4_000L)

        // Within 4s grace window: completely suppressed
        assertTrue(coord.isSuppressedDuringExit("com.instagram.android", elapsedMs = 2_500L))
        assertTrue(coord.isSuppressedDuringExit("com.instagram.android", elapsedMs = 5_999L))
        assertFalse(coord.shouldAllowOverlayTrigger("com.instagram.android", elapsedMs = 3_000L))

        // After 4s grace expires: unlocked
        assertFalse(coord.isSuppressedDuringExit("com.instagram.android", elapsedMs = 6_000L))
        assertTrue(coord.shouldAllowOverlayTrigger("com.instagram.android", elapsedMs = 6_100L))
    }

    @Test
    fun overlayTriggerDebouncePreventsDoubleFireWithin1500ms() {
        val coord = ForegroundAppCoordinator()
        assertTrue(coord.shouldAllowOverlayTrigger("com.twitter.android", elapsedMs = 10_000L))
        assertFalse(coord.shouldAllowOverlayTrigger("com.twitter.android", elapsedMs = 10_800L))
        assertTrue(coord.shouldAllowOverlayTrigger("com.twitter.android", elapsedMs = 11_600L))
    }

    @Test
    fun smartReopenRequiresGenuineAwayFor1500ms() {
        val coord = ForegroundAppCoordinator()
        coord.onForegroundDetected("com.instagram.android", elapsedMs = 1_000L, fromAccessibility = true, accessibilityActive = true)
        // Briefly flash launcher for 500ms
        coord.onForegroundDetected("com.launcher", elapsedMs = 2_000L, fromAccessibility = true, accessibilityActive = true)
        assertFalse(coord.isConfirmedReopen("com.instagram.android", elapsedMs = 2_500L))
        // Stay away for 2s total
        assertTrue(coord.isConfirmedReopen("com.instagram.android", elapsedMs = 3_600L))
    }

    @Test
    fun pollingSuppressedWhenAccessibilityActive() {
        val coord = ForegroundAppCoordinator()
        assertFalse(coord.shouldPollingTriggerInterventions(accessibilityActive = true))
        assertTrue(coord.shouldPollingTriggerInterventions(accessibilityActive = false))
    }
}
