package com.redmiwatch.navcopilot.watchrender

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WazeHazardBanner
import com.redmiwatch.navcopilot.watchrender.layer2.CompactVectorRouteCodec
import com.redmiwatch.navcopilot.watchrender.layer2.FloydSteinbergQuantizer
import com.redmiwatch.navcopilot.watchrender.layer2.Gen2WatchfaceBinPackager
import com.redmiwatch.navcopilot.watchrender.layer2.GeoPoint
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

    @Test
    fun compactKbBinCompresses410x502FrameIntoKilobytesAndRoundTrips() {
        val rgba = renderer.renderSoftwarePreviewRgba(sampleSnapshot(), isNightMode = true)
        listOf(
            com.redmiwatch.navcopilot.core.model.WatchCompressionPreset.ULTRA_KB_16,
            com.redmiwatch.navcopilot.core.model.WatchCompressionPreset.BALANCED_KB_32
        ).forEach { preset ->
            val packed = Gen2WatchfaceBinPackager.packCompactKbBin(rgba, preset, rotationDegrees = 0)
            assertTrue("Expected CRC32 OK for $preset", packed.crc32Ok)
            assertTrue(
                "Expected $preset < 45 KB but was ${packed.compressedBytes} bytes",
                packed.compressedBytes < 45 * 1024
            )
            assertTrue("Expected v2 legacy > 200 KB but was ${packed.legacyV2Bytes}", packed.legacyV2Bytes > 200 * 1024)
            assertTrue("Expected significant KB savings for $preset: ${packed.savedPercentVsV2}%", packed.savedPercentVsV2 >= 75)

            val header = Gen2WatchfaceBinPackager.parseAndVerifyCompactHeader(packed.bytes)
            assertNotNull("Expected valid RW5L v3 header for $preset", header)
            assertEquals(3, header!!.version)
            assertEquals(3652, header.deviceType)

            val decoded = Gen2WatchfaceBinPackager.decompressToIndexed(packed.bytes)
            assertNotNull("Expected valid decompression for $preset", decoded)
            val expected = FloydSteinbergQuantizer.quantizeFlat(rgba, preset.paletteColors)
            assertEquals(expected.width, decoded!!.width)
            assertEquals(expected.height, decoded.height)
            assertTrue("Decoded palette indices mismatch for $preset", expected.indices.contentEquals(decoded.indices))
        }
    }

    @Test
    fun compactVectorRouteCodecEncodes300PointsUnder3KbAndRoundTrips() {
        val points = (0 until 300).map { i ->
            GeoPoint(10.7500 + i * 0.0005, 106.6600 + i * 0.0003 + kotlin.math.sin(i * 0.1) * 0.0004)
        }
        val maneuvers = (0 until 12).map { k ->
            (k * 24) to if (k % 2 == 0) ManeuverType.TURN_RIGHT else ManeuverType.TURN_LEFT
        }
        val encoded = CompactVectorRouteCodec.encodeRouteToKb(points, maneuvers)
        assertTrue("Expected encoded vector route < 3 KB, got ${encoded.size} bytes", encoded.size in 1 until 3072)

        val decoded = CompactVectorRouteCodec.decodeRouteFromKb(encoded)
        assertNotNull(decoded)
        val (decPts, decMans) = decoded!!
        assertEquals(300, decPts.size)
        assertEquals(12, decMans.size)
        for (i in points.indices) {
            assertTrue(
                "Lat drift at $i",
                kotlin.math.abs(points[i].lat - decPts[i].lat) < 0.00002
            )
            assertTrue(
                "Lng drift at $i",
                kotlin.math.abs(points[i].lng - decPts[i].lng) < 0.00002
            )
        }
        assertEquals(maneuvers, decMans)
    }

    @Test
    fun textLargeArrowModeAndCustomizationRenderCleanlyAll4Rotations() {
        WatchDisplayRotation.entries.forEach { rot ->
            com.redmiwatch.navcopilot.core.model.WatchMapAccentStyle.entries.forEach { accent ->
                val cust = com.redmiwatch.navcopilot.core.model.WatchDisplayCustomization(
                    displayMode = com.redmiwatch.navcopilot.core.model.WatchScreenDisplayMode.TEXT_LARGE_ARROW,
                    accentStyle = accent,
                    fontScale = com.redmiwatch.navcopilot.core.model.WatchFontScale.LARGE,
                    batterySaverMode = true
                )
                val rgba = renderer.renderSoftwarePreviewRgba(
                    snapshot = sampleSnapshot().copy(watchDisplayRotation = rot),
                    isNightMode = true,
                    customization = cust
                )
                assertEquals(410, rgba.width)
                assertEquals(502, rgba.height)
                assertEquals(0, (rgba.pixels[0] ushr 24) and 0xFF)
                val packed = Gen2WatchfaceBinPackager.packCompactKbBin(
                    rgba,
                    com.redmiwatch.navcopilot.core.model.WatchCompressionPreset.ULTRA_KB_16,
                    rot.degrees
                )
                assertTrue("Expected TEXT_LARGE_ARROW frame < 20 KB, got ${packed.compressedBytes}", packed.compressedBytes < 20 * 1024)
            }
        }
    }
}
