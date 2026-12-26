package com.redmiwatch.navcopilot.watchrender

import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import com.redmiwatch.navcopilot.watchrender.layer1.WatchNotificationPayload
import com.redmiwatch.navcopilot.watchrender.layer1.WatchNotificationPoster
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeGatekeeper(
    connected: Boolean = true,
    labBypass: Boolean = false
) : WatchConnectionGatekeeper {
    override val isWatchConnected = MutableStateFlow(connected)
    override val isLabBypassEnabled = MutableStateFlow(labBypass)
    override val state = MutableStateFlow(if (connected) GatekeeperState.ACTIVE_RIDE_CO_PILOT else GatekeeperState.SLEEP_DISCONNECTED)
    override val connectedWatch: StateFlow<ConnectedWatchInfo?> = MutableStateFlow(null)
    override val isWatchConnectedFast: Boolean get() = isWatchConnected.value
    override fun setLabBypassEnabled(enabled: Boolean) { isLabBypassEnabled.value = enabled }
    override fun refreshBluetoothState() = Unit
    override fun onBluetoothEvent(action: String, deviceMac: String?, deviceName: String?, profileState: Int?) = Unit
    override fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean): Boolean = isWatchConnectedFast || (allowLabBypass && isLabBypassEnabled.value)
    override fun requestStartWristVoice(): Boolean = isWatchConnectedFast
    override fun onWristVoiceFinished() = Unit
    override fun stopRideImmediately(reason: RideStopReason) = Unit
}

private class FakePoster(var hasPermission: Boolean = true) : WatchNotificationPoster {
    val events = mutableListOf<String>()
    val posted = mutableListOf<WatchNotificationPayload>()
    val cancelled = mutableListOf<Int>()
    var channelsEnsured = false

    override fun ensureChannels() { channelsEnsured = true }
    override fun hasPostPermission(): Boolean = hasPermission
    override fun post(payload: WatchNotificationPayload) {
        events.add("POST:${payload.notificationId}")
        posted.add(payload)
    }
    override fun cancel(notificationId: Int) {
        events.add("CANCEL:$notificationId")
        cancelled.add(notificationId)
    }
}

class MiFitnessNotificationDispatcherTest {

    private fun navCard(title: String = "↱ 487m • Rẽ phải") = RenderedWatchTextCard(
        title = title,
        bodyLines = listOf("🛣️ [GM] Võ Văn Kiệt", "⭕50 🔵30km/h"),
        scenario = WatchCardScenario.STANDARD_MANEUVER,
        priority = DispatchPriority.MILESTONE_NORMAL
    )

    @Test
    fun pingPongsNavSlotsCancelsBeforePostTogglesNonceAndNeverOngoing() = runTest {
        val gate = FakeGatekeeper(connected = true)
        val poster = FakePoster()
        val dispatcher = MiFitnessNotificationDispatcher(gate, poster, settleDelayMs = 0L)

        assertTrue(poster.channelsEnsured)
        assertTrue(dispatcher.dispatchToWatch(navCard("First")))
        assertTrue(dispatcher.dispatchToWatch(navCard("Second")))

        assertEquals(MiFitnessNotificationDispatcher.NAV_SLOT_A, poster.posted[0].notificationId)
        assertEquals(MiFitnessNotificationDispatcher.NAV_SLOT_B, poster.posted[1].notificationId)

        // Cancel previous slot before posting next slot
        assertEquals("CANCEL:2102", poster.events[0])
        assertEquals("POST:2101", poster.events[1])
        assertEquals("CANCEL:2101", poster.events[2])
        assertEquals("POST:2102", poster.events[3])

        // Non-ongoing & non-local-only invariant for Stock Mi Fitness forwarding
        poster.posted.forEach { payload ->
            assertFalse(payload.isOngoing)
            assertFalse(payload.isLocalOnly)
        }

        // ZWSP/ZWNJ nonce alternates
        val s1 = poster.posted[0].bigTextWithNonce.last().toString()
        val s2 = poster.posted[1].bigTextWithNonce.last().toString()
        assertTrue(s1 != s2)
        assertTrue(s1 == MiFitnessNotificationDispatcher.NONCE_ZWSP || s1 == MiFitnessNotificationDispatcher.NONCE_ZWNJ)
        assertTrue(s2 == MiFitnessNotificationDispatcher.NONCE_ZWSP || s2 == MiFitnessNotificationDispatcher.NONCE_ZWNJ)
    }

    @Test
    fun silentRestoreClearsPreemptSlotsAndUsesSilentRestoreChannel() = runTest {
        val gate = FakeGatekeeper(connected = true)
        val poster = FakePoster()
        val dispatcher = MiFitnessNotificationDispatcher(gate, poster, settleDelayMs = 0L)

        assertTrue(dispatcher.dispatchToWatch(navCard(), shouldVibrate = false, isSilentRestore = true))
        val posted = poster.posted.single()
        assertTrue(posted.isSilent)
        assertEquals(MiFitnessNotificationDispatcher.CHANNEL_WATCH_SILENT_RESTORE, posted.channelId)
        assertTrue(poster.cancelled.contains(MiFitnessNotificationDispatcher.HAZARD_SLOT_A))
        assertTrue(poster.cancelled.contains(MiFitnessNotificationDispatcher.HAZARD_SLOT_B))
        assertTrue(poster.cancelled.contains(MiFitnessNotificationDispatcher.GEMINI_SLOT_A))
        assertTrue(poster.cancelled.contains(MiFitnessNotificationDispatcher.GEMINI_SLOT_B))
    }

    @Test
    fun blocksWhenDisconnectedWithoutLabBypassAndRespectsPermission() = runTest {
        val gate = FakeGatekeeper(connected = false, labBypass = false)
        val poster = FakePoster(hasPermission = true)
        val dispatcher = MiFitnessNotificationDispatcher(gate, poster, settleDelayMs = 0L)

        assertFalse(dispatcher.dispatchToWatch(navCard()))
        assertTrue(poster.posted.isEmpty())

        gate.setLabBypassEnabled(true)
        assertTrue(dispatcher.dispatchToWatch(navCard()))
        assertEquals(1, poster.posted.size)

        poster.hasPermission = false
        assertFalse(dispatcher.dispatchToWatch(navCard()))
        assertEquals(1, poster.posted.size)
    }
}
