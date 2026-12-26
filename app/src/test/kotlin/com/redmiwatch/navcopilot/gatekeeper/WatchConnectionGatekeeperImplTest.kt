package com.redmiwatch.navcopilot.gatekeeper

import android.bluetooth.BluetoothDevice
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WatchConnectionGatekeeperImplTest {

    private class FakePlatformBridge : GatekeeperPlatformBridge {
        var btEnabled: Boolean = true
        var bonded: List<BondedBtDeviceSnapshot> = emptyList()
        var standbyEnteredCount: Int = 0
        var startCount: Int = 0
        var lastStartReason: RideStartReason? = null
        var lastStartBypass: Boolean = false
        var stopCount: Int = 0

        override fun isBluetoothEnabled(): Boolean = btEnabled
        override fun getBondedDevicesSnapshot(): List<BondedBtDeviceSnapshot> = bonded
        override fun onWatchStandbyEntered() { standbyEnteredCount++ }
        override fun startOrchestratorService(reason: RideStartReason, labBypass: Boolean) {
            startCount++
            lastStartReason = reason
            lastStartBypass = labBypass
        }
        override fun stopOrchestratorService() { stopCount++ }
    }

    @Test
    fun matchesRedmiWatchByRegexAndModelAndIgnoresEarbuds() = runTest {
        val bridge = FakePlatformBridge().apply {
            bonded = listOf(
                BondedBtDeviceSnapshot("AA:BB:CC:00:00:01", "AirPods Pro", isHfpConnected = true, isGattConnected = false),
                BondedBtDeviceSnapshot("AA:BB:CC:00:00:02", "Redmi Watch 5 Lite", isHfpConnected = true, isGattConnected = false)
            )
        }
        val gk = WatchConnectionGatekeeperImpl(backgroundScope, { null }, bridge)
        gk.refreshBluetoothState()

        assertTrue(gk.isWatchConnectedFast)
        assertEquals(GatekeeperState.WATCH_CONNECTED_STANDBY, gk.state.value)
        assertEquals("AA:BB:CC:00:00:02", gk.connectedWatch.value?.macAddress)
        assertEquals(1, bridge.standbyEnteredCount)

        // Model code M2352W1 also matches
        bridge.bonded = listOf(
            BondedBtDeviceSnapshot("AA:BB:CC:00:00:03", "Xiaomi M2352W1", isHfpConnected = false, isGattConnected = true)
        )
        gk.refreshBluetoothState()
        assertEquals("AA:BB:CC:00:00:03", gk.connectedWatch.value?.macAddress)
    }

    @Test
    fun pinnedMacTakesPriorityOverDeviceName() = runTest {
        val bridge = FakePlatformBridge().apply {
            bonded = listOf(
                BondedBtDeviceSnapshot("11:22:33:44:55:66", "Custom Watch Name", isHfpConnected = true, isGattConnected = false),
                BondedBtDeviceSnapshot("AA:BB:CC:00:00:02", "Redmi Watch 5 Lite", isHfpConnected = true, isGattConnected = false)
            )
        }
        val gk = WatchConnectionGatekeeperImpl(backgroundScope, { "11:22:33:44:55:66" }, bridge)
        gk.refreshBluetoothState()

        assertEquals("11:22:33:44:55:66", gk.connectedWatch.value?.macAddress)
    }

    @Test
    fun blocksRideStartWhenDisconnectedAndAllowsWhenConnectedOrLabBypass() = runTest {
        val bridge = FakePlatformBridge()
        val gk = WatchConnectionGatekeeperImpl(backgroundScope, { null }, bridge)

        val blocked = gk.requestStartRide(RideStartReason.ZERO_API_HUD_LAUNCH, allowLabBypass = false)
        assertFalse(blocked)
        assertEquals(0, bridge.startCount)
        assertEquals(GatekeeperState.SLEEP_DISCONNECTED, gk.state.value)

        // Allowed with lab bypass
        val bypassed = gk.requestStartRide(RideStartReason.USB_BENCH_LAB_SIMULATION, allowLabBypass = true)
        assertTrue(bypassed)
        assertTrue(gk.isLabBypassEnabled.value)
        assertEquals(1, bridge.startCount)
        assertTrue(bridge.lastStartBypass)
        assertEquals(GatekeeperState.ACTIVE_RIDE_CO_PILOT, gk.state.value)

        // Turning lab bypass off while watch disconnected stops immediately
        gk.setLabBypassEnabled(false)
        assertEquals(GatekeeperState.SLEEP_DISCONNECTED, gk.state.value)
        assertEquals(1, bridge.stopCount)
    }

    @Test
    fun disconnectGracePeriodPreserves2sBlipAndTearsDownAfter3s() = runTest {
        val bridge = FakePlatformBridge().apply {
            bonded = listOf(
                BondedBtDeviceSnapshot("AA:BB:CC:00:00:99", "Redmi Watch 5 Lite", isHfpConnected = false, isGattConnected = false)
            )
        }
        val gk = WatchConnectionGatekeeperImpl(backgroundScope, { null }, bridge)

        gk.onBluetoothEvent(BluetoothDevice.ACTION_ACL_CONNECTED, "AA:BB:CC:00:00:99", "Redmi Watch 5 Lite", null)
        assertTrue(gk.requestStartRide(RideStartReason.GOOGLE_MAPS_NAVIGATION_DETECTED))
        assertEquals(GatekeeperState.ACTIVE_RIDE_CO_PILOT, gk.state.value)

        // ACL drops -> starts 3s grace period
        gk.onBluetoothEvent(BluetoothDevice.ACTION_ACL_DISCONNECTED, "AA:BB:CC:00:00:99", "Redmi Watch 5 Lite", null)
        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(GatekeeperState.ACTIVE_RIDE_CO_PILOT, gk.state.value)
        assertEquals(0, bridge.stopCount)

        // Reconnect before 3s cancels teardown
        gk.onBluetoothEvent(BluetoothDevice.ACTION_ACL_CONNECTED, "AA:BB:CC:00:00:99", "Redmi Watch 5 Lite", null)
        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(GatekeeperState.ACTIVE_RIDE_CO_PILOT, gk.state.value)

        // Drop again and stay disconnected >= 3s
        gk.onBluetoothEvent(BluetoothDevice.ACTION_ACL_DISCONNECTED, "AA:BB:CC:00:00:99", "Redmi Watch 5 Lite", null)
        advanceTimeBy(3_000L)
        runCurrent()
        assertEquals(GatekeeperState.SLEEP_DISCONNECTED, gk.state.value)
        assertNull(gk.connectedWatch.value)
        assertEquals(1, bridge.stopCount)
    }

    @Test
    fun destinationArrivedCooldownLasts5sThenReturnsToStandby() = runTest {
        val bridge = FakePlatformBridge().apply {
            bonded = listOf(
                BondedBtDeviceSnapshot("AA:BB:CC:00:00:10", "Redmi Watch 5 Lite", isHfpConnected = true, isGattConnected = false)
            )
        }
        val gk = WatchConnectionGatekeeperImpl(backgroundScope, { null }, bridge)
        gk.refreshBluetoothState()
        assertTrue(gk.requestStartRide(RideStartReason.ZERO_API_HUD_LAUNCH))

        gk.stopRideImmediately(RideStopReason.DESTINATION_ARRIVED)
        assertEquals(GatekeeperState.ARRIVAL_COOLDOWN, gk.state.value)

        advanceTimeBy(4_900L)
        runCurrent()
        assertEquals(GatekeeperState.ARRIVAL_COOLDOWN, gk.state.value)
        assertEquals(0, bridge.stopCount)

        advanceTimeBy(100L)
        runCurrent()
        assertEquals(GatekeeperState.WATCH_CONNECTED_STANDBY, gk.state.value)
        assertEquals(1, bridge.stopCount)
        assertNotNull(gk.connectedWatch.value)
    }

    @Test
    fun wristVoiceRestoresPriorRideOrStandbyState() = runTest {
        val bridge = FakePlatformBridge().apply {
            bonded = listOf(
                BondedBtDeviceSnapshot("AA:BB:CC:00:00:11", "Redmi Watch 5 Lite", isHfpConnected = true, isGattConnected = false)
            )
        }
        val gk = WatchConnectionGatekeeperImpl(backgroundScope, { null }, bridge)
        assertFalse(gk.requestStartWristVoice())

        gk.refreshBluetoothState()
        assertTrue(gk.requestStartWristVoice())
        assertEquals(GatekeeperState.ACTIVE_WRIST_VOICE_SCO, gk.state.value)
        gk.onWristVoiceFinished()
        assertEquals(GatekeeperState.WATCH_CONNECTED_STANDBY, gk.state.value)

        assertTrue(gk.requestStartRide(RideStartReason.ZERO_API_HUD_LAUNCH))
        assertTrue(gk.requestStartWristVoice())
        assertEquals(GatekeeperState.ACTIVE_WRIST_VOICE_SCO, gk.state.value)
        gk.onWristVoiceFinished()
        assertEquals(GatekeeperState.ACTIVE_RIDE_CO_PILOT, gk.state.value)
    }
}
