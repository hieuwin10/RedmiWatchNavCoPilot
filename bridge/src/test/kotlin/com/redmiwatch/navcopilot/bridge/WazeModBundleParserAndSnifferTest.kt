package com.redmiwatch.navcopilot.bridge

import com.redmiwatch.navcopilot.bridge.waze.MapFieldSource
import com.redmiwatch.navcopilot.bridge.waze.WazeModBundleParser
import com.redmiwatch.navcopilot.bridge.waze.WazeModSourceDetector
import com.redmiwatch.navcopilot.bridge.waze.WazePackageSniffer
import com.redmiwatch.navcopilot.bridge.waze.WazeParseOutput
import com.redmiwatch.navcopilot.bridge.waze.WazeParser
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot
import com.redmiwatch.navcopilot.core.model.RadarSourcePreference
import com.redmiwatch.navcopilot.core.model.RawRgbaBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WazeModBundleParserAndSnifferTest {

    @Test
    fun parsesWazeModSnapshotWithAvgZoneLanesAndAlerts() {
        val fields = MapFieldSource(
            mapOf(
                "api" to 2,
                "navigating" to true,
                "speed" to 58,
                "speed_limit" to 60,
                "speed_min" to 30,
                "overspeed" to false,
                "current_street" to "Phạm Văn Đồng",
                "background_allowed" to true,
                "avg_zone" to true,
                "avg_remaining_m" to 920,
                "avg_recommended_speed" to 55,
                "avg_percent" to 40,
                "turn" to 11,
                "roundabout_exit" to 3,
                "turn_distance_m" to 350,
                "next_street" to "Nguyễn Xí",
                "eta_clock" to "17:15",
                "eta_minutes" to 18,
                "remaining_m" to 7400,
                "lanes" to listOf(
                    mapOf("directions" to WazeModBundleParser.LANE_STRAIGHT, "recommended" to 1),
                    mapOf("directions" to (WazeModBundleParser.LANE_RIGHT or WazeModBundleParser.LANE_SLIGHT_RIGHT), "recommended" to 0)
                ),
                "alerts" to listOf(
                    mapOf("type" to 2, "distance_m" to 280, "value" to 50),
                    mapOf("type" to 1, "distance_m" to 550, "value" to 0)
                )
            )
        )

        val snap = WazeModBundleParser.parse(fields, "com.chisadin.wazemod", 50_000L)
        assertEquals(NavSource.WAZE_MOD, snap.source)
        assertTrue(snap.backgroundAllowed)
        assertEquals(58, snap.speedKmh)
        assertEquals(60, snap.speedLimitKmh)
        assertEquals(30, snap.speedMinKmh)
        assertNotNull(snap.averageSpeedZone)
        assertEquals(920, snap.averageSpeedZone!!.remainingMeters)
        assertEquals(55, snap.averageSpeedZone!!.recommendedSpeedKmh)
        assertEquals(40, snap.averageSpeedZone!!.progressPercent)

        val nav = snap.navigationFrame!!
        assertEquals(ManeuverType.ROUNDABOUT_EXIT_3, nav.maneuver)
        assertEquals(350, nav.distanceMeters)
        assertEquals("Nguyễn Xí", nav.streetName)
        assertEquals(2, nav.laneGuidance.size)
        assertTrue(nav.laneGuidance[0].isRecommended)
        assertEquals(setOf(ManeuverType.TURN_RIGHT, ManeuverType.SLIGHT_RIGHT), nav.laneGuidance[1].allowedDirections)

        assertEquals(2, snap.alerts.size)
        assertEquals(HazardType.SPEED_CAMERA, snap.alerts[0].type)
        assertEquals(50, snap.alerts[0].speedLimitKmh)
        assertEquals(HazardType.POLICE_TRAP, snap.alerts[1].type)
    }

    @Test
    fun capsWynAlertsAt6AndDisablesNavigationAndAvgZone() {
        val alerts = (1..9).map { idx -> mapOf("type" to 2, "distance_m" to idx * 100, "value" to 50) }
        val snap = WazeModBundleParser.parse(
            MapFieldSource(
                mapOf(
                    "navigating" to true,
                    "avg_zone" to true,
                    "speed_limit" to 50,
                    "alerts" to alerts
                )
            ),
            sourcePackage = WazeModSourceDetector.PKG_WYN,
            receivedAtEpochMs = 1_000L
        )
        assertEquals(NavSource.WYN, snap.source)
        assertEquals(false, snap.navigating)
        assertNull(snap.navigationFrame)
        assertNull(snap.averageSpeedZone)
        assertEquals(6, snap.alerts.size)
    }

    @Test
    fun pickHostPackageRespectsPreference() {
        val both = listOf("com.chisadin.wazemod", WazeModSourceDetector.PKG_WYN)
        assertEquals("com.chisadin.wazemod", WazeModSourceDetector.pickHostPackage(both, RadarSourcePreference.AUTO))
        assertEquals("com.chisadin.wazemod", WazeModSourceDetector.pickHostPackage(both, RadarSourcePreference.WAZE_MOD))
        assertEquals(WazeModSourceDetector.PKG_WYN, WazeModSourceDetector.pickHostPackage(both, RadarSourcePreference.WYN))
        assertEquals(
            WazeModSourceDetector.PKG_WYN,
            WazeModSourceDetector.pickHostPackage(listOf(WazeModSourceDetector.PKG_WYN), RadarSourcePreference.AUTO)
        )
        assertNull(WazeModSourceDetector.pickHostPackage(emptyList(), RadarSourcePreference.AUTO))
    }

    @Test
    fun wazeSnifferScoresClonedModAtLeast60WithCyanIconAndKeywords() {
        val cyan = 0xFF33CCFF.toInt()
        val pixels = IntArray(32 * 32) { cyan }
        val snap = NotificationSnapshot(
            key = "k1",
            packageName = "vn.custom.navmod",
            notificationId = 99,
            channelId = "waze_alert_channel",
            postTimeMs = 100L,
            isOngoing = false,
            category = "navigation",
            title = "Bắn tốc độ phía trước 300 m",
            titleBig = null,
            text = "Camera phạt nguội giới hạn 50 km/h",
            bigText = null,
            subText = "Võ Văn Kiệt",
            infoText = null,
            largeIconPixels = RawRgbaBitmap(32, 32, pixels)
        )
        val score = WazePackageSniffer().scoreNotificationSnapshot(snap)
        assertTrue("Expected score >= 60, got $score", score >= 60)
    }

    @Test
    fun wazeParserPrioritizesHazardBeforeTurnGuidance() {
        val snap = NotificationSnapshot(
            key = "wz_1",
            packageName = "com.chisadin.wazemod",
            notificationId = 7,
            channelId = "alerts",
            postTimeMs = 5_000L,
            isOngoing = false,
            category = "navigation",
            title = "Rẽ phải sau 300 m • CSGT phía trước",
            titleBig = null,
            text = "Giới hạn 50 km/h",
            bigText = null,
            subText = "Võ Văn Kiệt",
            infoText = null
        )
        val out = WazeParser().parse(snap)
        assertTrue("Expected Hazard output, got $out", out is WazeParseOutput.Hazard)
        val hz = (out as WazeParseOutput.Hazard).alert
        assertEquals(HazardType.POLICE_TRAP, hz.type)
        assertEquals(50, hz.speedLimitKmh)
        assertEquals(300, hz.distanceMeters)
    }
}
