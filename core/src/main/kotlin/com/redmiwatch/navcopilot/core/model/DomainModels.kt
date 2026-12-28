package com.redmiwatch.navcopilot.core.model

/**
 * Chế độ phương tiện cho Google Maps Zero-API Intent.
 * Lưu ý tại Việt Nam: 'l' (Two-Wheeler) tự động tránh cao tốc cấm xe máy.
 */
enum class TravelMode(val gmapsCode: String, val displayNameVi: String) {
    TWO_WHEELER("l", "Xe máy"),
    CAR("d", "Ô tô"),
    WALK("w", "Đi bộ"),
    BICYCLE("b", "Xe đạp")
}

/** Vòng đời Cổng kiểm soát Bluetooth Redmi Watch 5 Lite */
enum class GatekeeperState {
    SLEEP_DISCONNECTED,
    WATCH_CONNECTED_STANDBY,
    ACTIVE_RIDE_CO_PILOT,
    ACTIVE_WRIST_VOICE_SCO,
    ARRIVAL_COOLDOWN
}

data class ConnectedWatchInfo(
    val macAddress: String,
    val deviceName: String,
    val isHfpConnected: Boolean,
    val isAclConnected: Boolean,
    val batteryPercent: Int? = null,
    val connectedSinceEpochMs: Long
)

/** 24 thao tác rẽ chuẩn hóa xuyên suốt Google Maps Parser, Bitmap Classifier, Watch & HUD */
enum class ManeuverType {
    STRAIGHT,
    TURN_LEFT, TURN_RIGHT,
    SLIGHT_LEFT, SLIGHT_RIGHT,
    SHARP_LEFT, SHARP_RIGHT,
    U_TURN_LEFT, U_TURN_RIGHT,
    ROUNDABOUT_EXIT_1, ROUNDABOUT_EXIT_2, ROUNDABOUT_EXIT_3, ROUNDABOUT_EXIT_4, ROUNDABOUT_EXIT_5,
    ROUNDABOUT_GENERIC,
    FORK_LEFT, FORK_RIGHT,
    MERGE_LEFT, MERGE_RIGHT,
    RAMP_LEFT, RAMP_RIGHT,
    DESTINATION_ARRIVED,
    REROUTING,
    UNKNOWN
}

/** 10 nhóm cảnh báo nguy hiểm giao thông & tốc độ (Waze / Waze Mod / Speedometer) */
enum class HazardType {
    SPEED_CAMERA,
    RED_LIGHT_CAMERA,
    POLICE_TRAP,
    OVERSPEED_LIMIT,
    ACCIDENT,
    POTHOLE_ROAD_HAZARD,
    STOPPED_VEHICLE,
    HEAVY_TRAFFIC,
    RAILROAD_OR_TOLL,
    UNKNOWN_HAZARD
}

/** 4 mức ưu tiên đẩy xuống Redmi Watch 5 Lite, TTS Mixer & HUD */
enum class DispatchPriority(val level: Int) {
    PREEMPT_IMMEDIATE(0),
    MILESTONE_NORMAL(1),
    ADVISORY_LOW(2),
    SILENT_HUD_ONLY(3)
}

enum class HapticMilestone { IDLE, NEW_MANEUVER, M500, M200, M50_NOW, ARRIVED }

enum class NavSource { GOOGLE_MAPS, WAZE, WAZE_MOD, WYN, GEMINI, SYSTEM_GPS, BENCH_SIMULATOR, UNKNOWN }

enum class FusionMode { AUTO_FUSION, GMAPS_ONLY, WAZE_ONLY, STANDBY_COCKPIT }

/** Chế độ hiển thị màu bản đồ trên Redmi Watch 5 Lite */
enum class WatchMapColorMode {
    CHROMATIC_EMOJI_GNAVI,
    MONO_TACTICAL_ASCII,
    FULL_COLOR_RASTER_410X502
}

/** Xoay 4 chiều độc lập dành riêng cho màn hình đồng hồ Redmi Watch 5 Lite */
enum class WatchDisplayRotation(val degrees: Int) {
    DEG_0(0),
    DEG_90(90),
    DEG_180(180),
    DEG_270(270);

    val isLandscapeWatch: Boolean
        get() = this == DEG_90 || this == DEG_270
}

/** 3 tab đáy kiểu Gnavi x Android Auto Coolwalk: [Map | Turn | List] */
enum class CockpitViewTab { MAP_GNAVI_WAZE, TURN_BY_TURN_FOCUS, STEP_AND_HAZARD_LIST }

/** Lệnh điều khiển trình phát nhạc đa ứng dụng */
enum class MediaAction { PLAY_PAUSE, PLAY, PAUSE, NEXT, PREVIOUS }

/** Trạng thái nhạc đang phát đọc từ MediaSessionManager (Spotify, YT Music, Zing MP3) */
data class ExternalMediaState(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L
)

/** Telemetry tốc độ GPS thực tế từ PhoneGpsSpeedometerEngine */
data class SpeedTelemetry(
    val speedKmh: Int,
    val rawSpeedMps: Float,
    val configuredLimitKmh: Int,
    val dynamicLimitKmh: Int? = null,
    val isOverspeed: Boolean,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val bearingDegrees: Float = 0f,
    val horizontalAccuracyMeters: Float,
    val timestampEpochMs: Long
) {
    val effectiveLimitKmh: Int get() = dynamicLimitKmh ?: configuredLimitKmh
}

/** Tóm tắt 3 cột đáy kiểu Gnavi: "32 ph Còn lại | 15 km Quãng đường | 16:22 Dự kiến" */
data class TripSummaryMetrics(
    val remainingMinutes: Int?,
    val remainingMinutesLabel: String,
    val remainingDistanceMeters: Int?,
    val remainingDistanceLabel: String,
    val etaClockText: String,
    val baselineDistanceMeters: Int?,
    val progressRatio: Float,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class HazardAlert(
    val id: String,
    val source: NavSource,
    val sourcePackage: String,
    val type: HazardType,
    val distanceMeters: Int?,
    val streetOrContext: String,
    val rawText: String,
    val speedLimitKmh: Int? = null,
    val emoji: String,
    val shortTitleVi: String,
    val isCritical: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

/** Bí danh chuẩn hóa dùng chung giữa :fusion và CrossAppOrchestrationBus */
typealias HazardEvent = HazardAlert

/** Lệnh điều phối chéo Android Auto "Coolwalk" chạy qua CrossAppOrchestrationBus */
sealed interface OrchestratorCommand {
    data class StartNavigation(
        val query: String,
        val mode: TravelMode,
        val wakeWazeRadar: Boolean = true
    ) : OrchestratorCommand

    data class MediaTransport(val action: MediaAction) : OrchestratorCommand
    data class TriggerWristGemini(val source: String) : OrchestratorCommand
    data class PreemptHazardAlert(val hazard: HazardEvent) : OrchestratorCommand
    data class SwitchCockpitTab(val tab: CockpitViewTab) : OrchestratorCommand
}

/** Chế độ nén khung bản đồ 410×502 xuống dung lượng KB cho Redmi Watch 5 Lite */
enum class WatchCompressionPreset(
    val labelVi: String,
    val paletteColors: Int,
    val useDithering: Boolean,
    val targetKbLabel: String
) {
    ULTRA_KB_16("Siêu nhẹ 16 màu", 16, false, "~10–22 KB"),
    BALANCED_KB_32("Cân bằng 32 màu", 32, false, "~15–35 KB"),
    LEGACY_240_FS("Đầy đủ 240 màu (.bin v2)", 240, true, "~206 KB")
}

/** Hai chế độ hiển thị chính kiểu G Navigation trên Redmi Watch 5 Lite */
enum class WatchScreenDisplayMode(val labelVi: String) {
    MAP_MINI_410X502("Bản đồ thu nhỏ 410×502"),
    TEXT_LARGE_ARROW("Chữ & mũi tên lớn")
}

/** Tỉ lệ cỡ chữ trên màn hình đồng hồ 1.96" AMOLED */
enum class WatchFontScale(val labelVi: String, val scaleFactor: Float) {
    COMPACT("Nhỏ", 0.90f),
    STANDARD("Chuẩn", 1.0f),
    LARGE("Lớn", 1.15f)
}

/** Mức thu phóng bản đồ đồng hồ */
enum class WatchZoomPreset(val labelVi: String, val zoomMultiplier: Float) {
    AUTO_DYNAMIC("Tự động", 1.0f),
    CLOSE_INTERSECTION("Gần ngã tư", 1.25f),
    WIDE_ROUTE("Toàn cảnh", 0.78f)
}

/** Bảng màu nhấn kiểu G Navigation trên đồng hồ */
enum class WatchMapAccentStyle(
    val labelVi: String,
    val headerArgb: Long,
    val routeCoreArgb: Long
) {
    GNAVI_EMERALD("Xanh Gnavi", 0xFF0E6245L, 0xFF22D3EEL),
    OCEAN_BLUE("Xanh Google", 0xFF1A73E8L, 0xFF38BDF8L),
    HIGH_CONTRAST_AMBER("Vàng nắng gắt", 0xFFB45309L, 0xFFFACC15L)
}

/** Toàn bộ tùy chỉnh màn hình riêng cho Redmi Watch 5 Lite (410×502) */
data class WatchDisplayCustomization(
    val displayMode: WatchScreenDisplayMode = WatchScreenDisplayMode.MAP_MINI_410X502,
    val compressionPreset: WatchCompressionPreset = WatchCompressionPreset.BALANCED_KB_32,
    val lowMemoryKbMode: Boolean = true,
    val fontScale: WatchFontScale = WatchFontScale.STANDARD,
    val zoomPreset: WatchZoomPreset = WatchZoomPreset.AUTO_DYNAMIC,
    val accentStyle: WatchMapAccentStyle = WatchMapAccentStyle.GNAVI_EMERALD,
    val brightnessPercent: Int = 85,
    val vibrateBeforeTurnMeters: Int = 200,
    val showSpeedOnWatch: Boolean = true,
    val showEtaOnWatch: Boolean = true,
    val showClockOnWatch: Boolean = true,
    val showCameraAlertsOnWatch: Boolean = true,
    val batterySaverMode: Boolean = false,
    val raiseWristForNav: Boolean = true,
    val callBridgeNotifications: Boolean = false
)

/** 8 nhóm tìm kiếm nhanh tiện ích kiểu G Navigation (VN) */
enum class GnaviPoiCategory(val emoji: String, val labelVi: String, val searchQueryVi: String) {
    GAS_STATION("⛽", "Trạm xăng", "trạm xăng gần nhất"),
    EV_CHARGER("⚡", "Trạm sạc", "trạm sạc xe điện gần nhất"),
    BATTERY_SWAP("🔋", "Đổi pin", "trạm đổi pin xe máy điện gần nhất"),
    PARKING("🅿️", "Bãi đỗ xe", "bãi đỗ xe máy gần nhất"),
    CAFE("☕", "Cà phê", "quán cà phê gần nhất"),
    ATM("🏧", "ATM", "cây ATM gần nhất"),
    HOSPITAL("🏥", "Bệnh viện", "bệnh viện gần nhất"),
    PHARMACY("💊", "Nhà thuốc", "nhà thuốc gần nhất")
}

/** 5 loại báo sự cố nhanh 1 chạm trên bản đồ G Navigation */
enum class GnaviIncidentReportType(val emoji: String, val labelVi: String, val hazardType: HazardType) {
    TRAFFIC_JAM("🚗", "Kẹt xe", HazardType.HEAVY_TRAFFIC),
    ACCIDENT("💥", "Tai nạn", HazardType.ACCIDENT),
    FLOOD("🌊", "Ngập nước", HazardType.POTHOLE_ROAD_HAZARD),
    CAMERA("📸", "Camera phạt nguội", HazardType.RED_LIGHT_CAMERA),
    POLICE("🚓", "CSGT", HazardType.POLICE_TRAP)
}

