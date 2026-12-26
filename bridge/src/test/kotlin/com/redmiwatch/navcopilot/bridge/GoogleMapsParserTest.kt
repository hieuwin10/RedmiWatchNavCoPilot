package com.redmiwatch.navcopilot.bridge

import com.redmiwatch.navcopilot.bridge.gmaps.GoogleMapsParser
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleMapsParserTest {

    private val parser = GoogleMapsParser()

    private fun snap(
        title: String? = null,
        text: String? = null,
        subText: String? = null,
        postTimeMs: Long = 10_000L
    ) = NotificationSnapshot(
        key = "gmaps_1",
        packageName = "com.google.android.apps.maps",
        notificationId = 1,
        channelId = "nav",
        postTimeMs = postTimeMs,
        isOngoing = true,
        category = "navigation",
        title = title,
        titleBig = null,
        text = text,
        bigText = null,
        subText = subText,
        infoText = null
    )

    @Test
    fun parsesVietnameseTurnRightDistanceEtaAndRemaining() {
        val frame = parser.parse(
            snap(
                title = "487 m",
                text = "Rẽ phải vào đường Võ Văn Kiệt",
                subText = "32 phút · 15,2 km · 16:22"
            )
        )
        assertNotNull(frame)
        assertEquals(NavSource.GOOGLE_MAPS, frame!!.source)
        assertEquals(ManeuverType.TURN_RIGHT, frame.maneuver)
        assertEquals(487, frame.distanceMeters)
        assertEquals(32, frame.remainingMinutes)
        assertEquals(15_200, frame.remainingDistanceMeters)
        assertEquals("16:22", frame.etaClockText)
        assertTrue(frame.streetName.contains("Võ Văn Kiệt"))
    }

    @Test
    fun parsesEnglishRoundaboutExitAndKmDistance() {
        val frame = parser.parse(
            snap(
                title = "1.2 km",
                text = "At the roundabout, take the 2nd exit onto Nguyen Hue",
                subText = "1 hr 5 min · 24 km · 18:45"
            )
        )
        assertNotNull(frame)
        assertEquals(ManeuverType.ROUNDABOUT_EXIT_2, frame!!.maneuver)
        assertEquals(1_200, frame.distanceMeters)
        assertEquals(65, frame.remainingMinutes)
        assertEquals(24_000, frame.remainingDistanceMeters)
        assertEquals("18:45", frame.etaClockText)
    }

    @Test
    fun uses8SecondContinuityFallbackWhenTextTemporarilyDropsArrow() {
        val first = parser.parse(snap(title = "300 m", text = "Rẽ trái vào Lê Lợi", postTimeMs = 1_000L))
        assertEquals(ManeuverType.TURN_LEFT, first?.maneuver)

        val second = parser.parse(snap(title = "200 m", text = "Lê Lợi", postTimeMs = 5_000L))
        assertEquals(ManeuverType.TURN_LEFT, second?.maneuver)
    }

    @Test
    fun detectsDestinationArrived() {
        val frame = parser.parse(snap(title = "Bạn đã đến nơi", text = "Chợ Bến Thành", postTimeMs = 20_000L))
        assertNotNull(frame)
        assertTrue(frame!!.isArrived)
        assertEquals(ManeuverType.DESTINATION_ARRIVED, frame.maneuver)
    }
}
