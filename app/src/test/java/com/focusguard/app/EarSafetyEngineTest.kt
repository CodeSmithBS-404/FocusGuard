package com.focusguard.app

import com.focusguard.app.domain.ear.EarAction
import com.focusguard.app.domain.ear.EarSafetyEngine
import com.focusguard.app.domain.ear.VolumeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EarSafetyEngineTest {

    @Test
    fun classifiesWhoVolumeZonesAccurately() {
        val engine = EarSafetyEngine()
        assertEquals(VolumeZone.SAFE, engine.classifyVolume(60))
        assertEquals(VolumeZone.CAUTION, engine.classifyVolume(61))
        assertEquals(VolumeZone.CAUTION, engine.classifyVolume(79))
        assertEquals(VolumeZone.DANGER, engine.classifyVolume(80))
    }

    @Test
    fun ignoresSilentOrSpeakerPlayback() {
        val engine = EarSafetyEngine()
        val res = engine.onAudioTick(
            nowMillis = 1000L, deltaSeconds = 3600L,
            headphonesConnected = false, isAudioPlaying = true,
            volumePercent = 95, extremeEarGuardEnabled = true, forceCooldownEnabled = true
        )
        assertEquals(0L, res.dangerDeltaSec)
        assertTrue(res.action is EarAction.None)
    }

    @Test
    fun triggersHighVolumeWarningAfterThreeMinutesInDangerZone() {
        val engine = EarSafetyEngine()
        val r1 = engine.onAudioTick(1000L, 120L, true, true, 85, false, false)
        assertTrue(r1.action is EarAction.None)
        val r2 = engine.onAudioTick(2000L, 60L, true, true, 85, false, false)
        assertTrue(r2.action is EarAction.HighVolumeWarning)
    }

    @Test
    fun triggersEarRestBreakOrForceCutoffAtSixtyMinutes() {
        val engine = EarSafetyEngine()
        val res = engine.onAudioTick(1000L, 60 * 60L, true, true, 50, false, true)
        assertTrue(res.action is EarAction.ForceEarCooldownCutoff)
    }
}
