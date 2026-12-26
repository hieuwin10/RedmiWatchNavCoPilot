package com.redmiwatch.navcopilot.voice

import com.redmiwatch.navcopilot.voice.sco.BluetoothScoAudioController
import com.redmiwatch.navcopilot.voice.sco.ScoAudioPlatform
import com.redmiwatch.navcopilot.voice.sco.VadEnergyCalculator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeScoPlatform(
    var openResult: Boolean = true,
    var recordedBytes: ByteArray = ByteArray(4_000)
) : ScoAudioPlatform {
    var openCalls = 0
    var closeCalls = 0
    var earconCalls = 0
    var playCalls = 0

    override fun isWatchScoDeviceAvailable(expectedWatchAddressOrName: String?): Boolean = openResult
    override fun describeScoDevice(expectedWatchAddressOrName: String?): String = "Redmi Watch 5 Lite (Fake SCO)"
    override suspend fun openSco(expectedWatchAddressOrName: String?, timeoutMs: Long): Boolean {
        openCalls++
        return openResult
    }
    override fun closeSco() { closeCalls++ }
    override fun playReadyEarcon() { earconCalls++ }
    override suspend fun recordPcm16kWithVad(maxDurationMs: Long, onRmsDbfs: (Float) -> Unit): ByteArray {
        onRmsDbfs(-18f)
        return recordedBytes
    }
    override suspend fun playPcm16kOnVoiceCall(pcmBytes: ByteArray): Boolean {
        playCalls++
        return true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BluetoothScoAudioControllerTest {

    @Test
    fun vadCalculatorComputesRmsDbfsAndDetectsTrailingSilence() {
        val silence = ShortArray(160) { 0 }
        assertEquals(0.0, VadEnergyCalculator.computeRms(silence, 160), 0.001)
        assertEquals(-60f, VadEnergyCalculator.rmsToDbfs(0.0), 0.01f)

        val loud = ShortArray(160) { 2_000 }
        val rms = VadEnergyCalculator.computeRms(loud, 160)
        assertTrue(rms > VadEnergyCalculator.VAD_SILENCE_THRESHOLD_RMS)
        assertTrue(VadEnergyCalculator.rmsToDbfs(rms) > -30f)

        // Speech starts at t=500ms -> should not stop
        val s1 = VadEnergyCalculator.shouldStopRecording(rms, 500L, 0L, false, 0L)
        assertFalse(s1.first)
        assertTrue(s1.second)
        assertEquals(500L, s1.third)

        // Silence 1000ms after speech (< 1400ms) -> keep recording
        val s2 = VadEnergyCalculator.shouldStopRecording(50.0, 1_500L, 0L, true, 500L)
        assertFalse(s2.first)

        // Silence 1500ms after speech (>= 1400ms) -> stop!
        val s3 = VadEnergyCalculator.shouldStopRecording(50.0, 2_000L, 0L, true, 500L)
        assertTrue(s3.first)

        // Max duration reached -> stop even during speech
        val s4 = VadEnergyCalculator.shouldStopRecording(rms, 8_600L, 0L, true, 8_500L)
        assertTrue(s4.first)
    }

    @Test
    fun hardWatchdogReleasesScoAutomaticallyWhenCallerForgets() = runTest {
        val platform = FakeScoPlatform(openResult = true)
        val controller = BluetoothScoAudioController(
            platform = platform,
            watchdogScope = backgroundScope,
            maxWatchdogMs = 5_000L
        )

        assertTrue(controller.acquireWatchSco("AA:BB:CC:DD:EE:FF"))
        assertTrue(controller.isScoActive.value)
        assertEquals(1, platform.openCalls)

        advanceTimeBy(5_100L)
        runCurrent()
        assertFalse(controller.isScoActive.value)
        assertEquals(1, platform.closeCalls)
    }

    @Test
    fun failedAcquireCleansUpImmediately() = runTest {
        val platform = FakeScoPlatform(openResult = false)
        val controller = BluetoothScoAudioController(platform, backgroundScope)

        assertFalse(controller.acquireWatchSco())
        assertFalse(controller.isScoActive.value)
        assertEquals(1, platform.closeCalls)
    }
}
