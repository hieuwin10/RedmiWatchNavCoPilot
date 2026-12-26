package com.redmiwatch.navcopilot.lab.simulator

import com.redmiwatch.navcopilot.core.model.AverageSpeedZoneInfo
import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.lab.model.LabScenario
import com.redmiwatch.navcopilot.lab.model.LabScenarioEvent

object BuiltInLabScenarios {

    val all: List<LabScenario> = listOf(
        sgGnaviVoVanKiet(),
        coolwalkCrossApp(),
        throttleQl1(),
        preemptStress(),
        wazeFreeDriveRadar(),
        wynExpiryFallback()
    )

    fun byId(id: String): LabScenario = all.firstOrNull { it.id == id } ?: all.first()

    private fun sgGnaviVoVanKiet(): LabScenario = LabScenario(
        id = "sg_gnavi_vovankiet",
        titleVi = "SG — Võ Văn Kiệt / Bến Thành (Gnavi)",
        descriptionVi = "Kiểm tra thẻ ↱ 487m Võ Văn Kiệt, 50/29 km/h, spike 68/50 và đến đích tự ngủ.",
        events = listOf(
            LabScenarioEvent.NavUpdate(0L, "Khởi đầu 487m Võ Văn Kiệt", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 487, startDistanceMeters = 500, streetName = "Võ Văn Kiệt", speedKmh = 29, remainingMinutes = 32, remainingDistanceKm = 15.0f, etaClock = "16:22", progressRatio = 0.25f),
            LabScenarioEvent.NavUpdate(3_000L, "Tiến gần 195m (M200)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 195, startDistanceMeters = 500, streetName = "Võ Văn Kiệt", speedKmh = 35, remainingMinutes = 30, remainingDistanceKm = 14.2f, etaClock = "16:22", progressRatio = 0.35f),
            LabScenarioEvent.HazardInject(6_000L, "Waze Cam phạt nguội 50 • 300m", hazardType = HazardType.RED_LIGHT_CAMERA, distanceMeters = 300, roadLabel = "Võ Văn Kiệt", speedLimitKmh = 50),
            LabScenarioEvent.NavUpdate(12_500L, "Tăng tốc spike 68/50 km/h", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 120, startDistanceMeters = 500, streetName = "Võ Văn Kiệt", speedKmh = 68, remainingMinutes = 28, remainingDistanceKm = 13.0f, etaClock = "16:20", progressRatio = 0.45f),
            LabScenarioEvent.NavUpdate(17_500L, "Hạ tốc 45m Rẽ ngay!", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 45, startDistanceMeters = 500, streetName = "Võ Văn Kiệt", speedKmh = 24, remainingMinutes = 25, remainingDistanceKm = 11.5f, etaClock = "16:19", progressRatio = 0.60f),
            LabScenarioEvent.ArriveDestination(21_000L, "Đến Chợ Bến Thành -> Auto-Sleep")
        )
    )

    private fun coolwalkCrossApp(): LabScenario = LabScenario(
        id = "coolwalk_cross_app",
        titleVi = "Coolwalk Cross-App (GMaps + Waze + Spotify)",
        descriptionVi = "Song song GG Maps dẫn đường + Waze Mod radar + Spotify MediaSession + Gemini command.",
        events = listOf(
            LabScenarioEvent.MediaUpdate(0L, "Spotify phát bài", ExternalMediaState("com.spotify.music", "Spotify", "Nơi Này Có Anh", "Sơn Tùng M-TP", true, 260_000L, 42_000L)),
            LabScenarioEvent.NavUpdate(2_000L, "GMaps 480m Lê Lợi", maneuver = ManeuverType.TURN_LEFT, distanceMeters = 480, startDistanceMeters = 500, streetName = "Lê Lợi", speedKmh = 38, remainingMinutes = 18, remainingDistanceKm = 6.2f, etaClock = "16:10", progressRatio = 0.40f),
            LabScenarioEvent.WazeAidlInject(5_000L, "Waze Mod Radar (avg_zone + CSGT)", navigating = false, speedKmh = 42, speedLimitKmh = 50, speedMinKmh = 20, currentStreet = "Lê Lợi", avgZone = AverageSpeedZoneInfo(850, 48, 35), hazardType = HazardType.POLICE_TRAP, hazardDistanceM = 280),
            LabScenarioEvent.SwitchTab(12_000L, "Chuyển Tab Turn Focus", CockpitViewTab.TURN_BY_TURN_FOCUS),
            LabScenarioEvent.GeminiCrossAppCommand(15_000L, "Gemini chỉ đường Phở Hòa Pasteur", "Chỉ đường Phở Hòa Pasteur bằng xe máy", "Phở Hòa Pasteur nằm ở 260C Pasteur, Quận 3.", "Phở Hòa Pasteur", TravelMode.TWO_WHEELER, true),
            LabScenarioEvent.SwitchTab(19_000L, "Quay về Map View", CockpitViewTab.MAP_GNAVI_WAZE)
        )
    )

    private fun throttleQl1(): LabScenario = LabScenario(
        id = "throttle_ql1",
        titleVi = "Quốc lộ 1A — Test Chống Spam Rung",
        descriptionVi = "Đếm lùi 1200->500->480->350->200->205->199->50->20m (chỉ rung đúng 4 nhịp).",
        events = listOf(
            LabScenarioEvent.NavUpdate(0L, "1200m đi thẳng QL1A", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 1200, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 52, remainingMinutes = 25, remainingDistanceKm = 18.0f, etaClock = "17:00", progressRatio = 0.1f),
            LabScenarioEvent.NavUpdate(4_500L, "500m (Mốc M500)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 500, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 50, remainingMinutes = 24, remainingDistanceKm = 17.3f, etaClock = "17:00", progressRatio = 0.2f),
            LabScenarioEvent.NavUpdate(5_500L, "480m (im lặng)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 480, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 50, remainingMinutes = 24, remainingDistanceKm = 17.2f, etaClock = "17:00", progressRatio = 0.21f),
            LabScenarioEvent.NavUpdate(6_500L, "350m (im lặng)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 350, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 48, remainingMinutes = 23, remainingDistanceKm = 17.0f, etaClock = "17:00", progressRatio = 0.23f),
            LabScenarioEvent.NavUpdate(9_000L, "200m (Mốc M200)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 200, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 45, remainingMinutes = 23, remainingDistanceKm = 16.8f, etaClock = "17:00", progressRatio = 0.26f),
            LabScenarioEvent.NavUpdate(10_000L, "205m trôi GPS (im lặng)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 205, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 0, remainingMinutes = 23, remainingDistanceKm = 16.8f, etaClock = "17:00", progressRatio = 0.26f),
            LabScenarioEvent.NavUpdate(11_000L, "199m trôi lại (im lặng)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 199, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 0, remainingMinutes = 23, remainingDistanceKm = 16.8f, etaClock = "17:00", progressRatio = 0.26f),
            LabScenarioEvent.NavUpdate(14_000L, "50m (Mốc M50 Rẽ ngay!)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 50, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 28, remainingMinutes = 22, remainingDistanceKm = 16.6f, etaClock = "17:00", progressRatio = 0.30f),
            LabScenarioEvent.NavUpdate(15_000L, "20m (đã bắn M50)", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 20, startDistanceMeters = 1200, streetName = "Quốc lộ 1A", speedKmh = 20, remainingMinutes = 22, remainingDistanceKm = 16.5f, etaClock = "17:00", progressRatio = 0.31f)
        )
    )

    private fun preemptStress(): LabScenario = LabScenario(
        id = "preempt_stress",
        titleVi = "Stress Test Hàng Đợi Ưu Tiên",
        descriptionVi = "Rẽ trái 50m + Phạt nguội 300m + Quá tốc độ 74/50 + Gemini đồng thời.",
        events = listOf(
            LabScenarioEvent.NavUpdate(0L, "Rẽ trái 50m Nguyễn Huệ", maneuver = ManeuverType.TURN_LEFT, distanceMeters = 50, startDistanceMeters = 500, streetName = "Nguyễn Huệ", speedKmh = 42, remainingMinutes = 10, remainingDistanceKm = 3.1f, etaClock = "16:05", progressRatio = 0.70f),
            LabScenarioEvent.HazardInject(2_000L, "Phạt nguội 300m (Preempt)", hazardType = HazardType.RED_LIGHT_CAMERA, distanceMeters = 300, roadLabel = "Nguyễn Huệ", speedLimitKmh = 50),
            LabScenarioEvent.NavUpdate(4_000L, "Quá tốc độ 74/50 km/h", maneuver = ManeuverType.TURN_LEFT, distanceMeters = 45, startDistanceMeters = 500, streetName = "Nguyễn Huệ", speedKmh = 74, remainingMinutes = 9, remainingDistanceKm = 3.0f, etaClock = "16:04", progressRatio = 0.72f),
            LabScenarioEvent.GeminiCrossAppCommand(6_000L, "Thẻ Gemini chen ngang", "Cây xăng gần nhất?", "Petrolimex Số 12 cách 650m bên phải.", null, TravelMode.TWO_WHEELER, false)
        )
    )

    private fun wazeFreeDriveRadar(): LabScenario = LabScenario(
        id = "waze_free_drive_radar",
        titleVi = "Waze Mod Free-Drive Radar (Không dẫn đường)",
        descriptionVi = "Chỉ chạy Waze Mod AIDL chế độ radar tự do + cảnh báo khu vực tốc độ trung bình.",
        events = listOf(
            LabScenarioEvent.WazeAidlInject(0L, "Free-Drive trên Phạm Văn Đồng", navigating = false, speedKmh = 54, speedLimitKmh = 60, currentStreet = "Phạm Văn Đồng"),
            LabScenarioEvent.WazeAidlInject(4_000L, "Vào đoạn bắn tốc độ TB 1.2km", navigating = false, speedKmh = 58, speedLimitKmh = 60, currentStreet = "Phạm Văn Đồng", avgZone = AverageSpeedZoneInfo(1200, 58, 25), hazardType = HazardType.SPEED_CAMERA, hazardDistanceM = 350),
            LabScenarioEvent.WazeAidlInject(8_500L, "Chốt CSGT 180m", navigating = false, speedKmh = 46, speedLimitKmh = 50, currentStreet = "Phạm Văn Đồng", hazardType = HazardType.POLICE_TRAP, hazardDistanceM = 180)
        )
    )

    private fun wynExpiryFallback(): LabScenario = LabScenario(
        id = "wyn_expiry_fallback",
        titleVi = "WYN 15s Hết Hạn -> Fallback GPS",
        descriptionVi = "Nhận giới hạn 40 km/h từ WYN, sau đó đóng cửa sổ WYN >15s quay về GPS điện thoại.",
        events = listOf(
            LabScenarioEvent.NavUpdate(0L, "GMaps chạy 300m Điện Biên Phủ", maneuver = ManeuverType.STRAIGHT, distanceMeters = 300, startDistanceMeters = 500, streetName = "Điện Biên Phủ", speedKmh = 35, remainingMinutes = 12, remainingDistanceKm = 4.0f, etaClock = "16:15", progressRatio = 0.50f),
            LabScenarioEvent.WazeAidlInject(3_000L, "WYN báo limit 40 + Cam 250m", source = NavSource.WYN, sourcePackage = "com.wynauto.wyn", navigating = false, speedKmh = 42, speedLimitKmh = 40, currentStreet = "Điện Biên Phủ", hazardType = HazardType.SPEED_CAMERA, hazardDistanceM = 250),
            LabScenarioEvent.WynExpire(8_000L, "WYN đóng cửa sổ -> Hết hạn 15s"),
            LabScenarioEvent.NavUpdate(11_000L, "Fallback về tốc độ GPS máy", maneuver = ManeuverType.STRAIGHT, distanceMeters = 180, startDistanceMeters = 500, streetName = "Điện Biên Phủ", speedKmh = 45, remainingMinutes = 11, remainingDistanceKm = 3.7f, etaClock = "16:15", progressRatio = 0.55f)
        )
    )
}
