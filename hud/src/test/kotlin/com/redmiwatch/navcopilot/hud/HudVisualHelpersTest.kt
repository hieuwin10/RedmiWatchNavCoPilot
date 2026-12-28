package com.redmiwatch.navcopilot.hud

import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.hud.cockpit.CockpitLayoutClass
import com.redmiwatch.navcopilot.hud.cockpit.computeAntiBurnInOffsetDp
import com.redmiwatch.navcopilot.hud.cockpit.computeMediaProgress
import com.redmiwatch.navcopilot.hud.cockpit.formatDistanceCompact
import com.redmiwatch.navcopilot.hud.cockpit.formatMediaDuration
import com.redmiwatch.navcopilot.hud.cockpit.formatTrackDurationVi
import com.redmiwatch.navcopilot.hud.cockpit.normalizeMicRmsBars
import com.redmiwatch.navcopilot.hud.cockpit.resolveCockpitLayoutClass
import com.redmiwatch.navcopilot.hud.model.toGlyphAndViLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HudVisualHelpersTest {

    @Test
    fun resolveCockpitLayoutClassCoversAllFourBreakpoints() {
        assertEquals(CockpitLayoutClass.PHONE_PORTRAIT, resolveCockpitLayoutClass(412f, 915f))
        assertEquals(CockpitLayoutClass.PHONE_PORTRAIT, resolveCockpitLayoutClass(360f, 800f))
        assertEquals(CockpitLayoutClass.TABLET_PORTRAIT, resolveCockpitLayoutClass(720f, 1024f))
        assertEquals(CockpitLayoutClass.PHONE_LANDSCAPE, resolveCockpitLayoutClass(780f, 390f))
        assertEquals(CockpitLayoutClass.TABLET_LANDSCAPE, resolveCockpitLayoutClass(1280f, 800f))
        assertEquals(CockpitLayoutClass.TABLET_LANDSCAPE, resolveCockpitLayoutClass(900f, 600f))
    }

    @Test
    fun computeAntiBurnInOffsetDpRespectsModeThresholdAndBounds() {
        assertEquals(0f to 0f, computeAntiBurnInOffsetDp(0L, isNightAmoled = true))
        assertEquals(0f to 0f, computeAntiBurnInOffsetDp(59L, isNightAmoled = true))
        assertEquals(0f to 0f, computeAntiBurnInOffsetDp(300L, isNightAmoled = false))

        var sawNonZero = false
        for (sec in 60L..600L step 15L) {
            val (dx, dy) = computeAntiBurnInOffsetDp(sec, isNightAmoled = true)
            assertTrue("dx out of bounds: $dx", dx in -4f..4f)
            assertTrue("dy out of bounds: $dy", dy in -4f..4f)
            if (dx != 0f || dy != 0f) sawNonZero = true
        }
        assertTrue("Expected non-zero Lissajous offset after 60s", sawNonZero)
    }

    @Test
    fun mediaAndDistanceFormattersHandleEdgeCases() {
        assertEquals("0:00", formatMediaDuration(-1000L))
        assertEquals("0:00", formatMediaDuration(0L))
        assertEquals("1:24", formatMediaDuration(84_000L))
        assertEquals("3:05", formatMediaDuration(185_000L))

        assertEquals(0f, computeMediaProgress(1000L, 0L), 0.001f)
        assertEquals(0f, computeMediaProgress(-500L, 10_000L), 0.001f)
        assertEquals(0.5f, computeMediaProgress(5_000L, 10_000L), 0.001f)
        assertEquals(1f, computeMediaProgress(15_000L, 10_000L), 0.001f)

        assertEquals("0 m", formatDistanceCompact(-10f))
        assertEquals("450 m", formatDistanceCompact(450f))
        assertEquals("12.4 km", formatDistanceCompact(12_400f))

        assertEquals("0 ph", formatTrackDurationVi(1000L, 1000L))
        assertEquals("18 ph", formatTrackDurationVi(0L, 18L * 60_000L))
        assertEquals("1g 12p", formatTrackDurationVi(0L, 72L * 60_000L))
    }

    @Test
    fun normalizeMicRmsBarsReturnsBoundedSevenBarEnvelope() {
        val quiet = normalizeMicRmsBars(-60f, 0f, barCount = 7)
        val loud = normalizeMicRmsBars(-10f, 0f, barCount = 7)

        assertEquals(7, quiet.size)
        assertEquals(7, loud.size)
        quiet.forEach { assertTrue("quiet bar out of range: $it", it in 0.15f..1f) }
        loud.forEach { assertTrue("loud bar out of range: $it", it in 0.15f..1f) }
        assertTrue("Expected loud average > quiet average", loud.average() > quiet.average())
    }

    @Test
    fun all24ManeuverTypesProvideNonBlankGlyphAndVietnameseLabel() {
        assertEquals(24, ManeuverType.entries.size)
        ManeuverType.entries.forEach { maneuver ->
            val (glyph, labelVi) = maneuver.toGlyphAndViLabel()
            assertTrue("Empty glyph for $maneuver", glyph.isNotBlank())
            assertTrue("Empty Vietnamese label for $maneuver", labelVi.isNotBlank())
        }
    }

    @Test
    fun resolveWatchRotationVisualSpecMapsAll4AnglesAndCrownEdges() {
        val d0 = com.redmiwatch.navcopilot.hud.cockpit.resolveWatchRotationVisualSpec(
            com.redmiwatch.navcopilot.core.model.WatchDisplayRotation.DEG_0
        )
        assertEquals(0, d0.degrees)
        assertEquals(false, d0.isLandscape)
        assertEquals(410f / 502f, d0.aspectRatio, 0.001f)
        assertEquals(com.redmiwatch.navcopilot.hud.cockpit.WatchCrownEdge.RIGHT, d0.crownEdge)
        assertEquals(0f, d0.counterRotatePreviewDegrees, 0.001f)

        val d90 = com.redmiwatch.navcopilot.hud.cockpit.resolveWatchRotationVisualSpec(
            com.redmiwatch.navcopilot.core.model.WatchDisplayRotation.DEG_90
        )
        assertEquals(90, d90.degrees)
        assertEquals(true, d90.isLandscape)
        assertEquals(502f / 410f, d90.aspectRatio, 0.001f)
        assertEquals(com.redmiwatch.navcopilot.hud.cockpit.WatchCrownEdge.TOP, d90.crownEdge)
        assertEquals(-90f, d90.counterRotatePreviewDegrees, 0.001f)

        val d180 = com.redmiwatch.navcopilot.hud.cockpit.resolveWatchRotationVisualSpec(
            com.redmiwatch.navcopilot.core.model.WatchDisplayRotation.DEG_180
        )
        assertEquals(180, d180.degrees)
        assertEquals(false, d180.isLandscape)
        assertEquals(410f / 502f, d180.aspectRatio, 0.001f)
        assertEquals(com.redmiwatch.navcopilot.hud.cockpit.WatchCrownEdge.LEFT, d180.crownEdge)
        assertEquals(-180f, d180.counterRotatePreviewDegrees, 0.001f)

        val d270 = com.redmiwatch.navcopilot.hud.cockpit.resolveWatchRotationVisualSpec(
            com.redmiwatch.navcopilot.core.model.WatchDisplayRotation.DEG_270
        )
        assertEquals(270, d270.degrees)
        assertEquals(true, d270.isLandscape)
        assertEquals(502f / 410f, d270.aspectRatio, 0.001f)
        assertEquals(com.redmiwatch.navcopilot.hud.cockpit.WatchCrownEdge.BOTTOM, d270.crownEdge)
        assertEquals(-270f, d270.counterRotatePreviewDegrees, 0.001f)
    }

    @Test
    fun turnApproachGraphemeAndGatekeeperHelpersWorkCleanly() {
        assertEquals(0.05f, com.redmiwatch.navcopilot.hud.cockpit.computeTurnApproachProgress(null), 0.001f)
        assertEquals(0.05f, com.redmiwatch.navcopilot.hud.cockpit.computeTurnApproachProgress(500), 0.001f)
        assertEquals(0.50f, com.redmiwatch.navcopilot.hud.cockpit.computeTurnApproachProgress(250), 0.001f)
        assertEquals(1.00f, com.redmiwatch.navcopilot.hud.cockpit.computeTurnApproachProgress(0), 0.001f)

        assertEquals("⭐", com.redmiwatch.navcopilot.hud.cockpit.extractFirstGrapheme(""))
        assertEquals("🏠", com.redmiwatch.navcopilot.hud.cockpit.extractFirstGrapheme("🏠 Nhà riêng"))
        assertEquals("❤️", com.redmiwatch.navcopilot.hud.cockpit.extractFirstGrapheme("❤️abc"))

        com.redmiwatch.navcopilot.core.model.GatekeeperState.entries.forEach { st ->
            val label = com.redmiwatch.navcopilot.hud.cockpit.formatGatekeeperStatusVi(st)
            assertTrue("Blank label for $st", label.isNotBlank())
            assertTrue("Should not expose raw enum name $st", label != st.name)
        }
    }
}
