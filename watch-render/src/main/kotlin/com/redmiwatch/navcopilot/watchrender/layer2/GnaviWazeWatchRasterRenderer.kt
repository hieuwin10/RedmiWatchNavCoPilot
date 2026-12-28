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
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.RawRgbaBitmap
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchDisplayCustomization
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchScreenDisplayMode
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Pure-JVM geographic coordinate used to project real GPS routes onto the watch viewport. */
data class GeoPoint(
    val lat: Double,
    val lng: Double
)

/** Pure-JVM point in meters relative to the rider anchor (0,0), Heading-Up (-Y = ahead). */
data class LocalRoutePoint(
    val x: Float,
    val y: Float
)

data class LocalRouteGeometry(
    val routePolylineMeters: List<LocalRoutePoint>,
    val majorRoadsMeters: List<List<LocalRoutePoint>> = emptyList(),
    val minorRoadsMeters: List<List<LocalRoutePoint>> = emptyList(),
    val hazardPointMeters: LocalRoutePoint? = null,
    val destinationPointMeters: LocalRoutePoint? = null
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
 * Layer 2 Hero Full-Color 410x502 AMOLED Map Renderer for Redmi Watch 5 Lite.
 * - Zero fake chrome (no bottom tab switcher, no fake recenter button).
 * - Motorcycle-readable typography sized for 1.96" 332 PPI displays (R=48px corner-safe).
 * - Real GPS Heading-Up route projector + rich geometric fallback for all 24 maneuvers.
 * - Full 4-way WatchDisplayRotation (portrait 410x502 <-> landscape 502x410).
 * - Pure-JVM software rasterizer fallback for unit tests and headless verification.
 */
class GnaviWazeWatchRasterRenderer {

    companion object {
        const val WATCH_WIDTH = 410
        const val WATCH_HEIGHT = 502
        const val CORNER_RADIUS = 48f
        private const val METERS_PER_DEGREE_LAT = 111_320.0
    }

    fun computeOrientedLayoutSize(rotation: WatchDisplayRotation): Pair<Int, Int> =
        if (rotation.isLandscapeWatch) WATCH_HEIGHT to WATCH_WIDTH else WATCH_WIDTH to WATCH_HEIGHT

    /** Dynamic tactical zoom keeping turns framed comfortably inside the open map viewport. */
    fun computePixelsPerMeter(distanceToTurnMeters: Int): Float = when {
        distanceToTurnMeters in 1..80 -> 1.35f
        distanceToTurnMeters in 81..220 -> 0.95f
        else -> 0.62f
    }

    /**
     * Projects geographic route/hazard coordinates into local Heading-Up meter space
     * relative to (vehicleLat, vehicleLng), where -Y points straight ahead along bearingDegrees.
     * Returns null if fewer than 2 valid route points fall near the visible range.
     */
    fun projectRouteToLocalMeters(
        vehicleLat: Double,
        vehicleLng: Double,
        bearingDegrees: Float,
        routePoints: List<GeoPoint>,
        hazardPoints: List<GeoPoint> = emptyList(),
        maxRangeMeters: Float = 260f
    ): LocalRouteGeometry? {
        if (routePoints.size < 2 || !vehicleLat.isFinite() || !vehicleLng.isFinite()) return null
        val cosLat = cos(Math.toRadians(vehicleLat)).coerceAtLeast(0.01)
        val bearingRad = Math.toRadians(bearingDegrees.toDouble())
        val cosB = cos(bearingRad)
        val sinB = sin(bearingRad)

        fun toLocal(pt: GeoPoint): LocalRoutePoint {
            val dNorth = (pt.lat - vehicleLat) * METERS_PER_DEGREE_LAT
            val dEast = (pt.lng - vehicleLng) * METERS_PER_DEGREE_LAT * cosLat
            val right = dEast * cosB - dNorth * sinB
            val forward = dEast * sinB + dNorth * cosB
            return LocalRoutePoint(right.toFloat(), (-forward).toFloat())
        }

        val projected = routePoints
            .filter { it.lat.isFinite() && it.lng.isFinite() }
            .map(::toLocal)
        if (projected.size < 2) return null

        val clipped = clipPolylineToRange(projected, maxRangeMeters)
        if (clipped.size < 2) return null

        val nearestHazard = hazardPoints
            .filter { it.lat.isFinite() && it.lng.isFinite() }
            .map(::toLocal)
            .filter { hypot(it.x.toDouble(), it.y.toDouble()) <= maxRangeMeters }
            .minByOrNull { hypot(it.x.toDouble(), it.y.toDouble()) }

        val destPoint = projected.lastOrNull()?.takeIf {
            hypot(it.x.toDouble(), it.y.toDouble()) <= maxRangeMeters
        }

        return LocalRouteGeometry(
            routePolylineMeters = clipped,
            majorRoadsMeters = emptyList(),
            minorRoadsMeters = emptyList(),
            hazardPointMeters = nearestHazard,
            destinationPointMeters = destPoint
        )
    }

    private fun clipPolylineToRange(points: List<LocalRoutePoint>, maxRangeMeters: Float): List<LocalRoutePoint> {
        val out = mutableListOf<LocalRoutePoint>()
        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val aIn = hypot(a.x.toDouble(), a.y.toDouble()) <= maxRangeMeters
            val bIn = hypot(b.x.toDouble(), b.y.toDouble()) <= maxRangeMeters
            if (!aIn && !bIn) continue
            val ca = clampPointToRadius(a, maxRangeMeters)
            val cb = clampPointToRadius(b, maxRangeMeters)
            if (out.isEmpty() || out.last() != ca) out.add(ca)
            if (out.last() != cb) out.add(cb)
        }
        return out
    }

    private fun clampPointToRadius(pt: LocalRoutePoint, radius: Float): LocalRoutePoint {
        val d = hypot(pt.x.toDouble(), pt.y.toDouble()).toFloat()
        if (d <= radius || d <= 0.001f) return pt
        val scale = radius / d
        return LocalRoutePoint(pt.x * scale, pt.y * scale)
    }

    /** Synthesizes clean tactical Heading-Up geometry for every ManeuverType family. */
    fun synthesizeFallbackGeometry(snapshot: TacticalNavSnapshot): LocalRouteGeometry {
        val pxPerM = computePixelsPerMeter(snapshot.distanceToTurnMeters)
        val turnDistY = (95f / pxPerM).coerceIn(55f, 165f)
        val crossHalfW = (170f / pxPerM).coerceIn(110f, 260f)
        val entryBackY = (55f / pxPerM).coerceIn(35f, 95f)
        val farAheadY = turnDistY + (100f / pxPerM).coerceIn(60f, 160f)

        val majors = mutableListOf<List<LocalRoutePoint>>()
        val minors = mutableListOf<List<LocalRoutePoint>>()
        val route: List<LocalRoutePoint>
        var destPoint: LocalRoutePoint? = null

        when (snapshot.maneuver) {
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> {
                val chamfer = turnDistY * 0.22f
                val endY = if (snapshot.maneuver == ManeuverType.SHARP_RIGHT) -turnDistY * 0.58f else -turnDistY
                route = listOf(
                    LocalRoutePoint(0f, entryBackY),
                    LocalRoutePoint(0f, -turnDistY + chamfer),
                    LocalRoutePoint(chamfer * 0.6f, -turnDistY + chamfer * 0.2f),
                    LocalRoutePoint(chamfer * 1.4f, -turnDistY),
                    LocalRoutePoint(crossHalfW * 0.78f, endY)
                )
                majors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY), LocalRoutePoint(crossHalfW, -turnDistY))
                majors += listOf(LocalRoutePoint(0f, entryBackY), LocalRoutePoint(0f, -farAheadY))
                minors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY * 0.35f), LocalRoutePoint(crossHalfW, -turnDistY * 0.35f))
            }

            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> {
                val chamfer = turnDistY * 0.22f
                val endY = if (snapshot.maneuver == ManeuverType.SHARP_LEFT) -turnDistY * 0.58f else -turnDistY
                route = listOf(
                    LocalRoutePoint(0f, entryBackY),
                    LocalRoutePoint(0f, -turnDistY + chamfer),
                    LocalRoutePoint(-chamfer * 0.6f, -turnDistY + chamfer * 0.2f),
                    LocalRoutePoint(-chamfer * 1.4f, -turnDistY),
                    LocalRoutePoint(-crossHalfW * 0.78f, endY)
                )
                majors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY), LocalRoutePoint(crossHalfW, -turnDistY))
                majors += listOf(LocalRoutePoint(0f, entryBackY), LocalRoutePoint(0f, -farAheadY))
                minors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY * 0.35f), LocalRoutePoint(crossHalfW, -turnDistY * 0.35f))
            }

            ManeuverType.SLIGHT_RIGHT, ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> {
                val splitY = -turnDistY * 0.55f
                route = listOf(
                    LocalRoutePoint(0f, entryBackY),
                    LocalRoutePoint(0f, splitY),
                    LocalRoutePoint(crossHalfW * 0.36f, -turnDistY),
                    LocalRoutePoint(crossHalfW * 0.60f, -farAheadY * 0.92f)
                )
                // Main highway trunk continuing straight/left branch
                majors += listOf(LocalRoutePoint(0f, entryBackY), LocalRoutePoint(0f, -farAheadY))
                majors += listOf(LocalRoutePoint(0f, splitY), LocalRoutePoint(-crossHalfW * 0.55f, -farAheadY * 0.92f))
                minors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY * 0.2f), LocalRoutePoint(crossHalfW, -turnDistY * 0.2f))
            }

            ManeuverType.SLIGHT_LEFT, ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> {
                val splitY = -turnDistY * 0.55f
                route = listOf(
                    LocalRoutePoint(0f, entryBackY),
                    LocalRoutePoint(0f, splitY),
                    LocalRoutePoint(-crossHalfW * 0.36f, -turnDistY),
                    LocalRoutePoint(-crossHalfW * 0.60f, -farAheadY * 0.92f)
                )
                majors += listOf(LocalRoutePoint(0f, entryBackY), LocalRoutePoint(0f, -farAheadY))
                majors += listOf(LocalRoutePoint(0f, splitY), LocalRoutePoint(crossHalfW * 0.55f, -farAheadY * 0.92f))
                minors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY * 0.2f), LocalRoutePoint(crossHalfW, -turnDistY * 0.2f))
            }

            ManeuverType.ROUNDABOUT_EXIT_1,
            ManeuverType.ROUNDABOUT_EXIT_2,
            ManeuverType.ROUNDABOUT_EXIT_3,
            ManeuverType.ROUNDABOUT_EXIT_4,
            ManeuverType.ROUNDABOUT_EXIT_5,
            ManeuverType.ROUNDABOUT_GENERIC -> {
                val centerY = -turnDistY * 0.92f
                val ringR = (38f / pxPerM).coerceIn(26f, 56f)
                val ring = (0..16).map { i ->
                    val ang = i * (2.0 * PI / 16.0)
                    LocalRoutePoint((cos(ang) * ringR).toFloat(), centerY + (sin(ang) * ringR).toFloat())
                }
                majors += ring
                // 4 radial spoke roads
                majors += listOf(LocalRoutePoint(0f, entryBackY), LocalRoutePoint(0f, centerY + ringR))
                majors += listOf(LocalRoutePoint(0f, centerY - ringR), LocalRoutePoint(0f, -farAheadY))
                majors += listOf(LocalRoutePoint(-crossHalfW, centerY), LocalRoutePoint(-ringR, centerY))
                majors += listOf(LocalRoutePoint(ringR, centerY), LocalRoutePoint(crossHalfW, centerY))

                val exitDeg = roundaboutExitAngleDeg(snapshot.maneuver)
                var sweep = exitDeg - 90f
                while (sweep > 0f) sweep -= 360f
                if (sweep < -330f) sweep += 360f
                val arcPts = mutableListOf(LocalRoutePoint(0f, entryBackY))
                val steps = 10
                for (s in 0..steps) {
                    val deg = 90f + sweep * (s.toFloat() / steps)
                    val rad = Math.toRadians(deg.toDouble())
                    arcPts += LocalRoutePoint(
                        (cos(rad) * ringR).toFloat(),
                        centerY + (sin(rad) * ringR).toFloat()
                    )
                }
                val exitRad = Math.toRadians(exitDeg.toDouble())
                val exitLen = ringR + (58f / pxPerM).coerceIn(40f, 90f)
                arcPts += LocalRoutePoint(
                    (cos(exitRad) * exitLen).toFloat(),
                    centerY + (sin(exitRad) * exitLen).toFloat()
                )
                route = arcPts
            }

            ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> {
                val laneSign = if (snapshot.maneuver == ManeuverType.U_TURN_LEFT) -1f else 1f
                val halfGap = (18f / pxPerM).coerceIn(13f, 28f)
                val apexY = -turnDistY
                val arcPts = mutableListOf(
                    LocalRoutePoint(-laneSign * halfGap * 0.5f, entryBackY),
                    LocalRoutePoint(-laneSign * halfGap * 0.5f, apexY)
                )
                for (s in 1..8) {
                    val t = s / 8f
                    val ang = t * PI
                    val cx = laneSign * halfGap * 0.5f
                    val x = cx - laneSign * (cos(ang) * halfGap).toFloat()
                    val y = apexY - (sin(ang) * halfGap * 1.1f).toFloat()
                    arcPts += LocalRoutePoint(x, y)
                }
                arcPts += LocalRoutePoint(laneSign * halfGap * 1.5f, entryBackY * 0.65f)
                route = arcPts
                // Divided dual-carriageway boulevard
                majors += listOf(LocalRoutePoint(-halfGap, entryBackY), LocalRoutePoint(-halfGap, -farAheadY))
                majors += listOf(LocalRoutePoint(halfGap, entryBackY), LocalRoutePoint(halfGap, -farAheadY))
            }

            ManeuverType.DESTINATION_ARRIVED -> {
                destPoint = LocalRoutePoint(0f, -turnDistY * 0.78f)
                route = listOf(LocalRoutePoint(0f, entryBackY), destPoint)
                majors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY * 0.78f), LocalRoutePoint(crossHalfW, -turnDistY * 0.78f))
            }

            else -> {
                route = listOf(LocalRoutePoint(0f, entryBackY), LocalRoutePoint(0f, -farAheadY))
                majors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY * 0.85f), LocalRoutePoint(crossHalfW, -turnDistY * 0.85f))
                minors += listOf(LocalRoutePoint(-crossHalfW, -turnDistY * 0.25f), LocalRoutePoint(crossHalfW, -turnDistY * 0.25f))
            }
        }

        val hazardPt = snapshot.wazeHazard?.let { hz ->
            val hy = -(hz.distanceMeters.coerceIn(30, 140) / 140f) * turnDistY * 0.82f
            LocalRoutePoint(0f, hy)
        }
        return LocalRouteGeometry(route, majors, minors, hazardPt, destPoint)
    }

    /**
     * Pure-JVM software rasterizer drawing the chrome-free Watch Map HUD into RawRgbaBitmap.
     * Matches the exact Portrait 410x502 and Landscape 502x410 geometry without fake UI buttons.
     */
    fun renderSoftwarePreviewRgba(
        snapshot: TacticalNavSnapshot,
        isNightMode: Boolean = true,
        customization: WatchDisplayCustomization = WatchDisplayCustomization()
    ): RawRgbaBitmap {
        val (layoutW, layoutH) = computeOrientedLayoutSize(snapshot.watchDisplayRotation)
        val pixels = IntArray(layoutW * layoutH)
        val isLandscape = layoutW > layoutH
        val isStandby = isStandbySnapshot(snapshot)

        val bgColor = when {
            customization.displayMode == WatchScreenDisplayMode.TEXT_LARGE_ARROW -> 0xFF000000.toInt()
            isNightMode && customization.batterySaverMode -> 0xFF000000.toInt()
            isNightMode -> 0xFF0B101B.toInt()
            else -> 0xFFF6F2EC.toInt()
        }
        val gridColor = if (isNightMode) 0xFF131C2B.toInt() else 0xFFE7E0D6.toInt()
        val majorRoad = if (isNightMode) 0xFF334155.toInt() else 0xFFFDE293.toInt()
        val minorRoad = if (isNightMode) 0xFF1E293B.toInt() else 0xFFFFFFFF.toInt()
        val routeCore = customization.accentStyle.routeCoreArgb.toInt()
        val routeBlue = 0xFF1A73E8.toInt()
        val routeOutline = 0xFF0D47A1.toInt()
        val accentHeader = customization.accentStyle.headerArgb.toInt()
        val cardBg = if (snapshot.scenario == WatchCardScenario.ARRIVAL || !isNightMode) {
            accentHeader
        } else {
            accentHeader
        }
        val bottomCardBg = if (isNightMode) 0xFF121822.toInt() else 0xFFFFFFFF.toInt()
        val hazardRed = 0xFFDC2626.toInt()
        val limitRed = 0xFFE53935.toInt()
        val overspeedRed = 0xFFFF1744.toInt()
        val green = 0xFF00E676.toInt()
        val cyan = 0xFF00E5FF.toInt()

        fillRect(pixels, layoutW, layoutH, 0, 0, layoutW, layoutH, bgColor)

        val limit = snapshot.speedLimitKmh ?: 50
        val speedBubbleColor = if (snapshot.currentSpeedKmh > limit) overspeedRed else routeBlue
        val hasHazard = customization.showCameraAlertsOnWatch &&
            (snapshot.wazeHazard != null || snapshot.scenario == WatchCardScenario.OVERSPEED_WARNING)

        // G Navigation Large Arrow Text mode (high-contrast AMOLED black, ultra-low KB)
        if (customization.displayMode == WatchScreenDisplayMode.TEXT_LARGE_ARROW) {
            if (customization.showClockOnWatch) {
                fillRect(pixels, layoutW, layoutH, layoutW / 2 - 48, 18, layoutW / 2 + 48, 44, 0xFF1E293B.toInt())
            }
            val arrowCy = if (isLandscape) layoutH / 2 - 36 else 164
            drawSoftCircle(pixels, layoutW, layoutH, layoutW / 2, arrowCy, 66, accentHeader)
            drawSoftCircle(pixels, layoutW, layoutH, layoutW / 2, arrowCy, 52, 0xFF000000.toInt())
            // Crisp vertical arrow stem + head indicator
            fillRect(pixels, layoutW, layoutH, layoutW / 2 - 9, arrowCy - 24, layoutW / 2 + 9, arrowCy + 34, 0xFFFFFFFF.toInt())
            fillRect(pixels, layoutW, layoutH, layoutW / 2 - 28, arrowCy - 34, layoutW / 2 + 28, arrowCy - 14, routeCore)
            // Distance & street block
            fillRect(pixels, layoutW, layoutH, 42, arrowCy + 82, layoutW - 42, arrowCy + 124, 0xFF121822.toInt())
            if (hasHazard) {
                fillRect(pixels, layoutW, layoutH, 42, arrowCy + 132, layoutW - 42, arrowCy + 162, hazardRed)
            }
            if (customization.showSpeedOnWatch) {
                drawSoftCircle(pixels, layoutW, layoutH, 68, layoutH - 58, 30, speedBubbleColor)
            }
            if (customization.showEtaOnWatch) {
                fillRect(pixels, layoutW, layoutH, 118, layoutH - 86, layoutW - 30, layoutH - 30, 0xFF121822.toInt())
            }
            val rotated = rotateRgbaBuffer(RawRgbaBitmap(layoutW, layoutH, pixels), snapshot.watchDisplayRotation)
            return applyRoundedCornerMask(rotated, CORNER_RADIUS)
        }

        // Subtle urban block grid
        if (!customization.batterySaverMode || !isNightMode) {
            var gx = 38
            while (gx < layoutW) {
                fillRect(pixels, layoutW, layoutH, gx, 0, gx + 2, layoutH, gridColor)
                gx += 64
            }
            var gy = 48
            while (gy < layoutH) {
                fillRect(pixels, layoutW, layoutH, 0, gy, layoutW, gy + 2, gridColor)
                gy += 64
            }
        }

        val pxPerM = computePixelsPerMeter(snapshot.distanceToTurnMeters) * customization.zoomPreset.zoomMultiplier
        val geometry = synthesizeFallbackGeometry(snapshot)
        val anchorX = if (isLandscape) 188f else layoutW / 2f
        val anchorY = if (isLandscape) 294f else if (hasHazard) 318f else 306f

        if (!isStandby && snapshot.scenario != WatchCardScenario.MANUAL_SPEEDO) {
            geometry.minorRoadsMeters.forEach {
                drawSoftPolyline(pixels, layoutW, layoutH, it, anchorX, anchorY, pxPerM, 8, minorRoad)
            }
            geometry.majorRoadsMeters.forEach {
                drawSoftPolyline(pixels, layoutW, layoutH, it, anchorX, anchorY, pxPerM, 16, majorRoad)
            }
            drawSoftPolyline(pixels, layoutW, layoutH, geometry.routePolylineMeters, anchorX, anchorY, pxPerM, 18, routeOutline)
            drawSoftPolyline(pixels, layoutW, layoutH, geometry.routePolylineMeters, anchorX, anchorY, pxPerM, 12, routeCore)

            if (customization.showCameraAlertsOnWatch) {
                geometry.hazardPointMeters?.let { hp ->
                    drawSoftCircle(
                        pixels, layoutW, layoutH,
                        (anchorX + hp.x * pxPerM).roundToInt(),
                        (anchorY + hp.y * pxPerM).roundToInt(),
                        16,
                        limitRed
                    )
                }
            }
            geometry.destinationPointMeters?.let { dp ->
                drawSoftCircle(
                    pixels, layoutW, layoutH,
                    (anchorX + dp.x * pxPerM).roundToInt(),
                    (anchorY + dp.y * pxPerM).roundToInt(),
                    14,
                    green
                )
            }
        } else if (snapshot.scenario == WatchCardScenario.FREE_DRIVE_RADAR) {
            drawSoftCircle(pixels, layoutW, layoutH, anchorX.roundToInt(), anchorY.roundToInt(), 58, 0xFF134E4A.toInt())
        }

        // Rider puck
        drawSoftCircle(pixels, layoutW, layoutH, anchorX.roundToInt(), anchorY.roundToInt(), 18, routeOutline)
        drawSoftCircle(pixels, layoutW, layoutH, anchorX.roundToInt(), anchorY.roundToInt(), 12, routeBlue)

        if (snapshot.scenario == WatchCardScenario.MANUAL_SPEEDO) {
            fillRect(pixels, layoutW, layoutH, 42, layoutH / 2 - 92, layoutW - 42, layoutH / 2 + 92, bottomCardBg)
            drawSoftCircle(pixels, layoutW, layoutH, layoutW / 2, layoutH / 2 - 10, 56, speedBubbleColor)
            drawSoftCircle(pixels, layoutW, layoutH, layoutW - 92, layoutH / 2 - 58, 24, limitRed)
            drawSoftCircle(pixels, layoutW, layoutH, layoutW - 92, layoutH / 2 - 58, 18, 0xFFFFFFFF.toInt())
        } else if (isLandscape) {
            fillRect(pixels, layoutW, layoutH, 18, 14, 370, 110, cardBg)
            if (customization.showClockOnWatch) {
                drawSoftCircle(pixels, layoutW, layoutH, 344, 32, 5, green)
            }
            if (hasHazard) {
                fillRect(pixels, layoutW, layoutH, 18, 116, 370, 150, hazardRed)
            }
            val speedX = 431
            if (customization.showSpeedOnWatch) {
                drawSoftCircle(pixels, layoutW, layoutH, speedX, 76, 25, limitRed)
                drawSoftCircle(pixels, layoutW, layoutH, speedX, 76, 19, 0xFFFFFFFF.toInt())
                drawSoftCircle(pixels, layoutW, layoutH, speedX, 148, 34, speedBubbleColor)
            }
            if (customization.showEtaOnWatch) {
                fillRect(pixels, layoutW, layoutH, 382, 198, 482, 386, bottomCardBg)
            }
            val progEnd = 46 + (312 * snapshot.routeProgressRatio.coerceIn(0.05f, 1f)).toInt()
            fillRect(pixels, layoutW, layoutH, 46, 392, 358, 398, 0xFF334155.toInt())
            fillRect(pixels, layoutW, layoutH, 46, 392, progEnd, 398, green)
        } else {
            fillRect(pixels, layoutW, layoutH, 18, 14, 392, 124, cardBg)
            if (customization.showClockOnWatch) {
                drawSoftCircle(pixels, layoutW, layoutH, 328, 34, 5, green)
            }
            if (hasHazard) {
                fillRect(pixels, layoutW, layoutH, 22, 130, 388, 166, hazardRed)
            }
            if (customization.showSpeedOnWatch) {
                drawSoftCircle(pixels, layoutW, layoutH, 54, 278, 26, limitRed)
                drawSoftCircle(pixels, layoutW, layoutH, 54, 278, 20, 0xFFFFFFFF.toInt())
                drawSoftCircle(pixels, layoutW, layoutH, 54, 346, 34, speedBubbleColor)
            }
            if (customization.showEtaOnWatch) {
                fillRect(pixels, layoutW, layoutH, 22, 408, 388, 486, bottomCardBg)
                val progEnd = 42 + (326 * snapshot.routeProgressRatio.coerceIn(0.05f, 1f)).toInt()
                fillRect(pixels, layoutW, layoutH, 42, 472, 368, 479, 0xFF334155.toInt())
                fillRect(pixels, layoutW, layoutH, 42, 472, (progEnd + 42) / 2, 479, green)
                fillRect(pixels, layoutW, layoutH, (progEnd + 42) / 2, 472, progEnd, 479, cyan)
            }
        }

        val rotated = rotateRgbaBuffer(RawRgbaBitmap(layoutW, layoutH, pixels), snapshot.watchDisplayRotation)
        return applyRoundedCornerMask(rotated, CORNER_RADIUS)
    }

    fun renderFrame(
        snapshot: TacticalNavSnapshot,
        geometry: LocalRouteGeometry = synthesizeFallbackGeometry(snapshot),
        isNightMode: Boolean = true,
        customization: WatchDisplayCustomization = WatchDisplayCustomization()
    ): RasterMapFrame = renderFrameInternal(snapshot, geometry, isNightMode, encodePng = true, customization = customization)

    /** Renders a frame with optional PNG compression skipped for low-latency live HUD previews. */
    fun renderFrameFast(
        snapshot: TacticalNavSnapshot,
        geometry: LocalRouteGeometry = synthesizeFallbackGeometry(snapshot),
        isNightMode: Boolean = true,
        encodePng: Boolean = false,
        customization: WatchDisplayCustomization = WatchDisplayCustomization()
    ): RasterMapFrame = renderFrameInternal(snapshot, geometry, isNightMode, encodePng, customization)

    private fun renderFrameInternal(
        snapshot: TacticalNavSnapshot,
        geometry: LocalRouteGeometry,
        isNightMode: Boolean,
        encodePng: Boolean,
        customization: WatchDisplayCustomization
    ): RasterMapFrame {
        val (layoutW, layoutH) = computeOrientedLayoutSize(snapshot.watchDisplayRotation)
        val androidBmp = runCatching {
            val base = Bitmap.createBitmap(layoutW, layoutH, Bitmap.Config.ARGB_8888) ?: return@runCatching null
            val canvas = Canvas(base)
            drawAndroidCanvas(canvas, layoutW, layoutH, snapshot, geometry, isNightMode, customization)
            if (snapshot.watchDisplayRotation != WatchDisplayRotation.DEG_0) {
                val matrix = android.graphics.Matrix().apply {
                    postRotate(snapshot.watchDisplayRotation.degrees.toFloat())
                }
                Bitmap.createBitmap(base, 0, 0, base.width, base.height, matrix, true).also {
                    if (it !== base) base.recycle()
                }
            } else {
                base
            }
        }.getOrNull()

        if (androidBmp == null) {
            val fallbackRgba = renderSoftwarePreviewRgba(snapshot, isNightMode, customization)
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
        val pngBytes = if (encodePng) {
            ByteArrayOutputStream().use { out ->
                androidBmp.compress(Bitmap.CompressFormat.PNG, 90, out)
                out.toByteArray()
            }
        } else {
            ByteArray(0)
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
        isNightMode: Boolean,
        customization: WatchDisplayCustomization
    ) {
        val clipPath = Path().apply {
            addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), CORNER_RADIUS, CORNER_RADIUS, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        val isLandscape = width > height
        val isStandby = isStandbySnapshot(snapshot)
        val fontMul = customization.fontScale.scaleFactor
        val accentHeader = customization.accentStyle.headerArgb.toInt()
        val accentRouteCore = customization.accentStyle.routeCoreArgb.toInt()
        val hasHazard = customization.showCameraAlertsOnWatch &&
            (snapshot.wazeHazard != null || snapshot.scenario == WatchCardScenario.OVERSPEED_WARNING)
        val limit = snapshot.speedLimitKmh ?: 50
        val isOverspeed = snapshot.currentSpeedKmh > limit
        val speedFill = if (isOverspeed) Color.parseColor("#FF1744") else Color.parseColor("#1A73E8")

        if (customization.displayMode == WatchScreenDisplayMode.TEXT_LARGE_ARROW &&
            snapshot.scenario != WatchCardScenario.MANUAL_SPEEDO
        ) {
            drawTextLargeArrowOverlay(canvas, width, height, snapshot, isStandby, limit, isOverspeed, speedFill, accentHeader, accentRouteCore, customization)
            return
        }

        val pxPerM = computePixelsPerMeter(snapshot.distanceToTurnMeters) * customization.zoomPreset.zoomMultiplier
        val bgColor = when {
            isNightMode && customization.batterySaverMode -> Color.BLACK
            isNightMode -> Color.parseColor("#0B101B")
            else -> Color.parseColor("#F6F2EC")
        }
        val gridColor = if (isNightMode) Color.parseColor("#131D2E") else Color.parseColor("#E6DFD5")
        val arcColor = if (isNightMode) Color.argb(42, 56, 189, 248) else Color.argb(50, 26, 115, 232)
        val majorRoadColor = if (isNightMode) Color.parseColor("#334155") else Color.parseColor("#FDE293")
        val majorBorderColor = if (isNightMode) Color.parseColor("#475569") else Color.parseColor("#F6AD55")
        val minorRoadColor = if (isNightMode) Color.parseColor("#1E293B") else Color.WHITE
        canvas.drawColor(bgColor)

        val anchorX = if (isLandscape) 188f else width / 2f
        val anchorY = if (isLandscape) 294f else if (hasHazard) 318f else 306f

        if (!customization.batterySaverMode || !isNightMode) {
            val gridPaint = strokePaint(gridColor, 1.5f)
            var gx = 32f
            while (gx < width) {
                canvas.drawLine(gx, 0f, gx, height.toFloat(), gridPaint)
                gx += 64f
            }
            var gy = 40f
            while (gy < height) {
                canvas.drawLine(0f, gy, width.toFloat(), gy, gridPaint)
                gy += 64f
            }
        }

        val radarPaint = strokePaint(arcColor, 1.8f)
        val r100 = (100f * pxPerM).coerceIn(58f, 130f)
        val r200 = (200f * pxPerM).coerceIn(116f, 240f)
        canvas.drawArc(RectF(anchorX - r100, anchorY - r100, anchorX + r100, anchorY + r100), 195f, 150f, false, radarPaint)
        canvas.drawArc(RectF(anchorX - r200, anchorY - r200, anchorX + r200, anchorY + r200), 205f, 130f, false, radarPaint)

        if (snapshot.scenario == WatchCardScenario.FREE_DRIVE_RADAR) {
            canvas.drawCircle(anchorX, anchorY, 82f, fillPaint(Color.argb(30, 0, 230, 118)))
            canvas.drawCircle(anchorX, anchorY, 82f, strokePaint(Color.argb(120, 0, 230, 118), 2.5f))
        }

        if (!isStandby && snapshot.scenario != WatchCardScenario.MANUAL_SPEEDO) {
            val minorPaint = strokePaint(minorRoadColor, 10f)
            val majorBorderPaint = strokePaint(majorBorderColor, 20f)
            val majorFillPaint = strokePaint(majorRoadColor, 15f)
            val routeOutlinePaint = strokePaint(Color.parseColor("#0D47A1"), 20f)
            val routeCorePaint = strokePaint(if (isOverspeed) Color.parseColor("#F87171") else accentRouteCore, 14f)

            geometry.minorRoadsMeters.forEach { drawMetersPolyline(canvas, it, anchorX, anchorY, pxPerM, minorPaint) }
            geometry.majorRoadsMeters.forEach {
                drawMetersPolyline(canvas, it, anchorX, anchorY, pxPerM, majorBorderPaint)
                drawMetersPolyline(canvas, it, anchorX, anchorY, pxPerM, majorFillPaint)
            }
            drawMetersPolyline(canvas, geometry.routePolylineMeters, anchorX, anchorY, pxPerM, routeOutlinePaint)
            drawMetersPolyline(canvas, geometry.routePolylineMeters, anchorX, anchorY, pxPerM, routeCorePaint)
            drawRouteChevrons(canvas, geometry.routePolylineMeters, anchorX, anchorY, pxPerM)

            if (customization.showCameraAlertsOnWatch) {
                geometry.hazardPointMeters?.let { hp ->
                    val hx = anchorX + hp.x * pxPerM
                    val hy = anchorY + hp.y * pxPerM
                    canvas.drawCircle(hx, hy, 22f, fillPaint(Color.argb(65, 229, 57, 53)))
                    canvas.drawCircle(hx, hy, 14f, fillPaint(Color.parseColor("#E53935")))
                    canvas.drawCircle(hx, hy, 14f, strokePaint(Color.WHITE, 3f))
                    val exclPaint = textPaint(Color.WHITE, 18f, true).apply { textAlign = Paint.Align.CENTER }
                    canvas.drawText("!", hx, hy + 6f, exclPaint)
                }
            }

            if (isArrivalSnapshot(snapshot)) {
                geometry.destinationPointMeters?.let { dp ->
                    val dx = anchorX + dp.x * pxPerM
                    val dy = anchorY + dp.y * pxPerM
                    canvas.drawCircle(dx, dy, 22f, fillPaint(Color.argb(65, 0, 230, 118)))
                    canvas.drawCircle(dx, dy, 13f, fillPaint(Color.parseColor("#00E676")))
                    canvas.drawCircle(dx, dy, 13f, strokePaint(Color.WHITE, 3f))
                }
            }
        }

        // Rider heading chevron with soft blue halo
        if (snapshot.scenario != WatchCardScenario.MANUAL_SPEEDO) {
            canvas.drawCircle(anchorX, anchorY, 26f, fillPaint(Color.argb(56, 26, 115, 232)))
            val chevron = Path().apply {
                moveTo(anchorX, anchorY - 19f)
                lineTo(anchorX + 15f, anchorY + 14f)
                lineTo(anchorX, anchorY + 6f)
                lineTo(anchorX - 15f, anchorY + 14f)
                close()
            }
            canvas.drawPath(chevron, fillPaint(Color.parseColor("#1A73E8")))
            canvas.drawPath(chevron, strokePaint(Color.WHITE, 3.5f))
        }

        val topCardBg = when {
            isOverspeed -> Color.parseColor("#F0991B1B")
            snapshot.scenario == WatchCardScenario.ARRIVAL -> Color.argb(242, Color.red(accentHeader), Color.green(accentHeader), Color.blue(accentHeader))
            isNightMode -> Color.argb(240, Color.red(accentHeader), Color.green(accentHeader), Color.blue(accentHeader))
            else -> Color.argb(242, Color.red(accentHeader), Color.green(accentHeader), Color.blue(accentHeader))
        }
        val topCardBorder = strokePaint(
            if (isNightMode) Color.argb(95, 255, 255, 255) else Color.parseColor("#1B8A61"),
            1.8f
        )
        val bottomCardBg = if (isNightMode) Color.parseColor("#F0121822") else Color.parseColor("#F5FFFFFF")
        val bottomCardBorder = strokePaint(
            if (isNightMode) Color.parseColor("#334155") else Color.parseColor("#CBD5E1"),
            1.8f
        )
        val bottomPrimaryText = if (isNightMode) Color.WHITE else Color.parseColor("#0F172A")
        val bottomEtaColor = if (isNightMode) Color.parseColor("#00E676") else Color.parseColor("#0F7B3F")
        val bottomSubText = if (isNightMode) Color.parseColor("#94A3B8") else Color.parseColor("#475569")

        if (snapshot.scenario == WatchCardScenario.MANUAL_SPEEDO) {
            drawManualSpeedoOverlay(canvas, width, height, snapshot, limit, speedFill, bottomCardBg, bottomCardBorder, bottomPrimaryText, bottomSubText)
            return
        }

        val distStr = when {
            isStandby -> "Sẵn sàng"
            snapshot.scenario == WatchCardScenario.ARRIVAL -> "ĐÃ ĐẾN ĐÍCH"
            snapshot.scenario == WatchCardScenario.FREE_DRIVE_RADAR -> "RADAR TỰ DO"
            snapshot.distanceToTurnMeters >= 1000 -> String.format(Locale.US, "%.1f km", snapshot.distanceToTurnMeters / 1000f)
            else -> "${snapshot.distanceToTurnMeters} m"
        }
        val distColor = when {
            snapshot.scenario == WatchCardScenario.ARRIVAL -> Color.parseColor("#69F0AE")
            !isStandby && snapshot.distanceToTurnMeters in 1..80 && snapshot.scenario != WatchCardScenario.FREE_DRIVE_RADAR -> Color.parseColor("#00E676")
            else -> Color.WHITE
        }
        val streetRaw = when {
            isStandby -> "Mở GMaps / Waze để bắt đầu"
            snapshot.primaryStreetName.isNotBlank() -> snapshot.primaryStreetName
            else -> maneuverActionVi(snapshot.maneuver)
        }

        val hazardText = if (!customization.showCameraAlertsOnWatch) {
            null
        } else {
            when {
                snapshot.wazeHazard != null -> {
                    val hz = snapshot.wazeHazard!!
                    val lim = hz.speedLimitKmh?.let { " $it" }.orEmpty()
                    "${hz.titleVi}$lim • ${hz.distanceMeters}m"
                }
                isOverspeed -> "QUÁ TỐC ĐỘ ${snapshot.currentSpeedKmh}/$limit km/h"
                else -> null
            }
        }

        if (isLandscape) {
            val z2 = RectF(18f, 14f, 370f, 110f)
            canvas.drawRoundRect(z2, 24f, 24f, fillPaint(topCardBg))
            canvas.drawRoundRect(z2, 24f, 24f, topCardBorder)
            if (!isStandby) {
                drawVectorManeuverArrow(canvas, snapshot.maneuver, 50f, 62f, 50f)
            } else {
                drawWatchStatusGlyph(canvas, 50f, 62f, Color.parseColor("#00E676"))
            }
            val distPaint = textPaint(distColor, (if (distStr.length > 8) 28f else 36f) * fontMul, true)
            canvas.drawText(fitTextToWidth(distStr, distPaint, 200f), 88f, 58f, distPaint)

            if (customization.showClockOnWatch) {
                canvas.drawCircle(304f, 36f, 5f, fillPaint(Color.parseColor("#00E676")))
                canvas.drawText(snapshot.gpsTimeText, 314f, 41f, textPaint(Color.parseColor("#E2E8F0"), 15f, true))
            }

            val streetPaint = textPaint(Color.parseColor("#E2E8F0"), 20f * fontMul, true)
            canvas.drawText(fitTextToWidth(streetRaw, streetPaint, 266f), 88f, 92f, streetPaint)

            if (hazardText != null) {
                val hzRect = RectF(18f, 116f, 370f, 150f)
                canvas.drawRoundRect(hzRect, 14f, 14f, fillPaint(Color.parseColor("#E6DC2626")))
                val hzPaint = textPaint(Color.WHITE, 18f * fontMul, true).apply { textAlign = Paint.Align.CENTER }
                canvas.drawText(fitTextToWidth(hazardText, hzPaint, 326f), (hzRect.left + hzRect.right) / 2f, 139f, hzPaint)
            }

            val colCx = 431f
            if (customization.showSpeedOnWatch) {
                canvas.drawCircle(colCx, 76f, 25f, fillPaint(Color.WHITE))
                canvas.drawCircle(colCx, 76f, 23f, strokePaint(Color.parseColor("#E53935"), 5.5f))
                canvas.drawText("$limit", colCx, 85f, textPaint(Color.BLACK, 24f, true).apply { textAlign = Paint.Align.CENTER })

                canvas.drawCircle(colCx, 148f, 34f, fillPaint(speedFill))
                canvas.drawCircle(colCx, 148f, 34f, strokePaint(Color.WHITE, 3f))
                val spdText = if (isStandby && snapshot.currentSpeedKmh == 0) "--" else "${snapshot.currentSpeedKmh}"
                canvas.drawText(spdText, colCx, 152f, textPaint(Color.WHITE, 34f, true).apply { textAlign = Paint.Align.CENTER })
                canvas.drawText("km/h", colCx, 169f, textPaint(Color.parseColor("#E2E8F0"), 12f, false).apply { textAlign = Paint.Align.CENTER })
            }

            if (customization.showEtaOnWatch) {
                val etaCard = RectF(382f, 198f, 482f, 386f)
                canvas.drawRoundRect(etaCard, 22f, 22f, fillPaint(bottomCardBg))
                canvas.drawRoundRect(etaCard, 22f, 22f, bottomCardBorder)
                canvas.drawText(
                    fitTextToWidth(snapshot.remainingMinutesLabel, textPaint(bottomEtaColor, 23f, true), 86f),
                    colCx, 238f, textPaint(bottomEtaColor, 23f, true).apply { textAlign = Paint.Align.CENTER }
                )
                canvas.drawText("Còn lại", colCx, 257f, textPaint(bottomSubText, 12.5f, false).apply { textAlign = Paint.Align.CENTER })
                canvas.drawText(
                    fitTextToWidth(snapshot.remainingDistanceLabel, textPaint(bottomPrimaryText, 18f, true), 86f),
                    colCx, 294f, textPaint(bottomPrimaryText, 18f, true).apply { textAlign = Paint.Align.CENTER }
                )
                canvas.drawText("Quãng", colCx, 312f, textPaint(bottomSubText, 12.5f, false).apply { textAlign = Paint.Align.CENTER })
                canvas.drawText(
                    snapshot.etaText,
                    colCx, 349f, textPaint(bottomPrimaryText, 20f, true).apply { textAlign = Paint.Align.CENTER }
                )
                canvas.drawText("Dự kiến", colCx, 368f, textPaint(bottomSubText, 12.5f, false).apply { textAlign = Paint.Align.CENTER })
            }

            drawProgressBar(canvas, 46f, 392f, 358f, 398f, snapshot.routeProgressRatio, isNightMode)
        } else {
            val z2 = RectF(18f, 14f, 392f, 124f)
            canvas.drawRoundRect(z2, 26f, 26f, fillPaint(topCardBg))
            canvas.drawRoundRect(z2, 26f, 26f, topCardBorder)

            if (!isStandby) {
                drawVectorManeuverArrow(canvas, snapshot.maneuver, 54f, 68f, 56f)
            } else {
                drawWatchStatusGlyph(canvas, 54f, 68f, Color.parseColor("#00E676"))
            }

            val distPaint = textPaint(distColor, (if (distStr.length > 8) 30f else 40f) * fontMul, true)
            canvas.drawText(fitTextToWidth(distStr, distPaint, 222f), 96f, 66f, distPaint)

            if (customization.showClockOnWatch) {
                canvas.drawCircle(326f, 34f, 5f, fillPaint(Color.parseColor("#00E676")))
                canvas.drawText(snapshot.gpsTimeText, 336f, 39f, textPaint(Color.parseColor("#E2E8F0"), 15f, true))
            }

            val streetMaxW = if (snapshot.lanes.isNotEmpty()) 205f else 280f
            val streetPaint = textPaint(Color.parseColor("#E2E8F0"), 21f * fontMul, true)
            canvas.drawText(fitTextToWidth(streetRaw, streetPaint, streetMaxW), 96f, 102f, streetPaint)

            if (snapshot.lanes.isNotEmpty() && !isStandby) {
                val lanesToDraw = snapshot.lanes.take(3)
                var lx = 380f - lanesToDraw.size * 24f
                lanesToDraw.forEach { slot ->
                    val pillColor = if (slot.isRecommended) Color.parseColor("#1A73E8") else Color.argb(95, 255, 255, 255)
                    canvas.drawRoundRect(RectF(lx, 84f, lx + 20f, 110f), 6f, 6f, fillPaint(pillColor))
                    val laneGlyph = when (slot.direction) {
                        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "←"
                        ManeuverType.SLIGHT_LEFT, ManeuverType.FORK_LEFT -> "↖"
                        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "→"
                        ManeuverType.SLIGHT_RIGHT, ManeuverType.FORK_RIGHT -> "↗"
                        else -> "↑"
                    }
                    canvas.drawText(laneGlyph, lx + 10f, 103f, textPaint(Color.WHITE, 16f, true).apply { textAlign = Paint.Align.CENTER })
                    lx += 24f
                }
            }

            if (hazardText != null) {
                val hzRect = RectF(22f, 130f, 388f, 166f)
                canvas.drawRoundRect(hzRect, 16f, 16f, fillPaint(Color.parseColor("#E6DC2626")))
                val hzPaint = textPaint(Color.WHITE, 20f * fontMul, true).apply { textAlign = Paint.Align.CENTER }
                canvas.drawText(fitTextToWidth(hazardText, hzPaint, 340f), width / 2f, 155f, hzPaint)
            }

            if (customization.showSpeedOnWatch) {
                canvas.drawCircle(54f, 278f, 26f, fillPaint(Color.WHITE))
                canvas.drawCircle(54f, 278f, 24f, strokePaint(Color.parseColor("#E53935"), 6f))
                canvas.drawText("$limit", 54f, 287f, textPaint(Color.BLACK, 25f, true).apply { textAlign = Paint.Align.CENTER })

                canvas.drawCircle(54f, 346f, 34f, fillPaint(speedFill))
                canvas.drawCircle(54f, 346f, 34f, strokePaint(Color.WHITE, 3f))
                val spdText = if (isStandby && snapshot.currentSpeedKmh == 0) "--" else "${snapshot.currentSpeedKmh}"
                canvas.drawText(spdText, 54f, 351f, textPaint(Color.WHITE, 34f, true).apply { textAlign = Paint.Align.CENTER })
                canvas.drawText("km/h", 54f, 369f, textPaint(Color.parseColor("#E2E8F0"), 12f, false).apply { textAlign = Paint.Align.CENTER })
            }

            if (customization.showEtaOnWatch) {
                val z5 = RectF(22f, 408f, 388f, 486f)
                canvas.drawRoundRect(z5, 26f, 26f, fillPaint(bottomCardBg))
                canvas.drawRoundRect(z5, 26f, 26f, bottomCardBorder)
                drawTripCol(canvas, 88f, 408f, snapshot.remainingMinutesLabel, "Còn lại", bottomEtaColor, bottomSubText)
                drawTripCol(canvas, 205f, 408f, snapshot.remainingDistanceLabel, "Quãng đường", bottomPrimaryText, bottomSubText)
                drawTripCol(canvas, 322f, 408f, snapshot.etaText, "Dự kiến", bottomPrimaryText, bottomSubText)
                drawProgressBar(canvas, 42f, 472f, 368f, 479f, snapshot.routeProgressRatio, isNightMode)
            }
        }
    }

    /** G Navigation "Chữ & mũi tên lớn" AMOLED black layout (ultra-sharp + lowest KB footprint). */
    private fun drawTextLargeArrowOverlay(
        canvas: Canvas,
        width: Int,
        height: Int,
        snapshot: TacticalNavSnapshot,
        isStandby: Boolean,
        limit: Int,
        isOverspeed: Boolean,
        speedFill: Int,
        accentHeader: Int,
        accentRouteCore: Int,
        customization: WatchDisplayCustomization
    ) {
        canvas.drawColor(Color.BLACK)
        val cx = width / 2f
        val isLandscape = width > height
        val fontMul = customization.fontScale.scaleFactor

        if (customization.showClockOnWatch) {
            val pill = RectF(cx - 54f, 16f, cx + 54f, 46f)
            canvas.drawRoundRect(pill, 15f, 15f, fillPaint(Color.parseColor("#1E293B")))
            canvas.drawText(snapshot.gpsTimeText, cx, 37f, textPaint(Color.parseColor("#E2E8F0"), 18f, true).apply { textAlign = Paint.Align.CENTER })
        }

        val arrowCy = if (isLandscape) height * 0.38f else 156f
        val ringR = if (isLandscape) 64f else 74f
        canvas.drawCircle(cx, arrowCy, ringR, fillPaint(if (isOverspeed) Color.parseColor("#7F1D1D") else accentHeader))
        canvas.drawCircle(cx, arrowCy, ringR - 6f, strokePaint(accentRouteCore, 4f))
        if (!isStandby) {
            drawVectorManeuverArrow(canvas, snapshot.maneuver, cx, arrowCy, ringR * 1.18f)
        } else {
            drawWatchStatusGlyph(canvas, cx, arrowCy, Color.parseColor("#00E676"))
        }

        val distStr = when {
            isStandby -> "Sẵn sàng"
            snapshot.scenario == WatchCardScenario.ARRIVAL -> "ĐÃ ĐẾN!"
            snapshot.scenario == WatchCardScenario.FREE_DRIVE_RADAR -> "RADAR TỰ DO"
            snapshot.distanceToTurnMeters >= 1000 -> String.format(Locale.US, "%.1f km", snapshot.distanceToTurnMeters / 1000f)
            else -> "${snapshot.distanceToTurnMeters} m"
        }
        val distY = if (isLandscape) arrowCy + 98f else 284f
        val distPaint = textPaint(if (isOverspeed) Color.parseColor("#FCA5A5") else Color.WHITE, (if (isLandscape) 44f else 52f) * fontMul, true).apply {
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(fitTextToWidth(distStr, distPaint, width - 56f), cx, distY, distPaint)

        val streetStr = snapshot.primaryStreetName.ifBlank { maneuverActionVi(snapshot.maneuver) }
        val streetPaint = textPaint(Color.parseColor("#CBD5E1"), 24f * fontMul, true).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(fitTextToWidth(streetStr, streetPaint, width - 56f), cx, distY + 38f, streetPaint)

        if (customization.showCameraAlertsOnWatch && (snapshot.wazeHazard != null || isOverspeed)) {
            val hzText = snapshot.wazeHazard?.let { "${it.titleVi} • ${it.distanceMeters}m" }
                ?: "QUÁ TỐC ĐỘ ${snapshot.currentSpeedKmh}/$limit km/h"
            val hzY = distY + 54f
            canvas.drawRoundRect(RectF(36f, hzY, width - 36f, hzY + 34f), 14f, 14f, fillPaint(Color.parseColor("#DC2626")))
            canvas.drawText(
                fitTextToWidth(hzText, textPaint(Color.WHITE, 18f * fontMul, true), width - 92f),
                cx, hzY + 23f, textPaint(Color.WHITE, 18f * fontMul, true).apply { textAlign = Paint.Align.CENTER }
            )
        }

        val bottomY = height - 56f
        if (customization.showSpeedOnWatch) {
            canvas.drawCircle(76f, bottomY, 34f, fillPaint(speedFill))
            canvas.drawCircle(76f, bottomY, 34f, strokePaint(Color.WHITE, 3f))
            canvas.drawText(if (isStandby) "--" else "${snapshot.currentSpeedKmh}", 76f, bottomY + 5f, textPaint(Color.WHITE, 30f, true).apply { textAlign = Paint.Align.CENTER })
            canvas.drawText("/$limit", 76f, bottomY + 23f, textPaint(Color.parseColor("#E2E8F0"), 12f, false).apply { textAlign = Paint.Align.CENTER })
        }
        if (customization.showEtaOnWatch) {
            val etaLeft = if (customization.showSpeedOnWatch) 128f else 36f
            val etaBox = RectF(etaLeft, bottomY - 30f, width - 32f, bottomY + 30f)
            canvas.drawRoundRect(etaBox, 20f, 20f, fillPaint(Color.parseColor("#121822")))
            canvas.drawRoundRect(etaBox, 20f, 20f, strokePaint(Color.parseColor("#334155"), 1.5f))
            val etaText = if (isStandby) "Chờ lộ trình" else "${snapshot.remainingMinutesLabel} • ${snapshot.etaText}"
            canvas.drawText(
                fitTextToWidth(etaText, textPaint(Color.parseColor("#00E676"), 22f * fontMul, true), etaBox.width() - 24f),
                etaBox.centerX(), etaBox.centerY() + 8f,
                textPaint(Color.parseColor("#00E676"), 22f * fontMul, true).apply { textAlign = Paint.Align.CENTER }
            )
        }
    }

    private fun drawManualSpeedoOverlay(
        canvas: Canvas,
        width: Int,
        height: Int,
        snapshot: TacticalNavSnapshot,
        limit: Int,
        speedFill: Int,
        cardBg: Int,
        cardBorder: Paint,
        primaryText: Int,
        subText: Int
    ) {
        val cx = width / 2f
        val cy = height / 2f
        val box = RectF(34f, cy - 118f, width - 34f, cy + 118f)
        canvas.drawRoundRect(box, 32f, 32f, fillPaint(cardBg))
        canvas.drawRoundRect(box, 32f, 32f, cardBorder)
        canvas.drawCircle(cx, cy - 18f, 72f, fillPaint(speedFill))
        canvas.drawCircle(cx, cy - 18f, 72f, strokePaint(Color.WHITE, 4f))
        canvas.drawText("${snapshot.currentSpeedKmh}", cx, cy, textPaint(Color.WHITE, 56f, true).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("km/h", cx, cy + 28f, textPaint(Color.parseColor("#E2E8F0"), 18f, true).apply { textAlign = Paint.Align.CENTER })

        // Limit badge at top-right of card
        val lx = box.right - 42f
        val ly = box.top + 42f
        canvas.drawCircle(lx, ly, 26f, fillPaint(Color.WHITE))
        canvas.drawCircle(lx, ly, 24f, strokePaint(Color.parseColor("#E53935"), 5.5f))
        canvas.drawText("$limit", lx, ly + 8f, textPaint(Color.BLACK, 24f, true).apply { textAlign = Paint.Align.CENTER })

        val footerPaint = textPaint(primaryText, 18f, true).apply { textAlign = Paint.Align.CENTER }
        val label = snapshot.primaryStreetName.ifBlank { "ĐỒNG HỒ TỐC ĐỘ • ${snapshot.gpsTimeText}" }
        canvas.drawText(fitTextToWidth(label, footerPaint, box.width() - 36f), cx, box.bottom - 28f, footerPaint)
        canvas.drawText("GPS", box.left + 44f, box.top + 36f, textPaint(subText, 14f, true))
    }

    private fun drawTripCol(
        canvas: Canvas,
        cx: Float,
        top: Float,
        value: String,
        label: String,
        valueColor: Int,
        labelColor: Int
    ) {
        val valPaint = textPaint(valueColor, 26f, true).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(fitTextToWidth(value, valPaint, 108f), cx, top + 34f, valPaint)
        canvas.drawText(label, cx, top + 54f, textPaint(labelColor, 13.5f, false).apply { textAlign = Paint.Align.CENTER })
    }

    private fun drawProgressBar(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        ratio: Float,
        isNightMode: Boolean
    ) {
        val trackColor = if (isNightMode) Color.parseColor("#2A3444") else Color.parseColor("#CBD5E1")
        val r = (bottom - top) / 2f
        canvas.drawRoundRect(RectF(left, top, right, bottom), r, r, fillPaint(trackColor))
        val maxBar = (right - left).coerceAtLeast(10f)
        val fillW = maxBar * ratio.coerceIn(0.06f, 1f)
        val progPaint = fillPaint(Color.parseColor("#00E676")).apply {
            shader = LinearGradient(
                left, 0f, left + fillW, 0f,
                Color.parseColor("#00E676"), Color.parseColor("#00E5FF"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(RectF(left, top, left + fillW, bottom), r, r, progPaint)
    }

    private fun drawWatchStatusGlyph(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        canvas.drawCircle(cx, cy, 20f, fillPaint(Color.argb(45, 0, 230, 118)))
        canvas.drawCircle(cx, cy, 12f, strokePaint(color, 3f))
        canvas.drawCircle(cx, cy, 5f, fillPaint(color))
    }

    private fun drawMetersPolyline(
        canvas: Canvas,
        pts: List<LocalRoutePoint>,
        anchorX: Float,
        anchorY: Float,
        pxPerM: Float,
        paint: Paint
    ) {
        if (pts.size < 2) return
        val path = Path()
        pts.forEachIndexed { idx, p ->
            val sx = anchorX + p.x * pxPerM
            val sy = anchorY + p.y * pxPerM
            if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawRouteChevrons(
        canvas: Canvas,
        pts: List<LocalRoutePoint>,
        anchorX: Float,
        anchorY: Float,
        pxPerM: Float
    ) {
        if (pts.size < 2) return
        val paint = fillPaint(Color.WHITE)
        for (i in 0 until pts.lastIndex) {
            val x0 = anchorX + pts[i].x * pxPerM
            val y0 = anchorY + pts[i].y * pxPerM
            val x1 = anchorX + pts[i + 1].x * pxPerM
            val y1 = anchorY + pts[i + 1].y * pxPerM
            val segLen = hypot((x1 - x0).toDouble(), (y1 - y0).toDouble()).toFloat()
            if (segLen < 38f) continue
            val angleDeg = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())).toFloat()
            val count = (segLen / 54f).toInt().coerceIn(1, 3)
            for (k in 1..count) {
                val t = k.toFloat() / (count + 1)
                val mx = x0 + (x1 - x0) * t
                val my = y0 + (y1 - y0) * t
                canvas.save()
                canvas.rotate(angleDeg, mx, my)
                val p = Path().apply {
                    moveTo(mx + 6.5f, my)
                    lineTo(mx - 4f, my - 5f)
                    lineTo(mx - 1.5f, my)
                    lineTo(mx - 4f, my + 5f)
                    close()
                }
                canvas.drawPath(p, paint)
                canvas.restore()
            }
        }
    }

    private fun fitTextToWidth(text: String, paint: Paint, maxWidthPx: Float): String {
        if (text.isEmpty() || maxWidthPx <= 0f) return text
        val fullW = paint.measureText(text)
        // Under JVM unit tests where Paint.measureText returns 0, leave text untouched.
        if (fullW <= 0f || fullW <= maxWidthPx) return text
        val ellipsis = "…"
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + ellipsis) > maxWidthPx) {
            end--
        }
        return text.substring(0, end).trimEnd() + ellipsis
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

    private fun drawSoftPolyline(
        pixels: IntArray,
        w: Int,
        h: Int,
        pts: List<LocalRoutePoint>,
        ax: Float,
        ay: Float,
        pxPerM: Float,
        thickness: Int,
        color: Int
    ) {
        val radius = (thickness / 2).coerceAtLeast(1)
        for (i in 0 until pts.lastIndex) {
            val x0 = (ax + pts[i].x * pxPerM).roundToInt()
            val y0 = (ay + pts[i].y * pxPerM).roundToInt()
            val x1 = (ax + pts[i + 1].x * pxPerM).roundToInt()
            val y1 = (ay + pts[i + 1].y * pxPerM).roundToInt()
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

    private fun drawVectorManeuverArrow(
        canvas: Canvas,
        maneuver: ManeuverType,
        cx: Float,
        cy: Float,
        boxSize: Float
    ) {
        val half = boxSize / 2f
        val strokeW = (boxSize * 0.135f).coerceAtLeast(4.5f)
        val mainStroke = strokePaint(Color.WHITE, strokeW)
        val dimStroke = strokePaint(Color.argb(95, 255, 255, 255), strokeW * 0.72f)
        val fill = fillPaint(Color.WHITE)
        val left = cx - half
        val top = cy - half

        fun drawHead(tx: Float, ty: Float, angleDeg: Float, headLen: Float) {
            canvas.save()
            canvas.rotate(angleDeg, tx, ty)
            val hp = Path().apply {
                moveTo(tx, ty)
                lineTo(tx - headLen * 1.25f, ty - headLen * 0.85f)
                lineTo(tx - headLen * 1.25f, ty + headLen * 0.85f)
                close()
            }
            canvas.drawPath(hp, fill)
            canvas.restore()
        }

        when (maneuver) {
            ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> {
                canvas.drawLine(cx, top + boxSize * 0.86f, cx, top + boxSize * 0.24f, mainStroke)
                drawHead(cx, top + boxSize * 0.12f, -90f, strokeW * 1.45f)
            }
            ManeuverType.TURN_RIGHT -> {
                val p = Path().apply {
                    moveTo(left + boxSize * 0.30f, top + boxSize * 0.86f)
                    lineTo(left + boxSize * 0.30f, top + boxSize * 0.44f)
                    quadTo(left + boxSize * 0.30f, top + boxSize * 0.30f, left + boxSize * 0.46f, top + boxSize * 0.30f)
                    lineTo(left + boxSize * 0.76f, top + boxSize * 0.30f)
                }
                canvas.drawPath(p, mainStroke)
                drawHead(left + boxSize * 0.88f, top + boxSize * 0.30f, 0f, strokeW * 1.4f)
            }
            ManeuverType.TURN_LEFT -> {
                val p = Path().apply {
                    moveTo(left + boxSize * 0.70f, top + boxSize * 0.86f)
                    lineTo(left + boxSize * 0.70f, top + boxSize * 0.44f)
                    quadTo(left + boxSize * 0.70f, top + boxSize * 0.30f, left + boxSize * 0.54f, top + boxSize * 0.30f)
                    lineTo(left + boxSize * 0.24f, top + boxSize * 0.30f)
                }
                canvas.drawPath(p, mainStroke)
                drawHead(left + boxSize * 0.12f, top + boxSize * 0.30f, 180f, strokeW * 1.4f)
            }
            ManeuverType.SLIGHT_RIGHT, ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> {
                if (maneuver == ManeuverType.FORK_RIGHT || maneuver == ManeuverType.RAMP_RIGHT) {
                    canvas.drawLine(cx, top + boxSize * 0.86f, left + boxSize * 0.32f, top + boxSize * 0.22f, dimStroke)
                }
                val p = Path().apply {
                    moveTo(left + boxSize * 0.34f, top + boxSize * 0.86f)
                    lineTo(left + boxSize * 0.34f, top + boxSize * 0.56f)
                    lineTo(left + boxSize * 0.70f, top + boxSize * 0.22f)
                }
                canvas.drawPath(p, mainStroke)
                drawHead(left + boxSize * 0.80f, top + boxSize * 0.14f, -45f, strokeW * 1.35f)
            }
            ManeuverType.SLIGHT_LEFT, ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> {
                if (maneuver == ManeuverType.FORK_LEFT || maneuver == ManeuverType.RAMP_LEFT) {
                    canvas.drawLine(cx, top + boxSize * 0.86f, left + boxSize * 0.68f, top + boxSize * 0.22f, dimStroke)
                }
                val p = Path().apply {
                    moveTo(left + boxSize * 0.66f, top + boxSize * 0.86f)
                    lineTo(left + boxSize * 0.66f, top + boxSize * 0.56f)
                    lineTo(left + boxSize * 0.30f, top + boxSize * 0.22f)
                }
                canvas.drawPath(p, mainStroke)
                drawHead(left + boxSize * 0.20f, top + boxSize * 0.14f, -135f, strokeW * 1.35f)
            }
            ManeuverType.SHARP_RIGHT -> {
                val p = Path().apply {
                    moveTo(left + boxSize * 0.28f, top + boxSize * 0.86f)
                    lineTo(left + boxSize * 0.28f, top + boxSize * 0.28f)
                    lineTo(left + boxSize * 0.74f, top + boxSize * 0.56f)
                }
                canvas.drawPath(p, mainStroke)
                drawHead(left + boxSize * 0.84f, top + boxSize * 0.63f, 32f, strokeW * 1.35f)
            }
            ManeuverType.SHARP_LEFT -> {
                val p = Path().apply {
                    moveTo(left + boxSize * 0.72f, top + boxSize * 0.86f)
                    lineTo(left + boxSize * 0.72f, top + boxSize * 0.28f)
                    lineTo(left + boxSize * 0.26f, top + boxSize * 0.56f)
                }
                canvas.drawPath(p, mainStroke)
                drawHead(left + boxSize * 0.16f, top + boxSize * 0.63f, 148f, strokeW * 1.35f)
            }
            ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> {
                val dirLeft = maneuver == ManeuverType.U_TURN_LEFT
                val startX = if (dirLeft) left + boxSize * 0.70f else left + boxSize * 0.30f
                val endX = if (dirLeft) left + boxSize * 0.30f else left + boxSize * 0.70f
                canvas.drawLine(startX, top + boxSize * 0.86f, startX, top + boxSize * 0.40f, mainStroke)
                canvas.drawArc(
                    RectF(left + boxSize * 0.30f, top + boxSize * 0.18f, left + boxSize * 0.70f, top + boxSize * 0.58f),
                    180f, 180f, false, mainStroke
                )
                canvas.drawLine(endX, top + boxSize * 0.40f, endX, top + boxSize * 0.62f, mainStroke)
                drawHead(endX, top + boxSize * 0.76f, 90f, strokeW * 1.35f)
            }
            ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
            ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
            ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> {
                val r = boxSize * 0.25f
                canvas.drawLine(cx, top + boxSize * 0.90f, cx, cy + r, mainStroke)
                canvas.drawCircle(cx, cy, r, dimStroke)
                val exitDeg = roundaboutExitAngleDeg(maneuver)
                var sweep = exitDeg - 90f
                while (sweep > 0f) sweep -= 360f
                if (sweep < -330f) sweep += 360f
                canvas.drawArc(
                    RectF(cx - r, cy - r, cx + r, cy + r),
                    90f, sweep, false, mainStroke
                )
                val rad = Math.toRadians(exitDeg.toDouble())
                val sx = (cx + cos(rad) * r).toFloat()
                val sy = (cy + sin(rad) * r).toFloat()
                val ex = (cx + cos(rad) * r * 1.62f).toFloat()
                val ey = (cy + sin(rad) * r * 1.62f).toFloat()
                canvas.drawLine(sx, sy, ex, ey, mainStroke)
                drawHead(
                    (cx + cos(rad) * r * 1.98f).toFloat(),
                    (cy + sin(rad) * r * 1.98f).toFloat(),
                    exitDeg,
                    strokeW * 1.15f
                )
                val exitNum = when (maneuver) {
                    ManeuverType.ROUNDABOUT_EXIT_1 -> "1"
                    ManeuverType.ROUNDABOUT_EXIT_2 -> "2"
                    ManeuverType.ROUNDABOUT_EXIT_3 -> "3"
                    ManeuverType.ROUNDABOUT_EXIT_4 -> "4"
                    ManeuverType.ROUNDABOUT_EXIT_5 -> "5"
                    else -> ""
                }
                if (exitNum.isNotEmpty()) {
                    canvas.drawCircle(cx, cy, r * 0.68f, fillPaint(Color.argb(210, 15, 23, 42)))
                    canvas.drawText(
                        exitNum,
                        cx,
                        cy + boxSize * 0.11f,
                        textPaint(Color.WHITE, boxSize * 0.30f, true).apply { textAlign = Paint.Align.CENTER }
                    )
                }
            }
            ManeuverType.DESTINATION_ARRIVED -> {
                val px = left + boxSize * 0.28f
                canvas.drawLine(px, top + boxSize * 0.86f, px, top + boxSize * 0.16f, mainStroke)
                val flagLeft = px + strokeW * 0.2f
                val flagTop = top + boxSize * 0.16f
                val flagW = boxSize * 0.48f
                val flagH = boxSize * 0.34f
                canvas.drawRoundRect(RectF(flagLeft, flagTop, flagLeft + flagW, flagTop + flagH), 4f, 4f, fill)
                val darkPaint = fillPaint(Color.parseColor("#0E6245"))
                val cw = flagW / 3f
                val ch = flagH / 2f
                canvas.drawRect(flagLeft + cw, flagTop, flagLeft + cw * 2f, flagTop + ch, darkPaint)
                canvas.drawRect(flagLeft, flagTop + ch, flagLeft + cw, flagTop + ch * 2f, darkPaint)
                canvas.drawRect(flagLeft + cw * 2f, flagTop + ch, flagLeft + cw * 3f, flagTop + ch * 2f, darkPaint)
                canvas.drawCircle(px, top + boxSize * 0.86f, strokeW * 0.65f, fill)
            }
            ManeuverType.REROUTING -> {
                val r = boxSize * 0.28f
                val oval = RectF(cx - r, cy - r, cx + r, cy + r)
                canvas.drawArc(oval, -40f, 130f, false, mainStroke)
                canvas.drawArc(oval, 140f, 130f, false, mainStroke)
                drawHead(cx + r * 0.78f, cy - r * 0.60f, -125f, strokeW * 1.1f)
                drawHead(cx - r * 0.78f, cy + r * 0.60f, 55f, strokeW * 1.1f)
            }
        }
    }

    private fun roundaboutExitAngleDeg(maneuver: ManeuverType): Float = when (maneuver) {
        ManeuverType.ROUNDABOUT_EXIT_1 -> 20f
        ManeuverType.ROUNDABOUT_EXIT_2 -> -30f
        ManeuverType.ROUNDABOUT_EXIT_3 -> -90f
        ManeuverType.ROUNDABOUT_EXIT_4 -> -145f
        ManeuverType.ROUNDABOUT_EXIT_5 -> 165f
        else -> -45f
    }

    private fun isStandbySnapshot(snapshot: TacticalNavSnapshot): Boolean =
        snapshot.distanceToTurnMeters <= 0 &&
            snapshot.primaryStreetName.isBlank() &&
            snapshot.scenario == WatchCardScenario.STANDARD_MANEUVER

    private fun isArrivalSnapshot(snapshot: TacticalNavSnapshot): Boolean =
        snapshot.scenario == WatchCardScenario.ARRIVAL || snapshot.maneuver == ManeuverType.DESTINATION_ARRIVED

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
        ManeuverType.MERGE_RIGHT -> "Nhập làn phải"
        ManeuverType.MERGE_LEFT -> "Nhập làn trái"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "Quay đầu"
        ManeuverType.DESTINATION_ARRIVED -> "Đã đến đích"
        ManeuverType.REROUTING -> "Đang tính lại tuyến"
        else -> "Đi thẳng"
    }
}
