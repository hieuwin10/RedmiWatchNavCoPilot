package com.redmiwatch.navcopilot.watchrender

import com.redmiwatch.navcopilot.core.model.AverageSpeedZoneInfo
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.GeminiWatchCardPayload
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.LaneSlot
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSourceMode
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.core.model.WazeHazardBanner
import com.redmiwatch.navcopilot.watchrender.layer1.ChromaticGnaviNotificationRenderer
import com.redmiwatch.navcopilot.watchrender.layer1.TacticalUnicodeMapRenderer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchRenderersTest {

    private val mono = TacticalUnicodeMapRenderer()
    private val chromatic = ChromaticGnaviNotificationRenderer(monoRenderer = mono)

    private fun baseSnapshot(
        scenario: WatchCardScenario = WatchCardScenario.STANDARD_MANEUVER,
        colorMode: WatchMapColorMode = WatchMapColorMode.CHROMATIC_EMOJI_GNAVI,
        rotation: WatchDisplayRotation = WatchDisplayRotation.DEG_0
    ) = TacticalNavSnapshot(
        timestampMs = 1_000L,
        scenario = scenario,
        priority = DispatchPriority.MILESTONE_NORMAL,
        sourceMode = NavSourceMode.PARALLEL_GMAPS_NAV_WAZE_RADAR,
        watchDisplayRotation = rotation,
        maneuver = ManeuverType.TURN_RIGHT,
        distanceToTurnMeters = 487,
        primaryStreetName = "Đường Võ Văn Kiệt",
        lanes = listOf(
            LaneSlot(ManeuverType.STRAIGHT, false),
            LaneSlot(ManeuverType.TURN_RIGHT, true)
        ),
        currentSpeedKmh = 29,
        speedLimitKmh = 50,
        etaText = "16:22",
        remainingMinutesLabel = "32 ph",
        remainingDistanceLabel = "15 km",
        colorMode = colorMode,
        averageSpeedZone = AverageSpeedZoneInfo(850, 48, 35)
    )

    @Test
    fun chromaticRendersGnaviBadgesHazardAndAvgZone() {
        val hazardSnap = baseSnapshot(scenario = WatchCardScenario.WAZE_HAZARD_PREEMPT).copy(
            wazeHazard = WazeHazardBanner(HazardType.RED_LIGHT_CAMERA, "PHẠT NGUỘI", 300, 50)
        )
        val card = chromatic.render(hazardSnap)
        assertTrue(card.title.contains("PHẠT NGUỘI"))
        // Body must preserve upcoming maneuver instead of duplicating the hazard title.
        assertFalse("Hazard preempt body duplicated hazard title: ${card.fullBigText}", card.fullBigText.contains("PHẠT NGUỘI"))
        assertTrue(card.fullBigText.contains("487m"))
        assertTrue(card.fullBigText.contains("Võ Văn Kiệt"))
        assertTrue(card.fullBigText.contains("[GM+WZ]"))
        assertTrue(card.fullBigText.contains("km/h"))
        listOf("⬛", "🟦", "🟨", "🟥", "🟩").forEach { block ->
            assertFalse("Unexpected emoji block $block in ${card.fullBigText}", card.fullBigText.contains(block))
        }

        val avgSnap = baseSnapshot()
        val avgCard = chromatic.render(avgSnap)
        // Line 1 gives full width to street name without [GM+WZ] prefix.
        assertFalse("Line 1 should not start with [GM+WZ]: ${avgCard.bodyLines.first()}", avgCard.bodyLines.first().startsWith("[GM+WZ]"))
        assertTrue(avgCard.fullBigText.contains("AVG 48"))
        assertTrue(avgCard.fullBigText.contains("[GM+WZ]"))
        listOf("⬛", "🟦", "🟨", "🟥", "🟩").forEach { block ->
            assertFalse("Unexpected emoji block $block in ${avgCard.fullBigText}", avgCard.fullBigText.contains(block))
        }

        // Standard card without hazard/avg zone shows compact lane guide.
        val laneCard = chromatic.render(baseSnapshot().copy(averageSpeedZone = null))
        assertTrue("Expected compact lane line in ${laneCard.fullBigText}", laneCard.fullBigText.contains("Làn:"))
    }

    @Test
    fun disablesColorBlocksFallsBackToMonoRenderer() {
        val noColor = WatchFontProfile(supportColorBlockEmojis = false)
        val card = chromatic.render(baseSnapshot(), noColor)
        assertFalse(card.fullBigText.contains("🟦"))
        assertFalse(card.fullBigText.contains("🟥"))
    }

    @Test
    fun rendersAllScenariosCleanly() {
        val scenarios = listOf(
            baseSnapshot(WatchCardScenario.STANDARD_MANEUVER),
            baseSnapshot(WatchCardScenario.ROUNDABOUT).copy(maneuver = ManeuverType.ROUNDABOUT_EXIT_2),
            baseSnapshot(WatchCardScenario.HIGHWAY_FORK).copy(maneuver = ManeuverType.FORK_RIGHT),
            baseSnapshot(WatchCardScenario.WAZE_HAZARD_PREEMPT).copy(
                wazeHazard = WazeHazardBanner(HazardType.POLICE_TRAP, "CẢNH SÁT", 250, 60)
            ),
            baseSnapshot(WatchCardScenario.OVERSPEED_WARNING).copy(currentSpeedKmh = 68, speedLimitKmh = 50),
            baseSnapshot(WatchCardScenario.FREE_DRIVE_RADAR).copy(sourceMode = NavSourceMode.WAZE_FREE_DRIVE),
            baseSnapshot(WatchCardScenario.MANUAL_SPEEDO).copy(sourceMode = NavSourceMode.STANDBY),
            baseSnapshot(WatchCardScenario.ARRIVAL).copy(maneuver = ManeuverType.DESTINATION_ARRIVED),
            baseSnapshot(WatchCardScenario.GEMINI_ANSWER).copy(
                geminiCard = GeminiWatchCardPayload(
                    sessionId = "s1",
                    pageIndex = 1,
                    totalPages = 2,
                    promptSummary = "GEMINI (1/2)",
                    cleanAnswerText = "Phở Hòa Pasteur mở cửa từ 6 giờ sáng.",
                    extractedPoiName = "Phở Hòa Pasteur",
                    spokenReplyVi = "Phở Hòa Pasteur mở cửa từ 6 giờ sáng."
                )
            )
        )
        scenarios.forEach { snap ->
            val card = chromatic.render(snap)
            assertTrue("Title blank for ${snap.scenario}", card.title.isNotBlank())
            assertTrue("Body blank for ${snap.scenario}", card.bodyLines.isNotEmpty())
        }
    }

    @Test
    fun watchDisplayRotationCompensatesArrowVector() {
        val deg0 = chromatic.render(baseSnapshot(rotation = WatchDisplayRotation.DEG_0))
        val deg180 = chromatic.render(baseSnapshot(rotation = WatchDisplayRotation.DEG_180))
        assertTrue(deg0.title != deg180.title)
    }

    @Test
    fun monoModeDoesNotEmitChromaticBlocks() {
        val card = chromatic.render(baseSnapshot(colorMode = WatchMapColorMode.MONO_TACTICAL_ASCII))
        assertFalse(card.fullBigText.contains("🟦"))
        assertTrue(card.fullBigText.contains("[GM+WZ]"))
    }
}
