package com.redmiwatch.navcopilot.bridge.waze

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.util.Log
import com.redmiwatch.navcopilot.core.model.RadarSourcePreference
import com.redmiwatch.navcopilot.core.model.WazeDataApiConnectionState
import com.redmiwatch.navcopilot.core.model.WazeDataApiStatus
import com.redmiwatch.navcopilot.core.model.WazeRadarTelemetrySnapshot
import com.wazemod.api.IWazeModData
import com.wazemod.api.IWazeModListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Bound AIDL client for Waze Mod Data API (com.wazemod.api.IWazeModData) and WYN (com.wynauto.wyn).
 * - Passive read by default.
 * - Optional headless lease (SYNC_BACKGROUND_SESSION, protocol 2, heartbeat 10s, lease 25s)
 *   strictly when enabled AND GMaps navigating AND watch connected (or Lab Bypass).
 * - Falls back cleanly to passive read on busy / consent_required / permission_required / unsupported.
 * - Tracks WYN 15s expiry watchdog after last received snapshot.
 */
class WazeModDataApiClient(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val onSnapshot: (WazeRadarTelemetrySnapshot?) -> Unit,
    private val onWynExpired: () -> Unit = {}
) : ServiceConnection {

    companion object {
        private const val TAG = "WazeApi"
        private const val DATA_DESCRIPTOR = "com.wazemod.api.IWazeModData"
        private const val SYNC_BACKGROUND_SESSION = IBinder.FIRST_CALL_TRANSACTION + 5
        private const val HEARTBEAT_INTERVAL_MS = 10_000L
        const val WYN_EXPIRY_MS = 15_000L
        private val PASSIVE_FALLBACK_STATES = setOf(
            "busy",
            "consent_required",
            "permission_required",
            "unsupported",
            "incompatible",
            "start_blocked"
        )
    }

    private val _status = MutableStateFlow(WazeDataApiStatus())
    val status: StateFlow<WazeDataApiStatus> = _status.asStateFlow()

    @Volatile
    private var radarPreference: RadarSourcePreference = RadarSourcePreference.AUTO

    @Volatile
    private var headlessLeaseEnabled: Boolean = false

    @Volatile
    private var headlessMuteEnabled: Boolean = true

    @Volatile
    private var isGmapsNavigating: Boolean = false

    @Volatile
    private var isWatchAllowed: Boolean = false

    private var boundPackage: String? = null
    private var isBound: Boolean = false
    private var apiService: IWazeModData? = null
    private var rawBinder: IBinder? = null
    private var startupUnsupported: Boolean = false
    private var sentStartRequest: Boolean = false
    private var lastStartPendingIntent: PendingIntent? = null

    private var heartbeatJob: Job? = null
    private var wynExpiryJob: Job? = null

    private val listenerStub = object : IWazeModListener.Stub() {
        override fun onUpdate(snapshot: Bundle?) {
            if (snapshot == null) return
            val pkg = boundPackage ?: return
            handleIncomingBundle(snapshot, pkg)
        }

        override fun onRevoked() {
            val pkg = boundPackage
            Log.w(TAG, "Access revoked by $pkg")
            releaseBinding()
            onSnapshot(null)
            _status.value = _status.value.copy(
                connectionState = WazeDataApiConnectionState.CONSENT_REQUIRED,
                consentPackageNeeded = pkg,
                startupState = "revoked"
            )
        }
    }

    fun updateRuntimeConditions(
        preference: RadarSourcePreference,
        headlessEnabled: Boolean,
        headlessMute: Boolean,
        gmapsNavigating: Boolean,
        watchConnectedOrLab: Boolean
    ) {
        val prefChanged = radarPreference != preference
        radarPreference = preference
        headlessLeaseEnabled = headlessEnabled
        headlessMuteEnabled = headlessMute
        isGmapsNavigating = gmapsNavigating
        isWatchAllowed = watchConnectedOrLab

        if (prefChanged && isBound) {
            disconnect()
            connectBestAvailable()
        } else {
            syncHeadlessLeaseIfNeeded()
        }
    }

    fun refreshAvailability(): List<String> {
        val available = WazeModSourceDetector.detectAvailableSources(appContext)
        _status.value = _status.value.copy(availablePackages = available)
        return available
    }

    fun connectBestAvailable() {
        val available = refreshAvailability()
        val chosen = WazeModSourceDetector.pickHostPackage(available, radarPreference)
        if (chosen == null) {
            releaseBinding()
            _status.value = _status.value.copy(
                connectionState = WazeDataApiConnectionState.UNAVAILABLE,
                activePackage = null,
                startupState = ""
            )
            return
        }
        if (isBound && boundPackage == chosen) {
            syncHeadlessLeaseIfNeeded()
            return
        }
        releaseBinding()
        boundPackage = chosen
        startupUnsupported = false
        sentStartRequest = false
        _status.value = _status.value.copy(
            connectionState = WazeDataApiConnectionState.BINDING,
            activePackage = chosen,
            consentPackageNeeded = null,
            isWynExpired = false
        )
        runCatching {
            val ok = appContext.bindService(
                WazeModSourceDetector.buildBindIntent(chosen),
                this,
                Context.BIND_AUTO_CREATE
            )
            if (!ok) {
                Log.i(TAG, "bindService returned false for $chosen")
                boundPackage = null
                _status.value = _status.value.copy(
                    connectionState = WazeDataApiConnectionState.DISCONNECTED,
                    activePackage = null
                )
            } else {
                isBound = true
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed binding $chosen: ${err.message}")
            isBound = false
            boundPackage = null
            _status.value = _status.value.copy(
                connectionState = if (err is SecurityException) {
                    WazeDataApiConnectionState.CONSENT_REQUIRED
                } else {
                    WazeDataApiConnectionState.DISCONNECTED
                },
                consentPackageNeeded = if (err is SecurityException) chosen else null
            )
        }
    }

    fun disconnect() {
        stopHeartbeat()
        wynExpiryJob?.cancel()
        if (sentStartRequest) {
            runCatching { transactBackgroundSession(mute = false, requestStart = false) }
            sentStartRequest = false
        }
        runCatching { apiService?.unregisterListener(listenerStub) }
        releaseBinding()
        onSnapshot(null)
        _status.value = _status.value.copy(
            connectionState = WazeDataApiConnectionState.DISCONNECTED,
            activePackage = null,
            startupState = "",
            isWynExpired = false
        )
    }

    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
        val pkg = boundPackage ?: name.packageName
        if (name.packageName != pkg) return
        scope.launch(Dispatchers.Default) {
            runCatching {
                val api = IWazeModData.Stub.asInterface(binder)
                val version = api.apiVersion
                if (version < 1) {
                    Log.w(TAG, "Unsupported Data API version=$version from $pkg")
                    releaseBinding()
                    return@launch
                }
                apiService = api
                rawBinder = binder
                api.registerListener(listenerStub)
                val snapshot = api.snapshot
                startupUnsupported = snapshot == null || !snapshot.containsKey("background_allowed")
                _status.value = _status.value.copy(
                    connectionState = WazeDataApiConnectionState.CONNECTED_PASSIVE,
                    activePackage = pkg,
                    consentPackageNeeded = null,
                    isWynExpired = false
                )
                if (snapshot != null) {
                    handleIncomingBundle(snapshot, pkg)
                }
                Log.i(TAG, "Connected Data API v$version to $pkg (passive read)")
                syncHeadlessLeaseIfNeeded()
            }.onFailure { err ->
                Log.w(TAG, "Data API handshake failed for $pkg: ${err.message}")
                val isDenied = err is SecurityException
                releaseBinding()
                onSnapshot(null)
                _status.value = _status.value.copy(
                    connectionState = if (isDenied) {
                        WazeDataApiConnectionState.CONSENT_REQUIRED
                    } else {
                        WazeDataApiConnectionState.DISCONNECTED
                    },
                    consentPackageNeeded = if (isDenied) pkg else null
                )
            }
        }
    }

    override fun onServiceDisconnected(name: ComponentName) {
        stopHeartbeat()
        apiService = null
        rawBinder = null
        onSnapshot(null)
        _status.value = _status.value.copy(
            connectionState = WazeDataApiConnectionState.DISCONNECTED,
            startupState = ""
        )
    }

    override fun onBindingDied(name: ComponentName) {
        releaseBinding()
        onSnapshot(null)
        connectBestAvailable()
    }

    override fun onNullBinding(name: ComponentName) {
        releaseBinding()
    }

    private fun handleIncomingBundle(bundle: Bundle, pkg: String) {
        val now = System.currentTimeMillis()
        val parsed = runCatching {
            WazeModBundleParser.parseAndroidBundle(bundle, pkg, now)
        }.getOrNull() ?: return

        _status.value = _status.value.copy(
            lastUpdateEpochMs = now,
            isWynExpired = false
        )
        onSnapshot(parsed)

        if (WazeModSourceDetector.isWynPackage(pkg)) {
            armWynExpiryWatchdog()
        } else {
            wynExpiryJob?.cancel()
        }
    }

    private fun armWynExpiryWatchdog() {
        wynExpiryJob?.cancel()
        wynExpiryJob = scope.launch {
            delay(WYN_EXPIRY_MS)
            _status.value = _status.value.copy(isWynExpired = true)
            onWynExpired()
        }
    }

    private fun syncHeadlessLeaseIfNeeded() {
        val pkg = boundPackage
        val canLease = isBound &&
            rawBinder != null &&
            pkg != null &&
            WazeModSourceDetector.isWazeModPackage(pkg) &&
            !startupUnsupported &&
            headlessLeaseEnabled &&
            isGmapsNavigating &&
            isWatchAllowed

        if (!canLease) {
            stopHeartbeat()
            if (sentStartRequest) {
                runCatching { transactBackgroundSession(mute = false, requestStart = false) }
                sentStartRequest = false
            }
            if (_status.value.connectionState == WazeDataApiConnectionState.CONNECTED_HEADLESS_LEASE) {
                _status.value = _status.value.copy(
                    connectionState = WazeDataApiConnectionState.CONNECTED_PASSIVE,
                    startupState = "off"
                )
            }
            return
        }

        if (heartbeatJob?.isActive == true) return
        heartbeatJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val ok = sendHeadlessHeartbeatOnce(pkg!!)
                if (!ok) break
                delay(HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    private fun sendHeadlessHeartbeatOnce(pkg: String): Boolean {
        sentStartRequest = true
        val response = runCatching {
            transactBackgroundSession(mute = headlessMuteEnabled, requestStart = true)
        }.getOrElse { err ->
            if (err is SecurityException) {
                sentStartRequest = false
                _status.value = _status.value.copy(
                    connectionState = WazeDataApiConnectionState.CONNECTED_PASSIVE,
                    startupState = "permission_required"
                )
                return false
            }
            null
        }

        if (response == null) {
            startupUnsupported = true
            sentStartRequest = false
            _status.value = _status.value.copy(
                connectionState = WazeDataApiConnectionState.CONNECTED_PASSIVE,
                startupState = "unsupported"
            )
            return false
        }
        if (response.getInt("version", 0) != 2) {
            _status.value = _status.value.copy(
                connectionState = WazeDataApiConnectionState.CONNECTED_PASSIVE,
                startupState = "incompatible"
            )
            return false
        }

        val state = response.getString("state", "unsupported")
        if (state in PASSIVE_FALLBACK_STATES) {
            sentStartRequest = false
            _status.value = _status.value.copy(
                connectionState = WazeDataApiConnectionState.CONNECTED_PASSIVE,
                startupState = state
            )
            return false
        }

        if (state == "running") {
            _status.value = _status.value.copy(
                connectionState = WazeDataApiConnectionState.CONNECTED_HEADLESS_LEASE,
                startupState = "running"
            )
            return true
        }

        if ((state == "stopped" || state == "error") && response.containsKey("start")) {
            response.classLoader = PendingIntent::class.java.classLoader
            @Suppress("DEPRECATION")
            val startPi = response.getParcelable<PendingIntent>("start")
            if (isTrustedStartIntent(startPi, pkg) && startPi != lastStartPendingIntent) {
                runCatching {
                    startPi!!.send()
                    lastStartPendingIntent = startPi
                }.onFailure { err ->
                    Log.w(TAG, "PendingIntent start blocked: ${err.message}")
                    _status.value = _status.value.copy(
                        connectionState = WazeDataApiConnectionState.CONNECTED_PASSIVE,
                        startupState = "start_blocked"
                    )
                    return false
                }
            }
        }
        _status.value = _status.value.copy(startupState = state)
        return true
    }

    private fun transactBackgroundSession(mute: Boolean, requestStart: Boolean): Bundle? {
        val binder = rawBinder ?: return null
        val input = Parcel.obtain()
        val output = Parcel.obtain()
        return try {
            input.writeInterfaceToken(DATA_DESCRIPTOR)
            input.writeInt(2)
            input.writeInt(if (mute) 1 else 0)
            input.writeInt(if (requestStart) 1 else 0)
            if (!binder.transact(SYNC_BACKGROUND_SESSION, input, output, 0)) {
                return null
            }
            output.readException()
            if (output.readInt() == 0) return null
            output.readBundle(PendingIntent::class.java.classLoader)
        } finally {
            input.recycle()
            output.recycle()
        }
    }

    private fun isTrustedStartIntent(start: PendingIntent?, hostPkg: String): Boolean {
        if (start == null || start.creatorPackage != hostPkg) return false
        return runCatching {
            val hostUid = appContext.packageManager.getApplicationInfo(hostPkg, 0).uid
            start.creatorUid == hostUid && (Build.VERSION.SDK_INT < 31 || start.isForegroundService)
        }.getOrDefault(false)
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun releaseBinding() {
        stopHeartbeat()
        wynExpiryJob?.cancel()
        apiService = null
        rawBinder = null
        lastStartPendingIntent = null
        if (isBound) {
            isBound = false
            runCatching { appContext.unbindService(this) }
        }
        boundPackage = null
    }
}
