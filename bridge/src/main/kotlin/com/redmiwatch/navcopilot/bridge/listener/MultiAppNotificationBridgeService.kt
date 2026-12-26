package com.redmiwatch.navcopilot.bridge.listener

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.redmiwatch.navcopilot.core.contract.NotificationBridgeRoute
import com.redmiwatch.navcopilot.core.contract.NotificationBridgeSinkProvider
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeperProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Multi-app NotificationListenerService reading Google Maps, Waze/Waze Mod fallback, and Gemini.
 * Zero-drain fast-path when watch is disconnected and Lab Bypass is off.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MultiAppNotificationBridgeService : NotificationListenerService() {

    companion object {
        private const val TAG = "NavBridge"
        private const val SESSION_END_GRACE_MS = 2_500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val bitmapDispatcher = Dispatchers.Default.limitedParallelism(2)
    private val snapshotMapper = SbnSnapshotMapper()
    private val lastFingerprints = ConcurrentHashMap<String, Int>()
    private val pendingRemovalJobs = ConcurrentHashMap<String, Job>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationListenerRebindWatchdog.isListenerActivelyConnected = true
        Log.i(TAG, "NotificationListener connected")
        if (shouldProcess()) {
            runCatching { activeNotifications?.forEach { dispatchPosted(it) } }
        }
    }

    override fun onListenerDisconnected() {
        NotificationListenerRebindWatchdog.isListenerActivelyConnected = false
        Log.i(TAG, "NotificationListener disconnected -> requestRebind")
        runCatching {
            requestRebind(ComponentName(this, MultiAppNotificationBridgeService::class.java))
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        if (!shouldProcess()) return
        dispatchPosted(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val sink = (applicationContext as? NotificationBridgeSinkProvider)?.notificationBridgeSink ?: return
        val pkg = sbn.packageName
        val route = sink.classifyPackage(pkg, sbn.notification.channelId)
        if (route != NotificationBridgeRoute.GOOGLE_MAPS && route != NotificationBridgeRoute.WAZE_PRIMARY) return

        lastFingerprints.remove("${sbn.packageName}#${sbn.id}")
        val wasOngoing = (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!wasOngoing) return

        pendingRemovalJobs[pkg]?.cancel()
        pendingRemovalJobs[pkg] = scope.launch {
            delay(SESSION_END_GRACE_MS)
            sink.onNavNotificationRemoved(route, pkg)
        }
    }

    override fun onDestroy() {
        pendingRemovalJobs.values.forEach { it.cancel() }
        pendingRemovalJobs.clear()
        scope.cancel()
        super.onDestroy()
    }

    private fun dispatchPosted(sbn: StatusBarNotification) {
        val sink = (applicationContext as? NotificationBridgeSinkProvider)?.notificationBridgeSink ?: return
        val pkg = sbn.packageName
        pendingRemovalJobs.remove(pkg)?.cancel()

        val route = sink.classifyPackage(pkg, sbn.notification.channelId)
        if (route == NotificationBridgeRoute.IGNORE) return

        val quickHash = computeQuickTextHash(sbn)
        val fpKey = "$pkg#${sbn.id}"
        val isDuplicateText = lastFingerprints[fpKey] == quickHash
        if (isDuplicateText && route != NotificationBridgeRoute.WAZE_CANDIDATE) {
            sink.onHeartbeat(route, pkg, sbn.postTime)
            return
        }
        lastFingerprints[fpKey] = quickHash

        scope.launch {
            val needBitmap = route == NotificationBridgeRoute.GOOGLE_MAPS ||
                route == NotificationBridgeRoute.WAZE_CANDIDATE
            val snapshot = if (needBitmap) {
                withContext(bitmapDispatcher) {
                    snapshotMapper.map(applicationContext, sbn, includeRemoteViews = true, includeBitmap = true)
                }
            } else {
                snapshotMapper.map(applicationContext, sbn, includeRemoteViews = false, includeBitmap = false)
            }
            sink.onSnapshotPosted(route, snapshot)
        }
    }

    private fun shouldProcess(): Boolean {
        val gk = (applicationContext as? WatchConnectionGatekeeperProvider)?.gatekeeper ?: return false
        return gk.isWatchConnectedFast || gk.isLabBypassEnabled.value
    }

    private fun computeQuickTextHash(sbn: StatusBarNotification): Int {
        val extras = sbn.notification.extras
        val t = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val b = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val s = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val bg = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        return listOf(t, b, s, bg, sbn.notification.category.orEmpty()).hashCode()
    }
}
