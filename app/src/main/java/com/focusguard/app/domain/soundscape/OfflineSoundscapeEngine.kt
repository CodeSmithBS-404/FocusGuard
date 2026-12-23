package com.focusguard.app.domain.soundscape

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.focusguard.app.core.prefs.SoundscapeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

data class SoundscapeState(
    val mode: SoundscapeMode = SoundscapeMode.OFF,
    val volumePercent: Int = 40,
    val isPlaying: Boolean = false
)

/**
 * 100% offline synthesized focus ambient audio engine (zero MP3 assets, zero internet).
 * Supports 4 calm tracks strictly capped at <= 50% safe gain:
 * - Warm Brown Noise
 * - Gentle Rain
 * - Soft Pink Noise
 * - Deep Study Hum (subtle harmonic drone)
 */
class OfflineSoundscapeEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    @Volatile
    private var currentMode: SoundscapeMode = SoundscapeMode.OFF
    @Volatile
    private var safeGain: Float = 0.40f
    @Volatile
    private var activeTrack: AudioTrack? = null

    private val _state = MutableStateFlow(SoundscapeState())
    val state: StateFlow<SoundscapeState> = _state.asStateFlow()

    fun setVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(5, 50)
        safeGain = clamped / 100f
        runCatching { activeTrack?.setVolume(safeGain) }
        _state.value = _state.value.copy(volumePercent = clamped)
    }

    fun setMode(mode: SoundscapeMode) {
        if (currentMode == mode && playJob?.isActive == true) return
        stop()
        currentMode = mode
        if (mode == SoundscapeMode.OFF) {
            _state.value = _state.value.copy(mode = SoundscapeMode.OFF, isPlaying = false)
            return
        }
        _state.value = _state.value.copy(mode = mode, isPlaying = true)

        playJob = scope.launch {
            val sampleRate = 22050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: run {
                _state.value = _state.value.copy(isPlaying = false, mode = SoundscapeMode.OFF)
                return@launch
            }

            activeTrack = track
            try {
                track.setVolume(safeGain.coerceIn(0.05f, 0.50f))
                track.play()

                val chunk = ShortArray(minBuf / 2)
                var lastBrown = 0.0
                var rainLP = 0.0
                var dropEnv = 0.0
                // Paul Kellet pink filter state
                var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
                var phase = 0L
                val rng = Random(System.nanoTime())

                while (isActive && currentMode == mode) {
                    when (mode) {
                        SoundscapeMode.BROWN_NOISE -> {
                            for (i in chunk.indices) {
                                val white = rng.nextDouble(-1.0, 1.0)
                                lastBrown = (lastBrown + 0.02 * white) / 1.02
                                val sample = (lastBrown * 3.0).coerceIn(-0.9, 0.9)
                                chunk[i] = (sample * Short.MAX_VALUE * 0.50).toInt().toShort()
                            }
                        }

                        SoundscapeMode.GENTLE_RAIN -> {
                            for (i in chunk.indices) {
                                val white = rng.nextDouble(-1.0, 1.0)
                                rainLP = rainLP * 0.86 + white * 0.14
                                if (rng.nextInt(1400) == 0) {
                                    dropEnv = rng.nextDouble(0.25, 0.55)
                                }
                                val drop = white * dropEnv
                                dropEnv *= 0.985
                                val sample = (rainLP * 1.45 + drop * 0.35).coerceIn(-0.9, 0.9)
                                chunk[i] = (sample * Short.MAX_VALUE * 0.45).toInt().toShort()
                            }
                        }

                        SoundscapeMode.PINK_NOISE -> {
                            for (i in chunk.indices) {
                                val white = rng.nextDouble(-1.0, 1.0)
                                b0 = 0.99765 * b0 + white * 0.0990460
                                b1 = 0.96300 * b1 + white * 0.2965164
                                b2 = 0.57000 * b2 + white * 1.0526913
                                val pink = (b0 + b1 + b2 + white * 0.1848) * 0.15
                                val sample = pink.coerceIn(-0.9, 0.9)
                                chunk[i] = (sample * Short.MAX_VALUE * 0.48).toInt().toShort()
                            }
                        }

                        SoundscapeMode.DEEP_HUM -> {
                            for (i in chunk.indices) {
                                val t = phase.toDouble() / sampleRate.toDouble()
                                phase++
                                val swell = 0.82 + 0.18 * sin(2.0 * PI * 0.08 * t)
                                val tone = (
                                    0.55 * sin(2.0 * PI * 108.0 * t) +
                                        0.30 * sin(2.0 * PI * 162.0 * t) +
                                        0.15 * sin(2.0 * PI * 216.0 * t)
                                    ) * swell * 0.55
                                chunk[i] = (tone.coerceIn(-0.9, 0.9) * Short.MAX_VALUE * 0.48).toInt().toShort()
                            }
                        }

                        SoundscapeMode.OFF -> break
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } finally {
                activeTrack = null
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun pauseForEarRest() = stop()

    fun pauseForCall() = stop()

    fun stop() {
        currentMode = SoundscapeMode.OFF
        playJob?.cancel()
        playJob = null
        activeTrack = null
        _state.value = _state.value.copy(mode = SoundscapeMode.OFF, isPlaying = false)
    }
}
