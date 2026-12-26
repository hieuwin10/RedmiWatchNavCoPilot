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
