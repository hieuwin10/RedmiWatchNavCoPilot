package com.redmiwatch.navcopilot.service

import android.Manifest
import android.app.Notification
import android.app.Service
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

object ForegroundServiceTypeResolver {

    /**
     * Pure bitmask calculator for CoPilotOrchestratorService.
     * Guarantees Android 14/15 (API 34+) never receives 0 by falling back to SPECIAL_USE.
     */
    fun computeOrchestratorMask(
        sdkInt: Int,
        hasBtConnect: Boolean,
        hasLocation: Boolean,
        needLocationSpeedometer: Boolean,
        needMediaSessionWristControl: Boolean
    ): Int {
        if (sdkInt < Build.VERSION_CODES.Q) return 0

        var mask = 0

        if (hasBtConnect && sdkInt >= Build.VERSION_CODES.R) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        }

        if (needLocationSpeedometer && hasLocation) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }

        if (needMediaSessionWristControl && sdkInt >= Build.VERSION_CODES.Q) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        }

        if (mask == 0 && sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            mask = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }

        return mask
    }

    fun resolveOrchestratorTypes(
        service: Service,
        needLocationSpeedometer: Boolean,
        needMediaSessionWristControl: Boolean
    ): Int {
        val hasBtConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                service,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val hasLocation = ContextCompat.checkSelfPermission(
            service,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            service,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        return computeOrchestratorMask(
            sdkInt = Build.VERSION.SDK_INT,
            hasBtConnect = hasBtConnect,
            hasLocation = hasLocation,
            needLocationSpeedometer = needLocationSpeedometer,
            needMediaSessionWristControl = needMediaSessionWristControl
        )
    }

    /**
     * Pure bitmask calculator for WristVoiceSessionService (declared as connectedDevice|microphone).
     * Never returns SPECIAL_USE because WristVoiceSessionService does not declare specialUse.
     */
    fun computeVoiceSessionMask(
        sdkInt: Int,
        hasBtConnect: Boolean,
        hasRecordAudio: Boolean
    ): Int {
        if (sdkInt < Build.VERSION_CODES.R) return 0
        var mask = 0
        if (hasBtConnect) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        }
        if (hasRecordAudio) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        return mask
    }

    fun resolveVoiceSessionTypes(service: Service): Int {
        val hasBtConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                service,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val hasRecordAudio = ContextCompat.checkSelfPermission(
            service,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        return computeVoiceSessionMask(
            sdkInt = Build.VERSION.SDK_INT,
            hasBtConnect = hasBtConnect,
            hasRecordAudio = hasRecordAudio
        )
    }

    fun promoteSafely(
        service: Service,
        notificationId: Int,
        notification: Notification,
        resolvedMask: Int
    ) {
        ServiceCompat.startForeground(
            service,
            notificationId,
            notification,
            resolvedMask
        )
    }

    fun describeMask(mask: Int): String {
        if (mask == 0) return "none"
        val names = mutableListOf<String>()
        if ((mask and ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) != 0) {
            names.add("connectedDevice")
        }
        if ((mask and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) != 0) {
            names.add("location")
        }
        if ((mask and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) != 0) {
            names.add("mediaPlayback")
        }
        if ((mask and ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) != 0) {
            names.add("microphone")
        }
        if ((mask and ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) != 0) {
            names.add("specialUse")
        }
        return if (names.isEmpty()) "mask=$mask" else names.joinToString("|")
    }
}
