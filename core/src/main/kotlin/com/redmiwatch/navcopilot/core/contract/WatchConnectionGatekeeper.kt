package com.redmiwatch.navcopilot.core.contract

import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import kotlinx.coroutines.flow.StateFlow

enum class RideStartReason {
    GOOGLE_MAPS_NAVIGATION_DETECTED,
    WAZE_MOD_ACTIVE_DETECTED,
    ZERO_API_HUD_LAUNCH,
    VEHICLE_INTERCOM_BT_CONNECTED,
    USB_BENCH_LAB_SIMULATION
}

enum class RideStopReason {
    WATCH_BLUETOOTH_DISCONNECTED,
    DESTINATION_ARRIVED,
    NAVIGATION_NOTIFICATION_DISMISSED,
    USER_MANUAL_STOP
}

interface WatchConnectionGatekeeper {
    val isWatchConnectedFast: Boolean
    val isWatchConnected: StateFlow<Boolean>
    val isLabBypassEnabled: StateFlow<Boolean>
    val state: StateFlow<GatekeeperState>
    val connectedWatch: StateFlow<ConnectedWatchInfo?>

    fun setLabBypassEnabled(enabled: Boolean)
    fun refreshBluetoothState()
    fun onBluetoothEvent(action: String, deviceMac: String?, deviceName: String?, profileState: Int?)
    fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean = false): Boolean
    fun requestStartWristVoice(): Boolean
    fun onWristVoiceFinished()
    fun stopRideImmediately(reason: RideStopReason)
}

/** Provider implemented by Application so :bridge and feature modules avoid depending on :app. */
interface WatchConnectionGatekeeperProvider {
    val gatekeeper: WatchConnectionGatekeeper
}

