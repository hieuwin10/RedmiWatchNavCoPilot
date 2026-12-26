package com.redmiwatch.navcopilot.bridge.listener

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService

object NotificationListenerRebindWatchdog {

    @Volatile
    var isListenerActivelyConnected: Boolean = false

    fun isPermissionGrantedInSettings(context: Context): Boolean {
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val cn = ComponentName(context, MultiAppNotificationBridgeService::class.java)
        return flat.split(":").any { ComponentName.unflattenFromString(it) == cn }
    }

    /**
     * Gọi mỗi khi WatchConnectionGatekeeper phát hiện Redmi Watch 5 Lite vừa kết nối Bluetooth
     * hoặc khi người dùng mở màn hình HUD. Nếu quyền đã cấp nhưng Binder bị chết (HyperOS / adb install -r),
     * yêu cầu hệ thống rebind lại dịch vụ.
     */
    fun ensureBoundIfPermitted(context: Context) {
        if (!isPermissionGrantedInSettings(context) || isListenerActivelyConnected) return

        val cn = ComponentName(context, MultiAppNotificationBridgeService::class.java)
        runCatching {
            NotificationListenerService.requestRebind(cn)
        }

        val pm = context.packageManager
        runCatching {
            pm.setComponentEnabledSetting(
                cn,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                cn,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            NotificationListenerService.requestRebind(cn)
        }
    }
}
