package com.redmiwatch.navcopilot.bridge.waze

import android.os.Bundle
import com.redmiwatch.navcopilot.core.model.AverageSpeedZoneInfo
import com.redmiwatch.navcopilot.core.model.HazardAlert
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.LaneHint
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.WazeRadarTelemetrySnapshot
import java.util.Locale

/** Pure-JVM field reader abstracting android.os.Bundle for unit tests. */
interface WazeSnapshotFieldSource {
    fun containsKey(key: String): Boolean
    fun getInt(key: String, default: Int = 0): Int
    fun getLong(key: String, default: Long = 0L): Long
    fun getBoolean(key: String, default: Boolean = false): Boolean
    fun getString(key: String): String?
    fun getBundleList(key: String): List<WazeSnapshotFieldSource>
}

class AndroidBundleFieldSource(private val bundle: Bundle) : WazeSnapshotFieldSource {
    override fun containsKey(key: String): Boolean = bundle.containsKey(key)
    override fun getInt(key: String, default: Int): Int = bundle.getInt(key, default)
    override fun getLong(key: String, default: Long): Long = bundle.getLong(key, default)
    override fun getBoolean(key: String, default: Boolean): Boolean = bundle.getBoolean(key, default)
    override fun getString(key: String): String? = bundle.getString(key)

    @Suppress("DEPRECATION")
    override fun getBundleList(key: String): List<WazeSnapshotFieldSource> {
        val arr = bundle.getParcelableArray(key) ?: return emptyList()
        return arr.mapNotNull { (it as? Bundle)?.let(::AndroidBundleFieldSource) }
    }
}

class MapFieldSource(private val data: Map<String, Any?>) : WazeSnapshotFieldSource {
    override fun containsKey(key: String): Boolean = data.containsKey(key) && data[key] != null
    override fun getInt(key: String, default: Int): Int = (data[key] as? Number)?.toInt() ?: default
    override fun getLong(key: String, default: Long): Long = (data[key] as? Number)?.toLong() ?: default
    override fun getBoolean(key: String, default: Boolean): Boolean = data[key] as? Boolean ?: default
    override fun getString(key: String): String? = data[key] as? String

    @Suppress("UNCHECKED_CAST")
    override fun getBundleList(key: String): List<WazeSnapshotFieldSource> {
        val list = data[key] as? List<*> ?: return emptyList()
        return list.mapNotNull { item ->
            when (item) {
                is WazeSnapshotFieldSource -> item
                is Map<*, *> -> MapFieldSource(item as Map<String, Any?>)
                else -> null
            }
        }
    }
}

/**
 * Pure-JVM parser for upstream ShindouAris/morphe-patches IWazeModData & WYN snapshots.
 * Mirrors HudTurnCodec, HudLaneCodec, and HudAlertCodec integer mappings accurately.
 */
object WazeModBundleParser {
    const val WYN_MAX_ALERTS = 6
    const val WAZE_MOD_MAX_ALERTS = 6

    // Upstream HudLaneCodec direction bitmask constants
    const val LANE_STRAIGHT = 1
    const val LANE_SLIGHT_LEFT = 1 shl 1
    const val LANE_LEFT = 1 shl 2
    const val LANE_SHARP_LEFT = 1 shl 3
    const val LANE_SLIGHT_RIGHT = 1 shl 4
    const val LANE_RIGHT = 1 shl 5
    const val LANE_SHARP_RIGHT = 1 shl 6
    const val LANE_U_TURN = 1 shl 7

    fun parseAndroidBundle(
        bundle: Bundle,
        sourcePackage: String,
        receivedAtEpochMs: Long = System.currentTimeMillis()
    ): WazeRadarTelemetrySnapshot =
        parse(AndroidBundleFieldSource(bundle), sourcePackage, receivedAtEpochMs)

    fun parse(
        fields: WazeSnapshotFieldSource,
        sourcePackage: String,
        receivedAtEpochMs: Long = System.currentTimeMillis()
    ): WazeRadarTelemetrySnapshot {
        val isWyn = WazeModSourceDetector.isWynPackage(sourcePackage)
        val source = when {
            isWyn -> NavSource.WYN
            sourcePackage == "com.waze" -> NavSource.WAZE
            else -> NavSource.WAZE_MOD
        }

        val apiVersion = fields.getInt("api", 1)
        val navigating = if (isWyn) false else fields.getBoolean("navigating", false)
        val speedKmh = if (fields.containsKey("speed")) fields.getInt("speed", 0).coerceAtLeast(0) else null
        val speedLimitKmh = fields.getInt("speed_limit", 0).takeIf { it >= 10 }
        val speedMinKmh = fields.getInt("speed_min", 0).takeIf { it >= 10 }
        val overspeed = fields.getBoolean("overspeed", false)
        val currentStreet = fields.getString("current_street").orEmpty().trim()
        val backgroundAllowed = fields.getBoolean("background_allowed", false)

        val avgZone = if (!isWyn && fields.getBoolean("avg_zone", false)) {
            AverageSpeedZoneInfo(
                remainingMeters = fields.getInt("avg_remaining_m", 0).coerceAtLeast(0),
                recommendedSpeedKmh = fields.getInt("avg_recommended_speed", speedLimitKmh ?: 0).coerceAtLeast(0),
                progressPercent = fields.getInt("avg_percent", 0).coerceIn(0, 100)
            )
        } else {
            null
        }

        val maxAlerts = if (isWyn) WYN_MAX_ALERTS else WAZE_MOD_MAX_ALERTS
        val alerts = parseAlerts(
            items = fields.getBundleList("alerts"),
            source = source,
            sourcePackage = sourcePackage,
            currentStreet = currentStreet,
            fallbackLimitKmh = speedLimitKmh,
            maxCount = maxAlerts,
            timestampMs = receivedAtEpochMs
        )

        val navFrame = if (navigating) {
            val turnCode = fields.getInt("turn", 0)
            val thenTurnCode = fields.getInt("then_turn", 0)
            val roundaboutExit = fields.getInt("roundabout_exit", 0)
            val turnDistanceM = if (fields.containsKey("turn_distance_m")) {
                fields.getInt("turn_distance_m", 0).coerceAtLeast(0)
            } else null
            val nextStreet = fields.getString("next_street").orEmpty().trim().ifBlank { currentStreet }
            val etaClock = fields.getString("eta_clock")?.trim()?.takeIf { it.isNotEmpty() }
            val etaMinutes = if (fields.containsKey("eta_minutes")) {
                fields.getInt("eta_minutes", -1).takeIf { it >= 0 }
            } else null
            val remainingM = if (fields.containsKey("remaining_m")) {
                fields.getInt("remaining_m", -1).takeIf { it >= 0 }
            } else null
            val lanes = parseLanes(fields.getBundleList("lanes"))
            val maneuver = decodeTurnCode(turnCode, roundaboutExit)
            val nextManeuver = thenTurnCode.takeIf { it > 0 }?.let { decodeTurnCode(it, 0) }

            NavigationFrame(
                source = source,
                sourcePackage = sourcePackage,
                maneuver = maneuver,
                maneuverConfidence = 0.99f,
                distanceMeters = turnDistanceM,
                distanceDisplay = turnDistanceM?.let(::formatDist),
                streetName = nextStreet,
                instructionText = if (nextStreet.isNotBlank()) "Rẽ vào $nextStreet" else maneuver.name,
                etaClockText = etaClock,
                remainingMinutes = etaMinutes,
                remainingDistanceMeters = remainingM,
                laneGuidance = lanes,
                isRerouting = false,
                isArrived = maneuver == ManeuverType.DESTINATION_ARRIVED,
                speedLimitKmh = speedLimitKmh,
                nextManeuver = nextManeuver,
                timestampMs = receivedAtEpochMs
            )
        } else {
            null
        }

        return WazeRadarTelemetrySnapshot(
            source = source,
            sourcePackage = sourcePackage,
            apiVersion = apiVersion,
            timestampMs = receivedAtEpochMs,
            navigating = navigating,
            speedKmh = speedKmh,
            speedLimitKmh = speedLimitKmh,
            speedMinKmh = speedMinKmh,
            overspeed = overspeed,
            currentStreet = currentStreet,
            averageSpeedZone = avgZone,
            navigationFrame = navFrame,
            alerts = alerts,
            backgroundAllowed = backgroundAllowed
        )
    }

    /** Exact mapping from upstream HLP/1 HudTurnCodec codes to 24 ManeuverType values. */
    fun decodeTurnCode(turnCode: Int, roundaboutExit: Int = 0): ManeuverType = when (turnCode) {
        1 -> ManeuverType.STRAIGHT
        2 -> ManeuverType.TURN_LEFT
        3 -> ManeuverType.TURN_RIGHT
        4 -> ManeuverType.SLIGHT_LEFT
        5 -> ManeuverType.SLIGHT_RIGHT
        6 -> ManeuverType.SHARP_LEFT
        7 -> ManeuverType.SHARP_RIGHT
        8 -> ManeuverType.U_TURN_LEFT
        10, 11, 12, 19, 20 -> when (roundaboutExit) {
            1 -> ManeuverType.ROUNDABOUT_EXIT_1
            2 -> ManeuverType.ROUNDABOUT_EXIT_2
            3 -> ManeuverType.ROUNDABOUT_EXIT_3
            4 -> ManeuverType.ROUNDABOUT_EXIT_4
            5 -> ManeuverType.ROUNDABOUT_EXIT_5
            else -> ManeuverType.ROUNDABOUT_GENERIC
        }
        13 -> ManeuverType.FORK_LEFT
        14 -> ManeuverType.FORK_RIGHT
        15 -> ManeuverType.RAMP_LEFT
        16 -> ManeuverType.RAMP_RIGHT
        17 -> ManeuverType.DESTINATION_ARRIVED
        else -> ManeuverType.UNKNOWN
    }

    fun parseLanes(items: List<WazeSnapshotFieldSource>): List<LaneHint> = items.mapNotNull { lane ->
        val dirMask = lane.getInt("directions", 0)
        if (dirMask == 0) return@mapNotNull null
        val recMask = lane.getInt("recommended", 0)
        val allowed = decodeLaneMask(dirMask)
        if (allowed.isEmpty()) null else LaneHint(allowedDirections = allowed, isRecommended = recMask != 0)
    }

    fun decodeLaneMask(mask: Int): Set<ManeuverType> {
        val out = linkedSetOf<ManeuverType>()
        if ((mask and LANE_STRAIGHT) != 0) out.add(ManeuverType.STRAIGHT)
        if ((mask and LANE_SLIGHT_LEFT) != 0) out.add(ManeuverType.SLIGHT_LEFT)
        if ((mask and LANE_LEFT) != 0) out.add(ManeuverType.TURN_LEFT)
        if ((mask and LANE_SHARP_LEFT) != 0) out.add(ManeuverType.SHARP_LEFT)
        if ((mask and LANE_SLIGHT_RIGHT) != 0) out.add(ManeuverType.SLIGHT_RIGHT)
        if ((mask and LANE_RIGHT) != 0) out.add(ManeuverType.TURN_RIGHT)
        if ((mask and LANE_SHARP_RIGHT) != 0) out.add(ManeuverType.SHARP_RIGHT)
        if ((mask and LANE_U_TURN) != 0) out.add(ManeuverType.U_TURN_LEFT)
        return out
    }

    private fun parseAlerts(
        items: List<WazeSnapshotFieldSource>,
        source: NavSource,
        sourcePackage: String,
        currentStreet: String,
        fallbackLimitKmh: Int?,
        maxCount: Int,
        timestampMs: Long
    ): List<HazardAlert> {
        return items.mapNotNull { item ->
            val typeCode = item.getInt("type", 0)
            val distM = item.getInt("distance_m", -1)
            if (typeCode <= 0 || distM < 0) return@mapNotNull null
            val value = item.getInt("value", 0)
            val jamSeverity = item.getInt("jam_severity", 0)
            val jamDelayMin = item.getInt("jam_delay_min", 0)

            val (hazardType, emoji, titleVi, isCriticalDefault) = decodeAlertType(typeCode, distM)
            val limitKmh = if (value in 10..160) value else fallbackLimitKmh
            val extraJam = if (hazardType == HazardType.HEAVY_TRAFFIC && jamDelayMin > 0) " (+${jamDelayMin}ph)" else ""
            val contextLabel = if (currentStreet.isNotBlank()) currentStreet else "Waze Radar"
            val id = "${source.name}_${hazardType.name}_${typeCode}_${contextLabel.lowercase(Locale.US).take(20)}"

            HazardAlert(
                id = id,
                source = source,
                sourcePackage = sourcePackage,
                type = hazardType,
                distanceMeters = distM,
                streetOrContext = contextLabel,
                rawText = "$titleVi ${distM}m$extraJam (severity=$jamSeverity)",
                speedLimitKmh = if (hazardType in setOf(
                        HazardType.SPEED_CAMERA,
                        HazardType.RED_LIGHT_CAMERA,
                        HazardType.OVERSPEED_LIMIT
                    )
                ) limitKmh else null,
                emoji = emoji,
                shortTitleVi = "$titleVi$extraJam",
                isCritical = isCriticalDefault || (hazardType == HazardType.HEAVY_TRAFFIC && jamSeverity >= 3 && distM <= 350),
                timestampMs = timestampMs
            )
        }.sortedBy { it.distanceMeters ?: Int.MAX_VALUE }
            .take(maxCount)
    }

    private data class AlertMapping(
        val type: HazardType,
        val emoji: String,
        val titleVi: String,
        val isCritical: Boolean
    )

    private fun decodeAlertType(code: Int, distM: Int): AlertMapping = when (code) {
        1 -> AlertMapping(HazardType.POLICE_TRAP, "🚓", "CẢNH SÁT", true)
        2, 40, 41, 42, 43, 44, 45, 46 -> AlertMapping(HazardType.SPEED_CAMERA, "📸", "CAM TỐC ĐỘ", true)
        3, 75 -> AlertMapping(HazardType.RED_LIGHT_CAMERA, "🚦", "PHẠT NGUỘI", true)
        5 -> AlertMapping(HazardType.ACCIDENT, "💥", "TAI NẠN", true)
        6 -> AlertMapping(HazardType.HEAVY_TRAFFIC, "🚗", "KẸT XE", distM <= 300)
        8 -> AlertMapping(HazardType.OVERSPEED_LIMIT, "🚨", "GIẢM TỐC ĐỘ", true)
        11, 12 -> AlertMapping(HazardType.RAILROAD_OR_TOLL, "🚧", if (code == 11) "ĐƯỜNG SẮT" else "TRẠM THU PHÍ", false)
        13 -> AlertMapping(HazardType.STOPPED_VEHICLE, "🚙", "XE DỪNG", distM <= 400)
        7, 14, 15, 16, 17, 18, 47, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64 ->
            AlertMapping(HazardType.POTHOLE_ROAD_HAZARD, "⚠️", decodeRoadHazardLabel(code), true)
        else -> AlertMapping(HazardType.UNKNOWN_HAZARD, "⚠️", "CẢNH BÁO", distM <= 300)
    }

    private fun decodeRoadHazardLabel(code: Int): String = when (code) {
        7 -> "ĐƯỜNG ĐÓNG"
        14 -> "CÔNG TRƯỜNG"
        15 -> "Ổ GÀ"
        17 -> "LÀN BỊ CHẶN"
        48 -> "VẬT CẢN"
        50 -> "NGẬP NƯỚC"
        56 -> "GỜ GIẢM TỐC"
        57 -> "KHU TRƯỜNG HỌC"
        else -> "NGUY HIỂM"
    }

    private fun formatDist(meters: Int): String =
        if (meters >= 1000) String.format(Locale("vi", "VN"), "%.1f km", meters / 1000f)
        else "$meters m"
}
