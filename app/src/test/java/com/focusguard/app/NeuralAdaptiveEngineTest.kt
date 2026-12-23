package com.focusguard.app.domain.neural

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuralAdaptiveEngineTest {

    @Test
    fun forwardPassStaysBoundedAndFinite() {
        val engine = NeuralAdaptiveEngine()
        val pred = engine.predict(
            NeuralFeatures(
                hourOfDay = 23,
                isWeekend = true,
                unlocksLast30Mins = 12,
                sessionMinutes = 25f,
                sessionLimitMinutes = 15f,
                todayAppMinutes = 40f,
                dailyCapMinutes = 30f,
                fatigueOrBedtimeProximity = 1f
            )
        )
        assertTrue(pred.relapseRiskScore in 0f..1f)
        assertFalse(pred.relapseRiskScore.isNaN())
        assertTrue(pred.recommendedPauseSeconds in 3..7)
    }

    @Test
    fun onlineTrainingShiftsRiskAndSelectsWinningStrategyWithoutNaN() {
        val engine = NeuralAdaptiveEngine()
        val features = NeuralFeatures(hourOfDay = 23, sessionMinutes = 18f, sessionLimitMinutes = 15f, fatigueOrBedtimeProximity = 0.9f)
        val initialRisk = engine.predict(features).relapseRiskScore

        repeat(20) {
            engine.trainOnline(
                features = features,
                didRelapse = true,
                strategyUsed = InterventionStrategy.HABIT_SWAP,
                strategyRewardPositive = true
            )
            engine.trainOnline(
                features = features,
                didRelapse = true,
                strategyUsed = InterventionStrategy.BREATHING_PAUSE,
                strategyRewardPositive = false
            )
        }

        val afterPred = engine.predict(features)
        assertFalse(afterPred.relapseRiskScore.isNaN())
        assertTrue(afterPred.relapseRiskScore >= initialRisk - 0.05f)
        assertEquals(InterventionStrategy.HABIT_SWAP, afterPred.bestStrategy)
        assertEquals(40, engine.getTrainingSamples())

        // Round-trip JSON persistence
        val json = engine.exportToJson()
        val restored = NeuralAdaptiveEngine()
        assertTrue(restored.importFromJson(json))
        assertEquals(40, restored.getTrainingSamples())
        assertEquals(afterPred.bestStrategy, restored.predict(features).bestStrategy)
    }

    @Test
    fun smartTaperingMultiplierAdaptsToRiskAndStreaks() {
        val engine = NeuralAdaptiveEngine()
        val boosted = engine.computeSmartTaperingMultiplier(relapseRiskScore = 0.2f, consecutiveCleanDays = 6, fatigueLevel = 0.1f)
        val softened = engine.computeSmartTaperingMultiplier(relapseRiskScore = 0.85f, consecutiveCleanDays = 0, fatigueLevel = 0.9f)
        assertTrue(boosted > 1.0f)
        assertTrue(softened < 1.0f)
        assertTrue(softened >= 0.65f)
        assertTrue(boosted <= 1.35f)
    }
}
