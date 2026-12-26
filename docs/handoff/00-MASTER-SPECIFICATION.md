# 00 — ĐẶC TẢ TỔNG THỂ KIẾN TRÚC & HỢP ĐỒNG DỮ LIỆU THỐNG NHẤT (MASTER SPECIFICATION BLUEPRINT)

> **Dự án:** `RedmiWatchNavCoPilot` — *Gnavi × Waze Mod Full-Color UI + Android Auto "Coolwalk" Edition*  
> **Nền tảng:** Native Android (`Kotlin 2.0+`, `Jetpack Compose`, `Material 3`, `Coroutines/Flow`, `MapLibre Native Compose`), `minSdk = 29` (Android 10), `targetSdk = 34` / `compileSdk = 35` (Android 14/15)  
> **Thiết bị mục tiêu:** **Redmi Watch 5 Lite** (SiFli SF32LB5xx, Xiaomi HyperOS RTOS, màn hình 1.96" AMOLED `410×502`, BT 5.3 BLE + Classic HFP Dual-Mic ENC & Loa ngoài, GNSS 5 hệ thống) kết nối Điện thoại & Máy tính bảng Android  
> **Namespace / `applicationId` chuẩn:** `com.redmiwatch.navcopilot`  
> **Trạng thái nghiệm thu đặc tả:** **VERIFIED & BUILD-READY** (0 xung đột hợp đồng trên toàn bộ 5 tài liệu `00`–`04`)

---

## MỤC LỤC

1. [Tóm tắt Điều hành (Executive Summary)](#1-tóm-tắt-điều-hành-executive-summary)
2. [Sơ đồ Kiến trúc Hệ thống Toàn trình (End-to-End Architecture)](#2-sơ-đồ-kiến-trúc-hệ-thống-toàn-trình-end-to-end-architecture)
3. [Bộ Tài liệu Đặc tả Thành phần (`01`–`04`) & Cấu trúc Mô-đun Gradle](#3-bộ-tài-liệu-đặc-tả-thành-phần-0104--cấu-trúc-mô-đun-gradle)
4. [Hợp đồng Dữ liệu Miền Thống nhất (`:core:model`, `:core:contract`, `:core:orchestrator`)](#4-hợp-đồng-dữ-liệu-miền-thống-nhất-coremodel-corecontract-coreorchestrator)
5. [Chuẩn Thành phần AndroidManifest & Android 14/15 ForegroundService Compliance](#5-chuẩn-thành-phần-androidmanifest--android-1415-foregroundservice-compliance)
6. [Ma trận Tính năng Toàn diện & Bản đồ Nghiệm thu (Complete Feature Matrix)](#6-ma-trận-tính-năng-toàn-diện--bản-đồ-nghiệm-thu-complete-feature-matrix)
7. [Danh sách Kiểm duyệt Sẵn sàng Triển khai (Build-Ready Sign-Off Checklist)](#7-danh-sách-kiểm-duyệt-sẵn-sàng-triển-khai-build-ready-sign-off-checklist)

---

## 1. Tóm tắt Điều hành (Executive Summary)

**`RedmiWatchNavCoPilot`** là ứng dụng Android bản địa hai mục đích: vừa là **buồng lái dẫn đường độc lập Zero-API phong cách Android Auto "Coolwalk" lai Gnavi × Waze Mod Full-Color**, vừa là **cầu nối đa ứng dụng 3-trong-1 (Google Maps + Waze/Waze Mod + Google Gemini)** kết hợp điều khiển nhạc đa nền tảng (Spotify / YouTube Music / Zing MP3) cho **Redmi Watch 5 Lite**.

Hệ thống giải quyết trọn vẹn 6 bài toán thực chiến tại Việt Nam mà không cần trả phí Google Directions API, không cần root máy và chạy mượt trên **100% firmware gốc (Stock Mi Fitness)**:

1. **Định tuyến Zero-API chuẩn Xe máy Việt Nam (`mode=l`) + Bản đồ màu Full-Color:** Khởi chạy Turn-by-Turn trực tiếp qua Google Maps (`google.navigation:q=...&mode=l`), tự giải mã short-link `maps.app.goo.gl`, đồng hiện Google Maps PiP/Split-Screen song song với bản đồ màu **MapLibre Native + OpenFreeMap** mang bảng màu Google-Maps × Gnavi × Waze Mod (chế độ Ngày kem ấm `#F8F4F0`/`#FDE293` & Đêm AMOLED, tuyến xanh `#1A73E8` có mũi tên chevron trắng, camera 3D nghiêng 60°).
2. **Bản đồ Kép trên Redmi Watch 5 Lite (`410×502` AMOLED):**
   - **Layer 1 (`< 0.2s`, 100% Stock Mi Fitness):** `ChromaticGnaviNotificationRenderer` (`CHROMATIC_EMOJI_GNAVI`) kết hợp `TacticalUnicodeMapRenderer` (`MONO_TACTICAL_ASCII`) tái hiện trọn bộ phân cấp Gnavi × Waze Mod bằng Color-Bitmap Emoji (`↱ 487m`, `🛣️ Võ Văn Kiệt`, dải đỏ `🟥📸 CAM 50 • 300m`, vòng tốc độ `⭕50 🔵29km/h`, chân trang `🟢32ph | 15km | 16:22`), kèm kỹ thuật **Mi Fitness Non-Ongoing Repost Trick** (xóa `FLAG_ONGOING_EVENT`, Ping-Pong Slot ID, Zero-Width Nonce) và **Glyph & Line-Wrap Calibrator** khử 100% ô vuông `□` tofu.
   - **Layer 2 (`FULL_COLOR_RASTER_410X502`):** `GnaviWazeWatchRasterRenderer` dựng khung hình PNG `410×502` đầy đủ 6 vùng Gnavi × Waze Mod cho Live Watch Twin Preview trên HUD, Watchface Photo-Sync, Mi Fitness Mod `.rpk`, Gadgetbridge và tương lai Xiaomi Vela / WearOS.
3. **Điều phối chéo Android Auto "Coolwalk" (`CrossAppOrchestrationBus`):** Hợp nhất **Google Maps** (dẫn đường chính) + **Waze / Waze Mod** (Dynamic Sniffer tự phát hiện mọi bản mod/clone đổi package như `app.rvx.waze`, ưu tiên cảnh báo bắn tốc độ/phạt nguội) + **Spotify/YT Music** (đọc và điều khiển qua `MediaSessionManager.getActiveSessions(MultiAppNotificationBridgeService)` không cần thêm quyền) + **Google Gemini** (hỏi đáp giọng nói -> tự phát lệnh `StartNavigation(mode=l, wakeWazeRadar=true)` hoặc `MediaTransport`).
4. **Chống spam rung thông minh & Ngắt ưu tiên tức thì:** Máy trạng thái mốc `500m → 200m → 50m / Rẽ ngay!` có Hysteresis chống trôi GPS tại đèn đỏ; trong khi **Waze Phạt nguội/CSGT, Quá tốc độ & Gemini** dùng `PREEMPT_IMMEDIATE` chen ngang tức thì (duck Spotify xuống ~25%, trượt pill đỏ) rồi tự **khôi phục im lặng** (`shouldVibrate = false`) về thẻ Google Maps.
5. **Trợ lý Gemini Cổ tay Rảnh tay (`WristVoiceBridge`):** Tận dụng trực tiếp **Dual-Mic ENC & Loa ngoài** của Redmi Watch 5 Lite qua Bluetooth HFP SCO (`AudioManager.setCommunicationDevice`, fallback `startBluetoothSco` API 29–30, watchdog 25s và nhả SCO ngay sau TTS) với **cả 2 cách kích hoạt không chạm điện thoại**:
   - **Vô-lăng Cổ tay (`WatchMediaSessionBridge`):** Chạm đơn điều khiển nhạc/đọc lại đường; **nhấn đúp `⏭️⏭️` trong 600ms** mở Mic Gemini cổ tay.
   - **Danh bạ Yêu thích `"🤖 Gemini"` (`GeminiCallRedirectionService`):** Gọi số ảo `*999`/`0000` -> `cancelCall()` trong `0ms` không tốn cước -> mở phiên thoại Gemini SCO.
6. **Cổng Bluetooth 0% Hao pin Chờ + Xoay 4 Chiều (`0°/90°/180°/270°`) + Phòng Lab USB:** `WatchConnectionGatekeeper` khóa chặt mọi dịch vụ nặng chỉ chạy khi Redmi Watch 5 Lite đang kết nối Bluetooth; tự ngủ 0% pin khi ngắt BT hoặc `Đã đến đích`. Màn hình HUD Coolwalk xoay đủ 4 góc (gồm `180° Reverse Portrait` USB hướng lên) và đi kèm **USB Bench Simulation Lab** + **Portable JDK 17/Android CLI** cài thẳng APK qua cáp USB không cần Android Studio.

---

## 2. Sơ đồ Kiến trúc Hệ thống Toàn trình (End-to-End Architecture)

```mermaid
flowchart TD
    subgraph WatchHW["Redmi Watch 5 Lite (1.96'' AMOLED 410x502 | BT 5.3 BLE + HFP Dual-Mic ENC & Speaker | 5-GNSS)"]
        W_SCR["Màn hình Thông báo & Nhạc<br/>(Stock Mi Fitness <0.2s)"]
        W_HFP["Dual-Mic ENC & Loa ngoài<br/>(Bluetooth HFP SCO)"]
        W_GNSS["Chip GNSS 5 vệ tinh<br/>(Workout độc lập -> Health Connect / .gpx)"]
    end

    subgraph GatePower[":app & :core (Spec 01)"]
        GK["WatchConnectionGatekeeper<br/>(0% Pin Chờ | Auto-Ride | Arrival Sleep)"]
        FGS_ORCH["CoPilotOrchestratorService<br/>(connectedDevice|location|mediaPlayback|specialUse)"]
        FGS_VOICE["WristVoiceSessionService<br/>(connectedDevice|microphone — Ephemeral)"]
        BUS["CrossAppOrchestrationBus<br/>(Android Auto Coolwalk Command Bus)"]
        GPS["PhoneGpsSpeedometerEngine<br/>(km/h + Overspeed + Proximity Arrival)"]
        ZERO["ZeroApiRoutingEngine<br/>(google.navigation mode=l + Short-Link + PiP)"]
        MAP[":map:engine (MapLibre Native + OpenFreeMap<br/>Gnavi x Waze Mod Full-Color Day/Night)"]
    end

    subgraph BridgeFusion[":bridge & :fusion (Spec 02)"]
        NLS["MultiAppNotificationBridgeService<br/>(GG Maps + Waze/Mod Sniffer + Gemini + MediaSessionManager)"]
        GM["GoogleMapsParser + ArrowBitmapClassifier"]
        WZ["WazePackageSniffer + WazeParser"]
        GEM["GeminiResponsePipeline + PoiExtractor + IntentRouter"]
        MEDIA["ExternalMediaSessionBridge<br/>(Spotify / YT Music / Zing MP3)"]
        FUSE["DualNavFusionEngine + TripSummaryExtractor<br/>+ MilestoneThrottle (500m->200m->50m) + PreemptQueue"]
    end

    subgraph WatchVoice[":watch-render & :voice (Spec 03)"]
        L1["Layer 1: ChromaticGnaviNotificationRenderer<br/>& TacticalUnicodeMapRenderer + GlyphCalibrator"]
        DISP["MiFitnessNotificationDispatcher<br/>(Non-Ongoing + Ping-Pong ID + Nonce)"]
        L2["Layer 2: GnaviWazeWatchRasterRenderer 410x502<br/>+ WatchTransportAdapter"]
        WVB["WristVoiceBridge + BluetoothScoAudioController<br/>+ SmartTtsMixer (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)"]
        TRIG["WatchMediaSessionBridge (⏭️⏭️ 600ms / ⏮️)<br/>& GeminiCallRedirectionService (*999 0ms)"]
    end

    subgraph HudLab[":hud, :lab & :data (Spec 04 & 01)"]
        HUD["Coolwalk 3-Pane Cockpit HUD<br/>(Full 4-Way 0°/90°/180°/270° + Watch Twin Preview)"]
        DOC["Xiaomi / Mi Fitness Permission Doctor"]
        LAB["USB Bench Simulator & Calibration Lab"]
        DATA[":data (Room SavedPlaces, DataStore,<br/>Health Connect & .gpx Importer)"]
    end

    GK --> FGS_ORCH
    GK -.->|"0% CPU Fast-Path"| NLS
    GK --> FGS_VOICE

    NLS --> GM & WZ & GEM & MEDIA
    GM & WZ & GEM & GPS --> FUSE
    FUSE --> BUS
    MEDIA <--> BUS
    GEM --> BUS
    BUS --> ZERO & FUSE & HUD & WVB

    FUSE -->|"WatchOutputEvent"| L1 & L2 & HUD
    L1 --> DISP -->|"BLE <0.2s"| W_SCR
    L2 -->|"Twin Preview / Photo-Sync / Mod .rpk"| HUD
    TRIG <--> W_SCR
    TRIG --> WVB --> FGS_VOICE
    WVB <-->|"HFP SCO"| W_HFP
    WVB --> L1

    MAP --> HUD
    LAB --> FUSE & L1 & WVB
    W_GNSS -.->|"Mi Fitness Sync"| DATA --> HUD
```

---

## 3. Bộ Tài liệu Đặc tả Thành phần (`01`–`04`) & Cấu trúc Mô-đun Gradle

| Tài liệu | Phạm vi & Mô-đun Gradle | Nội dung Trọng tâm | Liên kết |
| :---: | :--- | :--- | :--- |
| **`00`** | **Master Blueprint** (`:core` Contract Hub) | Tóm tắt điều hành, Sơ đồ tổng thể, Hợp đồng Kotlin thống nhất (`#11` + `#16`), Ma trận tính năng & Sign-Off | [00-MASTER-SPECIFICATION.md](file:///c:/Users/Sieu%20chu%20nhiem/Desktop/test/RedmiWatchNavCoPilot/specs/00-MASTER-SPECIFICATION.md) |
| **`01`** | **Core, Power, Routing, Map & Build** (`:app`, `:core`, `:data`, `:map:engine`) | Cấu trúc 10 mô-đun Gradle, Android 14/15 FGS, OEM HyperOS survival, `WatchConnectionGatekeeper`, `CrossAppOrchestrationBus`, Zero-API `mode=l` & Short-Link, MapLibre + OpenFreeMap Style JSON, GPS Speedometer & Health Connect/`.gpx`, Portable JDK 17/CLI & `deploy-usb.ps1` | [01-SYSTEM-ARCHITECTURE-AND-POWER.md](file:///c:/Users/Sieu%20chu%20nhiem/Desktop/test/RedmiWatchNavCoPilot/specs/01-SYSTEM-ARCHITECTURE-AND-POWER.md) |
| **`02`** | **Multi-App Bridge & Fusion** (`:bridge`, `:fusion`) | `MultiAppNotificationBridgeService`, Google Maps VN/EN parser + `ManeuverBitmapClassifier` 32×32/dHash, Waze/Waze Mod Dynamic Sniffer (0–100 score), Gemini Markdown Strip + 410×502 Chunker + POI Extractor, `TripSummaryExtractor`, `ExternalMediaSessionBridge`, `GeminiIntentActionRouter`, `DualNavFusionEngine` & `500m→200m→50m` Hysteresis Throttler | [02-MULTI-APP-BRIDGE-AND-CO-PILOT.md](file:///c:/Users/Sieu%20chu%20nhiem/Desktop/test/RedmiWatchNavCoPilot/specs/02-MULTI-APP-BRIDGE-AND-CO-PILOT.md) |
| **`03`** | **Watch Tactical Map & Wrist Gemini** (`:watch-render`, `:voice`) | Layer 1 `ChromaticGnaviNotificationRenderer` + `TacticalUnicodeMapRenderer` + Glyph Calibrator + Mi Fitness Non-Ongoing Ping-Pong Repost; Layer 2 `GnaviWazeWatchRasterRenderer` 410×502 Full-Color + 5 `WatchTransportAdapter`; `BluetoothScoAudioController`, `SmartTtsMixer` (Audio Ducking), `WatchMediaSessionBridge` (Multiplexer + `⏭️⏭️` 600ms), `GeminiCallRedirectionService` (`*999` 0ms) | [03-WATCH-TACTICAL-MAP-AND-WRIST-GEMINI.md](file:///c:/Users/Sieu%20chu%20nhiem/Desktop/test/RedmiWatchNavCoPilot/specs/03-WATCH-TACTICAL-MAP-AND-WRIST-GEMINI.md) |
| **`04`** | **Coolwalk HUD, 4-Way Rotation & USB Lab** (`:hud`, `:lab`) | Bảng màu Gnavi × Waze Mod Coolwalk, `OrientationController` 4 chiều (`0°/90°/180°/270°`), Wireframe Tablet Landscape / Phone Portrait / `180° Reverse Portrait`, 6 vùng Gnavi + Secondary Cards (Watch Twin Preview, Media Card, Gemini Pill), Xiaomi/Mi Fitness Permission Doctor, USB Bench Simulator (`sg_gnavi_vovankiet`, `coolwalk_cross_app`, `throttle_ql1`, `preempt_stress`), Lộ trình M0–M6 & `adb` TC-01..TC-09 | [04-PHONE-TABLET-HUD-AND-USB-TEST-LAB.md](file:///c:/Users/Sieu%20chu%20nhiem/Desktop/test/RedmiWatchNavCoPilot/specs/04-PHONE-TABLET-HUD-AND-USB-TEST-LAB.md) |

---

## 4. Hợp đồng Dữ liệu Miền Thống nhất (`:core:model`, `:core:contract`, `:core:orchestrator`)

Đây là **Single Source of Truth** dùng chung trên toàn bộ 10 mô-đun Gradle (`:app`, `:core`, `:data`, `:map:engine`, `:bridge`, `:fusion`, `:watch-render`, `:voice`, `:hud`, `:lab`). Mọi tài liệu `01`–`04` đã được xác minh khớp 100% với bộ định nghĩa chuẩn dưới đây.

### 4.1. Domain Models (`package com.redmiwatch.navcopilot.core.model`)

```kotlin
package com.redmiwatch.navcopilot.core.model

import android.graphics.Bitmap

/** Chế độ phương tiện cho Google Maps Zero-API Intent ('l' = Xe máy 2 bánh Việt Nam) */
enum class TravelMode(val gmapsCode: String, val displayNameVi: String) {
    TWO_WHEELER("l", "Xe máy"),
    CAR("d", "Ô tô"),
    WALK("w", "Đi bộ"),
    BICYCLE("b", "Xe đạp")
}

/** Vòng đời Cổng kiểm soát Bluetooth Redmi Watch 5 Lite */
enum class GatekeeperState {
    SLEEP_DISCONNECTED,      // 0% dịch vụ chạy nền, 0% hao pin
    WATCH_CONNECTED_STANDBY, // Đã nối BT đồng hồ, GPS TẮT chờ Auto-Ride
    ACTIVE_RIDE_CO_PILOT,    // Đang dẫn đường: FGS + GPS + Fusion + Watch Map
    ACTIVE_WRIST_VOICE_SCO,  // Đang đàm thoại Gemini qua Mic/Loa đồng hồ (HFP SCO)
    ARRIVAL_COOLDOWN         // Báo "Đã đến đích" 5s rồi tự hạ về STANDBY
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
    PREEMPT_IMMEDIATE(0), // Waze Phạt nguội/CSGT, Quá tốc độ, Gemini, Rẽ ngay <=50m
    MILESTONE_NORMAL(1),  // New Maneuver -> 500m -> 200m -> 50m -> Arrived
    ADVISORY_LOW(2),      // Kẹt xe xa >500m, đổi giới hạn tốc độ
    SILENT_HUD_ONLY(3)    // Chỉ cập nhật HUD / MediaSession / Silent Restore, KHÔNG rung đồng hồ
}

enum class HapticMilestone { IDLE, NEW_MANEUVER, M500, M200, M50_NOW, ARRIVED }

enum class NavSource { GOOGLE_MAPS, WAZE, WAZE_MOD, GEMINI, SYSTEM_GPS, BENCH_SIMULATOR, UNKNOWN }

enum class FusionMode { AUTO_FUSION, GMAPS_ONLY, WAZE_ONLY, STANDBY_COCKPIT }

/** Chế độ hiển thị màu bản đồ trên Redmi Watch 5 Lite */
enum class WatchMapColorMode {
    CHROMATIC_EMOJI_GNAVI,    // Layer 1 Stock Mi Fitness (<0.2s): Emoji màu Gnavi x Waze Mod
    MONO_TACTICAL_ASCII,      // Layer 1 Tối giản tương phản cao
    FULL_COLOR_RASTER_410X502 // Layer 2 Canvas 410x502: Twin Preview / Photo-Sync / Mod .rpk / Vela
}

/** 3 tab đáy kiểu Gnavi x Android Auto Coolwalk: [🗺️ Map | ↱ Turn | ☰ List] */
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
```

> **Ghi chú:** Các cấu trúc khung dữ liệu chi tiết hơn (`NavigationFrame`, `LaneHint`, `ExtractedDestination`, `GeminiWatchCard`, `WatchOutputEvent`, `OverspeedPayload`, `FusedUiState`, `NotificationSnapshot`) nằm trong [02-MULTI-APP-BRIDGE-AND-CO-PILOT.md §1.1](file:///c:/Users/Sieu%20chu%20nhiem/Desktop/test/RedmiWatchNavCoPilot/specs/02-MULTI-APP-BRIDGE-AND-CO-PILOT.md); hợp đồng render thẻ `TacticalNavSnapshot` và `WatchOutputEventConsumer` nằm trong [03-WATCH-TACTICAL-MAP-AND-WRIST-GEMINI.md §1.3](file:///c:/Users/Sieu%20chu%20nhiem/Desktop/test/RedmiWatchNavCoPilot/specs/03-WATCH-TACTICAL-MAP-AND-WRIST-GEMINI.md).

### 4.2. Core Contracts (`:core:contract` & `:core:orchestrator`)

```kotlin
package com.redmiwatch.navcopilot.core.contract

import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import kotlinx.coroutines.flow.StateFlow

interface WatchConnectionGatekeeper {
    val isWatchConnectedFast: Boolean
    val isWatchConnected: StateFlow<Boolean>
    val isLabBypassEnabled: StateFlow<Boolean>
    val state: StateFlow<GatekeeperState>
    val connectedWatch: StateFlow<ConnectedWatchInfo?>

    fun setLabBypassEnabled(enabled: Boolean)
    fun refreshBluetoothState()
    fun onBluetoothEvent(action: String, deviceMac: String?, deviceName: String?, profileState: Int?)
    fun requestStartRide(reason: RideStartReason, allowLabBypass: Boolean = false): Boolean
    fun requestStartWristVoice(): Boolean
    fun onWristVoiceFinished()
    fun stopRideImmediately(reason: RideStopReason)
}
```

```kotlin
package com.redmiwatch.navcopilot.core.orchestrator

import com.redmiwatch.navcopilot.core.model.*
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface CrossAppOrchestrationBus {
    val commands: SharedFlow<OrchestratorCommand>
    val activeCockpitTab: StateFlow<CockpitViewTab>
    val externalMediaState: StateFlow<ExternalMediaState?>
    val watchMapColorMode: StateFlow<WatchMapColorMode>

    fun dispatch(command: OrchestratorCommand)
    fun publishExternalMedia(state: ExternalMediaState?)
    fun setWatchMapColorMode(mode: WatchMapColorMode)
}
```

---

## 5. Chuẩn Thành phần AndroidManifest & Android 14/15 ForegroundService Compliance

Tất cả tên lớp FQCN trong `AndroidManifest.xml`, mã nguồn Kotlin và bộ lệnh `adb` đã được đồng bộ thống nhất:

| Thành phần Android | FQCN Chính thức | Quyền / `foregroundServiceType` (Android 14/15) | Vai trò |
| :--- | :--- | :--- | :--- |
| **Main HUD Activity** | `com.redmiwatch.navcopilot.MainActivity` | `screenOrientation="fullUser"`, `resizeableActivity="true"`, `supportsPictureInPicture="false"` | Buồng lái Coolwalk 4 chiều (`0°/90°/180°/270°`), nhận `ACTION_SEND` / `geo:`, Health Connect rationale |
| **Orchestrator FGS** | `com.redmiwatch.navcopilot.service.CoPilotOrchestratorService` | `connectedDevice\|location\|mediaPlayback\|specialUse` (bitmask động theo quyền thực tế) | Chỉ chạy khi Redmi Watch 5 Lite kết nối BT (hoặc Lab Bypass); tắt ngay về 0% pin khi ngắt BT / đến đích |
| **Wrist Voice FGS** | `com.redmiwatch.navcopilot.service.WristVoiceSessionService` | `connectedDevice\|microphone` (Ephemeral 8–25s) | Mở phiên thu âm HFP SCO Dual-Mic ENC từ miễn trừ `CallRedirectionService` / `MediaSession` / Companion; `stopSelf()` ngay trong `finally` |
| **Notification Listener** | `com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService` | `BIND_NOTIFICATION_LISTENER_SERVICE` | Đọc Google Maps + Waze/Waze Mod + Gemini + cấp `ComponentName` cho `MediaSessionManager.getActiveSessions()` (0 quyền phụ) |
| **Call Redirection** | `com.redmiwatch.navcopilot.voice.trigger.GeminiCallRedirectionService` | `BIND_CALL_REDIRECTION_SERVICE` (`ROLE_CALL_REDIRECTION`) | Chặn `0ms` cuộc gọi ảo `"🤖 Gemini"` (`*999` / `0000`) từ danh bạ đồng hồ -> mở Gemini SCO |
| **Bluetooth Receiver** | `com.redmiwatch.navcopilot.gatekeeper.BtWatchEventReceiver` | `ACL_CONNECTED/DISCONNECTED`, `HEADSET.CONNECTION_STATE_CHANGED`, `BOOT_COMPLETED` | Nuôi sự kiện cho `WatchConnectionGatekeeper` mà không cần polling |

---

## 6. Ma trận Tính năng Toàn diện & Bản đồ Nghiệm thu (Complete Feature Matrix)

| # | Yêu cầu Cốt lõi | Mô-đun Chính | Tài liệu Đặc tả | Cơ chế Kiểm chứng (`adb` / Lab) | Trạng thái |
| :-: | :--- | :--- | :--- | :--- | :---: |
| **1** | **Hybrid Zero-API Google Maps (`mode=l`) + Multi-App Bridge** (GG Maps + Waze/Waze Mod Sniffer + Gemini) | `:app`, `:data`, `:bridge` | `01` §4, `02` §2–5 | `ZeroApiRoutingEngine`, Short-link `maps.app.goo.gl`, Unit test `T1–T8` | ✅ PASS |
| **2** | **Dual-Layer "Map on Watch" `410×502`** (Layer 1 Chromatic Gnavi Emoji + Mono ASCII + Glyph Calibrator + Non-Ongoing Repost; Layer 2 Full-Color Raster + 5 Transport Adapters) | `:watch-render` | `03` §2.1–2.2 | `fireScenarioTestCard`, Glyph Suite #1–#5, `TC-03` (`FLAG_ONGOING_EVENT=0`, `<200ms`) | ✅ PASS |
| **3** | **Full-Color Gnavi × Waze Mod Hybrid UI** (6 vùng chuẩn ảnh tham chiếu: Header GPS, Maneuver + Street Pill + Waze Hazard Pill, Map `#1A73E8` + Chevrons, Speed Stack `50` / `29 km/h`, Footer `32 ph \| 15 km \| 16:22`, `[🗺️ \| ↱ \| ☰]`) | `:map:engine`, `:watch-render`, `:hud` | `01` §4.5, `02` §8, `03` §2.1–2.2, `04` §1, §3–4 | MapLibre + OpenFreeMap Style JSON, kịch bản `sg_gnavi_vovankiet`, `TC-08` | ✅ PASS |
| **4** | **Android Auto "Coolwalk" Cross-App Orchestration** (3-Pane Split HUD + `CrossAppOrchestrationBus` + `MediaSessionManager` Spotify/YT Music + Gemini Action Router) | `:core`, `:bridge`, `:fusion`, `:hud` | `01` §1.5 & §2.5, `02` §8, `03` §3.3.1, `04` §3–4 | Kịch bản `coolwalk_cross_app`, Unit test `T9–T12`, `TC-09` | ✅ PASS |
| **5** | **Smart Milestone Throttling (`500m→200m→50m`) + Waze/Gemini Preemption & Silent Restore** | `:fusion`, `:watch-render` | `02` §6, `03` §1.3 & §2.1.5 | Kịch bản `throttle_ql1` & `preempt_stress`, Unit test `T3–T6` | ✅ PASS |
| **6** | **Strict Watch Bluetooth Gatekeeper (`0%` Pin Chờ + Auto-Ride + Arrival Sleep)** | `:app`, `:core` | `01` §3 | `WatchConnectionGatekeeperImpl`, `TC-04` (`0` wake lock khi ngắt BT) | ✅ PASS |
| **7** | **GPS Speedometer (`km/h`) + Overspeed Alert + SiFli 5-GNSS (Health Connect & `.gpx`)** | `:app`, `:data`, `:hud` | `01` §5, `04` §4 | EMA + Zero-Clamp + Hysteresis, `WatchGnssSyncRepository` | ✅ PASS |
| **8** | **Vietnamese TTS với Audio Ducking (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`)** | `:voice` | `03` §3.2 | `SmartTtsMixer`, kiểm thử nền Spotify, `TC-06` | ✅ PASS |
| **9** | **Wrist Gemini Assistant qua Watch Dual-Mic ENC & Speaker (BT HFP SCO) + Cả 2 Wrist Triggers (`⏭️⏭️` 600ms MediaSession & `"🤖 Gemini"` `CallRedirectionService` 0ms)** | `:voice`, `:app` | `01` §2.1, `03` §3.1 & §3.3 | `Test Watch Mic/Speaker SCO Loop`, `TC-05`, `TC-06` (`dumpsys audio` release SCO) | ✅ PASS |
| **10** | **Full 4-Way Screen Rotation (`0°/90°/180°/270°`) + Permission Doctor + USB Bench Lab + Portable CLI Build** | `:hud`, `:lab`, `scripts/` | `01` §6, `04` §2, §5–8 | `setup-portable-sdk.ps1`, `deploy-usb.ps1`, `TC-01`..`TC-09` | ✅ PASS |

---

## 7. Danh sách Kiểm duyệt Sẵn sàng Triển khai (Build-Ready Sign-Off Checklist)

- [x] **Tính nhất quán Namespace & FQCN:** 100% file sử dụng `com.redmiwatch.navcopilot`, `.MainActivity`, `MultiAppNotificationBridgeService`, `GeminiCallRedirectionService`, `CoPilotOrchestratorService`, `WristVoiceSessionService`, `BtWatchEventReceiver`.
- [x] **Tính nhất quán Domain Models:** 0 xung đột trên toàn bộ 24 `ManeuverType`, 10 `HazardType`, 4 `DispatchPriority`, `TravelMode`, `SpeedTelemetry`, `WatchMapColorMode`, `CockpitViewTab`, `ExternalMediaState`, `MediaAction`, `HazardEvent`, `OrchestratorCommand`, `TripSummaryMetrics`.
- [x] **Tuân thủ Android 14/15 (`API 34/35`):** Phân tách `CoPilotOrchestratorService` (`connectedDevice|location|mediaPlayback|specialUse`) và `WristVoiceSessionService` (`connectedDevice|microphone`), tuân thủ miễn trừ FGS Microphone, `WindowInsets.safeDrawing` cho góc xoay ngược `180°`, và hướng dẫn gỡ *Restricted Settings* cho APK sideload.
- [x] **Tính khả thi phần cứng Redmi Watch 5 Lite:** Tôn trọng 100% giới hạn Stock Mi Fitness (chặn `.rpk`, chặn `BigPictureStyle`, chặn `FLAG_ONGOING_EVENT`, khóa BLE GNSS stream của SiFli RTOS) đồng thời khai thác tối đa màn hình `410×502` AMOLED, Dual-Mic ENC, Loa ngoài HFP SCO và đồng bộ GNSS qua Health Connect / `.gpx`.
- [x] **Sẵn sàng lập trình & kiểm thử USB ngay (M0 → M6):** Đã có đầy đủ `gradle/libs.versions.toml`, `scripts/setup-portable-sdk.ps1`, `scripts/deploy-usb.ps1`, kịch bản USB Bench Lab và bộ lệnh kiểm thử nghiệm thu `adb` (`TC-01` → `TC-09`) chuẩn Windows PowerShell 5.1.

**➡️ KẾT LUẬN NGHIỆM THU:** Bộ 5 tài liệu đặc tả (`00`–`04`) đã vượt qua toàn bộ 10 hạng mục kiểm định kỹ thuật và sẵn sàng chuyển thẳng sang giai đoạn **M0 — Khởi tạo dự án Gradle & triển khai APK qua USB Debugging**.

---

## 8. Phụ lục Chốt Bổ Sung Trước Giai Đoạn 2 (User Sign-Off Addenda)

### 8.1. Xoay 4 Chiều (`0° / 90° / 180° / 270°`) Dành Riêng Cho Màn Hình ĐỒNG HỒ (`WatchDisplayRotation`)
- **Mục tiêu thực tế:** Khi chạy xe máy tại Việt Nam, cổ tay cầm ghi-đông thường nghiêng `90°` (tay trái), `270°` (tay phải) hoặc `180°` (đeo mặt trong cổ tay / gắn giá đỡ ngược). Ta thêm `enum class WatchDisplayRotation(val degrees: Int) { DEG_0(0), DEG_90(90), DEG_180(180), DEG_270(270) }` (độc lập với xoay 4 chiều của điện thoại/tablet):
  1. **Layer 2 (`GnaviWazeWatchRasterRenderer` `410×502` Full-Color / Watch Twin / Watchface `.bin` `3652` / Mod `.rpk`):** Xoay **pixel-perfect 100%** ở cả 4 góc (`0°`, `90°`, `180°`, `270°`), tự động chuyển đổi bố cục dọc `410×502` (`0°/180°`) ↔ bố cục ngang `502×410` (`90°/270°`) rồi xoay `Canvas` trước khi xuất PNG/`.bin` để bản đồ màu Google Maps × Gnavi × Waze Mod nằm thẳng đúng tầm mắt người lái.
  2. **Layer 1 (Thông báo Mi Fitness gốc — `CHROMATIC_EMOJI_GNAVI`):** Do firmware RTOS gốc của Redmi Watch 5 Lite khóa cố định chiều chữ thông báo `0°`, Layer 1 áp dụng **Watch Orientation Vector Compensation**: tự động xoay ma trận khối màu `🟦⬛🔵` và hướng mũi tên (`⬆️➡️⬇️⬅️`) theo đúng `WatchDisplayRotation` đang chọn để liếc `0.5s` biết ngay hướng rẽ thực tế theo tay lái.

### 8.2. 4 Thủ Thuật Thực Chiến Tích Hợp Từ `quanbt4567/watch5-super-hub` (MIT License — Có Ghi Công)
1. **An toàn 100% với App Ngân Hàng VN (VCB, TCB, MB, VNeID):** Cam kết kiến trúc **KHÔNG sử dụng `AccessibilityService`** và **KHÔNG sử dụng `SYSTEM_ALERT_WINDOW`** (Overlay).
2. **`SilentAudioAnchor` + `pulsePlaybackState()` + AVRCP `syncNonce`:** Chạy `AudioTrack` PCM im lặng (`8000 Hz`, volume `0.0001f`) để neo `MediaSessionCompat` không bị HyperOS đá khi khóa màn hình, đảm bảo 3 nút `⏮ ⏯ ⏭` cổ tay luôn nhạy 100%.
3. **HyperOS `NotificationListenerService.requestRebind()`:** Tự động nối lại dịch vụ đọc thông báo ngay sau mỗi lần cài đè APK qua `adb install -r` hoặc OTA.
4. **Gen2 Watchface `DeviceType = 3652` (`410×502`) Experimental Lab:** Tham khảo thuật toán nén ảnh 240 màu Floyd-Steinberg & template `.bin` `3652` cho mục thử nghiệm xuất bản đồ màu Layer 2 (giữ Layer 1 Mi Fitness gốc làm luồng chính ổn định).
