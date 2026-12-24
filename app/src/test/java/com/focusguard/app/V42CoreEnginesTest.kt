package com.focusguard.app

import com.focusguard.app.domain.neural.InterventionStrategy
import com.focusguard.app.domain.neural.NeuralAdaptiveEngine
import com.focusguard.app.domain.neural.NeuralFeatures
import com.focusguard.app.domain.recovery.AppGroupBudgetEngine
import com.focusguard.app.domain.recovery.AppGroupBudgetSpec
import com.focusguard.app.domain.recovery.ImpulseBurstDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V42CoreEnginesTest {

    @Test
    fun appGroupBudgetEnforcesCombinedMinutesAcrossApps() {
        val group = AppGroupBudgetSpec(
            id = 1L,
            name = "Social Feed",
            memberPackages = setOf("com.instagram.android", "com.twitter.android", "com.reddit.frontpage"),
            dailyBudgetMinutes = 45,
            isEnabled = true
        )
        val under = mapOf(
            "com.instagram.android" to 20 * 60L,
            "com.twitter.android" to 15 * 60L
        )
        assertNull(AppGroupBudgetEngine.findExceededGroupForPackage("com.reddit.frontpage", listOf(group), under))

        val over = mapOf(
            "com.instagram.android" to 25 * 60L,
            "com.twitter.android" to 12 * 60L,
            "com.reddit.frontpage" to 10 * 60L
        )
        val hit = AppGroupBudgetEngine.findExceededGroupForPackage("com.reddit.frontpage", listOf(group), over)
        assertNotNull(hit)
        assertEquals(47, hit!!.usedMinutesToday)
        assertTrue(hit.isExceeded)
    }

    @Test
    fun impulseBurstDetectorFlagsRapidUnlocksAndAppSwitching() {
        val detector = ImpulseBurstDetector(windowMillis = 10 * 60_000L, unlockThreshold = 4, distinctAppSwitchThreshold = 2)
        val t0 = 1_000_000L
        detector.recordUnlock(t0)
        detector.recordUnlock(t0 + 60_000L)
        detector.recordUnlock(t0 + 120_000L)
        assertFalse(detector.isImpulseBurstDetected(t0 + 120_000L))
        detector.recordUnlock(t0 + 180_000L)
        assertTrue(detector.isImpulseBurstDetected(t0 + 180_000L))

        detector.reset()
        detector.recordDistractionOpen("com.instagram.android", t0)
        detector.recordDistractionOpen("com.twitter.android", t0 + 30_000L)
        assertFalse(detector.isImpulseBurstDetected(t0 + 30_000L))
        detector.recordDistractionOpen("com.instagram.android", t0 + 60_000L)
        assertTrue(detector.isImpulseBurstDetected(t0 + 60_000L))
    }

    @Test
    fun neuralEngineIncrementsSampleCountAndStaysFinite() {
        val engine = NeuralAdaptiveEngine()
        val before = engine.predict(NeuralFeatures(hourOfDay = 22)).trainingSamples
        engine.trainOnline(
            features = NeuralFeatures(hourOfDay = 22, studyMinutesToday = 25f),
            didRelapse = false,
            strategyUsed = InterventionStrategy.PINNED_NOTE_RECALL,
            strategyRewardPositive = true
        )
        engine.trainOnline(
            features = NeuralFeatures(hourOfDay = 23, unlocksLast30Mins = 6),
            didRelapse = true,
            strategyUsed = InterventionStrategy.BREATHING_PAUSE,
            strategyRewardPositive = false
        )
        val after = engine.predict(NeuralFeatures(hourOfDay = 22))
        assertEquals(before + 2, after.trainingSamples)
        assertTrue(after.relapseRiskPercent in 0..100)
        assertTrue(engine.exportToJson().isNotBlank())
    }
}
