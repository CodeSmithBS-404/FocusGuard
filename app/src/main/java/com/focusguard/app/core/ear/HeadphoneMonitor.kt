package com.focusguard.app.core.ear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.core.content.ContextCompat
import com.focusguard.app.domain.ear.VolumeCeilingMath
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
 * Zero-delay callback-driven headphone detector, strict safe-volume limiter,
 * Call-Safe Media Auto-Pause, and Extreme Audio Kill Switch.
 *
 * Uses BOTH:
 * - ContentObserver on Settings.System.CONTENT_URI
 * - Dynamic BroadcastReceiver for android.media.VOLUME_CHANGED_ACTION
 * Plus a 150ms re-check after clamping to defeat Bluetooth Absolute Volume step lag.
 */
class HeadphoneMonitor(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { command -> mainHandler.post(command) }

    private val _snapshot = MutableStateFlow(AudioHealthSnapshot())
    val snapshot: StateFlow<AudioHealthSnapshot> = _snapshot.asStateFlow()

    @Volatile
    var currentCapPercent: Int = 60
        private set
    @Volatile
    private var autoSafeVolumeEnabled: Boolean = true
    @Volatile
    private var strictVolumeLockEnabled: Boolean = true
    @Volatile
    private var applyCapToSpeaker: Boolean = false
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
    private var delayedRecheckRunnable: Runnable? = null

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
            handleRealtimeVolumeEvent()
        }
    }

    private val volumeBroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != ACTION_VOLUME_CHANGED) return
            val stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
            if (stream == AudioManager.STREAM_MUSIC || stream == -1) {
                handleRealtimeVolumeEvent()
            }
        }
    }

    private fun handleRealtimeVolumeEvent() {
        refreshState(enforceVolumeRules = true)
        // Re-check 150ms later to defeat Bluetooth Absolute Volume lag on wireless earbuds
        delayedRecheckRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable { refreshState(enforceVolumeRules = true) }
        delayedRecheckRunnable = r
        mainHandler.postDelayed(r, 150L)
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
            val volFilter = IntentFilter(ACTION_VOLUME_CHANGED)
            ContextCompat.registerReceiver(
                context,
                volumeBroadcastReceiver,
                volFilter,
                ContextCompat.RECEIVER_EXPORTED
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
        delayedRecheckRunnable?.let { mainHandler.removeCallbacks(it) }
        delayedRecheckRunnable = null
        runCatching {
            audioManager.unregisterAudioDeviceCallback(deviceCallback)
            audioManager.unregisterAudioPlaybackCallback(playbackCallback)
            context.contentResolver.unregisterContentObserver(volumeObserver)
            context.unregisterReceiver(volumeBroadcastReceiver)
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

    fun updateRules(
        autoSafeVolume: Boolean,
        safeCapPercent: Int,
        strictVolumeLock: Boolean = strictVolumeLockEnabled,
        capSpeaker: Boolean = applyCapToSpeaker
    ) {
        autoSafeVolumeEnabled = autoSafeVolume
        currentCapPercent = safeCapPercent.coerceIn(40, 85)
        strictVolumeLockEnabled = strictVolumeLock
        applyCapToSpeaker = capSpeaker
        if (autoSafeVolume) {
            refreshState(enforceVolumeRules = true)
        }
    }

    /**
     * Called directly from FocusAccessibilityService.onKeyEvent(KEYCODE_VOLUME_UP).
     * Returns true to consume the hardware key event and prevent volume from exceeding cap.
     */
    fun interceptVolumeUpKeyIfNeeded(): Boolean {
        val callActive = isCallOrVoiceActiveNow()
        val connected = hasConnectedHeadphones()
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val shouldBlock = VolumeCeilingMath.shouldInterceptVolumeUpKey(
            currentVolumeIndex = curVol,
            maxStreamVolume = maxVol,
            capPercent = currentCapPercent,
            isHeadphonesConnected = connected,
            strictVolumeLockEnabled = strictVolumeLockEnabled,
            autoSafeVolumeEnabled = autoSafeVolumeEnabled,
            isCallActive = callActive
        )
        if (shouldBlock) {
            val ceiling = VolumeCeilingMath.maxAllowedIndex(maxVol, currentCapPercent)
            if (curVol > ceiling) {
                clampStreamMusicTo(ceiling, showUi = true)
            }
            return true
        }
        return false
    }

    fun updateContinuousMinutes(minutes: Int) {
        _snapshot.value = _snapshot.value.copy(continuousListeningMinutes = minutes)
    }

    private fun hasConnectedHeadphones(): Boolean {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            .getOrDefault(emptyArray())
        return outputs.any { isHeadphoneType(it.type) }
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
            if (killSwitchActive || mediaPausedByGuard) {
                releaseAllAudioFocusImmediately()
            }
        } else if (killSwitchActive) {
            if (System.currentTimeMillis() >= killSwitchEndsAt && killSwitchEndsAt > 0L) {
                releaseAudioKillSwitch()
            } else if (curVol > 0) {
                clampStreamMusicTo(0, showUi = false)
                pct = 0
                showRateLimitedToast("Extreme Audio Lock active — media muted")
            }
        } else if (enforceVolumeRules && VolumeCeilingMath.shouldClamp(
                currentVolumeIndex = curVol,
                maxStreamVolume = maxVol,
                capPercent = currentCapPercent,
                isHeadphonesConnected = connected,
                applyCapToSpeaker = applyCapToSpeaker,
                autoSafeVolumeEnabled = autoSafeVolumeEnabled,
                isCallActive = false
            )
        ) {
            val targetVol = VolumeCeilingMath.maxAllowedIndex(maxVol, currentCapPercent)
            clampStreamMusicTo(targetVol, showUi = true)
            pct = ((targetVol.toFloat() / maxVol.toFloat()) * 100f).toInt().coerceIn(0, 100)
            showRateLimitedToast("Safe Ear Cap · $currentCapPercent% Max")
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
     * Call-Safe Media-Only Auto-Pause (Spotify, YouTube, Reels, X, Apple Music).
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
            clampStreamMusicTo(0, showUi = false)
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
                clampStreamMusicTo(previous.coerceIn(0, maxVol), showUi = false)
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

    private fun clampStreamMusicTo(volumeIndex: Int, showUi: Boolean) {
        if (isCallOrVoiceActiveNow()) return
        runCatching {
            val flags = if (showUi) AudioManager.FLAG_SHOW_UI else 0
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeIndex, flags)
        }
    }

    private fun showRateLimitedToast(message: String) {
        val now = System.currentTimeMillis()
        if (now - lastToastMillis > 3_000L) {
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

    companion object {
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
