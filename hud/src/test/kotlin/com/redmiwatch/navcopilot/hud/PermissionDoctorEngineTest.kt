package com.redmiwatch.navcopilot.hud

import com.redmiwatch.navcopilot.core.model.WazeDataApiConnectionState
import com.redmiwatch.navcopilot.core.model.WazeDataApiStatus
import com.redmiwatch.navcopilot.hud.doctor.CheckStatus
import com.redmiwatch.navcopilot.hud.doctor.DoctorEnvironmentSnapshot
import com.redmiwatch.navcopilot.hud.doctor.DoctorReport
import com.redmiwatch.navcopilot.hud.doctor.PermissionDoctorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionDoctorEngineTest {

    private fun baseEnv(
        sdkInt: Int = 34,
        manufacturer: String = "Xiaomi",
        hasBt: Boolean = true,
        watchBonded: Boolean = true,
        hasLoc: Boolean = true,
        gpsOn: Boolean = true,
        hasNotif: Boolean = true,
        hasMic: Boolean = true,
        nls: Boolean = true,
        miFit: Boolean = true,
        ignoreBat: Boolean = true,
        autostart: Boolean = true,
        wazeState: WazeDataApiConnectionState = WazeDataApiConnectionState.CONNECTED_PASSIVE,
        wazePkgs: List<String> = listOf("com.chisadin.wazemod")
    ) = DoctorEnvironmentSnapshot(
        sdkInt = sdkInt,
        manufacturer = manufacturer,
        model = "2311DRK48G",
        hasBtConnectPermission = hasBt,
        isWatchConnectedOrBonded = watchBonded,
        hasFineLocationPermission = hasLoc,
        isGpsEnabled = gpsOn,
        hasPostNotificationsPermission = hasNotif,
        hasRecordAudioPermission = hasMic,
        isNotificationListenerEnabled = nls,
        isMiFitnessConfirmed = miFit,
        isIgnoringBatteryOptimizations = ignoreBat,
        isOemAutostartConfirmed = autostart,
        isCallRedirectionAvailable = false,
        isCallRedirectionHeld = false,
        wazeApiStatus = WazeDataApiStatus(
            connectionState = wazeState,
            activePackage = if (wazeState == WazeDataApiConnectionState.CONNECTED_PASSIVE) wazePkgs.firstOrNull() else null,
            availablePackages = wazePkgs
        )
    )

    @Test
    fun reportsReadyRoadWhenAllMandatoryPassAndJsonDeclaresZeroForbiddenPerms() {
        val env = baseEnv()
        val report = PermissionDoctorEngine.evaluate(env)
        assertEquals(DoctorReport.ReadinessLevel.READY_ROAD, report.readinessLevel)
        assertFalse(report.showRestrictedSettingsGuide)

        val json = PermissionDoctorEngine.exportAnonymizedJson(env, report)
        assertTrue(json.contains("\"accessibility_service\": false"))
        assertTrue(json.contains("\"system_alert_window\": false"))
        assertTrue(json.contains("\"com.chisadin.wazemod\""))
    }

    @Test
    fun reportsBlockedAndRestrictedSettingsGuideOnApi33PlusWhenNlsMissing() {
        val env = baseEnv(sdkInt = 34, nls = false)
        val report = PermissionDoctorEngine.evaluate(env)
        assertEquals(DoctorReport.ReadinessLevel.BLOCKED, report.readinessLevel)
        assertTrue(report.showRestrictedSettingsGuide)
    }

    @Test
    fun xiaomiMakesAutostartMandatoryWhilePixelKeepsItOptional() {
        val xiaomiReport = PermissionDoctorEngine.evaluate(baseEnv(manufacturer = "Xiaomi", autostart = false))
        val pixelReport = PermissionDoctorEngine.evaluate(baseEnv(manufacturer = "Google", autostart = false))

        val xiaomiAuto = xiaomiReport.items.first { it.id == PermissionDoctorEngine.CHECK_AUTOSTART }
        val pixelAuto = pixelReport.items.first { it.id == PermissionDoctorEngine.CHECK_AUTOSTART }

        assertTrue(xiaomiAuto.mandatory)
        assertEquals(CheckStatus.MANUAL_CONFIRM, xiaomiAuto.status)
        assertEquals(DoctorReport.ReadinessLevel.READY_LAB, xiaomiReport.readinessLevel)

        assertFalse(pixelAuto.mandatory)
        assertEquals(CheckStatus.WARN, pixelAuto.status)
        assertEquals(DoctorReport.ReadinessLevel.READY_ROAD, pixelReport.readinessLevel)
    }

    @Test
    fun wazeApiUnavailableWithNoPackagesIsNotApplicable() {
        val report = PermissionDoctorEngine.evaluate(
            baseEnv(wazeState = WazeDataApiConnectionState.UNAVAILABLE, wazePkgs = emptyList())
        )
        val item = report.items.first { it.id == PermissionDoctorEngine.CHECK_WAZE_API }
        assertEquals(CheckStatus.NOT_APPLICABLE, item.status)
    }

    @Test
    fun healthConnectCheckReflectsAvailabilityAndPermissions() {
        val missingEnv = baseEnv().copy(isHealthConnectAvailable = false, hasHealthConnectPermissions = false)
        val missingItem = PermissionDoctorEngine.evaluate(missingEnv).items
            .first { it.id == PermissionDoctorEngine.CHECK_HEALTH_CONNECT }
        assertEquals(CheckStatus.NOT_APPLICABLE, missingItem.status)

        val grantedEnv = baseEnv().copy(isHealthConnectAvailable = true, hasHealthConnectPermissions = true)
        val grantedReport = PermissionDoctorEngine.evaluate(grantedEnv)
        val grantedItem = grantedReport.items.first { it.id == PermissionDoctorEngine.CHECK_HEALTH_CONNECT }
        assertEquals(CheckStatus.PASS, grantedItem.status)
        val json = PermissionDoctorEngine.exportAnonymizedJson(grantedEnv, grantedReport)
        assertTrue(json.contains("\"health_connect_available\": true"))
        assertTrue(json.contains("\"health_connect_granted\": true"))
    }
}
