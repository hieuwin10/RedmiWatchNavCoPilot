package com.redmiwatch.navcopilot.lab

import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.NavSourceMode
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBusImpl
import com.redmiwatch.navcopilot.fusion.DualNavFusionEngine
import com.redmiwatch.navcopilot.lab.model.LabLogTag
import com.redmiwatch.navcopilot.lab.simulator.BuiltInLabScenarios
import com.redmiwatch.navcopilot.lab.simulator.VietnamRouteReplayEngine
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import com.redmiwatch.navcopilot.watchrender.layer1.WatchNotificationPayload
import com.redmiwatch.navcopilot.watchrender.layer1.WatchNotificationPoster
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class LabFakeGatekeeper : WatchConnectionGatekeeper {
    override val isWatchConnected = MutableStateFlow(true)
    override val isLabBypassEnabled = MutableStateFlow(true)
    override val state = MutableStateFlow(GatekeeperState.ACTIVE_RIDE_CO_PILOT)
    override val connectedWatch: StateFlow<ConnectedWatchInfo?> = MutableStateFlow(null)
    override val isWatchConnectedFast: Boolean get() = true
    override fun setLabBypassEnabled(enabled: Boolean) { isLabBypassEnabled.value = enabled }
    override fun refreshBluetoothState() = Unit
    override fun onBluetoothEvent(action: String, deviceMac: String?, deviceName: String?, profileState: Int?) = Unit
    override fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean): Boolean = true
    override fun requestStartWristVoice(): Boolean = true
    override fun onWristVoiceFinished() = Unit
    override fun stopRideImmediately(reason: RideStopReason) = Unit
}

private class NoOpPoster : WatchNotificationPoster {
    val postedCount get() = posted
    private var posted = 0
    override fun ensureChannels() = Unit
    override fun hasPostPermission(): Boolean = true
    override fun post(payload: WatchNotificationPayload) { posted++ }
    override fun cancel(notificationId: Int) = Unit
}

class VietnamRouteReplayEngineTest {

    @Test
    fun scenarioSelectionStepResetAndLogFilteringWork() = runTest {
        var now = 10_000L
        val fusion = DualNavFusionEngine(backgroundScope, nowProvider = { now })
        val bus = CrossAppOrchestrationBusImpl()
        val poster = NoOpPoster()
        val dispatcher = MiFitnessNotificationDispatcher(LabFakeGatekeeper(), poster, settleDelayMs = 0L)
        val engine = VietnamRouteReplayEngine(backgroundScope, fusion, bus, dispatcher, nowProvider = { now })

        assertEquals(6, BuiltInLabScenarios.all.size)
        engine.selectScenario("sg_gnavi_vovankiet")
        assertEquals("sg_gnavi_vovankiet", engine.state.value.selectedScenarioId)
        assertEquals(0, engine.state.value.currentStepIndex)

        engine.stepNext()
        assertEquals(1, engine.state.value.currentStepIndex)
        assertEquals(NavSourceMode.GMAPS_ONLY, fusion.uiState.value.sourceMode)

        engine.setLogFilter(LabLogTag.THROTTLE)
        assertEquals(LabLogTag.THROTTLE, engine.state.value.logFilterTag)

        assertTrue(engine.fireQuickTestCard())
        assertEquals(1, poster.postedCount)

        engine.reset()
        assertEquals(0, engine.state.value.currentStepIndex)
    }

    @Test
    fun wynExpiryScenarioFallsBackFromWynToPhoneGps() = runTest {
        var now = 20_000L
        val fusion = DualNavFusionEngine(backgroundScope, nowProvider = { now })
        val bus = CrossAppOrchestrationBusImpl()
        val dispatcher = MiFitnessNotificationDispatcher(LabFakeGatekeeper(), NoOpPoster(), settleDelayMs = 0L)
        val engine = VietnamRouteReplayEngine(backgroundScope, fusion, bus, dispatcher, nowProvider = { now })

        engine.selectScenario("wyn_expiry_fallback")
        val total = engine.state.value.totalSteps
        repeat(total) {
            now += 1_000L
            engine.stepNext()
        }
        assertTrue(engine.state.value.logs.any { it.message.contains("WYN expired") })
        assertTrue(fusion.uiState.value.activeAlerts.isEmpty())
    }
}
