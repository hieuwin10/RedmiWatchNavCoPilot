package com.redmiwatch.navcopilot.gatekeeper

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.redmiwatch.navcopilot.bridge.listener.NotificationListenerRebindWatchdog
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.service.CoPilotOrchestratorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BondedBtDeviceSnapshot(
    val address: String,
    val name: String?,
    val isHfpConnected: Boolean,
    val isGattConnected: Boolean
)

interface GatekeeperPlatformBridge {
    fun isBluetoothEnabled(): Boolean
    fun getBondedDevicesSnapshot(): List<BondedBtDeviceSnapshot>
    fun onWatchStandbyEntered()
    fun startOrchestratorService(reason: RideStartReason, labBypass: Boolean)
    fun stopOrchestratorService()
}

@SuppressLint("MissingPermission")
class AndroidGatekeeperPlatformBridge(
    private val appContext: Context,
    private val onHeadsetProxyChanged: () -> Unit = {}
) : GatekeeperPlatformBridge {

    private val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val btAdapter: BluetoothAdapter? get() = btManager?.adapter

    @Volatile
    private var headsetProxy: BluetoothHeadset? = null

    init {
        runCatching {
            btAdapter?.getProfileProxy(appContext, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.HEADSET) {
                        headsetProxy = proxy as BluetoothHeadset
                        onHeadsetProxyChanged()
                    }
                }

                override fun onServiceDisconnected(profile: Int) {
                    if (profile == BluetoothProfile.HEADSET) {
                        headsetProxy = null
                        onHeadsetProxyChanged()
                    }
                }
            }, BluetoothProfile.HEADSET)
        }
    }

    override fun isBluetoothEnabled(): Boolean = runCatching {
        btAdapter?.isEnabled == true
    }.getOrDefault(false)

    override fun getBondedDevicesSnapshot(): List<BondedBtDeviceSnapshot> {
        val adapter = btAdapter ?: return emptyList()
        val gattConnectedAddresses = runCatching {
            btManager?.getConnectedDevices(BluetoothProfile.GATT)
                ?.map { it.address.uppercase() }
                ?.toSet()
                .orEmpty()
        }.getOrDefault(emptySet())

        return runCatching {
            adapter.bondedDevices.orEmpty().map { device ->
                val hfpConnected = runCatching {
                    headsetProxy?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED
                }.getOrDefault(false)
                BondedBtDeviceSnapshot(
                    address = device.address,
                    name = runCatching { device.name }.getOrNull(),
                    isHfpConnected = hfpConnected,
                    isGattConnected = gattConnectedAddresses.contains(device.address.uppercase())
                )
            }
        }.getOrDefault(emptyList())
    }

    override fun onWatchStandbyEntered() {
        NotificationListenerRebindWatchdog.ensureBoundIfPermitted(appContext)
    }

    override fun startOrchestratorService(reason: RideStartReason, labBypass: Boolean) {
        val intent = Intent(appContext, CoPilotOrchestratorService::class.java).apply {
            action = CoPilotOrchestratorService.ACTION_START_RIDE
            putExtra(CoPilotOrchestratorService.EXTRA_REASON, reason.name)
            putExtra(CoPilotOrchestratorService.EXTRA_LAB_BYPASS, labBypass)
        }
        ContextCompat.startForegroundService(appContext, intent)
    }

    override fun stopOrchestratorService() {
        appContext.stopService(Intent(appContext, CoPilotOrchestratorService::class.java))
    }
}

class WatchConnectionGatekeeperImpl(
    private val appScope: CoroutineScope,
    private val pinnedMacProvider: () -> String?,
    private val platformBridge: GatekeeperPlatformBridge
) : WatchConnectionGatekeeper {

    constructor(
        appContext: Context,
        appScope: CoroutineScope,
        pinnedMacProvider: () -> String?
    ) : this(
        appScope = appScope,
        pinnedMacProvider = pinnedMacProvider,
        platformBridge = LateBoundAndroidBridge.create(appContext)
    ) {
        (platformBridge as? LateBoundAndroidBridge)?.bindRefresh { refreshBluetoothState() }
    }

    private class LateBoundAndroidBridge(appContext: Context) : GatekeeperPlatformBridge {
        @Volatile
        private var refreshCallback: (() -> Unit)? = null

        private val delegate = AndroidGatekeeperPlatformBridge(
            appContext = appContext,
            onHeadsetProxyChanged = { refreshCallback?.invoke() }
        )

        fun bindRefresh(cb: () -> Unit) {
            refreshCallback = cb
        }

        override fun isBluetoothEnabled(): Boolean = delegate.isBluetoothEnabled()
        override fun getBondedDevicesSnapshot(): List<BondedBtDeviceSnapshot> = delegate.getBondedDevicesSnapshot()
        override fun onWatchStandbyEntered() = delegate.onWatchStandbyEntered()
        override fun startOrchestratorService(reason: RideStartReason, labBypass: Boolean) =
            delegate.startOrchestratorService(reason, labBypass)
        override fun stopOrchestratorService() = delegate.stopOrchestratorService()

        companion object {
            fun create(appContext: Context): LateBoundAndroidBridge = LateBoundAndroidBridge(appContext)
        }
    }

    companion object {
        internal val REDMI_WATCH_5_LITE_REGEX =
            Regex("(?i).*(redmi\\s*watch\\s*5\\s*lite|m2352w1).*")

        const val DISCONNECT_GRACE_MS = 3_000L
        const val ARRIVAL_COOLDOWN_MS = 5_000L
    }

    @Volatile
    override var isWatchConnectedFast: Boolean = false
        private set

    private val _isWatchConnected = MutableStateFlow(false)
    override val isWatchConnected: StateFlow<Boolean> = _isWatchConnected.asStateFlow()

    private val _isLabBypassEnabled = MutableStateFlow(false)
    override val isLabBypassEnabled: StateFlow<Boolean> = _isLabBypassEnabled.asStateFlow()

    private val _state = MutableStateFlow(GatekeeperState.SLEEP_DISCONNECTED)
    override val state: StateFlow<GatekeeperState> = _state.asStateFlow()

    private val _connectedWatch = MutableStateFlow<ConnectedWatchInfo?>(null)
    override val connectedWatch: StateFlow<ConnectedWatchInfo?> = _connectedWatch.asStateFlow()

    private var disconnectDebounceJob: Job? = null
    private var arrivalCooldownJob: Job? = null
    private var wasRideActiveBeforeVoice: Boolean = false
    private val activeAclMacs = mutableSetOf<String>()

    override fun setLabBypassEnabled(enabled: Boolean) {
        _isLabBypassEnabled.value = enabled
        if (!enabled && !isWatchConnectedFast) {
            applyWatchDisconnectedImmediate()
        }
    }

    private fun isTargetRedmiWatch(device: BondedBtDeviceSnapshot): Boolean {
        val pinned = pinnedMacProvider()?.trim()
        if (!pinned.isNullOrBlank()) {
            return device.address.equals(pinned, ignoreCase = true)
        }
        return REDMI_WATCH_5_LITE_REGEX.matches(device.name.orEmpty())
    }

    override fun refreshBluetoothState() {
        if (!platformBridge.isBluetoothEnabled()) {
            if (!_isLabBypassEnabled.value) {
                applyWatchDisconnectedImmediate()
            } else {
                isWatchConnectedFast = false
                _isWatchConnected.value = false
                _connectedWatch.value = null
            }
            return
        }

        val targetDevice = platformBridge.getBondedDevicesSnapshot()
            .firstOrNull { isTargetRedmiWatch(it) }

        if (targetDevice == null) {
            if (!_isLabBypassEnabled.value) {
                applyWatchDisconnectedImmediate()
            } else {
                isWatchConnectedFast = false
                _isWatchConnected.value = false
                _connectedWatch.value = null
            }
            return
        }

        val aclTracked = synchronized(activeAclMacs) {
            activeAclMacs.contains(targetDevice.address.uppercase())
        }
        val hfpConnected = targetDevice.isHfpConnected
        val gattConnected = targetDevice.isGattConnected

        if (hfpConnected || gattConnected || aclTracked) {
            disconnectDebounceJob?.cancel()
            val info = ConnectedWatchInfo(
                macAddress = targetDevice.address,
                deviceName = targetDevice.name ?: "Redmi Watch 5 Lite",
                isHfpConnected = hfpConnected,
                isAclConnected = gattConnected || aclTracked || hfpConnected,
                connectedSinceEpochMs = _connectedWatch.value?.connectedSinceEpochMs
                    ?: System.currentTimeMillis()
            )
            _connectedWatch.value = info
            isWatchConnectedFast = true
            _isWatchConnected.value = true

            if (_state.value == GatekeeperState.SLEEP_DISCONNECTED) {
                _state.value = GatekeeperState.WATCH_CONNECTED_STANDBY
                platformBridge.onWatchStandbyEntered()
            }
        } else if (!_isLabBypassEnabled.value) {
            scheduleWatchDisconnectTeardown()
        } else {
            isWatchConnectedFast = false
            _isWatchConnected.value = false
            _connectedWatch.value = null
        }
    }

    override fun onBluetoothEvent(
        action: String,
        deviceMac: String?,
        deviceName: String?,
        profileState: Int?
    ) {
        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                if (!deviceMac.isNullOrBlank()) {
                    synchronized(activeAclMacs) { activeAclMacs.add(deviceMac.uppercase()) }
                }
                refreshBluetoothState()
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                if (!deviceMac.isNullOrBlank()) {
                    synchronized(activeAclMacs) { activeAclMacs.remove(deviceMac.uppercase()) }
                }
                refreshBluetoothState()
            }
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothAdapter.ACTION_STATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED -> {
                refreshBluetoothState()
            }
        }
    }

    override fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean): Boolean {
        val effectiveBypass = allowLabBypass || _isLabBypassEnabled.value
        if (!isWatchConnectedFast && !effectiveBypass) {
            return false
        }
        if (allowLabBypass && !_isLabBypassEnabled.value) {
            _isLabBypassEnabled.value = true
        }
        arrivalCooldownJob?.cancel()
        _state.value = GatekeeperState.ACTIVE_RIDE_CO_PILOT
        platformBridge.startOrchestratorService(reason = reason, labBypass = effectiveBypass)
        return true
    }

    override fun requestStartWristVoice(): Boolean {
        if (!isWatchConnectedFast && !_isLabBypassEnabled.value) return false
        wasRideActiveBeforeVoice = (_state.value == GatekeeperState.ACTIVE_RIDE_CO_PILOT)
        _state.value = GatekeeperState.ACTIVE_WRIST_VOICE_SCO
        return true
    }

    override fun onWristVoiceFinished() {
        if (!isWatchConnectedFast && !_isLabBypassEnabled.value) {
            applyWatchDisconnectedImmediate()
            return
        }
        _state.value = if (wasRideActiveBeforeVoice) {
            GatekeeperState.ACTIVE_RIDE_CO_PILOT
        } else if (isWatchConnectedFast) {
            GatekeeperState.WATCH_CONNECTED_STANDBY
        } else {
            GatekeeperState.SLEEP_DISCONNECTED
        }
        wasRideActiveBeforeVoice = false
    }

    override fun stopRideImmediately(reason: RideStopReason) {
        when (reason) {
            RideStopReason.DESTINATION_ARRIVED -> {
                _state.value = GatekeeperState.ARRIVAL_COOLDOWN
                arrivalCooldownJob?.cancel()
                arrivalCooldownJob = appScope.launch {
                    delay(ARRIVAL_COOLDOWN_MS)
                    haltAllServicesToZeroBattery()
                    _state.value = if (isWatchConnectedFast) {
                        GatekeeperState.WATCH_CONNECTED_STANDBY
                    } else {
                        GatekeeperState.SLEEP_DISCONNECTED
                    }
                }
            }
            RideStopReason.WATCH_BLUETOOTH_DISCONNECTED -> {
                applyWatchDisconnectedImmediate()
            }
            RideStopReason.NAVIGATION_NOTIFICATION_DISMISSED,
            RideStopReason.USER_MANUAL_STOP -> {
                arrivalCooldownJob?.cancel()
                haltAllServicesToZeroBattery()
                _state.value = if (isWatchConnectedFast) {
                    GatekeeperState.WATCH_CONNECTED_STANDBY
                } else {
                    GatekeeperState.SLEEP_DISCONNECTED
                }
            }
        }
    }

    private fun scheduleWatchDisconnectTeardown() {
        disconnectDebounceJob?.cancel()
        disconnectDebounceJob = appScope.launch {
            delay(DISCONNECT_GRACE_MS)
            applyWatchDisconnectedImmediate()
        }
    }

    private fun applyWatchDisconnectedImmediate() {
        disconnectDebounceJob?.cancel()
        arrivalCooldownJob?.cancel()
        isWatchConnectedFast = false
        _isWatchConnected.value = false
        _connectedWatch.value = null
        wasRideActiveBeforeVoice = false
        _state.value = GatekeeperState.SLEEP_DISCONNECTED
        haltAllServicesToZeroBattery()
    }

    private fun haltAllServicesToZeroBattery() {
        platformBridge.stopOrchestratorService()
    }
}
