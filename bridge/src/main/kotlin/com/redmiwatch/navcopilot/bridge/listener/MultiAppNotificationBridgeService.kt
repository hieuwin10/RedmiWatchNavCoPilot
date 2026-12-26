package com.redmiwatch.navcopilot.bridge.listener

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeperProvider

/**
 * M1 foundation for MultiAppNotificationBridgeService.
 * Full Google Maps / Waze Mod / Gemini parsing and MediaSessionManager bridging arrive in M4.
 */
class MultiAppNotificationBridgeService : NotificationListenerService() {

    companion object {
        private const val TAG = "NavBridge"
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationListenerRebindWatchdog.isListenerActivelyConnected = true
        Log.i(TAG, "NotificationListener connected")
    }

    override fun onListenerDisconnected() {
        NotificationListenerRebindWatchdog.isListenerActivelyConnected = false
        Log.i(TAG, "NotificationListener disconnected")
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val gk = (applicationContext as? WatchConnectionGatekeeperProvider)?.gatekeeper ?: return
        if (!gk.isWatchConnectedFast && !gk.isLabBypassEnabled.value) return
        // M4 will route sbn to GoogleMapsParser, WazePackageSniffer, and GeminiResponsePipeline.
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val gk = (applicationContext as? WatchConnectionGatekeeperProvider)?.gatekeeper ?: return
        if (!gk.isWatchConnectedFast && !gk.isLabBypassEnabled.value) return
        // M4 will handle navigation notification dismissal.
    }
}
