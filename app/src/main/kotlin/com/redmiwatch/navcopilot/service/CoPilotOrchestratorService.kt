package com.redmiwatch.navcopilot.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.redmiwatch.navcopilot.MainActivity
import com.redmiwatch.navcopilot.NavCoPilotApplication
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Android 14/15 compliant orchestrator ForegroundService.
 * Acquires zero wake locks and shuts down immediately when watch disconnects or ride ends.
 */
class CoPilotOrchestratorService : Service() {

    companion object {
        private const val TAG = "Gatekeeper"
        const val CHANNEL_ID = "copilot_orchestrator_fgs"
        const val NOTIFICATION_ID = 4105

        const val ACTION_START_RIDE = "com.redmiwatch.navcopilot.action.START_RIDE"
        const val ACTION_STOP_RIDE = "com.redmiwatch.navcopilot.action.STOP_RIDE"
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_LAB_BYPASS = "extra_lab_bypass"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _activeFgsMask = MutableStateFlow(0)
        val activeFgsMask: StateFlow<Int> = _activeFgsMask.asStateFlow()
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isObservingGatekeeper = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val reason = intent?.getStringExtra(EXTRA_REASON) ?: "UNKNOWN"
        val labBypassExtra = intent?.getBooleanExtra(EXTRA_LAB_BYPASS, false) ?: false

        // Promote immediately to avoid ForegroundServiceDidNotStartInTimeException on API 31-35.
        val resolvedMask = ForegroundServiceTypeResolver.resolveOrchestratorTypes(
            service = this,
            needLocationSpeedometer = true,
            needMediaSessionWristControl = true
        )
        val notification = buildSilentStatusNotification(
            reason = reason,
            isLabMode = labBypassExtra
        )
        ForegroundServiceTypeResolver.promoteSafely(
            service = this,
            notificationId = NOTIFICATION_ID,
            notification = notification,
            resolvedMask = resolvedMask
        )
        _activeFgsMask.value = resolvedMask
        _isRunning.value = true

        val app = applicationContext as? NavCoPilotApplication
        val gatekeeper = app?.gatekeeper

        if (action == ACTION_STOP_RIDE) {
            Log.i(TAG, "CoPilotOrchestratorService received ACTION_STOP_RIDE")
            gatekeeper?.stopRideImmediately(RideStopReason.USER_MANUAL_STOP)
            shutdownToZeroBattery()
            return START_NOT_STICKY
        }

        if (gatekeeper == null || (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value && !labBypassExtra)) {
            Log.i(TAG, "Blocking CoPilotOrchestratorService start (watch disconnected, no Lab Override)")
            shutdownToZeroBattery()
            return START_NOT_STICKY
        }

        Log.i(
            TAG,
            "CoPilotOrchestratorService active reason=$reason fgs=${ForegroundServiceTypeResolver.describeMask(resolvedMask)}"
        )

        val hasLocationPermission = androidx.core.content.ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (hasLocationPermission) {
            app.speedometerEngine.startSpeedometer()
        }
        app.externalMediaSessionBridge.start()
        app.wazeModDataApiClient.connectBestAvailable()
        app.watchMediaSessionBridge.activateBridge()

        if (!isObservingGatekeeper) {
            isObservingGatekeeper = true
            serviceScope.launch {
                gatekeeper.state.collect { state ->
                    if (state == GatekeeperState.SLEEP_DISCONNECTED || state == GatekeeperState.WATCH_CONNECTED_STANDBY) {
                        Log.i(TAG, "Gatekeeper state=$state -> shutting down FGS to 0% battery")
                        shutdownToZeroBattery()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        (applicationContext as? NavCoPilotApplication)?.let { app ->
            app.wristVoiceBridge.cancelActiveSession()
            app.watchMediaSessionBridge.deactivateBridge()
            app.externalMediaSessionBridge.stop()
            app.wazeModDataApiClient.disconnect()
            app.speedometerEngine.stopSpeedometerImmediate()
            app.watchNotificationDispatcher.clearAllWatchCards()
        }
        serviceScope.cancel()
        _isRunning.value = false
        _activeFgsMask.value = 0
        Log.i(TAG, "CoPilotOrchestratorService destroyed (0 wake locks)")
        super.onDestroy()
    }

    private fun shutdownToZeroBattery() {
        (applicationContext as? NavCoPilotApplication)?.let { app ->
            app.wristVoiceBridge.cancelActiveSession()
            app.watchMediaSessionBridge.deactivateBridge()
            app.externalMediaSessionBridge.stop()
            app.wazeModDataApiClient.disconnect()
            app.speedometerEngine.stopSpeedometerImmediate()
            app.watchNotificationDispatcher.clearAllWatchCards()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        _isRunning.value = false
        _activeFgsMask.value = 0
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Co-Pilot Orchestrator (Phone Status)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Silent foreground status while Redmi Watch 5 Lite navigation is active"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildSilentStatusNotification(reason: String, isLabMode: Boolean): Notification {
        val openHudIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openHudPending = PendingIntent.getActivity(
            this,
            10,
            openHudIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, CoPilotOrchestratorService::class.java).apply {
            action = ACTION_STOP_RIDE
        }
        val stopPending = PendingIntent.getService(
            this,
            11,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val modeSuffix = if (isLabMode) " [LAB OVERRIDE]" else ""
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("RedmiWatch Nav CoPilot$modeSuffix")
            .setContentText("Đang hoạt động ($reason) • 0 wake locks")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(openHudPending)
            .addAction(0, "Dừng dẫn đường (0% Pin)", stopPending)
            .build()
    }
}
