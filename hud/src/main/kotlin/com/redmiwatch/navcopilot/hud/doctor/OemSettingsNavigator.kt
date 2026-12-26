package com.redmiwatch.navcopilot.hud.doctor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

object OemSettingsNavigator {

    const val MI_FITNESS_INTL_PKG = "com.xiaomi.wearable"
    const val MI_FITNESS_CN_PKG = "com.mi.health"
    const val ACTION_WAZE_REQUEST_ACCESS = "com.wazemod.api.action.REQUEST_ACCESS"
    const val EXTRA_WAZE_BACKGROUND_SESSION = "com.wazemod.api.extra.BACKGROUND_SESSION"
    const val PKG_WYN = "com.wynauto.wyn"
    const val ACTION_WYN_REQUEST_ACCESS = "com.wynauto.wyn.sharealerts.REQUEST_ACCESS"

    fun openBluetoothSettings(context: Context): Boolean = launchSafe(
        context,
        Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
    )

    fun openLocationSettings(context: Context): Boolean = launchSafe(
        context,
        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    )

    fun openNotificationListenerSettings(context: Context): Boolean = launchSafe(
        context,
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    )

    fun openAppDetails(context: Context): Boolean = launchSafe(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    )

    fun openIgnoreBatteryOptimizations(context: Context): Boolean {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        return launchSafe(context, direct) || launchSafe(
            context,
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        )
    }

    fun openOemAutostart(context: Context): Boolean {
        val brand = Build.MANUFACTURER.lowercase()
        val candidates = when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                ),
                Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT)
            )
            brand.contains("oppo") || brand.contains("realme") -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.coloros.safecenter",
                        "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                    )
                )
            )
            brand.contains("vivo") -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.iqoo.secure",
                        "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                    )
                )
            )
            brand.contains("samsung") -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.samsung.android.lool",
                        "com.samsung.android.sm.battery.ui.BatteryActivity"
                    )
                )
            )
            else -> emptyList()
        }
        for (intent in candidates) {
            if (launchSafe(context, intent)) return true
        }
        return openAppDetails(context)
    }

    fun openMiFitnessApp(context: Context): Boolean {
        val pm = context.packageManager
        val launch = pm.getLaunchIntentForPackage(MI_FITNESS_INTL_PKG)
            ?: pm.getLaunchIntentForPackage(MI_FITNESS_CN_PKG)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$MI_FITNESS_INTL_PKG"))
        return launchSafe(context, launch)
    }

    fun openWazeModOrWynAccessConsent(
        context: Context,
        targetPackage: String,
        includeBackgroundSession: Boolean = true
    ): Boolean {
        val isWyn = targetPackage == PKG_WYN
        val intent = Intent(
            if (isWyn) ACTION_WYN_REQUEST_ACCESS else ACTION_WAZE_REQUEST_ACCESS
        ).setPackage(targetPackage).apply {
            if (!isWyn && includeBackgroundSession) {
                putExtra(EXTRA_WAZE_BACKGROUND_SESSION, true)
            }
        }
        return launchSafe(context, intent)
    }

    private fun launchSafe(context: Context, intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
