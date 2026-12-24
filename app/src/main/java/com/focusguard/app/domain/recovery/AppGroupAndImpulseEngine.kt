package com.focusguard.app.domain.recovery

/**
 * Shared App Group budget engine so closing Instagram and opening Reddit/X
 * cannot bypass a shared daily recreational budget.
 */
data class AppGroupBudgetSpec(
    val id: Long,
    val name: String,
    val memberPackages: Set<String>,
    val dailyBudgetMinutes: Int,
    val isEnabled: Boolean = true
)

data class AppGroupBudgetStatus(
    val group: AppGroupBudgetSpec,
    val usedMinutesToday: Int,
    val remainingMinutes: Int,
    val isExceeded: Boolean
)

object AppGroupBudgetEngine {
    fun evaluate(
        group: AppGroupBudgetSpec,
        todaySecondsByPackage: Map<String, Long>
    ): AppGroupBudgetStatus {
        val totalSec = group.memberPackages.sumOf { (todaySecondsByPackage[it] ?: 0L).coerceAtLeast(0L) }
        val usedMin = (totalSec / 60L).toInt()
        val cap = group.dailyBudgetMinutes.coerceAtLeast(5)
        val remaining = (cap - usedMin).coerceAtLeast(0)
        return AppGroupBudgetStatus(
            group = group,
            usedMinutesToday = usedMin,
            remainingMinutes = remaining,
            isExceeded = group.isEnabled && usedMin >= cap
        )
    }

    fun findExceededGroupForPackage(
        packageName: String,
        groups: List<AppGroupBudgetSpec>,
        todaySecondsByPackage: Map<String, Long>
    ): AppGroupBudgetStatus? {
        return groups
            .filter { it.isEnabled && packageName in it.memberPackages }
            .map { evaluate(it, todaySecondsByPackage) }
            .firstOrNull { it.isExceeded }
    }
}

/**
 * Impulse-Burst Guardian (Engine v2):
 * Detects compulsive phone checking (4+ unlocks or rapid switching across 2+ distraction apps
 * within 10 minutes) so NeuralAdaptiveEngine can proactively offer a 1-tap breathing pause.
 */
class ImpulseBurstDetector(
    private val windowMillis: Long = 10 * 60_000L,
    private val unlockThreshold: Int = 4,
    private val distinctAppSwitchThreshold: Int = 2
) {
    private val unlockTimestamps = ArrayDeque<Long>()
    private val distractionSwitches = ArrayDeque<Pair<Long, String>>()

    fun recordUnlock(nowMillis: Long) {
        prune(nowMillis)
        unlockTimestamps.addLast(nowMillis)
    }

    fun recordDistractionOpen(packageName: String, nowMillis: Long) {
        prune(nowMillis)
        if (distractionSwitches.lastOrNull()?.second != packageName) {
            distractionSwitches.addLast(nowMillis to packageName)
        }
    }

    fun isImpulseBurstDetected(nowMillis: Long): Boolean {
        prune(nowMillis)
        val unlockBurst = unlockTimestamps.size >= unlockThreshold
        val distinctApps = distractionSwitches.map { it.second }.toSet().size
        val switchBurst = distinctApps >= distinctAppSwitchThreshold && distractionSwitches.size >= 3
        return unlockBurst || switchBurst
    }

    fun recentSwitchCount(nowMillis: Long): Int {
        prune(nowMillis)
        return distractionSwitches.size
    }

    fun recentUnlockCount(nowMillis: Long): Int {
        prune(nowMillis)
        return unlockTimestamps.size
    }

    fun reset() {
        unlockTimestamps.clear()
        distractionSwitches.clear()
    }

    private fun prune(nowMillis: Long) {
        val cutoff = nowMillis - windowMillis
        while (unlockTimestamps.isNotEmpty() && unlockTimestamps.first() < cutoff) {
            unlockTimestamps.removeFirst()
        }
        while (distractionSwitches.isNotEmpty() && distractionSwitches.first().first < cutoff) {
            distractionSwitches.removeFirst()
        }
    }
}
