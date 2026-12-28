package com.redmiwatch.navcopilot.watchrender

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WazeHazardBanner
import com.redmiwatch.navcopilot.watchrender.layer2.FloydSteinbergQuantizer
import com.redmiwatch.navcopilot.watchrender.layer2.Gen2WatchfaceBinPackager
import com.redmiwatch.navcopilot.watchrender.layer2.GnaviWazeWatchRasterRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Layer2RasterAndBin3652Test {

    private val renderer = GnaviWazeWatchRasterRenderer()

    private fun sampleSnapshot(rotation: WatchDisplayRotation = WatchDisplayRotation.DEG_0) = TacticalNavSnapshot(
        timestampMs = 1_700_000_000_000L,
        scenario = WatchCardScenario.STANDARD_MANEUVER,
        priority = DispatchPriority.MILESTONE_NORMAL,
        watchDisplayRotation = rotation,
        maneuver = ManeuverType.TURN_RIGHT,
        distanceToTurnMeters = 487,
        primaryStreetName = "Võ Văn Kiệt",
        currentSpeedKmh = 29,
        speedLimitKmh = 50,
        etaText = "16:22",
        remainingMinutesLabel = "32 ph",
        remainingDistanceLabel = "15 km",
        routeProgressRatio = 0.42f,
        wazeHazard = WazeHazardBanner(HazardType.RED_LIGHT_CAMERA, "PHẠT NGUỘI", 300, 50)
    )

    @Test
    fun orientedLayoutSwapsDimensionsForLandscapeRotations() {
        assertEquals(410 to 502, renderer.computeOrientedLayoutSize(WatchDisplayRotation.DEG_0))
        assertEquals(410 to 502, renderer.computeOrientedLayoutSize(WatchDisplayRotation.DEG_180))
        assertEquals(502 to 410, renderer.computeOrientedLayoutSize(WatchDisplayRotation.DEG_90))
        assertEquals(502 to 410, renderer.computeOrientedLayoutSize(WatchDisplayRotation.DEG_270))
    }

    @Test
    fun softwareRasterizerProduces410x502RoundedFrameForAll4RotationsAndDayNight() {
        WatchDisplayRotation.entries.forEach { rot ->
            val rgba = renderer.renderSoftwarePreviewRgba(sampleSnapshot(rot), isNightMode = rot == WatchDisplayRotation.DEG_180)
            assertEquals(410, rgba.width)
            assertEquals(502, rgba.height)
            assertEquals(410 * 502, rgba.pixels.size)
            // Outer corner pixel must be clipped transparent (R=48px AMOLED mask)
            assertEquals(0, (rgba.pixels[0] ushr 24) and 0xFF)
            // Center pixel must be opaque
            assertEquals(0xFF, (rgba.pixels[251 * 410 + 205] ushr 24) and 0xFF)
        }
    }

    @Test
    fun floydSteinbergQuantizesTo240ColorsAndPacksValidGen2Bin3652() {
        val rgba = renderer.renderSoftwarePreviewRgba(sampleSnapshot(WatchDisplayRotation.DEG_90), isNightMode = true)
        val quantized = FloydSteinbergQuantizer.quantize240(rgba)
        assertEquals(410, quantized.width)
        assertEquals(502, quantized.height)
        assertTrue(quantized.paletteRgb.size <= FloydSteinbergQuantizer.MAX_COLORS)
        assertEquals(410 * 502, quantized.indices.size)

        val bin = Gen2WatchfaceBinPackager.packExperimentalBin(quantized, rotationDegrees = 90)
        val header = Gen2WatchfaceBinPackager.parseAndVerifyHeader(bin)
        assertNotNull(header)
        assertEquals(Gen2WatchfaceBinPackager.MAGIC_HEADER, header!!.magic)
        assertEquals(Gen2WatchfaceBinPackager.DEVICE_TYPE_REDMI_WATCH_5_LITE, header.deviceType)
        assertEquals(410, header.width)
        assertEquals(502, header.height)
        assertEquals(90, header.rotationDegrees)
        assertEquals(quantized.paletteRgb.size, header.paletteSize)

        // Flip one payload byte -> CRC32 verification must reject corrupted .bin
        val corrupted = bin.copyOf()
        corrupted[corrupted.lastIndex] = (corrupted.last().toInt() xor 0xFF).toByte()
        assertNull(Gen2WatchfaceBinPackager.parseAndVerifyHeader(corrupted))
    }

    @Test
    fun allFourWatchRotationsProduceDistinctRotatedBuffers() {
        val hashes = WatchDisplayRotation.entries.map { rot ->
            renderer.renderSoftwarePreviewRgba(sampleSnapshot(rot), isNightMode = false).pixels.contentHashCode()
        }.toSet()
        assertEquals("Expected 4 distinct rotated raster buffers", 4, hashes.size)
    }

    @Test
    fun projectRouteToLocalMetersRotatesHeadingUpAndHandlesShortInput() {
        assertNull(
            renderer.projectRouteToLocalMeters(10.75, 106.66, 0f, emptyList())
        )
        // Due north of vehicle at bearing 0° => x ~ 0, y < 0 (ahead)
        val northRoute = listOf(
            com.redmiwatch.navcopilot.watchrender.layer2.GeoPoint(10.7500, 106.6600),
            com.redmiwatch.navcopilot.watchrender.layer2.GeoPoint(10.7510, 106.6600)
        )
        val facingNorth = renderer.projectRouteToLocalMeters(10.7500, 106.6600, 0f, northRoute)
        assertNotNull(facingNorth)
        assertEquals(0f, facingNorth!!.routePolylineMeters[1].x, 1.5f)
        assertTrue("Expected ahead (-Y) coordinate, got ${facingNorth.routePolylineMeters[1].y}", facingNorth.routePolylineMeters[1].y < -100f)

        // Same point when facing East (90°) => appears to the LEFT (x < 0, y ~ 0)
        val facingEast = renderer.projectRouteToLocalMeters(10.7500, 106.6600, 90f, northRoute)
        assertNotNull(facingEast)
        assertTrue("Expected left (-X) coordinate, got ${facingEast!!.routePolylineMeters[1].x}", facingEast.routePolylineMeters[1].x < -100f)
        assertEquals(0f, facingEast.routePolylineMeters[1].y, 1.5f)
    }

    @Test
    fun dynamicZoomAndFallbackGeometryCoverRoundaboutUTurnForkAndSpecialScenarios() {
        assertEquals(1.35f, renderer.computePixelsPerMeter(50), 0.001f)
        assertEquals(0.95f, renderer.computePixelsPerMeter(150), 0.001f)
        assertEquals(0.62f, renderer.computePixelsPerMeter(400), 0.001f)

        val roundabout = renderer.synthesizeFallbackGeometry(sampleSnapshot().copy(maneuver = ManeuverType.ROUNDABOUT_EXIT_2))
        assertTrue(roundabout.majorRoadsMeters.isNotEmpty())
        assertTrue(roundabout.routePolylineMeters.size > 6)

        val uTurn = renderer.synthesizeFallbackGeometry(sampleSnapshot().copy(maneuver = ManeuverType.U_TURN_LEFT))
        assertTrue(uTurn.routePolylineMeters.size > 6)

        val fork = renderer.synthesizeFallbackGeometry(sampleSnapshot().copy(maneuver = ManeuverType.FORK_RIGHT))
        assertTrue(fork.majorRoadsMeters.size >= 2)

        val arrival = renderer.synthesizeFallbackGeometry(sampleSnapshot().copy(maneuver = ManeuverType.DESTINATION_ARRIVED))
        assertNotNull(arrival.destinationPointMeters)

        listOf(
            sampleSnapshot().copy(scenario = WatchCardScenario.ARRIVAL, maneuver = ManeuverType.DESTINATION_ARRIVED),
            sampleSnapshot().copy(scenario = WatchCardScenario.FREE_DRIVE_RADAR, wazeHazard = null),
            sampleSnapshot().copy(scenario = WatchCardScenario.MANUAL_SPEEDO, wazeHazard = null),
            sampleSnapshot().copy(scenario = WatchCardScenario.STANDARD_MANEUVER, distanceToTurnMeters = 0, primaryStreetName = "", wazeHazard = null)
        ).forEach { snap ->
            val rgba = renderer.renderSoftwarePreviewRgba(snap, isNightMode = true)
            assertEquals(410 * 502, rgba.pixels.size)
            assertEquals(0, (rgba.pixels[0] ushr 24) and 0xFF)
            assertEquals(0xFF, (rgba.pixels[251 * 410 + 205] ushr 24) and 0xFF)
        }
    }
}
