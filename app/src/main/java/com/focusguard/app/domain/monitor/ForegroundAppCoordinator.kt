package com.focusguard.app.domain.monitor

/**
 * Single synchronized coordinator unifying Accessibility instant detection and UsageStatsManager
 * polling so both engines never double-fire overlays or trap the user in an exit loop.
 */
class ForegroundAppCoordinator {

    private val lock = Any()

    @Volatile
    private var currentForegroundPackage: String? = null

    @Volatile
    private var exitingPackage: String? = null

    @Volatile
    private var exitGraceUntilElapsedMs: Long = 0L

    @Volatile
    private var lastOverlayTriggerPkg: String? = null

    @Volatile
    private var lastOverlayTriggerElapsedMs: Long = 0L

    // Tracks when each blocked package was genuinely left (user landed on Home/another app)
    private val leftPackageAtElapsedMs = mutableMapOf<String, Long>()
    private val confirmedAwayPackages = mutableSetOf<String>()

    fun currentPackage(): String? = synchronized(lock) { currentForegroundPackage }

    fun isSuppressedDuringExit(packageName: String?, elapsedMs: Long): Boolean = synchronized(lock) {
        if (packageName == null) return false
        val target = exitingPackage ?: return false
        if (elapsedMs >= exitGraceUntilElapsedMs) {
            exitingPackage = null
            exitGraceUntilElapsedMs = 0L
            return false
        }
        return packageName == target
    }

    /**
     * Called atomically the instant the user taps Close/Exit or Auto Force-Exit fires.
     * Clears currentForegroundPackage and locks out duplicate overlays/redirects for graceMs.
     */
    fun beginExit(packageName: String?, elapsedMs: Long, graceMs: Long = DEFAULT_EXIT_GRACE_MS) = synchronized(lock) {
        val target = packageName ?: currentForegroundPackage
        exitingPackage = target
        exitGraceUntilElapsedMs = elapsedMs + graceMs.coerceAtLeast(1_000L)
        currentForegroundPackage = null
        if (target != null) {
            leftPackageAtElapsedMs.remove(target)
            confirmedAwayPackages.remove(target)
        }
    }

    fun clearExitGrace() = synchronized(lock) {
        exitingPackage = null
        exitGraceUntilElapsedMs = 0L
    }

    /**
     * Updates tracked foreground package and detects genuine "away >= 1.5s" transitions
     * so Bounce-Back Re-Entry Cooldown only triggers on a real re-open.
     * Returns true if the package actually changed.
     */
    fun onForegroundDetected(
        packageName: String?,
        elapsedMs: Long,
        fromAccessibility: Boolean,
        accessibilityActive: Boolean
    ): Boolean = synchronized(lock) {
        // Never allow delayed polling events to fight active Accessibility
        if (!fromAccessibility && accessibilityActive && currentForegroundPackage != null && packageName != currentForegroundPackage) {
            // Still allow polling to clear exit grace or confirm idle only if grace expired
            if (isSuppressedDuringExit(packageName, elapsedMs)) {
                return false
            }
        }

        if (isSuppressedDuringExit(packageName, elapsedMs)) {
            return false
        }

        val prev = currentForegroundPackage
        if (packageName == prev) {
            // Confirm user stayed away from previously exited/left packages for >= 1.5s
            val iterator = leftPackageAtElapsedMs.entries.iterator()
            while (iterator.hasNext()) {
                val (leftPkg, leftAt) = iterator.next()
                if (leftPkg != packageName && (elapsedMs - leftAt) >= MIN_AWAY_BEFORE_REENTRY_MS) {
                    confirmedAwayPackages.add(leftPkg)
                    iterator.remove()
                }
            }
            return false
        }

        if (prev != null && prev != packageName) {
            leftPackageAtElapsedMs[prev] = elapsedMs
            confirmedAwayPackages.remove(prev)
        }
        // Check any package left earlier whose away timer already reached >= 1.5s
        if (packageName != null) {
            val leftAt = leftPackageAtElapsedMs[packageName]
            if (leftAt != null && (elapsedMs - leftAt) >= MIN_AWAY_BEFORE_REENTRY_MS) {
                confirmedAwayPackages.add(packageName)
                leftPackageAtElapsedMs.remove(packageName)
            }
        }
        currentForegroundPackage = packageName
        return true
    }

    /**
     * Returns true ONLY if the user was confirmed to have landed on a different app/Home
     * for at least 1.5s before re-opening [packageName].
     */
    fun isConfirmedReopen(packageName: String, elapsedMs: Long): Boolean = synchronized(lock) {
        if (isSuppressedDuringExit(packageName, elapsedMs)) return false
        if (packageName in confirmedAwayPackages) return true
        val leftAt = leftPackageAtElapsedMs[packageName] ?: return false
        return (elapsedMs - leftAt) >= MIN_AWAY_BEFORE_REENTRY_MS
    }

    fun consumeReentryConfirmation(packageName: String) = synchronized(lock) {
        confirmedAwayPackages.remove(packageName)
        leftPackageAtElapsedMs.remove(packageName)
    }

    fun shouldAllowOverlayTrigger(
        packageName: String,
        elapsedMs: Long,
        minDebounceMs: Long = DEFAULT_OVERLAY_DEBOUNCE_MS
    ): Boolean = synchronized(lock) {
        if (isSuppressedDuringExit(packageName, elapsedMs)) return false
        if (lastOverlayTriggerPkg == packageName &&
            (elapsedMs - lastOverlayTriggerElapsedMs) < minDebounceMs
        ) {
            return false
        }
        lastOverlayTriggerPkg = packageName
        lastOverlayTriggerElapsedMs = elapsedMs
        return true
    }

    fun shouldPollingTriggerInterventions(accessibilityActive: Boolean): Boolean = !accessibilityActive

    fun reset() = synchronized(lock) {
        currentForegroundPackage = null
        exitingPackage = null
        exitGraceUntilElapsedMs = 0L
        lastOverlayTriggerPkg = null
        lastOverlayTriggerElapsedMs = 0L
        leftPackageAtElapsedMs.clear()
        confirmedAwayPackages.clear()
    }

    companion object {
        const val DEFAULT_EXIT_GRACE_MS = 4_000L
        const val DEFAULT_OVERLAY_DEBOUNCE_MS = 1_500L
        const val MIN_AWAY_BEFORE_REENTRY_MS = 1_500L
    }
}
