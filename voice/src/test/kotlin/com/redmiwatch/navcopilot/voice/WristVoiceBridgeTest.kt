package com.redmiwatch.navcopilot.voice

import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.contract.WristTriggerSource
import com.redmiwatch.navcopilot.core.contract.WristVoiceSessionState
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.GeminiWatchCardPayload
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.voice.sco.BluetoothScoAudioController
import com.redmiwatch.navcopilot.voice.sco.ScoAudioPlatform
import com.redmiwatch.navcopilot.voice.tts.SmartTtsMixer
import com.redmiwatch.navcopilot.voice.tts.TtsPlatformEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class VoiceFakeGatekeeper(
    connected: Boolean = true
) : WatchConnectionGatekeeper {
    override val isWatchConnected = MutableStateFlow(connected)
    override val isLabBypassEnabled = MutableStateFlow(false)
    override val state = MutableStateFlow(if (connected) GatekeeperState.ACTIVE_RIDE_CO_PILOT else GatekeeperState.SLEEP_DISCONNECTED)
    override val connectedWatch: StateFlow<ConnectedWatchInfo?> = MutableStateFlow(null)
    override val isWatchConnectedFast: Boolean get() = isWatchConnected.value
    var startVoiceCalls = 0
    var finishVoiceCalls = 0

    override fun setLabBypassEnabled(enabled: Boolean) { isLabBypassEnabled.value = enabled }
    override fun refreshBluetoothState() = Unit
    override fun onBluetoothEvent(action: String, deviceMac: String?, deviceName: String?, profileState: Int?) = Unit
    override fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean): Boolean = true
    override fun requestStartWristVoice(): Boolean {
        if (!isWatchConnectedFast && !isLabBypassEnabled.value) return false
        startVoiceCalls++
        state.value = GatekeeperState.ACTIVE_WRIST_VOICE_SCO
        return true
    }
    override fun onWristVoiceFinished() {
        finishVoiceCalls++
        state.value = if (isWatchConnectedFast) GatekeeperState.ACTIVE_RIDE_CO_PILOT else GatekeeperState.SLEEP_DISCONNECTED
    }
    override fun stopRideImmediately(reason: RideStopReason) = Unit
}

private class FakeFgsController(val events: MutableList<String>) : WristVoiceFgsController {
    override fun startVoiceFgs() { events.add("FGS_START") }
    override fun stopVoiceFgs() { events.add("FGS_STOP") }
}

private class RecordingScoPlatform(val events: MutableList<String>) : ScoAudioPlatform {
    override fun isWatchScoDeviceAvailable(expectedWatchAddressOrName: String?): Boolean = true
    override fun describeScoDevice(expectedWatchAddressOrName: String?): String = "Redmi Watch 5 Lite"
    override suspend fun openSco(expectedWatchAddressOrName: String?, timeoutMs: Long): Boolean {
        events.add("SCO_OPEN")
        return true
    }
    override fun closeSco() { events.add("SCO_CLOSE") }
    override fun playReadyEarcon() { events.add("EARCON") }
    override suspend fun recordPcm16kWithVad(maxDurationMs: Long, onRmsDbfs: (Float) -> Unit): ByteArray {
        events.add("MIC_RECORD")
        onRmsDbfs(-20f)
        return ByteArray(6_400)
    }
    override suspend fun playPcm16kOnVoiceCall(pcmBytes: ByteArray): Boolean {
        events.add("PCM_PLAY")
        return true
    }
}

private class RecordingTtsEngine(val events: MutableList<String>) : TtsPlatformEngine {
    override val isReady: Boolean = true
    override fun requestDuckingFocus(routeToWatchScoSpeaker: Boolean): Any {
        events.add("TTS_FOCUS")
        return "tok"
    }
    override fun abandonDuckingFocus(token: Any?) { events.add("TTS_ABANDON") }
    override suspend fun speakAndAwait(textVi: String, routeToWatchScoSpeaker: Boolean, flushQueue: Boolean, maxWaitMs: Long): Boolean {
        events.add("TTS_SPEAK")
        return true
    }
    override fun stop() = Unit
    override fun shutdown() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class WristVoiceBridgeTest {

    @Test
    fun fullCycleStartsFgsBeforeScoDispatchesCardSpeaksAndCleansUpInFinally() = runTest {
        val events = mutableListOf<String>()
        val gate = VoiceFakeGatekeeper(connected = true)
        val sco = BluetoothScoAudioController(RecordingScoPlatform(events), backgroundScope)
        val tts = SmartTtsMixer(RecordingTtsEngine(events))
        val fgs = FakeFgsController(events)
        val dispatchedCards = mutableListOf<TacticalNavSnapshot>()
        val launchedPois = mutableListOf<String>()

        val bridge = WristVoiceBridge(
            scope = backgroundScope,
            gatekeeper = gate,
            scoController = sco,
            ttsMixer = tts,
            fgsController = fgs,
            geminiClient = object : RideAwareGeminiClient {
                override suspend fun askWithAudioPcm16k(
                    pcm16kMonoBytes: ByteArray,
                    latestNavSnapshot: TacticalNavSnapshot?
                ): GeminiWatchCardPayload {
                    events.add("GEMINI_ASK")
                    return GeminiWatchCardPayload(
                        sessionId = "s1",
                        pageIndex = 1,
                        totalPages = 1,
                        promptSummary = "Chỉ đường tới quán phở",
                        cleanAnswerText = "Phở Hòa 260C Pasteur",
                        extractedPoiName = "Phở Hòa Pasteur",
                        spokenReplyVi = "Đang chỉ đường tới Phở Hòa Pasteur."
                    )
                }

                override fun launchZeroApiNavigationToPoi(poiQuery: String) {
                    launchedPois.add(poiQuery)
                }
            },
            onDispatchGeminiCard = { snap ->
                events.add("WATCH_CARD")
                dispatchedCards.add(snap)
            },
            earconSettleDelayMs = 0L
        )

        bridge.onWristTriggerActivated(WristTriggerSource.WATCH_MEDIA_NEXT)
        runCurrent()

        // Verify strict Android 14/15 FGS Microphone ordering: FGS_START < SCO_OPEN < MIC_RECORD ... < SCO_CLOSE < FGS_STOP
        assertTrue(events.indexOf("FGS_START") < events.indexOf("SCO_OPEN"))
        assertTrue(events.indexOf("SCO_OPEN") < events.indexOf("MIC_RECORD"))
        assertTrue(events.indexOf("TTS_SPEAK") < events.indexOf("SCO_CLOSE"))
        assertTrue(events.indexOf("SCO_CLOSE") < events.indexOf("FGS_STOP"))

        assertEquals(WatchCardScenario.GEMINI_ANSWER, dispatchedCards.single().scenario)
        assertEquals(listOf("Phở Hòa Pasteur"), launchedPois)
        assertEquals(1, gate.startVoiceCalls)
        assertEquals(1, gate.finishVoiceCalls)
        assertFalse(sco.isScoActive.value)
        assertEquals(WristVoiceSessionState.Idle, bridge.sessionState.value)
    }

    @Test
    fun loopbackTestAndMagicDryRunWorkAndReleaseCleanly() = runTest {
        val events = mutableListOf<String>()
        val gate = VoiceFakeGatekeeper(connected = true)
        val sco = BluetoothScoAudioController(RecordingScoPlatform(events), backgroundScope)
        val tts = SmartTtsMixer(RecordingTtsEngine(events))
        val fgs = FakeFgsController(events)

        val bridge = WristVoiceBridge(
            scope = backgroundScope,
            gatekeeper = gate,
            scoController = sco,
            ttsMixer = tts,
            fgsController = fgs,
            geminiClient = LocalRideAwareGeminiClient {},
            earconSettleDelayMs = 0L
        )

        val result = bridge.runWatchMicSpeakerScoLoopbackTest()
        assertTrue(result.success)
        assertTrue(result.releasedCleanly)
        assertEquals(6_400, result.capturedBytes)
        assertTrue(events.contains("PCM_PLAY"))
        assertEquals("FGS_STOP", events.last())

        // Dry run ignores normal numbers and triggers on *999 after 250ms settle delay
        assertFalse(bridge.dryRunCallRedirection("0901234567"))
        events.clear()
        assertTrue(bridge.dryRunCallRedirection("*999"))
        advanceTimeBy(300L)
        runCurrent()
        assertTrue(events.contains("FGS_START"))
        assertEquals("FGS_STOP", events.last())
    }
}
