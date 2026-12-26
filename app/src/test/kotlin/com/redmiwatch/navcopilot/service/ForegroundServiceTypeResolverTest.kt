package com.redmiwatch.navcopilot.service

import android.content.pm.ServiceInfo
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Test

class ForegroundServiceTypeResolverTest {

    @Test
    fun api29OmitsConnectedDeviceAndReturnsMediaAndLocation() {
        val mask = ForegroundServiceTypeResolver.computeOrchestratorMask(
            sdkInt = Build.VERSION_CODES.Q,
            hasBtConnect = true,
            hasLocation = true,
            needLocationSpeedometer = true,
            needMediaSessionWristControl = true
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            mask
        )
    }

    @Test
    fun api30And31IncludeConnectedDeviceWhenBtPermitted() {
        val mask30 = ForegroundServiceTypeResolver.computeOrchestratorMask(
            sdkInt = Build.VERSION_CODES.R,
            hasBtConnect = true,
            hasLocation = false,
            needLocationSpeedometer = true,
            needMediaSessionWristControl = false
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE, mask30)

        val mask31 = ForegroundServiceTypeResolver.computeOrchestratorMask(
            sdkInt = Build.VERSION_CODES.S,
            hasBtConnect = true,
            hasLocation = true,
            needLocationSpeedometer = true,
            needMediaSessionWristControl = true
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            mask31
        )
    }

    @Test
    fun api34And35FallBackToSpecialUseWhenNoPermissionsOrTypes() {
        val mask34 = ForegroundServiceTypeResolver.computeOrchestratorMask(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            hasBtConnect = false,
            hasLocation = false,
            needLocationSpeedometer = true,
            needMediaSessionWristControl = false
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, mask34)
        assertEquals("specialUse", ForegroundServiceTypeResolver.describeMask(mask34))

        val mask35 = ForegroundServiceTypeResolver.computeOrchestratorMask(
            sdkInt = 35,
            hasBtConnect = false,
            hasLocation = false,
            needLocationSpeedometer = false,
            needMediaSessionWristControl = false
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE, mask35)
    }

    @Test
    fun describeMaskFormatsCombinedTypesClearly() {
        val mask = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        assertEquals(
            "connectedDevice|location|mediaPlayback",
            ForegroundServiceTypeResolver.describeMask(mask)
        )
    }

    @Test
    fun computeVoiceSessionMaskReturnsConnectedDeviceAndMicrophoneWithoutSpecialUse() {
        assertEquals(
            0,
            ForegroundServiceTypeResolver.computeVoiceSessionMask(
                sdkInt = Build.VERSION_CODES.Q,
                hasBtConnect = true,
                hasRecordAudio = true
            )
        )
        val both = ForegroundServiceTypeResolver.computeVoiceSessionMask(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            hasBtConnect = true,
            hasRecordAudio = true
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            both
        )
        assertEquals("connectedDevice|microphone", ForegroundServiceTypeResolver.describeMask(both))
        assertEquals(
            0,
            ForegroundServiceTypeResolver.computeVoiceSessionMask(
                sdkInt = 35,
                hasBtConnect = false,
                hasRecordAudio = false
            )
        )
    }
}
