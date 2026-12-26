package com.redmiwatch.navcopilot.bridge

import com.redmiwatch.navcopilot.bridge.gmaps.CanonicalArrowTemplates
import com.redmiwatch.navcopilot.bridge.gmaps.ManeuverBitmapClassifier
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.RawRgbaBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class ManeuverBitmapClassifierTest {

    private val classifier = ManeuverBitmapClassifier()

    private fun templateToBitmap(grid32: BooleanArray): RawRgbaBitmap {
        val size = 64
        val pixels = IntArray(size * size)
        val white = 0xFFFFFFFF.toInt()
        for (y in 0 until size) {
            for (x in 0 until size) {
                val gx = x / 2
                val gy = y / 2
                if (grid32[gy * 32 + gx]) {
                    pixels[y * size + x] = white
                }
            }
        }
        return RawRgbaBitmap(size, size, pixels)
    }

    private fun buildRoundaboutExit2Bitmap(): RawRgbaBitmap {
        val size = 64
        val pixels = IntArray(size * size)
        val white = 0xFFFFFFFF.toInt()
        val cx = 32f
        val cy = 34f
        for (y in 0 until size) {
            for (x in 0 until size) {
                val d = hypot(x - cx, y - cy)
                val inRing = d in 10f..16f
                val inStem = x in 29..35 && y in 48..60
                val inTopExit = x in 29..35 && y in 4..21
                if (inRing || inStem || inTopExit) {
                    pixels[y * size + x] = white
                }
            }
        }
        return RawRgbaBitmap(size, size, pixels)
    }

    @Test
    fun classifiesCanonicalArrowsAccurately() {
        val templates = CanonicalArrowTemplates.all32x32()
        listOf(
            ManeuverType.STRAIGHT,
            ManeuverType.TURN_LEFT,
            ManeuverType.TURN_RIGHT
        ).forEach { expected ->
            val tpl = templates[expected] ?: error("Missing template for $expected")
            val result = classifier.classifyRgbaPixels(templateToBitmap(tpl))
            assertEquals("Expected $expected", expected, result.type)
            assertTrue("Low confidence for $expected: ${result.confidence}", result.confidence >= 0.58f)
        }
    }

    @Test
    fun detectsRoundaboutHoleAndReturnsSameResultFromDHashCache() {
        val rb = buildRoundaboutExit2Bitmap()
        val first = classifier.classifyRgbaPixels(rb)
        assertTrue("Expected enclosed hole >= 1, got ${first.enclosedHoles}", first.enclosedHoles >= 1)
        assertTrue(first.type.name.startsWith("ROUNDABOUT_"))

        val second = classifier.classifyRgbaPixels(rb)
        assertEquals(first, second)
        assertEquals(first.dHash, second.dHash)
    }

    @Test
    fun returnsUnknownForTinyOrNullBitmap() {
        assertEquals(ManeuverType.UNKNOWN, classifier.classifyRgbaPixels(null).type)
        assertEquals(
            ManeuverType.UNKNOWN,
            classifier.classifyRgbaPixels(RawRgbaBitmap(8, 8, IntArray(64))).type
        )
    }
}
