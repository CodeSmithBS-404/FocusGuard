package com.focusguard.app

import com.focusguard.app.domain.ai.AiActionParser
import com.focusguard.app.domain.ai.AiActionType
import com.focusguard.app.domain.ai.OfflineSmartPlanner
import com.focusguard.app.domain.habits.HabitStrengthMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitAndAiPlannerTest {

    @Test
    fun habitFormation66DayCurveAndStreakFreezeWork() {
        assertEquals(0, HabitStrengthMath.computeFormationStrengthPercent(0.0))
        val at66 = HabitStrengthMath.computeFormationStrengthPercent(66.0)
        assertTrue("Expected ~95% at 66 days, got $at66", at66 in 93..97)

        val daysDesc = listOf("2026-12-22", "2026-12-21", "2026-12-20", "2026-12-19", "2026-12-18")
        // Missed Dec 20 (single freeze bridges it)
        val completed = setOf("2026-12-22", "2026-12-21", "2026-12-19", "2026-12-18")
        assertEquals(
            4,
            HabitStrengthMath.computeCurrentStreak(
                completedDateKeysDesc = completed,
                todayKey = "2026-12-22",
                yesterdayKey = "2026-12-21",
                previousDaysOrderedDesc = daysDesc,
                allowSingleFreeze = true
            )
        )
        assertEquals(50, HabitStrengthMath.computeGoalProgressPercent(2, 4))
    }

    @Test
    fun aiActionParserExtractsTypedTransferCards() {
        val raw = """
            Great plan! Stay consistent.
            ```json
            {
              "actions": [
                {"type":"NOTE","title":"Dijkstra","content":"Min-heap shortest path","items":["Init dist"],"pinToPopup":true},
                {"type":"HABIT","title":"Morning DSA","twoMinStarter":"Read 1 prompt","cue":"After coffee","timeOfDay":"Morning"},
                {"type":"GOAL","title":"Finish ML","items":["Week 1","Week 2"],"targetDays":30},
                {"type":"TASK","title":"Mock Exam","tag":"OS","priority":"HIGH","estimatedPomodoros":2}
              ]
            }
            ```
        """.trimIndent()

        val (reply, actions) = AiActionParser.extractReplyAndActions(raw)
        assertTrue(reply.contains("Great plan"))
        assertEquals(4, actions.size)
        assertEquals(AiActionType.NOTE, actions[0].type)
        assertTrue(actions[0].pinToPopup)
        assertEquals(AiActionType.HABIT, actions[1].type)
        assertEquals("Read 1 prompt", actions[1].twoMinStarter)
        assertEquals(AiActionType.GOAL, actions[2].type)
        assertEquals(AiActionType.TASK, actions[3].type)
        assertEquals(2, actions[3].estimatedPomodoros)
    }

    @Test
    fun offlineSmartPlannerGeneratesTypedPlansWithoutInternet() {
        val scrollPlan = OfflineSmartPlanner.plan("Fix my late-night scrolling")
        assertTrue(scrollPlan.actions.any { it.type == AiActionType.HABIT })
        assertTrue(scrollPlan.actions.any { it.type == AiActionType.NOTE && it.pinToPopup })

        val notePlan = OfflineSmartPlanner.plan("Save note on Dijkstra's algorithm")
        assertTrue(notePlan.actions.any { it.type == AiActionType.NOTE && it.content.contains("O((V + E) log V)") })
    }
}
