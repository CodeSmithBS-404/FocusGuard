package com.focusguard.app.domain.neural

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

enum class InterventionStrategy(val label: String, val shortLabel: String) {
    BREATHING_PAUSE("Breathing Pause", "Breathing"),
    HABIT_SWAP("Habit-Swap Prompt", "Habit Swap"),
    PINNED_NOTE_RECALL("Pinned Note Recall", "Note Recall"),
    QUICK_AUTO_EXIT("Quick Auto-Exit", "Auto-Exit");

    companion object {
        fun fromName(raw: String): InterventionStrategy =
            entries.firstOrNull { it.name == raw } ?: BREATHING_PAUSE
    }
}

data class NeuralFeatures(
    val hourOfDay: Int = 12,
    val isWeekend: Boolean = false,
    val unlocksLast30Mins: Int = 0,
    val appSwitchesLast10Mins: Int = 0,
    val sessionMinutes: Float = 0f,
    val sessionLimitMinutes: Float = 15f,
    val todayAppMinutes: Float = 0f,
    val dailyCapMinutes: Float = 30f,
    val todayAppOpens: Int = 0,
    val dailyOpensCap: Int = 12,
    val studyMinutesToday: Float = 0f,
    val historicalRelapseRateAtHour: Float = 0.25f,
    val fatigueOrBedtimeProximity: Float = 0f
) {
    fun toVector(): FloatArray {
        val angle = (2.0 * PI * (hourOfDay.coerceIn(0, 23) / 24.0))
        val sinH = ((sin(angle) + 1.0) / 2.0).toFloat()
        val cosH = ((cos(angle) + 1.0) / 2.0).toFloat()
        val weekend = if (isWeekend) 1f else 0f
        val unlockBurst = (unlocksLast30Mins / 12f).coerceIn(0f, 1f)
        val switchEntropy = (appSwitchesLast10Mins / 10f).coerceIn(0f, 1f)
        val sessionRatio = (sessionMinutes / sessionLimitMinutes.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val capRatio = (todayAppMinutes / dailyCapMinutes.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val opensRatio = (todayAppOpens.toFloat() / dailyOpensCap.coerceAtLeast(1)).coerceIn(0f, 1f)
        val studyMomentum = (studyMinutesToday / 90f).coerceIn(0f, 1f)
        val histRate = historicalRelapseRateAtHour.coerceIn(0f, 1f)
        val fatigue = fatigueOrBedtimeProximity.coerceIn(0f, 1f)
        return floatArrayOf(
            sinH, cosH, weekend, unlockBurst, switchEntropy,
            sessionRatio, capRatio, opensRatio, studyMomentum, histRate, fatigue
        )
    }
}

data class NeuralPrediction(
    val relapseRiskScore: Float, // 0f..1f
    val strategyScores: Map<InterventionStrategy, Float>,
    val bestStrategy: InterventionStrategy,
    val recommendedPauseSeconds: Int,
    val trainingSamples: Int
) {
    val relapseRiskPercent: Int get() = (relapseRiskScore * 100f).toInt().coerceIn(0, 100)
    val riskLabel: String
        get() = when {
            relapseRiskPercent >= 75 -> "High"
            relapseRiskPercent >= 45 -> "Moderate"
            else -> "Low"
        }
}

/**
 * Pure-Kotlin On-Device 2-Layer Neural Adaptive Engine (<50 KB, <1ms inference, 100% local).
 * Architecture: 11 normalized inputs -> 12 hidden ReLU neurons -> 5 sigmoid output heads:
 *   [0] = Relapse Risk Score (0..1)
 *   [1..4] = Strategy success probability (contextual bandit head)
 * Trained online via bounded SGD + L2 regularization with strict NaN/explosion clamping.
 */
class NeuralAdaptiveEngine {

    private val lock = Any()

    // W1: [HIDDEN_SIZE][INPUT_SIZE], b1: [HIDDEN_SIZE]
    private val w1 = Array(HIDDEN_SIZE) { FloatArray(INPUT_SIZE) }
    private val b1 = FloatArray(HIDDEN_SIZE)

    // W2: [OUTPUT_SIZE][HIDDEN_SIZE], b2: [OUTPUT_SIZE]
    private val w2 = Array(OUTPUT_SIZE) { FloatArray(HIDDEN_SIZE) }
    private val b2 = FloatArray(OUTPUT_SIZE)

    private var trainingSamples: Int = 0
    private val hourAttempts = IntArray(24)
    private val hourRelapses = IntArray(24)
    private val strategyAttempts = IntArray(InterventionStrategy.entries.size)
    private val strategyWins = IntArray(InterventionStrategy.entries.size)

    init {
        resetWeights()
    }

    fun resetWeights() = synchronized(lock) {
        // Deterministic calm Xavier-like initialization with sensible domain priors
        var seed = 4219L
        fun nextRand(): Float {
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            val v = ((seed ushr 33) and 0xFFFFFF).toFloat() / 0xFFFFFF.toFloat()
            return (v * 2f - 1f) * 0.25f
        }
        for (h in 0 until HIDDEN_SIZE) {
            for (i in 0 until INPUT_SIZE) w1[h][i] = nextRand()
            b1[h] = 0.05f
        }
        for (o in 0 until OUTPUT_SIZE) {
            for (h in 0 until HIDDEN_SIZE) w2[o][h] = nextRand()
            b2[o] = 0f
        }
        // Prior: higher session/cap/opens/fatigue nudges initial risk head upward smoothly
        w1[0][5] = 0.6f; w1[0][6] = 0.6f; w1[0][7] = 0.4f; w1[0][10] = 0.5f; w1[0][8] = -0.3f
        w2[0][0] = 0.85f
        trainingSamples = 0
        hourAttempts.fill(0)
        hourRelapses.fill(0)
        strategyAttempts.fill(0)
        strategyWins.fill(0)
    }

    fun predict(features: NeuralFeatures): NeuralPrediction = synchronized(lock) {
        val x = features.toVector()
        val (_, out) = forward(x)
        val risk = out[0].coerceIn(0f, 1f)
        val scores = mutableMapOf<InterventionStrategy, Float>()
        InterventionStrategy.entries.forEachIndexed { idx, strategy ->
            // Blend neural head prediction with personal observed win-rate
            val neuralP = out[idx + 1].coerceIn(0f, 1f)
            val attempts = strategyAttempts[idx]
            val empRate = if (attempts > 0) (strategyWins[idx] + 1f) / (attempts + 2f) else 0.5f
            val blendWeight = (attempts / 12f).coerceIn(0f, 0.5f)
            scores[strategy] = (neuralP * (1f - blendWeight) + empRate * blendWeight).coerceIn(0f, 1f)
        }
        val best = scores.maxByOrNull { it.value }?.key ?: InterventionStrategy.BREATHING_PAUSE
        val pauseSeconds = when {
            risk >= 0.75f -> 7
            risk >= 0.55f -> 5
            else -> 3
        }
        NeuralPrediction(
            relapseRiskScore = risk,
            strategyScores = scores,
            bestStrategy = best,
            recommendedPauseSeconds = pauseSeconds,
            trainingSamples = trainingSamples
        )
    }

    /**
     * Online bounded SGD + L2 regularization update for relapse risk head (target 0f or 1f)
     * and optional contextual bandit strategy reward (+1f exit/study, 0f snooze/re-open).
     */
    fun trainOnline(
        features: NeuralFeatures,
        didRelapse: Boolean,
        strategyUsed: InterventionStrategy? = null,
        strategyRewardPositive: Boolean? = null
    ) = synchronized(lock) {
        val x = features.toVector()
        val (hidden, out) = forward(x)

        val hour = features.hourOfDay.coerceIn(0, 23)
        hourAttempts[hour]++
        if (didRelapse) hourRelapses[hour]++

        val targets = FloatArray(OUTPUT_SIZE) { Float.NaN }
        targets[0] = if (didRelapse) 1f else 0f

        if (strategyUsed != null && strategyRewardPositive != null) {
            val sIdx = strategyUsed.ordinal
            strategyAttempts[sIdx]++
            if (strategyRewardPositive) strategyWins[sIdx]++
            targets[sIdx + 1] = if (strategyRewardPositive) 1f else 0f
        }

        val dHidden = FloatArray(HIDDEN_SIZE)
        for (o in 0 until OUTPUT_SIZE) {
            val target = targets[o]
            if (target.isNaN()) continue
            val err = (out[o] - target).coerceIn(-1f, 1f)
            val dOut = err * (out[o] * (1f - out[o])).coerceAtLeast(0.01f)
            for (h in 0 until HIDDEN_SIZE) {
                dHidden[h] += dOut * w2[o][h]
                val grad = (dOut * hidden[h] + L2_DECAY * w2[o][h]).coerceIn(-1f, 1f)
                w2[o][h] = sanitize(w2[o][h] - LEARNING_RATE * grad)
            }
            b2[o] = sanitize(b2[o] - LEARNING_RATE * dOut)
        }

        for (h in 0 until HIDDEN_SIZE) {
            if (hidden[h] <= 0f) continue // ReLU derivative = 0
            val dH = dHidden[h].coerceIn(-1f, 1f)
            for (i in 0 until INPUT_SIZE) {
                val grad = (dH * x[i] + L2_DECAY * w1[h][i]).coerceIn(-1f, 1f)
                w1[h][i] = sanitize(w1[h][i] - LEARNING_RATE * grad)
            }
            b1[h] = sanitize(b1[h] - LEARNING_RATE * dH)
        }
        trainingSamples++
    }

    fun getHistoricalRelapseRate(hourOfDay: Int): Float = synchronized(lock) {
        val h = hourOfDay.coerceIn(0, 23)
        val att = hourAttempts[h]
        if (att == 0) 0.25f else (hourRelapses[h].toFloat() / att.toFloat()).coerceIn(0f, 1f)
    }

    fun getHighRiskHours(topN: Int = 2): List<Int> = synchronized(lock) {
        (0..23)
            .filter { hourAttempts[it] > 0 && hourRelapses[it] > 0 }
            .sortedByDescending { hourRelapses[it].toFloat() / hourAttempts[it].coerceAtLeast(1) }
            .take(topN)
    }

    fun getTrainingSamples(): Int = synchronized(lock) { trainingSamples }

    fun getMostEffectiveStrategy(): Pair<InterventionStrategy, Int> = synchronized(lock) {
        var best = InterventionStrategy.BREATHING_PAUSE
        var bestRate = -1f
        InterventionStrategy.entries.forEachIndexed { idx, s ->
            val att = strategyAttempts[idx]
            val rate = if (att > 0) strategyWins[idx].toFloat() / att.toFloat() else 0.5f
            if (rate > bestRate || (rate == bestRate && att > strategyAttempts[best.ordinal])) {
                bestRate = rate
                best = s
            }
        }
        best to (bestRate.coerceIn(0f, 1f) * 100f).toInt()
    }

    /**
     * Dynamic tapering multiplier applied to weekly Adaptive Detox cuts:
     * accelerates gently on strong streaks; softens smoothly when risk/fatigue spikes.
     */
    fun computeSmartTaperingMultiplier(
        relapseRiskScore: Float,
        consecutiveCleanDays: Int,
        fatigueLevel: Float = 0f
    ): Float {
        var mult = 1.0f
        if (consecutiveCleanDays >= 5) mult += 0.20f
        else if (consecutiveCleanDays >= 3) mult += 0.10f
        if (relapseRiskScore >= 0.70f) mult -= 0.25f
        if (fatigueLevel >= 0.65f) mult -= 0.15f
        return mult.coerceIn(0.65f, 1.35f)
    }

    fun exportToJson(): String = synchronized(lock) {
        val obj = JSONObject()
        obj.put("v", 1)
        obj.put("samples", trainingSamples)
        obj.put("w1", floatMatrixToJson(w1))
        obj.put("b1", floatArrayToJson(b1))
        obj.put("w2", floatMatrixToJson(w2))
        obj.put("b2", floatArrayToJson(b2))
        obj.put("ha", intArrayToJson(hourAttempts))
        obj.put("hr", intArrayToJson(hourRelapses))
        obj.put("sa", intArrayToJson(strategyAttempts))
        obj.put("sw", intArrayToJson(strategyWins))
        obj.toString()
    }

    fun importFromJson(raw: String): Boolean = synchronized(lock) {
        if (raw.isBlank()) return false
        return runCatching {
            val obj = JSONObject(raw)
            val nw1 = jsonToFloatMatrix(obj.getJSONArray("w1"), HIDDEN_SIZE, INPUT_SIZE)
            val nb1 = jsonToFloatArray(obj.getJSONArray("b1"), HIDDEN_SIZE)
            val nw2 = jsonToFloatMatrix(obj.getJSONArray("w2"), OUTPUT_SIZE, HIDDEN_SIZE)
            val nb2 = jsonToFloatArray(obj.getJSONArray("b2"), OUTPUT_SIZE)
            for (h in 0 until HIDDEN_SIZE) {
                for (i in 0 until INPUT_SIZE) w1[h][i] = sanitize(nw1[h][i])
                b1[h] = sanitize(nb1[h])
            }
            for (o in 0 until OUTPUT_SIZE) {
                for (h in 0 until HIDDEN_SIZE) w2[o][h] = sanitize(nw2[o][h])
                b2[o] = sanitize(nb2[o])
            }
            trainingSamples = obj.optInt("samples", 0).coerceAtLeast(0)
            readIntArray(obj.optJSONArray("ha"), hourAttempts)
            readIntArray(obj.optJSONArray("hr"), hourRelapses)
            readIntArray(obj.optJSONArray("sa"), strategyAttempts)
            readIntArray(obj.optJSONArray("sw"), strategyWins)
            true
        }.getOrDefault(false)
    }

    private fun forward(x: FloatArray): Pair<FloatArray, FloatArray> {
        val hidden = FloatArray(HIDDEN_SIZE)
        for (h in 0 until HIDDEN_SIZE) {
            var sum = b1[h]
            val row = w1[h]
            for (i in 0 until INPUT_SIZE) sum += row[i] * x[i]
            hidden[h] = if (sum > 0f && sum.isFinite()) sum.coerceAtMost(8f) else 0f
        }
        val out = FloatArray(OUTPUT_SIZE)
        for (o in 0 until OUTPUT_SIZE) {
            var sum = b2[o]
            val row = w2[o]
            for (h in 0 until HIDDEN_SIZE) sum += row[h] * hidden[h]
            out[o] = sigmoid(sum)
        }
        return hidden to out
    }

    private fun sigmoid(z: Float): Float {
        if (!z.isFinite()) return 0.5f
        val clamped = z.coerceIn(-12f, 12f)
        return (1.0 / (1.0 + exp(-clamped.toDouble()))).toFloat()
    }

    private fun sanitize(value: Float): Float =
        if (value.isFinite()) value.coerceIn(-WEIGHT_CLIP, WEIGHT_CLIP) else 0f

    private fun floatArrayToJson(arr: FloatArray) = JSONArray().apply {
        arr.forEach { put(it.toDouble()) }
    }

    private fun floatMatrixToJson(mat: Array<FloatArray>) = JSONArray().apply {
        mat.forEach { put(floatArrayToJson(it)) }
    }

    private fun intArrayToJson(arr: IntArray) = JSONArray().apply {
        arr.forEach { put(it) }
    }

    private fun jsonToFloatArray(ja: JSONArray, size: Int): FloatArray = FloatArray(size) { idx ->
        if (idx < ja.length()) ja.optDouble(idx, 0.0).toFloat() else 0f
    }

    private fun jsonToFloatMatrix(ja: JSONArray, rows: Int, cols: Int): Array<FloatArray> =
        Array(rows) { r ->
            if (r < ja.length()) jsonToFloatArray(ja.getJSONArray(r), cols) else FloatArray(cols)
        }

    private fun readIntArray(ja: JSONArray?, target: IntArray) {
        if (ja == null) return
        for (i in target.indices) {
            target[i] = if (i < ja.length()) ja.optInt(i, 0).coerceAtLeast(0) else 0
        }
    }

    companion object {
        const val INPUT_SIZE = 11
        const val HIDDEN_SIZE = 12
        const val OUTPUT_SIZE = 5 // 1 relapse risk + 4 strategy heads
        private const val LEARNING_RATE = 0.03f
        private const val L2_DECAY = 0.001f
        private const val WEIGHT_CLIP = 4.0f
    }
}
