package com.focusguard.app.core.ear

import android.content.Context
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import com.focusguard.app.domain.ear.VolumeZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor

data class AudioHealthSnapshot(
    val isHeadphonesConnected: Boolean = false,
    val deviceTypeLabel: String = "Speaker",
    val deviceName: String = "Phone Speaker",
    val volumePercent: Int = 0,
    val volumeZone: VolumeZone = VolumeZone.SAFE,
    val isAudioPlaying: Boolean = false,
    val isAudioKillSwitchActive: Boolean = false,
    val isMediaPausedByGuard: Boolean = false,
    val isCallActive: Boolean = false,
    val killSwitchEndsAtMillis: Long = 0L,
    val continuousListeningMinutes: Int = 0
)

/**
 * Callback-driven headphone detector, safe-volume limiter, Call-Safe Media Auto-Pause,
 * and Extreme Audio Kill Switch.
 *
 * STRICT CALL PROTECTION:
 * Before ANY audio focus or volume change, checks BOTH:
 * 1) audioManager.mode (IN_CALL, IN_COMMUNICATION, RINGTONE, CALL_SCREENING)
 * 2) audioManager.activePlaybackConfigurations (VOICE_COMMUNICATION, SIGNALLING, RINGTONE)
 * On API 31+, also registers OnModeChangedListener to instantly abandon focus if a call starts.
 * Never touches STREAM_VOICE_CALL, STREAM_RING, STREAM_ALARM, or call audio routing.
 */
class HeadphoneMonitor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { command -> mainHandler.post(command) }

    private val _snapshot = MutableStateFlow(AudioHealthSnapshot())
    val snapshot: StateFlow<AudioHealthSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var safeVolumeCapPercent: Int = 60
    @Volatile
    private var autoSafeVolumeEnabled: Boolean = false
    @Volatile
    private var savedVolumeBeforeKill: Int? = null
    @Volatile
    private var killSwitchActive: Boolean = false
    @Volatile
    private var killSwitchEndsAt: Long = 0L
    @Volatile
    private var mediaPausedByGuard: Boolean = false

    private var killFocusRequest: AudioFocusRequest? = null
    private var transientMediaFocusRequest: AudioFocusRequest? = null
    private var registered = false
    private var lastToastMillis = 0L
    private var modeListener: Any? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshState(enforceVolumeRules = true)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshState(enforceVolumeRules = false)
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            if (isCallOrVoiceActiveNow(configs)) {
                releaseAllAudioFocusImmediately()
            }
            refreshState(enforceVolumeRules = true)
        }
    }

    private val volumeObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            refreshState(enforceVolumeRules = true)
        }
    }

    fun start() {
        if (registered) return
        registered = true
        runCatching {
            audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
            audioManager.registerAudioPlaybackCallback(playbackCallback, mainHandler)
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val listener = AudioManager.OnModeChangedListener { mode ->
                    if (mode == AudioManager.MODE_IN_CALL ||
                        mode == AudioManager.MODE_IN_COMMUNICATION ||
                        mode == AudioManager.MODE_RINGTONE ||
                        mode == AudioManager.MODE_CALL_SCREENING
                    ) {
                        releaseAllAudioFocusImmediately()
                    }
                    refreshState(enforceVolumeRules = false)
                }
                modeListener = listener
                audioManager.addOnModeChangedListener(mainExecutor, listener)
            }
        }
        refreshState(enforceVolumeRules = false)
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
            audioManager.unregisterAudioPlaybackCallback(playbackCallback)
            context.contentResolver.unregisterContentObserver(volumeObserver)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (modeListener as? AudioManager.OnModeChangedListener)?.let {
                    audioManager.removeOnModeChangedListener(it)
                }
                modeListener = null
            }
        }
        releaseMediaPause()
        if (killSwitchActive) {
            releaseAudioKillSwitch()
        }
    }

    fun isCallOrVoiceActiveNow(
        configsOverride: List<AudioPlaybackConfiguration>? = null
    ): Boolean {
        val mode = runCatching { audioManager.mode }.getOrDefault(AudioManager.MODE_NORMAL)
        val usages = runCatching {
            val configs = configsOverride ?: audioManager.activePlaybackConfigurations
            configs.mapNotNull { runCatching { it.audioAttributes?.usage }.getOrNull() }
        }.getOrDefault(emptyList())
        return CallSafeAudioGuard.isCallOrVoiceActive(mode, usages)
    }

    fun updateRules(autoSafeVolume: Boolean, safeCapPercent: Int) {
        autoSafeVolumeEnabled = autoSafeVolume
        safeVolumeCapPercent = safeCapPercent.coerceIn(40, 80)
        if (autoSafeVolume) {
            refreshState(enforceVolumeRules = true)
        }
    }

    fun updateContinuousMinutes(minutes: Int) {
        _snapshot.value = _snapshot.value.copy(continuousListeningMinutes = minutes)
    }

    fun refreshState(enforceVolumeRules: Boolean = false): AudioHealthSnapshot {
        val callActive = isCallOrVoiceActiveNow()
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            .getOrDefault(emptyArray())

        val connectedHeadphone = outputs.firstOrNull { isHeadphoneType(it.type) }
        val connected = connectedHeadphone != null
        val typeLabel = if (connectedHeadphone != null) labelForType(connectedHeadphone.type) else "Speaker"
        val name = if (connectedHeadphone != null) {
            connectedHeadphone.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeLabel
        } else {
            "Phone Speaker"
        }

        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        var pct = ((curVol.toFloat() / maxVol.toFloat()) * 100f).toInt().coerceIn(0, 100)

        if (callActive) {
            // Never alter media volume or hold focus during calls
            if (killSwitchActive || mediaPausedByGuard) {
                releaseAllAudioFocusImmediately()
            }
        } else if (killSwitchActive) {
            if (System.currentTimeMillis() >= killSwitchEndsAt && killSwitchEndsAt > 0L) {
                releaseAudioKillSwitch()
            } else if (curVol > 0) {
                clampStreamMusicTo(0)
                pct = 0
                showRateLimitedToast("Extreme Audio Lock active — media muted")
            }
        } else if (enforceVolumeRules && autoSafeVolumeEnabled && connected && pct > safeVolumeCapPercent) {
            val targetVol = ((safeVolumeCapPercent / 100f) * maxVol).toInt().coerceIn(1, maxVol)
            clampStreamMusicTo(targetVol)
            pct = ((targetVol.toFloat() / maxVol.toFloat()) * 100f).toInt()
            showRateLimitedToast("Volume gently capped at $safeVolumeCapPercent% to protect your hearing")
        }

        val zone = when {
            pct <= 60 -> VolumeZone.SAFE
            pct <= 79 -> VolumeZone.CAUTION
            else -> VolumeZone.DANGER
        }

        val playing = runCatching { audioManager.isMusicActive }.getOrDefault(false)

        val snap = _snapshot.value.copy(
            isHeadphonesConnected = connected,
            deviceTypeLabel = typeLabel,
            deviceName = name,
            volumePercent = pct,
            volumeZone = zone,
            isAudioPlaying = playing,
            isAudioKillSwitchActive = killSwitchActive,
            isMediaPausedByGuard = mediaPausedByGuard,
            isCallActive = callActive,
            killSwitchEndsAtMillis = killSwitchEndsAt
        )
        _snapshot.value = snap
        return snap
    }

    /**
     * Call-Safe Media-Only Auto-Pause:
     * Requests AUDIOFOCUS_GAIN_TRANSIENT with USAGE_MEDIA + CONTENT_TYPE_MUSIC so Spotify,
     * YouTube, Instagram Reels, and Apple Music pause automatically.
     * STRICTLY aborts if any phone or VoIP call/ringtone is active.
     */
    fun pauseMediaSafely(): Boolean {
        if (isCallOrVoiceActiveNow()) {
            releaseMediaPause()
            return false
        }
        mediaPausedByGuard = true
        mainHandler.post {
            if (isCallOrVoiceActiveNow()) {
                releaseMediaPause()
                return@post
            }
            runCatching {
                transientMediaFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener { change ->
                        if (change == AudioManager.AUDIOFOCUS_LOSS ||
                            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
                            isCallOrVoiceActiveNow()
                        ) {
                            releaseMediaPause()
                        }
                    }
                    .build()
                transientMediaFocusRequest = req
                audioManager.requestAudioFocus(req)
            }
            refreshState(enforceVolumeRules = false)
        }
        return true
    }

    fun releaseMediaPause() {
        if (!mediaPausedByGuard && transientMediaFocusRequest == null) return
        mediaPausedByGuard = false
        mainHandler.post {
            transientMediaFocusRequest?.let { req ->
                runCatching { audioManager.abandonAudioFocusRequest(req) }
            }
            transientMediaFocusRequest = null
            _snapshot.value = _snapshot.value.copy(isMediaPausedByGuard = false)
        }
    }

    /**
     * Multi-layer Audio Kill Switch (Call-Safe, no root required):
     * 1. Checks CallSafeAudioGuard — aborts completely if any call/VoIP is active.
     * 2. Requests exclusive AUDIOFOCUS_GAIN (USAGE_MEDIA) to pause playing media.
     * 3. Saves previous STREAM_MUSIC volume and clamps STREAM_MUSIC to 0.
     */
    fun activateAudioKillSwitch(durationMillis: Long) {
        if (isCallOrVoiceActiveNow()) return
        val endsAt = System.currentTimeMillis() + durationMillis.coerceAtLeast(5_000L)
        if (!killSwitchActive) {
            savedVolumeBeforeKill = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }
        killSwitchActive = true
        killSwitchEndsAt = endsAt

        mainHandler.post {
            if (isCallOrVoiceActiveNow()) {
                releaseAudioKillSwitch()
                return@post
            }
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener {
                        if (isCallOrVoiceActiveNow()) {
                            releaseAllAudioFocusImmediately()
                        }
                    }
                    .build()
                killFocusRequest = req
                audioManager.requestAudioFocus(req)
            }
            clampStreamMusicTo(0)
            refreshState(enforceVolumeRules = false)
        }
    }

    fun releaseAudioKillSwitch() {
        killSwitchActive = false
        killSwitchEndsAt = 0L
        mainHandler.post {
            killFocusRequest?.let { req ->
                runCatching { audioManager.abandonAudioFocusRequest(req) }
            }
            killFocusRequest = null
            savedVolumeBeforeKill?.let { previous ->
                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                clampStreamMusicTo(previous.coerceIn(0, maxVol))
            }
            savedVolumeBeforeKill = null
            refreshState(enforceVolumeRules = false)
        }
    }

    private fun releaseAllAudioFocusImmediately() {
        releaseMediaPause()
        if (killSwitchActive) {
            releaseAudioKillSwitch()
        }
    }

    private fun clampStreamMusicTo(volumeIndex: Int) {
        if (isCallOrVoiceActiveNow()) return
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeIndex, 0)
        }
    }

    private fun showRateLimitedToast(message: String) {
        val now = System.currentTimeMillis()
        if (now - lastToastMillis > 4_000L) {
            lastToastMillis = now
            mainHandler.post {
                runCatching { Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
            }
        }
    }

    private fun isHeadphoneType(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        ) {
            return true
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            type == AudioDeviceInfo.TYPE_BLE_HEADSET
        } else {
            false
        }
    }

    private fun labelForType(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Audio"
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET) {
            "BLE Headset"
        } else {
            "Headphones"
        }
    }
}
