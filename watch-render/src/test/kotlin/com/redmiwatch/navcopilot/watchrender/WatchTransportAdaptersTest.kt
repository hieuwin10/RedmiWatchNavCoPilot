package com.redmiwatch.navcopilot.watchrender

import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import com.redmiwatch.navcopilot.watchrender.layer1.WatchNotificationPayload
import com.redmiwatch.navcopilot.watchrender.layer1.WatchNotificationPoster
import com.redmiwatch.navcopilot.watchrender.layer2.Gen2WatchfaceBinPackager
import com.redmiwatch.navcopilot.watchrender.layer2.GnaviWazeWatchRasterRenderer
import com.redmiwatch.navcopilot.watchrender.transport.FutureVelaWearOsAdapter
import com.redmiwatch.navcopilot.watchrender.transport.GadgetbridgeBleAdapter
import com.redmiwatch.navcopilot.watchrender.transport.MiFitnessModRpkAdapter
import com.redmiwatch.navcopilot.watchrender.transport.StockMiFitnessTextAdapter
import com.redmiwatch.navcopilot.watchrender.transport.TransportHealth
import com.redmiwatch.navcopilot.watchrender.transport.TransportKind
import com.redmiwatch.navcopilot.watchrender.transport.WatchTransportRegistry
import com.redmiwatch.navcopilot.watchrender.transport.WatchfacePhotoSyncAdapter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class TransportFakeGatekeeper : WatchConnectionGatekeeper {
    override val isWatchConnected = MutableStateFlow(true)
    override val isLabBypassEnabled = MutableStateFlow(false)
    override val state = MutableStateFlow(GatekeeperState.ACTIVE_RIDE_CO_PILOT)
    override val connectedWatch: StateFlow<ConnectedWatchInfo?> = MutableStateFlow(null)
    override val isWatchConnectedFast: Boolean get() = true
    override fun setLabBypassEnabled(enabled: Boolean) = Unit
    override fun refreshBluetoothState() = Unit
    override fun onBluetoothEvent(action: String, deviceMac: String?, deviceName: String?, profileState: Int?) = Unit
    override fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean): Boolean = true
    override fun requestStartWristVoice(): Boolean = true
    override fun onWristVoiceFinished() = Unit
    override fun stopRideImmediately(reason: RideStopReason) = Unit
}

private class TransportFakePoster : WatchNotificationPoster {
    var posted = 0
    override fun ensureChannels() = Unit
    override fun hasPostPermission(): Boolean = true
    override fun post(payload: WatchNotificationPayload) { posted++ }
    override fun cancel(notificationId: Int) = Unit
}

class WatchTransportAdaptersTest {

    @Test
    fun all5AdaptersRegisterSwitchAndRespectCapabilities() = runTest {
        val poster = TransportFakePoster()
        val dispatcher = MiFitnessNotificationDispatcher(TransportFakeGatekeeper(), poster, settleDelayMs = 0L)
        var capturedBin: ByteArray? = null
        var capturedRpkJson: String? = null
        var capturedGbAction: String? = null

        val stock = StockMiFitnessTextAdapter(dispatcher)
        val photoSync = WatchfacePhotoSyncAdapter(customExporter = { _, bin, _ ->
            capturedBin = bin
            true
        })
        val modRpk = MiFitnessModRpkAdapter(frameDispatched = { json, _ ->
            capturedRpkJson = json
            true
        })
        val gadgetbridge = GadgetbridgeBleAdapter(intentSender = { action, _ ->
            capturedGbAction = action
            true
        })
        val vela = FutureVelaWearOsAdapter()

        val registry = WatchTransportRegistry(listOf(stock, photoSync, modRpk, gadgetbridge, vela))
        assertEquals(5, registry.allAdapters().size)
        assertEquals(TransportKind.STOCK_MI_FITNESS_TEXT, registry.activeKind.value)

        val card = RenderedWatchTextCard("↱ 487m", listOf("Võ Văn Kiệt"), WatchCardScenario.STANDARD_MANEUVER, DispatchPriority.MILESTONE_NORMAL)
        assertTrue(stock.pushTextCard(card))
        assertEquals(1, poster.posted)

        val snap = TacticalNavSnapshot(
            timestampMs = 12345L,
            scenario = WatchCardScenario.STANDARD_MANEUVER,
            priority = DispatchPriority.MILESTONE_NORMAL,
            maneuver = ManeuverType.TURN_RIGHT,
            distanceToTurnMeters = 487,
            primaryStreetName = "Võ Văn Kiệt"
        )
        val frame = GnaviWazeWatchRasterRenderer().renderFrame(snap)

        assertTrue(registry.selectTransport(TransportKind.WATCHFACE_PHOTO_SYNC))
        assertTrue(photoSync.pushRasterFrame(frame, snap))
        assertNotNull(capturedBin)
        assertNotNull(Gen2WatchfaceBinPackager.parseAndVerifyHeader(capturedBin!!))
        assertTrue(photoSync.lastExportedBinSizeBytes > 0)

        assertTrue(modRpk.pushRasterFrame(frame, snap))
        assertTrue(capturedRpkJson!!.contains("\"w\":410"))

        assertTrue(gadgetbridge.pushTextCard(card))
        assertEquals(GadgetbridgeBleAdapter.ACTION_GADGETBRIDGE_NAV, capturedGbAction)

        assertFalse(vela.connect())
        assertTrue(vela.health.value is TransportHealth.Degraded)
    }
}
