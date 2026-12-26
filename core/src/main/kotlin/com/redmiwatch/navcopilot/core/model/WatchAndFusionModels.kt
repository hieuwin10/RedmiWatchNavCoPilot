package com.redmiwatch.navcopilot.core.model

/**
 * User-selectable traffic radar source preference.
 * AUTO prefers Waze Mod Data API and automatically switches to WYN when active.
 */
enum class RadarSourcePreference(val labelVi: String) {
    AUTO("Tự động (Waze Mod → WYN)"),
    WAZE_MOD("Waze Mod"),
    WYN("WYN")
}

/**
 * Resolved runtime navigation arbitration mode covering all 3 scenarios
 * (GMaps only, Waze Mod only, and Parallel GMaps + Waze Mod/WYN with 4 sub-branches).
 */
enum class NavSourceMode(val shortBadge: String, val labelVi: String) {
    STANDBY("IDLE", "Chờ kết nối"),
    GMAPS_ONLY("GM", "Google Maps"),
    WAZE_FULL_NAV("WZ", "Waze Mod dẫn đường"),
    WAZE_FREE_DRIVE("RADAR", "Radar tự do"),
    PARALLEL_GMAPS_NAV_WAZE_RADAR("GM+WZ", "GMaps + Radar Waze"),
    PARALLEL_BOTH_NAV_GMAPS_PRIMARY("GM+WZ", "Song song (GMaps chính)"),
    PARALLEL_BOTH_NAV_WAZE_PRIMARY("WZ+GM", "Song song (Waze chính)")
}

/** Pure-JVM RGBA image container used instead of android.graphics.Bitmap in core contracts. */
data class RawRgbaBitmap(
    val width: Int,
    val height: Int,
    val pixels: IntArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RawRgbaBitmap) return false
        return width == other.width && height == other.height && pixels.contentEquals(other.pixels)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + pixels.contentHashCode()
        return result
    }
}

data class LaneHint(
    val allowedDirections: Set<ManeuverType>,
    val isRecommended: Boolean
)

data class LaneSlot(
    val direction: ManeuverType,
    val isRecommended: Boolean
)

data class AverageSpeedZoneInfo(
    val remainingMeters: Int,
    val recommendedSpeedKmh: Int,
    val progressPercent: Int
)

/** Standardized navigation frame from Google Maps or Waze Mod AIDL / notification parser. */
data class NavigationFrame(
    val source: NavSource,
    val sourcePackage: String,
    val maneuver: ManeuverType,
    val maneuverConfidence: Float,
    val distanceMeters: Int?,
    val distanceDisplay: String?,
    val streetName: String,
    val instructionText: String,
    val etaClockText: String?,
    val remainingMinutes: Int?,
    val remainingDistanceMeters: Int?,
    val laneGuidance: List<LaneHint> = emptyList(),
    val isRerouting: Boolean = false,
    val isArrived: Boolean = false,
    val speedLimitKmh: Int? = null,
    val nextManeuver: ManeuverType? = null,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val maneuverKey: String
        get() = "${maneuver.name}|${streetName.lowercase().trim().take(32)}"
}

data class ExtractedDestination(
    val displayName: String,
    val fullAddress: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val mapsShortUrl: String? = null,
    val confidence: Float
)

enum class GeminiOrigin {
    NOTIFICATION_BARD,
    NOTIFICATION_GOOGLE_APP,
    SHARE_INTENT,
    ASSIST_VOICE_BRIDGE
}

data class GeminiWatchCard(
    val sessionId: String,
    val pageIndex: Int,
    val totalPages: Int,
    val truncatedRemainingPages: Int = 0,
    val headerTitle: String,
    val bodyLines: List<String>,
    val fullSanitizedText: String,
    val destinations: List<ExtractedDestination> = emptyList(),
    val sourceOrigin: GeminiOrigin,
    val timestampMs: Long = System.currentTimeMillis()
)

data class WatchCardLayoutProfile(
    val maxCharsPerLine: Int = 28,
    val maxBodyLinesPerCard: Int = 6,
    val maxCardsPerAnswer: Int = 5,
    val emojiWidthUnits: Int = 2
)

data class GeminiWatchCardPayload(
    val sessionId: String,
    val pageIndex: Int,
    val totalPages: Int,
    val promptSummary: String,
    val cleanAnswerText: String,
    val extractedPoiName: String? = null,
    val extractedPoiDistance: String? = null,
    val spokenReplyVi: String
)

data class WazeHazardBanner(
    val type: HazardType,
    val titleVi: String,
    val distanceMeters: Int,
    val speedLimitKmh: Int? = null,
    val jamSeverity: Int = 0,
    val jamDelayMinutes: Int = 0
)

enum class WatchCardScenario {
    STANDARD_MANEUVER,
    ROUNDABOUT,
    HIGHWAY_FORK,
    WAZE_HAZARD_PREEMPT,
    OVERSPEED_WARNING,
    FREE_DRIVE_RADAR,
    MANUAL_SPEEDO,
    GEMINI_ANSWER,
    ARRIVAL
}

/** Calibrated font metrics & tofu guard profile for Redmi Watch 5 Lite. */
data class WatchFontProfile(
    val maxLineVirtualPx: Int = 348,
    val maxBodyLines: Int = 8,
    val supportBrailleBlank: Boolean = true,
    val supportHeavyBoxDrawing: Boolean = true,
    val supportRoundCorners: Boolean = true,
    val supportShadeBlocks: Boolean = true,
    val supportArrowEmojis: Boolean = true,
    val supportColorBlockEmojis: Boolean = true,
    val blockedCodepoints: Set<Int> = emptySet()
)

data class RenderedWatchTextCard(
    val title: String,
    val bodyLines: List<String>,
    val scenario: WatchCardScenario,
    val priority: DispatchPriority
) {
    val fullBigText: String get() = bodyLines.joinToString("\n")
}

data class TacticalNavSnapshot(
    val timestampMs: Long,
    val scenario: WatchCardScenario,
    val priority: DispatchPriority,
    val shouldVibrate: Boolean = true,
    val isSilentRestore: Boolean = false,
    val sourceMode: NavSourceMode = NavSourceMode.GMAPS_ONLY,
    val watchDisplayRotation: WatchDisplayRotation = WatchDisplayRotation.DEG_0,
    val maneuver: ManeuverType,
    val distanceToTurnMeters: Int,
    val milestoneReferenceMeters: Int = 500,
    val primaryStreetName: String,
    val exitOrBranchHint: String? = null,
    val lanes: List<LaneSlot> = emptyList(),
    val currentSpeedKmh: Int = 0,
    val speedLimitKmh: Int? = null,
    val speedMinKmh: Int? = null,
    val etaText: String = "--:--",
    val remainingMinutesLabel: String = "-- ph",
    val remainingDistanceLabel: String = "-- km",
    val routeProgressRatio: Float = 0.25f,
    val gpsTimeText: String = "00:00",
    val activeTab: CockpitViewTab = CockpitViewTab.MAP_GNAVI_WAZE,
    val colorMode: WatchMapColorMode = WatchMapColorMode.CHROMATIC_EMOJI_GNAVI,
    val wazeHazard: WazeHazardBanner? = null,
    val averageSpeedZone: AverageSpeedZoneInfo? = null,
    val geminiCard: GeminiWatchCardPayload? = null
)

data class OverspeedPayload(
    val currentKmh: Int,
    val limitKmh: Int,
    val deltaKmh: Int,
    val nearSpeedCamMeters: Int? = null,
    val isCritical: Boolean
)

enum class WatchEventKind {
    TURN_GUIDANCE,
    HAZARD_PREEMPT,
    OVERSPEED_WARNING,
    FREE_DRIVE_UPDATE,
    MANUAL_SPEEDO_UPDATE,
    GEMINI_CARD,
    ARRIVED_SUMMARY,
    SESSION_CLEARED
}

/** Unified output event from DualNavFusionEngine to :watch-render. ttsScriptVi is null for all non-Gemini events. */
data class WatchOutputEvent(
    val eventId: String,
    val kind: WatchEventKind,
    val priority: DispatchPriority,
    val shouldVibrate: Boolean,
    val isSilentRestore: Boolean = false,
    val preemptTtlMs: Long = 0L,
    val sourceMode: NavSourceMode = NavSourceMode.STANDBY,
    val navFrame: NavigationFrame? = null,
    val hazardAlert: HazardAlert? = null,
    val averageSpeedZone: AverageSpeedZoneInfo? = null,
    val geminiCard: GeminiWatchCard? = null,
    val overspeedAlert: OverspeedPayload? = null,
    val speedKmh: Int = 0,
    val speedMinKmh: Int? = null,
    val effectiveLimitKmh: Int = 0,
    val currentStreet: String = "",
    val milestone: HapticMilestone = HapticMilestone.IDLE,
    val ttsScriptVi: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

/** Parsed snapshot from Waze Mod Data API (com.wazemod.api.IWazeModData) or WYN (com.wynauto.wyn). */
data class WazeRadarTelemetrySnapshot(
    val source: NavSource,
    val sourcePackage: String,
    val apiVersion: Int = 1,
    val timestampMs: Long,
    val navigating: Boolean,
    val speedKmh: Int?,
    val speedLimitKmh: Int?,
    val speedMinKmh: Int? = null,
    val overspeed: Boolean = false,
    val currentStreet: String = "",
    val averageSpeedZone: AverageSpeedZoneInfo? = null,
    val navigationFrame: NavigationFrame? = null,
    val alerts: List<HazardAlert> = emptyList(),
    val backgroundAllowed: Boolean = false
)

enum class WazeDataApiConnectionState {
    DISCONNECTED,
    BINDING,
    CONNECTED_PASSIVE,
    CONNECTED_HEADLESS_LEASE,
    CONSENT_REQUIRED,
    UNAVAILABLE
}

data class WazeDataApiStatus(
    val connectionState: WazeDataApiConnectionState = WazeDataApiConnectionState.DISCONNECTED,
    val activePackage: String? = null,
    val availablePackages: List<String> = emptyList(),
    val startupState: String = "",
    val isWynExpired: Boolean = false,
    val consentPackageNeeded: String? = null,
    val lastUpdateEpochMs: Long = 0L
)

data class FusedUiState(
    val isWatchConnected: Boolean = false,
    val fusionMode: FusionMode = FusionMode.AUTO_FUSION,
    val sourceMode: NavSourceMode = NavSourceMode.STANDBY,
    val radarSourcePreference: RadarSourcePreference = RadarSourcePreference.AUTO,
    val activeNavSource: NavSource? = null,
    val currentNav: NavigationFrame? = null,
    val tripSummary: TripSummaryMetrics? = null,
    val activeHazard: HazardAlert? = null,
    val activeAlerts: List<HazardAlert> = emptyList(),
    val averageSpeedZone: AverageSpeedZoneInfo? = null,
    val activeGeminiCard: GeminiWatchCard? = null,
    val externalMedia: ExternalMediaState? = null,
    val activeTab: CockpitViewTab = CockpitViewTab.MAP_GNAVI_WAZE,
    val watchMapColorMode: WatchMapColorMode = WatchMapColorMode.CHROMATIC_EMOJI_GNAVI,
    val latestDestinations: List<ExtractedDestination> = emptyList(),
    val currentSpeedKmh: Int = 0,
    val effectiveLimitKmh: Int = 50,
    val speedMinKmh: Int? = null,
    val isOverspeeding: Boolean = false,
    val currentStreet: String = "",
    val lastMilestone: HapticMilestone = HapticMilestone.IDLE,
    val gmapsOnline: Boolean = false,
    val wazeOnline: Boolean = false,
    val wynOnline: Boolean = false,
    val wazeDetectedPackage: String? = null,
    val wazeApiStatus: WazeDataApiStatus = WazeDataApiStatus(),
    val geminiReady: Boolean = true,
    val activePreemptRemainingMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/** Pure-JVM immutable representation of an Android StatusBarNotification for tests and replay. */
data class NotificationSnapshot(
    val key: String,
    val packageName: String,
    val notificationId: Int,
    val channelId: String?,
    val postTimeMs: Long,
    val isOngoing: Boolean,
    val category: String?,
    val title: String?,
    val titleBig: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    val infoText: String?,
    val textLines: List<String> = emptyList(),
    val conversationTitle: String? = null,
    val largeIconPixels: RawRgbaBitmap? = null,
    val remoteViewTexts: List<String> = emptyList(),
    val remoteViewArrowPixels: RawRgbaBitmap? = null,
    val isSynthetic: Boolean = false
)
