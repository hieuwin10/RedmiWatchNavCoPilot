package com.redmiwatch.navcopilot.hud.model

import androidx.compose.runtime.Immutable
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.TravelMode

enum class HudThemeMode {
    AUTO,
    DAY,
    NIGHT;

    fun nextCycle(): HudThemeMode = when (this) {
        AUTO -> DAY
        DAY -> NIGHT
        NIGHT -> AUTO
    }

    val iconAndLabel: String
        get() = when (this) {
            AUTO -> "🌓 Auto"
            DAY -> "☀️ Day"
            NIGHT -> "🌙 Night"
        }

    companion object {
        fun fromNameOrDefault(name: String?): HudThemeMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: NIGHT
    }
}

@Immutable
data class SavedPlaceUiItem(
    val id: Long,
    val title: String,
    val iconEmoji: String,
    val rawQueryOrAddress: String,
    val preferredMode: TravelMode
)

@Immutable
data class LaneUiItem(
    val glyph: String,
    val isRecommended: Boolean = false
)

@Immutable
data class RideTrackUiItem(
    val id: Long,
    val title: String,
    val sourcePackage: String,
    val startTimeEpochMs: Long,
    val endTimeEpochMs: Long,
    val totalDistanceMeters: Float,
    val maxSpeedKmh: Float,
    val avgSpeedKmh: Float,
    val pointCount: Int
)

@Immutable
data class ActiveManeuverUiModel(
    val maneuverType: ManeuverType = ManeuverType.TURN_RIGHT,
    val distanceText: String = "487 m",
    val distanceMeters: Int? = null,
    val actionLabelVi: String = "Rẽ phải",
    val streetName: String = "Võ Văn Kiệt",
    val laneHints: List<String> = listOf("↖", "⬆️", "↗"),
    val recommendedLanes: List<LaneUiItem> = listOf(
        LaneUiItem("↖", isRecommended = false),
        LaneUiItem("⬆️", isRecommended = false),
        LaneUiItem("↗", isRecommended = true)
    )
)

fun ManeuverType.toGlyphAndViLabel(): Pair<String, String> = when (this) {
    ManeuverType.STRAIGHT -> "⬆️" to "Đi thẳng"
    ManeuverType.TURN_LEFT -> "↰" to "Rẽ trái"
    ManeuverType.TURN_RIGHT -> "↱" to "Rẽ phải"
    ManeuverType.SLIGHT_LEFT -> "↖" to "Chếch trái"
    ManeuverType.SLIGHT_RIGHT -> "↗" to "Chếch phải"
    ManeuverType.SHARP_LEFT -> "↩" to "Cua gắt trái"
    ManeuverType.SHARP_RIGHT -> "↪" to "Cua gắt phải"
    ManeuverType.U_TURN_LEFT -> "↺" to "Quay đầu trái"
    ManeuverType.U_TURN_RIGHT -> "↻" to "Quay đầu phải"
    ManeuverType.ROUNDABOUT_EXIT_1 -> "🔄" to "Vòng xuyến lối 1"
    ManeuverType.ROUNDABOUT_EXIT_2 -> "🔄" to "Vòng xuyến lối 2"
    ManeuverType.ROUNDABOUT_EXIT_3 -> "🔄" to "Vòng xuyến lối 3"
    ManeuverType.ROUNDABOUT_EXIT_4 -> "🔄" to "Vòng xuyến lối 4"
    ManeuverType.ROUNDABOUT_EXIT_5 -> "🔄" to "Vòng xuyến lối 5"
    ManeuverType.ROUNDABOUT_GENERIC -> "🔄" to "Vào vòng xuyến"
    ManeuverType.FORK_LEFT -> "⑂" to "Rẽ nhánh trái"
    ManeuverType.FORK_RIGHT -> "⑂" to "Rẽ nhánh phải"
    ManeuverType.MERGE_LEFT -> "⤢" to "Nhập làn trái"
    ManeuverType.MERGE_RIGHT -> "⤡" to "Nhập làn phải"
    ManeuverType.RAMP_LEFT -> "↰" to "Lối ra bên trái"
    ManeuverType.RAMP_RIGHT -> "↱" to "Lối ra bên phải"
    ManeuverType.DESTINATION_ARRIVED -> "🏁" to "Đã đến đích"
    ManeuverType.REROUTING -> "⏳" to "Đang tính lại tuyến"
    ManeuverType.UNKNOWN -> "➤" to "Tiếp tục"
}
