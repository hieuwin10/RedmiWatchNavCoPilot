package com.redmiwatch.navcopilot.watchrender.layer1

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSourceMode
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Layer 1 monochrome/ASCII tactical mini-map renderer for Redmi Watch 5 Lite.
 * Supports Watch Orientation Vector Compensation (0°/90°/180°/270°), all 3 runtime scenarios,
 * and average speed zone display.
 */
class TacticalUnicodeMapRenderer(
    private val glyphs: GlyphFallbackRegistry = GlyphFallbackRegistry(),
    private val lineCalc: WatchLineWrapCalculator = WatchLineWrapCalculator()
) {
    fun render(snapshot: TacticalNavSnapshot, profile: WatchFontProfile = WatchFontProfile()): RenderedWatchTextCard {
        return when (snapshot.scenario) {
            WatchCardScenario.WAZE_HAZARD_PREEMPT -> renderWazeHazardCard(snapshot, profile)
            WatchCardScenario.OVERSPEED_WARNING -> renderOverspeedCard(snapshot, profile)
            WatchCardScenario.FREE_DRIVE_RADAR -> renderFreeDriveRadarCard(snapshot, profile)
            WatchCardScenario.MANUAL_SPEEDO -> renderManualSpeedoCard(snapshot, profile)
            WatchCardScenario.GEMINI_ANSWER -> renderGeminiCard(snapshot, profile)
            WatchCardScenario.ARRIVAL -> renderArrivalCard(snapshot, profile)
            WatchCardScenario.STANDARD_MANEUVER,
            WatchCardScenario.ROUNDABOUT,
            WatchCardScenario.HIGHWAY_FORK -> renderManeuverCard(snapshot, profile)
        }
    }

    private fun renderManeuverCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val pad = glyphs.resolve("\u2800", p)
        val distLabel = formatDistance(s.distanceToTurnMeters)
        val dirArrow = rotateArrowToken(baseArrowToken(s.maneuver), s.watchDisplayRotation)
        val arrowResolved = glyphs.resolve(dirArrow, p)
        val title = when (s.maneuver) {
            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "$arrowResolved RẼ TRÁI • $distLabel"
            ManeuverType.SLIGHT_LEFT -> "$arrowResolved CHẾCH TRÁI • $distLabel"
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "$arrowResolved RẼ PHẢI • $distLabel"
            ManeuverType.SLIGHT_RIGHT -> "$arrowResolved CHẾCH PHẢI • $distLabel"
            ManeuverType.ROUNDABOUT_EXIT_1 -> "${glyphs.resolve("🔄", p)} VX • LỐI RA 1"
            ManeuverType.ROUNDABOUT_EXIT_2 -> "${glyphs.resolve("🔄", p)} VX • LỐI RA 2"
            ManeuverType.ROUNDABOUT_EXIT_3 -> "${glyphs.resolve("🔄", p)} VX • LỐI RA 3"
            ManeuverType.ROUNDABOUT_EXIT_4 -> "${glyphs.resolve("🔄", p)} VX • LỐI RA 4"
            ManeuverType.ROUNDABOUT_EXIT_5 -> "${glyphs.resolve("🔄", p)} VX • LỐI RA 5"
            ManeuverType.ROUNDABOUT_GENERIC -> "${glyphs.resolve("🔄", p)} VÒNG XUYẾN • $distLabel"
            ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT -> "$arrowResolved NHÁNH PHẢI • $distLabel"
            ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT -> "$arrowResolved NHÁNH TRÁI • $distLabel"
            ManeuverType.MERGE_LEFT -> "$arrowResolved NHẬP TRÁI • $distLabel"
            ManeuverType.MERGE_RIGHT -> "$arrowResolved NHẬP PHẢI • $distLabel"
            ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "${glyphs.resolve("↩️", p)} QUAY ĐẦU • $distLabel"
            ManeuverType.DESTINATION_ARRIVED -> "ĐÃ ĐẾN ĐÍCH!"
            ManeuverType.REROUTING -> "ĐANG TÍNH LẠI TUYẾN…"
            ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> "$arrowResolved ĐI THẲNG • $distLabel"
        }

        val lines = mutableListOf<String>()
        if (s.lanes.isNotEmpty()) {
            val sep = glyphs.resolve("│", p)
            val laneTokens = s.lanes.joinToString(sep) { slot ->
                if (!slot.isRecommended) glyphs.resolve("▫️", p)
                else glyphs.resolve(rotateArrowToken(baseArrowToken(slot.direction), s.watchDisplayRotation), p)
            }
            lines += "làn: [$laneTokens]"
        }

        lines += buildGeometryArt(s.maneuver, pad, p)
        lines += buildProgressBar(s.distanceToTurnMeters, s.milestoneReferenceMeters, p)

        s.averageSpeedZone?.let { avg ->
            lines += "AVG ${avg.recommendedSpeedKmh}km/h • ${formatDistance(avg.remainingMeters)} (${avg.progressPercent}%)"
        }

        val speedPart = formatSpeedText(s.currentSpeedKmh, s.speedLimitKmh, s.speedMinKmh)
        lines += "[${s.sourceMode.shortBadge}] $speedPart • ${s.etaText}"
        lines += abbreviateVnStreet(s.primaryStreetName).ifBlank { "Đang dẫn đường" }

        val fitted = lines.take(p.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, p), p.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine(glyphs.sanitizeCustomString(title, p), 330),
            bodyLines = fitted,
            scenario = s.scenario,
            priority = s.priority
        )
    }

    private fun renderFreeDriveRadarCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val hLine = glyphs.resolve("─", p).repeat(16)
        val lines = mutableListOf<String>()
        lines += "[RADAR] ${formatSpeedText(s.currentSpeedKmh, s.speedLimitKmh, s.speedMinKmh)}"
        s.wazeHazard?.let { hz ->
            lines += "${hazardIconAscii(hz.type)} ${hz.titleVi} • ${formatDistance(hz.distanceMeters)}"
        } ?: run {
            lines += "Khong co canh bao gan"
        }
        s.averageSpeedZone?.let { avg ->
            lines += "AVG ${avg.recommendedSpeedKmh}km/h • ${formatDistance(avg.remainingMeters)}"
        }
        lines += hLine
        lines += abbreviateVnStreet(s.primaryStreetName).ifBlank { "Radar tu do" }
        val fitted = lines.take(p.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, p), p.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine("[RADAR] ${s.currentSpeedKmh} km/h", 330),
            bodyLines = fitted,
            scenario = WatchCardScenario.FREE_DRIVE_RADAR,
            priority = s.priority
        )
    }

    private fun renderManualSpeedoCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val lines = listOf(
            "${glyphs.resolve("┏", p)}${glyphs.resolve("━", p).repeat(14)}${glyphs.resolve("┓", p)}",
            "${glyphs.resolve("┃", p)} ${formatSpeedText(s.currentSpeedKmh, s.speedLimitKmh, s.speedMinKmh)}",
            "${glyphs.resolve("┗", p)}${glyphs.resolve("━", p).repeat(14)}${glyphs.resolve("┛", p)}",
            "[GPS] Dong ho toc do",
            s.primaryStreetName.ifBlank { "Che do cho thu cong" }
        ).take(p.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, p), p.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine("[GPS] ${s.currentSpeedKmh} km/h", 330),
            bodyLines = lines,
            scenario = WatchCardScenario.MANUAL_SPEEDO,
            priority = s.priority
        )
    }

    private fun renderArrivalCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val lines = listOf(
            "${glyphs.resolve("┏", p)}${glyphs.resolve("━", p).repeat(14)}${glyphs.resolve("┓", p)}",
            "${glyphs.resolve("┃", p)} DA DEN DICH!",
            "${glyphs.resolve("┗", p)}${glyphs.resolve("━", p).repeat(14)}${glyphs.resolve("┛", p)}",
            abbreviateVnStreet(s.primaryStreetName).ifBlank { "Hoan tat lo trinh" },
            "Tu dong ngu 0% pin sau 5s"
        ).take(p.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, p), p.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine("DA DEN DICH • ${s.etaText}", 330),
            bodyLines = lines,
            scenario = WatchCardScenario.ARRIVAL,
            priority = s.priority
        )
    }

    private fun renderWazeHazardCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val hz = s.wazeHazard
        val titleText = hz?.titleVi ?: "CẢNH BÁO"
        val distM = hz?.distanceMeters ?: 0
        val limitKmh = hz?.speedLimitKmh ?: s.speedLimitKmh
        val icon = if (hz != null) hazardIconAscii(hz.type) else "!"
        val title = "! $icon $titleText ${formatDistance(distM)}"
        val limitText = limitKmh?.let { "GIỚI HẠN: $it km/h" } ?: "CHÚ Ý QUAN SÁT"
        val speedWarn = if (limitKmh != null && s.currentSpeedKmh > limitKmh) {
            "${s.currentSpeedKmh}/$limitKmh km/h (GIẢM GA!)"
        } else {
            "${formatSpeedText(s.currentSpeedKmh, limitKmh, s.speedMinKmh)} • An toàn"
        }
        val lines = mutableListOf(
            "${glyphs.resolve("┏", p)}${glyphs.resolve("━", p).repeat(16)}${glyphs.resolve("┓", p)}",
            "${glyphs.resolve("┃", p)} $limitText",
            "${glyphs.resolve("┗", p)}${glyphs.resolve("━", p).repeat(16)}${glyphs.resolve("┛", p)}",
            speedWarn,
            buildProgressBar(distM, 500, p)
        )
        if (hz != null && hz.jamSeverity > 0) {
            val delayPart = if (hz.jamDelayMinutes > 0) " +${hz.jamDelayMinutes}ph" else ""
            lines += "Kẹt xe mức ${hz.jamSeverity}/5$delayPart"
        }
        lines += glyphs.resolve("─", p).repeat(16)
        if (s.sourceMode != NavSourceMode.WAZE_FREE_DRIVE) {
            lines += "Tiếp: ${formatDistance(s.distanceToTurnMeters)} • ${abbreviateVnStreet(s.primaryStreetName)}"
        } else {
            lines += abbreviateVnStreet(s.primaryStreetName).ifBlank { "Radar Waze" }
        }

        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine(glyphs.sanitizeCustomString(title, p), 330),
            bodyLines = lines.take(p.maxBodyLines).map {
                lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, p), p.maxLineVirtualPx)
            },
            scenario = s.scenario,
            priority = DispatchPriority.PREEMPT_IMMEDIATE
        )
    }

    private fun renderOverspeedCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val limit = s.speedLimitKmh ?: 50
        val delta = (s.currentSpeedKmh - limit).coerceAtLeast(1)
        val lines = listOf(
            "${glyphs.resolve("┏", p)}${glyphs.resolve("━", p).repeat(16)}${glyphs.resolve("┓", p)}",
            "${glyphs.resolve("┃", p)} ${s.currentSpeedKmh} / $limit km/h",
            "${glyphs.resolve("┃", p)} VƯỢT +$delta km/h",
            "${glyphs.resolve("┗", p)}${glyphs.resolve("━", p).repeat(16)}${glyphs.resolve("┛", p)}",
            "${glyphs.resolve("█", p).repeat(6)} HẠ TỐC ĐỘ!",
            abbreviateVnStreet(s.primaryStreetName).ifBlank { "Đường hiện tại" },
            "Tiếp: ${formatDistance(s.distanceToTurnMeters)} • ${s.etaText}"
        ).take(p.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, p), p.maxLineVirtualPx)
        }

        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine("! QUÁ TỐC ĐỘ! GIẢM NGAY", 330),
            bodyLines = lines,
            scenario = s.scenario,
            priority = DispatchPriority.PREEMPT_IMMEDIATE
        )
    }

    private fun renderGeminiCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val g = s.geminiCard ?: return renderManeuverCard(s, p)
        val title = "GEMINI (${g.pageIndex}/${g.totalPages})"
        val lines = mutableListOf<String>()
        lines += lineCalc.fitSingleLine("\"${g.promptSummary}\"", p.maxLineVirtualPx)
        val answerBudget = if (g.extractedPoiName != null) 3 else 6
        lines += lineCalc.wrapParagraph(g.cleanAnswerText, p.maxLineVirtualPx, answerBudget)
        if (g.extractedPoiName != null) {
            lines += glyphs.resolve("─", p).repeat(16)
            lines += lineCalc.fitSingleLine(g.extractedPoiName!!, p.maxLineVirtualPx)
            g.extractedPoiDistance?.let {
                lines += lineCalc.fitSingleLine(it, p.maxLineVirtualPx)
            }
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine(title, 330),
            bodyLines = lines.take(p.maxBodyLines).map { glyphs.sanitizeCustomString(it, p) },
            scenario = s.scenario,
            priority = DispatchPriority.PREEMPT_IMMEDIATE
        )
    }

    private fun buildGeometryArt(m: ManeuverType, pad: String, p: WatchFontProfile): List<String> {
        val vHeavy = glyphs.resolve("┃", p)
        val hHeavy = glyphs.resolve("━", p)
        val vLight = glyphs.resolve("│", p)
        val hLight = glyphs.resolve("─", p)
        val cross = glyphs.resolve("┼", p)
        return when (m) {
            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT -> listOf(
                "$pad   $cross$hLight$hLight$hLight$cross",
                "$pad <$hHeavy$hHeavy$hHeavy${glyphs.resolve("┓", p)} $vLight",
                "$pad     $vHeavy $vLight"
            )
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> listOf(
                "$pad   $cross$hLight$hLight$hLight$cross",
                "$pad   $vLight ${glyphs.resolve("┏", p)}$hHeavy$hHeavy$hHeavy>",
                "$pad   $vLight $vHeavy"
            )
            ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
            ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
            ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> listOf(
                "$pad     ${glyphs.resolve("⬆️", p)} (Ra)",
                "$pad   ${glyphs.resolve("╭", p)}$hLight$hLight$hLight${glyphs.resolve("╮", p)}",
                "$pad  $hLight${glyphs.resolve("┤", p)} ● ${glyphs.resolve("├─", p)}",
                "$pad   ${glyphs.resolve("╰", p)}$hLight▲$hLight${glyphs.resolve("╯", p)}"
            )
            ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> listOf(
                "$pad   \\     /${glyphs.resolve("↗️", p)}",
                "$pad    \\   /$hHeavy$hHeavy",
                "$pad     \\ $vHeavy"
            )
            ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> listOf(
                "$pad ${glyphs.resolve("↖️", p)}\\     /",
                "$pad  $hHeavy$hHeavy\\   /",
                "$pad     $vHeavy /"
            )
            else -> listOf(
                "$pad     ▲",
                "$pad   $vLight $vHeavy $vLight",
                "$pad   $vLight $vHeavy $vLight"
            )
        }
    }

    private fun buildProgressBar(distanceM: Int, refM: Int, p: WatchFontProfile): String {
        if (distanceM <= 50) {
            val full = glyphs.resolve("█", p).repeat(6)
            return "$full RẼ NGAY!"
        }
        val filled = ((1f - (distanceM.toFloat() / refM.coerceAtLeast(100)).coerceIn(0f, 1f)) * 6)
            .roundToInt().coerceIn(1, 5)
        val bar = glyphs.resolve("▓", p).repeat(filled) + glyphs.resolve("░", p).repeat(6 - filled)
        return "$bar ${formatDistance(distanceM)}"
    }

    private fun baseArrowToken(m: ManeuverType): String = when (m) {
        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "⬅️"
        ManeuverType.SLIGHT_LEFT, ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> "↖️"
        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "➡️"
        ManeuverType.SLIGHT_RIGHT, ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> "↗️"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "↩️"
        else -> "⬆️"
    }

    /** Watch Orientation Vector Compensation for 0° / 90° / 180° / 270° wrist angles. */
    fun rotateArrowToken(token: String, rotation: WatchDisplayRotation): String {
        if (rotation == WatchDisplayRotation.DEG_0) return token
        val steps8 = when (rotation) {
            WatchDisplayRotation.DEG_0 -> 0
            WatchDisplayRotation.DEG_90 -> 2
            WatchDisplayRotation.DEG_180 -> 4
            WatchDisplayRotation.DEG_270 -> 6
        }
        val emojiRing = listOf("⬆️", "↗️", "➡️", "↘️", "⬇️", "↙️", "⬅️", "↖️")
        val emojiIdx = emojiRing.indexOf(token)
        if (emojiIdx >= 0) return emojiRing[(emojiIdx + steps8) % emojiRing.size]

        val unicodeRing = listOf("↑", "↗", "→", "↘", "↓", "↙", "←", "↖")
        val unicodeIdx = unicodeRing.indexOf(token)
        if (unicodeIdx >= 0) return unicodeRing[(unicodeIdx + steps8) % unicodeRing.size]

        val steps4 = steps8 / 2
        val cornerRing = listOf("↱", "↴", "↲", "↰")
        val cornerIdx = cornerRing.indexOf(token)
        if (cornerIdx >= 0) return cornerRing[(cornerIdx + steps4) % cornerRing.size]

        return token
    }

    private fun hazardIconAscii(type: HazardType): String = when (type) {
        HazardType.SPEED_CAMERA, HazardType.RED_LIGHT_CAMERA -> "[CAM]"
        HazardType.POLICE_TRAP -> "[CSGT]"
        HazardType.OVERSPEED_LIMIT -> "[TOC]"
        HazardType.ACCIDENT -> "[TN]"
        HazardType.POTHOLE_ROAD_HAZARD -> "[HG]"
        HazardType.STOPPED_VEHICLE -> "[XD]"
        HazardType.HEAVY_TRAFFIC -> "[KET]"
        HazardType.RAILROAD_OR_TOLL -> "[TRAM]"
        HazardType.UNKNOWN_HAZARD -> "[CB]"
    }

    fun abbreviateVnStreet(raw: String): String = raw.trim()
        .replace(Regex("(?i)^Đường\\s+"), "")
        .replace(Regex("(?i)^Đại\\s+lộ\\s+"), "ĐL ")
        .replace(Regex("(?i)Quốc\\s+lộ\\s+"), "QL")
        .replace(Regex("(?i)Cao\\s+tốc\\s+Thành\\s+phố\\s+Hồ\\s+Chí\\s+Minh"), "CT HCM")
        .replace(Regex("(?i)Cao\\s+tốc\\s+"), "CT ")
        .replace(Regex("(?i)Nguyễn\\s+Thị\\s+"), "Ng.Thị ")
        .replace(Regex("(?i)Nguyễn\\s+Văn\\s+"), "Ng.Văn ")
        .replace(Regex("(?i)Vòng\\s+xoay\\s+"), "VX ")

    private fun formatSpeedText(speedKmh: Int, limitKmh: Int?, minKmh: Int?): String {
        val lim = limitKmh?.let { "/$it" }.orEmpty()
        val min = minKmh?.let { " (min $it)" }.orEmpty()
        return "$speedKmh$lim km/h$min"
    }

    fun formatDistance(m: Int): String =
        if (m >= 1000) String.format(Locale.US, "%.1fkm", m / 1000f) else "${m}m"
}
