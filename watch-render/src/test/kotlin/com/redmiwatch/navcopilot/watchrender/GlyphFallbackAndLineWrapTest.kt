package com.redmiwatch.navcopilot.watchrender

import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.watchrender.layer1.GlyphCalibrationSuite
import com.redmiwatch.navcopilot.watchrender.layer1.GlyphFallbackRegistry
import com.redmiwatch.navcopilot.watchrender.layer1.WatchLineWrapCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphFallbackAndLineWrapTest {

    private val registry = GlyphFallbackRegistry()
    private val lineCalc = WatchLineWrapCalculator()

    @Test
    fun fallbackRespectsFontProfileFlagsAndBlockedCodepoints() {
        val fullProfile = WatchFontProfile()
        assertEquals("🟦", registry.resolve("🟦", fullProfile))
        assertEquals("┏", registry.resolve("┏", fullProfile))
        assertEquals("\u2800", registry.resolve("\u2800", fullProfile))

        val degradedProfile = WatchFontProfile(
            supportBrailleBlank = false,
            supportHeavyBoxDrawing = false,
            supportRoundCorners = false,
            supportShadeBlocks = false,
            supportArrowEmojis = false,
            supportColorBlockEmojis = false
        )
        assertEquals("\u2007", registry.resolve("\u2800", degradedProfile))
        val noBrailleOrFigure = degradedProfile.copy(blockedCodepoints = setOf(0x2007))
        assertEquals(" .", registry.resolve("\u2800", noBrailleOrFigure))
        assertEquals("┌", registry.resolve("┏", degradedProfile))
        assertEquals("+", registry.resolve("┏", degradedProfile.copy(blockedCodepoints = setOf("┌".codePointAt(0)))))
        assertEquals("#", registry.resolve("▓", degradedProfile))
        assertEquals("◀", registry.resolve("⬅️", degradedProfile))
        assertEquals("<-", registry.resolve("⬅️", degradedProfile.copy(blockedCodepoints = setOf("◀".codePointAt(0)))))
        assertEquals("■", registry.resolve("🟦", degradedProfile))
        assertEquals("#", registry.resolve("🟦", degradedProfile.copy(blockedCodepoints = setOf("■".codePointAt(0)))))
        assertEquals("▲", registry.resolve("🟥", degradedProfile))
        assertEquals("!", registry.resolve("🟥", degradedProfile.copy(blockedCodepoints = setOf("▲".codePointAt(0)))))

        val blockedBlue = WatchFontProfile(blockedCodepoints = setOf("🟦".codePointAt(0)))
        assertEquals("■", registry.resolve("🟦", blockedBlue))
    }

    @Test
    fun lineWrapRespectsVirtualPxAndVietnameseGraphemes() {
        val longStreet = "Đường Nguyễn Thị Minh Khai nối dài Phường Bến Thành Quận 1"
        val fitted = lineCalc.fitSingleLine(longStreet, maxVpx = 180)
        assertTrue(fitted.endsWith("…"))
        assertTrue(lineCalc.measureVirtualPx(fitted) <= 180)

        val wrapped = lineCalc.wrapParagraph(longStreet, maxVpx = 180, maxLines = 3)
        assertEquals(3, wrapped.size)
        assertTrue(wrapped.all { lineCalc.measureVirtualPx(it) <= 180 })
        assertTrue(wrapped.last().endsWith("…"))
    }

    @Test
    fun calibrationSuiteHas5CardsAndAppliesTofuFailure() {
        for (i in 1..GlyphCalibrationSuite.TOTAL_CARDS) {
            val card = GlyphCalibrationSuite.buildCard(i)
            assertTrue(card.title.contains("$i/5"))
            assertTrue(card.bodyLines.isNotEmpty())
        }
        val updated = GlyphCalibrationSuite.applyTofuFailure(WatchFontProfile(), "COLOR_BLOCKS")
        assertFalse(updated.supportColorBlockEmojis)
        val updatedBox = GlyphCalibrationSuite.applyTofuFailure(updated, "HEAVY_BOX")
        assertFalse(updatedBox.supportHeavyBoxDrawing)
    }

    @Test
    fun newLayer1TurnArrowsAndHazardEmojisFallbackCleanly() {
        val degraded = WatchFontProfile(
            supportArrowEmojis = false,
            supportColorBlockEmojis = false
        )
        assertEquals("→", registry.resolve("↱", degraded))
        assertEquals("←", registry.resolve("↰", degraded))
        assertEquals("↓", registry.resolve("↴", degraded))
        assertEquals("↓", registry.resolve("↲", degraded))
        assertEquals("[!]", registry.resolve("🚨", degraded))
        assertEquals("[!]", registry.resolve("⚠️", degraded))
        assertEquals("[DICH]", registry.resolve("🏁", degraded))
    }
}
