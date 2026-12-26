# 02 — Kiến trúc Cầu nối Đa Ứng dụng (Multi-App Bridge), Fusion & Co-Pilot Thông minh

> **Dự án:** `RedmiWatchNavCoPilot` (Native Android — Kotlin + Jetpack Compose, Min SDK 29, Target SDK 34/35)  
> **Thiết bị đích:** Redmi Watch 5 Lite (SiFli HyperOS RTOS, AMOLED 1.96" 410×502, BT 5.3 BLE + Classic HFP Dual-Mic ENC & Speaker)  
> **Phạm vi tài liệu:** Module `bridge` (Google Maps, Waze / Waze Mod Dynamic Sniffer, Google Gemini, External Media Session), module `fusion` (Dual-Nav Arbitration, Smart Milestone Haptic Throttling, Preemption Queue), và **Android Auto "Coolwalk" Cross-App Orchestration**  
> **Quy ước package gốc:** `com.redmiwatch.navcopilot`

---

## Mục lục

1. [Liên kết Hợp đồng Miền (Domain Contract) giữa các Module](#1-liên-kết-hợp-đồng-miền-domain-contract-giữa-các-module)
2. [Kiến trúc `NotificationListenerService` Trích xuất Đa Ứng dụng Đồng thời](#2-kiến-trúc-notificationlistenerservice-trích-xuất-đa-ứng-dụng-đồng-thời)
3. [Google Maps Parser & Bộ Phân loại Ảnh Mũi tên Chỉ hướng (Bitmap Classifier)](#3-google-maps-parser--bộ-phân-loại-ảnh-mũi-tên-chỉ-hướng-bitmap-classifier)
4. [Waze & Waze Mod Dynamic Sniffer (Nhận diện Biến thể Mod & Tách Cảnh báo)](#4-waze--waze-mod-dynamic-sniffer-nhận-diện-biến-thể-mod--tách-cảnh-báo)
5. [Google Gemini Bridge (Strip Markdown, Chunk Thẻ 410×502 & Trích xuất POI 1 chạm)](#5-google-gemini-bridge-strip-markdown-chunk-thẻ-410x502--trích-xuất-poi-1-chạm)
6. [Dual-Nav Fusion Engine & Bộ Điều tiết Rung Mốc Thông minh (Smart Milestone Throttling)](#6-dual-nav-fusion-engine--bộ-điều-tiết-rung-mốc-thông-minh-smart-milestone-throttling)
7. [Bảng Kịch bản Kiểm thử (Unit Test & USB Bench Simulator Matrix)](#7-bảng-kịch-bản-kiểm-thử-unit-test--usb-bench-simulator-matrix)
8. [Android Auto "Coolwalk" Cross-App Orchestration & Gnavi Trip Summary](#8-android-auto-coolwalk-cross-app-orchestration--gnavi-trip-summary)

---

## 1. Liên kết Hợp đồng Miền (Domain Contract) giữa các Module

Để đảm bảo sự đồng nhất tuyệt đối giữa tài liệu `01`, `02`, `03` và `04`, toàn bộ dữ liệu đi qua `bridge` và `fusion` đều sử dụng các Kotlin model bất biến (immutable `data class` / `enum class`) dưới package `com.redmiwatch.navcopilot.core.model`.

```mermaid
flowchart LR
    subgraph Inputs["Đầu vào Hệ thống"]
        SBN["Android StatusBarNotification<br/>(Maps, Waze/Mod, Gemini)"]
        SHARE["Share / Assist Intent<br/>(ACTION_SEND / ACTION_ASSIST)"]
        WRIST["WristVoiceBridge (Spec 03)<br/>(Gemini Text / STT Result)"]
        SIM["USB Bench Simulator (Spec 04)<br/>(Synthetic NotificationSnapshot)"]
        GPS["FusedLocationProvider (Spec 01)<br/>(SpeedTelemetry km/h)"]
        GK["WatchConnectionGatekeeper (Spec 01)<br/>(BT Connected StateFlow)"]
    end

    subgraph Bridge["Module :bridge"]
        NLS["MultiAppNotificationBridgeService"]
        ROUTER["NotificationRouter"]
        GMAPS["GoogleMapsParser<br/>+ ArrowBitmapClassifier"]
        WAZE["WazeModSniffer<br/>+ WazeParser"]
        GEMINI["GeminiBridge<br/>+ MarkdownSanitizer<br/>+ PoiEntityExtractor"]
    end

    subgraph Fusion["Module :fusion"]
        FUSE["DualNavFusionEngine"]
        THROTTLE["MilestoneThrottleStateMachine<br/>(Hysteresis)"]
        PREEMPT["AlertPreemptionQueue"]
    end

    subgraph Outputs["Đầu ra"]
        WATCH["WatchOutputDispatcher (Spec 03)<br/>(Unicode Card + Repost + TTS)"]
        HUD["Cockpit HUD StateFlow (Spec 04)"]
        ROUTER_OUT["ZeroApiRouter (Spec 01)<br/>(1-Tap Maps mode=l / Waze)"]
    end

    SBN --> NLS --> ROUTER
    SIM --> ROUTER
    GK -.->|"Gate 0% battery"| NLS
    GK -.->|"Gate"| FUSE

    ROUTER -->|"com.google.android.apps.maps"| GMAPS
    ROUTER -->|"Dynamic Whitelist"| WAZE
    ROUTER -->|"bard / googlequicksearchbox"| GEMINI
    SHARE --> GEMINI
    WRIST --> GEMINI

    GMAPS -->|"NavigationFrame"| FUSE
    WAZE -->|"NavigationFrame / HazardAlert / SpeedLimit"| FUSE
    GEMINI -->|"GeminiWatchCard + ExtractedDestination"| FUSE
    GPS -->|"SpeedTelemetry"| FUSE

    FUSE --> THROTTLE --> PREEMPT
    PREEMPT -->|"WatchOutputEvent"| WATCH
    FUSE -->|"FusedUiState"| HUD
    GEMINI -->|"Intent Handoff"| ROUTER_OUT
```

### 1.1. Các Kotlin Data Models Dùng chung (`com.redmiwatch.navcopilot.core.model`)

```kotlin
package com.redmiwatch.navcopilot.core.model

import android.graphics.Bitmap

/** Nguồn dữ liệu dẫn đường / cảnh báo */
enum class NavSource {
    GOOGLE_MAPS,
    WAZE,
    WAZE_MOD,
    GEMINI,
    SYSTEM_GPS,
    BENCH_SIMULATOR,
    UNKNOWN
}

/** Chế độ phân xử Dual-Nav */
enum class FusionMode {
    /** Mặc định: GG Maps dẫn đường chính + Waze/Mod phủ cảnh báo tốc độ/nguy hiểm */
    AUTO_FUSION,
    GMAPS_ONLY,
    WAZE_ONLY,
    /** Không app dẫn đường nào chạy; chỉ GPS speedometer + Waze nền + Gemini */
    STANDBY_COCKPIT
}

/** Phương tiện di chuyển chuẩn dùng chung cho Zero-API Google Maps Launcher & HUD */
enum class TravelMode(val gmapsCode: String, val labelVi: String) {
    TWO_WHEELER("l", "Xe máy"),
    CAR("d", "Ô tô"),
    WALK("w", "Đi bộ"),
    BICYCLE("b", "Xe đạp")
}

/** Tập hợp chuẩn hóa 24 trạng thái hướng rẽ cho HUD, Mini-Map Unicode và Bitmap Classifier */
enum class ManeuverType {
    STRAIGHT,
    TURN_LEFT,
    TURN_RIGHT,
    SLIGHT_LEFT,
    SLIGHT_RIGHT,
    SHARP_LEFT,
    SHARP_RIGHT,
    U_TURN_LEFT,
    U_TURN_RIGHT,
    ROUNDABOUT_EXIT_1,
    ROUNDABOUT_EXIT_2,
    ROUNDABOUT_EXIT_3,
    ROUNDABOUT_EXIT_4,
    ROUNDABOUT_EXIT_5,
    ROUNDABOUT_GENERIC,
    FORK_LEFT,
    FORK_RIGHT,
    MERGE_LEFT,
    MERGE_RIGHT,
    RAMP_LEFT,
    RAMP_RIGHT,
    DESTINATION_ARRIVED,
    REROUTING,
    UNKNOWN
}

/** Phân loại nguy hiểm / cảnh báo giao thông (10 giá trị chuẩn) */
enum class HazardType {
    SPEED_CAMERA,            // Camera tốc độ cố định
    RED_LIGHT_CAMERA,        // Camera phạt nguội / đèn đỏ
    POLICE_TRAP,             // Bắn tốc độ / Cảnh sát / CSGT
    OVERSPEED_LIMIT,         // Vượt giới hạn tốc độ
    ACCIDENT,                // Tai nạn / va chạm
    POTHOLE_ROAD_HAZARD,     // Ổ gà / vật cản / thi công / ngập nước
    STOPPED_VEHICLE,         // Xe dừng / xe hỏng bên lề
    HEAVY_TRAFFIC,           // Kẹt xe / ùn tắc
    RAILROAD_OR_TOLL,        // Đường sắt / trạm thu phí
    UNKNOWN_HAZARD
}

/** Mức độ ưu tiên phát lên Redmi Watch 5 Lite & TTS */
enum class DispatchPriority(val level: Int) {
    /** Ngắt ngay, bỏ qua throttle, rung + hiện thẻ ngay (Waze Hazard, Quá tốc độ nguy cấp, Gemini, Rẽ ngay <=50m) */
    PREEMPT_IMMEDIATE(0),
    /** Mốc dẫn đường chuẩn: New Maneuver, 500m, 200m, 50m, Arrived */
    MILESTONE_NORMAL(1),
    /** Khuyến nghị nhẹ: kẹt xe xa >500m, đổi giới hạn tốc độ, cảnh báo tốc độ nhẹ */
    ADVISORY_LOW(2),
    /** Chỉ cập nhật HUD điện thoại & MediaSession, KHÔNG gửi rung Mi Fitness */
    SILENT_HUD_ONLY(3)
}

/** Mốc khoảng cách chống spam rung */
enum class HapticMilestone {
    IDLE,
    NEW_MANEUVER,
    M500,
    M200,
    M50_NOW,
    ARRIVED
}

/** Kết quả trích xuất 1 khung dẫn đường (từ Google Maps hoặc Waze) */
data class NavigationFrame(
    val source: NavSource,
    val sourcePackage: String,
    val maneuver: ManeuverType,
    val maneuverConfidence: Float,        // 0.0..1.0
    val distanceMeters: Int?,             // Khoảng cách tới giao lộ kế tiếp
    val distanceDisplay: String?,         // Ví dụ: "200 m", "1,2 km"
    val streetName: String,               // Tên đường đã làm sạch
    val instructionText: String,          // Câu hướng dẫn gốc rút gọn
    val etaClockText: String?,            // Ví dụ: "15:42"
    val remainingMinutes: Int?,           // Ví dụ: 12
    val remainingDistanceMeters: Int?,    // Ví dụ: 4500
    val laneGuidance: List<LaneHint> = emptyList(),
    val isRerouting: Boolean = false,
    val isArrived: Boolean = false,
    val speedLimitKmh: Int? = null,
    val timestampMs: Long = System.currentTimeMillis()
) {
    /** Khóa nhận diện giao lộ dùng cho state machine hysteresis */
    val maneuverKey: String
        get() = "${maneuver.name}|${streetName.lowercase().trim().take(32)}"
}

data class LaneHint(
    val allowedDirections: Set<ManeuverType>,
    val isRecommended: Boolean
)

/** Cảnh báo nguy hiểm (chủ yếu từ Waze / Waze Mod) */
data class HazardAlert(
    val id: String,                       // Hash ổn định theo loại + tên đường/mô tả
    val source: NavSource,
    val sourcePackage: String,
    val type: HazardType,
    val distanceMeters: Int?,
    val streetOrContext: String,
    val rawText: String,
    val speedLimitKmh: Int? = null,
    val emoji: String,
    val shortTitleVi: String,             // VD: "PHẠT NGUỘI", "BẮN TỐC ĐỘ"
    val isCritical: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

/** Thực thể địa điểm / địa chỉ trích xuất từ câu trả lời Gemini */
data class ExtractedDestination(
    val displayName: String,              // VD: "Phở Hòa Pasteur"
    val fullAddress: String,              // VD: "260C Pasteur, Phường Võ Thị Sáu, Quận 3"
    val latitude: Double? = null,
    val longitude: Double? = null,
    val mapsShortUrl: String? = null,
    val confidence: Float                 // 0.0..1.0
)

/** Một thẻ câu trả lời Gemini đã chuẩn hóa cho màn hình 410x502 */
data class GeminiWatchCard(
    val sessionId: String,
    val pageIndex: Int,                   // 1-based
    val totalPages: Int,
    val truncatedRemainingPages: Int = 0, // Nếu dài hơn giới hạn an toàn khi lái xe
    val headerTitle: String,              // VD: "GEMINI (1/3)"
    val bodyLines: List<String>,          // Đã ngắt dòng chuẩn 28-30 ký tự
    val fullSanitizedText: String,        // Toàn văn để đọc TTS tiếng Việt
    val destinations: List<ExtractedDestination> = emptyList(),
    val sourceOrigin: GeminiOrigin,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class GeminiOrigin {
    NOTIFICATION_BARD,
    NOTIFICATION_GOOGLE_APP,
    SHARE_INTENT,
    ASSIST_VOICE_BRIDGE
}

/** Dữ liệu tốc độ GPS thực tế từ Module 01 (hợp đồng chuẩn :core:model) */
data class SpeedTelemetry(
    val speedKmh: Int,
    val rawSpeedMps: Float,
    val configuredLimitKmh: Int,          // Ngưỡng cảnh báo do người dùng cấu hình (VD: 50, 60)
    val dynamicLimitKmh: Int? = null,     // Giới hạn từ Waze nếu có
    val isOverspeed: Boolean,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val bearingDegrees: Float = 0f,
    val horizontalAccuracyMeters: Float,
    val timestampEpochMs: Long
) {
    /** Ưu tiên giới hạn Waze nếu đáng tin và có mặt */
    val effectiveLimitKmh: Int
        get() = dynamicLimitKmh ?: configuredLimitKmh
}

/** Gói đầu ra thống nhất gửi sang Module 03 (Watch Renderer & TTS) */
data class WatchOutputEvent(
    val eventId: String,
    val kind: WatchEventKind,
    val priority: DispatchPriority,
    val shouldVibrate: Boolean,           // False khi restore nền sau preempt hoặc SILENT_HUD_ONLY
    val isSilentRestore: Boolean = false,
    val preemptTtlMs: Long = 0L,          // Thời lượng giữ thẻ preempt trước khi tự trả về dẫn đường
    val navFrame: NavigationFrame? = null,
    val hazardAlert: HazardAlert? = null,
    val geminiCard: GeminiWatchCard? = null,
    val overspeedAlert: OverspeedPayload? = null,
    val speedKmh: Int = 0,
    val effectiveLimitKmh: Int = 0,
    val milestone: HapticMilestone = HapticMilestone.IDLE,
    val ttsScriptVi: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

enum class WatchEventKind {
    TURN_GUIDANCE,
    HAZARD_PREEMPT,
    OVERSPEED_WARNING,
    GEMINI_CARD,
    ARRIVED_SUMMARY,
    SESSION_CLEARED
}

data class OverspeedPayload(
    val currentKmh: Int,
    val limitKmh: Int,
    val deltaKmh: Int,
    val nearSpeedCamMeters: Int? = null,
    val isCritical: Boolean
)

/** Chế độ màu hiển thị Mini-Map trên Redmi Watch 5 Lite (Gnavi × Waze Mod) */
enum class WatchMapColorMode {
    /** 100% Stock Mi Fitness (<0.2s): Emoji màu nổi bật + dải Waze đỏ/vàng */
    CHROMATIC_EMOJI_GNAVI,
    /** Tối giản đơn sắc độ tương phản cao */
    MONO_TACTICAL_ASCII,
    /** Lớp Lab 410×502 Raster Full-Color (Photo-Sync / Mod .rpk / Preview) */
    FULL_COLOR_RASTER_410X502
}

/** 3 tab đáy theo thiết kế Gnavi × Android Auto Coolwalk */
enum class CockpitViewTab {
    MAP_GNAVI_WAZE,
    TURN_BY_TURN_FOCUS,
    STEP_AND_HAZARD_LIST
}

/** Trạng thái nhạc/âm thanh bên ngoài (Spotify, YouTube Music, Zing MP3...) */
data class ExternalMediaState(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L
)

/** Lệnh điều khiển media từ Coolwalk HUD hoặc vô-lăng cổ tay Redmi Watch 5 Lite */
enum class MediaAction {
    PLAY_PAUSE,
    PLAY,
    PAUSE,
    NEXT,
    PREVIOUS
}

/** Alias giữ tương thích tuyệt đối giữa :core:model.HazardAlert và OrchestratorCommand.HazardEvent */
typealias HazardEvent = HazardAlert

/** Lệnh điều phối trung tâm qua CrossAppOrchestrationBus (kiểu Android Auto Coolwalk) */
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

/** Dữ liệu 3 cột đáy kiểu Gnavi: "32 ph Còn lại | 15 km Quãng đường | 16:22 Dự kiến" + progress bar */
data class TripSummaryMetrics(
    val remainingMinutes: Int?,
    val remainingMinutesLabel: String,    // VD: "32 ph"
    val remainingDistanceMeters: Int?,
    val remainingDistanceLabel: String,   // VD: "15 km", "1,8 km", "850 m"
    val etaClockText: String,             // VD: "16:22"
    val baselineDistanceMeters: Int?,     // Quãng đường đỉnh đầu chuyến để tính progress
    val progressRatio: Float,             // 0.0f..1.0f cho thanh tiến trình xanh/cyan
    val updatedAtMs: Long = System.currentTimeMillis()
)

/** Trạng thái tổng hợp cho Cockpit HUD Coolwalk (Module 04) */
data class FusedUiState(
    val isWatchConnected: Boolean = false,
    val fusionMode: FusionMode = FusionMode.AUTO_FUSION,
    val activeNavSource: NavSource? = null,
    val currentNav: NavigationFrame? = null,
    val tripSummary: TripSummaryMetrics? = null,
    val activeHazard: HazardAlert? = null,
    val activeGeminiCard: GeminiWatchCard? = null,
    val externalMedia: ExternalMediaState? = null,
    val activeTab: CockpitViewTab = CockpitViewTab.MAP_GNAVI_WAZE,
    val watchMapColorMode: WatchMapColorMode = WatchMapColorMode.CHROMATIC_EMOJI_GNAVI,
    val latestDestinations: List<ExtractedDestination> = emptyList(),
    val currentSpeedKmh: Int = 0,
    val effectiveLimitKmh: Int = 50,
    val isOverspeeding: Boolean = false,
    val lastMilestone: HapticMilestone = HapticMilestone.IDLE,
    val gmapsOnline: Boolean = false,
    val wazeOnline: Boolean = false,
    val wazeDetectedPackage: String? = null,
    val geminiReady: Boolean = true,
    val activePreemptRemainingMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/** Profile cấu hình ngắt dòng lấy từ Glyph Calibrator (Module 03) */
data class WatchCardLayoutProfile(
    val maxCharsPerLine: Int = 28,
    val maxBodyLinesPerCard: Int = 6,
    val maxCardsPerAnswer: Int = 5,
    val emojiWidthUnits: Int = 2          // Đa số emoji chiếm ~2 cột monospace trên SiFli font
)

/** Snapshot bất biến tách khỏi Android StatusBarNotification (dễ Unit Test & Replay) */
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
    val largeIcon: Bitmap? = null,
    val remoteViewTexts: List<String> = emptyList(),
    val remoteViewArrowBitmap: Bitmap? = null,
    val isSynthetic: Boolean = false
)
```

---

## 2. Kiến trúc `NotificationListenerService` Trích xuất Đa Ứng dụng Đồng thời

### 2.1. Nguyên tắc thiết kế cốt lõi

1. **Zero-Drain Gatekeeping:** Khi `WatchConnectionGatekeeper.isWatchConnectedFast == false && !isLabBypassEnabled.value`, `onNotificationPosted()` thoát ngay trong `< 0.1 ms` (không inflate `RemoteViews`, không decode `Bitmap`, không cấp phát regex). Dịch vụ vẫn giữ binding để Android không giết và bật lại tức thời khi đồng hồ kết nối BT.
2. **Đa luồng song song không chặn Main Thread:** Mọi thao tác parse text/regex và phân loại bitmap chạy trên `CoroutineScope(SupervisorJob() + Dispatchers.Default)`. Riêng xử lý `Bitmap` đi qua dispatcher giới hạn 1–2 luồng (`limitedParallelism(2)`) để tránh spike bộ nhớ trên điện thoại/tablet RAM thấp.
3. **Deduplication thông minh:** Google Maps và Waze cập nhật notification 1–2 lần/giây, kể cả khi text không đổi. Dùng fingerprint `(packageName, notificationId, contentHash, roundedDistanceBucket)` để bỏ qua sự kiện trùng lặp hoàn toàn (nhưng vẫn cập nhật timestamp `lastSeenMs` để tránh báo stale timeout).
4. **Chống giật khi App thay đổi ID thông báo (`onNotificationRemoved` debounce):** Khi Google Maps/Waze cập nhật bước rẽ mới, đôi khi app gỡ notification cũ rồi post cái mới sau 200–800 ms. Ta áp dụng **grace period 2.500 ms** trước khi phát `SessionCleared`.
5. **Tự phục hồi trên Xiaomi HyperOS / Samsung:** Ghi đè `onListenerDisconnected()` gọi `NotificationListenerService.requestRebind(ComponentName(...))` (API 24+), đồng thời cung cấp hook cho `PermissionDoctor` (Module 04) kiểm tra trạng thái bật quyền.
6. **Chống vòng lặp vô hạn (Self-Notification Guard):** Bỏ qua ngay mọi SBN có `sbn.packageName == context.packageName` để không tự đọc lại thẻ dẫn đường mà chính `RedmiWatchNavCoPilot` đẩy cho Mi Fitness!

### 2.2. Khai báo `AndroidManifest.xml`

```xml
<!-- NotificationListenerService đọc đồng thời Google Maps, Waze/Mod, Gemini -->
<service
    android:name=".bridge.listener.MultiAppNotificationBridgeService"
    android:label="@string/nls_service_label"
    android:exported="true"
    android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
    <intent-filter>
        <action android:name="android.service.notification.NotificationListenerService" />
    </intent-filter>
    <!-- Giảm tải hệ thống: ưu tiên nhận sự kiện mặc định, lọc runtime bằng Gatekeeper -->
    <meta-data
        android:name="android.service.notification.default_filter_types"
        android:value="conversations|alerting|ongoing" />
</service>

<!-- Target Share Sheet nhận câu trả lời trực tiếp từ Google Gemini -->
<activity
    android:name=".bridge.gemini.GeminiShareReceiverActivity"
    android:exported="true"
    android:theme="@android:style/Theme.Translucent.NoTitleBar"
    android:excludeFromRecents="true"
    android:noHistory="true">
    <intent-filter>
        <action android:name="android.intent.action.SEND" />
        <category android:name="android.intent.category.DEFAULT" />
        <data android:mimeType="text/plain" />
    </intent-filter>
</activity>
```

> [!NOTE]
> Từ Android 14/15, `queries` trong `AndroidManifest.xml` cần khai báo `<queries>` (hoặc quyền `QUERY_ALL_PACKAGES` chỉ nếu thực sự cần thiết cho tính năng Whitelist Picker — nếu không lên Play Store thì APK sideload có thể dùng `QUERY_ALL_PACKAGES` để **Waze Mod Dynamic Sniffer** quét toàn bộ biến thể clone/mod đã cài đặt). Nếu muốn tối giản quyền, khai báo `intent-filter` truy vấn `ACTION_MAIN / CATEGORY_LAUNCHER` trong `<queries>` đủ liệt kê 100% app Waze Mod có icon launcher.

### 2.3. Luồng Xử lý & Mã Kotlin (`MultiAppNotificationBridgeService` + `NotificationRouter`)

```kotlin
package com.redmiwatch.navcopilot.bridge.listener

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class MultiAppNotificationBridgeService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val bitmapDispatcher = Dispatchers.Default.limitedParallelism(2)

    // Inject bằng Hilt/Koin hoặc ServiceLocator ở App module (hợp đồng :core:contract)
    lateinit var gatekeeper: WatchConnectionGatekeeper
    lateinit var router: NotificationRouter
    lateinit var snapshotMapper: SbnSnapshotMapper

    private val lastFingerprints = ConcurrentHashMap<String, Int>()
    private val pendingRemovalJobs = ConcurrentHashMap<String, Job>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        // Quét snapshot đang tồn tại nếu đồng hồ đã nối trước khi service bind
        if (shouldProcess()) {
            activeNotifications?.forEach { sbn -> dispatchPosted(sbn) }
        }
    }

    override fun onListenerDisconnected() {
        _isConnected.value = false
        requestRebind(ComponentName(this, MultiAppNotificationBridgeService::class.java))
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        // 1. Chặn tự đọc thông báo của chính app
        if (sbn.packageName == packageName) return
        // 2. Gatekeeper 0% battery fast-path
        if (!shouldProcess()) return

        dispatchPosted(sbn)
    }

    private fun dispatchPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        // Hủy lệnh xóa pending nếu app vừa thay thế notification ID
        pendingRemovalJobs.remove(pkg)?.cancel()

        // 3. Lọc nhanh package quan tâm trước khi trích xuất RemoteViews/Bitmap
        val route = router.classifyPackage(pkg, sbn.notification.channelId)
        if (route == NotificationRoute.IGNORE) return

        // 4. Deduplication nhanh dựa trên extra text trước khi tốn CPU bitmap
        val quickHash = computeQuickTextHash(sbn)
        val fpKey = "${sbn.packageName}#${sbn.id}"
        val isDuplicateText = lastFingerprints[fpKey] == quickHash
        if (isDuplicateText && route != NotificationRoute.WAZE_CANDIDATE) {
            router.touchHeartbeat(route, pkg, sbn.postTime)
            return
        }
        lastFingerprints[fpKey] = quickHash

        scope.launch {
            val needBitmap = (route == NotificationRoute.GOOGLE_MAPS || route == NotificationRoute.WAZE_CANDIDATE)
            val snapshot = if (needBitmap) {
                withContext(bitmapDispatcher) {
                    snapshotMapper.map(applicationContext, sbn, includeRemoteViews = true, includeBitmap = true)
                }
            } else {
                snapshotMapper.map(applicationContext, sbn, includeRemoteViews = false, includeBitmap = false)
            }
            router.routeSnapshot(route, snapshot)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val pkg = sbn.packageName
        val route = router.classifyPackage(pkg, sbn.notification.channelId)
        if (route != NotificationRoute.GOOGLE_MAPS && route != NotificationRoute.WAZE_PRIMARY) return

        lastFingerprints.remove("${sbn.packageName}#${sbn.id}")

        // Chỉ phát kết thúc nếu là notification ongoing (tránh tắt dẫn đường khi xóa toast phụ)
        val wasOngoing = (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        if (!wasOngoing) return

        pendingRemovalJobs[pkg]?.cancel()
        pendingRemovalJobs[pkg] = scope.launch {
            delay(SESSION_END_GRACE_MS) // 2500ms chống chớp tắt khi app đổi ID
            router.onNavNotificationEnded(route, pkg)
        }
    }

    override fun onDestroy() {
        pendingRemovalJobs.values.forEach { it.cancel() }
        scope.cancel()
        super.onDestroy()
    }

    private fun shouldProcess(): Boolean =
        ::gatekeeper.isInitialized &&
            (gatekeeper.isWatchConnectedFast || gatekeeper.isLabBypassEnabled.value)

    private fun computeQuickTextHash(sbn: StatusBarNotification): Int {
        val extras = sbn.notification.extras
        val t = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val b = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val s = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val bg = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        return listOf(t, b, s, bg, sbn.notification.category.orEmpty()).hashCode()
    }

    companion object {
        private const val SESSION_END_GRACE_MS = 2_500L
        private val _isConnected = MutableStateFlow(false)
        val isServiceBound: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}

enum class NotificationRoute {
    GOOGLE_MAPS,
    WAZE_PRIMARY,      // Đã nằm trong whitelist tin cậy của user hoặc com.waze
    WAZE_CANDIDATE,    // Chưa whitelist, nhưng sniffer thấy dấu hiệu nghi vấn Waze Mod
    GEMINI_BARD,       // com.google.android.apps.bard
    GEMINI_GOOGLE_APP, // com.google.android.googlequicksearchbox
    IGNORE
}

/** Bộ định tuyến trung tâm chuyển NotificationSnapshot sang đúng parser và đẩy vào Fusion */
class NotificationRouter(
    private val wazeWhitelistProvider: () -> com.redmiwatch.navcopilot.bridge.waze.WazeWhitelistConfig,
    private val wazeSniffer: com.redmiwatch.navcopilot.bridge.waze.WazePackageSniffer,
    private val gmapsParser: com.redmiwatch.navcopilot.bridge.gmaps.GoogleMapsParser,
    private val wazeParser: com.redmiwatch.navcopilot.bridge.waze.WazeParser,
    private val geminiPipeline: com.redmiwatch.navcopilot.bridge.gemini.GeminiResponsePipeline,
    private val fusionEngine: com.redmiwatch.navcopilot.fusion.DualNavFusionEngine,
    private val onCandidateDetected: (String, Int) -> Unit
) {
    fun classifyPackage(pkg: String, channelId: String?): NotificationRoute {
        val wl = wazeWhitelistProvider()
        return when {
            pkg == "com.google.android.apps.maps" -> NotificationRoute.GOOGLE_MAPS
            pkg == "com.google.android.apps.bard" -> NotificationRoute.GEMINI_BARD
            pkg == "com.google.android.googlequicksearchbox" -> NotificationRoute.GEMINI_GOOGLE_APP
            wl.entries[pkg] != null &&
                wl.entries[pkg] != com.redmiwatch.navcopilot.bridge.waze.WazeTrustMode.IGNORED ->
                NotificationRoute.WAZE_PRIMARY
            wl.autoDetectEnabled && wazeSniffer.isPackageNameSuspect(pkg, channelId) ->
                NotificationRoute.WAZE_CANDIDATE
            else -> NotificationRoute.IGNORE
        }
    }

    fun routeSnapshot(route: NotificationRoute, snapshot: com.redmiwatch.navcopilot.core.model.NotificationSnapshot) {
        when (route) {
            NotificationRoute.GOOGLE_MAPS -> gmapsParser.parse(snapshot)?.let { fusionEngine.onNavigationFrame(it) }
            NotificationRoute.WAZE_PRIMARY -> dispatchWaze(snapshot, allowNav = wazeWhitelistProvider().entries[snapshot.packageName] == com.redmiwatch.navcopilot.bridge.waze.WazeTrustMode.FULL_WAZE)
            NotificationRoute.WAZE_CANDIDATE -> {
                val score = wazeSniffer.scoreNotificationSnapshot(snapshot)
                if (score >= 60) {
                    onCandidateDetected(snapshot.packageName, score)
                    dispatchWaze(snapshot, allowNav = false) // An toàn: chỉ nhận Hazard cho tới khi user xác nhận
                }
            }
            NotificationRoute.GEMINI_BARD -> extractGeminiText(snapshot)?.let { raw ->
                geminiPipeline.process(raw, com.redmiwatch.navcopilot.core.model.GeminiOrigin.NOTIFICATION_BARD)
                    .firstOrNull()?.let { fusionEngine.onGeminiCard(it) }
            }
            NotificationRoute.GEMINI_GOOGLE_APP -> extractGeminiText(snapshot)?.let { raw ->
                geminiPipeline.process(raw, com.redmiwatch.navcopilot.core.model.GeminiOrigin.NOTIFICATION_GOOGLE_APP)
                    .firstOrNull()?.let { fusionEngine.onGeminiCard(it) }
            }
            NotificationRoute.IGNORE -> Unit
        }
    }

    fun touchHeartbeat(route: NotificationRoute, pkg: String, postTimeMs: Long) {
        // Giữ timestamp online khi text không đổi giữa các tick GPS
    }

    fun onNavNotificationEnded(route: NotificationRoute, pkg: String) {
        val src = if (route == NotificationRoute.GOOGLE_MAPS) {
            com.redmiwatch.navcopilot.core.model.NavSource.GOOGLE_MAPS
        } else {
            if (pkg == "com.waze") com.redmiwatch.navcopilot.core.model.NavSource.WAZE
            else com.redmiwatch.navcopilot.core.model.NavSource.WAZE_MOD
        }
        fusionEngine.onNavSessionEnded(src)
    }

    private fun dispatchWaze(snapshot: com.redmiwatch.navcopilot.core.model.NotificationSnapshot, allowNav: Boolean) {
        when (val out = wazeParser.parse(snapshot)) {
            is com.redmiwatch.navcopilot.bridge.waze.WazeParseOutput.Hazard -> fusionEngine.onHazardAlert(out.alert)
            is com.redmiwatch.navcopilot.bridge.waze.WazeParseOutput.Navigation -> if (allowNav) fusionEngine.onNavigationFrame(out.frame)
            is com.redmiwatch.navcopilot.bridge.waze.WazeParseOutput.SpeedLimitOnly -> Unit
            null -> Unit
        }
    }

    private fun extractGeminiText(s: com.redmiwatch.navcopilot.core.model.NotificationSnapshot): String? {
        val candidate = s.bigText?.takeIf { it.length >= 20 } ?: s.text?.takeIf { it.length >= 20 } ?: return null
        if (GEMINI_NOISE_RE.containsMatchIn(candidate)) return null
        return candidate
    }

    companion object {
        private val GEMINI_NOISE_RE = Regex("(?i)(cập nhật ứng dụng|mẹo sử dụng|tip:|try asking|update available)")
    }
}
```

### 2.4. Trích xuất `RemoteViews` An toàn (Chống lỗi Android 14/15)

Trên Android 14/15, quyền truy cập reflection vào `RemoteViews.mActions` bị hạn chế (`blocked`/`greylist`). Chiến lược ưu tiên đúng chuẩn:

1. **Ưu tiên 1 (`Notification.extras`)**: Luôn đọc `EXTRA_TITLE`, `EXTRA_TITLE_BIG`, `EXTRA_TEXT`, `EXTRA_BIG_TEXT`, `EXTRA_SUB_TEXT`, `EXTRA_INFO_TEXT`, `EXTRA_TEXT_LINES`, `EXTRA_CONVERSATION_TITLE` trước.
2. **Ưu tiên 2 (Inflate an toàn bằng `createPackageContext`):** Chỉ chạy khi `extras` thiếu trường (VD: thiếu street name, thiếu ETA hoặc thiếu mũi tên rẽ). Tạo `FrameLayout` offscreen kích thước `480×240dp`, gọi `remoteViews.apply(pkgContext, container)` trong `runCatching`, duyệt đệ quy `ViewGroup`:
   - Mọi `TextView` có `visibility == View.VISIBLE` và text không rỗng -> đưa vào `remoteViewTexts` theo thứ tự tọa độ Y/X.
   - Mọi `ImageView` có drawable kích thước `>= 24×24px` -> chọn ảnh có tỷ lệ gần vuông (`0.65..1.5`) và tương phản cao nhất làm `remoteViewArrowBitmap`.
3. **Ưu tiên 3 (Fallback `Notification.Builder.recoverBuilder`):** Dùng khi `remoteViews.apply()` thất bại trên ROM tùy biến (HyperOS/OneUI), lấy được `largeIcon` chuẩn mà không crash.

```kotlin
package com.redmiwatch.navcopilot.bridge.listener

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot
import kotlin.math.max

class SbnSnapshotMapper {

    fun map(
        hostContext: Context,
        sbn: StatusBarNotification,
        includeRemoteViews: Boolean,
        includeBitmap: Boolean
    ): NotificationSnapshot {
        val n = sbn.notification
        val e = n.extras

        val largeIconBmp = if (includeBitmap) {
            extractIconBitmap(hostContext, n.getLargeIcon())
                ?: @Suppress("DEPRECATION") (e.getParcelable(Notification.EXTRA_LARGE_ICON) as? Bitmap)
                ?: (e.getParcelable(Notification.EXTRA_LARGE_ICON_BIG) as? Bitmap)
        } else null

        var rvTexts = emptyList<String>()
        var rvArrowBmp: Bitmap? = null

        val shouldInspectRv = includeRemoteViews &&
            (e.getCharSequence(Notification.EXTRA_TEXT).isNullOrBlank() ||
                e.getCharSequence(Notification.EXTRA_SUB_TEXT).isNullOrBlank() ||
                largeIconBmp == null)

        if (shouldInspectRv) {
            val extracted = safeExtractRemoteViews(hostContext, sbn.packageName, n)
            rvTexts = extracted.texts
            if (includeBitmap) rvArrowBmp = extracted.arrowBitmap
        }

        val lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

        return NotificationSnapshot(
            key = sbn.key,
            packageName = sbn.packageName,
            notificationId = sbn.id,
            channelId = n.channelId,
            postTimeMs = sbn.postTime,
            isOngoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0,
            category = n.category,
            title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim(),
            titleBig = e.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim(),
            text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim(),
            bigText = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim(),
            subText = e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim(),
            infoText = e.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.trim(),
            textLines = lines,
            conversationTitle = e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim(),
            largeIcon = largeIconBmp,
            remoteViewTexts = rvTexts,
            remoteViewArrowBitmap = rvArrowBmp
        )
    }

    private data class RemoteViewsResult(
        val texts: List<String>,
        val arrowBitmap: Bitmap?
    )

    private fun safeExtractRemoteViews(
        hostContext: Context,
        pkg: String,
        notification: Notification
    ): RemoteViewsResult {
        val viewsToTry = listOfNotNull(
            @Suppress("DEPRECATION") notification.bigContentView,
            @Suppress("DEPRECATION") notification.contentView
        )
        if (viewsToTry.isEmpty()) return RemoteViewsResult(emptyList(), null)

        val pkgCtx = runCatching {
            hostContext.createPackageContext(pkg, Context.CONTEXT_IGNORE_SECURITY)
        }.getOrElse { return RemoteViewsResult(emptyList(), null) }

        val collectedTexts = LinkedHashSet<String>()
        var bestArrow: Bitmap? = null
        var bestArrowScore = 0

        for (rv in viewsToTry) {
            runCatching {
                val root = FrameLayout(hostContext)
                val inflated = rv.apply(pkgCtx, root)
                // Measure/layout để các drawable kích thước chuẩn được resolve
                inflated.measure(
                    View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.AT_MOST)
                )
                inflated.layout(0, 0, max(1, inflated.measuredWidth), max(1, inflated.measuredHeight))

                walkViewTree(inflated, collectedTexts) { img ->
                    val score = scoreArrowCandidate(img)
                    if (score > bestArrowScore) {
                        val bmp = drawableToBitmap(img.drawable, maxDim = 96)
                        if (bmp != null) {
                            bestArrow = bmp
                            bestArrowScore = score
                        }
                    }
                }
            }
        }
        return RemoteViewsResult(collectedTexts.toList(), bestArrow)
    }

    private fun walkViewTree(
        view: View,
        outTexts: MutableSet<String>,
        onImage: (ImageView) -> Unit
    ) {
        if (view.visibility != View.VISIBLE) return
        when (view) {
            is TextView -> {
                val txt = view.text?.toString()?.trim()
                if (!txt.isNullOrEmpty() && txt.length <= 180) outTexts.add(txt)
            }
            is ImageView -> if (view.drawable != null) onImage(view)
            is ViewGroup -> {
                for (i in 0 until view.childCount) {
                    walkViewTree(view.getChildAt(i), outTexts, onImage)
                }
            }
        }
    }

    private fun scoreArrowCandidate(img: ImageView): Int {
        val w = img.measuredWidth.takeIf { it > 0 } ?: img.drawable.intrinsicWidth
        val h = img.measuredHeight.takeIf { it > 0 } ?: img.drawable.intrinsicHeight
        if (w < 24 || h < 24) return 0
        val ratio = w.toFloat() / h.toFloat()
        if (ratio !in 0.65f..1.5f) return 0
        return w * h // Ưu tiên icon mũi tên chính lớn hơn icon nhỏ phụ
    }

    private fun extractIconBitmap(context: Context, icon: Icon?): Bitmap? {
        if (icon == null) return null
        return runCatching {
            drawableToBitmap(icon.loadDrawable(context), maxDim = 128)
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: android.graphics.drawable.Drawable?, maxDim: Int): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            val src = drawable.bitmap
            return if (max(src.width, src.height) <= maxDim) {
                src.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                val scale = maxDim.toFloat() / max(src.width, src.height)
                Bitmap.createScaledBitmap(
                    src,
                    max(1, (src.width * scale).toInt()),
                    max(1, (src.height * scale).toInt()),
                    true
                )
            }
        }
        val w = drawable.intrinsicWidth.coerceIn(32, maxDim)
        val h = drawable.intrinsicHeight.coerceIn(32, maxDim)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, w, h)
        drawable.draw(canvas)
        return bmp
    }
}
```

---

## 3. Google Maps Parser & Bộ Phân loại Ảnh Mũi tên Chỉ hướng (Bitmap Classifier)

### 3.1. Giải phẫu Notification Google Maps (`com.google.android.apps.maps`)

Google Maps trên Android xuất 2 ngôn ngữ phổ biến tại Việt Nam (VN & EN) với các cấu trúc khác nhau theo phiên bản Material 2 / Material 3:

| Trường (`NotificationSnapshot`) | Mẫu Tiếng Việt (VN) | Mẫu Tiếng Anh (EN) | Ghi chú |
|---|---|---|---|
| `title` / `titleBig` | `200 m - Rẽ trái` hoặc `200 m` hoặc `1,2 km · Vào QL1A` | `200 m - Turn left` hoặc `200 m` hoặc `0.8 km · Head north` | Đôi khi **không có chữ chỉ hướng**, chỉ có khoảng cách + mũi tên ở `largeIcon`! |
| `text` / `bigText` | `Đường Nguyễn Huệ` / `Rẽ phải vào Lê Lợi` / `Tại vòng xuyến, đi theo lối ra thứ 2 vào Võ Văn Kiệt` | `Nguyễn Huệ St` / `Turn right onto Le Loi` / `At the roundabout, take the 2nd exit onto Vo Van Kiet` | Chứa tên đường & câu đầy đủ |
| `subText` / `infoText` | `12 phút • 4,5 km • Dự kiến 15:42` | `12 min · 4.5 km · 3:42 PM ETA` | Có thể nằm ở `remoteViewTexts` trên ROM rút gọn |
| `largeIcon` / `rvArrow` | Icon mũi tên trắng trên nền xanh `#0F9D58` / tối | Icon mũi tên trắng trên nền xanh / tối | **Nguồn sự thật #1** khi text không ghi rõ hướng! |
| Trạng thái đặc biệt | `Bạn đã đến đích`, `Đang tìm lại lộ trình...` | `You have arrived`, `Rerouting...` | Trigger kết thúc hoặc `REROUTING` |

### 3.2. Bảng Regex & Quy tắc Phân tích (VN & EN)

#### A. Bảng Regex Khoảng cách (`DistanceParser`)

| Nhóm | Regex (case-insensitive) | Ví dụ khớp | Quy đổi `distanceMeters` |
|---|---|---|---|
| Mét (VN/EN) | `(?i)(\d{1,4}(?:[.,]\d)?)\s*(?:m\|mét\|met\|meters?)\b` | `200 m`, `50m`, `350 mét` | `round(val)` (`200`, `50`, `350`) |
| Kilômét (VN/EN) | `(?i)(\d{1,3}(?:[.,]\d{1,2})?)\s*(?:km\|cây số\|kilometers?)\b` | `1,2 km`, `0.5 km`, `12 km` | `round(val * 1000)` (`1200`, `500`, `12000`) |
| Dặm (EN fallback) | `(?i)(\d{1,3}(?:[.,]\d{1,2})?)\s*(?:mi\|miles?)\b` | `0.5 mi` | `round(val * 1609.34)` |
| Feet (EN fallback) | `(?i)(\d{2,4})\s*(?:ft\|feet)\b` | `500 ft` | `round(val * 0.3048)` |
| Yards (EN fallback) | `(?i)(\d{2,4})\s*(?:yd\|yards?)\b` | `200 yd` | `round(val * 0.9144)` |

> **Lưu ý dấu thập phân Việt Nam:** Luôn chuẩn hóa `replace(',', '.')` trước khi `toDoubleOrNull()`, sau khi loại bỏ dấu chấm phân cách nghìn nếu khớp `\d+\.\d{3}` (VD: `1.200 m` -> `1200`).

#### B. Bảng Regex ETA / Thời gian còn lại / Quãng đường còn lại

| Trường | Regex VN | Regex EN | Kết quả |
|---|---|---|---|
| `remainingMinutes` (giờ + phút) | `(?i)(\d{1,2})\s*(?:giờ\|g\|tiếng)\s*(\d{1,2})\s*(?:phút\|p)` | `(?i)(\d{1,2})\s*(?:hr\|h\|hours?)\s*(\d{1,2})\s*(?:min\|m)` | `h * 60 + m` |
| `remainingMinutes` (chỉ phút) | `(?i)(\d{1,3})\s*(?:phút\|ph\|p)\b` | `(?i)(\d{1,3})\s*(?:min\|mins\|minutes?)\b` | `m` |
| `etaClockText` (24h) | `(?i)(?:dự kiến\|đến(?:\s*lúc)?\|eta)?\s*([01]?\d\|2[0-3]):([0-5]\d)\b` | `(?i)(?:eta\|arrive)?\s*([01]?\d\|2[0-3]):([0-5]\d)\b` | `"15:42"` |
| `etaClockText` (12h AM/PM) | — | `(?i)(0?\d\|1[0-2]):([0-5]\d)\s*(AM\|PM)` | Chuyển 24h hoặc giữ `"3:42 PM"` |

#### C. Bảng Regex Nhận diện Hướng rẽ (`ManeuverTextClassifier` — VN & EN)

Thứ tự duyệt **từ cụ thể đến tổng quát** (ví dụ kiểm tra `ROUNDABOUT_EXIT_1..5` và `SHARP_LEFT`/`SLIGHT_LEFT` trước `TURN_LEFT`):

| `ManeuverType` | Regex Tiếng Việt (VN) | Regex Tiếng Anh (EN) |
|---|---|---|
| `DESTINATION_ARRIVED` | `bạn đã đến\|đã đến nơi\|đã đến đích\|điểm đến ở bên` | `you have arrived\|arrived at\|destination is on` |
| `REROUTING` | `đang tìm lại\|đang tính lại lộ trình\|đang định tuyến lại` | `rerouting\|recalculating` |
| `ROUNDABOUT_EXIT_1` | `(?:vòng xuyến\|bùng binh).*?(?:lối ra\|ra)\s*(?:thứ\s*)?(?:1\|nhất)` | `roundabout.*?(?:1st\|first)\s*exit` |
| `ROUNDABOUT_EXIT_2` | `(?:vòng xuyến\|bùng binh).*?(?:lối ra\|ra)\s*(?:thứ\s*)?(?:2\|hai)` | `roundabout.*?(?:2nd\|second)\s*exit` |
| `ROUNDABOUT_EXIT_3` | `(?:vòng xuyến\|bùng binh).*?(?:lối ra\|ra)\s*(?:thứ\s*)?(?:3\|ba)` | `roundabout.*?(?:3rd\|third)\s*exit` |
| `ROUNDABOUT_EXIT_4` | `(?:vòng xuyến\|bùng binh).*?(?:lối ra\|ra)\s*(?:thứ\s*)?(?:4\|tư\|bốn)` | `roundabout.*?(?:4th\|fourth)\s*exit` |
| `ROUNDABOUT_EXIT_5` | `(?:vòng xuyến\|bùng binh).*?(?:lối ra\|ra)\s*(?:thứ\s*)?(?:5\|năm)` | `roundabout.*?(?:5th\|fifth)\s*exit` |
| `ROUNDABOUT_GENERIC` | `vòng xuyến\|bùng binh\|đi vào vòng xoay` | `roundabout\|rotary` |
| `U_TURN_LEFT` | `quay đầu\s*(?:sang\s*)?trái\|làm một cú quay đầu` | `make a u-?turn(?:\s*left)?\|u-?turn` |
| `U_TURN_RIGHT` | `quay đầu\s*(?:sang\s*)?phải` | `u-?turn\s*right` |
| `SHARP_LEFT` | `ngoặt gấp\s*(?:sang\s*)?trái\|rẽ ngoặt\s*trái\|quẹo gắt\s*trái` | `sharp left` |
| `SHARP_RIGHT` | `ngoặt gấp\s*(?:sang\s*)?phải\|rẽ ngoặt\s*phải\|quẹo gắt\s*phải` | `sharp right` |
| `SLIGHT_LEFT` | `chếch\s*(?:sang\s*)?trái\|đi lệch\s*(?:sang\s*)?trái\|giữ\s*(?:làn\s*)?(?:bên\s*)?trái` | `slight left\|keep left\|bear left` |
| `SLIGHT_RIGHT` | `chếch\s*(?:sang\s*)?phải\|đi lệch\s*(?:sang\s*)?phải\|giữ\s*(?:làn\s*)?(?:bên\s*)?phải` | `slight right\|keep right\|bear right` |
| `FORK_LEFT` | `ngã ba.*?trái\|rẽ nhánh\s*trái` | `fork.*?left\|take the left fork` |
| `FORK_RIGHT` | `ngã ba.*?phải\|rẽ nhánh\s*phải` | `fork.*?right\|take the right fork` |
| `MERGE_LEFT` | `nhập làn\s*(?:vào\s*)?(?:bên\s*)?trái\|hòa dòng.*?trái` | `merge\s*left` |
| `MERGE_RIGHT` | `nhập làn\s*(?:vào\s*)?(?:bên\s*)?phải\|hòa dòng.*?phải\|nhập làn` | `merge\s*right\|merge onto` |
| `RAMP_LEFT` | `lối ra\s*(?:bên\s*)?trái\|nhánh rẽ\s*trái` | `take.*?exit.*?left\|ramp.*?left` |
| `RAMP_RIGHT` | `lối ra\s*(?:bên\s*)?phải\|ra khỏi cao tốc\|lối lên` | `take.*?(?:the\s*)?exit\|ramp.*?right` |
| `TURN_LEFT` | `(?:rẽ\|quẹo)\s*(?:sang\s*)?trái` | `turn left` |
| `TURN_RIGHT` | `(?:rẽ\|quẹo)\s*(?:sang\s*)?phải` | `turn right` |
| `STRAIGHT` | `đi thẳng\|tiếp tục\s*(?:đi\s*)?thẳng\|tiếp tục theo\|đi về hướng` | `continue straight\|head\s*(?:north\|south\|east\|west)\|go straight\|continue on` |

#### D. Làm sạch Tên đường (`StreetNameCleaner`)

Regex bóc tiền tố chỉ dẫn để trên màn hình 410×502 chỉ còn tên đường súc tích:
- VN prefix strip: `^(?i)(?:rẽ\s*(?:trái|phải|ngoặt\s*\w+)|chếch\s*\w+|quay đầu|tiếp tục(?:\s*đi\s*thẳng)?|đi\s*(?:thẳng|về\s*hướng)|giữ\s*bên\s*\w+|tại\s*vòng\s*xuyến.*?lối\s*ra\s*thứ\s*\d+|nhập\s*làn)\s*(?:vào|lên|theo|sang|đến|qua|ở)?\s*`
- EN prefix strip: `^(?i)(?:turn\s*(?:slight|sharp)?\s*(?:left|right)|keep\s*(?:left|right)|make a u-turn|continue(?:\s*straight)?|head\s*\w+|merge|take\s*(?:the\s*)?\w+\s*exit)\s*(?:onto|toward|on|via|at|to)?\s*`
- Cắt bỏ phần sau dấu `•`, `·`, `|` nếu là thông tin hướng/ETA lặp lại.

---

### 3.3. Bộ Phân loại Ảnh Mũi tên Chỉ hướng (`ManeuverBitmapClassifier`)

**Vấn đề thực tế:** Trên nhiều bản Google Maps (đặc biệt bản tiếng Việt mới), `title` chỉ hiện `"150 m"`, `text` chỉ hiện `"Đường Lê Duẩn"`, hoàn toàn **không có chữ "rẽ trái" hay "rẽ phải"** — hướng rẽ nằm duy nhất trong `largeIcon` / `ImageView`.

**Giải pháp Deterministic 5 bước (tốc độ `< 4 ms`, không cần TFLite/ML, chạy 100% offline):**

```mermaid
flowchart LR
    RAW["Bitmap gốc<br/>(largeIcon / RemoteViews)"] --> CACHE{"LRU Cache<br/>64-bit dHash<br/>hit?"}
    CACHE -->|"Hit (<0.05ms)"| OUT["ClassificationResult<br/>(type, confidence)"]
    CACHE -->|"Miss"| NORM["1. Chuẩn hóa tương phản<br/>(tự nhận diện nền sáng/tối<br/>& mask tròn Google Maps)"]
    NORM --> CROP["2. Tight Bounding Box<br/>-> Grid nhị phân 32×32<br/>(padding 2px)"]
    CROP --> FEAT["3. Trích xuất đặc trưng:<br/>• IoU Template Match<br/>• 64-bit dHash + Mirror<br/>• Euler Hole Count<br/>• Exit Ray Angle (Vòng xuyến)"]
    FEAT --> SCORE["4. Fusion & Chấm điểm tin cậy<br/>(0.0..1.0)"]
    SCORE --> STORE["Lưu LRU Cache"] --> OUT
```

**Minh họa Grid 32×32 sau khi chuẩn hóa & nhận diện lỗ vòng xuyến:**

```text
   TURN_LEFT (holes = 0)        ROUNDABOUT_EXIT_2 (holes = 1)     FORK_RIGHT (holes = 0)
   . . . . . . . . . . . .      . . . . . # # . . . . .           . . . . . . . . # . . .
   . . . # . . . . . . . .      . . . . # # # # . . . .           . . . . . . . # # # . .
   . . # # . . . . . . . .      . . . . . # # . . . . .           . . . . . . # . # # . .
   . # # # # # # # # # . .      . . . . . # # . . . . .           . . . # . . . . # . . .
   . . # # . . . . . # . .      . . . # # . . # # . . .           . . # . # . . # . . . .
   . . . # . . . . . # . .      . . . # . . . . # . . .  <-- Lỗ   . . . . # . # . . . . .
   . . . . . . . . . # . .      . . . # # . . # # . . .  kín = 1  . . . . . # . . . . . .
   . . . . . . . . . # . .      . . . . . # # . . . . .           . . . . . # . . . . . .
   . . . . . . . . . # . .      . . . . . # # . . . . .           . . . . . # . . . . . .
   tip=(x=2, y=10)              exitRay=0° (đi thẳng => Exit 2)   2 nhánh trên, nhánh phải đậm hơn
```

**Quy tắc phân biệt Lối ra Vòng xuyến 1–5 (giao thông tay phải Việt Nam):**
- Khi BFS flood-fill từ 4 biên ảnh tìm thấy **đúng 1 vùng nền bị bao kín hoàn toàn** (`enclosedHoles == 1`, diện tích `>= 24 px`, tức `~2.3%` khung 32×32), ta xác nhận là vòng xuyến (`ROUNDABOUT_*`).
- Tính tâm vòng tròn `(cx, cy)` và quét tia (ray projection) ra phía ngoài bán kính `r + 3px`, bỏ qua thân mũi tên đi vào phía dưới `(160°..200°)`:
  - Tia nổi bật hướng **phải** (`45°..135°` tính từ đỉnh 12h theo chiều kim đồng hồ) → `ROUNDABOUT_EXIT_1`.
  - Tia nổi bật hướng **thẳng** (`-25°..+25°`) → `ROUNDABOUT_EXIT_2`.
  - Tia nổi bật hướng **trái** (`225°..315°` tức `-135°..-45°`) → `ROUNDABOUT_EXIT_3`.
  - Tia nổi bật hướng **quay về dưới-trái** (`200°..235°` hoặc mũi tên vòng ngược) → `ROUNDABOUT_EXIT_4`.
  - Vòng tròn + tia góc phụ bất thường hoặc >1 đoạn ngắn → `ROUNDABOUT_EXIT_5` hoặc `ROUNDABOUT_GENERIC`.

**Mã Kotlin hoàn chỉnh (`ManeuverBitmapClassifier`):**

```kotlin
package com.redmiwatch.navcopilot.bridge.gmaps

import android.graphics.Bitmap
import android.graphics.Color
import android.util.LruCache
import com.redmiwatch.navcopilot.core.model.ManeuverType
import java.util.ArrayDeque
import kotlin.math.*

data class BitmapClassification(
    val type: ManeuverType,
    val confidence: Float,    // 0.0..1.0
    val dHash: Long,
    val enclosedHoles: Int
)

/**
 * Bộ phân loại icon mũi tên dẫn đường Google Maps 100% offline.
 * Hoạt động dựa trên: Normalized 32x32 Binary Grid + Template IoU + 64-bit dHash
 * + Horizontal Symmetry Guard + Euler Hole Count cho Vòng xuyến.
 */
class ManeuverBitmapClassifier(
    private val templates: Map<ManeuverType, BooleanArray> = CanonicalArrowTemplates.all32x32()
) {
    private val cache = LruCache<Long, BitmapClassification>(64)

    fun classify(bitmap: Bitmap?): BitmapClassification {
        if (bitmap == null || bitmap.isRecycled || bitmap.width < 12 || bitmap.height < 12) {
            return BitmapClassification(ManeuverType.UNKNOWN, 0f, 0L, 0)
        }

        val quickHash = computeDHash64(bitmap)
        cache.get(quickHash)?.let { return it }

        // 1. Chuyển grayscale + tự nhận diện nền sáng/tối từ 4 góc
        val scaled = if (bitmap.width != 64 || bitmap.height != 64) {
            Bitmap.createScaledBitmap(bitmap, 64, 64, true)
        } else bitmap

        val gray = IntArray(64 * 64)
        val pixels = IntArray(64 * 64)
        scaled.getPixels(pixels, 0, 64, 0, 0, 64, 64)
        if (scaled !== bitmap) scaled.recycle()

        var transparentCount = 0
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a < 40) {
                transparentCount++
                gray[i] = -1 // đánh dấu trong suốt
            } else {
                gray[i] = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)).toInt()
            }
        }

        val foregroundMask = buildForegroundMask(gray, transparentCount > 300)

        // 2. Tight bounding box & chuẩn hóa vào lưới 32x32 (lề 2px)
        val grid = normalizeTo32x32(foregroundMask, srcSize = 64, padding = 2)
            ?: return BitmapClassification(ManeuverType.UNKNOWN, 0f, quickHash, 0)

        // 3. Đếm lỗ kín để nhận diện chắc chắn vòng xuyến
        val holes = countEnclosedHoles(grid, size = 32)
        if (holes >= 1) {
            val rbType = classifyRoundaboutExit(grid, size = 32)
            val result = BitmapClassification(rbType, confidence = 0.86f, quickHash, holes)
            cache.put(quickHash, result)
            return result
        }

        // 4. So khớp IoU có trọng số nửa trái/phải với bộ template chuẩn (chống lật L/R)
        var bestType = ManeuverType.UNKNOWN
        var bestScore = 0f
        var secondScore = 0f

        for ((type, tpl) in templates) {
            if (type.name.startsWith("ROUNDABOUT_")) continue
            val iou = computeIoU(grid, tpl)
            val lrBalanceMatch = computeLeftRightBalanceScore(grid, tpl)
            val score = 0.78f * iou + 0.22f * lrBalanceMatch
            if (score > bestScore) {
                secondScore = bestScore
                bestScore = score
                bestType = type
            } else if (score > secondScore) {
                secondScore = score
            }
        }

        // Margin bonus nếu ứng viên #1 tách biệt rõ so với #2
        val margin = (bestScore - secondScore).coerceAtLeast(0f)
        val finalConfidence = (bestScore + margin * 0.5f).coerceIn(0f, 1f)

        val result = BitmapClassification(
            type = if (finalConfidence >= MIN_CONFIDENCE) bestType else ManeuverType.UNKNOWN,
            confidence = finalConfidence,
            dHash = quickHash,
            enclosedHoles = holes
        )
        cache.put(quickHash, result)
        return result
    }

    private fun buildForegroundMask(gray: IntArray, hasAlphaCutout: Boolean): BooleanArray {
        val mask = BooleanArray(64 * 64)
        if (hasAlphaCutout) {
            for (i in gray.indices) mask[i] = gray[i] >= 0
            return mask
        }
        // Đo độ sáng trung bình viền trong (loại bỏ góc bo tròn)
        val sampleCoords = listOf(
            Pair(8, 8), Pair(55, 8), Pair(8, 55), Pair(55, 55),
            Pair(32, 6), Pair(6, 32), Pair(57, 32), Pair(32, 57)
        )
        val bgMean = sampleCoords.map { gray[it.second * 64 + it.first].coerceAtLeast(0) }.average()
        val threshold = 48.0
        for (y in 0 until 64) {
            for (x in 0 until 64) {
                // Bỏ 4 góc ngoài hình tròn bán kính 31px để tránh artifact nền badge
                val dx = x - 31.5
                val dy = y - 31.5
                if (dx * dx + dy * dy > 31.5 * 31.5) continue
                val idx = y * 64 + x
                val lum = gray[idx]
                if (lum >= 0 && abs(lum - bgMean) > threshold) {
                    mask[idx] = true
                }
            }
        }
        return mask
    }

    private fun normalizeTo32x32(src: BooleanArray, srcSize: Int, padding: Int): BooleanArray? {
        var minX = srcSize; var minY = srcSize; var maxX = -1; var maxY = -1
        for (y in 0 until srcSize) {
            for (x in 0 until srcSize) {
                if (src[y * srcSize + x]) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return null
        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val span = max(bw, bh).toFloat()
        val inner = (32 - padding * 2).toFloat()
        val scale = inner / span
        val offsetX = padding + (inner - bw * scale) / 2f
        val offsetY = padding + (inner - bh * scale) / 2f

        val dst = BooleanArray(32 * 32)
        for (y in 0 until 32) {
            for (x in 0 until 32) {
                val sx = (minX + (x - offsetX) / scale).toInt()
                val sy = (minY + (y - offsetY) / scale).toInt()
                if (sx in 0 until srcSize && sy in 0 until srcSize) {
                    dst[y * 32 + x] = src[sy * srcSize + sx]
                }
            }
        }
        return dst
    }

    /** Flood-fill từ biên ngoài để đếm số vùng trống kín (lỗ vòng xuyến) */
    private fun countEnclosedHoles(grid: BooleanArray, size: Int): Int {
        val visited = BooleanArray(size * size)
        val q = ArrayDeque<Int>()
        fun pushIfEmpty(x: Int, y: Int) {
            if (x !in 0 until size || y !in 0 until size) return
            val i = y * size + x
            if (!visited[i] && !grid[i]) {
                visited[i] = true
                q.add(i)
            }
        }
        for (k in 0 until size) {
            pushIfEmpty(k, 0); pushIfEmpty(k, size - 1)
            pushIfEmpty(0, k); pushIfEmpty(size - 1, k)
        }
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            val x = cur % size; val y = cur / size
            pushIfEmpty(x - 1, y); pushIfEmpty(x + 1, y)
            pushIfEmpty(x, y - 1); pushIfEmpty(x, y + 1)
        }
        var holes = 0
        for (y in 1 until size - 1) {
            for (x in 1 until size - 1) {
                val idx = y * size + x
                if (!visited[idx] && !grid[idx]) {
                    var area = 0
                    val hq = ArrayDeque<Int>()
                    visited[idx] = true; hq.add(idx)
                    while (hq.isNotEmpty()) {
                        val c = hq.removeFirst()
                        area++
                        val cx = c % size; val cy = c / size
                        for ((nx, ny) in arrayOf(cx - 1 to cy, cx + 1 to cy, cx to cy - 1, cx to cy + 1)) {
                            if (nx in 0 until size && ny in 0 until size) {
                                val ni = ny * size + nx
                                if (!visited[ni] && !grid[ni]) { visited[ni] = true; hq.add(ni) }
                            }
                        }
                    }
                    if (area >= MIN_ROUNDABOUT_HOLE_PIXELS) holes++
                }
            }
        }
        return holes
    }

    /** Xác định lối ra 1-5 theo góc tia nổi bật ngoài vòng tròn (giao thông tay phải VN) */
    private fun classifyRoundaboutExit(grid: BooleanArray, size: Int): ManeuverType {
        // Bỏ qua vùng thân đi vào (phía đáy, góc 155°..205° tính từ 12h theo chiều kim đồng hồ)
        val cx = size / 2f
        val cy = size / 2f
        var bestAngleDeg = -1
        var bestMass = 0

        for (deg in 0 until 360 step 10) {
            if (deg in 155..205) continue
            val rad = Math.toRadians((deg - 90).toDouble())
            var mass = 0
            for (r in 9..15) {
                val x = (cx + cos(rad) * r).roundToInt()
                val y = (cy + sin(rad) * r).roundToInt()
                if (x in 0 until size && y in 0 until size && grid[y * size + x]) mass++
            }
            if (mass > bestMass) {
                bestMass = mass
                bestAngleDeg = deg
            }
        }

        return when {
            bestMass < 3 -> ManeuverType.ROUNDABOUT_GENERIC
            bestAngleDeg in 45..135 -> ManeuverType.ROUNDABOUT_EXIT_1
            bestAngleDeg in 330..360 || bestAngleDeg in 0..30 -> ManeuverType.ROUNDABOUT_EXIT_2
            bestAngleDeg in 235..315 -> ManeuverType.ROUNDABOUT_EXIT_3
            bestAngleDeg in 206..234 -> ManeuverType.ROUNDABOUT_EXIT_4
            bestAngleDeg in 136..154 -> ManeuverType.ROUNDABOUT_EXIT_5
            else -> ManeuverType.ROUNDABOUT_GENERIC
        }
    }

    private fun computeIoU(a: BooleanArray, b: BooleanArray): Float {
        var inter = 0; var union = 0
        for (i in a.indices) {
            if (a[i] && b[i]) inter++
            if (a[i] || b[i]) union++
        }
        return if (union == 0) 0f else inter.toFloat() / union.toFloat()
    }

    private fun computeLeftRightBalanceScore(a: BooleanArray, b: BooleanArray): Float {
        fun leftRatio(g: BooleanArray): Float {
            var left = 0; var total = 0
            for (y in 0 until 20) { // Chỉ tính nửa trên nơi đầu mũi tên hướng về
                for (x in 0 until 32) {
                    if (g[y * 32 + x]) { total++; if (x < 16) left++ }
                }
            }
            return if (total == 0) 0.5f else left.toFloat() / total
        }
        return (1f - abs(leftRatio(a) - leftRatio(b)) * 2f).coerceIn(0f, 1f)
    }

    /** 64-bit Perceptual Difference Hash trên ảnh 9x8 */
    fun computeDHash64(bitmap: Bitmap): Long {
        val small = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val c1 = small.getPixel(x, y)
                val c2 = small.getPixel(x + 1, y)
                val l1 = 0.299 * Color.red(c1) + 0.587 * Color.green(c1) + 0.114 * Color.blue(c1)
                val l2 = 0.299 * Color.red(c2) + 0.587 * Color.green(c2) + 0.114 * Color.blue(c2)
                if (l1 > l2) hash = hash or (1L shl bit)
                bit++
            }
        }
        small.recycle()
        return hash
    }

    companion object {
        private const val MIN_CONFIDENCE = 0.58f
        private const val MIN_ROUNDABOUT_HOLE_PIXELS = 24 // ~2.3% trên lưới 32x32
    }
}

/** Placeholder factory sinh template nhị phân 32x32 bằng android.graphics.Path ở startup */
object CanonicalArrowTemplates {
    fun all32x32(): Map<ManeuverType, BooleanArray> = emptyMap() // Vẽ vector chuẩn cho 16 hình non-roundabout (gồm STRAIGHT..RAMP_RIGHT và DESTINATION_ARRIVED)
}
```

### 3.4. Quy tắc Hợp nhất `Text` + `Bitmap` trong `GoogleMapsParser`

| Tình huống | Kết quả chọn `ManeuverType` | Độ tin cậy |
|---|---|---|
| Text khớp `ROUNDABOUT_EXIT_1..5` tường minh | Ưu tiên **Text** | `0.98f` |
| Text khớp rõ `TURN_LEFT/RIGHT`, `U_TURN`, `DESTINATION_ARRIVED` | Ưu tiên **Text** (cross-check Bitmap nếu lệch nặng → cảnh báo log) | `0.95f` |
| Text **thiếu từ chỉ hướng** (chỉ `"200 m / Nguyễn Huệ"`) & Bitmap `>= 0.72f` | Dùng **Bitmap Classifier** | `bitmap.confidence` |
| Text mờ nhạt (`STRAIGHT` do fallback `"đi về hướng"`) & Bitmap báo `TURN_LEFT/RIGHT/FORK` `>= 0.78f` | Ghi đè bằng **Bitmap Classifier** | `bitmap.confidence` |
| Cả Text lẫn Bitmap đều `UNKNOWN` | Giữ `lastKnownManeuver` nếu cùng `streetName` trong vòng `8 s`, ngược lại trả `UNKNOWN` | `0.35f` |

---

## 4. Waze & Waze Mod Dynamic Sniffer (Nhận diện Biến thể Mod & Tách Cảnh báo)

### 4.1. Thách thức với Waze Mod tại Việt Nam

Người dùng xe máy/ô tô Việt Nam thường cài bản **Waze Mod** (RVX/ReVanced, Waze Mod giọng đọc Việt, bản clone Dual App / Parallel Space để chạy song song). Các APK này thay đổi:
- `packageName`: `com.waze`, `app.rvx.waze`, `com.waze.mod`, `com.waze.vip`, `com.waze.clone`, `org.waze.vn`, `com.lbe.parallel...`
- Tên hiển thị ứng dụng & `channelId`: đôi khi giữ nguyên `waze_nav` / `alerts`, đôi khi đổi thành tên tùy biến.

Vì vậy **tuyệt đối không hardcode duy nhất `"com.waze"`**. Hệ thống kết hợp **Auto-Detect Package Sniffer** + **User Whitelist Picker**.

### 4.2. Thuật toán Chấm điểm Nhận diện Động (`WazePackageSniffer`, thang 0–100)

| Tín hiệu kiểm tra | Điều kiện khớp | Điểm cộng |
|---|---|---|
| **Package Name Heuristic** | `pkg == "com.waze"` (+50) / chứa `waze` hoặc `rvx.waze` hoặc `waze_mod` (+35) | `35–50` |
| **App Label / Metadata** | `appLabel` chứa `waze` (+20); manifest meta-data / activity class chứa `FreeMapApp` hoặc `waze` (+25) | `20–45` |
| **Notification Channel ID / Name** | Khớp `waze\|speedcam\|navigation\|alerts\|traffic\|driving\|cảnh báo` | `+25` |
| **Notification Content Signature** | Xuất hiện cụm đặc trưng Waze: `Cảnh sát phía trước`, `Police reported ahead`, `Bắn tốc độ`, `Phạt nguội`, `Red light camera`, `Đã báo cáo`, `reported ahead` | `+30` |
| **Cyan Signature Hue (Icon)** | `smallIcon`/`largeIcon` có >= 18% pixel mang dải xanh cyan đặc trưng Waze (`H ∈ [185°, 205°]`, `S > 0.55`) | `+15` |

- **Ngưỡng `>= 60`:** Tự động nhận diện là `WazeVariantInfo` (`autoDetected = true`), đề xuất thêm vào Whitelist và tự hoạt động ngay khi người dùng bật `Auto-Detect`.
- **Ngưỡng `40..59`:** Đưa vào nhóm **"Ứng dụng nghi vấn (Cần xác nhận)"** trong Whitelist Picker để người dùng duyệt 1 chạm.
- **Nhận diện qua Notification trực tiếp:** Nếu người dùng cài một bản clone tên cực lạ (VD: `com.custom.nav2026`), ngay lần đầu nó bắn cảnh báo `"Phạt nguội phía trước"`, sniffer vẫn chấm điểm Content + Channel + Cyan Hue >= 60 và bật toast gợi ý ghim vào Whitelist!

### 4.3. Kotlin Data Models & `WazePackageSniffer`

```kotlin
package com.redmiwatch.navcopilot.bridge.waze

import android.content.Context
import android.content.pm.PackageManager
import com.redmiwatch.navcopilot.core.model.NotificationSnapshot

enum class WazeTrustMode {
    /** Tự động dùng làm cả dẫn đường (khi GG Maps tắt) lẫn nguồn cảnh báo tốc độ/nguy hiểm */
    FULL_WAZE,
    /** Chỉ trích xuất cảnh báo Hazard / Bắn tốc độ / Phạt nguội (không bao giờ chiếm turn-by-turn) */
    HAZARD_ONLY,
    /** Người dùng bỏ qua */
    IGNORED
}

data class WazeVariantInfo(
    val packageName: String,
    val appLabel: String,
    val versionName: String?,
    val confidenceScore: Int,            // 0..100
    val detectionSignals: List<String>,  // Lý do khớp để hiện minh bạch trên UI
    val isOfficialWaze: Boolean,
    val trustMode: WazeTrustMode,
    val isAutoDetected: Boolean,
    val lastNotificationMs: Long = 0L
)

data class WazeWhitelistConfig(
    val autoDetectEnabled: Boolean = true,
    val preferredPrimaryPackage: String? = null,
    val entries: Map<String, WazeTrustMode> = mapOf("com.waze" to WazeTrustMode.FULL_WAZE)
)

class WazePackageSniffer(private val context: Context) {

    /** Quét toàn bộ app đã cài để đổ vào User Whitelist Picker */
    fun scanInstalledVariants(config: WazeWhitelistConfig): List<WazeVariantInfo> {
        val pm = context.packageManager
        val packages = runCatching {
            pm.getInstalledPackages(PackageManager.GET_META_DATA)
        }.getOrDefault(emptyList())

        return packages.mapNotNull { pkgInfo ->
            val pkg = pkgInfo.packageName
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val label = pm.getApplicationLabel(appInfo).toString()
            val signals = mutableListOf<String>()
            var score = 0

            when {
                pkg == "com.waze" -> { score += 50; signals.add("Gói chính thức com.waze") }
                WAZE_PKG_REGEX.containsMatchIn(pkg) -> { score += 35; signals.add("Tên gói khớp Waze/Mod") }
            }
            if (label.contains("waze", ignoreCase = true)) {
                score += 20; signals.add("Tên app chứa 'Waze'")
            }
            val metaKeys = appInfo.metaData?.keySet()?.joinToString(" ").orEmpty()
            if (metaKeys.contains("waze", ignoreCase = true) ||
                metaKeys.contains("freemap", ignoreCase = true)
            ) {
                score += 25; signals.add("Metadata chứa chữ ký Waze")
            }

            val savedMode = config.entries[pkg]
            if (score < 40 && savedMode == null) return@mapNotNull null

            WazeVariantInfo(
                packageName = pkg,
                appLabel = label,
                versionName = pkgInfo.versionName,
                confidenceScore = score.coerceAtMost(100),
                detectionSignals = signals,
                isOfficialWaze = pkg == "com.waze",
                trustMode = savedMode ?: if (score >= 60) WazeTrustMode.FULL_WAZE else WazeTrustMode.HAZARD_ONLY,
                isAutoDetected = score >= 60
            )
        }.sortedByDescending { it.confidenceScore }
    }

    /** Lọc nhanh ở NLS hot-path trước khi tạo NotificationSnapshot */
    fun isPackageNameSuspect(pkg: String, channelId: String?): Boolean =
        WAZE_PKG_REGEX.containsMatchIn(pkg) ||
            (channelId != null && WAZE_CHANNEL_REGEX.containsMatchIn(channelId))

    /** Chấm điểm runtime trên từng notification đối với package chưa nằm trong whitelist */
    fun scoreNotificationSnapshot(snapshot: NotificationSnapshot): Int {
        var score = 0
        val combined = buildString {
            append(snapshot.title.orEmpty()).append(' ')
            append(snapshot.text.orEmpty()).append(' ')
            append(snapshot.bigText.orEmpty()).append(' ')
            append(snapshot.remoteViewTexts.joinToString(" "))
        }
        if (WAZE_PKG_REGEX.containsMatchIn(snapshot.packageName)) score += 35
        if (snapshot.channelId != null && WAZE_CHANNEL_REGEX.containsMatchIn(snapshot.channelId)) score += 25
        if (WAZE_CONTENT_REGEX.containsMatchIn(combined)) score += 30
        if (snapshot.largeIcon != null && hasWazeCyanSignature(snapshot.largeIcon)) score += 15
        return score.coerceAtMost(100)
    }

    private fun hasWazeCyanSignature(bmp: android.graphics.Bitmap): Boolean {
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, 24, 24, false)
        val hsv = FloatArray(3)
        var hits = 0
        for (y in 0 until 24) {
            for (x in 0 until 24) {
                android.graphics.Color.colorToHSV(small.getPixel(x, y), hsv)
                if (hsv[0] in 185f..205f && hsv[1] > 0.55f && hsv[2] > 0.55f) hits++
            }
        }
        small.recycle()
        return hits >= (24 * 24 * 0.18f)
    }

    companion object {
        private val WAZE_PKG_REGEX = Regex("(?i)(waze|rvx\\.waze|waze[_.-]?mod|waze[_.-]?clone)")
        private val WAZE_CHANNEL_REGEX = Regex("(?i)(waze|speed|camera|hazard|alerts?|traffic|driving|nav)")
        private val WAZE_CONTENT_REGEX = Regex(
            "(?i)(police reported|cảnh sát phía trước|bắn tốc độ|phạt nguội|speed camera|red light camera|reported ahead|đã báo cáo|waze)"
        )
    }
}

/** Kết quả đầu ra đã tách biệt giữa Cảnh báo Nguy hiểm và Hướng dẫn rẽ Waze */
sealed class WazeParseOutput {
    data class Hazard(val alert: com.redmiwatch.navcopilot.core.model.HazardAlert) : WazeParseOutput()
    data class Navigation(val frame: com.redmiwatch.navcopilot.core.model.NavigationFrame) : WazeParseOutput()
    data class SpeedLimitOnly(val limitKmh: Int) : WazeParseOutput()
}
```

### 4.4. Tách Hướng dẫn Rẽ (Turn Guidance) khỏi Cảnh báo Nguy hiểm Cao (High-Priority Hazards)

`WazeParser` phân loại mỗi thông báo Waze thành `WazeParseOutput`:
- `WazeParseOutput.Hazard(alert: HazardAlert)` — luôn ưu tiên kiểm tra **TRƯỚC** turn-by-turn để không bao giờ bỏ sót cảnh báo bắn tốc độ/phạt nguội!
- `WazeParseOutput.Navigation(frame: NavigationFrame)` — dùng khi Google Maps không chạy hoặc chế độ `WAZE_ONLY`.
- `WazeParseOutput.SpeedLimitOnly(limitKmh: Int)` — cập nhật giới hạn tốc độ thực từ Waze vào `SpeedTelemetry`.

#### Bảng Regex Cảnh báo Waze / Waze Mod (VN & EN)

| `HazardType` | Emoji & Tiêu đề ngắn Watch | Regex Tiếng Việt (VN) | Regex Tiếng Anh (EN) | `isCritical` (`PREEMPT_IMMEDIATE`) |
|---|---|---|---|---|
| `POLICE_TRAP` | `🚓 BẮN TỐC ĐỘ` | `bắn tốc độ\|cảnh sát\|csgt\|chốt (?:công an\|csgt\|cảnh sát)\|công an` | `police(?:\s*reported)?\|speed trap\|cop(?:s)?\s*ahead` | **`true`** |
| `RED_LIGHT_CAMERA` | `📸 PHẠT NGUỘI` | `phạt nguội\|camera (?:đèn đỏ\|giao thông\|giám sát)\|cam phạt nguội` | `red light camera\|traffic camera\|red-light cam` | **`true`** |
| `SPEED_CAMERA` | `📸 CAM TỐC ĐỘ` | `camera (?:bắn\s*)?tốc độ\|cam tốc độ\|máy bắn tốc độ` | `speed camera\|speed cam\|average speed` | **`true`** |
| `OVERSPEED_LIMIT` | `🚨 QUÁ TỐC ĐỘ` | `vượt quá tốc độ\|quá tốc độ\|giới hạn tốc độ` | `over speed limit\|speeding\|exceeding limit` | **`true`** |
| `ACCIDENT` | `⚠️ TAI NẠN` | `tai nạn\|va chạm\|sự cố giao thông` | `accident\|crash\|collision` | **`true`** |
| `POTHOLE_ROAD_HAZARD` | `⚠️ Ổ GÀ / NGUY HIỂM` | `ổ gà\|chướng ngại vật\|vật cản\|thi công\|đường xấu\|ngập nước\|công trường\|đóng đường` | `pothole\|object on road\|road hazard\|construction\|road closed\|flood` | **`true`** |
| `STOPPED_VEHICLE` | `🛑 XE DỪNG` | `xe dừng\|xe hỏng\|xe đậu trên làn\|xe chết máy` | `car stopped\|stopped vehicle\|vehicle on shoulder` | `true` (nếu `<= 400m`) |
| `HEAVY_TRAFFIC` | `🚗 KẸT XE` | `kẹt xe\|ùn tắc\|giao thông đông\|di chuyển chậm\|đứng yên` | `heavy traffic\|traffic jam\|standstill\|slowdown\|congestion` | `false` (`ADVISORY_LOW` nếu `> 500m`, `true` nếu `< 300m`) |
| `RAILROAD_OR_TOLL` | `🚧 ĐƯỜNG SẮT / TRẠM` | `đường sắt\|đường tàu\|trạm thu phí\|bot` | `railroad crossing\|toll booth\|toll` | `false` |

> **Trích xuất giới hạn tốc độ kèm cảnh báo:** Regex `(?i)(?:giới hạn|tốc độ tối đa|speed limit|limit)\s*(\d{2,3})\s*(?:km/?h)?` — VD: `"Camera phạt nguội phía trước 300m • Giới hạn 50 km/h"` -> `HazardAlert(type=RED_LIGHT_CAMERA, distanceMeters=300, speedLimitKmh=50)`.

**Cơ chế chống lặp Hazard (`HazardDeduplicator`):**
- Key: `"${alert.type.name}|${alert.streetOrContext.lowercase().take(24)}"`.
- **Cooldown 45 giây** nếu khoảng cách không thay đổi đáng kể (tránh dừng đèn đỏ ngay trước camera phạt nguội bị rung liên tục).
- **Re-fire ngay lập tức** nếu phát hiện cùng loại camera nhưng khoảng cách từ `> 300m` tụt xuống `<= 200m` (nhắc lần chốt an toàn trước vạch camera!).

---

## 5. Google Gemini Bridge (Strip Markdown, Chunk Thẻ 410×502 & Trích xuất POI 1 chạm)

### 5.1. Đa đường vào (Multi-Entry Capture)

Google Gemini có 3 đường truyền dữ liệu vào `GeminiBridge` — tất cả hội tụ vào một `GeminiResponsePipeline` duy nhất:

1. **NotificationListener:** Bắt notification từ `com.google.android.apps.bard` (app Gemini chính thức) và `com.google.android.googlequicksearchbox` (Google App / Assistant / Overlay). Lọc bỏ thông báo rác (nhắc cập nhật, mẹo vặt, thời tiết chung không do user hỏi) bằng blacklist regex.
2. **Android Share Sheet (`ACTION_SEND`, `text/plain`):** Khi Gemini đang mở toàn màn hình, Android/Gemini không tạo notification — người dùng chạm *Chia sẻ -> Gửi tới Redmi Watch 5 Lite*, toàn bộ văn bản đi thẳng vào pipeline.
3. **Direct Bridge từ `WristVoiceBridge` (Module 03):** Khi user kích hoạt Gemini từ cổ tay (qua nút Media Next `⏭️` hoặc danh bạ `"🤖 Gemini"`), Module 03 gửi thẳng response text vào `GeminiResponsePipeline.process(origin = ASSIST_VOICE_BRIDGE)`.

### 5.2. Pipeline Strip Markdown (`MarkdownWatchSanitizer`)

Màn hình Redmi Watch 5 Lite (SiFli HyperOS RTOS) **không render Markdown** và có nguy cơ hiện ký tự lỗi `□` (tofu) nếu giữ ký tự Unicode lạ (như Mathematical Bold `𝐚𝐛𝐜`). Thứ tự xử lý bắt buộc:

| Bước | Mục tiêu | Regex / Phép biến đổi | Ví dụ trước → sau |
|---|---|---|---|
| 1 | Xóa khối code dài | ```` ```[\s\S]*?``` ```` → ` [Mã code] ` | ```` ```kt\n...\n``` ```` → `[Mã code]` |
| 2 | Bỏ HTML tags | `<[^>]+>` → `""` | `<br/>` → `"\n"` |
| 3 | Chuyển link Markdown | `\[([^\]]+)\]\((https?://[^\)]+)\)` → `$1` | `[Google Maps](https://...)` → `Google Maps` |
| 4 | Rút gọn URL thô | `https?://\S+` → `""` (giữ riêng `maps.app.goo.gl` cho POI extractor!) | `Xem tại https://abc.com/x` → `Xem tại` |
| 5 | Header Markdown | `(?m)^#{1,6}\s*(.+)$` → `"▸ $1"` | `## Quán phở ngon` → `▸ Quán phở ngon` |
| 6 | Bold / Italic / Strike / Code inline | `(\*\*\|__\|~~\|`)(.+?)\1`, `(?<!\*)\*([^\*\n]+)\*(?!\*)` → `$2` / `$1` | `**Phở Hòa**` → `Phở Hòa` |
| 7 | Bullet list | `(?m)^\s*[-*+]\s+` → `"• "` | `- Mở cửa 6h` → `• Mở cửa 6h` |
| 8 | Bảng Markdown | Bỏ dòng separator `\|[-:\s\|]+\|`; thay `\|` giữa ô thành ` · ` | `\| Phở \| 50k \|` → `Phở · 50k` |
| 9 | Chuẩn hóa dấu câu & khoảng trắng | Smart quotes, em-dash, `NBSP`, >2 newline liên tiếp → `\n\n` | `"A  —  B"` → `"A - B"` |
| 10 | Glyph Sanitizer Hook (Module 03) | Lọc ZWJ/variation selector lỗi, thay emoji không hỗ trợ bằng ASCII an toàn | Zero `□` tofu trên 410×502! |

### 5.3. Chunking Thẻ Đọc 410×502 (`GeminiCardChunker`)

- Cấu hình lấy từ `WatchCardLayoutProfile` (mặc định: **28 cột hiển thị/dòng**, **6 dòng nội dung/thẻ**, tối đa **5 thẻ** mỗi câu trả lời khi đang chạy xe).
- Emoji được tính độ rộng = `emojiWidthUnits` (mặc định `2` cột) và **tuyệt đối không cắt giữa UTF-16 surrogate pair** (dùng `BreakIterator.getCharacterInstance()` hoặc code point iteration).
- Ưu tiên cắt trang theo thứ tự: `\n\n` (đoạn văn) → dấu hết câu (`. `, `! `, `? `) → dấu `;` / `,` → khoảng trắng cuối dòng.
- Đầu mỗi thẻ luôn gắn tiêu đề ngắn `GEMINI (1/3)` để người dùng biết còn trang sau.

### 5.4. Trích xuất Thực thể POI / Địa chỉ & 1-Tap Handoff (`PoiEntityExtractor`)

Khi người dùng hỏi Gemini *"Tìm quán phở ngon gần Quận 1"* hoặc *"Tiệm sửa xe máy mở đêm gần đây"*, app tự động tách địa điểm và hiển thị nút 1 chạm ngay trên HUD điện thoại/tablet (hoặc action nhanh) để bắn thẳng sang **Google Maps (`mode=l` xe máy)** hoặc **Waze Mod**.

| Loại Thực thể | Regex / Pattern | Ví dụ bắt được | Độ tin cậy |
|---|---|---|---|
| **Tọa độ số** | `(-?\d{1,2}\.\d{4,7})\s*,\s*(-?\d{1,3}\.\d{4,7})` | `10.7769, 106.7009` | `0.98` |
| **Link Google Maps** | `https?://(?:maps\.app\.goo\.gl/\S+\|(?:www\.)?google\.com/maps\S+)` | `https://maps.app.goo.gl/xyz123` | `0.96` |
| **Địa chỉ số nhà VN** | `(?i)(?:số\s*)?\d{1,4}(?:/\d{1,3})?[A-Za-z]?\s+(?:đường\|phố\|ngõ\|hẻm\|đại lộ\|ql\|dt)?\s*[A-ZĐÀ-Ỹ][^.,;\n]{3,42}(?:,\s*(?:p\.?\|phường\|q\.?\|quận\|h\.?\|huyện\|tx\.?\|tp\.?\|tỉnh)[^.,;\n]{2,28}){0,3}` | `260C Pasteur, Phường Võ Thị Sáu, Quận 3` | `0.90` |
| **Tên địa điểm in đậm trước địa chỉ** | `\*\*([^*]{3,48})\*\*` (giữ **trước** bước strip markdown!) đứng liền kề dòng địa chỉ hoặc sau số thứ tự `1. ` | `Phở Hòa Pasteur` | `0.85` |
| **Từ khóa POI VN + Tên riêng** | `(?i)(quán\|tiệm\|cà phê\|coffee\|cây xăng\|trạm sạc\|bệnh viện\|nhà thuốc\|gara\|sửa xe\|atm\|chợ\|trường\|sân bay\|bến xe\|siêu thị)\s+[A-ZĐÀ-Ỹ0-9][^.,;\n]{2,36}` | `Cây xăng Petrolimex Điện Biên Phủ` | `0.78` |

**Mã Kotlin `GeminiBridge`, `MarkdownWatchSanitizer`, `GeminiCardChunker` & `DestinationHandoffBuilder`:**

```kotlin
package com.redmiwatch.navcopilot.bridge.gemini

import android.content.Intent
import android.net.Uri
import com.redmiwatch.navcopilot.core.model.*
import java.util.UUID

class MarkdownWatchSanitizer {
    /** Giữ lại nguyên văn bold & URL map trước khi strip để POI extractor sử dụng */
    fun sanitize(raw: String, glyphFilter: (String) -> String = { it }): String {
        var s = raw
            .replace(CODE_BLOCK_RE, " [Mã code] ")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(HTML_TAG_RE, "")
            .replace(MD_LINK_RE, "$1")
            .replace(RAW_URL_RE, "")
            .replace(MD_TABLE_SEP_RE, "")
            .replace(MD_HEADER_RE, "▸ $1")
            .replace(MD_BOLD_RE, "$2")
            .replace(MD_ITALIC_RE, "$1")
            .replace(MD_BULLET_RE, "• ")
            .replace(Regex("[“”„]"), "\"")
            .replace(Regex("[‘’]"), "'")
            .replace(Regex("[–—]"), "-")
            .replace('\u00A0', ' ')

        // Chuẩn hóa bảng Markdown còn lại: "| A | B |" -> "A · B"
        s = s.lines().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
                trimmed.trim('|').split('|').joinToString(" · ") { it.trim() }
            } else trimmed
        }
        s = s.replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
        return glyphFilter(s)
    }

    companion object {
        private val CODE_BLOCK_RE = Regex("```[\\s\\S]*?```")
        private val HTML_TAG_RE = Regex("<[^>]+>")
        private val MD_LINK_RE = Regex("\\[([^\\]]+)]\\((https?://[^)]+)\\)")
        private val RAW_URL_RE = Regex("https?://\\S+")
        private val MD_TABLE_SEP_RE = Regex("(?m)^\\s*\\|[-:\\s|]+\\|\\s*$")
        private val MD_HEADER_RE = Regex("(?m)^#{1,6}\\s*(.+)$")
        private val MD_BOLD_RE = Regex("(\\*\\*|__|~~|`)(.+?)\\1")
        private val MD_ITALIC_RE = Regex("(?<!\\*)\\*([^\\*\\n]+)\\*(?!\\*)")
        private val MD_BULLET_RE = Regex("(?m)^\\s*[-*+]\\s+")
    }
}

class GeminiCardChunker(
    private val profile: WatchCardLayoutProfile = WatchCardLayoutProfile()
) {
    fun chunk(
        sessionId: String,
        sanitizedText: String,
        destinations: List<ExtractedDestination>,
        origin: GeminiOrigin
    ): List<GeminiWatchCard> {
        val wrappedLines = wrapLines(sanitizedText, profile.maxCharsPerLine)
        if (wrappedLines.isEmpty()) return emptyList()

        val rawPages = wrappedLines.chunked(profile.maxBodyLinesPerCard)
        val totalRaw = rawPages.size
        val cappedPages = rawPages.take(profile.maxCardsPerAnswer)
        val truncated = (totalRaw - cappedPages.size).coerceAtLeast(0)

        return cappedPages.mapIndexed { idx, lines ->
            val adjustedLines = if (idx == cappedPages.lastIndex && truncated > 0) {
                lines.dropLast(1) + "[+$truncated trang trên ĐT]"
            } else lines

            GeminiWatchCard(
                sessionId = sessionId,
                pageIndex = idx + 1,
                totalPages = cappedPages.size,
                truncatedRemainingPages = truncated,
                headerTitle = "GEMINI (${idx + 1}/${cappedPages.size})",
                bodyLines = adjustedLines,
                fullSanitizedText = sanitizedText,
                destinations = if (idx == 0) destinations else emptyList(),
                sourceOrigin = origin
            )
        }
    }

    private fun wrapLines(text: String, maxCols: Int): List<String> {
        val out = mutableListOf<String>()
        for (paragraph in text.split('\n')) {
            val clean = paragraph.trim()
            if (clean.isEmpty()) continue
            var current = StringBuilder()
            var cols = 0
            for (word in clean.split(' ')) {
                if (word.isEmpty()) continue
                val wCols = visualWidth(word)
                if (cols == 0) {
                    if (wCols <= maxCols) {
                        current.append(word); cols = wCols
                    } else {
                        // Từ quá dài: cắt an toàn theo code point
                        out.addAll(hardWrapCodePoints(word, maxCols))
                    }
                } else if (cols + 1 + wCols <= maxCols) {
                    current.append(' ').append(word)
                    cols += 1 + wCols
                } else {
                    out.add(current.toString())
                    current = StringBuilder(word)
                    cols = wCols
                }
            }
            if (current.isNotEmpty()) out.add(current.toString())
        }
        return out
    }

    private fun hardWrapCodePoints(word: String, maxCols: Int): List<String> {
        val parts = mutableListOf<String>()
        val sb = StringBuilder()
        var cols = 0
        var i = 0
        while (i < word.length) {
            val cp = word.codePointAt(i)
            val cw = if (cp > 0x2600) profile.emojiWidthUnits else 1
            if (cols + cw > maxCols && sb.isNotEmpty()) {
                parts.add(sb.toString()); sb.clear(); cols = 0
            }
            sb.appendCodePoint(cp)
            cols += cw
            i += Character.charCount(cp)
        }
        if (sb.isNotEmpty()) parts.add(sb.toString())
        return parts
    }

    private fun visualWidth(s: String): Int {
        var cols = 0; var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            cols += if (cp > 0x2600) profile.emojiWidthUnits else 1
            i += Character.charCount(cp)
        }
        return cols
    }
}

/** Tạo Intent 1-chạm chuyển thẳng POI từ Gemini sang Google Maps (mode=l) hoặc Waze Mod */
object DestinationHandoffBuilder {
    fun buildGoogleMapsNavIntent(
        dest: ExtractedDestination,
        mode: TravelMode = TravelMode.TWO_WHEELER
    ): Intent {
        val query = when {
            dest.latitude != null && dest.longitude != null -> "${dest.latitude},${dest.longitude}"
            else -> Uri.encode(dest.fullAddress.ifBlank { dest.displayName })
        }
        return Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$query&mode=${mode.gmapsCode}")).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildWazeModNavIntent(
        dest: ExtractedDestination,
        targetWazePackage: String // Lấy từ WazeWhitelistConfig.preferredPrimaryPackage
    ): Intent {
        val uri = when {
            dest.latitude != null && dest.longitude != null ->
                Uri.parse("waze://?ll=${dest.latitude},${dest.longitude}&navigate=yes")
            else ->
                Uri.parse("waze://?q=${Uri.encode(dest.fullAddress.ifBlank { dest.displayName })}&navigate=yes")
        }
        return Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(targetWazePackage)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildGeoFallbackIntent(dest: ExtractedDestination): Intent {
        val q = Uri.encode(dest.fullAddress.ifBlank { dest.displayName })
        return Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

class GeminiResponsePipeline(
    private val sanitizer: MarkdownWatchSanitizer = MarkdownWatchSanitizer(),
    private val chunker: GeminiCardChunker = GeminiCardChunker(),
    private val poiExtractor: PoiEntityExtractor = PoiEntityExtractor()
) {
    fun process(rawMarkdown: String, origin: GeminiOrigin): List<GeminiWatchCard> {
        val destinations = poiExtractor.extractTop3(rawMarkdown)
        val cleanText = sanitizer.sanitize(rawMarkdown)
        val sid = UUID.randomUUID().toString().take(8)
        return chunker.chunk(sid, cleanText, destinations, origin)
    }
}

class PoiEntityExtractor {
    fun extractTop3(rawMarkdown: String): List<ExtractedDestination> {
        val results = mutableListOf<ExtractedDestination>()

        // 1. Tọa độ số
        COORD_RE.findAll(rawMarkdown).forEach { m ->
            val lat = m.groupValues[1].toDoubleOrNull() ?: return@forEach
            val lng = m.groupValues[2].toDoubleOrNull() ?: return@forEach
            if (lat in -90.0..90.0 && lng in -180.0..180.0) {
                results.add(ExtractedDestination("Tọa độ GPS", "$lat, $lng", lat, lng, null, 0.98f))
            }
        }
        // 2. Link Google Maps
        MAPS_URL_RE.findAll(rawMarkdown).forEach { m ->
            results.add(ExtractedDestination("Liên kết Google Maps", m.value, null, null, m.value, 0.96f))
        }
        // 2b. Tên địa điểm in đậm đứng ngay trước địa chỉ hoặc mục danh sách
        val boldMatch = BOLD_NAME_RE.findAll(rawMarkdown).map { it.groupValues[1].trim() }.toList()
        // 3. Địa chỉ đường phố Việt Nam
        VN_ADDRESS_RE.findAll(rawMarkdown).forEachIndexed { idx, m ->
            val addr = m.value.trim().trimEnd(',', '.', ';')
            val preferredName = boldMatch.getOrNull(idx)?.takeIf { it.length in 3..42 }
                ?: addr.substringBefore(',').take(32)
            results.add(ExtractedDestination(preferredName, addr, null, null, null, 0.90f))
        }
        // 4. Từ khóa POI VN nếu chưa đủ 3 kết quả
        if (results.size < 3) {
            VN_POI_RE.findAll(rawMarkdown).forEach { m ->
                val name = m.value.trim().trimEnd(',', '.', ';')
                results.add(ExtractedDestination(name.take(36), name, null, null, null, 0.78f))
            }
        }

        return results
            .distinctBy { it.fullAddress.lowercase().take(28) }
            .sortedByDescending { it.confidence }
            .take(3)
    }

    companion object {
        private val COORD_RE = Regex("(-?\\d{1,2}\\.\\d{4,7})\\s*,\\s*(-?\\d{1,3}\\.\\d{4,7})")
        private val MAPS_URL_RE = Regex("https?://(?:maps\\.app\\.goo\\.gl/\\S+|(?:www\\.)?google\\.com/maps\\S+)")
        private val BOLD_NAME_RE = Regex("\\*\\*([^*\\n]{3,48})\\*\\*")
        private val VN_ADDRESS_RE = Regex(
            "(?i)(?:số\\s*)?\\d{1,4}(?:/\\d{1,3})?[A-Za-z]?\\s+(?:đường|phố|ngõ|hẻm|đại lộ|ql|dt)?\\s*[A-ZĐÀ-Ỹ][^.,;\\n]{3,42}(?:,\\s*(?:p\\.?|phường|q\\.?|quận|h\\.?|huyện|tx\\.?|tp\\.?|tỉnh)[^.,;\\n]{2,28}){1,3}"
        )
        private val VN_POI_RE = Regex(
            "(?i)(?:quán|tiệm|cà phê|coffee|cây xăng|trạm sạc|bệnh viện|nhà thuốc|gara|sửa xe|chợ|bến xe|sân bay)\\s+[A-ZĐÀ-Ỹ0-9][^.,;\\n]{2,36}"
        )
    }
}
```

---

## 6. Dual-Nav Fusion Engine & Bộ Điều tiết Rung Mốc Thông minh (Smart Milestone Throttling)

### 6.1. Quy tắc Phân xử Dual-Nav (Google Maps + Waze Mod chạy song song)

Đây là kịch bản vàng cho người đi xe máy/ô tô ở Việt Nam: **Google Maps dẫn đường chính** (tối ưu ngõ hẻm, `mode=l`) trong khi **Waze Mod chạy nền** (chuyên báo bắn tốc độ, camera phạt nguội, chốt CSGT, ổ gà).

| Tình huống | Nguồn dẫn đường (Turn-by-Turn) | Nguồn Cảnh báo Nguy hiểm (Hazard) | Chính sách Hiển thị Watch |
|---|---|---|---|
| Cả GG Maps & Waze Mod đang chạy (`AUTO_FUSION`) | **Google Maps** (`PRIMARY`) | **Waze Mod** (`SECONDARY`) | Turn-by-turn lấy 100% từ GG Maps; Waze **chỉ** được phép phủ `HazardAlert` & `SpeedLimitKmh`. |
| GG Maps tắt / stale `> 15 s`, Waze Mod đang chạy | **Waze Mod** (Auto-failover) | **Waze Mod** | Chuyển mượt sang Waze mà không cần người dùng bấm gì. |
| GG Maps đang chạy, Waze Mod báo `🚓 BẮN TỐC ĐỘ` / `📸 PHẠT NGUỘI` | GG Maps (giữ trạng thái nền) | **Waze Mod (`PREEMPT_IMMEDIATE`)** | Chiếm màn hình watch **6.0 giây** + rung + TTS ducking → tự **restore âm thầm** (`shouldVibrate = false`) về thẻ GG Maps. |
| Cả hai đều tắt (`STANDBY_COCKPIT`) | Không | Waze nền (nếu có) | Chỉ hiện GPS speedometer, cảnh báo quá tốc độ và Gemini khi gọi từ cổ tay. |
| Cả 2 cùng báo `HEAVY_TRAFFIC` trong vòng 60s | Nguồn Primary | Hợp nhất 1 lần | Chống rung kép. |

### 6.2. Ma trận Ưu tiên & Preemption

| Cấp | Loại sự kiện | Bỏ qua Milestone Throttle? | Rung cổ tay? | TTS Audio Ducking? | TTL giữ thẻ trên Watch |
|---|---|---|---|---|---|
| **`P0 — PREEMPT_IMMEDIATE`** | Waze `POLICE_TRAP`, `RED_LIGHT_CAMERA`, `SPEED_CAMERA`, `ACCIDENT`, `POTHOLE_ROAD_HAZARD` | **Có** | **Có** | **Có** | `6_000 ms` |
| **`P0 — PREEMPT_IMMEDIATE`** | `OVERSPEED_CRITICAL` (`speed > limit + 10` hoặc `> limit + 5` khi cách cam `<= 300m`) | **Có** | **Có** | **Có** | `4_500 ms` |
| **`P0 — PREEMPT_IMMEDIATE`** | `GEMINI_CARD` (User vừa hỏi từ cổ tay/share) | **Có** | **Có** | **Có** (đọc câu trả lời) | `8_000 ms` (mỗi trang) |
| **`P0 — PREEMPT_IMMEDIATE`** | `TURN_IMMINENT` (`<= 50m / Rẽ ngay!`) | **Có** | **Có** | **Có** | Đến khi qua giao lộ |
| **`P1 — MILESTONE_NORMAL`** | `NEW_MANEUVER`, `M500`, `M200`, `REROUTING`, `ARRIVED` | Không (qua state machine) | **Có** (max 1 lần / 4s) | **Có** | Đến mốc tiếp theo |
| **`P2 — ADVISORY_LOW`** | `HEAVY_TRAFFIC` (`> 500m`), `SPEED_LIMIT_CHANGE` | Không | **Không** (mặc định) | Tùy chọn | `4_000 ms` |
| **`P3 — SILENT_HUD_ONLY`** | Cập nhật khoảng cách giữa 2 mốc (`450m → 420m`), ETA, `MediaSession` | — | **Không** | **Không** | Liên tục trên HUD ĐT |

### 6.3. State Machine Chống Spam Rung theo Mốc Khoảng cách (kèm Hysteresis)

```mermaid
stateDiagram-v2
    [*] --> IDLE

    IDLE --> NEW_MANEUVER : Nhận frame đầu tiên<br/>(hoặc đổi maneuverKey ổn định ≥600ms)

    NEW_MANEUVER --> M500_FIRED : distance ≤ T500<br/>(Rung 1 lần + TTS)
    NEW_MANEUVER --> M200_FIRED : Nhảy cóc distance ≤ T200<br/>(giao lộ liên tiếp ngắn)
    NEW_MANEUVER --> M50_FIRED : Nhảy cóc distance ≤ T50<br/>(Rẽ ngay!)

    M500_FIRED --> M200_FIRED : distance ≤ T200<br/>(Rung + TTS)
    M500_FIRED --> NEW_MANEUVER : Hysteresis GPS lùi<br/>distance > T500 + 60m

    M200_FIRED --> M50_FIRED : distance ≤ T50<br/>(PREEMPT_IMMEDIATE: Rẽ ngay!)
    M200_FIRED --> M500_FIRED : Hysteresis GPS lùi<br/>distance > T200 + 40m

    M50_FIRED --> M200_FIRED : Hysteresis GPS lùi<br/>distance > T50 + 25m
    M50_FIRED --> NEW_MANEUVER : Qua giao lộ<br/>(đổi maneuverKey)

    NEW_MANEUVER --> ARRIVED : isArrived == true
    M500_FIRED --> ARRIVED : isArrived == true
    M200_FIRED --> ARRIVED : isArrived == true
    M50_FIRED --> ARRIVED : isArrived == true

    ARRIVED --> IDLE : Báo Gatekeeper<br/>auto-sleep sau countdown

    note right of M500_FIRED
      T500/T200/T50 mặc định (xe máy nội đô <70 km/h):
      500m / 200m / 50m
      Chế độ cao tốc (≥70 km/h):
      800m / 350m / 100m
      Min gap rung thường: 4.000ms
    end note
```

### 6.4. Luồng Ngắt Preemption & Khôi phục Âm thầm (`Preempt & Silent Restore`)

```mermaid
sequenceDiagram
    participant GM as Google Maps Parser
    participant WZ as Waze Mod Parser
    participant FU as DualNavFusionEngine
    participant MW as Mi Fitness / Watch (Spec 03)

    GM->>FU: NavigationFrame(TURN_LEFT, 320m, Nguyễn Huệ)
    FU->>MW: Milestone M500 (shouldVibrate = true)
    Note over FU: Mốc hiện tại giữ nguyên = M500_FIRED

    GM->>FU: NavigationFrame(TURN_LEFT, 290m, Nguyễn Huệ)
    FU-->>FU: Trong vùng 200..500m -> SILENT_HUD_ONLY (chỉ HUD ĐT)

    WZ->>FU: HazardAlert(RED_LIGHT_CAMERA, 250m, limit=50)
    FU->>MW: PREEMPT_IMMEDIATE (shouldVibrate=true, TTL=6000ms, TTS)
    Note over MW: Hiển thị: "PHẠT NGUỘI 250m | GH 50 km/h"

    Note over FU: Hết 6.0s -> Khôi phục thẻ dẫn đường
    FU->>MW: TURN_GUIDANCE (isSilentRestore=true, shouldVibrate=false)
    Note over FU: Milestone không bị reset -> đến 200m vẫn rung đúng 1 lần!

    GM->>FU: NavigationFrame(TURN_LEFT, 195m, Nguyễn Huệ)
    FU->>MW: Milestone M200 (shouldVibrate=true, TTS)
```

### 6.5. Mã Kotlin (`MilestoneThrottleStateMachine` & `DualNavFusionEngine`)

```kotlin
package com.redmiwatch.navcopilot.fusion

import com.redmiwatch.navcopilot.core.model.*
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class MilestoneThresholds(
    val m500: Int,
    val m200: Int,
    val m50: Int,
    val hysteresis500: Int = 60,
    val hysteresis200: Int = 40,
    val hysteresis50: Int = 25
) {
    companion object {
        val URBAN = MilestoneThresholds(m500 = 500, m200 = 200, m50 = 50)
        val HIGHWAY = MilestoneThresholds(m500 = 800, m200 = 350, m50 = 100, 80, 55, 35)
    }
}

data class ThrottleDecision(
    val shouldEmitWatchCard: Boolean,
    val shouldVibrate: Boolean,
    val priority: DispatchPriority,
    val milestone: HapticMilestone
)

/**
 * State Machine chống spam rung Mi Fitness với vùng đệm Hysteresis & kiểm soát nhịp tối thiểu.
 */
class MilestoneThrottleStateMachine(
    private val minNormalBuzzGapMs: Long = 4_000L,
    private val newManeuverDebounceMs: Long = 600L
) {
    var currentMilestone: HapticMilestone = HapticMilestone.IDLE
        private set

    private var activeManeuverKey: String? = null
    private var pendingManeuverKey: String? = null
    private var pendingSinceMs: Long = 0L
    private var lastNormalBuzzMs: Long = 0L

    fun evaluate(frame: NavigationFrame, speedKmh: Int, nowMs: Long): ThrottleDecision {
        if (frame.isArrived || frame.maneuver == ManeuverType.DESTINATION_ARRIVED) {
            if (currentMilestone == HapticMilestone.ARRIVED) {
                return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, HapticMilestone.ARRIVED)
            }
            currentMilestone = HapticMilestone.ARRIVED
            lastNormalBuzzMs = nowMs
            return ThrottleDecision(true, true, DispatchPriority.MILESTONE_NORMAL, HapticMilestone.ARRIVED)
        }

        val thresholds = if (speedKmh >= 70) MilestoneThresholds.HIGHWAY else MilestoneThresholds.URBAN
        val dist = frame.distanceMeters

        // 1. Phát hiện đổi giao lộ (có debounce 600ms trừ khi đang ở sát <=150m)
        if (frame.maneuverKey != activeManeuverKey) {
            val isUrgentNewTurn = dist != null && dist <= 150
            if (!isUrgentNewTurn) {
                if (pendingManeuverKey != frame.maneuverKey) {
                    pendingManeuverKey = frame.maneuverKey
                    pendingSinceMs = nowMs
                    return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, currentMilestone)
                }
                if (nowMs - pendingSinceMs < newManeuverDebounceMs) {
                    return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, currentMilestone)
                }
            }
            // Xác nhận đổi sang bước rẽ mới
            activeManeuverKey = frame.maneuverKey
            pendingManeuverKey = null
            currentMilestone = jumpToInitialMilestone(dist, thresholds)
            val isImminent = currentMilestone == HapticMilestone.M50_NOW
            val canBuzz = isImminent || (nowMs - lastNormalBuzzMs >= minNormalBuzzGapMs)
            if (canBuzz) lastNormalBuzzMs = nowMs
            return ThrottleDecision(
                shouldEmitWatchCard = true,
                shouldVibrate = canBuzz,
                priority = if (isImminent) DispatchPriority.PREEMPT_IMMEDIATE else DispatchPriority.MILESTONE_NORMAL,
                milestone = currentMilestone
            )
        }

        pendingManeuverKey = null
        if (dist == null) {
            return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, currentMilestone)
        }

        // 2. Xử lý Hysteresis khi GPS trôi ngược tại đèn đỏ
        when (currentMilestone) {
            HapticMilestone.M50_NOW -> if (dist > thresholds.m50 + thresholds.hysteresis50) {
                currentMilestone = HapticMilestone.M200
            }
            HapticMilestone.M200 -> if (dist > thresholds.m200 + thresholds.hysteresis200) {
                currentMilestone = HapticMilestone.M500
            }
            HapticMilestone.M500 -> if (dist > thresholds.m500 + thresholds.hysteresis500) {
                currentMilestone = HapticMilestone.NEW_MANEUVER
            }
            else -> Unit
        }

        // 3. Chuyển tiến mốc khoảng cách
        val next = when (currentMilestone) {
            HapticMilestone.IDLE, HapticMilestone.NEW_MANEUVER -> when {
                dist <= thresholds.m50 -> HapticMilestone.M50_NOW
                dist <= thresholds.m200 -> HapticMilestone.M200
                dist <= thresholds.m500 -> HapticMilestone.M500
                else -> null
            }
            HapticMilestone.M500 -> when {
                dist <= thresholds.m50 -> HapticMilestone.M50_NOW
                dist <= thresholds.m200 -> HapticMilestone.M200
                else -> null
            }
            HapticMilestone.M200 -> if (dist <= thresholds.m50) HapticMilestone.M50_NOW else null
            else -> null
        } ?: return ThrottleDecision(false, false, DispatchPriority.SILENT_HUD_ONLY, currentMilestone)

        currentMilestone = next
        val isImminent = next == HapticMilestone.M50_NOW
        val canBuzz = isImminent || (nowMs - lastNormalBuzzMs >= minNormalBuzzGapMs)
        if (canBuzz) lastNormalBuzzMs = nowMs

        return ThrottleDecision(
            shouldEmitWatchCard = true,
            shouldVibrate = canBuzz,
            priority = if (isImminent) DispatchPriority.PREEMPT_IMMEDIATE else DispatchPriority.MILESTONE_NORMAL,
            milestone = next
        )
    }

    private fun jumpToInitialMilestone(dist: Int?, t: MilestoneThresholds): HapticMilestone = when {
        dist == null -> HapticMilestone.NEW_MANEUVER
        dist <= t.m50 -> HapticMilestone.M50_NOW
        dist <= t.m200 -> HapticMilestone.M200
        dist <= t.m500 -> HapticMilestone.M500
        else -> HapticMilestone.NEW_MANEUVER
    }

    fun reset() {
        currentMilestone = HapticMilestone.IDLE
        activeManeuverKey = null
        pendingManeuverKey = null
    }
}

/**
 * Trung tâm phân xử Dual-Nav (GG Maps Primary + Waze Mod Hazard Secondary + Gemini + GPS Overspeed).
 */
class DualNavFusionEngine(
    private val scope: CoroutineScope,
    private val onArrivedAutoSleepHook: () -> Unit = {}
) {
    private val throttle = MilestoneThrottleStateMachine()
    private val tripSummaryExtractor = com.redmiwatch.navcopilot.bridge.gmaps.TripSummaryExtractor()
    private val hazardLastFired = ConcurrentHashMap<String, Pair<Long, Int?>>() // key -> (timeMs, dist)

    private val _uiState = MutableStateFlow(FusedUiState())
    val uiState: StateFlow<FusedUiState> = _uiState.asStateFlow()

    private val _watchEvents = MutableSharedFlow<WatchOutputEvent>(extraBufferCapacity = 32)
    val watchEvents: SharedFlow<WatchOutputEvent> = _watchEvents.asSharedFlow()

    private var lastGmapsSeenMs: Long = 0L
    private var lastWazeSeenMs: Long = 0L
    private var lastOverspeedBuzzMs: Long = 0L
    private var isOverspeedLatched: Boolean = false
    private var activePreemptRestoreJob: Job? = null
    private var latestSpeedKmh: Int = 0
    private var latestConfiguredLimitKmh: Int = 50
    private var latestWazeLimitKmh: Int? = null
    private var activeSpeedCamMeters: Int? = null

    fun setFusionMode(mode: FusionMode) {
        _uiState.value = _uiState.value.copy(fusionMode = mode, updatedAtMs = System.currentTimeMillis())
    }

    fun onNavigationFrame(frame: NavigationFrame) {
        val now = System.currentTimeMillis()
        when (frame.source) {
            NavSource.GOOGLE_MAPS -> lastGmapsSeenMs = now
            NavSource.WAZE, NavSource.WAZE_MOD -> lastWazeSeenMs = now
            else -> Unit
        }
        frame.speedLimitKmh?.let { latestWazeLimitKmh = it }

        if (!isAcceptedPrimaryNavSource(frame.source, now)) return

        val decision = throttle.evaluate(frame, latestSpeedKmh, now)
        val summary = tripSummaryExtractor.updateFromFrame(frame, now)
        _uiState.value = _uiState.value.copy(
            activeNavSource = frame.source,
            currentNav = frame,
            tripSummary = summary ?: _uiState.value.tripSummary,
            lastMilestone = decision.milestone,
            gmapsOnline = (now - lastGmapsSeenMs) <= SOURCE_STALE_MS,
            wazeOnline = (now - lastWazeSeenMs) <= SOURCE_STALE_MS,
            updatedAtMs = now
        )

        if (!decision.shouldEmitWatchCard) return

        // Nếu đang có thẻ PREEMPT (Waze Hazard / Gemini) còn hiệu lực và turn mới không phải M50_NOW -> nhường
        if (activePreemptRestoreJob?.isActive == true && decision.priority != DispatchPriority.PREEMPT_IMMEDIATE) {
            return
        }

        val kind = if (frame.isArrived) WatchEventKind.ARRIVED_SUMMARY else WatchEventKind.TURN_GUIDANCE
        emitWatchEvent(
            WatchOutputEvent(
                eventId = nextId(),
                kind = kind,
                priority = decision.priority,
                shouldVibrate = decision.shouldVibrate,
                navFrame = frame,
                speedKmh = latestSpeedKmh,
                effectiveLimitKmh = effectiveLimit(),
                milestone = decision.milestone,
                ttsScriptVi = buildTurnTtsVi(frame, decision.milestone)
            )
        )
        if (frame.isArrived) onArrivedAutoSleepHook()
    }

    fun onHazardAlert(alert: HazardAlert) {
        val now = System.currentTimeMillis()
        lastWazeSeenMs = now
        alert.speedLimitKmh?.let { latestWazeLimitKmh = it }

        if (alert.type in setOf(HazardType.POLICE_TRAP, HazardType.SPEED_CAMERA, HazardType.RED_LIGHT_CAMERA)) {
            activeSpeedCamMeters = alert.distanceMeters
        }

        if (_uiState.value.fusionMode == FusionMode.GMAPS_ONLY && alert.source != NavSource.GOOGLE_MAPS) {
            return
        }

        // Chống spam cùng camera/ổ gà trong 45s trừ khi tiến sát <=200m từ >300m
        val prev = hazardLastFired[alert.id]
        val enteredFinalZone = prev != null && (prev.second ?: Int.MAX_VALUE) > 300 && (alert.distanceMeters ?: 999) <= 200
        if (prev != null && !enteredFinalZone && (now - prev.first) < HAZARD_COOLDOWN_MS) {
            return
        }
        hazardLastFired[alert.id] = now to alert.distanceMeters

        val priority = if (alert.isCritical || (alert.distanceMeters ?: 999) <= 300) {
            DispatchPriority.PREEMPT_IMMEDIATE
        } else {
            DispatchPriority.ADVISORY_LOW
        }

        _uiState.value = _uiState.value.copy(
            activeHazard = alert,
            wazeOnline = true,
            wazeDetectedPackage = alert.sourcePackage,
            updatedAtMs = now
        )

        if (priority == DispatchPriority.PREEMPT_IMMEDIATE) {
            schedulePreemptRestore(HAZARD_PREEMPT_TTL_MS)
        }

        emitWatchEvent(
            WatchOutputEvent(
                eventId = nextId(),
                kind = WatchEventKind.HAZARD_PREEMPT,
                priority = priority,
                shouldVibrate = (priority == DispatchPriority.PREEMPT_IMMEDIATE),
                preemptTtlMs = if (priority == DispatchPriority.PREEMPT_IMMEDIATE) HAZARD_PREEMPT_TTL_MS else 0L,
                hazardAlert = alert,
                speedKmh = latestSpeedKmh,
                effectiveLimitKmh = effectiveLimit(),
                ttsScriptVi = buildHazardTtsVi(alert)
            )
        )
    }

    fun onGeminiCard(card: GeminiWatchCard) {
        val now = System.currentTimeMillis()
        _uiState.value = _uiState.value.copy(
            activeGeminiCard = card,
            latestDestinations = card.destinations.ifEmpty { _uiState.value.latestDestinations },
            updatedAtMs = now
        )
        schedulePreemptRestore(GEMINI_PREEMPT_TTL_MS)
        emitWatchEvent(
            WatchOutputEvent(
                eventId = nextId(),
                kind = WatchEventKind.GEMINI_CARD,
                priority = DispatchPriority.PREEMPT_IMMEDIATE,
                shouldVibrate = true,
                preemptTtlMs = GEMINI_PREEMPT_TTL_MS,
                geminiCard = card,
                speedKmh = latestSpeedKmh,
                effectiveLimitKmh = effectiveLimit(),
                ttsScriptVi = if (card.pageIndex == 1) card.fullSanitizedText else null
            )
        )
    }

    fun onSpeedTelemetry(telemetry: SpeedTelemetry) {
        val now = telemetry.timestampEpochMs
        latestSpeedKmh = telemetry.speedKmh
        latestConfiguredLimitKmh = telemetry.configuredLimitKmh
        telemetry.dynamicLimitKmh?.let { latestWazeLimitKmh = it }

        val limit = effectiveLimit()
        val delta = latestSpeedKmh - limit
        val nearCam = activeSpeedCamMeters != null && activeSpeedCamMeters!! <= 300

        // Hysteresis hạ cảnh báo: chỉ gỡ latch khi tốc độ giảm xuống dưới limit - 5 km/h
        if (delta <= -5) isOverspeedLatched = false

        val isCriticalOverspeed = delta >= 10 || (nearCam && delta >= 5)
        val shouldBuzz = isCriticalOverspeed && (!isOverspeedLatched || (now - lastOverspeedBuzzMs) >= OVERSPEED_REPEAT_MS)

        _uiState.value = _uiState.value.copy(
            currentSpeedKmh = latestSpeedKmh,
            effectiveLimitKmh = limit,
            isOverspeeding = delta > 0,
            updatedAtMs = now
        )

        if (shouldBuzz) {
            isOverspeedLatched = true
            lastOverspeedBuzzMs = now
            schedulePreemptRestore(OVERSPEED_PREEMPT_TTL_MS)
            emitWatchEvent(
                WatchOutputEvent(
                    eventId = nextId(),
                    kind = WatchEventKind.OVERSPEED_WARNING,
                    priority = DispatchPriority.PREEMPT_IMMEDIATE,
                    shouldVibrate = true,
                    preemptTtlMs = OVERSPEED_PREEMPT_TTL_MS,
                    overspeedAlert = OverspeedPayload(latestSpeedKmh, limit, delta, activeSpeedCamMeters, true),
                    speedKmh = latestSpeedKmh,
                    effectiveLimitKmh = limit,
                    ttsScriptVi = "Cảnh báo quá tốc độ! Bạn đang chạy $latestSpeedKmh cây số một giờ, giới hạn $limit."
                )
            )
        }
    }

    fun onNavSessionEnded(source: NavSource) {
        val cur = _uiState.value
        if (cur.activeNavSource == source) {
            throttle.reset()
            activeSpeedCamMeters = null
            _uiState.value = cur.copy(
                activeNavSource = null,
                currentNav = null,
                lastMilestone = HapticMilestone.IDLE,
                updatedAtMs = System.currentTimeMillis()
            )
            emitWatchEvent(
                WatchOutputEvent(
                    eventId = nextId(),
                    kind = WatchEventKind.SESSION_CLEARED,
                    priority = DispatchPriority.SILENT_HUD_ONLY,
                    shouldVibrate = false
                )
            )
        }
    }

    private fun isAcceptedPrimaryNavSource(source: NavSource, now: Long): Boolean {
        val mode = _uiState.value.fusionMode
        val gmapsFresh = (now - lastGmapsSeenMs) <= SOURCE_STALE_MS
        return when (mode) {
            FusionMode.GMAPS_ONLY -> source == NavSource.GOOGLE_MAPS
            FusionMode.WAZE_ONLY -> source == NavSource.WAZE || source == NavSource.WAZE_MOD
            FusionMode.AUTO_FUSION -> {
                if (source == NavSource.GOOGLE_MAPS) true
                else !gmapsFresh // Waze chỉ làm turn-by-turn nếu Google Maps tắt/stale >15s
            }
            FusionMode.STANDBY_COCKPIT -> false
        }
    }

    private fun schedulePreemptRestore(ttlMs: Long) {
        activePreemptRestoreJob?.cancel()
        activePreemptRestoreJob = scope.launch {
            delay(ttlMs)
            val nav = _uiState.value.currentNav ?: return@launch
            emitWatchEvent(
                WatchOutputEvent(
                    eventId = nextId(),
                    kind = WatchEventKind.TURN_GUIDANCE,
                    priority = DispatchPriority.SILENT_HUD_ONLY,
                    shouldVibrate = false,
                    isSilentRestore = true,
                    navFrame = nav,
                    speedKmh = latestSpeedKmh,
                    effectiveLimitKmh = effectiveLimit(),
                    milestone = throttle.currentMilestone
                )
            )
        }
    }

    private fun effectiveLimit(): Int = latestWazeLimitKmh ?: latestConfiguredLimitKmh

    private fun emitWatchEvent(event: WatchOutputEvent) {
        _watchEvents.tryEmit(event)
    }

    private fun buildTurnTtsVi(frame: NavigationFrame, milestone: HapticMilestone): String? = when (milestone) {
        HapticMilestone.ARRIVED -> "Bạn đã đến đích."
        HapticMilestone.M50_NOW -> "${maneuverLabelVi(frame.maneuver)} ngay vào ${frame.streetName}."
        HapticMilestone.M200 -> "Hai trăm mét nữa ${maneuverLabelVi(frame.maneuver)} vào ${frame.streetName}."
        HapticMilestone.M500 -> "Năm trăm mét nữa ${maneuverLabelVi(frame.maneuver)} vào ${frame.streetName}."
        HapticMilestone.NEW_MANEUVER -> "Tiếp theo ${maneuverLabelVi(frame.maneuver)} vào ${frame.streetName}."
        HapticMilestone.IDLE -> null
    }

    private fun buildHazardTtsVi(alert: HazardAlert): String {
        val dist = alert.distanceMeters?.let { "cách $it mét" } ?: "phía trước"
        val lim = alert.speedLimitKmh?.let { ", giới hạn $it ki lô mét một giờ" }.orEmpty()
        return "Cảnh báo ${alert.shortTitleVi.lowercase()} $dist$lim."
    }

    private fun maneuverLabelVi(m: ManeuverType): String = when (m) {
        ManeuverType.TURN_LEFT -> "rẽ trái"
        ManeuverType.TURN_RIGHT -> "rẽ phải"
        ManeuverType.SLIGHT_LEFT -> "chếch trái"
        ManeuverType.SLIGHT_RIGHT -> "chếch phải"
        ManeuverType.SHARP_LEFT -> "ngoặt gấp trái"
        ManeuverType.SHARP_RIGHT -> "ngoặt gấp phải"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "quay đầu"
        ManeuverType.ROUNDABOUT_EXIT_1 -> "vào vòng xuyến, lối ra thứ nhất"
        ManeuverType.ROUNDABOUT_EXIT_2 -> "vào vòng xuyến, lối ra thứ hai"
        ManeuverType.ROUNDABOUT_EXIT_3 -> "vào vòng xuyến, lối ra thứ ba"
        ManeuverType.ROUNDABOUT_EXIT_4 -> "vào vòng xuyến, lối ra thứ tư"
        ManeuverType.ROUNDABOUT_EXIT_5 -> "vào vòng xuyến, lối ra thứ năm"
        ManeuverType.ROUNDABOUT_GENERIC -> "vào vòng xuyến"
        ManeuverType.FORK_LEFT -> "giữ nhánh trái"
        ManeuverType.FORK_RIGHT -> "giữ nhánh phải"
        ManeuverType.MERGE_LEFT -> "nhập làn trái"
        ManeuverType.MERGE_RIGHT -> "nhập làn phải"
        ManeuverType.RAMP_LEFT -> "đi lối ra bên trái"
        ManeuverType.RAMP_RIGHT -> "đi lối ra bên phải"
        ManeuverType.STRAIGHT -> "đi thẳng"
        ManeuverType.DESTINATION_ARRIVED -> "đến đích"
        ManeuverType.REROUTING -> "đang tìm lại lộ trình"
        ManeuverType.UNKNOWN -> "chú ý giao lộ"
    }

    private fun nextId(): String = UUID.randomUUID().toString().take(8)

    companion object {
        private const val SOURCE_STALE_MS = 15_000L
        private const val HAZARD_COOLDOWN_MS = 45_000L
        private const val OVERSPEED_REPEAT_MS = 15_000L
        private const val HAZARD_PREEMPT_TTL_MS = 6_000L
        private const val GEMINI_PREEMPT_TTL_MS = 8_000L
        private const val OVERSPEED_PREEMPT_TTL_MS = 4_500L
    }
}
```

---

## 7. Bảng Kịch bản Kiểm thử (Unit Test & USB Bench Simulator Matrix)

Tất cả các kịch bản dưới đây được chạy trực tiếp bằng JUnit (qua `NotificationSnapshot` giả lập) **và** phát trực tiếp trong **USB Bench Simulation Lab (Module 04)** để nghiệm thu trên Redmi Watch 5 Lite thật:

| # | Kịch bản | Đầu vào giả lập | Kết quả mong đợi |
|---|---|---|---|
| **T1** | Google Maps không có chữ hướng rẽ | `title="180 m"`, `text="Lê Lợi"`, `largeIcon=<TURN_LEFT_BMP>` | Bitmap Classifier trả `TURN_LEFT` (conf `≥0.78`), emit `M200` |
| **T2** | Google Maps vòng xuyến lối ra 3 | `text="Tại vòng xuyến, đi theo lối ra thứ 3 vào Võ Văn Kiệt"` | `ROUNDABOUT_EXIT_3`, street=`Võ Văn Kiệt`, không bị bitmap ghi đè |
| **T3** | Chống spam rung tại đèn đỏ (Hysteresis) | Khoảng cách dao động `198m -> 205m -> 199m -> 210m -> 201m` trong 10s | Đúng **1** lần rung `M200`, 4 lần sau `SILENT_HUD_ONLY` |
| **T4** | Nhảy cóc giao lộ sát nhau | Vừa xong turn 1, Google Maps nhảy sang `TURN_RIGHT`, `120 m` | Bỏ qua `M500`, nhảy thẳng `M200` (ưu tiên ngay không chờ debounce vì `<=150m`) |
| **T5** | Waze Mod đổi package + Dual-Nav | `pkg="app.rvx.waze.vn"`, text=`"Camera phạt nguội phía trước 250m • Giới hạn 50"` | Sniffer chấm `>=60`, GG Maps vẫn giữ Primary turn-by-turn, Waze phát `PREEMPT_IMMEDIATE` **6s** rồi silent-restore về GG Maps |
| **T6** | Quá tốc độ gần camera phạt nguội | `activeSpeedCamMeters=250`, GPS tăng từ `48 -> 57 km/h` (limit `50`) | Vì `nearCam && delta >= 5` -> phát `OVERSPEED_WARNING` `PREEMPT_IMMEDIATE` ngay; giảm về `44 km/h` mới reset latch |
| **T7** | Gemini trả lời có Markdown + Địa chỉ VN | `"### Gợi ý quán phở\n1. **Phở Hòa Pasteur** - 260C Pasteur, Phường Võ Thị Sáu, Quận 3"` | Strip sạch `###`, `**`; chunk chuẩn `<=28 cột × 6 dòng`; tách được POI `Phở Hòa Pasteur` tạo intent `google.navigation:q=...&mode=l` |
| **T8** | Gatekeeper ngắt pin 0% | `isWatchConnected = false`, bơm 50 SBN/giây từ Maps & Waze | `MultiAppNotificationBridgeService` return ngay, CPU/decode bitmap = **0** |
| **T9** | Trip Summary 3 cột kiểu Gnavi | GG Maps `subText="32 phút • 15 km • Dự kiến 16:22"`, sau đó cập nhật `18 phút • 7,5 km` | `remainingMinutesLabel="32 ph"`, `remainingDistanceLabel="15 km"`, `etaClockText="16:22"`, `progressRatio` tăng `0.00f -> 0.50f` |
| **T10** | External Media Session Bridge | Spotify phát `"Nơi Này Có Anh - Sơn Tùng"`, user bấm `NEXT` trên HUD/Watch | `ExternalMediaState` sync đúng tên bài/nghệ sĩ & `MediaController.transportControls.skipToNext()` chạy với **0 quyền phụ** |
| **T11** | Gemini -> Multi-App Action Router | Gemini voice/text: `"Dẫn đường đến Phở Hòa Pasteur bằng xe máy và mở radar Waze"` | Phát `OrchestratorCommand.StartNavigation(query="Phở Hòa Pasteur", mode=TWO_WHEELER, wakeWazeRadar=true)` |
| **T12** | Waze-over-GGMaps-and-Spotify Preemption | Spotify đang `isPlaying=true`, GG Maps đang dẫn đường, Waze Mod báo `📸 Cam phạt nguội 50 • 300m` | Duck Spotify (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`), preempt Coolwalk & Watch đỏ `6s` + TTS, sau `6s` silent-restore GG Maps (`shouldVibrate=false`) và trả âm lượng Spotify |

---

## 8. Android Auto "Coolwalk" Cross-App Orchestration & Gnavi Trip Summary

Để trải nghiệm trên điện thoại/tablet và **Redmi Watch 5 Lite** đạt chuẩn mượt mà như **Android Auto Coolwalk**, `bridge` + `fusion` phối hợp trực tiếp với `CrossAppOrchestrationBus` (`:core:orchestrator`, định nghĩa ở Spec 01) theo 4 luồng liên ứng dụng dưới đây:

```mermaid
flowchart LR
    GEM["Gemini (Voice/Text/Share)"] --> ACT["GeminiIntentActionRouter"]
    ACT -->|"OrchestratorCommand"| BUS["CrossAppOrchestrationBus<br/>(Spec 01)"]

    NLS["MultiAppNotificationBridgeService"] --> MEDIA["ExternalMediaSessionBridge<br/>(Spotify / YT Music / Zing MP3)"]
    NLS --> TRIP["TripSummaryExtractor<br/>(32 ph | 15 km | 16:22)"]
    TRIP --> FUSE["DualNavFusionEngine"]

    MEDIA <-->|"ExternalMediaState<br/>& MediaAction"| BUS
    FUSE -->|"PreemptHazardAlert<br/>& FusedUiState"| BUS

    BUS -->|"StartNavigation (mode=l)<br/>+ wakeWazeRadar"| ROUTER["ZeroApiRouter (Spec 01)<br/>GG Maps + Waze Mod"]
    BUS -->|"Coolwalk Split-Screen"| HUD["Cockpit HUD (Spec 04)"]
    BUS -->|"Chromatic Gnavi Card<br/>& Wrist Steering Wheel"| WATCH["Watch & TTS (Spec 03)"]
```

### 8.1. Bộ Trích xuất Tóm tắt Hành trình Gnavi (`TripSummaryExtractor`)

Đọc trực tiếp `subText`, `infoText` và `remoteViewTexts` từ Google Maps / Waze để nuôi **thẻ 3 cột đáy** (`32 ph Còn lại` `#34A853` | `15 km Quãng đường` | `16:22 Dự kiến`) kèm thanh tiến trình xanh/cyan (`progressRatio: 0f..1f`):

- **Baseline thông minh & Reset khi đổi lộ trình (`REROUTING`):** Lưu `baselineDistanceMeters = max(baseline, currentRemaining)` trong cùng một chuyến. Nếu `frame.isRerouting == true` hoặc quãng đường còn lại đột ngột tăng `> 20%` (user đổi điểm đến), tự reset `baselineDistanceMeters` để thanh progress không bị kẹt.
- **Định dạng chuẩn Việt Nam (khớp ảnh tham chiếu Gnavi):** `"32 ph"` (hoặc `"1g 15p"` nếu `>= 60 ph`), `"15 km"` / `"1,8 km"` / `"850 m"`, `"16:22"`.

```kotlin
package com.redmiwatch.navcopilot.bridge.gmaps

import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

class TripSummaryExtractor {
    private var baselineDistanceMeters: Int? = null

    fun updateFromFrame(frame: NavigationFrame, nowMs: Long): TripSummaryMetrics? {
        val remMin = frame.remainingMinutes
        val remDist = frame.remainingDistanceMeters
        val eta = frame.etaClockText
        if (remMin == null && remDist == null && eta == null) return null

        if (frame.isRerouting) {
            baselineDistanceMeters = remDist
        } else if (remDist != null) {
            val prev = baselineDistanceMeters
            baselineDistanceMeters = when {
                prev == null -> remDist
                remDist > prev * 1.2f && (remDist - prev) > 1000 -> remDist // Đổi điểm đến
                else -> max(prev, remDist)
            }
        }

        val progress = if (baselineDistanceMeters != null && remDist != null && baselineDistanceMeters!! > 0) {
            (1f - remDist.toFloat() / baselineDistanceMeters!!.toFloat()).coerceIn(0f, 1f)
        } else 0f

        return TripSummaryMetrics(
            remainingMinutes = remMin,
            remainingMinutesLabel = formatMinutesVi(remMin),
            remainingDistanceMeters = remDist,
            remainingDistanceLabel = formatDistanceVi(remDist),
            etaClockText = eta ?: "--:--",
            baselineDistanceMeters = baselineDistanceMeters,
            progressRatio = progress,
            updatedAtMs = nowMs
        )
    }

    fun reset() { baselineDistanceMeters = null }

    private fun formatMinutesVi(min: Int?): String = when {
        min == null -> "-- ph"
        min >= 60 -> {
            val h = min / 60; val m = min % 60
            if (m == 0) "${h}g" else "${h}g ${m}p"
        }
        else -> "$min ph"
    }

    private fun formatDistanceVi(meters: Int?): String = when {
        meters == null -> "-- km"
        meters >= 10_000 -> "${(meters / 1000f).roundToInt()} km"
        meters >= 1_000 -> String.format(Locale("vi", "VN"), "%.1f km", meters / 1000f)
        else -> "$meters m"
    }
}
```

### 8.2. Cầu nối Media Bên ngoài (`ExternalMediaSessionBridge`)

Tái sử dụng **đúng quyền `NotificationListenerService` sẵn có** của `MultiAppNotificationBridgeService` (0 quyền phụ thêm!) thông qua `MediaSessionManager.getActiveSessions(ComponentName(...))` để đọc & điều khiển Spotify, YouTube Music, Zing MP3, NhacCuaTui...

```kotlin
package com.redmiwatch.navcopilot.bridge.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.MediaAction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ExternalMediaSessionBridge(private val context: Context) {
    private val sessionManager = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, MultiAppNotificationBridgeService::class.java)

    private var activeController: MediaController? = null
    private val _mediaState = MutableStateFlow<ExternalMediaState?>(null)
    val mediaState: StateFlow<ExternalMediaState?> = _mediaState.asStateFlow()

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        bindBestController(list.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = pushCurrentState()
        override fun onPlaybackStateChanged(state: PlaybackState?) = pushCurrentState()
        override fun onSessionDestroyed() {
            activeController = null
            _mediaState.value = null
        }
    }

    fun start() {
        runCatching {
            sessionManager.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComponent)
            bindBestController(sessionManager.getActiveSessions(listenerComponent))
        }
    }

    fun stop() {
        runCatching { sessionManager.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
        activeController?.unregisterCallback(controllerCallback)
        activeController = null
    }

    /** Thực thi lệnh từ thẻ Coolwalk HUD hoặc vô-lăng cổ tay Redmi Watch 5 Lite */
    fun dispatch(action: MediaAction): Boolean {
        val controls = activeController?.transportControls ?: return false
        val isPlaying = activeController?.playbackState?.state == PlaybackState.STATE_PLAYING
        when (action) {
            MediaAction.PLAY_PAUSE -> if (isPlaying) controls.pause() else controls.play()
            MediaAction.PLAY -> controls.play()
            MediaAction.PAUSE -> controls.pause()
            MediaAction.NEXT -> controls.skipToNext()
            MediaAction.PREVIOUS -> controls.skipToPrevious()
        }
        return true
    }

    private fun bindBestController(controllers: List<MediaController>) {
        // Bỏ qua chính MediaSession của app để chỉ điều khiển Spotify / YT Music / Zing MP3...
        val candidates = controllers.filter { it.packageName != context.packageName }
        val picked = candidates.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: candidates.firstOrNull()

        if (picked?.sessionToken != activeController?.sessionToken) {
            activeController?.unregisterCallback(controllerCallback)
            activeController = picked
            activeController?.registerCallback(controllerCallback)
        }
        pushCurrentState()
    }

    private fun pushCurrentState() {
        val ctrl = activeController ?: run { _mediaState.value = null; return }
        val meta = ctrl.metadata
        val pb = ctrl.playbackState
        val pkg = ctrl.packageName
        val label = runCatching {
            val ai = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))

        _mediaState.value = ExternalMediaState(
            packageName = pkg,
            appLabel = label,
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().ifBlank { "Đang phát media" },
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            isPlaying = pb?.state == PlaybackState.STATE_PLAYING,
            durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            positionMs = pb?.position ?: 0L
        )
    }
}
```

### 8.3. Bộ Định tuyến Lệnh Liên Ứng dụng từ Gemini (`GeminiIntentActionRouter`)

Khi người dùng hỏi Gemini (qua `WristVoiceBridge`, Share Intent, hoặc ô hỏi nhanh Coolwalk), hệ thống không chỉ đọc chữ — mà phân tích ý định tiếng Việt/Anh để bắn `OrchestratorCommand` thẳng sang `CrossAppOrchestrationBus`:

| Mẫu câu / Ý định (VN & EN) | `OrchestratorCommand` phát ra | Hành động thực thi |
|---|---|---|
| `"dẫn đường đến <POI> [bằng xe máy/ô tô]"`, `"navigate to <POI>"` | `StartNavigation(query, mode, wakeWazeRadar=true)` | Mở Google Maps `mode=l` (hoặc `d`/`w`) + đánh thức radar Waze Mod chạy nền |
| `"qua bài"`, `"bài tiếp"`, `"next song"` | `MediaTransport(MediaAction.NEXT)` | Nhảy bài trên Spotify / YouTube Music / Zing MP3 |
| `"bài trước"`, `"previous"` | `MediaTransport(MediaAction.PREVIOUS)` | Quay lại bài trước |
| `"tạm dừng nhạc"`, `"dừng nhạc"`, `"tiếp tục nhạc"` | `MediaTransport(MediaAction.PAUSE / PLAY / PLAY_PAUSE)` | Điều khiển media tức thời không cần chạm màn hình |
| `"xem danh sách ngã rẽ"`, `"chuyển tab bản đồ"` | `SwitchCockpitTab(STEP_AND_HAZARD_LIST / MAP_GNAVI_WAZE)` | Chuyển tab `[🗺️ \| ↱ \| ☰]` trên Coolwalk HUD |
| Câu trả lời có POI (không phải lệnh media) | Trả `GeminiWatchCard` + nút handoff 1 chạm | Đẩy thẻ Gemini lên Watch + ghim nút `Đi ngay (mode=l)` / `Waze Mod` |

```kotlin
package com.redmiwatch.navcopilot.bridge.gemini

import com.redmiwatch.navcopilot.core.model.*

class GeminiIntentActionRouter(
    private val poiExtractor: PoiEntityExtractor = PoiEntityExtractor()
) {
    /** Trả về danh sách OrchestratorCommand trích xuất từ câu lệnh người dùng hoặc câu trả lời Gemini */
    fun routeUserUtterance(utterance: String, defaultMode: TravelMode = TravelMode.TWO_WHEELER): List<OrchestratorCommand> {
        val text = utterance.trim()
        val commands = mutableListOf<OrchestratorCommand>()

        when {
            NEXT_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.MediaTransport(MediaAction.NEXT))
            PREV_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.MediaTransport(MediaAction.PREVIOUS))
            PAUSE_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.MediaTransport(MediaAction.PAUSE))
            PLAY_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.MediaTransport(MediaAction.PLAY))
        }

        NAV_CMD_RE.find(text)?.let { m ->
            val rawDest = m.groupValues[1].trim()
                .replace(Regex("(?i)\\s*bằng\\s*(?:xe máy|ô tô|đi bộ|xe đạp).*$"), "")
                .trim()
            val mode = when {
                Regex("(?i)ô tô|xe hơi|car").containsMatchIn(text) -> TravelMode.CAR
                Regex("(?i)đi bộ|walk").containsMatchIn(text) -> TravelMode.WALK
                Regex("(?i)xe đạp|bike|bicycle").containsMatchIn(text) -> TravelMode.BICYCLE
                else -> defaultMode
            }
            if (rawDest.length >= 2) {
                commands.add(OrchestratorCommand.StartNavigation(rawDest, mode, wakeWazeRadar = true))
            }
            Unit
        } ?: run {
            if (commands.isEmpty()) {
                // Không phải lệnh trực tiếp -> thử kiểm tra địa chỉ POI trong text trả lời
                poiExtractor.extractTop3(text).firstOrNull()?.takeIf { it.confidence >= 0.88f }?.let { dest ->
                    commands.add(OrchestratorCommand.StartNavigation(dest.fullAddress, defaultMode, wakeWazeRadar = true))
                }
            }
        }

        when {
            TAB_LIST_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.SwitchCockpitTab(CockpitViewTab.STEP_AND_HAZARD_LIST))
            TAB_TURN_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.SwitchCockpitTab(CockpitViewTab.TURN_BY_TURN_FOCUS))
            TAB_MAP_RE.containsMatchIn(text) -> commands.add(OrchestratorCommand.SwitchCockpitTab(CockpitViewTab.MAP_GNAVI_WAZE))
        }
        return commands
    }

    companion object {
        private val NEXT_RE = Regex("(?i)(qua bài|bài tiếp|chuyển bài|next (?:song|track)|skip)")
        private val PREV_RE = Regex("(?i)(bài trước|lùi bài|quay lại bài|previous (?:song|track))")
        private val PAUSE_RE = Regex("(?i)(tạm dừng nhạc|dừng nhạc|tắt nhạc|pause music)")
        private val PLAY_RE = Regex("(?i)(mở nhạc lại|phát tiếp|tiếp tục nhạc|resume music|play music)")
        private val NAV_CMD_RE = Regex("(?i)(?:dẫn đường|chỉ đường|đi đến|tới|navigate to|drive to|ride to)\\s+(.+)")
        private val TAB_LIST_RE = Regex("(?i)(danh sách rẽ|danh sách ngã rẽ|step list)")
        private val TAB_TURN_RE = Regex("(?i)(màn hình rẽ|tập trung rẽ|turn focus)")
        private val TAB_MAP_RE = Regex("(?i)(mở bản đồ|về bản đồ|map view)")
    }
}
```

### 8.4. Choreography: Waze-over-GGMaps-and-Spotify Preemption (Coolwalk)

```mermaid
sequenceDiagram
    participant SP as Spotify / YT Music
    participant GM as Google Maps (Primary)
    participant WZ as Waze Mod (Radar)
    participant BUS as OrchestrationBus + Fusion
    participant TTS as Audio Ducking + TTS (Spec 03)
    participant HUD as Coolwalk HUD + Watch 410×502

    SP-->>BUS: ExternalMediaState(isPlaying=true, "Nơi Này Có Anh")
    GM-->>BUS: NavigationFrame(TURN_RIGHT, 487m, "Võ Văn Kiệt") + TripSummary("32 ph | 15 km | 16:22")
    BUS->>HUD: Gnavi Card + Media Mini-Card (ổn định, không rung)

    WZ->>BUS: HazardAlert(RED_LIGHT_CAMERA, 300m, limit=50)
    BUS->>BUS: PreemptHazardAlert (PREEMPT_IMMEDIATE, TTL=6000ms)
    par Duck & Cảnh báo đồng bộ
        BUS->>TTS: requestAudioFocus(GAIN_TRANSIENT_MAY_DUCK)
        TTS-->>SP: Hạ âm lượng Spotify mượt (~20%)
        TTS-->>HUD: Phát "Cảnh báo camera phạt nguội cách 300 mét, giới hạn 50!"
        BUS->>HUD: Slide-down pill đỏ "📸 Cam phạt nguội 50 km/h • 300m" + Rung cổ tay
    end

    Note over TTS,SP: Đọc xong -> abandonAudioFocus() -> Spotify tăng âm lượng lại mượt
    Note over BUS,HUD: Hết TTL 6.0s -> Silent restore (shouldVibrate=false) về thẻ "↱ 487 m Võ Văn Kiệt"
```

---

> **Trạng thái tích hợp:** Toàn bộ hợp đồng chuẩn `#11` **và** hợp đồng mở rộng `#16` (`WatchMapColorMode`, `CockpitViewTab`, `ExternalMediaState`, `MediaAction`, `OrchestratorCommand`, `TripSummaryMetrics`, `HazardEvent`) đã được tích hợp đầy đủ trong `02-MULTI-APP-BRIDGE-AND-CO-PILOT.md` và sẵn sàng cho `03`, `04` và `00-MASTER-SPECIFICATION.md`.
