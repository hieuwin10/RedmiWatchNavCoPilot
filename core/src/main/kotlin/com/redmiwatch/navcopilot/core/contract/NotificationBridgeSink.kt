package com.redmiwatch.navcopilot.core.contract

import com.redmiwatch.navcopilot.core.model.NotificationSnapshot

enum class NotificationBridgeRoute {
    GOOGLE_MAPS,
    WAZE_PRIMARY,
    WAZE_CANDIDATE,
    GEMINI_BARD,
    GEMINI_GOOGLE_APP,
    IGNORE
}

/**
 * Decouples :bridge NotificationListenerService from :fusion and :app.
 */
interface NotificationBridgeSink {
    fun classifyPackage(packageName: String, channelId: String?): NotificationBridgeRoute
    fun onSnapshotPosted(route: NotificationBridgeRoute, snapshot: NotificationSnapshot)
    fun onHeartbeat(route: NotificationBridgeRoute, packageName: String, postTimeMs: Long)
    fun onNavNotificationRemoved(route: NotificationBridgeRoute, packageName: String)
}

interface NotificationBridgeSinkProvider {
    val notificationBridgeSink: NotificationBridgeSink
}
