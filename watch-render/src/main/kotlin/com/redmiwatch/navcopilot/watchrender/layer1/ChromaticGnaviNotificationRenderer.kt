package com.redmiwatch.navcopilot.watchrender.layer1

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode

/**
 * Layer 1 clean minimal notification card renderer for 100% Stock Mi Fitness (<0.2s).
 * Emits crisp 3-4 line glanceable text cards with ZERO emoji square grids (no ⬛🟦🟨🟥🟩).
 * Delegates GEMINI_ANSWER and MONO_TACTICAL_ASCII (or disabled color-block profile) to monoRenderer.
 */
class ChromaticGnaviNotificationRenderer(
    private val glyphs: GlyphFallbackRegistry = GlyphFallbackRegistry(),
    private val lineCalc: WatchLineWrapCalculator = WatchLineWrapCalculator(),
    private val monoRenderer: TacticalUnicodeMapRenderer = TacticalUnicodeMapRenderer(glyphs, lineCalc)
) {
    fun render(snapshot: TacticalNavSnapshot, profile: WatchFontProfile = WatchFontProfile()): RenderedWatchTextCard {
        if (snapshot.colorMode == WatchMapColorMode.MONO_TACTICAL_ASCII ||
            snapshot.scenario == WatchCardScenario.GEMINI_ANSWER ||
            !profile.supportColorBlockEmojis
        ) {
            return monoRenderer.render(snapshot, profile)
        }

        return when (snapshot.scenario) {
            WatchCardScenario.FREE_DRIVE_RADAR -> renderFreeDriveRadarCard(snapshot, profile)
            WatchCardScenario.MANUAL_SPEEDO -> renderManualSpeedoCard(snapshot, profile)
            WatchCardScenario.ARRIVAL -> renderArrivalCard(snapshot, profile)
            else -> renderGnaviCard(snapshot, profile)
        }
    }

    private fun renderGnaviCard(snapshot: TacticalNavSnapshot, profile: WatchFontProfile): RenderedWatchTextCard {
        val dist = monoRenderer.formatDistance(snapshot.distanceToTurnMeters)
        val (baseArrow, turnLabel) = resolveGnaviTurnHeader(snapshot.maneuver)
        val arrow = monoRenderer.rotateArrowToken(baseArrow, snapshot.watchDisplayRotation)
        val limit = snapshot.speedLimitKmh ?: 50
        val title = when (snapshot.scenario) {
            WatchCardScenario.WAZE_HAZARD_PREEMPT -> snapshot.wazeHazard?.let { hz ->
                "🚨${hazardEmoji(hz.type)} ${hz.titleVi} • ${monoRenderer.formatDistance(hz.distanceMeters)}"
            } ?: "$arrow $dist • $turnLabel"
            WatchCardScenario.OVERSPEED_WARNING -> "🚨 QUÁ TỐC ĐỘ! ${snapshot.currentSpeedKmh}/$limit km/h"
            else -> "$arrow $dist • $turnLabel"
        }

        val lines = mutableListOf<String>()

        // Line 1: Clean source badge + street name
        val street = monoRenderer.abbreviateVnStreet(snapshot.primaryStreetName).ifBlank { "Đang dẫn đường" }
        lines += "[${snapshot.sourceMode.shortBadge}] $street"

        // Line 2 (optional): Waze hazard or average speed zone ribbon without square blocks
        val hazardRibbon = buildWazeRibbon(snapshot)
        if (hazardRibbon != null) {
            lines += hazardRibbon
        } else {
            snapshot.averageSpeedZone?.let { avg ->
                lines += "AVG ${avg.recommendedSpeedKmh} km/h • ${monoRenderer.formatDistance(avg.remainingMeters)} (${avg.progressPercent}%)"
            }
        }

        // Line 3: Compact speed + ETA telemetry
        val isOver = snapshot.currentSpeedKmh > limit
        val minSuffix = snapshot.speedMinKmh?.let { " (min $it)" }.orEmpty()
        val speedPart = "${snapshot.currentSpeedKmh}/$limit km/h${if (isOver) "!" else ""}$minSuffix"
        val telemetryLine = "$speedPart • ${snapshot.remainingMinutesLabel} • ${snapshot.etaText}"
        val distLabel = snapshot.remainingDistanceLabel.trim()
        val withDist = if (distLabel.isNotBlank() && distLabel != "-- km") {
            "$telemetryLine • $distLabel"
        } else {
            telemetryLine
        }
        if (lineCalc.measureVirtualPx(withDist) <= profile.maxLineVirtualPx) {
            lines += withDist
        } else {
            lines += telemetryLine
            if (distLabel.isNotBlank() && distLabel != "-- km") {
                lines += "Còn lại: $distLabel"
            }
        }

        val fitted = lines.take(profile.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, profile), profile.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine(glyphs.sanitizeCustomString(title, profile), 330),
            bodyLines = fitted,
            scenario = snapshot.scenario,
            priority = if (snapshot.scenario == WatchCardScenario.WAZE_HAZARD_PREEMPT ||
                snapshot.scenario == WatchCardScenario.OVERSPEED_WARNING
            ) DispatchPriority.PREEMPT_IMMEDIATE else snapshot.priority
        )
    }

    private fun renderFreeDriveRadarCard(snapshot: TacticalNavSnapshot, profile: WatchFontProfile): RenderedWatchTextCard {
        val hazardRibbon = buildWazeRibbon(snapshot)
        val limit = snapshot.speedLimitKmh ?: 50
        val title = if (hazardRibbon != null) {
            "🚨 ${snapshot.wazeHazard?.titleVi ?: "RADAR"} • ${monoRenderer.formatDistance(snapshot.wazeHazard?.distanceMeters ?: 0)}"
        } else {
            "RADAR TỰ DO • ${snapshot.currentSpeedKmh} km/h"
        }

        val lines = mutableListOf<String>()
        lines += monoRenderer.abbreviateVnStreet(snapshot.primaryStreetName).ifBlank { "Đang quét đường" }
        lines += hazardRibbon ?: "Đường thoáng • Không có cảnh báo"
        snapshot.averageSpeedZone?.let { avg ->
            lines += "AVG ${avg.recommendedSpeedKmh} km/h • ${monoRenderer.formatDistance(avg.remainingMeters)} (${avg.progressPercent}%)"
        }
        val isOver = snapshot.currentSpeedKmh > limit
        lines += "${snapshot.currentSpeedKmh}/$limit km/h${if (isOver) "!" else ""} • ${snapshot.gpsTimeText} • ${snapshot.watchDisplayRotation.degrees}°"

        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine(glyphs.sanitizeCustomString(title, profile), 330),
            bodyLines = lines.take(profile.maxBodyLines).map {
                lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, profile), profile.maxLineVirtualPx)
            },
            scenario = WatchCardScenario.FREE_DRIVE_RADAR,
            priority = snapshot.priority
        )
    }

    private fun renderManualSpeedoCard(snapshot: TacticalNavSnapshot, profile: WatchFontProfile): RenderedWatchTextCard {
        val limit = snapshot.speedLimitKmh ?: 50
        val isOver = snapshot.currentSpeedKmh > limit
        val lines = listOf(
            "[GPS] Tốc độ thủ công",
            "${snapshot.currentSpeedKmh}/$limit km/h${if (isOver) "!" else ""} • GPS",
            "${snapshot.gpsTimeText} • Giới hạn $limit km/h"
        ).take(profile.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, profile), profile.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine("${snapshot.currentSpeedKmh}/$limit km/h • GPS", 330),
            bodyLines = lines,
            scenario = WatchCardScenario.MANUAL_SPEEDO,
            priority = snapshot.priority
        )
    }

    private fun renderArrivalCard(snapshot: TacticalNavSnapshot, profile: WatchFontProfile): RenderedWatchTextCard {
        val lines = listOf(
            monoRenderer.abbreviateVnStreet(snapshot.primaryStreetName).ifBlank { "Điểm đến" },
            "Đã hoàn tất chuyến đi (${snapshot.etaText})",
            "Tự ngủ 0% pin sau 5s"
        ).take(profile.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, profile), profile.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine("🏁 ĐÃ ĐẾN ĐÍCH!", 330),
            bodyLines = lines,
            scenario = WatchCardScenario.ARRIVAL,
            priority = snapshot.priority
        )
    }

    private fun buildWazeRibbon(s: TacticalNavSnapshot): String? {
        s.wazeHazard?.let { hz ->
            val badge = when (hz.type) {
                HazardType.SPEED_CAMERA, HazardType.RED_LIGHT_CAMERA ->
                    "📸 Cam ${hz.speedLimitKmh ?: ""}".trim()
                HazardType.POLICE_TRAP -> "🚓 Cảnh sát"
                HazardType.OVERSPEED_LIMIT -> "⚠️ Quá tốc độ"
                HazardType.ACCIDENT -> "💥 Tai nạn"
                HazardType.POTHOLE_ROAD_HAZARD -> "⚠️ Ổ gà/Vật cản"
                HazardType.STOPPED_VEHICLE -> "🚙 Xe dừng"
                HazardType.HEAVY_TRAFFIC -> {
                    val delay = if (hz.jamDelayMinutes > 0) " +${hz.jamDelayMinutes}p" else ""
                    "🚗 Kẹt xe$delay"
                }
                HazardType.RAILROAD_OR_TOLL -> "🚧 Trạm/Đường sắt"
                HazardType.UNKNOWN_HAZARD -> "⚠️ Cảnh báo"
            }
            return "$badge • ${monoRenderer.formatDistance(hz.distanceMeters)}"
        }
        if (s.scenario == WatchCardScenario.OVERSPEED_WARNING && s.speedLimitKmh != null) {
            return "⚠️ Quá tốc độ ${s.currentSpeedKmh}/${s.speedLimitKmh} km/h"
        }
        return null
    }

    private fun resolveGnaviTurnHeader(m: ManeuverType): Pair<String, String> = when (m) {
        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "↱" to "Rẽ phải"
        ManeuverType.SLIGHT_RIGHT -> "↗" to "Chếch phải"
        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "↰" to "Rẽ trái"
        ManeuverType.SLIGHT_LEFT -> "↖" to "Chếch trái"
        ManeuverType.ROUNDABOUT_EXIT_1 -> "🔄" to "Vòng xuyến Ra 1"
        ManeuverType.ROUNDABOUT_EXIT_2 -> "🔄" to "Vòng xuyến Ra 2"
        ManeuverType.ROUNDABOUT_EXIT_3 -> "🔄" to "Vòng xuyến Ra 3"
        ManeuverType.ROUNDABOUT_EXIT_4 -> "🔄" to "Vòng xuyến Ra 4"
        ManeuverType.ROUNDABOUT_EXIT_5 -> "🔄" to "Vòng xuyến Ra 5"
        ManeuverType.ROUNDABOUT_GENERIC -> "🔄" to "Vòng xuyến"
        ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT -> "↗" to "Tách nhánh phải"
        ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT -> "↖" to "Tách nhánh trái"
        ManeuverType.MERGE_RIGHT -> "↗" to "Nhập làn phải"
        ManeuverType.MERGE_LEFT -> "↖" to "Nhập làn trái"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "↩" to "Quay đầu"
        ManeuverType.DESTINATION_ARRIVED -> "🏁" to "Đã đến đích"
        ManeuverType.REROUTING -> "🔄" to "Tính lại tuyến"
        ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> "⬆️" to "Đi thẳng"
    }

    private fun hazardEmoji(type: HazardType): String = when (type) {
        HazardType.SPEED_CAMERA, HazardType.RED_LIGHT_CAMERA -> "📸"
        HazardType.POLICE_TRAP -> "🚓"
        HazardType.OVERSPEED_LIMIT -> "🚨"
        HazardType.ACCIDENT -> "💥"
        HazardType.POTHOLE_ROAD_HAZARD -> "⚠️"
        HazardType.STOPPED_VEHICLE -> "🚙"
        HazardType.HEAVY_TRAFFIC -> "🚗"
        HazardType.RAILROAD_OR_TOLL -> "🚧"
        HazardType.UNKNOWN_HAZARD -> "⚠️"
    }
}
