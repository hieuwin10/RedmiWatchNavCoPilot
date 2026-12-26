package com.redmiwatch.navcopilot.bridge.gmaps

import android.graphics.Bitmap
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.RawRgbaBitmap
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

data class BitmapClassification(
    val type: ManeuverType,
    val confidence: Float,
    val dHash: Long,
    val enclosedHoles: Int
)

/**
 * Pure-JVM offline arrow icon classifier using:
 * Normalized 32x32 Binary Grid + Template IoU + 64-bit dHash LRU cache
 * + Upper Left/Right Balance + BFS Euler Hole Count for roundabouts (exits 1-5).
 */
class ManeuverBitmapClassifier(
    rawTemplates: Map<ManeuverType, BooleanArray> = CanonicalArrowTemplates.all32x32()
) {
    private val templates: Map<ManeuverType, BooleanArray> = rawTemplates.mapValues { (_, tpl) ->
        normalizeTo32x32(tpl, srcSize = 32, padding = 2) ?: tpl
    }
    private val cache = object : LinkedHashMap<Long, BitmapClassification>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, BitmapClassification>?): Boolean =
            size > 64
    }

    fun classify(bitmap: Bitmap?): BitmapClassification {
        if (bitmap == null || bitmap.isRecycled || bitmap.width < 12 || bitmap.height < 12) {
            return BitmapClassification(ManeuverType.UNKNOWN, 0f, 0L, 0)
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return classifyRgbaPixels(RawRgbaBitmap(bitmap.width, bitmap.height, pixels))
    }

    fun classifyRgbaPixels(raw: RawRgbaBitmap?): BitmapClassification {
        if (raw == null || raw.width < 12 || raw.height < 12 || raw.pixels.size < raw.width * raw.height) {
            return BitmapClassification(ManeuverType.UNKNOWN, 0f, 0L, 0)
        }

        val quickHash = computeDHash64(raw)
        synchronized(cache) {
            cache[quickHash]?.let { return it }
        }

        val scaled = scalePixelsBilinear(raw, 64, 64)
        val gray = IntArray(64 * 64)
        var transparentCount = 0
        for (i in scaled.indices) {
            val c = scaled[i]
            val a = (c ushr 24) and 0xFF
            if (a < 40) {
                transparentCount++
                gray[i] = -1
            } else {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                gray[i] = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            }
        }

        val foregroundMask = buildForegroundMask(gray, transparentCount > 300)
        val grid = normalizeTo32x32(foregroundMask, srcSize = 64, padding = 2)
            ?: return BitmapClassification(ManeuverType.UNKNOWN, 0f, quickHash, 0)

        val holes = countEnclosedHoles(grid, size = 32)
        if (holes >= 1) {
            val rbType = classifyRoundaboutExit(grid, size = 32)
            val result = BitmapClassification(rbType, confidence = 0.86f, quickHash, holes)
            synchronized(cache) { cache[quickHash] = result }
            return result
        }

        var bestType = ManeuverType.UNKNOWN
        var bestScore = 0f
        var secondScore = 0f

        for ((type, tpl) in templates) {
            if (type.name.startsWith("ROUNDABOUT_")) continue
            val iou = computeIoU(grid, tpl)
            val lrBalanceMatch = computeLeftRightBalanceScore(grid, tpl)
            val score = 0.78f * iou + 0.22f * lrBalanceMatch
            if (score > bestScore) {
                secondScore = bestScore
                bestScore = score
                bestType = type
            } else if (score > secondScore) {
                secondScore = score
            }
        }

        val margin = (bestScore - secondScore).coerceAtLeast(0f)
        val finalConfidence = (bestScore + margin * 0.5f).coerceIn(0f, 1f)
        val result = BitmapClassification(
            type = if (finalConfidence >= MIN_CONFIDENCE) bestType else ManeuverType.UNKNOWN,
            confidence = finalConfidence,
            dHash = quickHash,
            enclosedHoles = holes
        )
        synchronized(cache) { cache[quickHash] = result }
        return result
    }

    private fun buildForegroundMask(gray: IntArray, hasAlphaCutout: Boolean): BooleanArray {
        val mask = BooleanArray(64 * 64)
        if (hasAlphaCutout) {
            for (i in gray.indices) mask[i] = gray[i] >= 0
            return mask
        }
        val sampleCoords = listOf(
            8 to 8, 55 to 8, 8 to 55, 55 to 55,
            32 to 6, 6 to 32, 57 to 32, 32 to 57
        )
        val bgMean = sampleCoords.map { gray[it.second * 64 + it.first].coerceAtLeast(0) }.average()
        val threshold = 48.0
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                val dx = x - 31.5
                val dy = y - 31.5
                if (dx * dx + dy * dy > 31.5 * 31.5) continue
                val idx = y * 64 + x
                val lum = gray[idx]
                if (lum >= 0 && abs(lum - bgMean) > threshold) {
                    mask[idx] = true
                }
            }
        }
        return mask
    }

    private fun normalizeTo32x32(src: BooleanArray, srcSize: Int, padding: Int): BooleanArray? {
        var minX = srcSize
        var minY = srcSize
        var maxX = -1
        var maxY = -1
        for (y in 0 until srcSize) {
            for (x in 0 until srcSize) {
                if (src[y * srcSize + x]) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return null
        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val span = max(bw, bh).toFloat()
        val inner = (32 - padding * 2).toFloat()
        val scale = inner / span
        val offsetX = padding + (inner - bw * scale) / 2f
        val offsetY = padding + (inner - bh * scale) / 2f

        val dst = BooleanArray(32 * 32)
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                val sx = (minX + (x - offsetX) / scale).toInt()
                val sy = (minY + (y - offsetY) / scale).toInt()
                if (sx in 0 until srcSize && sy in 0 until srcSize) {
                    dst[y * 32 + x] = src[sy * srcSize + sx]
                }
            }
        }
        return dst
    }

    private fun countEnclosedHoles(grid: BooleanArray, size: Int): Int {
        val visited = BooleanArray(size * size)
        val q = ArrayDeque<Int>()
        fun pushIfEmpty(x: Int, y: Int) {
            if (x !in 0 until size || y !in 0 until size) return
            val i = y * size + x
            if (!visited[i] && !grid[i]) {
                visited[i] = true
                q.add(i)
            }
        }
        for (k in 0 until size) {
            pushIfEmpty(k, 0)
            pushIfEmpty(k, size - 1)
            pushIfEmpty(0, k)
            pushIfEmpty(size - 1, k)
        }
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            val x = cur % size
            val y = cur / size
            pushIfEmpty(x - 1, y)
            pushIfEmpty(x + 1, y)
            pushIfEmpty(x, y - 1)
            pushIfEmpty(x, y + 1)
        }
        var holes = 0
        for (y in 1 until size - 1) {
            for (x in 1 until size - 1) {
                val idx = y * size + x
                if (!visited[idx] && !grid[idx]) {
                    var area = 0
                    val hq = ArrayDeque<Int>()
                    visited[idx] = true
                    hq.add(idx)
                    while (hq.isNotEmpty()) {
                        val c = hq.removeFirst()
                        area++
                        val cx = c % size
                        val cy = c / size
                        val neighbors = arrayOf(cx - 1 to cy, cx + 1 to cy, cx to cy - 1, cx to cy + 1)
                        for ((nx, ny) in neighbors) {
                            if (nx in 0 until size && ny in 0 until size) {
                                val ni = ny * size + nx
                                if (!visited[ni] && !grid[ni]) {
                                    visited[ni] = true
                                    hq.add(ni)
                                }
                            }
                        }
                    }
                    if (area >= MIN_ROUNDABOUT_HOLE_PIXELS) holes++
                }
            }
        }
        return holes
    }

    private fun classifyRoundaboutExit(grid: BooleanArray, size: Int): ManeuverType {
        val cx = size / 2f
        val cy = size / 2f
        var bestAngleDeg = -1
        var bestMass = 0

        for (deg in 0 until 360 step 10) {
            if (deg in 155..205) continue
            val rad = Math.toRadians((deg - 90).toDouble())
            var mass = 0
            for (r in 9..15) {
                val x = (cx + cos(rad) * r).roundToInt()
                val y = (cy + sin(rad) * r).roundToInt()
                if (x in 0 until size && y in 0 until size && grid[y * size + x]) mass++
            }
            if (mass > bestMass) {
                bestMass = mass
                bestAngleDeg = deg
            }
        }

        return when {
            bestMass < 3 -> ManeuverType.ROUNDABOUT_GENERIC
            bestAngleDeg in 45..135 -> ManeuverType.ROUNDABOUT_EXIT_1
            bestAngleDeg in 330..360 || bestAngleDeg in 0..30 -> ManeuverType.ROUNDABOUT_EXIT_2
            bestAngleDeg in 235..315 -> ManeuverType.ROUNDABOUT_EXIT_3
            bestAngleDeg in 206..234 -> ManeuverType.ROUNDABOUT_EXIT_4
            bestAngleDeg in 136..154 -> ManeuverType.ROUNDABOUT_EXIT_5
            else -> ManeuverType.ROUNDABOUT_GENERIC
        }
    }

    private fun computeIoU(a: BooleanArray, b: BooleanArray): Float {
        var inter = 0
        var union = 0
        for (i in a.indices) {
            if (a[i] && b[i]) inter++
            if (a[i] || b[i]) union++
        }
        return if (union == 0) 0f else inter.toFloat() / union.toFloat()
    }

    private fun computeLeftRightBalanceScore(a: BooleanArray, b: BooleanArray): Float {
        fun leftRatio(g: BooleanArray): Float {
            var left = 0
            var total = 0
            for (y in 0 until 20) {
                for (x in 0 until 32) {
                    if (g[y * 32 + x]) {
                        total++
                        if (x < 16) left++
                    }
                }
            }
            return if (total == 0) 0.5f else left.toFloat() / total
        }
        return (1f - abs(leftRatio(a) - leftRatio(b)) * 2f).coerceIn(0f, 1f)
    }

    fun computeDHash64(raw: RawRgbaBitmap): Long {
        val small = scalePixelsBilinear(raw, 9, 8)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val c1 = small[y * 9 + x]
                val c2 = small[y * 9 + x + 1]
                val l1 = 0.299 * ((c1 ushr 16) and 0xFF) + 0.587 * ((c1 ushr 8) and 0xFF) + 0.114 * (c1 and 0xFF)
                val l2 = 0.299 * ((c2 ushr 16) and 0xFF) + 0.587 * ((c2 ushr 8) and 0xFF) + 0.114 * (c2 and 0xFF)
                if (l1 > l2) hash = hash or (1L shl bit)
                bit++
            }
        }
        return hash
    }

    private fun scalePixelsBilinear(raw: RawRgbaBitmap, dstW: Int, dstH: Int): IntArray {
        val out = IntArray(dstW * dstH)
        for (y in 0 until dstH) {
            val sy = (y * raw.height / dstH).coerceIn(0, raw.height - 1)
            for (x in 0 until dstW) {
                val sx = (x * raw.width / dstW).coerceIn(0, raw.width - 1)
                out[y * dstW + x] = raw.pixels[sy * raw.width + sx]
            }
        }
        return out
    }

    companion object {
        private const val MIN_CONFIDENCE = 0.58f
        private const val MIN_ROUNDABOUT_HOLE_PIXELS = 24
    }
}

/**
 * Pure-JVM procedural 32x32 binary arrow template generator (16 canonical shapes).
 */
object CanonicalArrowTemplates {

    fun all32x32(): Map<ManeuverType, BooleanArray> = mapOf(
        ManeuverType.STRAIGHT to drawStraight(),
        ManeuverType.TURN_LEFT to drawTurnLeft(),
        ManeuverType.TURN_RIGHT to mirrorHorizontal(drawTurnLeft()),
        ManeuverType.SLIGHT_LEFT to drawSlightLeft(),
        ManeuverType.SLIGHT_RIGHT to mirrorHorizontal(drawSlightLeft()),
        ManeuverType.SHARP_LEFT to drawSharpLeft(),
        ManeuverType.SHARP_RIGHT to mirrorHorizontal(drawSharpLeft()),
        ManeuverType.U_TURN_LEFT to drawUTurnLeft(),
        ManeuverType.U_TURN_RIGHT to mirrorHorizontal(drawUTurnLeft()),
        ManeuverType.FORK_LEFT to drawForkLeft(),
        ManeuverType.FORK_RIGHT to mirrorHorizontal(drawForkLeft()),
        ManeuverType.MERGE_LEFT to drawMergeLeft(),
        ManeuverType.MERGE_RIGHT to mirrorHorizontal(drawMergeLeft()),
        ManeuverType.RAMP_LEFT to drawSlightLeft(),
        ManeuverType.RAMP_RIGHT to mirrorHorizontal(drawSlightLeft()),
        ManeuverType.DESTINATION_ARRIVED to drawPin()
    )

    private fun grid(): BooleanArray = BooleanArray(32 * 32)

    private fun drawLine(g: BooleanArray, x0: Int, y0: Int, x1: Int, y1: Int, thickness: Int = 2) {
        val steps = max(abs(x1 - x0), abs(y1 - y0)).coerceAtLeast(1)
        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val cx = (x0 + (x1 - x0) * t).roundToInt()
            val cy = (y0 + (y1 - y0) * t).roundToInt()
            for (dy in -thickness..thickness) {
                for (dx in -thickness..thickness) {
                    val nx = cx + dx
                    val ny = cy + dy
                    if (nx in 0 until 32 && ny in 0 until 32 && dx * dx + dy * dy <= thickness * thickness + 1) {
                        g[ny * 32 + nx] = true
                    }
                }
            }
        }
    }

    private fun drawStraight(): BooleanArray = grid().also { g ->
        drawLine(g, 16, 29, 16, 6, 2)
        drawLine(g, 16, 4, 9, 12, 2)
        drawLine(g, 16, 4, 23, 12, 2)
    }

    private fun drawTurnLeft(): BooleanArray = grid().also { g ->
        drawLine(g, 22, 29, 22, 11, 2)
        drawLine(g, 22, 11, 6, 11, 2)
        drawLine(g, 4, 11, 11, 5, 2)
        drawLine(g, 4, 11, 11, 17, 2)
    }

    private fun drawSlightLeft(): BooleanArray = grid().also { g ->
        drawLine(g, 20, 29, 20, 18, 2)
        drawLine(g, 20, 18, 8, 6, 2)
        drawLine(g, 7, 5, 15, 5, 2)
        drawLine(g, 7, 5, 7, 13, 2)
    }

    private fun drawSharpLeft(): BooleanArray = grid().also { g ->
        drawLine(g, 21, 29, 21, 7, 2)
        drawLine(g, 21, 7, 7, 21, 2)
        drawLine(g, 6, 22, 6, 14, 2)
        drawLine(g, 6, 22, 14, 22, 2)
    }

    private fun drawUTurnLeft(): BooleanArray = grid().also { g ->
        drawLine(g, 22, 29, 22, 9, 2)
        drawLine(g, 22, 9, 16, 4, 2)
        drawLine(g, 16, 4, 10, 9, 2)
        drawLine(g, 10, 9, 10, 25, 2)
        drawLine(g, 10, 26, 4, 20, 2)
        drawLine(g, 10, 26, 16, 20, 2)
    }

    private fun drawForkLeft(): BooleanArray = grid().also { g ->
        drawLine(g, 16, 29, 16, 17, 2)
        drawLine(g, 16, 17, 24, 7, 1)
        drawLine(g, 16, 17, 7, 6, 2)
        drawLine(g, 6, 5, 14, 5, 2)
        drawLine(g, 6, 5, 6, 13, 2)
    }

    private fun drawMergeLeft(): BooleanArray = grid().also { g ->
        drawLine(g, 10, 29, 10, 5, 2)
        drawLine(g, 24, 27, 12, 12, 2)
        drawLine(g, 10, 4, 4, 11, 2)
        drawLine(g, 10, 4, 16, 11, 2)
    }

    private fun drawPin(): BooleanArray = grid().also { g ->
        for (y in 4..18) {
            for (x in 9..23) {
                val dx = x - 16
                val dy = y - 11
                if (dx * dx + dy * dy <= 49) g[y * 32 + x] = true
            }
        }
        drawLine(g, 16, 17, 16, 28, 2)
    }

    private fun mirrorHorizontal(src: BooleanArray): BooleanArray {
        val dst = BooleanArray(32 * 32)
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                dst[y * 32 + (31 - x)] = src[y * 32 + x]
            }
        }
        return dst
    }
}
