package com.redmiwatch.navcopilot.bridge.waze

import com.redmiwatch.navcopilot.bridge.gmaps.GoogleMapsParser
import com.redmiwatch.navcopilot.core.model.HazardAlert
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot
import java.util.Locale

sealed class WazeParseOutput {
    data class Hazard(val alert: HazardAlert) : WazeParseOutput()
    data class Navigation(val frame: NavigationFrame) : WazeParseOutput()
    data class SpeedLimitOnly(val limitKmh: Int) : WazeParseOutput()
}

/**
 * Fallback notification parser for Waze / Waze Mod when AIDL Data API is unavailable.
 * Always checks high-priority hazards BEFORE turn-by-turn guidance.
 */
class WazeParser(
    private val gmapsParser: GoogleMapsParser = GoogleMapsParser()
) {
    fun parse(snapshot: NotificationSnapshot): WazeParseOutput? {
        val source = if (snapshot.packageName == "com.waze") NavSource.WAZE else NavSource.WAZE_MOD
        val combinedText = listOfNotNull(
            snapshot.titleBig,
            snapshot.title,
            snapshot.bigText,
            snapshot.text,
            snapshot.subText,
            snapshot.infoText
        ).plus(snapshot.remoteViewTexts)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" • ")

        if (combinedText.isBlank()) return null

        val speedLimit = SPEED_LIMIT_RE.find(combinedText)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 10..160 }
        val distanceM = gmapsParser.parseDistanceMeters(combinedText)

        // 1. Check hazards FIRST
        val hazardRule = HAZARD_RULES.firstOrNull { it.regex.containsMatchIn(combinedText) }
        if (hazardRule != null) {
            val streetCtx = extractStreetContext(snapshot)
            val id = "${hazardRule.type.name}|${streetCtx.lowercase(Locale.US).take(24)}"
            val isCritical = hazardRule.criticalDefault ||
                (hazardRule.type == HazardType.STOPPED_VEHICLE && (distanceM ?: 999) <= 400) ||
                (hazardRule.type == HazardType.HEAVY_TRAFFIC && (distanceM ?: 999) < 300)
            return WazeParseOutput.Hazard(
                HazardAlert(
                    id = id,
                    source = source,
                    sourcePackage = snapshot.packageName,
                    type = hazardRule.type,
                    distanceMeters = distanceM,
                    streetOrContext = streetCtx,
                    rawText = combinedText.take(180),
                    speedLimitKmh = speedLimit,
                    emoji = hazardRule.emoji,
                    shortTitleVi = hazardRule.shortTitleVi,
                    isCritical = isCritical,
                    timestampMs = snapshot.postTimeMs
                )
            )
        }

        // 2. Turn-by-turn navigation fallback
        val navFrame = gmapsParser.parse(snapshot)
        if (navFrame != null) {
            return WazeParseOutput.Navigation(
                navFrame.copy(
                    source = source,
                    sourcePackage = snapshot.packageName,
                    speedLimitKmh = speedLimit ?: navFrame.speedLimitKmh
                )
            )
        }

        // 3. Speed limit only
        if (speedLimit != null) {
            return WazeParseOutput.SpeedLimitOnly(speedLimit)
        }
        return null
    }

    private fun extractStreetContext(snapshot: NotificationSnapshot): String =
        snapshot.subText?.takeIf { it.isNotBlank() }
            ?: snapshot.text?.takeIf { it.isNotBlank() && it.length <= 48 }
            ?: "Waze Alert"

    private data class HazardRule(
        val type: HazardType,
        val emoji: String,
        val shortTitleVi: String,
        val criticalDefault: Boolean,
        val regex: Regex
    )

    companion object {
        private val SPEED_LIMIT_RE = Regex(
            "(?i)(?:giới hạn|tốc độ tối đa|speed limit|limit)\\s*[:\\-]?\\s*(\\d{2,3})\\s*(?:km/?h)?"
        )

        private val HAZARD_RULES = listOf(
            HazardRule(
                HazardType.POLICE_TRAP,
                "🚓",
                "BẮN TỐC ĐỘ",
                true,
                Regex("(?i)(bắn tốc độ|cảnh sát|csgt|chốt\\s*(?:công an|csgt|cảnh sát)|công an|police(?:\\s*reported)?|speed trap|cop(?:s)?\\s*ahead)")
            ),
            HazardRule(
                HazardType.RED_LIGHT_CAMERA,
                "📸",
                "PHẠT NGUỘI",
                true,
                Regex("(?i)(phạt nguội|camera\\s*(?:đèn đỏ|giao thông|giám sát)|cam phạt nguội|red light camera|traffic camera|red-light cam)")
            ),
            HazardRule(
                HazardType.SPEED_CAMERA,
                "📸",
                "CAM TỐC ĐỘ",
                true,
                Regex("(?i)(camera\\s*(?:bắn\\s*)?tốc độ|cam tốc độ|máy bắn tốc độ|speed camera|speed cam|average speed)")
            ),
            HazardRule(
                HazardType.OVERSPEED_LIMIT,
                "🚨",
                "QUÁ TỐC ĐỘ",
                true,
                Regex("(?i)(vượt quá tốc độ|quá tốc độ|over speed limit|speeding|exceeding limit)")
            ),
            HazardRule(
                HazardType.ACCIDENT,
                "💥",
                "TAI NẠN",
                true,
                Regex("(?i)(tai nạn|va chạm|sự cố giao thông|accident|crash|collision)")
            ),
            HazardRule(
                HazardType.POTHOLE_ROAD_HAZARD,
                "⚠️",
                "Ổ GÀ / NGUY HIỂM",
                true,
                Regex("(?i)(ổ gà|chướng ngại vật|vật cản|thi công|đường xấu|ngập nước|công trường|đóng đường|pothole|object on road|road hazard|construction|road closed|flood)")
            ),
            HazardRule(
                HazardType.STOPPED_VEHICLE,
                "🚙",
                "XE DỪNG",
                false,
                Regex("(?i)(xe dừng|xe hỏng|xe đậu trên làn|xe chết máy|car stopped|stopped vehicle|vehicle on shoulder)")
            ),
            HazardRule(
                HazardType.HEAVY_TRAFFIC,
                "🚗",
                "KẸT XE",
                false,
                Regex("(?i)(kẹt xe|ùn tắc|giao thông đông|di chuyển chậm|đứng yên|heavy traffic|traffic jam|standstill|slowdown|congestion)")
            ),
            HazardRule(
                HazardType.RAILROAD_OR_TOLL,
                "🚧",
                "ĐƯỜNG SẮT / TRẠM",
                false,
                Regex("(?i)(đường sắt|đường tàu|trạm thu phí|bot|railroad crossing|toll booth|toll)")
            )
        )
    }
}
