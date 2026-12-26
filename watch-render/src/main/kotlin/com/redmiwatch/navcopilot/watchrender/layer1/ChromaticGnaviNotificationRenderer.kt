package com.redmiwatch.navcopilot.watchrender.layer1

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode

/**
 * Layer 1 Chromatic Gnavi x Waze Mod notification card renderer for 100% Stock Mi Fitness (<0.2s).
 * Automatically delegates to TacticalUnicodeMapRenderer for MONO_TACTICAL_ASCII, GEMINI_ANSWER,
 * or when color block emojis are disabled by GlyphFallbackCalibrator.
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
        val title = when (snapshot.scenario) {
            WatchCardScenario.WAZE_HAZARD_PREEMPT -> snapshot.wazeHazard?.let { hz ->
                "🚨${hazardEmoji(hz.type)} ${hz.titleVi} • ${monoRenderer.formatDistance(hz.distanceMeters)}"
            } ?: "$arrow $dist • $turnLabel"
            WatchCardScenario.OVERSPEED_WARNING -> "🚨⚠️ QUÁ TỐC ĐỘ! ${snapshot.currentSpeedKmh}/${snapshot.speedLimitKmh ?: 50}"
            else -> "$arrow $dist • $turnLabel"
        }

        val lines = mutableListOf<String>()

        // Tier 1: Street pill + source mode badge
        val street = monoRenderer.abbreviateVnStreet(snapshot.primaryStreetName).ifBlank { "Đang dẫn đường" }
        lines += "🛣️ [${snapshot.sourceMode.shortBadge}] $street"

        // Tier 2: Waze Mod slide-down hazard ribbon or average speed zone
        val hazardRibbon = buildWazeRibbon(snapshot)
        if (hazardRibbon != null) {
            lines += hazardRibbon
        } else {
            snapshot.averageSpeedZone?.let { avg ->
                lines += "🟨AVG ${avg.recommendedSpeedKmh}km/h • ${monoRenderer.formatDistance(avg.remainingMeters)} (${avg.progressPercent}%)"
            }
        }

        // Tier 3: 3x5 chromatic mini-map grid (with orientation compensation)
        lines += rotateChromaticGrid(buildChromaticMiniMapGrid(snapshot), snapshot.watchDisplayRotation)

        // Tier 4: Speed limit circle + live speed bubble
        lines += formatChromaticSpeedLine(snapshot)

        // Tier 5: Gnavi 3-column footer
        lines += "🟢${snapshot.remainingMinutesLabel} │ ${snapshot.remainingDistanceLabel} │ ${snapshot.etaText}"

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
        val title = if (hazardRibbon != null) {
            "🚨 ${snapshot.wazeHazard?.titleVi ?: "RADAR"} • ${monoRenderer.formatDistance(snapshot.wazeHazard?.distanceMeters ?: 0)}"
        } else {
            "🟢 RADAR TỰ DO • ${snapshot.currentSpeedKmh}km/h"
        }

        val lines = mutableListOf<String>()
        lines += "🛣️ ${monoRenderer.abbreviateVnStreet(snapshot.primaryStreetName).ifBlank { "Đang quét đường" }}"
        if (hazardRibbon != null) {
            lines += hazardRibbon
        } else {
            lines += "🟩 Đường thoáng • Không có cảnh báo"
        }
        snapshot.averageSpeedZone?.let { avg ->
            lines += "🟨AVG ${avg.recommendedSpeedKmh}km/h • ${monoRenderer.formatDistance(avg.remainingMeters)} (${avg.progressPercent}%)"
        }
        lines += formatChromaticSpeedLine(snapshot)
        lines += "🟢RADAR │ ${snapshot.gpsTimeText} │ ${snapshot.watchDisplayRotation.degrees}°"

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
        val lines = listOf(
            "🛣️ [GPS] Tốc độ thủ công",
            formatChromaticSpeedLine(snapshot),
            "⬛⬛🔵⬛⬛",
            "🟢${snapshot.gpsTimeText} │ Giới hạn ${snapshot.speedLimitKmh ?: 50}"
        ).take(profile.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, profile), profile.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine("🔵 ${snapshot.currentSpeedKmh} km/h • GPS", 330),
            bodyLines = lines,
            scenario = WatchCardScenario.MANUAL_SPEEDO,
            priority = snapshot.priority
        )
    }

    private fun renderArrivalCard(snapshot: TacticalNavSnapshot, profile: WatchFontProfile): RenderedWatchTextCard {
        val lines = listOf(
            "🛣️ ${monoRenderer.abbreviateVnStreet(snapshot.primaryStreetName).ifBlank { "Điểm đến" }}",
            "🟩🟩🟩🟩🟩",
            "🟢 Đã hoàn tất chuyến đi (${snapshot.etaText})",
            "⬛ Tự ngủ 0% pin sau 5s"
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

    private fun formatChromaticSpeedLine(snapshot: TacticalNavSnapshot): String {
        val limitBadge = snapshot.speedLimitKmh?.let { "⭕$it " }.orEmpty()
        val minBadge = snapshot.speedMinKmh?.let { " (min $it)" }.orEmpty()
        val isOver = snapshot.speedLimitKmh != null && snapshot.currentSpeedKmh > snapshot.speedLimitKmh!!
        val speedBubble = if (isOver) "🟥${snapshot.currentSpeedKmh}km/h!" else "🔵${snapshot.currentSpeedKmh}km/h"
        return "$limitBadge$speedBubble$minBadge"
    }

    private fun buildWazeRibbon(s: TacticalNavSnapshot): String? {
        s.wazeHazard?.let { hz ->
            val badge = when (hz.type) {
                HazardType.SPEED_CAMERA, HazardType.RED_LIGHT_CAMERA ->
                    "🟥📸 CAM ${hz.speedLimitKmh ?: ""}".trim()
                HazardType.POLICE_TRAP -> "🟥🚓 CẢNH SÁT"
                HazardType.OVERSPEED_LIMIT -> "🟥⚠️ QUÁ TỐC ĐỘ"
                HazardType.ACCIDENT -> "🟧💥 TAI NẠN"
                HazardType.POTHOLE_ROAD_HAZARD -> "🟨⚠️ Ổ GÀ/VẬT CẢN"
                HazardType.STOPPED_VEHICLE -> "🟧🚙 XE DỪNG"
                HazardType.HEAVY_TRAFFIC -> {
                    val delay = if (hz.jamDelayMinutes > 0) " +${hz.jamDelayMinutes}p" else ""
                    "🟧🚗 KẸT XE$delay"
                }
                HazardType.RAILROAD_OR_TOLL -> "🟨🚧 TRẠM/ĐƯỜNG SẮT"
                HazardType.UNKNOWN_HAZARD -> "🟨⚠️ CẢNH BÁO"
            }
            return "$badge • ${monoRenderer.formatDistance(hz.distanceMeters)}"
        }
        if (s.scenario == WatchCardScenario.OVERSPEED_WARNING && s.speedLimitKmh != null) {
            return "🟥⚠️ QUÁ TỐC ĐỘ ${s.currentSpeedKmh}/${s.speedLimitKmh}"
        }
        return null
    }

    private fun buildChromaticMiniMapGrid(s: TacticalNavSnapshot): List<List<String>> {
        val hazardDot = if (s.wazeHazard != null) "🟥" else "🟨"
        return when (s.maneuver) {
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> listOf(
                listOf("⬛", hazardDot, "🟦", "🟦", "➡️"),
                listOf("⬛", "🟨", "🟦", "⬛", "⬛"),
                listOf("⬛", "⬛", "🔵", "⬛", "⬛")
            )
            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT -> listOf(
                listOf("⬅️", "🟦", "🟦", hazardDot, "⬛"),
                listOf("⬛", "⬛", "🟦", "🟨", "⬛"),
                listOf("⬛", "⬛", "🔵", "⬛", "⬛")
            )
            ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
            ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
            ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> listOf(
                listOf("⬛", "🟨", "🟦", "🟨", "⬛"),
                listOf("⬛", "🟦", "🟩", "🟦", "⬛"),
                listOf("⬛", "⬛", "🔵", "⬛", "⬛")
            )
            ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> listOf(
                listOf("⬛", "🟨", "⬛", "🟦", "↗️"),
                listOf("⬛", "⬛", "🟨", "🟦", "⬛"),
                listOf("⬛", "⬛", "🔵", "⬛", "⬛")
            )
            ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> listOf(
                listOf("↖️", "🟦", "⬛", "🟨", "⬛"),
                listOf("⬛", "🟦", "🟨", "⬛", "⬛"),
                listOf("⬛", "⬛", "🔵", "⬛", "⬛")
            )
            else -> listOf(
                listOf("⬛", "🟨", "🟦", hazardDot, "⬛"),
                listOf("⬛", "🟨", "🟦", "⬛", "⬛"),
                listOf("⬛", "⬛", "🔵", "⬛", "⬛")
            )
        }
    }

    /**
     * Applies Watch Orientation Vector Compensation to the chromatic mini-map grid:
     * 180° flips both axes; 90°/270° rotate directional arrows while keeping the grid compact (3 rows).
     */
    private fun rotateChromaticGrid(grid: List<List<String>>, rotation: WatchDisplayRotation): List<String> =
        when (rotation) {
            WatchDisplayRotation.DEG_0 -> grid.map { it.joinToString("") }
            WatchDisplayRotation.DEG_180 -> grid.reversed().map { row ->
                row.reversed().joinToString("") { monoRenderer.rotateArrowToken(it, rotation) }
            }
            WatchDisplayRotation.DEG_90, WatchDisplayRotation.DEG_270 -> grid.map { row ->
                row.joinToString("") { monoRenderer.rotateArrowToken(it, rotation) }
            }
        }

    private fun resolveGnaviTurnHeader(m: ManeuverType): Pair<String, String> = when (m) {
        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "➡️" to "Rẽ phải"
        ManeuverType.SLIGHT_RIGHT -> "↗️" to "Chếch phải"
        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "⬅️" to "Rẽ trái"
        ManeuverType.SLIGHT_LEFT -> "↖️" to "Chếch trái"
        ManeuverType.ROUNDABOUT_EXIT_1 -> "🔄" to "Vòng xuyến Ra 1"
        ManeuverType.ROUNDABOUT_EXIT_2 -> "🔄" to "Vòng xuyến Ra 2"
        ManeuverType.ROUNDABOUT_EXIT_3 -> "🔄" to "Vòng xuyến Ra 3"
        ManeuverType.ROUNDABOUT_EXIT_4 -> "🔄" to "Vòng xuyến Ra 4"
        ManeuverType.ROUNDABOUT_EXIT_5 -> "🔄" to "Vòng xuyến Ra 5"
        ManeuverType.ROUNDABOUT_GENERIC -> "🔄" to "Vòng xuyến"
        ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT -> "↗️" to "Tách nhánh phải"
        ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT -> "↖️" to "Tách nhánh trái"
        ManeuverType.MERGE_RIGHT -> "↗️" to "Nhập làn phải"
        ManeuverType.MERGE_LEFT -> "↖️" to "Nhập làn trái"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "↩️" to "Quay đầu"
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
