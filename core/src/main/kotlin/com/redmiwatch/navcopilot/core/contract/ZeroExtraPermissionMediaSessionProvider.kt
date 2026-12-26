package com.redmiwatch.navcopilot.core.contract

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager

/**
 * Truy cập MediaSessionManager bằng chính ComponentName của NotificationListenerService,
 * cho phép đọc Metadata và điều khiển TransportControls của Spotify / YouTube Music / Zing MP3
 * với 0 quyền phát sinh thêm (không dùng AccessibilityService hay overlay).
 */
object ZeroExtraPermissionMediaSessionProvider {

    const val NOTIFICATION_LISTENER_CLASS =
        "com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService"

    fun listenerComponent(context: Context): ComponentName =
        ComponentName(context.packageName, NOTIFICATION_LISTENER_CLASS)

    fun getExternalActiveControllers(context: Context): List<MediaController> {
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: return emptyList()
        return runCatching {
            manager.getActiveSessions(listenerComponent(context))
                .filter { it.packageName != context.packageName }
        }.getOrDefault(emptyList())
    }
}
