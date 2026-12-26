# 01 — KIẾN TRÚC HỆ THỐNG, QUẢN LÝ NĂNG LƯỢNG, ĐỊNH TUYẾN ZERO-API & PIPELINE BUILD/USB

- **Dự án:** `RedmiWatchNavCoPilot` — Buồng lái Dẫn đường Độc lập Zero-API phong cách **Gnavi × Waze Mod Full-Color** & Trạm Điều phối Đa Tác Vụ kiểu **Android Auto "Coolwalk"** (Google Maps + Waze/Waze Mod + Spotify/YT Music + Google Gemini) cho **Redmi Watch 5 Lite**
- **Nền tảng mục tiêu:** Native Android (Kotlin 2.0+, Jetpack Compose, Coroutines/Flow), `minSdk = 29` (Android 10), `targetSdk = 34` / `compileSdk = 35` (Tương thích đầy đủ quy chuẩn bảo mật & dịch vụ nền Android 14 / Android 15)
- **Phần cứng đeo tay mục tiêu:** **Redmi Watch 5 Lite** (SoC SiFli SF32LB5xx, Xiaomi HyperOS RTOS, màn hình 1.96" AMOLED `410×502`, Bluetooth 5.3 BLE + Classic HFP với **Dual-Mic ENC & Loa ngoài tích hợp**, định vị độc lập 5 hệ thống vệ tinh GNSS L1)
- **Phạm vi tài liệu:** Đặc tả kiến trúc nền tảng (`01`), đóng vai trò xương sống kỹ thuật và hợp đồng dữ liệu lõi cho các phân hệ `02` (Multi-App Bridge & Fusion), `03` (Watch Tactical Map & Wrist Gemini SCO), và `04` (4-Way Cockpit HUD & USB Bench Lab).

---

## MỤC LỤC

1. [Kiến trúc Đa Mô-đun (Modular Package Structure), Hợp đồng Dữ liệu Lõi & `CrossAppOrchestrationBus`](#1-kiến-trúc-đa-mô-đun-modular-package-structure-hợp-đồng-dữ-liệu-lõi--crossapporchestrationbus)
2. [Dịch vụ Nền Android 14/15 (`ForegroundService`), Phân quyền, `MediaSessionManager` & Sinh tồn Pin OEM](#2-dịch-vụ-nền-android-1415-foregroundservice-phân-quyền-mediasessionmanager--sinh-tồn-pin-oem)
3. [Cổng Kiểm soát Bluetooth Nghiêm ngặt (`WatchConnectionGatekeeper`) — 0% Hao Pin Chờ](#3-cổng-kiểm-soát-bluetooth-nghiêm-ngặt-watchconnectiongatekeeper--0-hao-pin-chờ)
4. [Bộ Máy Định Tuyến Google Maps Zero-API, Bản Đồ Vector `:map:engine` (`MapLibre` + `OpenFreeMap`) & Đồng Hiện PiP/Split-Screen](#4-bộ-máy-định-tuyến-google-maps-zero-api-bản-đồ-vector-mapengine-maplibre--openfreemap--đồng-hiện-pipsplit-screen)
5. [Đồng Hồ Tốc Độ GPS Thời Gian Thực & Chiến Lược GNSS 5 Hệ Thống Của SiFli RTOS](#5-đồng-hồ-tốc-độ-gps-thời-gian-thực--chiến-lược-gnss-5-hệ-thống-của-sifli-rtos)
6. [Pipeline Build Cục Bộ Không Cần Android Studio & Triển Khai USB Debugging](#6-pipeline-build-cục-bộ-không-cần-android-studio--triển-khai-usb-debugging)

---

## 1. Kiến trúc Đa Mô-đun (Modular Package Structure), Hợp đồng Dữ liệu Lõi & `CrossAppOrchestrationBus`

### 1.1. Triết lý Kiến trúc Tổng thể

Hệ thống được thiết kế theo mô hình **Event-Driven Reactive Clean Architecture** kết hợp **Strict Hardware Gatekeeping** và **Android Auto "Coolwalk" Cross-App Orchestration**:
- **Không phụ thuộc Cloud/API trả phí:** Toàn bộ định tuyến xe máy (`mode=l`), bản đồ vector full-color (`MapLibre Native Compose` + `OpenFreeMap`), trích xuất thông báo dẫn đường, phân loại bitmap mũi tên, đo tốc độ GPS và đồng bộ lộ trình GNSS đều vận hành 100% cục bộ / miễn phí Zero-API trên thiết bị Android.
- **Điều phối chéo kiểu Android Auto ("Coolwalk" Bus):** `CrossAppOrchestrationBus` điều phối 2 chiều giữa **Google Maps ↔ Waze Mod ↔ Spotify / YouTube Music / Zing MP3 (qua `MediaSessionManager`) ↔ Google Gemini ↔ Redmi Watch 5 Lite** (đóng vai trò vô-lăng điều khiển trên cổ tay).
- **Zero-Idle-Drain (0% pin khi không dùng):** Không có bất kỳ vòng lặp polling nền hay GPS listener nào được phép chạy khi **Redmi Watch 5 Lite** ngắt kết nối Bluetooth hoặc khi đã kết thúc hành trình (`Đã đến đích`).
- **Tách biệt rõ 10 phân hệ Gradle (`:app`, `:core`, `:data`, `:map:engine`, `:bridge`, `:fusion`, `:watch-render`, `:voice`, `:hud`, `:lab`):** Đảm bảo khả năng kiểm thử độc lập trên bàn làm việc qua cáp USB (`:lab`) mà không cần ra đường thực tế mới test được luồng đẩy bản đồ Gnavi × Waze lên đồng hồ hay micro Bluetooth SCO.

```mermaid
flowchart TD
    subgraph AppLayer[":app (Orchestrator, DI Root & AndroidManifest)"]
        Gatekeeper["WatchConnectionGatekeeper"]
        OrchSvc["CoPilotOrchestratorService"]
        ZeroNav["ZeroApiRoutingEngine"]
        GpsEng["PhoneGpsSpeedometerEngine"]
    end

    subgraph UILayer["Tầng Giao diện Coolwalk & Bản Đồ (Spec 01 & 04)"]
        HUD[":hud (Coolwalk 3-Pane 4-Way HUD, Watch Twin, Media Card, Permission Doctor)"]
        MAPENG[":map:engine (MapLibre Native Compose + OpenFreeMap Gnavi x Waze Full-Color)"]
        LAB[":lab (USB Bench Route Simulator & Chromatic Watch Calibrator)"]
    end

    subgraph DomainBridge["Tầng Cầu nối & Hợp nhất (Spec 02)"]
        BRIDGE[":bridge (NotificationListener + MediaSessionManager: GG Maps + Waze Mod + Spotify + Gemini)"]
        FUSION[":fusion (Dual-Nav Arbitrator, Trip Summary & 500m-200m-50m Throttler)"]
    end

    subgraph WristOutput["Tầng Đầu ra & Giọng nói Cổ tay (Spec 03)"]
        WRENDER[":watch-render (Layer 1 Chromatic Gnavi Emoji + Layer 2 Full-Color 410x502 Raster)"]
        VOICE[":voice (BT HFP SCO Mic/Speaker, Ducking TTS, Steering-Wheel MediaSession, CallRedirect)"]
    end

    subgraph Foundation["Tầng Nền tảng & Điều phối Trung tâm (Spec 01)"]
        DATA[":data (Room DB, DataStore, Health Connect & GPX Importer, Link Resolver)"]
        CORE[":core (Canonical Models, CrossAppOrchestrationBus, Gatekeeper & OEM Contracts)"]
    end

    Gatekeeper --> OrchSvc
    OrchSvc --> GpsEng
    OrchSvc --> FUSION
    OrchSvc --> WRENDER
    OrchSvc --> VOICE

    HUD --> MAPENG
    HUD --> ZeroNav
    HUD --> Gatekeeper
    HUD <--> CORE
    LAB --> FUSION
    LAB --> WRENDER
    LAB --> VOICE

    BRIDGE <--> CORE
    BRIDGE --> FUSION
    GpsEng --> FUSION
    FUSION --> WRENDER
    FUSION --> VOICE
    FUSION --> HUD
    VOICE <--> CORE

    ZeroNav --> DATA
    GpsEng --> DATA
    HUD --> DATA
    MAPENG --> CORE
    FUSION --> CORE
    WRENDER --> CORE
    DATA --> CORE
```

### 1.2. Cấu trúc Thư mục & Package Chuẩn (`com.redmiwatch.navcopilot`)

Toàn bộ dự án thống nhất namespace gốc `com.redmiwatch.navcopilot`. Cấu trúc cây thư mục Gradle Kotlin DSL (`settings.gradle.kts`):

```text
RedmiWatchNavCoPilot/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/
│   └── libs.versions.toml
├── scripts/
│   ├── setup-portable-sdk.ps1          # Cài đặt JDK 17 + cmdline-tools cục bộ trên Windows
│   ├── deploy-usb.ps1                  # Build APK + adb install + auto-grant permissions
│   └── tail-copilot-logs.ps1           # Lọc logcat thời gian thực cho tất cả phân hệ
│
├── core/                               # com.redmiwatch.navcopilot.core
│   └── src/main/kotlin/com/redmiwatch/navcopilot/core/
│       ├── model/                      # WatchConnectionState, ManeuverType, HazardType, ExternalMediaState, WatchMapColorMode, CockpitViewTab...
│       ├── contract/                   # Interfaces liên kết giữa 01, 02, 03, 04
│       ├── orchestrator/               # CrossAppOrchestrationBus & OrchestratorCommand (Android Auto Coolwalk Bus)
│       ├── bus/                        # CoPilotEventBus (SharedFlow/StateFlow nội bộ không rò rỉ bộ nhớ)
│       └── oem/                        # XiaomiHyperOsHelper, OemBatteryIntentFactory
│
├── data/                               # com.redmiwatch.navcopilot.data
│   └── src/main/kotlin/com/redmiwatch/navcopilot/data/
│       ├── db/                         # AppDatabase, SavedPlaceDao, WhitelistedWazeDao, WorkoutTrackDao
│       ├── datastore/                  # UserSettingsDataStore (MAC đồng hồ, ngưỡng tốc độ, glyph map, WatchMapColorMode)
│       ├── resolver/                   # MapsShortLinkResolver (OkHttp no-body redirect follower)
│       └── health/                     # HealthConnectWatchGnssRepository & GpxTrackImporter
│
├── map/engine/                         # :map:engine -> com.redmiwatch.navcopilot.map.engine (Spec 01 & 04)
│   └── src/main/kotlin/com/redmiwatch/navcopilot/map/engine/
│       ├── style/                      # GnaviWazeMapStyleBuilder (Google-Maps Day/Night + OpenFreeMap Vector Style JSON)
│       ├── camera/                     # BearingLocked3DCameraController (60° pitch, smooth bearing lock, 🎯 recenter)
│       └── compose/                    # GnaviWazeMapLibreCanvas (Route #1A73E8 + white chevrons + Waze hazard pins)
│
├── bridge/                             # com.redmiwatch.navcopilot.bridge (Spec 02)
│   └── src/main/kotlin/com/redmiwatch/navcopilot/bridge/
│       ├── listener/                   # MultiAppNotificationBridgeService + RebindWatchdog
│       ├── gmaps/                      # GoogleMapsNotificationParser + ArrowBitmapClassifier
│       ├── waze/                       # WazeModDynamicSniffer + WazeHazardClassifier
│       └── gemini/                     # GeminiResponseChunker + PoiAddressExtractor
│
├── fusion/                             # com.redmiwatch.navcopilot.fusion (Spec 02)
│   └── src/main/kotlin/com/redmiwatch/navcopilot/fusion/
│       ├── arbitrator/                 # DualNavArbitrator (GG Maps Turn + Waze Mod Hazard)
│       └── throttle/                   # MilestoneHapticThrottler (500m -> 200m -> 50m + PREEMPT_IMMEDIATE)
│
├── watch-render/                       # com.redmiwatch.navcopilot.watchrender (Spec 03)
│   └── src/main/kotlin/com/redmiwatch/navcopilot/watchrender/
│       ├── tactical/                   # TacticalUnicodeMapRenderer (410x502, 5-8 dòng chuẩn)
│       ├── calibrator/                 # GlyphFallbackCalibrator (chống ký tự ô vuông □ tofu)
│       ├── dispatcher/                 # MiFitnessNotificationDispatcher (Non-Ongoing Repost Trick)
│       └── raster/                     # RasterMiniMapCanvas410x502 & WatchTransportAdapter
│
├── voice/                              # com.redmiwatch.navcopilot.voice (Spec 03)
│   └── src/main/kotlin/com/redmiwatch/navcopilot/voice/
│       ├── sco/                        # WristVoiceBridge (setCommunicationDevice BT SCO Mic/Speaker)
│       ├── tts/                        # DuckedVietnameseTtsMixer (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
│       └── trigger/                    # WatchMediaSessionBridge (⏭️/⏮️) & GeminiCallRedirectionService
│
├── hud/                                # com.redmiwatch.navcopilot.hud (Spec 04)
│   └── src/main/kotlin/com/redmiwatch/navcopilot/hud/
│       ├── orientation/                # FourWayOrientationController (0°, 90°, 180°, 270°)
│       ├── cockpit/                    # AmoledCockpitScreen, SpeedometerGauge, PipDockZone
│       └── doctor/                     # XiaomiMiFitnessPermissionDoctorScreen
│
├── lab/                                # com.redmiwatch.navcopilot.lab (Spec 04)
│   └── src/main/kotlin/com/redmiwatch/navcopilot/lab/
│       ├── simulator/                  # VietnamRouteReplayEngine (1x/3x speed, Waze traps, Overspeed)
│       └── bench/                      # UsbBenchLabScreen (Fire Watch Card, Test SCO Loopback)
│
└── app/                                # com.redmiwatch.navcopilot
    ├── src/main/AndroidManifest.xml
    └── src/main/kotlin/com/redmiwatch/navcopilot/
        ├── NavCoPilotApplication.kt
        ├── MainActivity.kt
        ├── gatekeeper/                 # WatchConnectionGatekeeperImpl + BtWatchEventReceiver
        ├── service/                    # CoPilotOrchestratorService & WristVoiceSessionService
        ├── routing/                    # ZeroApiRoutingEngine
        └── location/                   # PhoneGpsSpeedometerEngine
```

### 1.3. Khai báo `settings.gradle.kts`

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "RedmiWatchNavCoPilot"
include(
    ":app",
    ":core",
    ":data",
    ":map:engine",
    ":bridge",
    ":fusion",
    ":watch-render",
    ":voice",
    ":hud",
    ":lab"
)
```

### 1.4. Hợp đồng Dữ liệu Lõi (`:core:model`) — Dùng Chung Xuyên Suốt `01`–`04`

Để tránh mọi xung đột kiểu dữ liệu giữa các phân hệ, module `:core` định nghĩa các domain model bất biến (`@Immutable` cho Compose) như sau:

```kotlin
package com.redmiwatch.navcopilot.core.model

import kotlinx.coroutines.flow.StateFlow

/**
 * Chế độ phương tiện cho Google Maps Zero-API Intent.
 * Lưu ý quan trọng tại Việt Nam: 'l' (Two-Wheeler) là chế độ xe máy chuyên biệt,
 * tự động tránh cao tốc cấm xe máy (như Pháp Vân - Cầu Giẽ, Long Thành - Dầu Giây).
 */
enum class TravelMode(val gmapsCode: String, val displayNameVi: String) {
    TWO_WHEELER("l", "Xe máy"),
    CAR("d", "Ô tô"),
    WALK("w", "Đi bộ"),
    BICYCLE("b", "Xe đạp")
}

/**
 * Trạng thái vòng đời của Gatekeeper kết nối Redmi Watch 5 Lite.
 */
enum class GatekeeperState {
    /** Đồng hồ chưa ghép đôi hoặc đã ngắt Bluetooth -> 0% dịch vụ chạy nền, 0% hao pin */
    SLEEP_DISCONNECTED,

    /** Đồng hồ ĐANG KẾT NỐI BT, nhưng chưa bật dẫn đường -> Ngủ đông thụ động, GPS TẮT */
    WATCH_CONNECTED_STANDBY,

    /** Đồng hồ ĐANG KẾT NỐI BT + Hành trình đang chạy -> Bật FGS, GPS km/h, Fusion, Watch Map */
    ACTIVE_RIDE_CO_PILOT,

    /** Phiên đàm thoại rảnh tay Gemini qua Mic/Loa đồng hồ (Bluetooth HFP SCO đang mở) */
    ACTIVE_WRIST_VOICE_SCO,

    /** Vừa báo "Đã đến đích" -> Phát thông báo cuối rồi tự động hạ về STANDBY sau 5 giây */
    ARRIVAL_COOLDOWN
}

/**
 * Thông tin thiết bị Redmi Watch 5 Lite đã xác thực.
 */
data class ConnectedWatchInfo(
    val macAddress: String,
    val deviceName: String,
    val isHfpConnected: Boolean,
    val isAclConnected: Boolean,
    val batteryPercent: Int? = null, // Đọc từ HF Indicators / Battery Level nếu có
    val connectedSinceEpochMs: Long
)

/**
 * Chuẩn hóa 24 thao tác rẽ dùng chung cho Google Maps Parser (02), Watch Renderer (03) và HUD (04).
 */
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

/**
 * Phân loại 10 nhóm cảnh báo nguy hiểm từ Waze / Waze Mod hoặc hệ thống đo tốc độ.
 */
enum class HazardType {
    SPEED_CAMERA,           // 📸 Camera bắn tốc độ / Phạt nguội
    RED_LIGHT_CAMERA,       // 🚦 Camera vượt đèn đỏ
    POLICE_TRAP,            // 🚓 Cảnh sát giao thông / Chốt kiểm tra
    OVERSPEED_LIMIT,        // 🚨 Vượt quá ngưỡng tốc độ cài đặt / giới hạn đường
    ACCIDENT,               // 💥 Tai nạn phía trước
    POTHOLE_ROAD_HAZARD,    // ⚠️ Ổ gà / Công trường / Vật cản mặt đường
    STOPPED_VEHICLE,        // 🚙 Xe dừng đỗ nguy hiểm bên lề
    HEAVY_TRAFFIC,          // 🚗 Kẹt xe nghiêm trọng
    RAILROAD_OR_TOLL,       // 🚧 Đường sắt cắt ngang / Trạm thu phí
    UNKNOWN_HAZARD          // ❗ Cảnh báo giao thông khác
}

/**
 * Mức độ ưu tiên 4 cấp đẩy xuống Redmi Watch 5 Lite, Mixer TTS và màn hình HUD.
 */
enum class DispatchPriority {
    /** Cắt ngang ngay lập tức: Cảnh báo Waze Phạt nguội/CSGT, Quá tốc độ, Câu trả lời Gemini */
    PREEMPT_IMMEDIATE,

    /** Cột mốc khoảng cách chuẩn (Mới xuất hiện -> 500m -> 200m -> 50m/Rẽ ngay) */
    MILESTONE_NORMAL,

    /** Thông tin bổ trợ mức thấp (kẹt xe nhẹ, cập nhật phụ) */
    ADVISORY_LOW,

    /** Chỉ cập nhật màn hình HUD điện thoại/tablet ( hoặc khôi phục yên lặng), KHÔNG rung đồng hồ */
    SILENT_HUD_ONLY
}

/**
 * Telemetry tốc độ thực tế từ PhoneGpsSpeedometerEngine (hỗ trợ cả giới hạn cài đặt và giới hạn động).
 */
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
    val effectiveLimitKmh: Int
        get() = dynamicLimitKmh ?: configuredLimitKmh
}

/**
 * Chế độ hiển thị màu sắc bản đồ trên Redmi Watch 5 Lite (dùng chung cho Watch Renderer 03 & Watch Twin Preview 04).
 */
enum class WatchMapColorMode {
    /** Layer 1 (Stock Mi Fitness <0.2s): Gnavi x Waze Mod sử dụng Color-Bitmap Emojis 🟦🟨🟩🟥🔵⭕ */
    CHROMATIC_EMOJI_GNAVI,

    /** Layer 1 (Chế độ tối giản tương phản cao): ASCII/Unicode đơn sắc cho mắt nhạy cảm ánh sáng */
    MONO_TACTICAL_ASCII,

    /** Layer 2 (Full-Color AMOLED Canvas 410x502): Live Twin Preview, Watchface Photo-Sync & .rpk/BLE Lab */
    FULL_COLOR_RASTER_410X502
}

/**
 * 3 chế độ hiển thị chính trên thanh chuyển đổi đáy [🗺️ Map | ↱ Turn | ☰ List] (phong cách Gnavi + Coolwalk).
 */
enum class CockpitViewTab {
    MAP_GNAVI_WAZE,
    TURN_BY_TURN_FOCUS,
    STEP_AND_HAZARD_LIST
}

/**
 * Các hành động điều khiển phát nhạc đa ứng dụng (Spotify, YouTube Music, Zing MP3...).
 */
enum class MediaAction {
    PLAY_PAUSE,
    PLAY,
    PAUSE,
    NEXT,
    PREVIOUS
}

/**
 * Trạng thái trình phát nhạc bên ngoài đọc từ MediaSessionManager (Zero-Extra-Permission).
 */
data class ExternalMediaState(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val artist: String,
    val isPlaying: Boolean,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L
)

/**
 * Bí danh chuẩn hóa dùng chung xuyên suốt các mô-đun (`HazardAlert` & `NavigationFrame`
 * được định nghĩa chi tiết trong `:core:model` tại Spec `02` §1.1).
 */
typealias HazardEvent = HazardAlert

/**
 * Tập lệnh điều phối chéo kiểu Android Auto "Coolwalk" chạy qua CrossAppOrchestrationBus.
 */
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

/**
 * Trạng thái tổng hợp toàn hệ thống (Single Source of Truth cho HUD Coolwalk, Watch & Lab).
 */
data class CoPilotSystemSnapshot(
    val gatekeeperState: GatekeeperState,
    val connectedWatch: ConnectedWatchInfo?,
    val activeTravelMode: TravelMode,
    val activeCockpitTab: CockpitViewTab = CockpitViewTab.MAP_GNAVI_WAZE,
    val watchMapColorMode: WatchMapColorMode = WatchMapColorMode.CHROMATIC_EMOJI_GNAVI,
    val isGoogleMapsActive: Boolean,
    val activeWazePackage: String?,
    val externalMedia: ExternalMediaState? = null,
    val isGeminiVoiceReady: Boolean,
    val speedTelemetry: SpeedTelemetry?,
    val isSimulationMode: Boolean
)
```

### 1.5. Trục Điều Phối Chéo Kiểu Android Auto "Coolwalk" (`:core:orchestrator.CrossAppOrchestrationBus`)

Thay vì để từng phân hệ gọi chéo nhau rối rắm, mọi tương tác đa ứng dụng (Gemini ra lệnh đi đường + mở Waze radar, nút `⏭️`/`⏮️` từ Redmi Watch 5 Lite điều khiển Spotify/YT Music, Waze Mod cắt ngang nhạc nền & đẩy thẻ đỏ lên Coolwalk HUD + Watch) đều đi qua **`CrossAppOrchestrationBus`** đơn hướng, bất đồng bộ và không khóa luồng:

```kotlin
package com.redmiwatch.navcopilot.core.orchestrator

import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Trục điều phối trung tâm kiểu Android Auto "Coolwalk" kết nối 2 chiều:
 * Google Maps <-> Waze Mod <-> Spotify/YouTube Music <-> Gemini <-> Redmi Watch 5 Lite.
 */
interface CrossAppOrchestrationBus {
    val commands: SharedFlow<OrchestratorCommand>
    val activeCockpitTab: StateFlow<CockpitViewTab>
    val externalMediaState: StateFlow<ExternalMediaState?>
    val watchMapColorMode: StateFlow<WatchMapColorMode>

    fun dispatch(command: OrchestratorCommand)
    fun publishExternalMedia(state: ExternalMediaState?)
    fun setWatchMapColorMode(mode: WatchMapColorMode)
}

class CrossAppOrchestrationBusImpl : CrossAppOrchestrationBus {
    private val _commands = MutableSharedFlow<OrchestratorCommand>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val commands: SharedFlow<OrchestratorCommand> = _commands.asSharedFlow()

    private val _activeCockpitTab = MutableStateFlow(CockpitViewTab.MAP_GNAVI_WAZE)
    override val activeCockpitTab: StateFlow<CockpitViewTab> = _activeCockpitTab.asStateFlow()

    private val _externalMediaState = MutableStateFlow<ExternalMediaState?>(null)
    override val externalMediaState: StateFlow<ExternalMediaState?> = _externalMediaState.asStateFlow()

    private val _watchMapColorMode = MutableStateFlow(WatchMapColorMode.CHROMATIC_EMOJI_GNAVI)
    override val watchMapColorMode: StateFlow<WatchMapColorMode> = _watchMapColorMode.asStateFlow()

    override fun dispatch(command: OrchestratorCommand) {
        if (command is OrchestratorCommand.SwitchCockpitTab) {
            _activeCockpitTab.value = command.tab
        }
        _commands.tryEmit(command)
    }

    override fun publishExternalMedia(state: ExternalMediaState?) {
        _externalMediaState.value = state
    }

    override fun setWatchMapColorMode(mode: WatchMapColorMode) {
        _watchMapColorMode.value = mode
    }
}
```

---

## 2. Dịch vụ Nền Android 14/15 (`ForegroundService`), Phân quyền, `MediaSessionManager` & Sinh tồn Pin OEM

### 2.1. Kiến trúc Phân tách `ForegroundService` Chuẩn Android 14 (API 34) & Android 15 (API 35)

Từ Android 14/15, Google áp đặt kiểm tra nghiêm ngặt ở cấp `ActivityManagerService` đối với `foregroundServiceType`:
1. Mọi `ForegroundService` bắt buộc khai báo đúng `android:foregroundServiceType` trong `AndroidManifest.xml` **VÀ** có quyền `FOREGROUND_SERVICE_<TYPE>` tương ứng.
2. Khi gọi `ServiceCompat.startForeground(service, id, notification, types)`, ứng dụng **phải đang sở hữu đủ runtime permissions** của từng cờ được truyền vào tại đúng thời điểm gọi; nếu truyền cờ `FOREGROUND_SERVICE_TYPE_MICROPHONE` khi chưa mở phiên thu âm hợp lệ từ tương tác người dùng hoặc thiết bị kết nối, hệ thống sẽ ném `SecurityException` hoặc `ForegroundServiceStartNotAllowedException`.
3. Đặc biệt trên Android 14/15: **Không nên gộp cứng cờ `microphone` vào dịch vụ chạy suốt chuyến đi**. Thay vào đó, ta dùng **Kiến trúc Bitmask Động 2 Tầng**:

| Dịch vụ / Thành phần | Loại Service (`foregroundServiceType`) | Điều kiện Khởi chạy & Hạ cấp | Quyền Runtime Yêu cầu Trước Khi `startForeground` |
| :--- | :--- | :--- | :--- |
| **`CoPilotOrchestratorService`** | `connectedDevice\|location\|mediaPlayback\|specialUse` | Chỉ chạy khi `WatchConnectionGatekeeper` xác nhận **Redmi Watch 5 Lite đang kết nối BT** (hoặc bật Lab Bypass) VÀ có hành trình hoạt động. Truyền bitmask linh hoạt: luôn có `CONNECTED_DEVICE`; cộng thêm `LOCATION` khi đã cấp `ACCESS_FINE_LOCATION`; cộng thêm `MEDIA_PLAYBACK` khi kích hoạt `MediaSessionCompat` / TTS Ducking (`SPECIAL_USE` dự phòng cho USB Bench Lab). | `BLUETOOTH_CONNECT` (API 31+), `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` |
| **`WristVoiceSessionService`** | `connectedDevice\|microphone` | Dịch vụ ngắn hạn (Ephemeral FGS, chỉ sống 8–25 giây mỗi lần hỏi Gemini từ cổ tay). Kích hoạt từ miễn trừ hợp lệ Android 14/15: (1) `GeminiCallRedirectionService` chặn số `"🤖 Gemini"`, (2) Nút cứng `KEYCODE_MEDIA_NEXT` từ Bluetooth đồng hồ qua `MediaSession`, hoặc (3) Quyền Companion Device (`REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND`). Thu âm SCO xong và đọc TTS xong -> `stopSelf()` ngay lập tức! | `RECORD_AUDIO`, `BLUETOOTH_CONNECT` |
| **`MultiAppNotificationBridgeService`** | `NotificationListenerService` (System-bound) | Do hệ điều hành Android tự bind khi người dùng cấp quyền Notification Access. Khi đồng hồ ngắt kết nối (và không bật Lab Bypass), hàm `onNotificationPosted()` thoát sớm ở dòng số 1 (`if (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value) return`), tốn **0.00% CPU**. | Cấp trong Cài đặt hệ thống (`BIND_NOTIFICATION_LISTENER_SERVICE`) |
| **`GeminiCallRedirectionService`** | `CallRedirectionService` (System-bound on-demand) | Hệ thống Android Telecom chỉ bind trong ~5ms khi có cuộc gọi đi để kiểm tra số quay từ Danh bạ yêu thích đồng hồ (`*999` / `0000` `"🤖 Gemini"`). Gọi `cancelCall()` trong `0ms` và đánh thức `WristVoiceSessionService`. | Vai trò `RoleManager.ROLE_CALL_REDIRECTION` |

> [!IMPORTANT]
> **Tại sao không cần lạm dụng `specialUse` ở chế độ mặc định?**
> Google Play và Android 15 kiểm duyệt rất gắt `specialUse`. Tổ hợp chuẩn `connectedDevice` (đồng hồ thông minh Bluetooth), `location` (đo tốc độ GPS), `mediaPlayback` (MediaSession điều khiển trên cổ tay & TTS dẫn đường) và `microphone` (phiên thoại Gemini ngắn hạn) đáp ứng 100% quy chuẩn chính thức của Android 14/15 mà không vi phạm chính sách nền! Tuy nhiên, đối với bản APK cài trực tiếp qua USB (`debug`/`sideload`), ta vẫn khai báo dự phòng `specialUse` kèm `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` cho trường hợp người dùng chạy chế độ `USB Bench Lab` trên máy tính bảng Wi-Fi không bật GPS.

### 2.2. Khai báo `AndroidManifest.xml` Hoàn chỉnh (Production-Ready, API 29–35)

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <!-- ==================== QUYỀN BLUETOOTH (API 29-30 vs API 31+) ==================== -->
    <uses-permission
        android:name="android.permission.BLUETOOTH"
        android:maxSdkVersion="30" />
    <uses-permission
        android:name="android.permission.BLUETOOTH_ADMIN"
        android:maxSdkVersion="30" />
    <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
    <uses-permission
        android:name="android.permission.BLUETOOTH_SCAN"
        android:usesPermissionFlags="neverForLocation"
        tools:targetApi="s" />

    <!-- Companion Device Privileges: Miễn trừ khởi chạy FGS từ nền trên Android 14/15 -->
    <uses-feature android:name="android.software.companion_device_setup" android:required="false" />
    <uses-permission android:name="android.permission.REQUEST_COMPANION_RUN_IN_BACKGROUND" />
    <uses-permission android:name="android.permission.REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND" />

    <!-- ==================== QUYỀN VỊ TRÍ & ĐO TỐC ĐỘ GPS ==================== -->
    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <!-- Không ép buộc ACCESS_BACKGROUND_LOCATION vì FGS loại 'location' đang chạy có thông báo hiển thị -->

    <!-- ==================== QUYỀN ÂM THANH, MICRO SCO & THÔNG BÁO ==================== -->
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.INTERNET" />

    <!-- ==================== QUYỀN FOREGROUND SERVICE ANDROID 14/15 ==================== -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />

    <!-- ==================== QUYỀN SINH TỒN PIN & KHỞI ĐỘNG LẠI ==================== -->
    <uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />

    <!-- ==================== QUYỀN HEALTH CONNECT (ĐỒNG BỘ GNSS TỪ ĐỒNG HỒ) ==================== -->
    <uses-permission android:name="android.permission.health.READ_EXERCISE" />
    <uses-permission android:name="android.permission.health.READ_EXERCISE_ROUTES" />

    <!-- ==================== QUYỀN TRUY VẤN PACKAGE (SNIFFER WAZE MOD & GG MAPS) ==================== -->
    <uses-permission
        android:name="android.permission.QUERY_ALL_PACKAGES"
        tools:ignore="QueryAllPackagesPermission" />

    <queries>
        <package android:name="com.google.android.apps.maps" />
        <package android:name="com.waze" />
        <package android:name="com.xiaomi.wearable" /> <!-- Mi Fitness Quốc tế -->
        <package android:name="com.mi.health" />       <!-- Mi Fitness Nội địa -->
        <package android:name="com.google.android.apps.bard" />
        <package android:name="com.google.android.apps.healthdata" />
        <!-- Các trình phát nhạc phổ biến cho Coolwalk Universal Media Card -->
        <package android:name="com.spotify.music" />
        <package android:name="com.google.android.apps.youtube.music" />
        <package android:name="com.zing.mp3" />
        <package android:name="ht.nct" />
        <intent>
            <action android:name="android.intent.action.VIEW" />
            <data android:scheme="google.navigation" />
        </intent>
        <intent>
            <action android:name="android.intent.action.VIEW" />
            <data android:scheme="waze" />
        </intent>
        <intent>
            <action android:name="androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" />
        </intent>
    </queries>

    <!-- Không bắt buộc phần cứng GPS/Telephony để cài tốt trên mọi Android Tablet Wi-Fi -->
    <uses-feature android:name="android.hardware.location.gps" android:required="false" />
    <uses-feature android:name="android.hardware.bluetooth" android:required="false" />
    <uses-feature android:name="android.hardware.telephony" android:required="false" />

    <application
        android:name=".NavCoPilotApplication"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.RedmiWatchNavCoPilot">

        <!-- 1. MÀN HÌNH CHÍNH HUD 4 CHIỀU & NHẬN SHARE LINK TỪ GOOGLE MAPS / GEMINI -->
        <activity
            android:name="com.redmiwatch.navcopilot.MainActivity"
            android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|uiMode"
            android:exported="true"
            android:launchMode="singleTask"
            android:resizeableActivity="true"
            android:supportsPictureInPicture="false"
            android:screenOrientation="fullUser"
            android:keepScreenOn="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>

            <!-- Nhận link chia sẻ từ Google Maps (maps.app.goo.gl) hoặc văn bản địa chỉ từ Gemini -->
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="text/plain" />
            </intent-filter>

            <!-- Nhận geo: URI trực tiếp -->
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="geo" />
            </intent-filter>

            <!-- Health Connect Rationale (Android 13 trở xuống) -->
            <intent-filter>
                <action android:name="androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" />
            </intent-filter>
        </activity>

        <!-- Alias bắt buộc cho Health Connect trên Android 14+ (API 34+) -->
        <activity-alias
            android:name="ViewPermissionUsageActivity"
            android:exported="true"
            android:targetActivity="com.redmiwatch.navcopilot.MainActivity"
            android:permission="android.permission.START_VIEW_PERMISSION_USAGE">
            <intent-filter>
                <action android:name="android.intent.action.VIEW_PERMISSION_USAGE" />
                <category android:name="android.intent.category.HEALTH_PERMISSIONS" />
            </intent-filter>
        </activity-alias>

        <!-- 2. DỊCH VỤ ĐIỀU PHỐI CHÍNH (CHỈ CHẠY KHI ĐỒNG HỒ KẾT NỐI + ĐANG ĐI XE) -->
        <service
            android:name="com.redmiwatch.navcopilot.service.CoPilotOrchestratorService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="connectedDevice|location|mediaPlayback|specialUse">
            <property
                android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="usb_bench_simulation_and_smartwatch_navigation_bridge_when_gps_disabled" />
        </service>

        <!-- 3. DỊCH VỤ GIỌNG NÓI CỔ TAY NGẮN HẠN (BLUETOOTH HFP SCO MIC -> GEMINI -> LOA ĐỒNG HỒ) -->
        <service
            android:name="com.redmiwatch.navcopilot.service.WristVoiceSessionService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="connectedDevice|microphone" />

        <!-- 4. CẦU NỐI BẮT THÔNG BÁO ĐA ỨNG DỤNG (GOOGLE MAPS + WAZE MOD + GEMINI) -->
        <service
            android:name="com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService"
            android:exported="true"
            android:label="@string/notification_listener_label"
            android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
            <intent-filter>
                <action android:name="android.service.notification.NotificationListenerService" />
            </intent-filter>
            <meta-data
                android:name="android.service.notification.default_filter_types"
                android:value="conversations|alerting|ongoing" />
        </service>

        <!-- 5. DỊCH VỤ CHẶN 0MS DANH BẠ YÊU THÍCH "🤖 Gemini" TỪ ĐỒNG HỒ -->
        <service
            android:name="com.redmiwatch.navcopilot.voice.trigger.GeminiCallRedirectionService"
            android:exported="true"
            android:permission="android.permission.BIND_CALL_REDIRECTION_SERVICE">
            <intent-filter>
                <action android:name="android.telecom.CallRedirectionService" />
            </intent-filter>
        </service>

        <!-- 6. RECEIVER SỰ KIỆN BLUETOOTH ACL / HFP & MEDIA BUTTON -->
        <receiver
            android:name="com.redmiwatch.navcopilot.gatekeeper.BtWatchEventReceiver"
            android:enabled="true"
            android:exported="true">
            <intent-filter>
                <action android:name="android.bluetooth.device.action.ACL_CONNECTED" />
                <action android:name="android.bluetooth.device.action.ACL_DISCONNECTED" />
                <action android:name="android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED" />
                <action android:name="android.bluetooth.adapter.action.STATE_CHANGED" />
                <action android:name="android.intent.action.BOOT_COMPLETED" />
            </intent-filter>
        </receiver>

        <receiver
            android:name="androidx.media.session.MediaButtonReceiver"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MEDIA_BUTTON" />
            </intent-filter>
        </receiver>

    </application>
</manifest>
```

### 2.3. Logic Nâng/Hạ Bitmask `ForegroundService` An toàn Tuyệt đối trên Android 14/15

```kotlin
package com.redmiwatch.navcopilot.service

import android.Manifest
import android.app.Notification
import android.app.Service
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

object ForegroundServiceTypeResolver {

    /**
     * Tính toán tổ hợp cờ foregroundServiceType hợp lệ dựa trên quyền thực tế đang được cấp,
     * ngăn chặn 100% lỗi SecurityException trên Android 14 (API 34) và Android 15 (API 35).
     */
    fun resolveOrchestratorTypes(
        service: Service,
        needLocationSpeedometer: Boolean,
        needMediaSessionWristControl: Boolean,
        isUsbBenchSimulationWithoutBt: Boolean
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0

        var mask = 0

        val hasBtConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                service, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (hasBtConnect && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            }
        }

        val hasLocation = ContextCompat.checkSelfPermission(
            service, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            service, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (needLocationSpeedometer && hasLocation) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        }

        if (needMediaSessionWristControl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        }

        // Dự phòng duy nhất khi test mô phỏng USB trên Tablet không bật BT/GPS
        if (mask == 0 && isUsbBenchSimulationWithoutBt && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            mask = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }

        return mask
    }

    fun promoteSafely(
        service: Service,
        notificationId: Int,
        notification: Notification,
        resolvedMask: Int
    ) {
        ServiceCompat.startForeground(
            service,
            notificationId,
            notification,
            resolvedMask
        )
    }
}
```

### 2.4. Chiến lược Sinh tồn Pin Không Giới hạn trên Xiaomi HyperOS / Samsung OneUI / Android Tablet

Các bản ROM tùy biến (đặc biệt **Xiaomi HyperOS / MIUI** và **Samsung OneUI**) có cơ chế `PowerKeeper` / `Freecess` cực gắt, có thể đóng băng binder của `NotificationListenerService` hoặc giết cả `Mi Fitness` khiến đồng hồ không nhận được thông báo. Chúng ta giải quyết triệt để bằng 3 lớp phòng vệ:

#### Lớp 1: Điều hướng Intent Chính xác Từng Hãng (`OemBatterySurvivalHelper`)

```kotlin
package com.redmiwatch.navcopilot.core.oem

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

object OemBatterySurvivalHelper {

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    @SuppressLint("BatteryLife")
    fun buildDozeExemptionIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }

    /**
     * Danh sách Intent mở thẳng màn hình Autostart & Không hạn chế pin của Xiaomi HyperOS / MIUI,
     * Samsung OneUI, OPPO/ColorOS, Vivo. Nếu không khớp sẽ fallback về trang App Details chuẩn.
     */
    fun buildOemAutostartIntents(context: Context): List<Intent> = listOf(
        // 1. Xiaomi HyperOS / MIUI - Màn hình Tự khởi chạy (Autostart)
        Intent("miui.intent.action.OP_AUTO_START").apply {
            addCategory(Intent.CATEGORY_DEFAULT)
        },
        Intent().apply {
            component = ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity"
            )
        },
        // 2. Xiaomi HyperOS / MIUI - Tiết kiệm pin ứng dụng ("Không hạn chế / No restrictions")
        Intent().apply {
            component = ComponentName(
                "com.miui.powerkeeper",
                "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
            )
            putExtra("package_name", context.packageName)
            putExtra("package_label", "RedmiWatch Nav CoPilot")
        },
        // 3. Samsung OneUI - Device Care / Pin
        Intent().apply {
            component = ComponentName(
                "com.samsung.android.lool",
                "com.samsung.android.sm.battery.ui.BatteryActivity"
            )
        },
        // 4. Fallback chuẩn AOSP cho mọi Android Tablet
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    )

    fun launchFirstAvailableOemSetting(context: Context): Boolean {
        val pm = context.packageManager
        for (intent in buildOemAutostartIntents(context)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(pm) != null) {
                runCatching {
                    context.startActivity(intent)
                    return true
                }
            }
        }
        return false
    }
}
```

#### Lớp 2: Cơ chế Tự Hồi Sinh `NotificationListenerService` (`NotificationListenerRebindWatchdog`)

Trên Xiaomi HyperOS và một số tablet Android, sau khi cập nhật APK qua `adb install -r` hoặc sau khi máy ngủ sâu qua đêm, hệ thống vẫn hiển thị công tắc Notification Access = `ON` nhưng tiến trình `NotificationListenerService` không được bind lại (`isBound == false`). Ta cài đặt cơ chế tự động Rebind an toàn:

```kotlin
package com.redmiwatch.navcopilot.bridge.listener

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService

object NotificationListenerRebindWatchdog {

    @Volatile
    var isListenerActivelyConnected: Boolean = false

    fun isPermissionGrantedInSettings(context: Context): Boolean {
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val cn = ComponentName(context, MultiAppNotificationBridgeService::class.java)
        return flat.split(":").any { ComponentName.unflattenFromString(it) == cn }
    }

    /**
     * Gọi mỗi khi WatchConnectionGatekeeper phát hiện Redmi Watch 5 Lite vừa kết nối Bluetooth
     * hoặc khi người dùng mở màn hình HUD. Nếu quyền đã cấp nhưng Binder bị chết, ép hệ thống bind lại!
     */
    fun ensureBoundIfPermitted(context: Context) {
        if (!isPermissionGrantedInSettings(context) || isListenerActivelyConnected) return

        val cn = ComponentName(context, MultiAppNotificationBridgeService::class.java)
        // Bước 1: Yêu cầu chuẩn của Android API 24+
        runCatching {
            NotificationListenerService.requestRebind(cn)
        }

        // Bước 2: Nếu OEM cache bị kẹt sau khi cài đè APK qua USB, toggle Component state
        val pm = context.packageManager
        pm.setComponentEnabledSetting(
            cn,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
        pm.setComponentEnabledSetting(
            cn,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        runCatching {
            NotificationListenerService.requestRebind(cn)
        }
    }
}
```

#### Lớp 3: Bảo vệ Song hành `Mi Fitness` (`com.xiaomi.wearable` / `com.mi.health`)
Trong màn hình `Permission Doctor` (Spec `04`), hệ thống kiểm tra cả trạng thái cài đặt và chạy nền của **Mi Fitness**, nhắc người dùng bật **Khóa đa nhiệm (Lock in Recents)** + **Không hạn chế pin** cho cả `RedmiWatchNavCoPilot` lẫn `Mi Fitness`, đảm bảo đường ống BLE chuyển tiếp thông báo xuống Redmi Watch 5 Lite luôn đạt độ trễ `< 0.2s`.

### 2.5. Điều Khiển Trình Phát Nhạc Đa Ứng Dụng Không Cần Thêm Quyền (`MediaSessionManager` Zero-Extra-Permission)

Một điểm tinh túy của kiến trúc Android Auto "Coolwalk" trong dự án là tận dụng chính quyền **`BIND_NOTIFICATION_LISTENER_SERVICE`** (vốn đã được người dùng cấp cho `MultiAppNotificationBridgeService`) để truy cập hợp lệ API hệ thống **`MediaSessionManager.getActiveSessions(ComponentName)`** mà **không cần xin thêm bất kỳ quyền đặc biệt hay Accessibility Service nào**:

- **Danh sách mục tiêu tự động nhận diện:** Spotify (`com.spotify.music`), YouTube Music (`com.google.android.apps.youtube.music`), Zing MP3 (`com.zing.mp3`), NhacCuaTui (`ht.nct`), SoundCloud, Apple Music, Podcast... (tự động loại trừ session của chính `com.redmiwatch.navcopilot` để tránh vòng lặp phản hồi).
- **Cơ chế hoạt động (chi tiết trích xuất tại Spec `02` và gắn thẻ trên Coolwalk HUD tại Spec `04`):**

```kotlin
package com.redmiwatch.navcopilot.core.contract

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService

/**
 * Tiện ích chuẩn hóa truy cập MediaSessionManager bằng chính ComponentName của NotificationListenerService,
 * cho phép đọc Metadata (tên bài hát, ca sĩ, trạng thái Play/Pause) và điều khiển TransportControls
 * của Spotify / YouTube Music / Zing MP3 với 0 quyền phát sinh thêm.
 */
object ZeroExtraPermissionMediaSessionProvider {

    fun listenerComponent(context: Context): ComponentName =
        ComponentName(context, MultiAppNotificationBridgeService::class.java)

    fun getExternalActiveControllers(context: Context): List<MediaController> {
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: return emptyList()
        return runCatching {
            manager.getActiveSessions(listenerComponent(context))
                .filter { it.packageName != context.packageName }
        }.getOrDefault(emptyList())
    }
}
```

> [!TIP]
> Khi `WatchConnectionGatekeeper` chuyển về `SLEEP_DISCONNECTED`, bộ lắng nghe `OnActiveSessionsChangedListener` cũng tự động hủy đăng ký (`removeOnActiveSessionsChangedListener`) để đảm bảo **0% hao pin chờ**.

---

## 3. Cổng Kiểm soát Bluetooth Nghiêm ngặt (`WatchConnectionGatekeeper`) — 0% Hao Pin Chờ

### 3.1. Quy tắc Vàng Về Năng Lượng

> [!CAUTION]
> **QUY TẮC BẤT DI BẤT DỊCH:** Toàn bộ dịch vụ nặng (`CoPilotOrchestratorService`, `FusedLocationProviderClient` GPS 1Hz, `TextToSpeech`, `MediaSessionCompat`, `WristVoiceSessionService`, bộ phân tích Bitmap Google Maps/Waze) **TUYỆT ĐỐI CHỈ ĐƯỢC PHÉP CHẠY** khi chiếc **Redmi Watch 5 Lite** đã ghép đôi đang thực sự **kết nối Bluetooth hoạt động** với điện thoại/máy tính bảng (ngoại trừ khi nhà phát triển chủ động gạt nút *"USB Bench Simulation Override"* trong phòng Lab khi test không cần đồng hồ).

Ngay tại khoảnh khắc:
1. **Redmi Watch 5 Lite ngắt kết nối Bluetooth** (tháo đồng hồ để ở nhà, hết pin, đi xa khỏi tầm BT 10m, hoặc tắt Bluetooth); **HOẶC**
2. **Người dùng đã tới nơi** (Google Maps/Waze báo `"Đã đến đích"` / `"Arrived"` hoặc khoảng cách GPS tới tọa độ đích `< 25m` duy trì trong 15 giây):

Hệ thống lập tức thực thi chuỗi **Instant Zero-Battery Shutdown**:
- Hủy đăng ký `FusedLocationProviderClient.removeLocationUpdates()` ngay trong `< 50ms`.
- Ngắt kênh âm thanh Bluetooth SCO (nếu đang mở), giải phóng `AudioFocus` và `TextToSpeech`.
- Xóa thông báo ongoing của dịch vụ và gọi `CoPilotOrchestratorService.stopSelf()`.
- Đưa mức tiêu thụ CPU và GPS của ứng dụng về đúng **0.0%**.

### 3.2. Cơ chế Xác thực Đa Tầng Đúng Thiết bị **Redmi Watch 5 Lite**

Vì điện thoại/tablet có thể kết nối cùng lúc với tai nghe TWS, loa Bluetooth hoặc đồng hồ khác, `WatchConnectionGatekeeper` không bao giờ chỉ kiểm tra "Bluetooth đang bật", mà xác minh chính xác **Redmi Watch 5 Lite** qua 3 tiêu chí kết hợp:

1. **Định danh Thiết bị (Device Identity Matcher):**
   - Ưu tiên 1: Khớp chính xác địa chỉ MAC đã được người dùng ghim trong `UserSettingsDataStore` (`pinnedWatchMacAddress`).
   - Ưu tiên 2 (Auto-Discovery lần đầu): Quét danh sách `BluetoothAdapter.bondedDevices`, khớp biểu thức chính quy tên thiết bị `(?i).*(redmi\s*watch\s*5\s*lite|m2352w1).*` (mã model phần cứng của Redmi Watch 5 Lite là `M2352W1`).
2. **Kiểm tra Kết nối Thực tế (Active Link Verification):**
   - **Tầng Classic HFP (`BluetoothProfile.HEADSET`):** Redmi Watch 5 Lite có Mic kép ENC & Loa đàm thoại nên luôn duy trì profile Hands-Free (`BluetoothHeadset.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED`) với điện thoại/tablet hỗ trợ thoại BT. Đây là nguồn xác thực chính xác nhất cho cả dẫn đường lẫn trợ lý giọng nói cổ tay Gemini!
   - **Tầng ACL & BLE GATT Fallback (`BluetoothManager.getConnectedDevices(BluetoothProfile.GATT)` + `BluetoothDevice.isConnected` hidden/ACL tracker):** Trên một số máy tính bảng Android chỉ có Wi-Fi (không có stack Telephony nên không mount profile HFP Headset mặc định), Redmi Watch 5 Lite kết nối qua BLE GATT với Mi Fitness và sự kiện `ACTION_ACL_CONNECTED` / `ACTION_ACL_DISCONNECTED`. Gatekeeper theo dõi đồng thời cả HFP lẫn BLE GATT/ACL để tương thích 100% trên cả Điện thoại lẫn Tablet!
3. **Liên kết `CompanionDeviceManager` (Android 12–15):**
   - Khi ghép nối lần đầu trong app, gọi `CompanionDeviceManager.associate()` với `BluetoothDeviceFilter` lọc `Redmi Watch 5 Lite`. Khi được liên kết làm Companion Device, Android 14/15 tự động cấp quyền miễn trừ khởi chạy `ForegroundService` từ nền ngay khi đồng hồ kết nối hoặc khi người dùng ra lệnh từ Google Maps / Waze!

### 3.3. Máy Trạng Thái Vòng Đời `WatchConnectionGatekeeper`

```mermaid
stateDiagram-v2
    [*] --> SLEEP_DISCONNECTED: Khởi động App / Boot

    SLEEP_DISCONNECTED --> WATCH_CONNECTED_STANDBY: Redmi Watch 5 Lite kết nối BT (HFP hoặc BLE ACL)
    WATCH_CONNECTED_STANDBY --> SLEEP_DISCONNECTED: Đồng hồ mất kết nối BT (sau 3s chống nhiễu RF)

    WATCH_CONNECTED_STANDBY --> ACTIVE_RIDE_CO_PILOT: Auto-Ride Trigger (GG Maps / Waze Mod dẫn đường / Bấm Đi ngay trên HUD)
    WATCH_CONNECTED_STANDBY --> ACTIVE_WRIST_VOICE_SCO: Quay số '🤖 Gemini' từ đồng hồ

    ACTIVE_RIDE_CO_PILOT --> ACTIVE_WRIST_VOICE_SCO: Bấm Next '⏭️' trên đồng hồ hoặc quay số '🤖 Gemini'
    ACTIVE_WRIST_VOICE_SCO --> ACTIVE_RIDE_CO_PILOT: Đọc xong câu trả lời Gemini -> Đóng SCO (đang có lộ trình)
    ACTIVE_WRIST_VOICE_SCO --> WATCH_CONNECTED_STANDBY: Đọc xong câu trả lời Gemini -> Đóng SCO (không có lộ trình)

    ACTIVE_RIDE_CO_PILOT --> ARRIVAL_COOLDOWN: Phát hiện 'Đã đến đích' / Tới tọa độ đích (<25m)
    ARRIVAL_COOLDOWN --> WATCH_CONNECTED_STANDBY: Sau 5 giây hiển thị thẻ Đích đến -> Tắt GPS & FGS (0% pin)

    ACTIVE_RIDE_CO_PILOT --> SLEEP_DISCONNECTED: Đồng hồ ngắt kết nối BT -> Tắt GPS & FGS tức thì!
    ACTIVE_WRIST_VOICE_SCO --> SLEEP_DISCONNECTED: Đồng hồ ngắt kết nối BT -> Đóng SCO & FGS tức thì!
```

### 3.4. Logic Kích hoạt Hành trình Tự động (`Auto-Ride Trigger`)

Khi và **chỉ khi** Gatekeeper đang ở trạng thái `WATCH_CONNECTED_STANDBY` (tức **Redmi Watch 5 Lite** đang đeo trên tay và kết nối Bluetooth):

| Nguồn Kích hoạt (`AutoRideTriggerSource`) | Điều kiện Phát hiện | Hành động Tự động |
| :--- | :--- | :--- |
| **1. Google Maps bắt đầu dẫn đường** | `MultiAppNotificationBridgeService` nhận thông báo từ `com.google.android.apps.maps` có `Notification.CATEGORY_NAVIGATION` hoặc `FLAG_ONGOING_EVENT` chứa thông tin hướng rẽ. | Chuyển sang `ACTIVE_RIDE_CO_PILOT` -> Khởi chạy `CoPilotOrchestratorService` -> Bật GPS Speedometer (`km/h`), `MediaSession` cổ tay và đẩy thẻ bản đồ đầu tiên xuống đồng hồ. |
| **2. Waze / Waze Mod hoạt động** | Package thuộc danh sách Waze Sniffer (`com.waze`, `app.rvx.waze`, clone đã whitelist) đăng thông báo dẫn đường hoặc cảnh báo giao thông nền. | Chuyển sang `ACTIVE_RIDE_CO_PILOT` -> Lắng nghe cảnh báo Camera phạt nguội / CSGT để bắn `PREEMPT_IMMEDIATE` xuống đồng hồ. |
| **3. Khởi chạy từ Zero-API HUD / Gemini** | Người dùng chọn địa điểm yêu thích, dán link `maps.app.goo.gl`, hoặc bấm "Dẫn đường" từ địa điểm Gemini gợi ý. | Gọi `ZeroApiRoutingEngine` mở Google Maps (`mode=l`), đưa Google Maps về PiP và kích hoạt `ACTIVE_RIDE_CO_PILOT`. |
| **4. Kết nối Tai nghe Mũ bảo hiểm / Xe hơi** | Một thiết bị Bluetooth Audio thứ hai (tai nghe Intercom mũ bảo hiểm hoặc Car Kit trong danh sách `autoRideTriggerBtMacs`) kết nối *trong khi Redmi Watch 5 Lite cũng đang kết nối*. | Đánh thức màn hình HUD (nếu đang cắm sạc/USB) hoặc phát âm báo ngắn sẵn sàng nhận lệnh giọng nói Gemini từ cổ tay. |

### 3.5. Mã nguồn Kotlin Chuẩn: `WatchConnectionGatekeeper`

```kotlin
package com.redmiwatch.navcopilot.core.contract

import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import kotlinx.coroutines.flow.StateFlow

enum class RideStartReason {
    GOOGLE_MAPS_NAVIGATION_DETECTED,
    WAZE_MOD_ACTIVE_DETECTED,
    ZERO_API_HUD_LAUNCH,
    VEHICLE_INTERCOM_BT_CONNECTED,
    USB_BENCH_LAB_SIMULATION
}

enum class RideStopReason {
    WATCH_BLUETOOTH_DISCONNECTED,
    DESTINATION_ARRIVED,
    NAVIGATION_NOTIFICATION_DISMISSED,
    USER_MANUAL_STOP
}

interface WatchConnectionGatekeeper {
    /** Biến đọc cực nhanh O(1) không khóa luồng, dùng ở dòng đầu tiên của NotificationListenerService */
    val isWatchConnectedFast: Boolean

    /** Luồng trạng thái kết nối Bluetooth thực tế của Redmi Watch 5 Lite */
    val isWatchConnected: StateFlow<Boolean>

    /** Cho phép phòng Lab USB Bench chạy mô phỏng đầy đủ luồng kể cả khi chưa ghép nối đồng hồ thật */
    val isLabBypassEnabled: StateFlow<Boolean>
    fun setLabBypassEnabled(enabled: Boolean)

    val state: StateFlow<GatekeeperState>
    val connectedWatch: StateFlow<ConnectedWatchInfo?>

    /** Đồng bộ trạng thái thực từ BluetoothAdapter (HFP Headset + BLE GATT + Bonded list) */
    fun refreshBluetoothState()

    /** Xử lý sự kiện từ BroadcastReceiver (ACL_CONNECTED, ACL_DISCONNECTED, HFP STATE_CHANGED) */
    fun onBluetoothEvent(action: String, deviceMac: String?, deviceName: String?, profileState: Int?)

    /** Yêu cầu mở phiên dẫn đường Co-Pilot. Trả về false nếu đồng hồ KHÔNG kết nối (trừ chế độ Lab) */
    fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean = false): Boolean

    /** Yêu cầu mở phiên thu âm Gemini qua cổ tay */
    fun requestStartWristVoice(): Boolean
    fun onWristVoiceFinished()

    /** Dừng ngay lập tức toàn bộ GPS, TTS, MediaSession và ForegroundService về 0% pin */
    fun stopRideImmediately(reason: RideStopReason)
}
```

Triển khai chi tiết tại `:app` (`WatchConnectionGatekeeperImpl.kt` & `BtWatchEventReceiver.kt`):

```kotlin
package com.redmiwatch.navcopilot.gatekeeper

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.redmiwatch.navcopilot.NavCoPilotApplication
import com.redmiwatch.navcopilot.bridge.listener.NotificationListenerRebindWatchdog
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.service.CoPilotOrchestratorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission")
class WatchConnectionGatekeeperImpl(
    private val appContext: Context,
    private val appScope: CoroutineScope,
    private val pinnedMacProvider: () -> String?
) : WatchConnectionGatekeeper {

    companion object {
        private val REDMI_WATCH_5_LITE_REGEX =
            Regex("(?i).*(redmi\\s*watch\\s*5\\s*lite|m2352w1).*")

        // Chống rớt gói tin RF thoáng qua 3 giây, nhưng tạm dừng GPS ngay lập tức khi ACL rớt
        private const val DISCONNECT_GRACE_MS = 3_000L
        private const val ARRIVAL_COOLDOWN_MS = 5_000L
    }

    private val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val btAdapter: BluetoothAdapter? get() = btManager?.adapter

    @Volatile
    private var headsetProxy: BluetoothHeadset? = null

    @Volatile
    override var isWatchConnectedFast: Boolean = false
        private set

    private val _isWatchConnected = MutableStateFlow(false)
    override val isWatchConnected: StateFlow<Boolean> = _isWatchConnected.asStateFlow()

    private val _isLabBypassEnabled = MutableStateFlow(false)
    override val isLabBypassEnabled: StateFlow<Boolean> = _isLabBypassEnabled.asStateFlow()

    private val _state = MutableStateFlow(GatekeeperState.SLEEP_DISCONNECTED)
    override val state: StateFlow<GatekeeperState> = _state.asStateFlow()

    private val _connectedWatch = MutableStateFlow<ConnectedWatchInfo?>(null)
    override val connectedWatch: StateFlow<ConnectedWatchInfo?> = _connectedWatch.asStateFlow()

    private var disconnectDebounceJob: Job? = null
    private var arrivalCooldownJob: Job? = null
    private var wasRideActiveBeforeVoice: Boolean = false
    private val activeAclMacs = mutableSetOf<String>()

    init {
        btAdapter?.getProfileProxy(appContext, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.HEADSET) {
                    headsetProxy = proxy as BluetoothHeadset
                    refreshBluetoothState()
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile == BluetoothProfile.HEADSET) {
                    headsetProxy = null
                    refreshBluetoothState()
                }
            }
        }, BluetoothProfile.HEADSET)
    }

    override fun setLabBypassEnabled(enabled: Boolean) {
        _isLabBypassEnabled.value = enabled
        if (!enabled && !isWatchConnectedFast) {
            applyWatchDisconnectedImmediate()
        }
    }

    private fun isTargetRedmiWatch(device: BluetoothDevice): Boolean {
        val pinned = pinnedMacProvider()
        if (!pinned.isNullOrBlank()) {
            return device.address.equals(pinned, ignoreCase = true)
        }
        val name = runCatching { device.name }.getOrNull().orEmpty()
        return REDMI_WATCH_5_LITE_REGEX.matches(name)
    }

    override fun refreshBluetoothState() {
        val adapter = btAdapter
        if (adapter == null || !adapter.isEnabled) {
            if (!_isLabBypassEnabled.value) applyWatchDisconnectedImmediate()
            return
        }

        val targetDevice = adapter.bondedDevices
            ?.firstOrNull { isTargetRedmiWatch(it) }

        if (targetDevice == null) {
            if (!_isLabBypassEnabled.value) applyWatchDisconnectedImmediate()
            return
        }

        val hfpConnected = headsetProxy?.getConnectionState(targetDevice) == BluetoothProfile.STATE_CONNECTED
        val gattConnected = runCatching {
            btManager?.getConnectedDevices(BluetoothProfile.GATT)
                ?.any { it.address.equals(targetDevice.address, ignoreCase = true) } == true
        }.getOrDefault(false)
        val aclTracked = synchronized(activeAclMacs) { activeAclMacs.contains(targetDevice.address) }

        if (hfpConnected || gattConnected || aclTracked) {
            disconnectDebounceJob?.cancel()
            val info = ConnectedWatchInfo(
                macAddress = targetDevice.address,
                deviceName = targetDevice.name ?: "Redmi Watch 5 Lite",
                isHfpConnected = hfpConnected,
                isAclConnected = gattConnected || aclTracked || hfpConnected,
                connectedSinceEpochMs = _connectedWatch.value?.connectedSinceEpochMs
                    ?: System.currentTimeMillis()
            )
            _connectedWatch.value = info
            isWatchConnectedFast = true
            _isWatchConnected.value = true

            if (_state.value == GatekeeperState.SLEEP_DISCONNECTED) {
                _state.value = GatekeeperState.WATCH_CONNECTED_STANDBY
                // Đảm bảo NotificationListener được bind sống dậy ngay khi đeo đồng hồ
                NotificationListenerRebindWatchdog.ensureBoundIfPermitted(appContext)
            }
        } else if (!_isLabBypassEnabled.value) {
            scheduleWatchDisconnectTeardown()
        } else {
            isWatchConnectedFast = false
            _isWatchConnected.value = false
            _connectedWatch.value = null
        }
    }

    override fun onBluetoothEvent(
        action: String,
        deviceMac: String?,
        deviceName: String?,
        profileState: Int?
    ) {
        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                if (deviceMac != null) synchronized(activeAclMacs) { activeAclMacs.add(deviceMac) }
                refreshBluetoothState()
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                if (deviceMac != null) synchronized(activeAclMacs) { activeAclMacs.remove(deviceMac) }
                refreshBluetoothState()
            }
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothAdapter.ACTION_STATE_CHANGED -> {
                refreshBluetoothState()
            }
        }
    }

    override fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean): Boolean {
        val effectiveBypass = allowLabBypass || _isLabBypassEnabled.value
        if (!isWatchConnectedFast && !effectiveBypass) {
            // Chặn tuyệt đối: Đồng hồ không kết nối -> Không cho phép khởi chạy dịch vụ tốn pin!
            return false
        }
        if (allowLabBypass && !_isLabBypassEnabled.value) {
            _isLabBypassEnabled.value = true
        }
        arrivalCooldownJob?.cancel()
        _state.value = GatekeeperState.ACTIVE_RIDE_CO_PILOT

        val intent = Intent(appContext, CoPilotOrchestratorService::class.java).apply {
            action = CoPilotOrchestratorService.ACTION_START_RIDE
            putExtra(CoPilotOrchestratorService.EXTRA_REASON, reason.name)
            putExtra(CoPilotOrchestratorService.EXTRA_LAB_BYPASS, effectiveBypass)
        }
        ContextCompat.startForegroundService(appContext, intent)
        return true
    }

    override fun requestStartWristVoice(): Boolean {
        if (!isWatchConnectedFast && !_isLabBypassEnabled.value) return false
        wasRideActiveBeforeVoice = (_state.value == GatekeeperState.ACTIVE_RIDE_CO_PILOT)
        _state.value = GatekeeperState.ACTIVE_WRIST_VOICE_SCO
        return true
    }

    override fun onWristVoiceFinished() {
        if (!isWatchConnectedFast && !_isLabBypassEnabled.value) {
            applyWatchDisconnectedImmediate()
            return
        }
        _state.value = if (wasRideActiveBeforeVoice) {
            GatekeeperState.ACTIVE_RIDE_CO_PILOT
        } else if (isWatchConnectedFast) {
            GatekeeperState.WATCH_CONNECTED_STANDBY
        } else {
            GatekeeperState.SLEEP_DISCONNECTED
        }
    }

    override fun stopRideImmediately(reason: RideStopReason) {
        when (reason) {
            RideStopReason.DESTINATION_ARRIVED -> {
                _state.value = GatekeeperState.ARRIVAL_COOLDOWN
                arrivalCooldownJob?.cancel()
                arrivalCooldownJob = appScope.launch {
                    delay(ARRIVAL_COOLDOWN_MS)
                    haltAllServicesToZeroBattery()
                    _state.value = if (isWatchConnectedFast) {
                        GatekeeperState.WATCH_CONNECTED_STANDBY
                    } else {
                        GatekeeperState.SLEEP_DISCONNECTED
                    }
                }
            }
            RideStopReason.WATCH_BLUETOOTH_DISCONNECTED -> {
                applyWatchDisconnectedImmediate()
            }
            else -> {
                arrivalCooldownJob?.cancel()
                haltAllServicesToZeroBattery()
                _state.value = if (isWatchConnectedFast) {
                    GatekeeperState.WATCH_CONNECTED_STANDBY
                } else {
                    GatekeeperState.SLEEP_DISCONNECTED
                }
            }
        }
    }

    private fun scheduleWatchDisconnectTeardown() {
        disconnectDebounceJob?.cancel()
        disconnectDebounceJob = appScope.launch {
            delay(DISCONNECT_GRACE_MS)
            applyWatchDisconnectedImmediate()
        }
    }

    private fun applyWatchDisconnectedImmediate() {
        disconnectDebounceJob?.cancel()
        arrivalCooldownJob?.cancel()
        isWatchConnectedFast = false
        _isWatchConnected.value = false
        _connectedWatch.value = null
        wasRideActiveBeforeVoice = false
        _state.value = GatekeeperState.SLEEP_DISCONNECTED
        haltAllServicesToZeroBattery()
    }

    private fun haltAllServicesToZeroBattery() {
        appContext.stopService(Intent(appContext, CoPilotOrchestratorService::class.java))
    }
}

class BtWatchEventReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? NavCoPilotApplication ?: return
        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val profileState = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
            .takeIf { it != -1 }
        app.gatekeeper.onBluetoothEvent(
            action = action,
            deviceMac = device?.address,
            deviceName = runCatching { device?.name }.getOrNull(),
            profileState = profileState
        )
    }
}
```

---

## 4. Bộ Máy Định Tuyến Google Maps Zero-API, Bản Đồ Vector `:map:engine` (`MapLibre` + `OpenFreeMap`) & Đồng Hiện PiP/Split-Screen

### 4.1. Kiến trúc Định tuyến Zero-API (Không API Key, Không Tốn Chi Phí Cloud, Chuẩn Xe Máy Việt Nam)

Thay vì nhúng Google Maps Directions API trả phí (đòi thẻ tín dụng, giới hạn quota và thiếu dữ liệu cấm xe máy nội đô theo giờ), `ZeroApiRoutingEngine` kích hoạt trực tiếp bộ máy định tuyến gốc của ứng dụng **Google Maps (`com.google.android.apps.maps`)** cài sẵn trên máy thông qua lược đồ URI `google.navigation:`, sau đó `MultiAppNotificationBridgeService` (Spec `02`) tự động thu nhận từng ngã rẽ theo thời gian thực để vẽ lên HUD và đẩy xuống Redmi Watch 5 Lite!

#### Bảng Tham số URI `google.navigation:` Chuẩn Hóa

| Tham số URI | Giá trị | Ý nghĩa Thực chiến tại Việt Nam |
| :--- | :--- | :--- |
| `q=<lat>,<lng>` | `google.navigation:q=10.776889,106.700806&mode=l` | Định tuyến chính xác tới tọa độ GPS (không bị nhảy sai hẻm). |
| `q=<encoded_query>` | `google.navigation:q=Chợ+Bến+Thành,+Quận+1&mode=l` | Định tuyến bằng địa chỉ/tên POI tiếng Việt đã mã hóa URL UTF-8. |
| **`mode=l`** | **Two-Wheeler (Xe máy 2 bánh)** | **MẶC ĐỊNH QUAN TRỌNG NHẤT:** Kích hoạt thuật toán xe máy Việt Nam của Google Maps (đi được hẻm xe máy, tự động né đường cao tốc chỉ dành cho ô tô và làn cấm 2 bánh). |
| `mode=d` | Driving (Ô tô) | Chế độ lái xe hơi 4 bánh (cho phép đi cao tốc). |
| `mode=w` | Walking (Đi bộ) | Chế độ đi bộ vỉa hè/cầu vượt bộ hành. |
| `mode=b` | Bicycling (Xe đạp) | Chế độ xe đạp. |
| `avoid=t\|h\|f` | `t` = Tolls, `h` = Highways, `f` = Ferries | Tùy chọn ghép chuỗi (ví dụ `&mode=d&avoid=th` để đi ô tô né trạm thu phí và cao tốc). |

### 4.2. Bộ Giải Mã Link Rút Gọn & Văn Bản Địa Điểm (`MapsLinkResolver`)

Người dùng thường sao chép link chia sẻ từ Zalo/Messenger dạng `https://maps.app.goo.gl/AbCdEf123` hoặc nhận văn bản từ Gemini. URI `google.navigation:` không hiểu trực tiếp URL rút gọn `maps.app.goo.gl`, do đó `MapsLinkResolver` xử lý cục bộ theo luồng:

1. **Tọa độ thô hoặc `geo:` URI:** Regex bắt trực tiếp `(-?\d{1,2}\.\d{4,}),\s*(-?\d{1,3}\.\d{4,})` -> Trích xuất `lat, lng` trong `0ms`.
2. **Short-link `maps.app.goo.gl` / `goo.gl/maps`:** Dùng `OkHttpClient` với `followRedirects(false)` gửi HTTP `HEAD` (fallback `GET` với `Range: bytes=0-0` để không tải trang HTML nặng), đọc header `Location` qua tối đa 5 bước nhảy cho tới khi nhận được URL đầy đủ `https://www.google.com/maps/place/.../@10.776889,106.700806,17z/data=!3m1!4b1!4m6!3m5!...!3d10.776889!4d106.700806`.
   - Lưu ý kỹ thuật cực kỳ quan trọng: Trong URL Google Maps đầy đủ, cặp `!3d<lat>!4d<lng>` là **tọa độ chính xác của ghim địa điểm (Pin Location)**, trong khi `@<lat>,<lng>` chỉ là tâm khung nhìn camera (có thể lệch vài trăm mét!). Bộ parser của ta **luôn ưu tiên `!3d...!4d...` trước**, sau đó mới fallback về `?q=<lat>,<lng>` rồi `@<lat>,<lng>`, và cuối cùng là tên địa điểm trong `/maps/place/<Tên_Địa_Điểm>/`.

```kotlin
package com.redmiwatch.navcopilot.data.resolver

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

sealed interface ResolvedDestination {
    data class Coordinates(val lat: Double, val lng: Double, val label: String? = null) : ResolvedDestination
    data class SearchQuery(val query: String) : ResolvedDestination
}

class MapsShortLinkResolver(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private val RAW_LAT_LNG_REGEX =
            Regex("""(-?\d{1,2}\.\d{4,8})\s*,\s*(-?\d{1,3}\.\d{4,8})""")
        private val PIN_3D_4D_REGEX =
            Regex("""!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)""")
        private val VIEWPORT_AT_REGEX =
            Regex("""@(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)""")
        private val PLACE_PATH_REGEX =
            Regex("""/maps/(?:place|search)/([^/?#]+)""")
        private val SHORT_LINK_HOST_REGEX =
            Regex("""(?i)^(maps\.app\.goo\.gl|goo\.gl)$""")
    }

    suspend fun resolveInput(rawText: String): ResolvedDestination = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()

        // 1. Trích xuất URL nếu văn bản copy từ Zalo/Messenger có kèm lời nhắn
        val extractedUrl = Regex("""https?://\S+""").find(trimmed)?.value

        if (extractedUrl != null) {
            val host = runCatching { Uri.parse(extractedUrl).host.orEmpty() }.getOrDefault("")
            val expandedUrl = if (SHORT_LINK_HOST_REGEX.matches(host)) {
                expandShortUrl(extractedUrl) ?: extractedUrl
            } else {
                extractedUrl
            }
            parseExpandedGoogleMapsUrl(expandedUrl)?.let { return@withContext it }
        }

        // 2. Kiểm tra scheme geo:lat,lng?q=...
        if (trimmed.startsWith("geo:", ignoreCase = true)) {
            parseGeoUri(trimmed)?.let { return@withContext it }
        }

        // 3. Kiểm tra tọa độ thô "10.7769, 106.7009"
        RAW_LAT_LNG_REGEX.find(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0) {
                return@withContext ResolvedDestination.Coordinates(lat, lng)
            }
        }

        // 4. Fallback: Truy vấn địa chỉ tiếng Việt tự nhiên
        ResolvedDestination.SearchQuery(trimmed)
    }

    private fun expandShortUrl(startUrl: String): String? {
        var currentUrl = startUrl
        repeat(5) {
            val request = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
                .get()
                .build()
            val nextLocation = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (response.code in 300..399) {
                        response.header("Location")
                    } else null
                }
            }.getOrNull() ?: return currentUrl

            currentUrl = if (nextLocation.startsWith("/")) {
                val base = Uri.parse(currentUrl)
                "${base.scheme}://${base.host}$nextLocation"
            } else {
                nextLocation
            }

            if (!SHORT_LINK_HOST_REGEX.matches(Uri.parse(currentUrl).host.orEmpty())) {
                return currentUrl
            }
        }
        return currentUrl
    }

    private fun parseExpandedGoogleMapsUrl(url: String): ResolvedDestination? {
        val label = PLACE_PATH_REGEX.find(url)?.groupValues?.getOrNull(1)?.let {
            URLDecoder.decode(it.replace('+', ' '), Charsets.UTF_8.name())
        }

        // Ưu tiên 1: Ghim địa điểm thực !3d<lat>!4d<lng>
        PIN_3D_4D_REGEX.findAll(url).lastOrNull()?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null) {
                return ResolvedDestination.Coordinates(lat, lng, label)
            }
        }

        // Ưu tiên 2: Query parameter ?q= hoặc ?destination= hoặc ?daddr=
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        val queryParam = uri?.getQueryParameter("q")
            ?: uri?.getQueryParameter("destination")
            ?: uri?.getQueryParameter("daddr")
            ?: uri?.getQueryParameter("query")

        if (!queryParam.isNullOrBlank()) {
            RAW_LAT_LNG_REGEX.find(queryParam)?.let { m ->
                return ResolvedDestination.Coordinates(
                    m.groupValues[1].toDouble(),
                    m.groupValues[2].toDouble(),
                    label
                )
            }
            return ResolvedDestination.SearchQuery(queryParam)
        }

        // Ưu tiên 3: Tên địa điểm trong path + tọa độ khung nhìn @lat,lng
        VIEWPORT_AT_REGEX.find(url)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lng = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lng != null) {
                return if (!label.isNullOrBlank()) {
                    ResolvedDestination.SearchQuery(label)
                } else {
                    ResolvedDestination.Coordinates(lat, lng)
                }
            }
        }

        return label?.let { ResolvedDestination.SearchQuery(it) }
    }

    private fun parseGeoUri(geoString: String): ResolvedDestination? {
        val uri = runCatching { Uri.parse(geoString) }.getOrNull() ?: return null
        val ssp = uri.schemeSpecificPart ?: return null
        val qIndex = ssp.indexOf("?q=")
        if (qIndex >= 0) {
            val qPart = URLDecoder.decode(ssp.substring(qIndex + 3), Charsets.UTF_8.name())
            RAW_LAT_LNG_REGEX.find(qPart)?.let { m ->
                return ResolvedDestination.Coordinates(
                    m.groupValues[1].toDouble(),
                    m.groupValues[2].toDouble(),
                    qPart
                )
            }
            if (qPart.isNotBlank()) return ResolvedDestination.SearchQuery(qPart)
        }
        RAW_LAT_LNG_REGEX.find(ssp)?.let { m ->
            return ResolvedDestination.Coordinates(
                m.groupValues[1].toDouble(),
                m.groupValues[2].toDouble()
            )
        }
        return null
    }
}
```

### 4.3. Lưu Trữ Địa Điểm Yêu Thích (`SavedPlaceEntity` — Room Database)

Cho phép gắn phím tắt 1 chạm trên thanh Quick Destination Bar của HUD (`🏠 Nhà`, `🏢 Công ty`, `⛽ Cây xăng`, hoặc các điểm ghim tùy chỉnh):

```kotlin
package com.redmiwatch.navcopilot.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.redmiwatch.navcopilot.core.model.TravelMode
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_places")
data class SavedPlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,                   // Ví dụ: "Nhà riêng", "Công ty", "Phở Hòa Pasteur"
    val iconEmoji: String,               // Ví dụ: "🏠", "🏢", "🍜"
    val rawQueryOrAddress: String,
    val latitude: Double?,               // Tọa độ chính xác nếu đã phân giải
    val longitude: Double?,
    val preferredMode: TravelMode = TravelMode.TWO_WHEELER,
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false,
    val sortOrder: Int = 0,
    val lastUsedEpochMs: Long = 0L
)

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY sortOrder ASC, lastUsedEpochMs DESC")
    fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: SavedPlaceEntity): Long

    @Query("DELETE FROM saved_places WHERE id = :id")
    suspend fun deleteById(id: Long)
}
```

### 4.4. Đồng Hiện Picture-in-Picture (PiP) Của Google Maps Ngay Trên Buồng Lái HUD

Khi chạy trên điện thoại gắn ghi-đông xe máy hoặc máy tính bảng gắn taplo, người dùng vừa muốn xem đồng hồ tốc độ khổng lồ + cảnh báo Waze + trạng thái Redmi Watch 5 Lite trên màn hình **AMOLED Cockpit HUD** của chúng ta, vừa muốn giữ **cửa sổ bản đồ nhỏ trực quan của Google Maps**.

Cơ chế **Zero-API PiP Co-Existence** hoạt động mượt mà như sau:

```mermaid
sequenceDiagram
    participant User as Người dùng (HUD 04)
    participant Engine as ZeroApiRoutingEngine (01)
    participant GMaps as Google Maps App
    participant Bridge as NotificationBridge (02)
    participant HUD as MainActivity HUD (04)

    User->>Engine: Chạm "Đi tới Công ty" (mode=l Xe máy)
    Engine->>GMaps: startActivity("google.navigation:q=10.7769,106.7009&mode=l")
    Note over GMaps: Google Maps tính lộ trình & vào chế độ Turn-by-Turn
    GMaps->>Bridge: Phát Ongoing Navigation Notification đầu tiên!
    Bridge->>Engine: Tín hiệu onGoogleMapsNavActive() (hoặc timeout 2400ms)
    Engine->>HUD: startActivity(MainActivity + FLAG_ACTIVITY_REORDER_TO_FRONT)
    Note over GMaps,HUD: Android tự động thu nhỏ Google Maps thành cửa sổ nổi PiP!
    Note over HUD: HUD dành riêng vùng trống PipDockZone (góc dưới phải/trái) để cửa sổ PiP không đè lên Đồng hồ tốc độ!
```

Mã nguồn triển khai `ZeroApiRoutingEngine`:

```kotlin
package com.redmiwatch.navcopilot.routing

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.redmiwatch.navcopilot.MainActivity
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.data.resolver.MapsShortLinkResolver
import com.redmiwatch.navcopilot.data.resolver.ResolvedDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ZeroApiRoutingEngine(
    private val appContext: Context,
    private val appScope: CoroutineScope,
    private val linkResolver: MapsShortLinkResolver,
    private val gatekeeper: WatchConnectionGatekeeper
) {
    companion object {
        const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        private const val PIP_RETURN_TO_HUD_DELAY_MS = 2_400L
    }

    /**
     * Khởi chạy lộ trình Turn-by-Turn không cần API key, hỗ trợ xe máy Việt Nam (mode=l),
     * và tùy chọn tự động kéo HUD quay lại tiền cảnh để ép Google Maps thu nhỏ thành cửa sổ PiP.
     */
    suspend fun startZeroApiNavigation(
        rawDestinationInput: String,
        mode: TravelMode = TravelMode.TWO_WHEELER,
        avoidTolls: Boolean = false,
        avoidHighways: Boolean = false,
        autoReturnToHudWithPip: Boolean = true,
        targetCoordinatesTracker: ((Double, Double) -> Unit)? = null
    ): Result<Uri> = runCatching {
        val resolved = linkResolver.resolveInput(rawDestinationInput)

        val qValue = when (resolved) {
            is ResolvedDestination.Coordinates -> {
                targetCoordinatesTracker?.invoke(resolved.lat, resolved.lng)
                "${resolved.lat},${resolved.lng}"
            }
            is ResolvedDestination.SearchQuery -> Uri.encode(resolved.query)
        }

        val avoidFlags = buildString {
            if (avoidTolls) append('t')
            if (avoidHighways) append('h')
        }

        val navUriString = buildString {
            append("google.navigation:q=").append(qValue)
            append("&mode=").append(mode.gmapsCode)
            if (avoidFlags.isNotEmpty()) {
                append("&avoid=").append(avoidFlags)
            }
        }
        val navUri = Uri.parse(navUriString)

        // Nếu Redmi Watch 5 Lite đang kết nối, mở khóa ngay Co-Pilot Orchestrator
        gatekeeper.requestStartRide(RideStartReason.ZERO_API_HUD_LAUNCH)

        val mapsIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (mapsIntent.resolveActivity(appContext.packageManager) != null) {
            appContext.startActivity(mapsIntent)
        } else {
            // Fallback trình duyệt / bản đồ khác nếu tablet chưa cài Google Maps
            val webFallback = Uri.parse(
                "https://www.google.com/maps/dir/?api=1&destination=$qValue&travelmode=" +
                    when (mode) {
                        TravelMode.TWO_WHEELER -> "two-wheeler"
                        TravelMode.CAR -> "driving"
                        TravelMode.WALK -> "walking"
                        TravelMode.BICYCLE -> "bicycling"
                    }
            )
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW, webFallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        if (autoReturnToHudWithPip) {
            appScope.launch {
                // Chờ Google Maps khóa tuyến và vào giao diện dẫn đường để Android kích hoạt onUserLeaveHint -> PiP
                delay(PIP_RETURN_TO_HUD_DELAY_MS)
                val bringHudFront = Intent(appContext, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    putExtra("EXTRA_PIP_COEXISTENCE_ACTIVE", true)
                }
                appContext.startActivity(bringHudFront)
            }
        }

        navUri
    }

    /**
     * Chuyển tiếp tọa độ hoặc địa chỉ sang Waze chính chủ hoặc bất kỳ bản Waze Mod nào đã phát hiện.
     */
    suspend fun handoffToWazeOrMod(
        rawDestinationInput: String,
        detectedWazePackage: String?
    ): Result<Unit> = runCatching {
        val resolved = linkResolver.resolveInput(rawDestinationInput)
        val wazeUri = when (resolved) {
            is ResolvedDestination.Coordinates ->
                Uri.parse("waze://?ll=${resolved.lat},${resolved.lng}&navigate=yes")
            is ResolvedDestination.SearchQuery ->
                Uri.parse("waze://?q=${Uri.encode(resolved.query)}&navigate=yes")
        }
        val intent = Intent(Intent.ACTION_VIEW, wazeUri).apply {
            if (!detectedWazePackage.isNullOrBlank()) {
                setPackage(detectedWazePackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }
}
```

### 4.5. Bản Đồ Vector Full-Color Zero-API (`:map:engine` — `MapLibre Native Compose` + `OpenFreeMap`) Phong Cách Google-Maps × Gnavi × Waze Mod

Để buồng lái **Coolwalk HUD** (`04`) hiển thị nền bản đồ tương tác **Full-Color** sắc nét y hệt phong cách ảnh tham chiếu **Gnavi × Google Maps × Waze Mod** ngay cả khi Google Maps thu nhỏ vào PiP (hoặc chạy song song chế độ Split-Screen trên Tablet), phân hệ `:map:engine` triển khai **100% Zero-API** bằng **`MapLibre Native Android / Compose` (`org.maplibre.gl:android-sdk`)** kết hợp nguồn vector tiles miễn phí không cần API key **`OpenFreeMap` (`https://tiles.openfreemap.org/planet`)**:

1. **Bảng màu Google-Maps × Gnavi × Waze Mod (Day Warm Cream/Amber + Night AMOLED):**
   - **Chế độ Ban ngày (`DAY_GMAPS_WARM`):** Nền đất kem ấm `#F8F4F0`, công viên xanh dịu `#C8E6C9`, mặt nước xanh `#AADAFF`, đường trục chính/quốc lộ vàng hổ phách `#FDE293` viền `#F6AD55`, đường nội đô trắng `#FFFFFF` viền `#E2DCD5`.
   - **Chế độ Ban đêm (`NIGHT_AMOLED_CO_PILOT`):** Nền tối AMOLED `#0D1117` (tiết kiệm pin màn hình OLED & chống chói mắt khi đi đêm), đường trục chính `#3B4252` viền `#4C566A`, chữ tên đường sáng `#E5E9F0`.
2. **Tuyến đường xanh dương `#1A73E8` kèm mũi tên trắng điều hướng & 3D Puck:**
   - Lớp `LineLayer` vẽ tuyến đường màu `#1A73E8` (viền `#0D47A1` rộng `10dp`), phủ phía trên lớp `SymbolLayer` vẽ chuỗi mũi tên chevron trắng (`icon-allow-overlap: true`, `symbol-placement: "line"`, `symbol-spacing: 48dp`) chỉ hướng đi rõ ràng.
   - Lớp Waze Mod Hazard Pins (`SymbolLayer` độc lập) cắm biểu tượng `🚓`, `📸`, `⚠️` trực tiếp trên bản đồ khi `:bridge` bắt được cảnh báo từ Waze / Waze Mod.
3. **Camera 3D Góc Nghiêng `60°` Khóa Hướng Xe (`Bearing-Locked`) + Nút Tâm `🎯`:**
   - Camera tự động bám theo tọa độ + hướng la bàn (`bearingDegrees`) từ `PhoneGpsSpeedometerEngine` với góc nghiêng `tilt = 60.0` (3D perspective giống Gnavi & Google Maps). Khi người dùng chạm tay kéo xem trước đường, chế độ bám tạm nghỉ và nút tròn `🎯` bên phải màn hình sáng lên để khóa lại tâm xe chỉ bằng 1 chạm.
4. **Đồng hiện linh hoạt với Google Maps PiP / Split-Screen:**
   - **Chế độ Mặc định (Coolwalk Full-Color Canvas):** `:map:engine` vẽ bản đồ vector đầy đủ ở khung chính (~62% diện tích), trong khi Google Maps chạy ngầm hoặc thu gọn PiP ở góc dưới để duy trì động cơ định tuyến xe máy `mode=l` Zero-API.
   - **Chế độ Split-Screen Tablet:** Nhờ `android:resizeableActivity="true"` trên `MainActivity`, người dùng Tablet có thể chia đôi màn hình đặt trực tiếp Google Maps / Waze Mod cạnh buồng lái Co-Pilot nếu muốn.

```kotlin
package com.redmiwatch.navcopilot.map.engine.style

/**
 * Bộ tạo Style JSON động cho MapLibre Native sử dụng nguồn vector tiles miễn phí OpenFreeMap (Zero-API),
 * tái hiện chính xác bảng màu Google Maps Day/Night + lớp tuyến #1A73E8 + Waze Mod Hazard Pins.
 */
object GnaviWazeMapStyleBuilder {

    const val OPEN_FREE_MAP_TILEJSON = "https://tiles.openfreemap.org/planet"
    const val ROUTE_SOURCE_ID = "gnavi-route-source"
    const val ROUTE_CASING_LAYER_ID = "gnavi-route-casing"
    const val ROUTE_LINE_LAYER_ID = "gnavi-route-line"
    const val ROUTE_CHEVRON_LAYER_ID = "gnavi-route-chevrons"
    const val WAZE_HAZARD_SOURCE_ID = "waze-hazard-pins-source"
    const val WAZE_HAZARD_LAYER_ID = "waze-hazard-pins-layer"
    const val CAMERA_PITCH_3D_DEGREES = 60.0
    const val CAMERA_DEFAULT_ZOOM = 16.8

    fun buildStyleJson(isNightAmoled: Boolean): String {
        val landBg = if (isNightAmoled) "#0D1117" else "#F8F4F0"
        val waterColor = if (isNightAmoled) "#112233" else "#AADAFF"
        val parkColor = if (isNightAmoled) "#132A1E" else "#C8E6C9"
        val minorRoad = if (isNightAmoled) "#232A35" else "#FFFFFF"
        val majorRoadFill = if (isNightAmoled) "#3B4252" else "#FDE293"
        val majorRoadCasing = if (isNightAmoled) "#4C566A" else "#F6AD55"
        val labelColor = if (isNightAmoled) "#E5E9F0" else "#3C4043"

        return """
        {
          "version": 8,
          "name": "${if (isNightAmoled) "GnaviWazeNightAMOLED" else "GnaviWazeDayGoogle"}",
          "sources": {
            "openmaptiles": {
              "type": "vector",
              "url": "$OPEN_FREE_MAP_TILEJSON"
            }
          },
          "layers": [
            { "id": "background", "type": "background", "paint": { "background-color": "$landBg" } },
            { "id": "water", "type": "fill", "source": "openmaptiles", "source-layer": "water", "paint": { "fill-color": "$waterColor" } },
            { "id": "park", "type": "fill", "source": "openmaptiles", "source-layer": "park", "paint": { "fill-color": "$parkColor" } },
            {
              "id": "road-minor", "type": "line", "source": "openmaptiles", "source-layer": "transportation",
              "filter": ["in", "class", "minor", "service", "tertiary"],
              "paint": { "line-color": "$minorRoad", "line-width": ["interpolate", ["linear"], ["zoom"], 13, 2, 17, 9] }
            },
            {
              "id": "road-major-casing", "type": "line", "source": "openmaptiles", "source-layer": "transportation",
              "filter": ["in", "class", "primary", "secondary", "trunk", "motorway"],
              "paint": { "line-color": "$majorRoadCasing", "line-width": ["interpolate", ["linear"], ["zoom"], 12, 4, 17, 15] }
            },
            {
              "id": "road-major-fill", "type": "line", "source": "openmaptiles", "source-layer": "transportation",
              "filter": ["in", "class", "primary", "secondary", "trunk", "motorway"],
              "paint": { "line-color": "$majorRoadFill", "line-width": ["interpolate", ["linear"], ["zoom"], 12, 2.5, 17, 12] }
            },
            {
              "id": "road-label", "type": "symbol", "source": "openmaptiles", "source-layer": "transportation_name",
              "layout": { "symbol-placement": "line", "text-field": "{name}", "text-size": 12 },
              "paint": { "text-color": "$labelColor", "text-halo-color": "$landBg", "text-halo-width": 1.5 }
            }
          ]
        }
        """.trimIndent()
    }
}
```

---

## 5. Đồng Hồ Tốc Độ GPS Thời Gian Thực & Chiến Lược GNSS 5 Hệ Thống Của SiFli RTOS

### 5.1. Giải Trình Kỹ Thuật: Vì Sao Chip GNSS 5 Hệ Thống Trên Redmi Watch 5 Lite Không Thể Stream Tọa Độ Trực Tiếp Qua BLE?

**Redmi Watch 5 Lite** sở hữu phần cứng định vị độc lập rất ấn tượng ở phân khúc phổ thông: chip thu **GNSS L1 đa hệ thống 5 vệ tinh (GPS + GLONASS + Galileo + BeiDou + QZSS)** điều khiển bởi vi điều khiển **SiFli SF32LB5xx** chạy hệ điều hành thời gian thực **Xiaomi HyperOS RTOS**.

Tuy nhiên, qua phân tích kiến trúc firmware và giao thức Bluetooth của dòng đồng hồ RTOS Xiaomi, có **3 rào cản phần cứng/firmware cố định** khiến việc stream GPS thời gian thực từ đồng hồ sang ứng dụng Android bên thứ ba là bất khả thi trên firmware gốc:

1. **Khóa Giao thức BLE GATT Độc quyền (No Open `0x1819` LNS Service):** Firmware HyperOS RTOS của SiFli **không** phát quảng bá dịch vụ chuẩn Bluetooth SIG `Location and Navigation Service (UUID 0x1819)`. Toàn bộ giao tiếp dữ liệu với điện thoại đi qua kênh GATT mã hóa Protobuf riêng của Xiaomi (`MiWear / Xiaomi Fitness Auth Protocol` với khóa phiên xác thực từ tài khoản Xiaomi trong app `Mi Fitness`).
2. **GNSS Trên Đồng Hồ Chỉ Bật Khi Khởi Động Chế Độ Tập Luyện Cục Bộ (Workout State Lock):** Để bảo vệ viên pin `470mAh`, RTOS SiFli ngắt hoàn toàn nguồn cấp LDO của chip GNSS khi đồng hồ ở màn hình mặt đồng hồ/nhận thông báo. Chip GNSS trên đồng hồ chỉ được cấp nguồn khi người dùng tự vuốt mở ứng dụng *Workout (Chạy bộ ngoài trời / Đạp xe ngoài trời)* trên cổ tay, và dữ liệu NMEA được ghi thẳng vào bộ nhớ Flash nội bộ của đồng hồ thay vì bắn từng giây qua BLE.
3. **Xung Đột Băng Thông & Nhiệt Lượng Khi Vừa Bắn Thông Báo + Đàm Thoại HFP SCO:** Khi đi xe máy có mang theo điện thoại/máy tính bảng, chip GPS của điện thoại có hỗ trợ A-GPS mạng di động/Wi-Fi, ăng-ten lớn hơn và tần số lấy mẫu Doppler ổn định hơn, trong khi đồng hồ được giải phóng hoàn toàn khỏi gánh nặng thu vệ tinh để dành toàn bộ năng lượng cho màn hình AMOLED `410×502` hiển thị bản đồ chiến thuật và kênh âm thanh Bluetooth HFP SCO của trợ lý Gemini!

**➡️ Kiến trúc Tối ưu Kết hợp Cả Hai Thế Mạnh Phần Cứng:**
- **Khi đi xe cùng Điện thoại / Tablet (Live Co-Pilot Mode):** Dùng `FusedLocationProviderClient` của điện thoại/tablet (được kiểm soát nghiêm ngặt bởi `WatchConnectionGatekeeper`) để đo tốc độ thực `km/h`, phát cảnh báo quá tốc độ lên cả HUD lẫn màn hình & loa **Redmi Watch 5 Lite**.
- **Khi chạy bộ / đạp xe ĐỘC LẬP KHÔNG MANG ĐIỆN THOẠI (Phone-Free Watch GNSS Mode):** Người dùng bật bài tập trên **Redmi Watch 5 Lite** -> Chip GNSS 5 hệ thống của đồng hồ ghi lại toàn bộ quỹ đạo -> Khi về gần điện thoại, Mi Fitness tự đồng bộ lộ trình sang **Android Health Connect** (hoặc xuất file `.gpx`) -> `WatchGnssSyncRepository` của chúng ta đọc trực tiếp dữ liệu vệ tinh của đồng hồ để dựng lại bản đồ hành trình, phân tích tốc độ đỉnh/trung bình và lưu lịch sử!

### 5.2. Bộ Máy Đo Tốc Độ GPS Thời Gian Thực & Cảnh Báo Quá Tốc Độ (`PhoneGpsSpeedometerEngine`)

Để đồng hồ tốc độ trên HUD (`04`) và trên thẻ thông báo đồng hồ (`03`) mượt như đồng hồ ODO xe máy thật (không nhảy loạn `1..4 km/h` khi đang dừng đèn đỏ), chúng ta áp dụng bộ lọc **Doppler + Zero-Clamp + EMA Smoothing + Hysteresis Overspeed**:

- **Độ ưu tiên:** `Priority.PRIORITY_HIGH_ACCURACY`, chu kỳ `1000ms` (`minUpdateIntervalMillis = 500ms`), fallback tự động sang `LocationManager.GPS_PROVIDER` trên máy tính bảng không cài Google Play Services.
- **Khử nhiễu đứng yên (Stationary Zero-Clamp):** Nếu `location.accuracy > 25f` hoặc tốc độ thô `< 0.5f m/s` (`< 1.8 km/h`), khóa cứng hiển thị về `0 km/h`.
- **Cảnh báo quá tốc độ có trễ chống lặp (Hysteresis & Cooldown):**
  - Ví dụ người dùng đặt ngưỡng xe máy nội đô = `50 km/h`:
  - Kích hoạt trạng thái `isOverspeed = true` ngay khi tốc độ lọc `>= 51 km/h` liên tiếp 2 mẫu (2 giây) -> Phát sự kiện `PREEMPT_IMMEDIATE` sang `:fusion` để nháy đỏ HUD, rung thẻ cảnh báo `🚨 QUÁ TỐC ĐỘ: 54/50 km/h` trên Redmi Watch 5 Lite và đọc cảnh báo giọng nói tiếng Việt (đã duck nhạc nền).
  - Chỉ xóa cờ `isOverspeed = false` khi người dùng giảm tốc xuống `<= 47 km/h` (biên trễ `3 km/h`), và áp dụng thời gian hồi `15 giây` giữa hai lần rung đồng hồ để không gây mất tập trung khi chạy xấp xỉ ngưỡng 50 km/h.

```kotlin
package com.redmiwatch.navcopilot.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

class PhoneGpsSpeedometerEngine(
    context: Context,
    private val speedLimitProviderKmh: () -> Int,
    private val dynamicSpeedLimitProviderKmh: () -> Int? = { null },
    private val onOverspeedAlertTriggered: (SpeedTelemetry) -> Unit,
    private val onDestinationProximityReached: () -> Unit
) {
    companion object {
        private const val MIN_MOVING_SPEED_MPS = 0.50f       // < 1.8 km/h -> coi như dừng đèn đỏ (0 km/h)
        private const val MAX_ACCEPTABLE_ACCURACY_M = 28.0f
        private const val EMA_ALPHA = 0.65f                  // Trọng số làm mượt tốc độ
        private const val OVERSPEED_CLEAR_HYSTERESIS_KMH = 3
        private const val OVERSPEED_ALERT_COOLDOWN_MS = 15_000L
        private const val ARRIVAL_RADIUS_METERS = 25.0f
        private const val ARRIVAL_DWELL_MS = 15_000L
    }

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    private val _telemetry = MutableStateFlow<SpeedTelemetry?>(null)
    val telemetry: StateFlow<SpeedTelemetry?> = _telemetry.asStateFlow()

    private var smoothedSpeedMps = 0f
    private var consecutiveOverspeedSamples = 0
    private var isCurrentlyOverspeed = false
    private var lastOverspeedAlertEpochMs = 0L

    private var targetDestinationLat: Double? = null
    private var targetDestinationLng: Double? = null
    private var enteredArrivalZoneSinceMs: Long? = null
    private var isRunning = false

    fun setTargetDestination(lat: Double?, lng: Double?) {
        targetDestinationLat = lat
        targetDestinationLng = lng
        enteredArrivalZoneSinceMs = null
    }

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            processLocationSample(loc)
        }
    }

    @SuppressLint("MissingPermission")
    fun startSpeedometer() {
        if (isRunning) return
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
            .setMinUpdateIntervalMillis(500L)
            .setWaitForAccurateLocation(false)
            .build()
        fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        isRunning = true
    }

    fun stopSpeedometerImmediate() {
        if (!isRunning) return
        fusedClient.removeLocationUpdates(callback)
        isRunning = false
        smoothedSpeedMps = 0f
        consecutiveOverspeedSamples = 0
        isCurrentlyOverspeed = false
        enteredArrivalZoneSinceMs = null
        _telemetry.value = null
    }

    /** Cho phép cả GPS thật lẫn USB Bench Simulator (Spec 04) bơm mẫu tọa độ vào cùng một pipeline */
    fun processLocationSample(loc: Location) {
        val rawMps = when {
            loc.accuracy > MAX_ACCEPTABLE_ACCURACY_M -> 0f
            !loc.hasSpeed() -> 0f
            loc.speed < MIN_MOVING_SPEED_MPS -> 0f
            else -> loc.speed
        }

        smoothedSpeedMps = if (rawMps == 0f) {
            0f
        } else if (smoothedSpeedMps == 0f) {
            rawMps
        } else {
            (EMA_ALPHA * rawMps) + ((1f - EMA_ALPHA) * smoothedSpeedMps)
        }

        val speedKmh = (smoothedSpeedMps * 3.6f).roundToInt()
        val configuredLimitKmh = speedLimitProviderKmh()
        val dynamicLimitKmh = dynamicSpeedLimitProviderKmh()
        val effectiveLimitKmh = dynamicLimitKmh ?: configuredLimitKmh

        // Logic Hysteresis chống spam cảnh báo quá tốc độ
        if (effectiveLimitKmh > 0 && speedKmh > effectiveLimitKmh) {
            consecutiveOverspeedSamples++
            if (consecutiveOverspeedSamples >= 2) {
                isCurrentlyOverspeed = true
            }
        } else if (speedKmh <= (effectiveLimitKmh - OVERSPEED_CLEAR_HYSTERESIS_KMH)) {
            consecutiveOverspeedSamples = 0
            isCurrentlyOverspeed = false
        }

        val sample = SpeedTelemetry(
            speedKmh = speedKmh,
            rawSpeedMps = rawMps,
            configuredLimitKmh = configuredLimitKmh,
            dynamicLimitKmh = dynamicLimitKmh,
            isOverspeed = isCurrentlyOverspeed,
            latitude = loc.latitude,
            longitude = loc.longitude,
            bearingDegrees = if (loc.hasBearing()) loc.bearing else 0f,
            horizontalAccuracyMeters = loc.accuracy,
            timestampEpochMs = System.currentTimeMillis()
        )
        _telemetry.value = sample

        // Bắn cảnh báo PREEMPT_IMMEDIATE lên HUD & Redmi Watch 5 Lite nếu vượt ngưỡng và hết cooldown
        val now = sample.timestampEpochMs
        if (isCurrentlyOverspeed && (now - lastOverspeedAlertEpochMs >= OVERSPEED_ALERT_COOLDOWN_MS)) {
            lastOverspeedAlertEpochMs = now
            onOverspeedAlertTriggered(sample)
        }

        // Kiểm tra tự động nhận diện "Đã đến đích" theo bán kính tọa độ cho Zero-API Mode
        val destLat = targetDestinationLat
        val destLng = targetDestinationLng
        if (destLat != null && destLng != null) {
            val distOut = FloatArray(1)
            Location.distanceBetween(loc.latitude, loc.longitude, destLat, destLng, distOut)
            if (distOut[0] <= ARRIVAL_RADIUS_METERS) {
                val enteredAt = enteredArrivalZoneSinceMs ?: now.also { enteredArrivalZoneSinceMs = it }
                if (now - enteredAt >= ARRIVAL_DWELL_MS) {
                    targetDestinationLat = null
                    targetDestinationLng = null
                    onDestinationProximityReached()
                }
            } else {
                enteredArrivalZoneSinceMs = null
            }
        }
    }
}
```

### 5.3. Tích Hợp Android Health Connect & Bộ Nhập `.gpx` Cho Lộ Trình GNSS Độc Lập Từ Redmi Watch 5 Lite

Khi người dùng bật chế độ chạy bộ / đạp xe ngoài trời độc lập trên **Redmi Watch 5 Lite** (không mang điện thoại), ứng dụng **Mi Fitness** sẽ đồng bộ bản ghi buổi tập cùng chuỗi tọa độ GNSS 5 vệ tinh vào **Android Health Connect (`androidx.health.connect:connect-client`)**. Chúng ta cung cấp đầy đủ 2 cổng đồng bộ:

1. **Cổng Tự Động (`HealthConnectWatchGnssRepository`):** Đọc `ExerciseSessionRecord` và yêu cầu quyền truy cập `ExerciseRoute` để lấy toàn bộ danh sách điểm tọa độ (`latitude`, `longitude`, `altitude`, `time`) do chip SiFli GNSS của đồng hồ ghi lại.
2. **Cổng Nhập Tệp Chuẩn Mở (`GpxTrackImporter`):** Phân tích trực tiếp file `.gpx` (chuẩn GPX 1.1 `<trkpt>`) xuất ra từ Mi Fitness / Strava / Notify for Xiaomi thông qua Storage Access Framework (`OpenDocument`), không cần quyền truy cập toàn bộ bộ nhớ.

```kotlin
package com.redmiwatch.navcopilot.data.health

import android.content.Context
import android.location.Location
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseRoute
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream
import java.time.Instant

data class WatchGnssPoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val timestampEpochMs: Long,
    val computedSpeedKmh: Float
)

data class ImportedWatchWorkoutTrack(
    val sessionId: String,
    val title: String,
    val sourcePackage: String,
    val startTimeEpochMs: Long,
    val endTimeEpochMs: Long,
    val totalDistanceMeters: Float,
    val maxSpeedKmh: Float,
    val avgSpeedKmh: Float,
    val points: List<WatchGnssPoint>,
    val needsRouteConsentSessionId: String? = null
)

class WatchGnssSyncRepository(private val context: Context) {

    companion object {
        val REQUIRED_HEALTH_PERMISSIONS = setOf(
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.PERMISSION_READ_EXERCISE_ROUTES
        )
    }

    fun isHealthConnectAvailable(): Boolean =
        HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    /**
     * Đọc các buổi tập ngoài trời từ Mi Fitness (com.xiaomi.wearable / com.mi.health)
     * có đính kèm quỹ đạo GNSS 5 vệ tinh từ Redmi Watch 5 Lite.
     */
    suspend fun syncRecentWatchGnssWorkouts(since: Instant): List<ImportedWatchWorkoutTrack> =
        withContext(Dispatchers.IO) {
            if (!isHealthConnectAvailable()) return@withContext emptyList()
            val client = HealthConnectClient.getOrCreate(context)

            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.after(since)
                )
            )

            response.records.map { record ->
                when (val routeResult = record.exerciseRouteResult) {
                    is ExerciseRouteResult.Data -> {
                        buildTrackFromHealthRoute(
                            sessionId = record.metadata.id,
                            title = record.title ?: "Hành trình GNSS Redmi Watch 5 Lite",
                            sourcePkg = record.metadata.dataOrigin.packageName,
                            startMs = record.startTime.toEpochMilli(),
                            endMs = record.endTime.toEpochMilli(),
                            locations = routeResult.exerciseRoute.route
                        )
                    }
                    is ExerciseRouteResult.ConsentRequired -> {
                        // Giao diện UI sẽ dùng ExerciseRouteRequestContract() với sessionId này để mở popup xin phép
                        ImportedWatchWorkoutTrack(
                            sessionId = record.metadata.id,
                            title = record.title ?: "Hành trình chờ cấp quyền lộ trình",
                            sourcePackage = record.metadata.dataOrigin.packageName,
                            startTimeEpochMs = record.startTime.toEpochMilli(),
                            endTimeEpochMs = record.endTime.toEpochMilli(),
                            totalDistanceMeters = 0f,
                            maxSpeedKmh = 0f,
                            avgSpeedKmh = 0f,
                            points = emptyList(),
                            needsRouteConsentSessionId = record.metadata.id
                        )
                    }
                    else -> {
                        ImportedWatchWorkoutTrack(
                            sessionId = record.metadata.id,
                            title = record.title ?: "Buổi tập không bật GNSS",
                            sourcePackage = record.metadata.dataOrigin.packageName,
                            startTimeEpochMs = record.startTime.toEpochMilli(),
                            endTimeEpochMs = record.endTime.toEpochMilli(),
                            totalDistanceMeters = 0f,
                            maxSpeedKmh = 0f,
                            avgSpeedKmh = 0f,
                            points = emptyList()
                        )
                    }
                }
            }
        }

    /**
     * Bộ đọc file .GPX chuẩn (GPX 1.0 / 1.1) bằng Streaming XmlPullParser siêu nhẹ.
     */
    suspend fun importGpxUri(uri: Uri): Result<ImportedWatchWorkoutTrack> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                parseGpxStream(stream, uri.lastPathSegment ?: "watch_track.gpx")
            } ?: error("Không thể mở luồng đọc tệp GPX: $uri")
        }
    }

    internal fun parseGpxStream(inputStream: InputStream, defaultTitle: String): ImportedWatchWorkoutTrack {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser().apply { setInput(inputStream, "UTF-8") }

        var trackName = defaultTitle
        val rawNodes = mutableListOf<Triple<Double, Double, Pair<Double?, Long>>>()

        var curLat: Double? = null
        var curLon: Double? = null
        var curEle: Double? = null
        var curTimeMs: Long = 0L
        var insideTrkPt = false
        var currentTag = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (currentTag.equals("trkpt", ignoreCase = true)) {
                        insideTrkPt = true
                        curLat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull()
                        curLon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull()
                        curEle = null
                        curTimeMs = 0L
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        if (!insideTrkPt && currentTag.equals("name", ignoreCase = true)) {
                            trackName = text
                        } else if (insideTrkPt) {
                            when (currentTag.lowercase()) {
                                "ele" -> curEle = text.toDoubleOrNull()
                                "time" -> curTimeMs = runCatching { Instant.parse(text).toEpochMilli() }
                                    .getOrDefault(0L)
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("trkpt", ignoreCase = true)) {
                        val lat = curLat
                        val lon = curLon
                        if (lat != null && lon != null) {
                            rawNodes.add(Triple(lat, lon, curEle to curTimeMs))
                        }
                        insideTrkPt = false
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }

        return computeMetricsFromRawNodes(
            sessionId = "gpx_${System.currentTimeMillis()}",
            title = trackName,
            sourcePkg = "gpx.import",
            nodes = rawNodes
        )
    }

    private fun buildTrackFromHealthRoute(
        sessionId: String,
        title: String,
        sourcePkg: String,
        startMs: Long,
        endMs: Long,
        locations: List<ExerciseRoute.Location>
    ): ImportedWatchWorkoutTrack {
        val rawNodes = locations.map { loc ->
            Triple(
                loc.latitude,
                loc.longitude,
                loc.altitude?.inMeters to loc.time.toEpochMilli()
            )
        }
        return computeMetricsFromRawNodes(sessionId, title, sourcePkg, rawNodes, startMs, endMs)
    }

    private fun computeMetricsFromRawNodes(
        sessionId: String,
        title: String,
        sourcePkg: String,
        nodes: List<Triple<Double, Double, Pair<Double?, Long>>>,
        fallbackStartMs: Long = 0L,
        fallbackEndMs: Long = 0L
    ): ImportedWatchWorkoutTrack {
        var totalDistM = 0f
        var maxKmh = 0f
        val points = ArrayList<WatchGnssPoint>(nodes.size)
        val distBuf = FloatArray(1)

        nodes.forEachIndexed { idx, (lat, lon, eleAndTime) ->
            val (ele, ts) = eleAndTime
            var segSpeedKmh = 0f
            if (idx > 0) {
                val (prevLat, prevLon, prevEleTime) = nodes[idx - 1]
                Location.distanceBetween(prevLat, prevLon, lat, lon, distBuf)
                val segDist = distBuf[0]
                totalDistM += segDist
                val dtSec = ((ts - prevEleTime.second) / 1000.0f)
                if (dtSec > 0.2f) {
                    segSpeedKmh = (segDist / dtSec) * 3.6f
                    if (segSpeedKmh in 0f..180f && segSpeedKmh > maxKmh) {
                        maxKmh = segSpeedKmh
                    }
                }
            }
            points.add(
                WatchGnssPoint(
                    latitude = lat,
                    longitude = lon,
                    altitudeMeters = ele,
                    timestampEpochMs = ts,
                    computedSpeedKmh = segSpeedKmh
                )
            )
        }

        val startMs = points.firstOrNull()?.timestampEpochMs?.takeIf { it > 0 } ?: fallbackStartMs
        val endMs = points.lastOrNull()?.timestampEpochMs?.takeIf { it > 0 } ?: fallbackEndMs
        val totalHours = ((endMs - startMs) / 3_600_000.0f).coerceAtLeast(0.0001f)
        val avgKmh = if (endMs > startMs) (totalDistM / 1000f) / totalHours else 0f

        return ImportedWatchWorkoutTrack(
            sessionId = sessionId,
            title = title,
            sourcePackage = sourcePkg,
            startTimeEpochMs = startMs,
            endTimeEpochMs = endMs,
            totalDistanceMeters = totalDistM,
            maxSpeedKmh = maxKmh,
            avgSpeedKmh = avgKmh,
            points = points
        )
    }
}
```

---

## 6. Pipeline Build Cục Bộ Không Cần Android Studio & Triển Khai USB Debugging

Để giúp nhà phát triển build, nạp APK trực tiếp và debug thời gian thực trên **máy tính bảng / điện thoại Android cắm cáp USB** trên máy Windows hiện tại **mà không cần cài đặt bộ Android Studio nặng > 12 GB**, chúng ta thiết lập **Portable CLI Toolchain** gọn nhẹ chỉ ~650 MB (JDK 17 Portable + Android Command-Line Tools).

### 6.1. Danh mục Phiên bản Chuẩn (`gradle/libs.versions.toml`)

```toml
[versions]
agp = "8.5.2"
kotlin = "2.0.20"
compileSdk = "35"
targetSdk = "34"
minSdk = "29"
composeBom = "2024.09.02"
coroutines = "1.8.1"
room = "2.6.1"
datastore = "1.1.1"
playServicesLocation = "21.3.0"
healthConnect = "1.1.0-alpha10"
okhttp = "4.12.0"
media = "1.7.0"
maplibre = "11.5.1"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version = "1.13.1" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version = "1.9.2" }
androidx-media = { group = "androidx.media", name = "media", version.ref = "media" }
androidx-room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
androidx-room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
androidx-room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
androidx-health-connect = { group = "androidx.health.connect", name = "connect-client", version.ref = "healthConnect" }
gms-play-services-location = { group = "com.google.android.gms", name = "play-services-location", version.ref = "playServicesLocation" }
maplibre-android-sdk = { group = "org.maplibre.gl", name = "android-sdk", version.ref = "maplibre" }
squareup-okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }
kotlinx-coroutines-android = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-android", version.ref = "coroutines" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
android-library = { id = "com.android.library", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version = "2.0.20-1.0.25" }
```

### 6.2. Script Tự Động Tải & Cấu Hình Portable JDK 17 + Android SDK CLI Trên Windows (`scripts/setup-portable-sdk.ps1`)

Chạy trực tiếp trên **Windows PowerShell 5.1**, không cần quyền Admin, không làm rác biến môi trường hệ thống:

```powershell
# scripts/setup-portable-sdk.ps1
# Thiết lập tự động Portable OpenJDK 17 + Android Command-Line Tools (adb, sdkmanager, android-34/35)
$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$ToolsDir    = Join-Path $ProjectRoot ".portable-toolchain"
$JdkDir      = Join-Path $ToolsDir "jdk-17"
$SdkDir      = Join-Path $ToolsDir "android-sdk"
$CmdToolsDir = Join-Path $SdkDir "cmdline-tools\latest"

New-Item -ItemType Directory -Force -Path $ToolsDir, $SdkDir | Out-Null

# 1. Tải Eclipse Temurin OpenJDK 17 Portable (Windows x64) nếu chưa có
if (-not (Test-Path (Join-Path $JdkDir "bin\java.exe"))) {
    Write-Host "[1/4] Đang tải Portable OpenJDK 17 (Temurin x64)..." -ForegroundColor Cyan
    $JdkZip = Join-Path $ToolsDir "openjdk17.zip"
    $JdkUrl = "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse"
    Invoke-WebRequest -Uri $JdkUrl -OutFile $JdkZip
    $ExtractTmp = Join-Path $ToolsDir "jdk-tmp"
    if (Test-Path $ExtractTmp) { Remove-Item $ExtractTmp -Recurse -Force }
    Expand-Archive -Path $JdkZip -DestinationPath $ExtractTmp -Force
    $InnerFolder = Get-ChildItem -Path $ExtractTmp -Directory | Select-Object -First 1
    Move-Item -Path $InnerFolder.FullName -Destination $JdkDir -Force
    Remove-Item $ExtractTmp, $JdkZip -Recurse -Force
}

# 2. Tải Android Command-Line Tools chính thức từ Google nếu chưa có
if (-not (Test-Path (Join-Path $CmdToolsDir "bin\sdkmanager.bat"))) {
    Write-Host "[2/4] Đang tải Google Android Command-Line Tools..." -ForegroundColor Cyan
    $CmdZip = Join-Path $ToolsDir "commandlinetools-win.zip"
    $CmdUrl = "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
    Invoke-WebRequest -Uri $CmdUrl -OutFile $CmdZip
    $CmdTmp = Join-Path $ToolsDir "cmd-tmp"
    if (Test-Path $CmdTmp) { Remove-Item $CmdTmp -Recurse -Force }
    Expand-Archive -Path $CmdZip -DestinationPath $CmdTmp -Force
    New-Item -ItemType Directory -Force -Path (Split-Path $CmdToolsDir -Parent) | Out-Null
    Move-Item -Path (Join-Path $CmdTmp "cmdline-tools") -Destination $CmdToolsDir -Force
    Remove-Item $CmdTmp, $CmdZip -Recurse -Force
}

# 3. Xuất biến môi trường phiên làm việc & cài đặt packages cần thiết
$env:JAVA_HOME        = $JdkDir
$env:ANDROID_HOME     = $SdkDir
$env:ANDROID_SDK_ROOT = $SdkDir
$env:PATH             = "$JdkDir\bin;$CmdToolsDir\bin;$SdkDir\platform-tools;$env:PATH"

Write-Host "[3/4] Chấp nhận giấy phép Android SDK & cài đặt platform-tools, android-34, android-35, build-tools;34.0.0..." -ForegroundColor Cyan
$YesStream = ("y`n" * 30)
$YesStream | & "$CmdToolsDir\bin\sdkmanager.bat" --sdk_root="$SdkDir" --licenses | Out-Null

& "$CmdToolsDir\bin\sdkmanager.bat" --sdk_root="$SdkDir" `
    "platform-tools" `
    "platforms;android-34" `
    "platforms;android-35" `
    "build-tools;34.0.0"

# 4. Ghi tệp local.properties và cấu hình JVM cho Gradle
$EscapedSdk = $SdkDir.Replace("\", "\\")
Set-Content -Path (Join-Path $ProjectRoot "local.properties") -Value "sdk.dir=$EscapedSdk" -Encoding UTF8

Write-Host "[4/4] Hoàn tất! Kiểm tra phiên bản:" -ForegroundColor Green
& java -version
& adb version
```

### 6.3. Quy trình Chuẩn Bị Máy Tính Bảng / Điện Thoại Android Qua Cáp USB

Trước khi chạy lệnh nạp APK lần đầu, thực hiện 4 bước một lần duy nhất trên điện thoại hoặc máy tính bảng:
1. Vào **Cài đặt -> Giới thiệu điện thoại/máy tính bảng** -> Chạm 7 lần vào **Phiên bản hệ điều hành / Số bản dựng (Build number)** để bật **Tùy chọn nhà phát triển (Developer options)**.
2. Vào **Tùy chọn nhà phát triển** -> Bật **Gỡ lỗi USB (USB Debugging)**.
3. *(Lưu ý riêng cho máy Xiaomi HyperOS / MIUI):* Bật thêm cả 2 công tắc **Cài đặt qua USB (Install via USB)** và **Gỡ lỗi USB (Cài đặt bảo mật) / USB debugging (Security settings)** để cho phép script tự động cấp quyền bằng `adb` mà không phải bấm tay từng mục!
4. Cắm cáp USB vào máy tính Windows -> Trên màn hình tablet/điện thoại hiện hộp thoại *"Cho phép gỡ lỗi USB?"*, tích chọn **"Luôn cho phép từ máy tính này"** rồi nhấn **OK**.

### 6.4. Script Build Nhanh, Nạp APK Qua USB & Tự Động Cấp Quyền (`scripts/deploy-usb.ps1`)

Script này biên dịch bản `debug`, cài đè giữ nguyên dữ liệu (`adb install -r -t`), tự động cấp luôn quyền Runtime + Notification Listener + Doze Battery Whitelist qua `adb shell`, và mở ngay màn hình Buồng lái HUD trên tablet/điện thoại:

```powershell
# scripts/deploy-usb.ps1
# Build APK + Cài thẳng qua USB Debugging + Tự động cấp quyền Notification Listener & Battery Unrestricted
param(
    [switch]$SkipBuild,
    [switch]$TailLogs
)
$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$JdkDir      = Join-Path $ProjectRoot ".portable-toolchain\jdk-17"
$SdkDir      = Join-Path $ProjectRoot ".portable-toolchain\android-sdk"
$AppId       = "com.redmiwatch.navcopilot"
$ApkPath     = Join-Path $ProjectRoot "app\build\outputs\apk\debug\app-debug.apk"

if (Test-Path $JdkDir) { $env:JAVA_HOME = $JdkDir }
if (Test-Path $SdkDir) {
    $env:ANDROID_HOME     = $SdkDir
    $env:ANDROID_SDK_ROOT = $SdkDir
    $env:PATH             = "$JdkDir\bin;$SdkDir\platform-tools;$env:PATH"
}

# 1. Xác nhận thiết bị Android đã kết nối qua USB Debugging
Write-Host ">>> Kiểm tra kết nối ADB USB..." -ForegroundColor Cyan
$AdbDevices = & adb devices -l
Write-Host ($AdbDevices | Out-String)
if (-not (($AdbDevices | Select-String -Pattern "\sdevice\s"))) {
    throw "Chưa tìm thấy điện thoại/tablet ở trạng thái 'device'. Hãy kiểm tra cáp USB và bấm 'Cho phép gỡ lỗi USB' trên màn hình thiết bị!"
}

# 2. Biên dịch APK bằng Gradle Daemon + Configuration Cache
if (-not $SkipBuild) {
    Write-Host ">>> Đang build :app:assembleDebug..." -ForegroundColor Cyan
    Push-Location $ProjectRoot
    try {
        & .\gradlew.bat :app:assembleDebug --parallel --build-cache
        if ($LASTEXITCODE -ne 0) { throw "Gradle build thất bại với mã lỗi $LASTEXITCODE" }
    } finally {
        Pop-Location
    }
}

# 3. Cài đặt APK trực tiếp qua USB
Write-Host ">>> Đang nạp APK lên thiết bị qua USB..." -ForegroundColor Cyan
& adb install -r -t "$ApkPath"
if ($LASTEXITCODE -ne 0) { throw "adb install thất bại!" }

# 4. Cấp nhanh toàn bộ quyền Runtime + Notification Listener + Miễn trừ Tiết kiệm pin Doze qua ADB
Write-Host ">>> Đang tự động cấp quyền Runtime, NotificationListener & Doze Whitelist..." -ForegroundColor Cyan
$Permissions = @(
    "android.permission.BLUETOOTH_CONNECT",
    "android.permission.BLUETOOTH_SCAN",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.RECORD_AUDIO",
    "android.permission.POST_NOTIFICATIONS"
)
foreach ($Perm in $Permissions) {
    & adb shell pm grant $AppId $Perm 2>$null
}

# Cho phép NotificationListenerService đọc thông báo Google Maps, Waze Mod & Gemini ngay lập tức!
& adb shell cmd notification allow_listener "$AppId/com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService" 2>$null

# Đưa ứng dụng vào danh sách miễn trừ Doze Mode (Unrestricted Battery)
& adb shell dumpsys deviceidle whitelist "+$AppId" | Out-Null

# 5. Khởi chạy màn hình chính AMOLED Cockpit HUD trên thiết bị
Write-Host ">>> Đang mở RedmiWatchNavCoPilot HUD trên thiết bị..." -ForegroundColor Green
& adb shell am start -n "$AppId/.MainActivity"

# 6. Tùy chọn xem Logcat trực tiếp theo thời gian thực
if ($TailLogs) {
    Write-Host ">>> Đang stream Logcat thời gian thực (Nhấn Ctrl+C để dừng)..." -ForegroundColor Yellow
    & adb logcat -v time -s "Gatekeeper:V" "NavBridge:V" "NavFusion:V" "WatchRender:V" "WristSCO:V" "ZeroApiNav:V" "AndroidRuntime:E"
}
```

### 6.5. Chế Độ Gỡ Lỗi ADB Không Dây Dự Phòng (Khi Cổng USB Tablet Dùng Cho Sạc Trên Xe)

Khi gắn máy tính bảng hoặc điện thoại lên giá đỡ bàn làm việc / xe máy mà muốn rút cáp khỏi laptop:
```powershell
# Khi đang cắm cáp USB một lần:
adb tcpip 5555
# Xem IP Wi-Fi của tablet/điện thoại:
adb shell ip route
# Rút cáp USB và kết nối không dây cùng mạng Wi-Fi:
adb connect <IP_THIẾT_BỊ>:5555
```

---

## PHỤ LỤC KIỂM TRA TÍNH NHẤT QUÁN LIÊN MÔ-ĐUN (`01` ↔ `02`, `03`, `04`)

| Điểm Giao Tiếp Liên Phân Hệ | Nơi Cung Cấp (`01`) | Nơi Tiêu Thụ (`02` / `03` / `04`) | Hợp Đồng Kỹ Thuật Đảm Bảo |
| :--- | :--- | :--- | :--- |
| **Cờ Chốt Chặn 0% Pin** | `WatchConnectionGatekeeper.isWatchConnectedFast` & `isLabBypassEnabled` | `MultiAppNotificationBridgeService` (`02`) | Biến `@Volatile Boolean` đọc trong `< 10ns`; khi cả hai bằng `false` thì bỏ qua mọi thông báo hệ thống ngay lập tức. |
| **Auto-Ride Trigger** | `WatchConnectionGatekeeper.requestStartRide()` | `GoogleMapsParser` / `WazeSniffer` (`02`), `HudScreen` (`04`) | Chỉ nâng dịch vụ lên `ACTIVE_RIDE_CO_PILOT` khi đồng hồ đang kết nối BT (hoặc bật cờ `isLabBypassEnabled` từ `:lab`). |
| **Tự Tắt Khi Tới Đích** | `WatchConnectionGatekeeper.stopRideImmediately(DESTINATION_ARRIVED)` | `DualNavArbitrator` (`02`) & `PhoneGpsSpeedometerEngine` (`01`) | Hiển thị thẻ đích đến 5 giây rồi gỡ GPS, đóng FGS, hạ về `WATCH_CONNECTED_STANDBY` (0% pin). |
| **Cảnh Báo Quá Tốc Độ** | `PhoneGpsSpeedometerEngine.onOverspeedAlertTriggered` (`SpeedTelemetry.effectiveLimitKmh`) | `MilestoneHapticThrottler` (`02`), `TacticalMap` & `TTS` (`03`), `HUD` (`04`) | Sử dụng `DispatchPriority.PREEMPT_IMMEDIATE`, có Hysteresis `3 km/h` và Cooldown `15s`. |
| **Phiên Giọng Nói Cổ Tay** | `WristVoiceSessionService` (`connectedDevice\|microphone`) | `WristVoiceBridge`, `WatchMediaSessionBridge`, `GeminiCallRedirectionService` (`03`) | Tuân thủ chặt chẽ quy chuẩn miễn trừ FGS Microphone của Android 14/15; mở SCO theo nhu cầu và tắt ngay sau khi TTS đọc xong. |
| **Đồng Hiện Bản Đồ Nổi & Vector Canvas** | `ZeroApiRoutingEngine` (`mode=l` + PiP 2.4s) & `:map:engine` (`MapLibre` + `OpenFreeMap`) | `AmoledCockpitScreen` (`04`), `GnaviWazeWatchRasterRenderer` (`03`) | Bản đồ full-color Google-Maps × Gnavi × Waze Mod (`#1A73E8` + 3D 60°) chạy song song với Google Maps PiP / Split-Screen (`resizeableActivity="true"`). |
| **Điều Phối Chéo Coolwalk & Media** | `CrossAppOrchestrationBus` (`OrchestratorCommand`, `ExternalMediaState`, `WatchMapColorMode`, `CockpitViewTab`) & `ZeroExtraPermissionMediaSessionProvider` | `GeminiIntentActionRouter` & `ExternalMediaSessionBridge` (`02`), `WatchMediaSessionBridge` (`03`), `CoolwalkCockpit` (`04`) | Điều khiển Spotify / YouTube Music / Zing MP3 bằng `MediaSessionManager.getActiveSessions(MultiAppNotificationBridgeService)` với 0 quyền phát sinh thêm. |
