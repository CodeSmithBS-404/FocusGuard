package com.focusguard.app.domain.soundscape

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.focusguard.app.core.prefs.SoundscapeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * 100% offline synthesized focus ambient audio engine (zero MP3 assets, zero internet).
 * Programmatically generates Soft Brown Noise and Gentle Rain capped at <= 50% safe amplitude.
 */
class OfflineSoundscapeEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var playJob: Job? = null
    @Volatile
    private var currentMode: SoundscapeMode = SoundscapeMode.OFF

    fun setMode(mode: SoundscapeMode) {
        if (currentMode == mode && playJob?.isActive == true) return
        stop()
        currentMode = mode
        if (mode == SoundscapeMode.OFF) return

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
            }.getOrNull() ?: return@launch

            try {
                // Cap safe playback gain internally at <= 0.45 (well within <= 50% headphone ceiling)
                track.setVolume(0.45f)
                track.play()

                val chunk = ShortArray(minBuf / 2)
                var lastBrown = 0.0
                var rainLP = 0.0
                var dropEnv = 0.0
                val rng = Random(System.nanoTime())

                while (isActive && currentMode == mode) {
                    if (mode == SoundscapeMode.BROWN_NOISE) {
                        for (i in chunk.indices) {
                            val white = rng.nextDouble(-1.0, 1.0)
                            lastBrown = (lastBrown + 0.02 * white) / 1.02
                            val sample = (lastBrown * 3.0).coerceIn(-0.9, 0.9)
                            chunk[i] = (sample * Short.MAX_VALUE * 0.45).toInt().toShort()
                        }
                    } else {
                        // Gentle Rain: soft pink-ish filtered noise + occasional tiny droplet ticks
                        for (i in chunk.indices) {
                            val white = rng.nextDouble(-1.0, 1.0)
                            rainLP = rainLP * 0.86 + white * 0.14
                            if (rng.nextInt(1400) == 0) {
                                dropEnv = rng.nextDouble(0.25, 0.55)
                            }
                            val drop = white * dropEnv
                            dropEnv *= 0.985
                            val sample = (rainLP * 1.45 + drop * 0.35).coerceIn(-0.9, 0.9)
                            chunk[i] = (sample * Short.MAX_VALUE * 0.42).toInt().toShort()
                        }
                    }
                    track.write(chunk, 0, chunk.size)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    fun pauseForEarRest() {
        stop()
    }

    fun stop() {
        currentMode = SoundscapeMode.OFF
        playJob?.cancel()
        playJob = null
    }
}
