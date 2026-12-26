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
}
