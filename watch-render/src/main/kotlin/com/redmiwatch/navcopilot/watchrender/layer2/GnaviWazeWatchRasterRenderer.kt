package com.redmiwatch.navcopilot.watchrender.layer2

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.RawRgbaBitmap
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Pure-JVM point in meters relative to the rider anchor (0,0), Heading-Up. */
data class LocalRoutePoint(
    val x: Float,
    val y: Float
)

data class LocalRouteGeometry(
    val routePolylineMeters: List<LocalRoutePoint>,
    val majorRoadsMeters: List<List<LocalRoutePoint>> = emptyList(),
    val minorRoadsMeters: List<List<LocalRoutePoint>> = emptyList(),
    val hazardPointMeters: LocalRoutePoint? = null
)

data class RasterMapFrame(
    val width: Int = GnaviWazeWatchRasterRenderer.WATCH_WIDTH,
    val height: Int = GnaviWazeWatchRasterRenderer.WATCH_HEIGHT,
    val rotation: WatchDisplayRotation = WatchDisplayRotation.DEG_0,
    val timestampMs: Long,
    val bitmap: Bitmap? = null,
    val rawRgba: RawRgbaBitmap,
    val compressedPngBytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RasterMapFrame) return false
        return width == other.width &&
            height == other.height &&
            rotation == other.rotation &&
            timestampMs == other.timestampMs &&
            rawRgba == other.rawRgba &&
            compressedPngBytes.contentEquals(other.compressedPngBytes)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + rotation.hashCode()
        result = 31 * result + timestampMs.hashCode()
        result = 31 * result + rawRgba.hashCode()
        result = 31 * result + compressedPngBytes.contentHashCode()
        return result
    }
}

/**
 * Layer 2 Full-Color 410x502 AMOLED Gnavi x Waze Mod raster renderer for Redmi Watch 5 Lite.
 * Supports 4-way WatchDisplayRotation (switching portrait 410x502 <-> landscape 502x410),
 * Day Google Maps / Night AMOLED palettes, and a pure-JVM software fallback for unit tests.
 */
class GnaviWazeWatchRasterRenderer {

    companion object {
        const val WATCH_WIDTH = 410
        const val WATCH_HEIGHT = 502
        const val CORNER_RADIUS = 48f
        private const val RIDER_ANCHOR_X = 205f
        private const val RIDER_ANCHOR_Y = 308f
        private const val PIXELS_PER_METER = 0.85f
    }

    fun computeOrientedLayoutSize(rotation: WatchDisplayRotation): Pair<Int, Int> =
        if (rotation.isLandscapeWatch) WATCH_HEIGHT to WATCH_WIDTH else WATCH_WIDTH to WATCH_HEIGHT

    fun synthesizeFallbackGeometry(snapshot: TacticalNavSnapshot): LocalRouteGeometry {
        val turnDistY = snapshot.distanceToTurnMeters.coerceIn(35, 190).toFloat()
        val route = when (snapshot.maneuver) {
            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT ->
                listOf(LocalRoutePoint(0f, 35f), LocalRoutePoint(0f, -turnDistY), LocalRoutePoint(-130f, -turnDistY))
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT ->
                listOf(LocalRoutePoint(0f, 35f), LocalRoutePoint(0f, -turnDistY), LocalRoutePoint(130f, -turnDistY))
            ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT, ManeuverType.SLIGHT_RIGHT ->
                listOf(LocalRoutePoint(0f, 35f), LocalRoutePoint(0f, -turnDistY * 0.6f), LocalRoutePoint(95f, -turnDistY * 1.3f))
            ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT, ManeuverType.SLIGHT_LEFT ->
                listOf(LocalRoutePoint(0f, 35f), LocalRoutePoint(0f, -turnDistY * 0.6f), LocalRoutePoint(-95f, -turnDistY * 1.3f))
            else -> listOf(LocalRoutePoint(0f, 35f), LocalRoutePoint(0f, -210f))
        }
        val majors = listOf(listOf(LocalRoutePoint(-180f, -turnDistY), LocalRoutePoint(180f, -turnDistY)))
        val minors = listOf(listOf(LocalRoutePoint(-160f, -45f), LocalRoutePoint(160f, -85f)))
        val hazardPt = snapshot.wazeHazard?.let { LocalRoutePoint(0f, -it.distanceMeters.coerceIn(30, 150).toFloat()) }
        return LocalRouteGeometry(route, majors, minors, hazardPt)
    }

    /**
     * Pure-JVM software rasterizer drawing the 6-zone Gnavi x Waze Mod AMOLED frame into RawRgbaBitmap.
     * Used directly in unit tests and as a guaranteed fallback if Android Bitmap creation is unavailable.
     */
    fun renderSoftwarePreviewRgba(
        snapshot: TacticalNavSnapshot,
        isNightMode: Boolean = false
    ): RawRgbaBitmap {
        val (layoutW, layoutH) = computeOrientedLayoutSize(snapshot.watchDisplayRotation)
        val pixels = IntArray(layoutW * layoutH)
        val bgColor = if (isNightMode) 0xFF0B101B.toInt() else 0xFFF8F4F0.toInt()
        val majorRoad = if (isNightMode) 0xFF334155.toInt() else 0xFFFDE293.toInt()
        val minorRoad = if (isNightMode) 0xFF1E293B.toInt() else 0xFFFFFFFF.toInt()
        val routeBlue = 0xFF1A73E8.toInt()
        val cardDark = 0xFF1C1C20.toInt()
        val streetBg = 0xFF2A2B32.toInt()
        val hazardRed = 0xFFDC2626.toInt()
        val limitRed = 0xFFE53935.toInt()
        val overspeedRed = 0xFFFF1744.toInt()
        val green = 0xFF34A853.toInt()
        val cyan = 0xFF00E5FF.toInt()

        fillRect(pixels, layoutW, layoutH, 0, 0, layoutW, layoutH, bgColor)

        // Roads & primary Google blue route
        val geometry = synthesizeFallbackGeometry(snapshot)
        val anchorX = layoutW / 2f
        val anchorY = layoutH * 0.62f
        geometry.minorRoadsMeters.forEach { drawSoftPolyline(pixels, layoutW, layoutH, it, anchorX, anchorY, 8, minorRoad) }
        geometry.majorRoadsMeters.forEach { drawSoftPolyline(pixels, layoutW, layoutH, it, anchorX, anchorY, 16, majorRoad) }
        drawSoftPolyline(pixels, layoutW, layoutH, geometry.routePolylineMeters, anchorX, anchorY, 14, routeBlue)

        // Hazard pin on map
        geometry.hazardPointMeters?.let { hp ->
            drawSoftCircle(
                pixels, layoutW, layoutH,
                (anchorX + hp.x * PIXELS_PER_METER).roundToInt(),
                (anchorY + hp.y * PIXELS_PER_METER).roundToInt(),
                16,
                limitRed
            )
        }

        // Rider puck
        drawSoftCircle(pixels, layoutW, layoutH, anchorX.roundToInt(), anchorY.roundToInt(), 12, routeBlue)

        // Zone 1: Top GPS Pill
        fillRect(pixels, layoutW, layoutH, (layoutW * 0.30f).toInt(), 8, (layoutW * 0.70f).toInt(), 32, cardDark)
        drawSoftCircle(pixels, layoutW, layoutH, (layoutW * 0.35f).toInt(), 20, 5, green)

        // Zone 2: Dark maneuver card + inset street pill
        val cardBottom = (layoutH * 0.29f).toInt()
        fillRect(pixels, layoutW, layoutH, 14, 38, layoutW - 14, cardBottom, cardDark)
        fillRect(pixels, layoutW, layoutH, 26, cardBottom - 36, layoutW - 26, cardBottom - 8, streetBg)

        // Zone 2b: Waze hazard banner
        if (snapshot.wazeHazard != null) {
            fillRect(pixels, layoutW, layoutH, 26, cardBottom + 4, layoutW - 26, cardBottom + 38, hazardRed)
        }

        // Zone 4: Speed limit ring + speed bubble
        val limit = snapshot.speedLimitKmh ?: 50
        val speedBubbleColor = if (snapshot.currentSpeedKmh > limit) overspeedRed else routeBlue
        val speedX = 52
        val limitY = (layoutH * 0.58f).toInt()
        drawSoftCircle(pixels, layoutW, layoutH, speedX, limitY, 24, limitRed)
        drawSoftCircle(pixels, layoutW, layoutH, speedX, limitY, 18, 0xFFFFFFFF.toInt())
        drawSoftCircle(pixels, layoutW, layoutH, speedX, limitY + 58, 26, speedBubbleColor)

        // Zone 5: Bottom 3-column summary + green->cyan progress bar
        val sumTop = layoutH - 108
        fillRect(pixels, layoutW, layoutH, 14, sumTop, layoutW - 14, layoutH - 50, cardDark)
        val progEnd = 30 + ((layoutW - 60) * snapshot.routeProgressRatio.coerceIn(0.05f, 1f)).toInt()
        fillRect(pixels, layoutW, layoutH, 30, layoutH - 60, layoutW - 30, layoutH - 54, 0xFF334155.toInt())
        fillRect(pixels, layoutW, layoutH, 30, layoutH - 60, (progEnd + 30) / 2, layoutH - 54, green)
        fillRect(pixels, layoutW, layoutH, (progEnd + 30) / 2, layoutH - 60, progEnd, layoutH - 54, cyan)

        // Zone 6: Bottom 3-mode switcher
        fillRect(pixels, layoutW, layoutH, (layoutW * 0.18f).toInt(), layoutH - 42, (layoutW * 0.82f).toInt(), layoutH - 6, cardDark)

        // Rotate oriented buffer back into physical 410x502 panel when DEG_90/180/270
        val rotated = rotateRgbaBuffer(RawRgbaBitmap(layoutW, layoutH, pixels), snapshot.watchDisplayRotation)
        return applyRoundedCornerMask(rotated, CORNER_RADIUS)
    }

    fun renderFrame(
        snapshot: TacticalNavSnapshot,
        geometry: LocalRouteGeometry = synthesizeFallbackGeometry(snapshot),
        isNightMode: Boolean = false
    ): RasterMapFrame {
        val (layoutW, layoutH) = computeOrientedLayoutSize(snapshot.watchDisplayRotation)
        val androidBmp = runCatching {
            val base = Bitmap.createBitmap(layoutW, layoutH, Bitmap.Config.ARGB_8888) ?: return@runCatching null
            val canvas = Canvas(base)
            drawAndroidCanvas(canvas, layoutW, layoutH, snapshot, geometry, isNightMode)
            val rotated = if (snapshot.watchDisplayRotation != WatchDisplayRotation.DEG_0) {
                val matrix = android.graphics.Matrix().apply {
                    postRotate(snapshot.watchDisplayRotation.degrees.toFloat())
                }
                Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true).also {
                    if (it !== base) base.recycle()
                }
            } else {
                base
            }
            rotated
        }.getOrNull()

        if (androidBmp == null) {
            val fallbackRgba = renderSoftwarePreviewRgba(snapshot, isNightMode)
            return RasterMapFrame(
                width = fallbackRgba.width,
                height = fallbackRgba.height,
                rotation = snapshot.watchDisplayRotation,
                timestampMs = snapshot.timestampMs,
                bitmap = null,
                rawRgba = fallbackRgba,
                compressedPngBytes = ByteArray(0)
            )
        }

        val pixels = IntArray(androidBmp.width * androidBmp.height)
        androidBmp.getPixels(pixels, 0, androidBmp.width, 0, 0, androidBmp.width, androidBmp.height)
        val pngBytes = ByteArrayOutputStream().use { out ->
            androidBmp.compress(Bitmap.CompressFormat.PNG, 90, out)
            out.toByteArray()
        }
        return RasterMapFrame(
            width = androidBmp.width,
            height = androidBmp.height,
            rotation = snapshot.watchDisplayRotation,
            timestampMs = snapshot.timestampMs,
            bitmap = androidBmp,
            rawRgba = RawRgbaBitmap(androidBmp.width, androidBmp.height, pixels),
            compressedPngBytes = pngBytes
        )
    }

    private fun drawAndroidCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        snapshot: TacticalNavSnapshot,
        geometry: LocalRouteGeometry,
        isNightMode: Boolean
    ) {
        val clipPath = Path().apply {
            addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), CORNER_RADIUS, CORNER_RADIUS, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        val bgColor = if (isNightMode) Color.parseColor("#0B101B") else Color.parseColor("#F8F4F0")
        val majorRoadColor = if (isNightMode) Color.parseColor("#334155") else Color.parseColor("#FDE293")
        val majorBorderColor = if (isNightMode) Color.parseColor("#475569") else Color.parseColor("#F6AD55")
        val minorRoadColor = if (isNightMode) Color.parseColor("#1E293B") else Color.WHITE
        canvas.drawColor(bgColor)

        val anchorX = if (width == WATCH_WIDTH) RIDER_ANCHOR_X else width / 2f
        val anchorY = if (height == WATCH_HEIGHT) RIDER_ANCHOR_Y else height * 0.62f

        val minorPaint = strokePaint(minorRoadColor, 10f)
        val majorBorderPaint = strokePaint(majorBorderColor, 20f)
        val majorFillPaint = strokePaint(majorRoadColor, 15f)
        val routeOutlinePaint = strokePaint(Color.parseColor("#0D47A1"), 19f)
        val routeBluePaint = strokePaint(Color.parseColor("#1A73E8"), 14f)

        geometry.minorRoadsMeters.forEach { drawMetersPolyline(canvas, it, anchorX, anchorY, minorPaint) }
        geometry.majorRoadsMeters.forEach {
            drawMetersPolyline(canvas, it, anchorX, anchorY, majorBorderPaint)
            drawMetersPolyline(canvas, it, anchorX, anchorY, majorFillPaint)
        }
        drawMetersPolyline(canvas, geometry.routePolylineMeters, anchorX, anchorY, routeOutlinePaint)
        drawMetersPolyline(canvas, geometry.routePolylineMeters, anchorX, anchorY, routeBluePaint)

        geometry.hazardPointMeters?.let { hp ->
            val hx = anchorX + hp.x * PIXELS_PER_METER
            val hy = anchorY + hp.y * PIXELS_PER_METER
            canvas.drawCircle(hx, hy, 18f, fillPaint(Color.parseColor("#E53935")))
            canvas.drawCircle(hx, hy, 18f, strokePaint(Color.WHITE, 3f))
        }

        // Rider puck
        canvas.drawCircle(anchorX, anchorY, 18f, fillPaint(Color.parseColor("#331A73E8")))
        val chevron = Path().apply {
            moveTo(anchorX, anchorY - 15f)
            lineTo(anchorX + 13f, anchorY + 12f)
            lineTo(anchorX, anchorY + 5f)
            lineTo(anchorX - 13f, anchorY + 12f)
            close()
        }
        canvas.drawPath(chevron, fillPaint(Color.parseColor("#1A73E8")))
        canvas.drawPath(chevron, strokePaint(Color.WHITE, 3f))

        // Recenter badge
        val recenterX = width - 44f
        val recenterY = height * 0.48f
        canvas.drawCircle(recenterX, recenterY, 22f, fillPaint(Color.parseColor("#E01C1C20")))
        canvas.drawCircle(recenterX, recenterY, 9f, strokePaint(Color.WHITE, 3f))
        canvas.drawCircle(recenterX, recenterY, 3.5f, fillPaint(Color.parseColor("#38BDF8")))

        // Zone 1: Top GPS Status Pill
        val gpsLeft = (width - 158f) / 2f
        canvas.drawRoundRect(RectF(gpsLeft, 8f, gpsLeft + 158f, 34f), 14f, 14f, fillPaint(Color.parseColor("#CC121216")))
        canvas.drawCircle(gpsLeft + 18f, 21f, 5f, fillPaint(Color.parseColor("#34A853")))
        canvas.drawText("${snapshot.gpsTimeText}  GPS", gpsLeft + 30f, 26f, textPaint(Color.WHITE, 16f, true))

        // Zone 2: Dark translucent maneuver card
        val cardPaint = fillPaint(Color.parseColor("#E01C1C20"))
        val cardBottom = (height * 0.295f).coerceAtMost(148f)
        canvas.drawRoundRect(RectF(14f, 40f, width - 14f, cardBottom), 26f, 26f, cardPaint)
        val distStr = if (snapshot.distanceToTurnMeters >= 1000) {
            String.format(Locale.US, "%.1f km", snapshot.distanceToTurnMeters / 1000f)
        } else {
            "${snapshot.distanceToTurnMeters} m"
        }
        canvas.drawText(maneuverGlyph(snapshot.maneuver), 34f, 88f, textPaint(Color.WHITE, 40f, true))
        canvas.drawText(distStr, 96f, 76f, textPaint(Color.WHITE, 30f, true))
        canvas.drawText(maneuverActionVi(snapshot.maneuver), 96f, 99f, textPaint(Color.parseColor("#CBD5E1"), 17f, false))

        // Inset street pill
        canvas.drawRoundRect(RectF(26f, cardBottom - 40f, width - 26f, cardBottom - 8f), 14f, 14f, fillPaint(Color.parseColor("#2A2B32")))
        val streetPaint = textPaint(Color.WHITE, 20f, true).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(snapshot.primaryStreetName.take(24), width / 2f, cardBottom - 17f, streetPaint)

        // Zone 2b: Slide-down Waze hazard pill
        snapshot.wazeHazard?.let { hz ->
            canvas.drawRoundRect(RectF(26f, cardBottom + 4f, width - 26f, cardBottom + 44f), 18f, 18f, fillPaint(Color.parseColor("#E6DC2626")))
            val hzPaint = textPaint(Color.WHITE, 18f, true).apply { textAlign = Paint.Align.CENTER }
            val limStr = hz.speedLimitKmh?.let { " ${it}km/h" }.orEmpty()
            canvas.drawText("🚨 ${hz.titleVi}$limStr • ${hz.distanceMeters}m", width / 2f, cardBottom + 30f, hzPaint)
        }

        // Zone 4: Speed stack
        val limit = snapshot.speedLimitKmh ?: 50
        val isOverspeed = snapshot.currentSpeedKmh > limit
        val limitY = height * 0.58f
        canvas.drawCircle(52f, limitY, 26f, fillPaint(Color.WHITE))
        canvas.drawCircle(52f, limitY, 24f, strokePaint(Color.parseColor("#E53935"), 5f))
        canvas.drawText("$limit", 52f, limitY + 9f, textPaint(Color.BLACK, 24f, true).apply { textAlign = Paint.Align.CENTER })

        val speedFill = if (isOverspeed) Color.parseColor("#FF1744") else Color.parseColor("#1A73E8")
        canvas.drawCircle(52f, limitY + 60f, 28f, fillPaint(speedFill))
        canvas.drawCircle(52f, limitY + 60f, 28f, strokePaint(Color.WHITE, 2.5f))
        canvas.drawText("${snapshot.currentSpeedKmh}", 52f, limitY + 61f, textPaint(Color.WHITE, 24f, true).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("km/h", 52f, limitY + 78f, textPaint(Color.parseColor("#E2E8F0"), 12f, false).apply { textAlign = Paint.Align.CENTER })

        // Zone 5: 3-col bottom summary card + progress gradient
        val sumTop = height - 110f
        canvas.drawRoundRect(RectF(14f, sumTop, width - 14f, height - 50f), 20f, 20f, cardPaint)
        drawTripCol(canvas, width * 0.19f, sumTop, snapshot.remainingMinutesLabel, "Còn lại", Color.parseColor("#34A853"))
        drawTripCol(canvas, width * 0.50f, sumTop, snapshot.remainingDistanceLabel, "Quãng đường", Color.WHITE)
        drawTripCol(canvas, width * 0.81f, sumTop, snapshot.etaText, "Dự kiến", Color.WHITE)

        canvas.drawRoundRect(RectF(30f, height - 60f, width - 30f, height - 54f), 3f, 3f, fillPaint(Color.parseColor("#334155")))
        val maxBar = (width - 60f).coerceAtLeast(10f)
        val fillW = maxBar * snapshot.routeProgressRatio.coerceIn(0.05f, 1f)
        val progPaint = fillPaint(Color.parseColor("#34A853")).apply {
            shader = LinearGradient(30f, 0f, 30f + fillW, 0f, Color.parseColor("#34A853"), Color.parseColor("#00E5FF"), Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(30f, height - 60f, 30f + fillW, height - 54f), 3f, 3f, progPaint)

        // Zone 6: Bottom 3-mode switcher
        val barLeft = (width - 266f) / 2f
        canvas.drawRoundRect(RectF(barLeft, height - 44f, barLeft + 266f, height - 6f), 19f, 19f, fillPaint(Color.parseColor("#E0141418")))
        val activeIdx = when (snapshot.activeTab) {
            CockpitViewTab.MAP_GNAVI_WAZE -> 0
            CockpitViewTab.TURN_BY_TURN_FOCUS -> 1
            CockpitViewTab.STEP_AND_HAZARD_LIST -> 2
        }
        val tabIcons = listOf("🗺", "↱", "☰")
        tabIcons.forEachIndexed { idx, icon ->
            val cx = barLeft + 46f + idx * 87f
            if (idx == activeIdx) {
                canvas.drawRoundRect(RectF(cx - 34f, height - 40f, cx + 34f, height - 10f), 15f, 15f, fillPaint(Color.parseColor("#1A73E8")))
            }
            canvas.drawText(icon, cx, height - 18f, textPaint(Color.WHITE, 21f, true).apply { textAlign = Paint.Align.CENTER })
        }
    }

    private fun drawTripCol(canvas: Canvas, cx: Float, top: Float, value: String, label: String, valueColor: Int) {
        canvas.drawText(value, cx, top + 25f, textPaint(valueColor, 20f, true).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText(label, cx, top + 42f, textPaint(Color.parseColor("#94A3B8"), 12f, false).apply { textAlign = Paint.Align.CENTER })
    }

    private fun drawMetersPolyline(canvas: Canvas, pts: List<LocalRoutePoint>, anchorX: Float, anchorY: Float, paint: Paint) {
        if (pts.size < 2) return
        val path = Path()
        pts.forEachIndexed { idx, p ->
            val sx = anchorX + p.x * PIXELS_PER_METER
            val sy = anchorY + p.y * PIXELS_PER_METER
            if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
        }
        canvas.drawPath(path, paint)
    }

    private fun fillRect(pixels: IntArray, w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        val sx = x0.coerceIn(0, w)
        val ex = x1.coerceIn(0, w)
        val sy = y0.coerceIn(0, h)
        val ey = y1.coerceIn(0, h)
        for (y in sy until ey) {
            val row = y * w
            for (x in sx until ex) pixels[row + x] = color
        }
    }

    private fun drawSoftCircle(pixels: IntArray, w: Int, h: Int, cx: Int, cy: Int, r: Int, color: Int) {
        val r2 = r * r
        val sy = (cy - r).coerceAtLeast(0)
        val ey = (cy + r).coerceAtMost(h - 1)
        val sx = (cx - r).coerceAtLeast(0)
        val ex = (cx + r).coerceAtMost(w - 1)
        for (y in sy..ey) {
            val dy = y - cy
            val row = y * w
            for (x in sx..ex) {
                val dx = x - cx
                if (dx * dx + dy * dy <= r2) pixels[row + x] = color
            }
        }
    }

    private fun drawSoftPolyline(pixels: IntArray, w: Int, h: Int, pts: List<LocalRoutePoint>, ax: Float, ay: Float, thickness: Int, color: Int) {
        val radius = (thickness / 2).coerceAtLeast(1)
        for (i in 0 until pts.lastIndex) {
            val x0 = (ax + pts[i].x * PIXELS_PER_METER).roundToInt()
            val y0 = (ay + pts[i].y * PIXELS_PER_METER).roundToInt()
            val x1 = (ax + pts[i + 1].x * PIXELS_PER_METER).roundToInt()
            val y1 = (ay + pts[i + 1].y * PIXELS_PER_METER).roundToInt()
            val steps = max(abs(x1 - x0), abs(y1 - y0)).coerceAtLeast(1)
            for (s in 0..steps) {
                val t = s.toFloat() / steps
                val cx = (x0 + (x1 - x0) * t).roundToInt()
                val cy = (y0 + (y1 - y0) * t).roundToInt()
                drawSoftCircle(pixels, w, h, cx, cy, radius, color)
            }
        }
    }

    private fun rotateRgbaBuffer(src: RawRgbaBitmap, rotation: WatchDisplayRotation): RawRgbaBitmap {
        if (rotation == WatchDisplayRotation.DEG_0) return src
        val dstW = if (rotation.isLandscapeWatch) src.height else src.width
        val dstH = if (rotation.isLandscapeWatch) src.width else src.height
        val dst = IntArray(dstW * dstH)
        for (y in 0 until src.height) {
            for (x in 0 until src.width) {
                val c = src.pixels[y * src.width + x]
                when (rotation) {
                    WatchDisplayRotation.DEG_90 -> dst[x * dstW + (src.height - 1 - y)] = c
                    WatchDisplayRotation.DEG_180 -> dst[(src.height - 1 - y) * dstW + (src.width - 1 - x)] = c
                    WatchDisplayRotation.DEG_270 -> dst[(src.width - 1 - x) * dstW + y] = c
                    WatchDisplayRotation.DEG_0 -> dst[y * dstW + x] = c
                }
            }
        }
        return RawRgbaBitmap(dstW, dstH, dst)
    }

    private fun applyRoundedCornerMask(src: RawRgbaBitmap, radius: Float): RawRgbaBitmap {
        val r = radius.toInt()
        val r2 = radius * radius
        val out = src.pixels.copyOf()
        for (y in 0 until src.height) {
            val cy = when {
                y < r -> r
                y >= src.height - r -> src.height - 1 - r
                else -> continue
            }
            for (x in 0 until src.width) {
                val cx = when {
                    x < r -> r
                    x >= src.width - r -> src.width - 1 - r
                    else -> continue
                }
                val dx = (x - cx).toFloat()
                val dy = (y - cy).toFloat()
                if (dx * dx + dy * dy > r2) out[y * src.width + x] = 0x00000000
            }
        }
        return RawRgbaBitmap(src.width, src.height, out)
    }

    private fun fillPaint(colorInt: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt; style = Paint.Style.FILL }
    private fun strokePaint(colorInt: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt; style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private fun textPaint(colorInt: Int, sizePx: Float, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt; textSize = sizePx; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun maneuverGlyph(m: ManeuverType): String = when (m) {
        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT -> "↰"
        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> "↱"
        ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> "↗"
        ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> "↖"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "↩"
        ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
        ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
        ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> "🔄"
        ManeuverType.DESTINATION_ARRIVED -> "🏁"
        ManeuverType.REROUTING -> "🔄"
        ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> "⬆"
    }

    private fun maneuverActionVi(m: ManeuverType): String = when (m) {
        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "Rẽ trái"
        ManeuverType.SLIGHT_LEFT -> "Chếch trái"
        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "Rẽ phải"
        ManeuverType.SLIGHT_RIGHT -> "Chếch phải"
        ManeuverType.ROUNDABOUT_EXIT_1 -> "Vòng xuyến • Ra 1"
        ManeuverType.ROUNDABOUT_EXIT_2 -> "Vòng xuyến • Ra 2"
        ManeuverType.ROUNDABOUT_EXIT_3 -> "Vòng xuyến • Ra 3"
        ManeuverType.ROUNDABOUT_EXIT_4 -> "Vòng xuyến • Ra 4"
        ManeuverType.ROUNDABOUT_EXIT_5 -> "Vòng xuyến • Ra 5"
        ManeuverType.ROUNDABOUT_GENERIC -> "Vào vòng xuyến"
        ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT -> "Tách nhánh phải"
        ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT -> "Tách nhánh trái"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "Quay đầu"
        ManeuverType.DESTINATION_ARRIVED -> "Đã đến đích"
        else -> "Đi thẳng"
    }
}
