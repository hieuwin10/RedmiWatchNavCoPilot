# 03 — BẢN ĐỒ CHIẾN THUẬT TRÊN ĐỒNG HỒ & TRỢ LÝ GIỌNG NÓI GEMINI CỔ TAY
**Dự án:** `RedmiWatchNavCoPilot`  
**Phân hệ đảm nhiệm:** `:watch-render` (Dual-Layer Watch Map Engine) & `:voice` (`WristVoiceBridge`, `SmartTtsMixer`, Wrist Triggers)  
**Thiết bị mục tiêu:** **Redmi Watch 5 Lite** (SiFli HyperOS RTOS, AMOLED 1.96" `410×502`, Bluetooth 5.3 BLE + Classic HFP Dual-Mic ENC & Loa ngoài)  
**Nền tảng Android:** Kotlin + Jetpack Compose + Coroutines/Flow (`minSdk = 29`, `targetSdk = 35` — Android 10 đến Android 15)

---

## 1. Tổng quan Kiến trúc & Đặc tả Ràng buộc Phần cứng Redmi Watch 5 Lite

### 1.1. Giải phẫu Năng lực & Giới hạn của Redmi Watch 5 Lite (Stock Firmware)

Để thiết kế trải nghiệm dẫn đường và trợ lý AI thực chiến khi lái xe máy/ô tô tại Việt Nam mà **không yêu cầu root máy hay cài firmware mod**, kiến trúc tận dụng tối đa từng kênh phần cứng có thật trên **Redmi Watch 5 Lite**:

| Thành phần Phần cứng / Firmware | Thông số Kỹ thuật Thực tế | Ràng buộc trên Stock Mi Fitness (`com.xiaomi.wearable`) | Giải pháp Kiến trúc trong `RedmiWatchNavCoPilot` |
| :--- | :--- | :--- | :--- |
| **Màn hình hiển thị** | 1.96" AMOLED, độ phân giải **`410 × 502` px**, 332 PPI, độ sáng 600 nits, góc bo `R = 48px` | Không hỗ trợ `Notification.BigPictureStyle`, bỏ qua `RemoteViews` và bitmap đính kèm trong thông báo BLE | **Dual-Layer Architecture:**<br>• **Layer 1 (Stock 100%):** Tactical Unicode/ASCII Mini-Map 5–8 dòng căn chỉnh theo đơn vị độ rộng glyph (`vpx`) + Bộ hiệu chuẩn chống lỗi ô vuông `□` (tofu).<br>• **Layer 2 (Advanced Lab):** Offscreen `Canvas` `410×502` PNG + `WatchTransportAdapter` mở rộng. |
| **Bộ xử lý & Hệ điều hành** | MCU SiFli SF32LB5xx chạy **Xiaomi HyperOS RTOS** | Chặn sideload ứng dụng `.rpk` bên thứ ba trên bản Quốc tế/Chính hãng; chặn thông báo có cờ `FLAG_ONGOING_EVENT` | **Mi Fitness Notification Repost Trick:** Tách biệt thông báo `ForegroundService` trên điện thoại khỏi thông báo đẩy xuống đồng hồ (`setOngoing(false)`), dùng kỹ thuật **Cancel-Before-Post** & **Zero-Width Nonce (`\u200B`)** giữ khay thông báo luôn sạch chỉ 1 thẻ duy nhất, độ trễ `< 0.2s`. |
| **Âm thanh Bluetooth** | **Bluetooth 5.3 Classic (HFP 1.7 / HSP)** tích hợp **Dual-Mic ENC** (khử ồn môi trường 2 mic) + **Loa ngoài** | Chỉ mở kênh âm thanh thoại khi điện thoại kích hoạt luồng giao tiếp `SCO` (`TYPE_BLUETOOTH_SCO`) | **`WristVoiceBridge`:** Định tuyến trực tiếp `AudioManager.setCommunicationDevice(watchScoDevice)` (API 31+) / `startBluetoothSco()` (API 29–30) thu giọng người lái từ Mic đồng hồ -> Gemini -> phát TTS tiếng Việt ra Loa đồng hồ -> **ngắt SCO tức thì (`0ms`)** để bảo toàn pin. |
| **Điều khiển Cử chỉ / Nút bấm trên cổ tay** | Trình điều khiển Nhạc (AVRCP / BLE Media) & Danh bạ Yêu thích (10 số gọi nhanh HFP `ATD`) | Không có bàn phím ảo hay nút phần cứng mở trợ lý giọng nói bên thứ ba | **Bộ đôi Zero-Phone-Touch Triggers:**<br>1. **`MediaSessionCompat` Bridge:** Đẩy HUD lên màn Nhạc, nhấn `⏭️` mở Mic Gemini, nhấn `⏮️` đọc lại đường.<br>2. **`CallRedirectionService` Interceptor:** Bấm gọi số yêu thích `"🤖 Gemini"` (`*999`/`0000`) -> chặn cuộc gọi ở **`0ms`** trước khi đổ chuông nhà mạng -> bật phiên thoại Gemini cổ tay. |

---

### 1.2. Sơ đồ Kiến trúc Kết nối Liên Phân hệ (`:watch-render` & `:voice`)

```mermaid
flowchart TD
    subgraph CoreAndFusion["Phân hệ :core & :fusion (Specs 01 & 02)"]
        GK["WatchConnectionGatekeeper\n(Chỉ chạy khi Redmi Watch 5 Lite kết nối BT)"]
        FUS["NavFusionArbitrator\n(Milestones 500m->200m->50m + PREEMPT_IMMEDIATE)"]
        GPS["SpeedometerEngine\n(km/h + Cảnh báo quá tốc độ)"]
    end

    subgraph WatchRender["Phân hệ :watch-render (Phần A)"]
        CAL["Glyph & Line-Wrap Calibrator\n(WatchFontProfile + Tofu Guard)"]
        L1["Layer 1: TacticalUnicodeMapRenderer\n(5-8 dòng, Làn đường, Vector, Waze Banner)"]
        DISP["MiFitnessNotificationDispatcher\n(Non-Ongoing + Cancel-Before-Post + Nonce)"]
        L2["Layer 2: WatchRasterMapRenderer\n(Offscreen Canvas 410x502 AMOLED PNG)"]
        ADP["WatchTransportAdapter\n(StockText | PhotoSync | ModRpk | Gadgetbridge | Vela/WearOS)"]
    end

    subgraph WristVoice["Phân hệ :voice (Phần B)"]
        MS["WatchMediaSessionBridge\n(HUD trên màn Nhạc + Phím ⏭️ / ⏮️)"]
        CR["GeminiCallRedirectionService\n(Danh bạ '🤖 Gemini' *999 -> 0ms cancelCall)"]
        WVB["WristVoiceBridge\n(Phiên thoại Gemini + Ngữ cảnh chuyến đi)"]
        SCO["BluetoothScoAudioController\n(setCommunicationDevice / HFP SCO + Watchdog)"]
        TTS["SmartTtsMixer\n(Tiếng Việt + AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)"]
    end

    subgraph WatchHW["Redmi Watch 5 Lite (Cổ tay người lái)"]
        WSCR["Màn hình AMOLED 1.96'' 410x502\n(Thẻ thông báo & Màn điều khiển Nhạc)"]
        WMIC["Dual-Mic ENC + Loa ngoài tích hợp\n(Đàm thoại rảnh tay HFP SCO)"]
    end

    GK -->|Cho phép hoạt động| DISP
    GK -->|Cho phép hoạt động| WVB
    FUS -->|TacticalWatchFrame| L1
    FUS -->|TacticalWatchFrame| L2
    FUS -->|TacticalWatchFrame| MS
    FUS -->|Sự kiện đọc giọng nói| TTS
    GPS -->|Tốc độ & Overspeed| L1
    GPS -->|Tốc độ & Overspeed| L2

    CAL --> L1
    L1 --> DISP
    L2 --> ADP
    DISP -->|BLE Mi Fitness <0.2s| WSCR
    ADP -->|BLE / File Sync| WSCR

    MS -->|Nhấn ⏭️ NEXT| WVB
    MS -->|Nhấn ⏮️ PREV| TTS
    MS -->|Metadata Title/Artist| WSCR
    CR -->|Quay số *999 / 0000| WVB

    WVB <--> SCO
    WVB -->|Gemini Answer Card| L1
    WVB -->|Phản hồi giọng nói| TTS
    SCO <-->|Thu âm & Phát loa HFP| WMIC
    TTS -->|Qua SCO hoặc Tai nghe/Loa máy| SCO
```

---

### 1.3. Hợp đồng Dữ liệu Dùng chung (Shared Kotlin Domain Contracts)

Các model dưới đây thuộc gói chuẩn `com.redmiwatch.navcopilot.core.model` (đồng bộ 100% giữa `01-SYSTEM-ARCHITECTURE-AND-POWER.md`, `02-MULTI-APP-BRIDGE-AND-CO-PILOT.md`, `03-WATCH-TACTICAL-MAP-AND-WRIST-GEMINI.md` và `04-PHONE-TABLET-HUD-AND-USB-TEST-LAB.md`):

```kotlin
package com.redmiwatch.navcopilot.core.model

/** Chế độ phương tiện cho Google Maps Zero-API Intent ('l' = Xe máy 2 bánh tại Việt Nam) */
enum class TravelMode(val gmapsCode: String, val displayNameVi: String) {
    TWO_WHEELER("l", "Xe máy"),
    CAR("d", "Ô tô"),
    WALK("w", "Đi bộ"),
    BICYCLE("b", "Xe đạp")
}

/** Phân loại 24 thao tác rẽ chuẩn hóa dùng chung toàn hệ thống (01-04) */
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

/** Phân loại 10 cảnh báo nguy hiểm giao thông & tốc độ (Waze / Waze Mod / Speedometer) */
enum class HazardType {
    SPEED_CAMERA,           // 📸 Camera bắn tốc độ cố định / Phạt nguội
    RED_LIGHT_CAMERA,       // 🚦 Camera phạt nguội vượt đèn đỏ
    POLICE_TRAP,            // 🚓 Cảnh sát giao thông / Chốt bắn tốc độ
    OVERSPEED_LIMIT,        // 🚨 Vượt quá ngưỡng tốc độ giới hạn
    ACCIDENT,               // 💥 Tai nạn phía trước
    POTHOLE_ROAD_HAZARD,    // ⚠️ Ổ gà / Công trường / Vật cản
    STOPPED_VEHICLE,        // 🚙 Xe dừng đỗ nguy hiểm bên lề
    HEAVY_TRAFFIC,          // 🚗 Kẹt xe nghiêm trọng
    RAILROAD_OR_TOLL,       // 🚧 Đường sắt cắt ngang / Trạm thu phí
    UNKNOWN_HAZARD
}

/** Cấp độ ưu tiên điều phối xuống Redmi Watch 5 Lite & SmartTtsMixer */
enum class DispatchPriority {
    PREEMPT_IMMEDIATE,      // Chiếm quyền tức thì: Phạt nguội Waze, Quá tốc độ, Gemini, Rẽ ngay <=50m
    MILESTONE_NORMAL,       // Cột mốc chuẩn: New Maneuver -> 500m -> 200m -> 50m -> Arrived
    ADVISORY_LOW,           // Khuyến nghị nhẹ (kẹt xe xa, cập nhật phụ không cần rung gắt)
    SILENT_HUD_ONLY         // Chỉ cập nhật HUD điện thoại & MediaSession màn Nhạc, KHÔNG rung Mi Fitness
}

/** Telemetry tốc độ thực tế thống nhất từ PhoneGpsSpeedometerEngine (Spec 01 & 02) */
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

/** Chế độ màu hiển thị Mini-Map trên Redmi Watch 5 Lite (Gnavi × Waze Mod) */
enum class WatchMapColorMode {
    /** 100% Stock Mi Fitness (<0.2s): Emoji màu sống động theo phân tầng Gnavi × Waze Mod */
    CHROMATIC_EMOJI_GNAVI,
    /** Tối giản đơn sắc độ tương phản cao */
    MONO_TACTICAL_ASCII,
    /** Lớp Lab 410×502 Raster Full-Color (Watch Twin Preview / Photo-Sync / Mod .rpk / Vela) */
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

/** Alias đồng bộ với :core:model.HazardAlert (Spec 02) */
typealias HazardEvent = HazardAlert

/** Lệnh điều phối trung tâm qua CrossAppOrchestrationBus (Android Auto Coolwalk) */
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
    val remainingDistanceLabel: String,   // VD: "15 km", "1,8 km"
    val etaClockText: String,             // VD: "16:22"
    val baselineDistanceMeters: Int?,
    val progressRatio: Float,             // 0.0f..1.0f cho thanh tiến trình xanh/cyan
    val updatedAtMs: Long = System.currentTimeMillis()
)

/** Hướng dẫn làn đường tại giao lộ */
data class LaneSlot(
    val direction: ManeuverType,
    val isRecommended: Boolean
)

data class WazeHazardBanner(
    val type: HazardType,
    val titleVi: String,         // VD: "PHẠT NGUỘI", "CẢNH SÁT"
    val distanceMeters: Int,     // VD: 300
    val speedLimitKmh: Int?      // VD: 50 (nếu camera có giới hạn tốc độ)
)

/** Loại kịch bản thẻ hiển thị trên màn hình 410x502 */
enum class WatchCardScenario {
    STANDARD_MANEUVER,
    ROUNDABOUT,
    HIGHWAY_FORK,
    WAZE_HAZARD_PREEMPT,
    OVERSPEED_WARNING,
    GEMINI_ANSWER,
    ARRIVAL
}

/** Gói trạng thái hiển thị chuẩn hóa cho :watch-render và :voice */
data class TacticalNavSnapshot(
    val timestampMs: Long,
    val scenario: WatchCardScenario,
    val priority: DispatchPriority,
    val shouldVibrate: Boolean = true,
    val isSilentRestore: Boolean = false,
    val maneuver: ManeuverType,
    val distanceToTurnMeters: Int,
    val milestoneReferenceMeters: Int = 500, // Mốc quy chiếu thanh tiến trình
    val primaryStreetName: String,           // VD: "Võ Văn Kiệt"
    val exitOrBranchHint: String? = null,    // VD: "Lối ra 2 • Hướng Quận 1"
    val lanes: List<LaneSlot> = emptyList(),
    val currentSpeedKmh: Int = 0,
    val speedLimitKmh: Int? = null,
    val etaText: String = "--:--",           // VD: "16:22"
    val remainingMinutesLabel: String = "-- ph",   // Cột 1 đáy kiểu Gnavi: "32 ph"
    val remainingDistanceLabel: String = "-- km",  // Cột 2 đáy kiểu Gnavi: "15 km"
    val routeProgressRatio: Float = 0.25f,         // Thanh tiến trình xanh/cyan đáy (0f..1f)
    val gpsTimeText: String = "15:49",             // Pill trạng thái đỉnh "🟢 15:49 GPS"
    val activeTab: CockpitViewTab = CockpitViewTab.MAP_GNAVI_WAZE,
    val colorMode: WatchMapColorMode = WatchMapColorMode.CHROMATIC_EMOJI_GNAVI,
    val wazeHazard: WazeHazardBanner? = null,
    val geminiCard: GeminiWatchCardPayload? = null
)

/** Dữ liệu thẻ trả lời từ Trợ lý Gemini */
data class GeminiWatchCardPayload(
    val sessionId: String,
    val pageIndex: Int,          // 1-based (VD: trang 1)
    val totalPages: Int,         // Tổng số trang (VD: 2)
    val promptSummary: String,   // VD: "Cây xăng gần nhất?"
    val cleanAnswerText: String, // Đã lọc sạch Markdown
    val extractedPoiName: String? = null,
    val extractedPoiDistance: String? = null,
    val spokenReplyVi: String    // Câu trả lời ngắn gọn để đọc TTS ra loa đồng hồ
)
```

#### Bộ chuyển đổi & Tiêu thụ Sự kiện Hợp nhất từ Spec `02` (`WatchOutputEvent` -> `TacticalNavSnapshot`)

Phân hệ `:watch-render` đăng ký `WatchOutputEventConsumer` lắng nghe trực tiếp dòng sự kiện `DualNavFusionEngine.watchEvents: SharedFlow<WatchOutputEvent>` từ `02-MULTI-APP-BRIDGE-AND-CO-PILOT.md`, bảo đảm xử lý trọn vẹn cờ `shouldVibrate == false` và `isSilentRestore == true` (khôi phục thẻ dẫn đường sau khi cảnh báo phạt nguội Waze hết hiệu lực mà **không làm đồng hồ rung lại**):

```kotlin
package com.redmiwatch.navcopilot.watchrender.consumer

import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.*
import com.redmiwatch.navcopilot.voice.WristVoiceBridge
import com.redmiwatch.navcopilot.voice.trigger.WatchMediaSessionBridge
import com.redmiwatch.navcopilot.voice.tts.SmartTtsMixer
import com.redmiwatch.navcopilot.voice.tts.TtsPriority
import com.redmiwatch.navcopilot.watchrender.layer1.ChromaticGnaviNotificationRenderer
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WatchOutputEventConsumer @Inject constructor(
    private val gatekeeper: WatchConnectionGatekeeper,
    private val renderer: ChromaticGnaviNotificationRenderer,
    private val dispatcher: MiFitnessNotificationDispatcher,
    private val mediaSessionBridge: WatchMediaSessionBridge,
    private val wristVoiceBridge: WristVoiceBridge,
    private val ttsMixer: SmartTtsMixer
) {
    /** Ánh xạ chuẩn 1-1 từ WatchOutputEvent (Spec 02) sang TacticalNavSnapshot (Spec 03) */
    fun mapToSnapshot(event: WatchOutputEvent): TacticalNavSnapshot {
        val nav = event.navFrame
        val maneuver = nav?.maneuver ?: ManeuverType.STRAIGHT
        val scenario = when (event.kind) {
            WatchEventKind.HAZARD_PREEMPT -> WatchCardScenario.WAZE_HAZARD_PREEMPT
            WatchEventKind.OVERSPEED_WARNING -> WatchCardScenario.OVERSPEED_WARNING
            WatchEventKind.GEMINI_CARD -> WatchCardScenario.GEMINI_ANSWER
            WatchEventKind.ARRIVED_SUMMARY -> WatchCardScenario.ARRIVAL
            WatchEventKind.TURN_GUIDANCE, WatchEventKind.SESSION_CLEARED -> when (maneuver) {
                ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
                ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
                ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> WatchCardScenario.ROUNDABOUT
                ManeuverType.FORK_LEFT, ManeuverType.FORK_RIGHT,
                ManeuverType.RAMP_LEFT, ManeuverType.RAMP_RIGHT,
                ManeuverType.MERGE_LEFT, ManeuverType.MERGE_RIGHT -> WatchCardScenario.HIGHWAY_FORK
                ManeuverType.DESTINATION_ARRIVED -> WatchCardScenario.ARRIVAL
                else -> WatchCardScenario.STANDARD_MANEUVER
            }
        }

        val mappedLanes = nav?.laneGuidance?.map { hint ->
            LaneSlot(
                direction = hint.allowedDirections.firstOrNull() ?: ManeuverType.STRAIGHT,
                isRecommended = hint.isRecommended
            )
        }.orEmpty()

        val mappedHazard = event.hazardAlert?.let { hz ->
            WazeHazardBanner(
                type = hz.type,
                titleVi = hz.shortTitleVi,
                distanceMeters = hz.distanceMeters ?: 0,
                speedLimitKmh = hz.speedLimitKmh
            )
        }

        val mappedGemini = event.geminiCard?.let { gc ->
            val firstPoi = gc.destinations.firstOrNull()
            GeminiWatchCardPayload(
                sessionId = gc.sessionId,
                pageIndex = gc.pageIndex,
                totalPages = gc.totalPages,
                promptSummary = gc.headerTitle,
                cleanAnswerText = gc.bodyLines.joinToString(" "),
                extractedPoiName = firstPoi?.displayName,
                extractedPoiDistance = firstPoi?.fullAddress,
                spokenReplyVi = gc.fullSanitizedText
            )
        }

        val effectiveLimit = event.overspeedAlert?.limitKmh
            ?: event.hazardAlert?.speedLimitKmh
            ?: nav?.speedLimitKmh
            ?: event.effectiveLimitKmh.takeIf { it > 0 }

        val remMinLabel = nav?.remainingMinutes?.let { "$it ph" } ?: "-- ph"
        val remDistLabel = nav?.remainingDistanceMeters?.let { m ->
            if (m >= 1000) "${m / 1000} km" else "$m m"
        } ?: "-- km"

        return TacticalNavSnapshot(
            timestampMs = event.timestampMs,
            scenario = scenario,
            priority = event.priority,
            shouldVibrate = event.shouldVibrate,
            isSilentRestore = event.isSilentRestore,
            maneuver = maneuver,
            distanceToTurnMeters = nav?.distanceMeters ?: 0,
            primaryStreetName = nav?.streetName?.ifBlank { "Đang định tuyến" } ?: "Đang dẫn đường",
            lanes = mappedLanes,
            currentSpeedKmh = event.overspeedAlert?.currentKmh ?: event.speedKmh,
            speedLimitKmh = effectiveLimit,
            etaText = nav?.etaClockText ?: "--:--",
            remainingMinutesLabel = remMinLabel,
            remainingDistanceLabel = remDistLabel,
            wazeHazard = mappedHazard,
            geminiCard = mappedGemini
        )
    }

    /** Xử lý toàn diện sự kiện đầu ra từ bộ hợp nhất DualNavFusionEngine (Spec 02) */
    suspend fun onWatchOutputEvent(event: WatchOutputEvent) {
        if (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value) return

        if (event.kind == WatchEventKind.SESSION_CLEARED) {
            dispatcher.clearAllWatchCards()
            return
        }

        val snapshot = mapToSnapshot(event)
        wristVoiceBridge.latestNavSnapshot = snapshot

        // 1. Luôn cập nhật mượt mà HUD trên màn hình Nhạc của đồng hồ (0 rung, 0 tốn pin BLE)
        mediaSessionBridge.updateWatchMusicHud(snapshot)

        // 2. Nếu chỉ cập nhật HUD ngầm -> dừng tại đây, không đẩy thông báo Mi Fitness
        if (event.priority == DispatchPriority.SILENT_HUD_ONLY) return

        // 3. Render & Đẩy thẻ xuống đồng hồ (tôn trọng cờ shouldVibrate & isSilentRestore)
        val card = renderer.render(snapshot, wristVoiceBridge.activeFontProfile)
        dispatcher.dispatchToWatch(
            card = card,
            shouldVibrate = event.shouldVibrate,
            isSilentRestore = event.isSilentRestore
        )

        // 4. Phát giọng nói TTS tiếng Việt có Audio Ducking nếu kèm kịch bản thoại
        event.ttsScriptVi?.takeIf { it.isNotBlank() && !event.isSilentRestore }?.let { script ->
            val ttsPrio = if (event.priority == DispatchPriority.PREEMPT_IMMEDIATE) {
                TtsPriority.CRITICAL_PREEMPT
            } else {
                TtsPriority.NAV_MILESTONE
            }
            ttsMixer.speakViAndAwait(script, ttsPrio, routeToWatchScoSpeaker = false)
        }
    }
}
```

---

## 2. PHẦN A — Kiến trúc Bản đồ Kép trên Đồng hồ (Dual-Layer "Map on Watch")

---

### 2.1. Layer 1 (100% Stock Mi Fitness, Độ trễ `< 0.2s`): Tactical Unicode/ASCII Mini-Map Engine

#### 2.1.1. Hiệu chuẩn Font Metrics trên Màn hình AMOLED `410 × 502` của Redmi Watch 5 Lite

Trên firmware **SiFli HyperOS RTOS**, khung chi tiết thông báo (Notification Popup & Drawer Card) của Redmi Watch 5 Lite được bố trí như sau:

* **Tổng kích thước vật lý:** `410 × 502 px` (góc bo tròn `R = 48 px`).
* **Vùng Header (`0..108 px`):** Icon ứng dụng + Tên ứng dụng + Thời gian + Dòng `EXTRA_TITLE` (in đậm, cỡ chữ `28px` MiSans, chứa tối đa **~18–20 ký tự chuẩn** trước khi bị cắt `...` hoặc xuống dòng).
* **Vùng Body (`108..478 px`):** Hiển thị `EXTRA_BIG_TEXT` (cỡ chữ `24px` MiSans Regular, chiều cao dòng `~34px`, lề trái/phải mỗi bên `31px` -> **bề ngang khả dụng thực tế `W_safe = 348 vpx`**).
* **Ngân sách dòng tối ưu không cần cuộn tay:** **6 đến 8 dòng** (`6 × 34px = 204px` đến `8 × 34px = 272px` — nằm gọn 100% trong tầm mắt trên màn 1.96" ngay khi lật cổ tay mà người lái xe không phải chạm tay cuộn màn hình!).
* **Đặc tính độ rộng ký tự (Proportional Font Metrics):**
  * Chữ cái/số Latin (`A-Z`, `0-9`, tiếng Việt có dấu): trung bình `14–16 vpx`. Một dòng chứa an toàn **`21–23` ký tự Latin**.
  * Ký tự vẽ khung & khối (`┃`, `━`, `┏`, `┓`, `▓`, `░`, `│`, `─`): rộng cố định `18–20 vpx` -> tối đa **`17–19` ký tự khối/dòng**.
  * Emoji màu chuẩn Unicode (`⬅️`, `⬆️`, `↗️`, `🚨`, `📸`, `🚓`, `⚡`, `🤖`): bitmap vuông `26–28 vpx` -> tối đa **`11–12` emoji/dòng**.
  * Khoảng trắng căn lề trong sơ đồ giao lộ: dùng `Figure Space` (`\u2007`, rộng bằng chữ số `0` ~ `15 vpx`) hoặc `Braille Pattern Blank` (`\u2800`, không bị Mi Fitness trim khoảng trắng đầu dòng!) kết hợp profile hiệu chuẩn thực tế.

#### 2.1.2. Quy tắc Viết tắt Tên Đường Việt Nam Thông minh (`VnStreetAbbreviator`)

Để tên đường dài tại Việt Nam luôn nằm gọn trên 1 dòng thẻ đồng hồ (`<= 22 ký tự` / `348 vpx`) mà vẫn đọc hiểu tức thì trong 0.5 giây liếc mắt:

| Cụm từ gốc từ Google Maps / Waze | Dạng rút gọn Chiến thuật | Ví dụ Thực tế (`<= 22 ký tự`) |
| :--- | :--- | :--- |
| `Đường Nguyễn Thị Minh Khai` | `Ng.Thị Minh Khai` | `➡️ Ng.Thị Minh Khai` |
| `Đại lộ Võ Văn Kiệt` | `ĐL Võ Văn Kiệt` | `⬆️ ĐL Võ Văn Kiệt` |
| `Quốc lộ 1A` / `Quốc lộ 51` | `QL1A` / `QL51` | `↗️ QL51 (Đi Vũng Tàu)` |
| `Cao tốc Thành phố Hồ Chí Minh - Long Thành - Dầu Giây` | `CT HCM - Long Thành` | `↗️ CT HCM-Long Thành` |
| `Vòng xoay Dân Chủ` / `Ngã sáu Phù Đổng` | `VX Dân Chủ` / `N6 Phù Đổng` | `🔄 VX Dân Chủ (Ra 2)` |
| `Phạm Văn Đồng` / `Điện Biên Phủ` | `Phạm Văn Đồng` / `Điện Biên Phủ` | `⬅️ Điện Biên Phủ` |

---

#### 2.1.3. Bộ 6 Mockup Thẻ Chiến thuật Thực tế trên Khung Màn hình `410 × 502`

Dưới đây là **6 kịch bản hiển thị chuẩn xác từng dòng** trên màn hình AMOLED `410 × 502` của **Redmi Watch 5 Lite** (gồm 1 dòng `EXTRA_TITLE` in đậm + 6–8 dòng `EXTRA_BIG_TEXT`):

##### Kịch bản 1: Ngã tư Rẽ trái 90° (90° Intersection Turn + Lane Guidance)
```text
      ╭──────────────────────────────╮
     ╱   🧭 NavCoPilot        15:16   ╲   [Header hệ thống HyperOS RTOS]
    │  ⬅️ RẼ TRÁI • 150m               │  [EXTRA_TITLE - Bold 28px]
    │  ──────────────────────────────  │
    │   làn: [⬅️│⬆️│▫️]                 │  [Dòng 1: Khuyến nghị làn trái]
    │  ⠀   ┼───┼                       │  [Dòng 2: Nhánh đối diện ngã tư]
    │  ⠀ ◀━━━┓ │                       │  [Dòng 3: Vector bẻ góc trái 90°]
    │  ⠀     ┃ │                       │  [Dòng 4: Trục đường xe đang tới]
    │  ▓▓▓▓░░ 150m                     │  [Dòng 5: Tiến trình đếm ngược]
    │  ⚡48 km/h • 🕒15:20              │  [Dòng 6: Tốc độ GPS & ETA]
    │  📍 Ng.Thị Minh Khai             │  [Dòng 7: Tên đường rẽ vào]
     ╲                                ╱
      ╰──────────────────────────────╯
            [410 × 502 AMOLED]
```

##### Kịch bản 2: Vòng xuyến / Bùng binh (Roundabout — Lối ra số 2)
```text
      ╭──────────────────────────────╮
     ╱   🧭 NavCoPilot        15:18   ╲
    │  🔄 VÒNG XUYẾN • LỐI RA 2        │  [EXTRA_TITLE]
    │  ──────────────────────────────  │
    │   làn: [⬆️│⬆️│▫️]                 │  [Dòng 1: Giữ 2 làn trong vào vòng]
    │  ⠀     ⬆️ (Ra 2)                 │  [Dòng 2: Hướng thoát lối ra 2]
    │  ⠀   ╭───╮                       │  [Dòng 3: Vành khuyên bùng binh]
    │  ⠀  ─┤ ● ├─ (Ra 1)               │  [Dòng 4: Đảo tâm & nhánh phụ]
    │  ⠀   ╰─▲─╯                       │  [Dòng 5: Vị trí xe nhập vòng]
    │  ▓▓▓░░░ 200m                     │  [Dòng 6: Thanh tiến trình 200m]
    │  ⚡35 km/h • 🕒15:22              │  [Dòng 7: Tốc độ GPS & ETA]
    │  📍 VX Dân Chủ -> CMT8           │  [Dòng 8: Tên vòng xuyến & đường ra]
     ╲                                ╱
      ╰──────────────────────────────╯
            [410 × 502 AMOLED]
```

##### Kịch bản 3: Nút giao / Tách nhánh Cao tốc chữ Y (Highway Fork — Giữ bên phải)
```text
      ╭──────────────────────────────╮
     ╱   🧭 NavCoPilot        07:42   ╲
    │  ↗️ TÁCH NHÁNH PHẢI • 450m       │  [EXTRA_TITLE]
    │  ──────────────────────────────  │
    │   làn: [▫️│▫️│↗️]                 │  [Dòng 1: Bắt buộc chuyển làn phải]
    │  ⠀   ╲     ╱↗️                   │  [Dòng 2: Nhánh phải được tô đậm]
    │  ⠀    ╲   ╱━━                    │  [Dòng 3: Hình học tách nhánh chữ Y]
    │  ⠀     ╲ ┃                       │  [Dòng 4: Trục chính nhập nút giao]
    │  ⠀      ┃┃                       │  [Dòng 5: Hướng xe tiếp cận]
    │  ▓▓░░░░ 450m                     │  [Dòng 6: Tiến trình 450m]
    │  ⚡76/80 km/h • 🕒08:15           │  [Dòng 7: Tốc độ / Giới hạn & ETA]
    │  📍 Lối ra CT Long Thành         │  [Dòng 8: Nhãn lối ra cao tốc]
     ╲                                ╱
      ╰──────────────────────────────╯
            [410 × 502 AMOLED]
```

##### Kịch bản 4: Dual-Nav Waze Speedcam Preempt (Google Maps + Waze Mod Phạt Nguội)
```text
      ╭──────────────────────────────╮
     ╱   🧭 NavCoPilot        15:25   ╲
    │  🚨📸 PHẠT NGUỘI 300m            │  [EXTRA_TITLE - PREEMPT_IMMEDIATE]
    │  ──────────────────────────────  │
    │  ╔══════════════════╗            │  [Dòng 1: Khung cảnh báo khẩn Waze]
    │  ║ 📸 GIỚI HẠN: 50  ║            │  [Dòng 2: Tốc độ tối đa camera]
    │  ╚══════════════════╝            │  [Dòng 3: Đóng khung nổi bật]
    │  ⚡54/50 km/h (GIẢM GA!)          │  [Dòng 4: Cảnh báo vượt nhẹ 4km/h]
    │  ▓▓▓░░░ Cam cách 300m            │  [Dòng 5: Khoảng cách tới camera]
    │  ────────────────────            │  [Dòng 6: Phân tách dẫn đường nền]
    │  ⬆️ Tiếp: 800m -> Rẽ phải        │  [Dòng 7: Giữ mạch dẫn đường GG Maps]
    │  📍 ĐL Võ Văn Kiệt               │  [Dòng 8: Đường hiện tại]
     ╲                                ╱
      ╰──────────────────────────────╯
            [410 × 502 AMOLED]
```

##### Kịch bản 5: Cảnh báo Quá tốc độ (Overspeed Warning Card)
```text
      ╭──────────────────────────────╮
     ╱   🧭 NavCoPilot        15:27   ╲
    │  🚨⚠️ QUÁ TỐC ĐỘ! GIẢM NGAY     │  [EXTRA_TITLE - Rung cảnh báo kép]
    │  ──────────────────────────────  │
    │  ┏━━━━━━━━━━━━━━━━━━┓            │  [Dòng 1: Khung cảnh báo tốc độ]
    │  ┃  ⚡ 68 / 50 km/h  ┃            │  [Dòng 2: Tốc độ thực / Ngưỡng cài]
    │  ┃   VƯỢT +18 km/h  ┃            │  [Dòng 3: Độ lệch vượt ngưỡng]
    │  ┗━━━━━━━━━━━━━━━━━━┛            │  [Dòng 4: Đóng khung]
    │  ██████ HẠ TỐC ĐỘ!               │  [Dòng 5: Thanh cảnh báo đầy 100%]
    │  📍 Xa lộ Hà Nội                 │  [Dòng 6: Tuyến đường hiện hành]
    │  ⬅️ Sắp tới: 350m Rẽ trái        │  [Dòng 7: Nhắc thao tác kế tiếp]
     ╲                                ╱
      ╰──────────────────────────────╯
            [410 × 502 AMOLED]
```

##### Kịch bản 6: Thẻ Trả lời Trợ lý Gemini Cổ tay (Gemini Answer Card + POI Handoff)
```text
      ╭──────────────────────────────╮
     ╱   🧭 NavCoPilot        15:30   ╲
    │  🤖 GEMINI TRẢ LỜI (1/1)         │  [EXTRA_TITLE]
    │  ──────────────────────────────  │
    │  🎙️ "Cây xăng gần nhất?"         │  [Dòng 1: Tóm tắt câu hỏi từ Mic]
    │  Petrolimex Số 12 nằm            │  [Dòng 2: Nội dung đã lọc Markdown]
    │  ngay bên phải hướng đi          │  [Dòng 3: Cắt dòng an toàn <=348vpx]
    │  của bạn, mở cửa 24/7.           │  [Dòng 4: Ngắn gọn khi đang lái xe]
    │  ────────────────────            │  [Dòng 5: Ngăn cách thông tin POI]
    │  📍 Petrolimex CH Số 12          │  [Dòng 6: Thực thể POI trích xuất]
    │  📏 Cách 650m • +2 phút          │  [Dòng 7: Cự ly ước tính]
    │  ⏭️ Nói "Chỉ đường" để đi        │  [Dòng 8: Gợi ý ra lệnh tiếp bằng giọng]
     ╲                                ╱
      ╰──────────────────────────────╯
            [410 × 502 AMOLED]
```

---

#### 2.1.4. Bộ Hiệu chuẩn Ký tự & Chống Tràn Dòng Trong Ứng dụng (`In-App Glyph & Line-Wrap Calibrator`)

Các bản cập nhật firmware HyperOS RTOS khác nhau của Redmi Watch 5 Lite (bản Quốc tế, bản Nội địa Trung, bản Việt Nam) có thể khác nhau nhẹ ở bảng glyph phụ (`Box-Drawing`, `Braille Blank`, `Geometric Shapes`). Để **đảm bảo tuyệt đối 0% ký tự ô vuông lỗi (`□` tofu)** và **0% gãy hình giao lộ do tự động xuống dòng**:

1. **Cơ chế 3 Tầng Glyph Fallback (`GlyphProfile`):**
   * `TIER_1_RICH_UNICODE` (Mặc định cho Redmi Watch 5 Lite Quốc tế/VN): Dùng Box-Drawing nét đậm/mảnh (`┏ ━ ┓ ┃ │ ─ ┼ ╭ ╮ ╰ ╯`), khối tiến trình (`▓ ░ █`), khoảng trắng không bị cắt đầu dòng (`\u2800` Braille Blank), và Emoji hướng chuẩn (`⬅️ ⬆️ ➡️ ↗️ 🔄 🚨 📸`).
   * `TIER_2_COMPAT_BLOCKS`: Thay thế toàn bộ đường cong `╭ ╮` và Braille Blank bằng ký tự khung cơ bản CP437 (`┌ ─ ┐ │ +`) + `Figure Space` (`\u2007`) + mũi tên tam giác (`◀ ▲ ▶`).
   * `TIER_3_PURE_ASCII_SAFE`: Chỉ dùng ký tự ASCII 7-bit (`+ - | / \ # . < ^ >`) + các Emoji phổ thông chắc chắn có trong ROM Mi Fitness (`🚨 ⚠️ 📍`).
2. **Quy trình Hiệu chuẩn Trực quan 30 Giây trong Tab Lab:**
   * Người dùng bấm **"Gửi bộ thẻ kiểm tra Font (4 thẻ)"** trên điện thoại/tablet:
     * *Thẻ Kiểm tra #1:* Kiểm tra `Box-Drawing & Đường cong` (`A:[┏━┓┃] B:[╭─╮│] C:[+--+|]`).
     * *Thẻ Kiểm tra #2:* Kiểm tra `Thanh tiến trình & Khoảng trắng đầu dòng` (`A:[▓▓░░] B:[██▒▒] C:[##..]`).
     * *Thẻ Kiểm tra #3:* Kiểm tra `Làn đường & Mũi tên` (`A:[⬅️│⬆️│▫️] B:[◀|▲|△] C:[<|^|_]`).
     * *Thẻ Kiểm tra #4:* **Thước đo độ rộng tràn dòng (`Width Ruler`)** gồm 3 dòng đánh số cột `123456789012345678901234` và `▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓▓` để người dùng nhập chính xác con số ký tự cuối cùng hiển thị trên cùng 1 dòng (mặc định `348 vpx`).
   * Người dùng chạm tích chọn trên màn hình điện thoại ký tự nào bị hiện ô vuông `□` (nếu có) -> `GlyphFallbackRegistry` tự động khóa ánh xạ thay thế từng ký tự vào `DataStore` (`watch_font_profile.pb`).

##### Triển khai Kotlin: `GlyphFallbackRegistry`, `WatchLineWrapCalculator` & `TacticalUnicodeMapRenderer`

```kotlin
package com.redmiwatch.navcopilot.watchrender.layer1

import com.redmiwatch.navcopilot.core.model.*
import java.text.BreakIterator
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Cấu hình Font & Độ rộng dòng đã hiệu chuẩn cho chiếc Redmi Watch 5 Lite cụ thể */
data class WatchFontProfile(
    val maxLineVirtualPx: Int = 348,
    val maxBodyLines: Int = 8,
    val supportBrailleBlank: Boolean = true,
    val supportHeavyBoxDrawing: Boolean = true,
    val supportRoundCorners: Boolean = true,
    val supportShadeBlocks: Boolean = true,
    val supportArrowEmojis: Boolean = true,
    val blockedCodepoints: Set<Int> = emptySet() // Tập ký tự bị người dùng báo lỗi tofu '□'
)

@Singleton
class GlyphFallbackRegistry @Inject constructor() {

    // Chuỗi fallback từng ký tự từ đẹp nhất -> tương thích cơ bản -> ASCII thuần
    private val fallbackChains: Map<String, List<String>> = mapOf(
        "\u2800" to listOf("\u2800", "\u2007", " ."), // Braille Blank -> Figure Space -> ASCII
        "▓" to listOf("▓", "█", "#"),
        "░" to listOf("░", "▒", "-"),
        "█" to listOf("█", "▓", "#"),
        "┏" to listOf("┏", "┌", "+"),
        "┓" to listOf("┓", "┐", "+"),
        "┗" to listOf("┗", "└", "+"),
        "┛" to listOf("┛", "┘", "+"),
        "━" to listOf("━", "─", "-"),
        "┃" to listOf("┃", "│", "|"),
        "╭" to listOf("╭", "┌", "/"),
        "╮" to listOf("╮", "┐", "\\"),
        "╰" to listOf("╰", "└", "\\"),
        "╯" to listOf("╯", "┘", "/"),
        "─" to listOf("─", "-"),
        "│" to listOf("│", "|"),
        "┼" to listOf("┼", "+"),
        "┤" to listOf("┤", "+"),
        "├─" to listOf("├─", "+-"),
        "⬅️" to listOf("⬅️", "◀", "<-"),
        "➡️" to listOf("➡️", "▶", "->"),
        "⬆️" to listOf("⬆️", "▲", "^"),
        "↗️" to listOf("↗️", "◥", "/^"),
        "↖️" to listOf("↖️", "◤", "^\\"),
        "↩️" to listOf("↩️", "↶", "U<"),
        "🔄" to listOf("🔄", "(@)", "(O)"),
        "▫️" to listOf("▫️", "△", "_")
    )

    fun resolve(token: String, profile: WatchFontProfile): String {
        val chain = fallbackChains[token] ?: return sanitizeCustomString(token, profile)
        for (candidate in chain) {
            if (isCandidateSupported(candidate, profile)) return candidate
        }
        return chain.last()
    }

    private fun isCandidateSupported(candidate: String, profile: WatchFontProfile): Boolean {
        if (candidate == "\u2800" && !profile.supportBrailleBlank) return false
        if (candidate in setOf("┏", "┓", "┗", "┛", "━", "┃") && !profile.supportHeavyBoxDrawing) return false
        if (candidate in setOf("╭", "╮", "╰", "╯") && !profile.supportRoundCorners) return false
        if (candidate in setOf("▓", "░") && !profile.supportShadeBlocks) return false
        if (candidate in setOf("⬅️", "➡️", "⬆️", "↗️", "↖️", "↩️", "▫️") && !profile.supportArrowEmojis) return false
        return candidate.codePoints().noneMatch { it in profile.blockedCodepoints }
    }

    fun sanitizeCustomString(text: String, profile: WatchFontProfile): String {
        if (profile.blockedCodepoints.isEmpty()) return text
        val sb = StringBuilder(text.length)
        val it = BreakIterator.getCharacterInstance(Locale("vi", "VN"))
        it.setText(text)
        var start = it.first()
        var end = it.next()
        while (end != BreakIterator.DONE) {
            val cluster = text.substring(start, end)
            val blocked = cluster.codePoints().anyMatch { cp -> cp in profile.blockedCodepoints }
            sb.append(if (blocked) fallbackChains[cluster]?.lastOrNull() ?: "?" else cluster)
            start = end
            end = it.next()
        }
        return sb.toString()
    }
}

@Singleton
class WatchLineWrapCalculator @Inject constructor() {

    /** Ước lượng độ rộng hiển thị thực tế (Virtual Pixels - vpx) trên font MiSans 24px của SiFli RTOS */
    fun measureVirtualPx(text: String): Int {
        var totalVpx = 0
        val it = BreakIterator.getCharacterInstance(Locale("vi", "VN"))
        it.setText(text)
        var start = it.first()
        var end = it.next()
        while (end != BreakIterator.DONE) {
            val cluster = text.substring(start, end)
            totalVpx += estimateClusterWidthVpx(cluster)
            start = end
            end = it.next()
        }
        return totalVpx
    }

    private fun estimateClusterWidthVpx(cluster: String): Int {
        val firstCp = cluster.codePointAt(0)
        return when {
            // Emoji có Variation Selector-16 hoặc nằm trong vùng Pictographic
            cluster.contains("\uFE0F") || firstCp >= 0x1F300 -> 27
            // Ký tự vẽ khung & khối tiến trình
            firstCp in 0x2500..0x259F -> 19
            // Braille Blank & Figure Space
            firstCp == 0x2800 || firstCp == 0x2007 -> 15
            // Khoảng trắng chuẩn & dấu câu hẹp
            cluster in setOf(" ", ".", ",", ":", ";", "!", "|", "i", "l", "I", "1") -> 8
            // Chữ in hoa rộng
            cluster in setOf("W", "M", "Đ", "Ư", "Ơ") -> 18
            // Chữ Latin / Tiếng Việt trung bình
            else -> 15
        }
    }

    /** Cắt chuỗi an toàn có dấu '…' không bao giờ để đồng hồ tự động xuống dòng làm vỡ khung ASCII */
    fun fitSingleLine(text: String, maxVpx: Int): String {
        if (measureVirtualPx(text) <= maxVpx) return text
        val ellipsis = "…"
        val targetVpx = maxVpx - estimateClusterWidthVpx(ellipsis)
        val sb = StringBuilder()
        var acc = 0
        val it = BreakIterator.getCharacterInstance(Locale("vi", "VN"))
        it.setText(text)
        var start = it.first()
        var end = it.next()
        while (end != BreakIterator.DONE) {
            val cluster = text.substring(start, end)
            val w = estimateClusterWidthVpx(cluster)
            if (acc + w > targetVpx) break
            sb.append(cluster)
            acc += w
            start = end
            end = it.next()
        }
        return sb.append(ellipsis).toString()
    }

    /** Tách đoạn văn tiếng Việt (dùng cho thẻ Gemini) thành các dòng vừa khít màn 410x502 */
    fun wrapParagraph(text: String, maxVpx: Int, maxLines: Int): List<String> {
        val words = text.trim().split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var currentLine = StringBuilder()

        for (word in words) {
            val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
            if (measureVirtualPx(candidate) <= maxVpx) {
                currentLine = StringBuilder(candidate)
            } else {
                if (currentLine.isNotEmpty()) {
                    lines.add(currentLine.toString())
                    if (lines.size == maxLines) {
                        lines[maxLines - 1] = fitSingleLine("$currentLine $word", maxVpx)
                        return lines
                    }
                }
                currentLine = StringBuilder(fitSingleLine(word, maxVpx))
            }
        }
        if (currentLine.isNotEmpty() && lines.size < maxLines) {
            lines.add(currentLine.toString())
        }
        return lines
    }
}

data class RenderedWatchTextCard(
    val title: String,
    val bodyLines: List<String>,
    val scenario: WatchCardScenario,
    val priority: DispatchPriority
) {
    val fullBigText: String get() = bodyLines.joinToString("\n")
}

@Singleton
class TacticalUnicodeMapRenderer @Inject constructor(
    private val glyphs: GlyphFallbackRegistry,
    private val lineCalc: WatchLineWrapCalculator
) {
    fun render(snapshot: TacticalNavSnapshot, profile: WatchFontProfile): RenderedWatchTextCard {
        return when (snapshot.scenario) {
            WatchCardScenario.WAZE_HAZARD_PREEMPT -> renderWazeHazardCard(snapshot, profile)
            WatchCardScenario.OVERSPEED_WARNING -> renderOverspeedCard(snapshot, profile)
            WatchCardScenario.GEMINI_ANSWER -> renderGeminiCard(snapshot, profile)
            else -> renderManeuverCard(snapshot, profile)
        }
    }

    private fun renderManeuverCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val pad = glyphs.resolve("\u2800", p)
        val distLabel = formatDistance(s.distanceToTurnMeters)
        val title = when (s.maneuver) {
            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "${glyphs.resolve("⬅️", p)} RẼ TRÁI • $distLabel"
            ManeuverType.SLIGHT_LEFT -> "${glyphs.resolve("↖️", p)} CHẾCH TRÁI • $distLabel"
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "${glyphs.resolve("➡️", p)} RẼ PHẢI • $distLabel"
            ManeuverType.SLIGHT_RIGHT -> "${glyphs.resolve("↗️", p)} CHẾCH PHẢI • $distLabel"
            ManeuverType.ROUNDABOUT_EXIT_1 -> "${glyphs.resolve("🔄", p)} VÒNG XUYẾN • LỐI RA 1"
            ManeuverType.ROUNDABOUT_EXIT_2 -> "${glyphs.resolve("🔄", p)} VÒNG XUYẾN • LỐI RA 2"
            ManeuverType.ROUNDABOUT_EXIT_3 -> "${glyphs.resolve("🔄", p)} VÒNG XUYẾN • LỐI RA 3"
            ManeuverType.ROUNDABOUT_EXIT_4 -> "${glyphs.resolve("🔄", p)} VÒNG XUYẾN • LỐI RA 4"
            ManeuverType.ROUNDABOUT_EXIT_5 -> "${glyphs.resolve("🔄", p)} VÒNG XUYẾN • LỐI RA 5"
            ManeuverType.ROUNDABOUT_GENERIC -> "${glyphs.resolve("🔄", p)} VÒNG XUYẾN • $distLabel"
            ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT -> "${glyphs.resolve("↗️", p)} TÁCH NHÁNH PHẢI • $distLabel"
            ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT -> "${glyphs.resolve("↖️", p)} TÁCH NHÁNH TRÁI • $distLabel"
            ManeuverType.MERGE_LEFT -> "${glyphs.resolve("↖️", p)} NHẬP LÀN TRÁI • $distLabel"
            ManeuverType.MERGE_RIGHT -> "${glyphs.resolve("↗️", p)} NHẬP LÀN PHẢI • $distLabel"
            ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "${glyphs.resolve("↩️", p)} QUAY ĐẦU • $distLabel"
            ManeuverType.DESTINATION_ARRIVED -> "🏁 ĐÃ ĐẾN ĐÍCH!"
            ManeuverType.REROUTING -> "🔄 ĐANG TÍNH LẠI LỘ TRÌNH…"
            ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> "${glyphs.resolve("⬆️", p)} ĐI THẲNG • $distLabel"
        }

        val lines = mutableListOf<String>()
        // 1. Thanh làn đường (nếu có)
        if (s.lanes.isNotEmpty()) {
            val sep = glyphs.resolve("│", p)
            val laneTokens = s.lanes.joinToString(sep) { slot ->
                if (!slot.isRecommended) glyphs.resolve("▫️", p)
                else when (slot.direction) {
                    ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT -> glyphs.resolve("⬅️", p)
                    ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> glyphs.resolve("➡️", p)
                    ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> glyphs.resolve("↗️", p)
                    ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> glyphs.resolve("↖️", p)
                    else -> glyphs.resolve("⬆️", p)
                }
            }
            lines += "làn: [$laneTokens]"
        }

        // 2. Hình học giao lộ / Vector rẽ (3-4 dòng)
        lines += buildGeometryArt(s.maneuver, pad, p)

        // 3. Thanh tiến trình khoảng cách (6 khối)
        lines += buildProgressBar(s.distanceToTurnMeters, s.milestoneReferenceMeters, p)

        // 4. Tốc độ GPS trực tiếp & ETA
        val speedStr = if (s.speedLimitKmh != null) "${s.currentSpeedKmh}/${s.speedLimitKmh} km/h"
                       else "${s.currentSpeedKmh} km/h"
        lines += "⚡$speedStr • 🕒${s.etaText}"

        // 5. Tên đường đã rút gọn chuẩn Việt Nam
        lines += "📍 ${abbreviateVnStreet(s.primaryStreetName)}"

        val fitted = lines.take(p.maxBodyLines).map { lineCalc.fitSingleLine(it, p.maxLineVirtualPx) }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine(title, 330),
            bodyLines = fitted,
            scenario = s.scenario,
            priority = s.priority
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
                "$pad ◀$hHeavy$hHeavy$hHeavy${glyphs.resolve("┓", p)} $vLight",
                "$pad     $vHeavy $vLight"
            )
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> listOf(
                "$pad   $cross$hLight$hLight$hLight$cross",
                "$pad   $vLight ${glyphs.resolve("┏", p)}$hHeavy$hHeavy$hHeavy▶",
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
                "$pad   ╲     ╱${glyphs.resolve("↗️", p)}",
                "$pad    ╲   ╱$hHeavy$hHeavy",
                "$pad     ╲ $vHeavy"
            )
            ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> listOf(
                "$pad ${glyphs.resolve("↖️", p)}╲     ╱",
                "$pad  $hHeavy$hHeavy╲   ╱",
                "$pad     $vHeavy ╱"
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

    private fun renderWazeHazardCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val hz = requireNotNull(s.wazeHazard)
        val icon = when (hz.type) {
            HazardType.SPEED_CAMERA -> "📸"
            HazardType.RED_LIGHT_CAMERA -> "🚦"
            HazardType.POLICE_TRAP -> "🚓"
            HazardType.OVERSPEED_LIMIT -> "🚨"
            HazardType.ACCIDENT -> "💥"
            HazardType.POTHOLE_ROAD_HAZARD -> "⚠️"
            HazardType.STOPPED_VEHICLE -> "🚙"
            HazardType.HEAVY_TRAFFIC -> "🚗"
            HazardType.RAILROAD_OR_TOLL -> "🚧"
            HazardType.UNKNOWN_HAZARD -> "⚠️"
        }
        val title = "🚨$icon ${hz.titleVi} ${hz.distanceMeters}m"
        val limitText = hz.speedLimitKmh?.let { "$icon GIỚI HẠN: $it" } ?: "$icon CHÚ Ý QUAN SÁT"
        val speedWarn = if (hz.speedLimitKmh != null && s.currentSpeedKmh > hz.speedLimitKmh) {
            "⚡${s.currentSpeedKmh}/${hz.speedLimitKmh} km/h (GIẢM GA!)"
        } else {
            "⚡${s.currentSpeedKmh}${hz.speedLimitKmh?.let { "/$it" } ?: ""} km/h • An toàn"
        }
        val lines = listOf(
            "${glyphs.resolve("┏", p)}${glyphs.resolve("━", p).repeat(16)}${glyphs.resolve("┓", p)}",
            "${glyphs.resolve("┃", p)} $limitText",
            "${glyphs.resolve("┗", p)}${glyphs.resolve("━", p).repeat(16)}${glyphs.resolve("┛", p)}",
            speedWarn,
            "${buildProgressBar(hz.distanceMeters, 500, p)}",
            glyphs.resolve("─", p).repeat(16),
            "${glyphs.resolve("⬆️", p)} Tiếp: ${formatDistance(s.distanceToTurnMeters)} • ${abbreviateVnStreet(s.primaryStreetName)}"
        ).map { lineCalc.fitSingleLine(it, p.maxLineVirtualPx) }

        return RenderedWatchTextCard(title, lines, s.scenario, DispatchPriority.PREEMPT_IMMEDIATE)
    }

    private fun renderOverspeedCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val limit = s.speedLimitKmh ?: 50
        val delta = (s.currentSpeedKmh - limit).coerceAtLeast(1)
        val lines = listOf(
            "${glyphs.resolve("┏", p)}${glyphs.resolve("━", p).repeat(16)}${glyphs.resolve("┓", p)}",
            "${glyphs.resolve("┃", p)} ⚡ ${s.currentSpeedKmh} / $limit km/h",
            "${glyphs.resolve("┃", p)} VƯỢT +$delta km/h",
            "${glyphs.resolve("┗", p)}${glyphs.resolve("━", p).repeat(16)}${glyphs.resolve("┛", p)}",
            "${glyphs.resolve("█", p).repeat(6)} HẠ TỐC ĐỘ!",
            "📍 ${abbreviateVnStreet(s.primaryStreetName)}",
            "Tiếp: ${formatDistance(s.distanceToTurnMeters)} • 🕒${s.etaText}"
        ).map { lineCalc.fitSingleLine(it, p.maxLineVirtualPx) }

        return RenderedWatchTextCard(
            title = "🚨⚠️ QUÁ TỐC ĐỘ! GIẢM NGAY",
            bodyLines = lines,
            scenario = s.scenario,
            priority = DispatchPriority.PREEMPT_IMMEDIATE
        )
    }

    private fun renderGeminiCard(s: TacticalNavSnapshot, p: WatchFontProfile): RenderedWatchTextCard {
        val g = requireNotNull(s.geminiCard)
        val title = "🤖 GEMINI (${g.pageIndex}/${g.totalPages})"
        val lines = mutableListOf<String>()
        lines += lineCalc.fitSingleLine("🎙️ \"${g.promptSummary}\"", p.maxLineVirtualPx)
        val answerBudget = if (g.extractedPoiName != null) 3 else 6
        lines += lineCalc.wrapParagraph(g.cleanAnswerText, p.maxLineVirtualPx, answerBudget)
        if (g.extractedPoiName != null) {
            lines += glyphs.resolve("─", p).repeat(16)
            lines += lineCalc.fitSingleLine("📍 ${g.extractedPoiName}", p.maxLineVirtualPx)
            g.extractedPoiDistance?.let {
                lines += lineCalc.fitSingleLine("📏 $it", p.maxLineVirtualPx)
            }
            lines += "⏭️ Nói \"Chỉ đường\" để đi"
        }
        return RenderedWatchTextCard(title, lines.take(p.maxBodyLines), s.scenario, DispatchPriority.PREEMPT_IMMEDIATE)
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

    private fun formatDistance(m: Int): String =
        if (m >= 1000) String.format(Locale.US, "%.1fkm", m / 1000f) else "${m}m"
}
```

#### 2.1.4b. Nâng cấp Chế độ Màu Gnavi × Waze Mod trên 100% Stock Mi Fitness (`ChromaticGnaviNotificationRenderer`)

Dựa trên phân tích giao diện thực tế của **Gnavi trên Xiaomi Mi Band** kết hợp lớp cảnh báo **Waze Mod**, khi người dùng chọn `WatchMapColorMode.CHROMATIC_EMOJI_GNAVI` (mặc định mới!), thay vì chỉ dùng ký tự đường kẻ đơn sắc, Layer 1 tận dụng **tập Emoji màu bitmap độ phân giải cao tích hợp sẵn trong ROM HyperOS RTOS của Redmi Watch 5 Lite** (`🟦`, `🟨`, `🟩`, `🟥`, `⬛`, `🔵`, `⭕`, `🛣️`, `📸`, `🚓`, `🟢`) để tái hiện **đúng 6 tầng phân cấp màu sắc của Gnavi × Waze Mod** ngay trong thông báo Mi Fitness chuẩn (`< 0.2s` độ trễ, không cần mod đồng hồ):

##### Mockup Thẻ `CHROMATIC_EMOJI_GNAVI` trên Màn hình `410 × 502` AMOLED (Tình huống Võ Văn Kiệt + Waze Mod Speedcam)

```text
      ╭──────────────────────────────╮
     ╱   🧭 NavCoPilot    🟢15:49     ╲   [Header HyperOS RTOS]
    │  ↱ 487m • Rẽ phải               │  [EXTRA_TITLE - Đậm, Trắng]
    │  ──────────────────────────────  │
    │  🛣️ Võ Văn Kiệt                 │  [Dòng 1: Pill tên đường Gnavi]
    │  🟥📸 CAM 50 • 300m             │  [Dòng 2: Dải Waze Mod đỏ trượt xuống]
    │  ⬛🟨🟦🟦➡️                     │  [Dòng 3: Lưới mini-map màu (Lộ trình 🟦)]
    │  ⬛🟨🟦⬛⬛                     │  [Dòng 4: Phố chính 🟨 + Trục xanh 🟦]
    │  ⬛⬛🔵⬛⬛                     │  [Dòng 5: Vị trí xe 3D Puck 🔵]
    │  ⭕50 🔵29km/h                  │  [Dòng 6: Stack giới hạn 50 + Tốc độ 29]
    │  🟢32ph │ 15km │ 16:22          │  [Dòng 7: Thanh 3 cột Gnavi đáy]
     ╲                                ╱
      ╰──────────────────────────────╯
      [100% Stock Mi Fitness • < 0.2s]
```

> **Hiệu chuẩn chống lỗi `□` Tofu cho Chế độ Chromatic (mở rộng In-App Glyph Calibrator):**
> Thẻ Kiểm tra #5 trong **Glyph Calibrator** bắn chuỗi mẫu màu `A:[🟦🟨🟩🟥⬛🔵⭕] B:[🛣️📸🚓↱]`. Nếu bản firmware Redmi Watch 5 Lite cụ thể thiếu một trong các ô vuông màu (VD: `⬛` hoặc `⭕`), `GlyphFallbackRegistry` tự động hạ cấp riêng ô đó sang `▪` / `(50)` hoặc chuyển về `WatchMapColorMode.MONO_TACTICAL_ASCII` mà không làm vỡ bố cục 7 dòng.

##### Triển khai Kotlin: `ChromaticGnaviNotificationRenderer`

```kotlin
package com.redmiwatch.navcopilot.watchrender.layer1

import com.redmiwatch.navcopilot.core.model.*
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChromaticGnaviNotificationRenderer @Inject constructor(
    private val glyphs: GlyphFallbackRegistry,
    private val lineCalc: WatchLineWrapCalculator,
    private val monoRenderer: TacticalUnicodeMapRenderer
) {
    /**
     * Render thẻ thông báo 100% Stock Mi Fitness theo đúng phân tầng Gnavi × Waze Mod.
     * Tự động định tuyến sang monoRenderer nếu người dùng chọn WatchMapColorMode.MONO_TACTICAL_ASCII.
     */
    fun render(snapshot: TacticalNavSnapshot, profile: WatchFontProfile): RenderedWatchTextCard {
        if (snapshot.colorMode == WatchMapColorMode.MONO_TACTICAL_ASCII ||
            snapshot.scenario == WatchCardScenario.GEMINI_ANSWER
        ) {
            return monoRenderer.render(snapshot, profile)
        }

        val dist = formatDistance(snapshot.distanceToTurnMeters)
        val (turnArrow, turnLabel) = resolveGnaviTurnHeader(snapshot.maneuver)
        val title = "$turnArrow $dist • $turnLabel"

        val lines = mutableListOf<String>()

        // Tầng 1: Pill tên đường kiểu Gnavi (VD: "🛣️ Võ Văn Kiệt")
        lines += "🛣️ ${monoRenderer.abbreviateVnStreet(snapshot.primaryStreetName)}"

        // Tầng 2: Dải Waze Mod trượt xuống khi có Camera Phạt nguội / Cảnh sát / Quá tốc độ
        val hazardRibbon = buildWazeRibbon(snapshot)
        if (hazardRibbon != null) {
            lines += hazardRibbon
        }

        // Tầng 3: Lưới Mini-Map đa sắc 3 dòng (🟦 tuyến Google Maps, 🟨 đường chính, 🟩 xanh, 🟥 kẹt/cam, 🔵 xe)
        lines += buildChromaticMiniMapGrid(snapshot)

        // Tầng 4: Cụm giới hạn tốc độ & bóng tốc độ thực tế (⭕50 🔵29km/h hoặc 🚨68km/h khi quá tốc độ)
        val limitBadge = snapshot.speedLimitKmh?.let { "⭕$it " }.orEmpty()
        val isOver = snapshot.speedLimitKmh != null && snapshot.currentSpeedKmh > snapshot.speedLimitKmh
        val speedBubble = if (isOver) "🟥${snapshot.currentSpeedKmh}km/h!" else "🔵${snapshot.currentSpeedKmh}km/h"
        lines += "$limitBadge$speedBubble"

        // Tầng 5: Thanh 3 cột tổng kết hành trình kiểu Gnavi (32ph | 15km | 16:22)
        lines += "🟢${snapshot.remainingMinutesLabel} │ ${snapshot.remainingDistanceLabel} │ ${snapshot.etaText}"

        val fitted = lines.take(profile.maxBodyLines).map {
            lineCalc.fitSingleLine(glyphs.sanitizeCustomString(it, profile), profile.maxLineVirtualPx)
        }
        return RenderedWatchTextCard(
            title = lineCalc.fitSingleLine(title, 330),
            bodyLines = fitted,
            scenario = snapshot.scenario,
            priority = snapshot.priority
        )
    }

    private fun buildWazeRibbon(s: TacticalNavSnapshot): String? {
        s.wazeHazard?.let { hz ->
            val badge = when (hz.type) {
                HazardType.SPEED_CAMERA, HazardType.RED_LIGHT_CAMERA -> "🟥📸 CAM ${hz.speedLimitKmh ?: ""}".trim()
                HazardType.POLICE_TRAP -> "🟥🚓 CẢNH SÁT"
                HazardType.OVERSPEED_LIMIT -> "🟥⚠️ QUÁ TỐC ĐỘ"
                HazardType.ACCIDENT -> "🟧💥 TAI NẠN"
                HazardType.POTHOLE_ROAD_HAZARD -> "🟨⚠️ Ổ GÀ/VẬT CẢN"
                HazardType.HEAVY_TRAFFIC -> "🟧🚗 KẸT XE"
                else -> "🟨⚠️ CẢNH BÁO"
            }
            return "$badge • ${hz.distanceMeters}m"
        }
        if (s.scenario == WatchCardScenario.OVERSPEED_WARNING && s.speedLimitKmh != null) {
            return "🟥⚠️ QUÁ TỐC ĐỘ ${s.currentSpeedKmh}/${s.speedLimitKmh}"
        }
        return null
    }

    private fun buildChromaticMiniMapGrid(s: TacticalNavSnapshot): List<String> {
        val hazardDot = if (s.wazeHazard != null) "🟥" else "🟨"
        return when (s.maneuver) {
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> listOf(
                "⬛${hazardDot}🟦🟦➡️",
                "⬛🟨🟦⬛⬛",
                "⬛⬛🔵⬛⬛"
            )
            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT -> listOf(
                "⬅️🟦🟦${hazardDot}⬛",
                "⬛⬛🟦🟨⬛",
                "⬛⬛🔵⬛⬛"
            )
            ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
            ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
            ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> listOf(
                "⬛🟨🟦🟨⬛",
                "⬛🟦🟩🟦⬛",
                "⬛⬛🔵⬛⬛"
            )
            ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> listOf(
                "⬛🟨⬛🟦↗️",
                "⬛⬛🟨🟦⬛",
                "⬛⬛🔵⬛⬛"
            )
            else -> listOf(
                "⬛🟨🟦${hazardDot}⬛",
                "⬛🟨🟦⬛⬛",
                "⬛⬛🔵⬛⬛"
            )
        }
    }

    private fun resolveGnaviTurnHeader(m: ManeuverType): Pair<String, String> = when (m) {
        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "↱" to "Rẽ phải"
        ManeuverType.SLIGHT_RIGHT -> "↗️" to "Chếch phải"
        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "↰" to "Rẽ trái"
        ManeuverType.SLIGHT_LEFT -> "↖️" to "Chếch trái"
        ManeuverType.ROUNDABOUT_EXIT_1 -> "🔄" to "Vòng xuyến Ra 1"
        ManeuverType.ROUNDABOUT_EXIT_2 -> "🔄" to "Vòng xuyến Ra 2"
        ManeuverType.ROUNDABOUT_EXIT_3 -> "🔄" to "Vòng xuyến Ra 3"
        ManeuverType.ROUNDABOUT_EXIT_4 -> "🔄" to "Vòng xuyến Ra 4"
        ManeuverType.ROUNDABOUT_EXIT_5 -> "🔄" to "Vòng xuyến Ra 5"
        ManeuverType.ROUNDABOUT_GENERIC -> "🔄" to "Vòng xuyến"
        ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT -> "↗️" to "Tách nhánh phải"
        ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT -> "↖️" to "Tách nhánh trái"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "↩️" to "Quay đầu"
        ManeuverType.DESTINATION_ARRIVED -> "🏁" to "Đã đến đích"
        else -> "⬆️" to "Đi thẳng"
    }

    private fun formatDistance(m: Int): String =
        if (m >= 1000) String.format(Locale.US, "%.1fkm", m / 1000f) else "${m}m"
}
```

---

#### 2.1.5. Kỹ thuật Mi Fitness Notification Repost Trick (Độ trễ `< 0.2s`, Sạch Khay Thông Báo)

##### Tại sao thông báo điều hướng thông thường bị Mi Fitness chặn trên Redmi Watch 5 Lite?

Qua phân tích dịch vụ `NotificationListenerService` bên trong ứng dụng **Mi Fitness (`com.xiaomi.wearable`)**, Mi Fitness áp dụng 4 màng lọc nghiêm ngặt trước khi đẩy gói tin BLE sang đồng hồ SiFli HyperOS RTOS:

1. **Chặn `FLAG_ONGOING_EVENT` & `FLAG_FOREGROUND_SERVICE`:** Mọi thông báo có `setOngoing(true)` (như thanh dẫn đường mặc định của Google Maps hay chính thông báo duy trì `ForegroundService` của ứng dụng chúng ta) đều bị Mi Fitness **bỏ qua hoàn toàn** để tránh spam thanh tiến trình nhạc/download.
2. **Chặn `setOnlyAlertOnce(true)` & cập nhật cùng ID tại chỗ:** Khi một ứng dụng gọi `NotificationManager.notify(SAME_ID, updatedNotif)` mà không hủy ID cũ trước, một số phiên bản Mi Fitness coi đó là silent update và không đánh thức màn hình đồng hồ.
3. **Bộ lọc chống trùng lặp nội dung (Content Hash Deduplicator):** Nếu hai thông báo liên tiếp trong cửa sổ `~10 giây` có cùng `(packageName, title, bigText)`, Mi Fitness bỏ qua bản tin thứ hai (gây mất cảnh báo lặp lại như Quá tốc độ).
4. **Rác khay thông báo nếu tăng ID vô hạn (`id++`):** Nếu mỗi mốc `500m -> 200m -> 50m` tạo một `notificationId` mới mà không xóa ID trước, khay thông báo trên đồng hồ sẽ chất đống hàng chục thẻ cũ.

##### Giải pháp 5 Bước của `MiFitnessNotificationDispatcher`

```mermaid
sequenceDiagram
    participant FUS as NavFusionArbitrator
    participant DISP as MiFitnessNotificationDispatcher
    participant NM as Android NotificationManager
    participant MF as Mi Fitness (com.xiaomi.wearable)
    participant RW5 as Redmi Watch 5 Lite (BLE)

    Note over DISP,NM: Kênh FGS riêng (ID=1001, Ongoing=true, IMPORTANCE_LOW)\n=> Duy trì Service sống, Mi Fitness tự động bỏ qua không đẩy xuống đồng hồ

    FUS->>DISP: dispatchToWatch(RenderedWatchTextCard, priority=MILESTONE_NORMAL, shouldVibrate=true)
    DISP->>DISP: 1. Kiểm tra WatchConnectionGatekeeper == CONNECTED
    DISP->>DISP: 2. Đảo Slot ID Ping-Pong (2101 <-> 2102)
    DISP->>NM: 3. cancel(prevSlotId = 2101)
    NM->>MF: onNotificationRemoved(id=2101)
    MF->>RW5: BLE Delete Old Card (Xóa thẻ 500m cũ khỏi khay đồng hồ)
    DISP->>DISP: 4. Chờ 40ms (BLE packet ordering) + Chèn Zero-Width Nonce (\u200B)
    DISP->>NM: 5. notify(nextSlotId = 2102, ongoing=false, IMPORTANCE_HIGH, CATEGORY_MESSAGE)
    NM->>MF: onNotificationPosted(id=2102)
    MF->>RW5: BLE Push Tactical Map Card (< 0.18s tổng thời gian)
    RW5->>RW5: Sáng màn AMOLED 410x502 + Rung Haptic cổ tay
```

##### Triển khai Kotlin Đầy đủ: `MiFitnessNotificationDispatcher`

```kotlin
package com.redmiwatch.navcopilot.watchrender.layer1

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.redmiwatch.navcopilot.R
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MiFitnessNotificationDispatcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gatekeeper: WatchConnectionGatekeeper
) {
    companion object {
        // Kênh riêng biệt: Kênh FGS (IMPORTANCE_LOW) nằm ở :app/:core (ID 1001) không bao giờ trùng các kênh này
        const val CHANNEL_WATCH_TACTICAL_NAV = "watch_tactical_nav_v1"
        const val CHANNEL_WATCH_URGENT_HAZARD = "watch_urgent_hazard_v1"
        const val CHANNEL_WATCH_GEMINI_REPLY = "watch_gemini_reply_v1"
        const val CHANNEL_WATCH_SILENT_RESTORE = "watch_silent_restore_v1"

        // Ping-Pong Slot IDs để xóa sạch thẻ cũ trên khay thông báo đồng hồ mà vẫn ép Mi Fitness coi là thông báo mới
        private const val NAV_SLOT_A = 2101
        private const val NAV_SLOT_B = 2102
        private const val HAZARD_SLOT_A = 2201
        private const val HAZARD_SLOT_B = 2202
        private const val GEMINI_SLOT_A = 2301
        private const val GEMINI_SLOT_B = 2302

        private const val CANCEL_BEFORE_POST_SETTLE_MS = 40L
    }

    private val notificationManager = NotificationManagerCompat.from(context)
    private val dispatchMutex = Mutex()
    private var useSlotAForNav = true
    private var useSlotAForHazard = true
    private var useSlotAForGemini = true
    private val zeroWidthToggle = AtomicBoolean(false)

    init {
        ensureWatchChannelsCreated()
    }

    fun ensureWatchChannelsCreated() {
        val sysNm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val navChannel = NotificationChannel(
            CHANNEL_WATCH_TACTICAL_NAV,
            "Bản đồ Chiến thuật Đồng hồ (Dẫn đường)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Đẩy thẻ mini-map hướng rẽ sang Redmi Watch 5 Lite qua Mi Fitness"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 90) // Rung gọn trên điện thoại, đồng hồ tự kích hoạt motor riêng
            setSound(null, null) // Không phát tiếng chuông thông báo đè lên TTS tiếng Việt
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val hazardChannel = NotificationChannel(
            CHANNEL_WATCH_URGENT_HAZARD,
            "Cảnh báo Phạt nguội Waze & Tốc độ (Đồng hồ)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Cảnh báo ưu tiên tức thì camera phạt nguội, cảnh sát và quá tốc độ"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 140, 80, 140)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val geminiChannel = NotificationChannel(
            CHANNEL_WATCH_GEMINI_REPLY,
            "Trợ lý Gemini Cổ tay (Thẻ trả lời)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Hiển thị thẻ câu trả lời và địa điểm từ Gemini lên Redmi Watch 5 Lite"
            enableVibration(true)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val silentRestoreChannel = NotificationChannel(
            CHANNEL_WATCH_SILENT_RESTORE,
            "Khôi phục Nền Thẻ Dẫn đường (Không rung)",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Khôi phục thẻ dẫn đường sau khi cảnh báo Preempt hết hạn mà không gây rung lại"
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        sysNm.createNotificationChannels(
            listOf(navChannel, hazardChannel, geminiChannel, silentRestoreChannel)
        )
    }

    /**
     * Đẩy thẻ chiến thuật xuống Redmi Watch 5 Lite với độ trễ < 0.2s.
     * Xử lý tường minh cờ shouldVibrate == false & isSilentRestore == true từ WatchOutputEvent (Spec 02)
     * để khi thẻ Preempt (Waze / Gemini) hết TTL tự trả về dẫn đường sẽ KHÔNG làm đồng hồ rung lại.
     */
    suspend fun dispatchToWatch(
        card: RenderedWatchTextCard,
        shouldVibrate: Boolean = true,
        isSilentRestore: Boolean = false,
        silentRestoreViaMediaSessionOnly: Boolean = false,
        useMessageCategoryForMaxCompat: Boolean = true
    ): Boolean = dispatchMutex.withLock {
        if (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value) return false
        if (card.priority == DispatchPriority.SILENT_HUD_ONLY) return false
        if (!hasPostNotificationPermission()) return false

        // Nếu là sự kiện khôi phục nền sau khi hết TTL của Waze Hazard / Gemini Preempt:
        // Dọn sạch thẻ Preempt cũ trên khay đồng hồ để lộ lại lộ trình và tránh rung lặp!
        if (isSilentRestore) {
            clearPreemptWatchCards()
            if (silentRestoreViaMediaSessionOnly) {
                return true // HUD màn hình Nhạc đã cập nhật mượt mà, không bắn thêm popup BLE
            }
        }

        val (baseChannelId, prevId, nextId) = selectSlotAndChannel(card.scenario)
        val effectiveChannelId = if (!shouldVibrate || isSilentRestore || card.priority == DispatchPriority.ADVISORY_LOW) {
            CHANNEL_WATCH_SILENT_RESTORE
        } else {
            baseChannelId
        }

        // Bước 1: Xóa thẻ slot trước đó để Mi Fitness gửi lệnh BLE xóa thẻ cũ trên khay Redmi Watch 5 Lite
        notificationManager.cancel(prevId)
        delay(CANCEL_BEFORE_POST_SETTLE_MS)

        // Bước 2: Đảo ký tự vô hình Zero-Width Space (\u200B) cuối chuỗi để vượt bộ lọc hash trùng lặp của Mi Fitness
        val nonceSuffix = if (zeroWidthToggle.getAndSet(!zeroWidthToggle.get())) "\u200B" else "\u200C"
        val bigTextWithNonce = card.fullBigText + nonceSuffix
        val firstLinePreview = card.bodyLines.firstOrNull().orEmpty()

        // Bước 3: Dựng Notification chuẩn tương thích Mi Fitness (TUYỆT ĐỐI setOngoing(false))
        val category = if (useMessageCategoryForMaxCompat) {
            NotificationCompat.CATEGORY_MESSAGE // Tương thích 100% mọi bản Mi Fitness HyperOS
        } else {
            NotificationCompat.CATEGORY_NAVIGATION
        }

        val isSilentPost = !shouldVibrate || isSilentRestore
        val notification = NotificationCompat.Builder(context, effectiveChannelId)
            .setSmallIcon(R.drawable.ic_watch_nav_vector)
            .setContentTitle(card.title)
            .setContentText(firstLinePreview)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(card.title)
                    .bigText(bigTextWithNonce)
            )
            .setCategory(category)
            .setPriority(if (isSilentPost) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setSilent(isSilentPost)    // Tắt hoàn toàn rung/chuông khi restore nền hoặc shouldVibrate == false
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(false)          // BẮT BUỘC false để Mi Fitness không chặn!
            .setOnlyAlertOnce(isSilentPost)
            .setAutoCancel(true)
            .setLocalOnly(false)        // BẮT BUỘC false để cho phép bridge sang thiết bị đeo BLE!
            .setGroup("watch_tactical_isolated_$nextId") // Tránh bị Android gộp nhóm (Group Summary) làm Mi Fitness đọc sai
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            .setTimeoutAfter(45_000L)   // Tự dọn trên điện thoại sau 45s nếu không có mốc mới
            .build().apply {
                // Đảm bảo cờ FLAG_ONGOING_EVENT và FLAG_NO_CLEAR hoàn toàn bị xóa sạch ở mức bitmask
                flags = flags and Notification.FLAG_ONGOING_EVENT.inv()
                flags = flags and Notification.FLAG_NO_CLEAR.inv()
            }

        notificationManager.notify(nextId, notification)
        return true
    }

    /** Chỉ xóa các thẻ Preempt (Waze Hazard / Gemini) khi hết TTL để trả đồng hồ về trạng thái dẫn đường êm ái */
    fun clearPreemptWatchCards() {
        listOf(HAZARD_SLOT_A, HAZARD_SLOT_B, GEMINI_SLOT_A, GEMINI_SLOT_B)
            .forEach { notificationManager.cancel(it) }
    }

    /** Dọn sạch toàn bộ thẻ trên đồng hồ khi kết thúc hành trình ("Đã đến đích") hoặc ngắt kết nối BT */
    fun clearAllWatchCards() {
        listOf(NAV_SLOT_A, NAV_SLOT_B, HAZARD_SLOT_A, HAZARD_SLOT_B, GEMINI_SLOT_A, GEMINI_SLOT_B)
            .forEach { notificationManager.cancel(it) }
    }

    private fun selectSlotAndChannel(scenario: WatchCardScenario): Triple<String, Int, Int> {
        return when (scenario) {
            WatchCardScenario.WAZE_HAZARD_PREEMPT,
            WatchCardScenario.OVERSPEED_WARNING -> {
                val prev = if (useSlotAForHazard) HAZARD_SLOT_B else HAZARD_SLOT_A
                val next = if (useSlotAForHazard) HAZARD_SLOT_A else HAZARD_SLOT_B
                useSlotAForHazard = !useSlotAForHazard
                Triple(CHANNEL_WATCH_URGENT_HAZARD, prev, next)
            }
            WatchCardScenario.GEMINI_ANSWER -> {
                val prev = if (useSlotAForGemini) GEMINI_SLOT_B else GEMINI_SLOT_A
                val next = if (useSlotAForGemini) GEMINI_SLOT_A else GEMINI_SLOT_B
                useSlotAForGemini = !useSlotAForGemini
                Triple(CHANNEL_WATCH_GEMINI_REPLY, prev, next)
            }
            else -> {
                val prev = if (useSlotAForNav) NAV_SLOT_B else NAV_SLOT_A
                val next = if (useSlotAForNav) NAV_SLOT_A else NAV_SLOT_B
                useSlotAForNav = !useSlotAForNav
                Triple(CHANNEL_WATCH_TACTICAL_NAV, prev, next)
            }
        }
    }

    private fun hasPostNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }
}
```

---

### 2.2. Layer 2 (Advanced Lab): `GnaviWazeWatchRasterRenderer` (`410 × 502` Full-Color AMOLED) & Pluggable Watch Transport

#### 2.2.1. Giải thích Kiến trúc: Tại sao Mi Band trong ảnh tham chiếu chạy được Gnavi Full-Color `.rpk` còn Stock Redmi Watch 5 Lite bị chặn?

Trong ảnh tham chiếu thực tế (**Gnavi trên Xiaomi Mi Band**), ứng dụng bản đồ chạy dưới dạng **Xiaomi Vela QuickApp (`.rpk`)** được sideload bằng Mi Fitness bản Mod/Notify, cho phép mở socket BLE `@system.interconnect` nhận trực tiếp ảnh bản đồ nén từng khung hình.  
Ngược lại, **Redmi Watch 5 Lite** sử dụng firmware **SiFli HyperOS RTOS** nguyên bản với **Stock Mi Fitness** — khóa chặt cơ chế cài đặt `.rpk` bên thứ ba và lọc bỏ ảnh thông báo.

Do đó, `RedmiWatchNavCoPilot` triển khai **Kiến trúc Song song 2 Tầng thông minh**:
* **Layer 1 (`ChromaticGnaviNotificationRenderer`):** Chạy ngay 100% trên Stock Redmi Watch 5 Lite (`< 0.2s`), dùng bộ Emoji đa sắc tái hiện đúng cấu trúc 6 vùng của Gnavi × Waze Mod.
* **Layer 2 (`GnaviWazeWatchRasterRenderer`):** Vẽ nguyên vẹn giao diện **Gnavi × Waze Mod Full-Color `410 × 502` px** (tận dụng màn hình chữ nhật rộng 1.96" của Redmi Watch 5 Lite — thoáng gấp đôi màn hình con nhộng của Mi Band!) phục vụ đồng thời 4 đích đầu ra:
  1. **Live Watch Twin Preview** ngay trên Coolwalk Cockpit HUD (Spec `04`) để người lái/dev xem trực tiếp bản sao đồng hồ 1:1.
  2. **Photo Watchface Sync** (đồng bộ ảnh tổng quan hành trình `410×502` sang mặt đồng hồ ảnh Stock Mi Fitness).
  3. **Mi Fitness Mod `.rpk` / Gadgetbridge BLE** (cho người dùng nâng cao đã mở khóa sideload).
  4. **Future Vela `@system.interconnect` / WearOS** qua `WatchTransportAdapter`.

#### 2.2.2. Đặc tả 6 Vùng Đồ họa `410 × 502` Full-Color (Gnavi × Google Maps Palette × Waze Mod)

```text
┌────────────────────── 410 px (R = 48px) ──────────────────────┐
│ [Vùng 1: 0..34px] TOP GPS STATUS PILL                         │
│                    🟢 15:49  GPS                              │
├───────────────────────────────────────────────────────────────┤
│ [Vùng 2: 36..148px] DARK TRANSLUCENT MANEUVER CARD (#E01C1C20)│
│     ↱  487 m   (Rẽ phải)                                      │
│     ┌─────────────────────────────┐                           │
│     │        Võ Văn Kiệt          │  [Inset Bold Street Pill] │
│     └─────────────────────────────┘                           │
│ [Vùng 2b: Slide-Down Waze Mod Pill khi có cảnh báo (#DC2626)] │
│     ┌─────────────────────────────┐                           │
│     │  📸 Cam phạt nguội 50 • 300m│                           │
│     └─────────────────────────────┘                           │
├───────────────────────────────────────────────────────────────┤
│ [Vùng 3: Full-Bleed Canvas 0..502px phía dưới]                │
│  • Bảng màu Google Maps Day (#F8F4F0 nền, #FDE293/#F6AD55     │
│    đường chính) HOẶC AMOLED Night Full-Color (#0D1117/#1F2937)│
│  • Tuyến chính xanh Google (#1A73E8) dày 14px + mũi tên trắng │
│  • Ghim cảnh báo Waze Mod (🚓/📸) trên trục tuyến             │
│  • 3D Navigation Puck (mũi tên xanh viền trắng) tại (205,308) │
│  • Nút tròn tái định tâm 🎯 bên phải giữa màn hình (364, 240) │
│                                                               │
│ [Vùng 4: Góc dưới trái (20..92px, 270..388px)] SPEED STACK    │
│    ╭────╮                                                     │
│    │ 50 │  (Nền trắng, viền đỏ #E53935 — Biển giới hạn tốc)   │
│    ╰────╯                                                     │
│    ╭────╮                                                     │
│    │ 29 │  (Bóng xanh dương #1A73E8; nhấp nháy #FF1744 khi    │
│    │km/h│   quá tốc độ!)                                      │
│    ╰────╯                                                     │
├───────────────────────────────────────────────────────────────┤
│ [Vùng 5: 394..452px] 3-COL TRIP SUMMARY (#E01C1C20)           │
│   32 ph (#34A853) │    15 km     │    16:22                   │
│      Còn lại      │  Quãng đường │   Dự kiến                  │
│   [━━━━━━━━━━━━━░░░░░░░░░░░░░]  (Progress Bar #34A853->#00E5FF)│
├───────────────────────────────────────────────────────────────┤
│ [Vùng 6: 456..498px] BOTTOM 3-MODE SWITCHER                   │
│        ( [🗺️ Map]   │   ↱ Turn   │   ☰ List )                 │
└───────────────────────────────────────────────────────────────┘
```

#### 2.2.3. Triển khai Kotlin: `GnaviWazeWatchRasterRenderer` & `WatchTransportAdapter`

```kotlin
package com.redmiwatch.navcopilot.watchrender.layer2

import android.graphics.*
import com.redmiwatch.navcopilot.core.model.*
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Điểm tọa độ đường nội bộ đã chuẩn hóa quanh vị trí xe (Heading-Up, gốc (0,0) tại vị trí xe, đơn vị mét) */
data class LocalRouteGeometry(
    val routePolylineMeters: List<PointF>,                  // Tuyến đường đang đi (#1A73E8)
    val majorRoadsMeters: List<List<PointF>> = emptyList(), // Đại lộ màu vàng cam (#FDE293 / #F6AD55)
    val minorRoadsMeters: List<List<PointF>> = emptyList(), // Đường nhánh trắng/xám
    val hazardPointMeters: PointF? = null                   // Tọa độ tương đối của camera/cảnh sát Waze
)

data class RasterMapFrame(
    val width: Int = 410,
    val height: Int = 502,
    val timestampMs: Long,
    val bitmap: Bitmap,
    val compressedPngBytes: ByteArray
)

@Singleton
class GnaviWazeWatchRasterRenderer @Inject constructor() {

    companion object {
        const val WATCH_WIDTH = 410
        const val WATCH_HEIGHT = 502
        private const val CORNER_RADIUS = 48f
        private const val RIDER_ANCHOR_X = 205f
        private const val RIDER_ANCHOR_Y = 308f
        private const val PIXELS_PER_METER = 0.85f
    }

    private val clipPath = Path().apply {
        addRoundRect(
            RectF(0f, 0f, WATCH_WIDTH.toFloat(), WATCH_HEIGHT.toFloat()),
            CORNER_RADIUS, CORNER_RADIUS, Path.Direction.CW
        )
    }

    /** Vẽ khung bản đồ Gnavi × Waze Mod Full-Color 410×502 (hỗ trợ cả Day Google Maps & Night AMOLED) */
    fun renderFrame(
        snapshot: TacticalNavSnapshot,
        geometry: LocalRouteGeometry = synthesizeFallbackGeometry(snapshot),
        isNightMode: Boolean = false
    ): RasterMapFrame {
        val bmp = Bitmap.createBitmap(WATCH_WIDTH, WATCH_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.clipPath(clipPath)

        // 1. Vùng 3 (Full-Bleed Map Canvas): Bảng màu Google Maps Day (#F8F4F0) hoặc Night AMOLED (#0B101B)
        val bgColor = if (isNightMode) Color.parseColor("#0B101B") else Color.parseColor("#F8F4F0")
        val majorRoadColor = if (isNightMode) Color.parseColor("#334155") else Color.parseColor("#FDE293")
        val majorBorderColor = if (isNightMode) Color.parseColor("#475569") else Color.parseColor("#F6AD55")
        val minorRoadColor = if (isNightMode) Color.parseColor("#1E293B") else Color.WHITE

        canvas.drawColor(bgColor)

        val minorPaint = strokePaint(minorRoadColor, 10f)
        val majorBorderPaint = strokePaint(majorBorderColor, 20f)
        val majorFillPaint = strokePaint(majorRoadColor, 15f)
        val routeOutlinePaint = strokePaint(Color.parseColor("#0D47A1"), 19f)
        val routeBluePaint = strokePaint(Color.parseColor("#1A73E8"), 14f)

        geometry.minorRoadsMeters.forEach { drawMetersPolyline(canvas, it, minorPaint) }
        geometry.majorRoadsMeters.forEach {
            drawMetersPolyline(canvas, it, majorBorderPaint)
            drawMetersPolyline(canvas, it, majorFillPaint)
        }
        // Tuyến đường xanh dương Google Maps (#1A73E8) + mũi tên trắng chỉ hướng
        drawMetersPolyline(canvas, geometry.routePolylineMeters, routeOutlinePaint)
        drawMetersPolyline(canvas, geometry.routePolylineMeters, routeBluePaint)
        drawRouteChevrons(canvas, geometry.routePolylineMeters)

        // Ghim cảnh báo Waze Mod trên bản đồ (nếu có)
        geometry.hazardPointMeters?.let { hp ->
            val hx = RIDER_ANCHOR_X + hp.x * PIXELS_PER_METER
            val hy = RIDER_ANCHOR_Y + hp.y * PIXELS_PER_METER
            canvas.drawCircle(hx, hy, 18f, fillPaint(Color.parseColor("#E53935")))
            canvas.drawCircle(hx, hy, 18f, strokePaint(Color.WHITE, 3f))
        }

        // 3D Navigation Puck (Mũi tên xanh viền trắng) tại vị trí xe
        draw3dRiderPuck(canvas)

        // Nút tròn tái định tâm 🎯 bên phải giữa màn hình
        canvas.drawCircle(366f, 240f, 22f, fillPaint(Color.parseColor("#E01C1C20")))
        canvas.drawCircle(366f, 240f, 9f, strokePaint(Color.WHITE, 3f))
        canvas.drawCircle(366f, 240f, 3.5f, fillPaint(Color.parseColor("#38BDF8")))

        // 2. Vùng 1: Top GPS Status Pill ("🟢 15:49 GPS")
        canvas.drawRoundRect(RectF(126f, 8f, 284f, 34f), 14f, 14f, fillPaint(Color.parseColor("#CC121216")))
        canvas.drawCircle(144f, 21f, 5f, fillPaint(Color.parseColor("#34A853")))
        canvas.drawText("${snapshot.gpsTimeText}  GPS", 156f, 26f, textPaint(Color.WHITE, 16f, true))

        // 3. Vùng 2: Dark Translucent Maneuver Card (#E01C1C20) + Inset Bold Street Pill
        val cardPaint = fillPaint(Color.parseColor("#E01C1C20"))
        canvas.drawRoundRect(RectF(14f, 40f, 396f, 148f), 26f, 26f, cardPaint)
        val distStr = if (snapshot.distanceToTurnMeters >= 1000)
            String.format("%.1f km", snapshot.distanceToTurnMeters / 1000f)
        else "${snapshot.distanceToTurnMeters} m"
        canvas.drawText(maneuverGlyph(snapshot.maneuver), 34f, 88f, textPaint(Color.WHITE, 42f, true))
        canvas.drawText(distStr, 96f, 76f, textPaint(Color.WHITE, 32f, true))
        canvas.drawText(maneuverActionVi(snapshot.maneuver), 96f, 100f, textPaint(Color.parseColor("#CBD5E1"), 18f, false))

        // Inset Bold Street Pill ("Võ Văn Kiệt")
        canvas.drawRoundRect(RectF(26f, 108f, 384f, 140f), 14f, 14f, fillPaint(Color.parseColor("#2A2B32")))
        val streetPaint = textPaint(Color.WHITE, 21f, true).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(snapshot.primaryStreetName.take(24), 205f, 131f, streetPaint)

        // Vùng 2b: Slide-down Waze Mod Hazard Pill khi có cảnh báo
        snapshot.wazeHazard?.let { hz ->
            canvas.drawRoundRect(RectF(26f, 152f, 384f, 192f), 18f, 18f, fillPaint(Color.parseColor("#E6DC2626")))
            val hzPaint = textPaint(Color.WHITE, 19f, true).apply { textAlign = Paint.Align.CENTER }
            val limStr = hz.speedLimitKmh?.let { " ${it}km/h" }.orEmpty()
            canvas.drawText("🚨 ${hz.titleVi}$limStr • ${hz.distanceMeters}m", 205f, 178f, hzPaint)
        }

        // 4. Vùng 4: Speed Stack góc dưới trái (Biển viền đỏ 50 chồng trên bóng xanh 29 km/h)
        val limit = snapshot.speedLimitKmh ?: 50
        val isOverspeed = snapshot.currentSpeedKmh > limit
        // Biển tròn giới hạn tốc độ viền đỏ
        canvas.drawCircle(52f, 294f, 26f, fillPaint(Color.WHITE))
        canvas.drawCircle(52f, 294f, 24f, strokePaint(Color.parseColor("#E53935"), 5f))
        canvas.drawText("$limit", 52f, 303f, textPaint(Color.BLACK, 24f, true).apply { textAlign = Paint.Align.CENTER })

        // Bóng tốc độ thực tế (#1A73E8 xanh hoàng gia, chớp đỏ #FF1744 khi quá tốc độ)
        val speedFill = if (isOverspeed) Color.parseColor("#FF1744") else Color.parseColor("#1A73E8")
        canvas.drawCircle(52f, 354f, 28f, fillPaint(speedFill))
        canvas.drawCircle(52f, 354f, 28f, strokePaint(Color.WHITE, 2.5f))
        canvas.drawText("${snapshot.currentSpeedKmh}", 52f, 355f, textPaint(Color.WHITE, 24f, true).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("km/h", 52f, 372f, textPaint(Color.parseColor("#E2E8F0"), 12f, false).apply { textAlign = Paint.Align.CENTER })

        // 5. Vùng 5: Bottom 3-Column Summary Card ("32 ph Còn lại | 15 km Quãng đường | 16:22 Dự kiến") + Progress Bar
        canvas.drawRoundRect(RectF(14f, 392f, 396f, 452f), 20f, 20f, cardPaint)
        drawTripCol(canvas, 78f, snapshot.remainingMinutesLabel, "Còn lại", Color.parseColor("#34A853"))
        drawTripCol(canvas, 205f, snapshot.remainingDistanceLabel, "Quãng đường", Color.WHITE)
        drawTripCol(canvas, 332f, snapshot.etaText, "Dự kiến", Color.WHITE)

        // Thanh tiến trình xanh lá -> cyan (#34A853 -> #00E5FF)
        canvas.drawRoundRect(RectF(30f, 442f, 380f, 448f), 3f, 3f, fillPaint(Color.parseColor("#334155")))
        val fillW = (350f * snapshot.routeProgressRatio.coerceIn(0.05f, 1f))
        val progPaint = fillPaint(Color.parseColor("#34A853")).apply {
            shader = LinearGradient(30f, 0f, 30f + fillW, 0f, Color.parseColor("#34A853"), Color.parseColor("#00E5FF"), Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(30f, 442f, 30f + fillW, 448f), 3f, 3f, progPaint)

        // 6. Vùng 6: Bottom 3-Mode Switcher [🗺️ Map | ↱ Turn | ☰ List]
        canvas.drawRoundRect(RectF(72f, 458f, 338f, 496f), 19f, 19f, fillPaint(Color.parseColor("#E0141418")))
        val activeIdx = when (snapshot.activeTab) {
            CockpitViewTab.MAP_GNAVI_WAZE -> 0
            CockpitViewTab.TURN_BY_TURN_FOCUS -> 1
            CockpitViewTab.STEP_AND_HAZARD_LIST -> 2
        }
        val tabCenters = listOf(118f, 205f, 292f)
        val tabIcons = listOf("🗺", "↱", "☰")
        tabCenters.forEachIndexed { idx, cx ->
            if (idx == activeIdx) {
                canvas.drawRoundRect(RectF(cx - 34f, 462f, cx + 34f, 492f), 15f, 15f, fillPaint(Color.parseColor("#1A73E8")))
            }
            canvas.drawText(tabIcons[idx], cx, 484f, textPaint(Color.WHITE, 21f, true).apply { textAlign = Paint.Align.CENTER })
        }

        val pngBytes = ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
            out.toByteArray()
        }
        return RasterMapFrame(WATCH_WIDTH, WATCH_HEIGHT, snapshot.timestampMs, bmp, pngBytes)
    }

    private fun drawTripCol(canvas: Canvas, cx: Float, value: String, label: String, valueColor: Int) {
        canvas.drawText(value, cx, 417f, textPaint(valueColor, 21f, true).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText(label, cx, 434f, textPaint(Color.parseColor("#94A3B8"), 13f, false).apply { textAlign = Paint.Align.CENTER })
    }

    private fun draw3dRiderPuck(canvas: Canvas) {
        canvas.drawCircle(RIDER_ANCHOR_X, RIDER_ANCHOR_Y, 18f, fillPaint(Color.parseColor("#331A73E8")))
        val chevron = Path().apply {
            moveTo(RIDER_ANCHOR_X, RIDER_ANCHOR_Y - 15f)
            lineTo(RIDER_ANCHOR_X + 13f, RIDER_ANCHOR_Y + 12f)
            lineTo(RIDER_ANCHOR_X, RIDER_ANCHOR_Y + 5f)
            lineTo(RIDER_ANCHOR_X - 13f, RIDER_ANCHOR_Y + 12f)
            close()
        }
        canvas.drawPath(chevron, fillPaint(Color.parseColor("#1A73E8")))
        canvas.drawPath(chevron, strokePaint(Color.WHITE, 3f))
    }

    private fun drawRouteChevrons(canvas: Canvas, pts: List<PointF>) {
        if (pts.size < 2) return
        val chevronPaint = textPaint(Color.WHITE, 13f, true).apply { textAlign = Paint.Align.CENTER }
        val midX = RIDER_ANCHOR_X + ((pts[0].x + pts[1].x) / 2f) * PIXELS_PER_METER
        val midY = RIDER_ANCHOR_Y + ((pts[0].y + pts[1].y) / 2f) * PIXELS_PER_METER
        canvas.drawText("▲", midX, midY, chevronPaint)
    }

    /** Tự động dựng hình học giao lộ chuẩn xác ngay cả khi chạy chế độ Zero-API */
    fun synthesizeFallbackGeometry(snapshot: TacticalNavSnapshot): LocalRouteGeometry {
        val turnDistY = snapshot.distanceToTurnMeters.coerceIn(35, 190).toFloat()
        val route = when (snapshot.maneuver) {
            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> listOf(PointF(0f, 35f), PointF(0f, -turnDistY), PointF(-130f, -turnDistY))
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> listOf(PointF(0f, 35f), PointF(0f, -turnDistY), PointF(130f, -turnDistY))
            ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT, ManeuverType.SLIGHT_RIGHT ->
                listOf(PointF(0f, 35f), PointF(0f, -turnDistY * 0.6f), PointF(95f, -turnDistY * 1.3f))
            ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT, ManeuverType.SLIGHT_LEFT ->
                listOf(PointF(0f, 35f), PointF(0f, -turnDistY * 0.6f), PointF(-95f, -turnDistY * 1.3f))
            else -> listOf(PointF(0f, 35f), PointF(0f, -210f))
        }
        val majors = listOf(listOf(PointF(-180f, -turnDistY), PointF(180f, -turnDistY)))
        val minors = listOf(listOf(PointF(-160f, -45f), PointF(160f, -85f)))
        val hazardPt = snapshot.wazeHazard?.let { PointF(0f, -it.distanceMeters.coerceIn(30, 150).toFloat()) }
        return LocalRouteGeometry(route, majors, minors, hazardPt)
    }

    private fun drawMetersPolyline(canvas: Canvas, pts: List<PointF>, paint: Paint) {
        if (pts.size < 2) return
        val path = Path()
        pts.forEachIndexed { idx, p ->
            val sx = RIDER_ANCHOR_X + p.x * PIXELS_PER_METER
            val sy = RIDER_ANCHOR_Y + p.y * PIXELS_PER_METER
            if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
        }
        canvas.drawPath(path, paint)
    }

    private fun fillPaint(colorInt: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt; style = Paint.Style.FILL }
    private fun strokePaint(colorInt: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt; style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private fun textPaint(colorInt: Int, sizePx: Float, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorInt; textSize = sizePx; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun maneuverGlyph(m: ManeuverType): String = when (m) {
        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT -> "↰"
        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> "↱"
        ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> "↗"
        ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> "↖"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "↩"
        ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
        ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
        ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> "🔄"
        ManeuverType.DESTINATION_ARRIVED -> "🏁"
        ManeuverType.REROUTING -> "🔄"
        ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> "⬆"
    }

    private fun maneuverActionVi(m: ManeuverType): String = when (m) {
        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "Rẽ trái"
        ManeuverType.SLIGHT_LEFT -> "Chếch trái"
        ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "Rẽ phải"
        ManeuverType.SLIGHT_RIGHT -> "Chếch phải"
        ManeuverType.ROUNDABOUT_EXIT_1 -> "Vòng xuyến • Ra 1"
        ManeuverType.ROUNDABOUT_EXIT_2 -> "Vòng xuyến • Ra 2"
        ManeuverType.ROUNDABOUT_EXIT_3 -> "Vòng xuyến • Ra 3"
        ManeuverType.ROUNDABOUT_EXIT_4 -> "Vòng xuyến • Ra 4"
        ManeuverType.ROUNDABOUT_EXIT_5 -> "Vòng xuyến • Ra 5"
        ManeuverType.ROUNDABOUT_GENERIC -> "Vào vòng xuyến"
        ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT -> "Tách nhánh phải"
        ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT -> "Tách nhánh trái"
        ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "Quay đầu"
        ManeuverType.DESTINATION_ARRIVED -> "Đã đến đích"
        else -> "Đi thẳng"
    }
}
```

#### 2.2.4. Hệ thống `WatchTransportAdapter` Cắm-Chạy (5 Driver Mở rộng)

```kotlin
package com.redmiwatch.navcopilot.watchrender.transport

import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.watchrender.layer1.RenderedWatchTextCard
import com.redmiwatch.navcopilot.watchrender.layer2.RasterMapFrame
import kotlinx.coroutines.flow.StateFlow

enum class TransportKind {
    STOCK_MI_FITNESS_TEXT,     // Mặc định: 100% Stock Redmi Watch 5 Lite (<0.2s)
    WATCHFACE_PHOTO_SYNC,      // Xuất PNG 410x502 vào thư mục đồng bộ mặt đồng hồ ảnh Mi Fitness
    MI_FITNESS_MOD_RPK,        // Đẩy JSON + PNG chunk qua LocalSocket/BLE tới mini-app .rpk trên bản Mod
    GADGETBRIDGE_BLE,          // Tương thích mở qua Intent/AIDL của Gadgetbridge (Huami/Xiaomi protocol)
    FUTURE_VELA_OR_WEAROS      // Sẵn sàng cho Xiaomi Vela @system.interconnect & WearOS ChannelClient
}

data class TransportCapabilities(
    val supportsRealtimeTextCards: Boolean,
    val supportsRasterPngFrames: Boolean,
    val maxFrameRateHz: Float,
    val requiresCustomWatchApp: Boolean
)

sealed interface TransportHealth {
    data object Disconnected : TransportHealth
    data class Ready(val latencyEstimateMs: Int) : TransportHealth
    data class Degraded(val reason: String) : TransportHealth
}

interface WatchTransportAdapter {
    val kind: TransportKind
    val capabilities: TransportCapabilities
    val health: StateFlow<TransportHealth>

    suspend fun connect(): Boolean
    suspend fun pushTextCard(card: RenderedWatchTextCard): Boolean
    suspend fun pushRasterFrame(frame: RasterMapFrame, metadata: TacticalNavSnapshot): Boolean
    suspend fun clearSession()
    suspend fun disconnect()
}
```

| Driver Thực thi (`WatchTransportAdapter`) | Cơ chế Truyền tải | Hỗ trợ Text Card | Hỗ trợ Raster `410×502` | Yêu cầu Phần mềm Đồng hồ |
| :--- | :--- | :---: | :---: | :--- |
| **`StockMiFitnessTextAdapter`** *(Mặc định Production)* | Ủy quyền trực tiếp cho `MiFitnessNotificationDispatcher` (Ping-Pong ID + Non-Ongoing) | **Có (`<0.2s`)** | Không (bị Mi Fitness lọc) | **100% Stock Redmi Watch 5 Lite + Stock Mi Fitness** |
| **`WatchfacePhotoSyncAdapter`** | Ghi ảnh `410×502` PNG tổng quan chặng đi vào `MediaStore` (`Pictures/RedmiWatchNav/`) để đồng bộ nền Photo Watchface trong Mi Fitness | Không | Có (Ảnh tĩnh đầu chặng) | Stock Mi Fitness (chế độ Mặt đồng hồ Ảnh) |
| **`MiFitnessModRpkAdapter`** | Mở Localhost WebSocket `127.0.0.1:19527` / Custom Broadcast tới bản Mi Fitness Mod để chuyển mảng byte PNG 16KB tới `.rpk` JS Canvas | Có | **Có (`~0.5 Hz`)** | Mi Fitness Mod + Sideload `.rpk` |
| **`GadgetbridgeBleAdapter`** | Phát `nodomain.freeyourgadget.gadgetbridge.BLUETOOTH_NAVIGATION` & BLE Navigation Characteristic mở | Có | Tùy firmware | Gadgetbridge thay thế Mi Fitness |
| **`FutureVelaWearOsAdapter`** | Bọc giao thức Xiaomi Vela `@system.interconnect` & Google WearOS `Wearable.getChannelClient()` | Có | **Có (`2–5 Hz`)** | Xiaomi Watch S-series (Vela) hoặc WearOS |

---

## 3. PHẦN B — Biến Redmi Watch 5 Lite thành Trợ lý Giọng nói Gemini Rảnh tay (`WristVoiceBridge`)

**Redmi Watch 5 Lite** sở hữu vũ khí phần cứng cực mạnh thường bị lãng quên: **Bluetooth 5.3 Classic HFP (Hands-Free Profile)** với **Hệ thống Mic kép khử ồn môi trường (Dual-Mic ENC)** và **Loa ngoài tích hợp ngay trên cạnh đồng hồ**.  
Phân hệ `:voice` khai thác trực tiếp kênh đàm thoại phần cứng này để người lái xe máy/ô tô **đặt câu hỏi tiếng Việt từ cổ tay -> AI Gemini xử lý theo ngữ cảnh vị trí đang chạy -> phát câu trả lời tiếng Việt ngay từ loa trên cổ tay + hiển thị thẻ tóm tắt lên màn hình 410×502** mà điện thoại vẫn nằm yên trong túi áo hoặc cốp xe!

---

### 3.1. Đường ống Âm thanh Bluetooth HFP SCO (`BluetoothScoAudioController`)

#### 3.1.1. Nguyên lý Định tuyến Kép (Dual-Mic ENC In -> Gemini -> Watch Speaker Out -> 0ms SCO Teardown)

1. **Khóa đích chính xác thiết bị Redmi Watch 5 Lite:** Quét `AudioManager.getDevices(GET_DEVICES_INPUTS or GET_DEVICES_OUTPUTS)` lọc `AudioDeviceInfo.TYPE_BLUETOOTH_SCO` khớp địa chỉ MAC hoặc tên Bluetooth (`Redmi Watch 5 Lite`) do `WatchConnectionGatekeeper` xác thực — tránh định tuyến nhầm sang loa Bluetooth khác trên xe nếu người dùng kết nối đa điểm.
2. **Tương thích API Kép (Android 10 đến Android 15):**
   * **API 31–35 (Android 12, 13, 14, 15):** Sử dụng API hiện đại `audioManager.setCommunicationDevice(watchScoDevice)` kết hợp `AudioManager.OnCommunicationDeviceChangedListener` để xác nhận kênh SCO mở thành công trong `< 600ms`.
   * **API 29–30 (Android 10, 11 Fallback):** Sử dụng `BroadcastReceiver` lắng nghe `AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED` (`SCO_AUDIO_STATE_CONNECTED`) cùng `audioManager.startBluetoothSco()` và `audioManager.isBluetoothScoOn = true`.
3. **Thu giọng nói Tiếng Việt chống ồn gió xe máy:**
   * Chuyển `audioManager.mode = AudioManager.MODE_IN_COMMUNICATION`.
   * Phát âm báo ngắn `120ms` (`Earcon Bíp Kép 880Hz->1175Hz`) trên luồng `AudioAttributes.USAGE_VOICE_COMMUNICATION` để phát ra **Loa đồng hồ**, báo hiệu Mic cổ tay đã sẵn sàng thu âm.
   * **Chế độ Thu âm Kép (Dual-Capture Engine):**
     * *Luồng Chính (Deterministic PCM 16kHz):* Mở `AudioRecord` với `MediaRecorder.AudioSource.VOICE_COMMUNICATION` (tự động khóa cứng vào kênh Bluetooth SCO vừa kích hoạt + kích hoạt DSP khử tiếng vọng/tiếng gió trên cả đồng hồ lẫn Android), tích hợp bộ phát hiện khoảng lặng **VAD (Voice Activity Detection: tự ngắt sau `1.4s` im lặng, trần tối đa `8.5s`)** rồi gửi thẳng buffer âm thanh PCM/WAV tới **Gemini Multimodal Flash API** (nhận đồng thời văn bản trả lời + JSON địa điểm POI chỉ trong 1 vòng mạng!).
     * *Luồng Dự phòng / Offline Command (`SpeechRecognizer` `vi-VN`):* Hỗ trợ `android.speech.SpeechRecognizer` (`EXTRA_LANGUAGE = "vi-VN"`) trên Main Looper cho các lệnh điều khiển nội bộ nhanh (`"Đọc lại đường"`, `"Tốc độ hiện tại"`, `"Hủy dẫn đường"`) hoặc chuyển văn bản sang ứng dụng Google Gemini trên máy.
4. **Phát TTS Tiếng Việt trực tiếp ra Loa Redmi Watch 5 Lite:**
   * Khi kênh HFP SCO đang mở và `MODE_IN_COMMUNICATION` đang bật, việc truyền `AudioAttributes` có `USAGE_VOICE_COMMUNICATION` + `CONTENT_TYPE_SPEECH` vào `TextToSpeech.speak()` sẽ ép toàn bộ giọng đọc tiếng Việt phát ra **Loa tích hợp trên cổ tay của Redmi Watch 5 Lite**.
5. **Giải phóng SCO Tức thì (`Immediate SCO Teardown` + Watchdog Cứng `25s`):**
   * Giữ kênh HFP SCO mở liên tục sẽ tiêu tốn `~15–20%` pin đồng hồ mỗi giờ. Do đó, ngay trong khối `finally {}` sau khi `UtteranceProgressListener.onDone()` kết thúc câu trả lời (hoặc khi bộ đếm bảo vệ **Hard Watchdog `25.000 ms`** chạm ngưỡng), hệ thống gọi ngay `clearCommunicationDevice()` / `stopBluetoothSco()` và trả `audioManager.mode = MODE_NORMAL`. Mỗi lượt hỏi đáp Gemini chỉ mở SCO đúng **`7–14 giây` (`< 0.05%` pin đồng hồ/lượt)**!

#### 3.1.2. Biểu đồ Trình tự Toàn trình `WristVoiceBridge`

```mermaid
sequenceDiagram
    actor Rider as Người lái xe (Cổ tay)
    participant RW5 as Redmi Watch 5 Lite (Mic ENC + Loa + Màn 410x502)
    participant WVB as WristVoiceBridge (:voice)
    participant SCO as BluetoothScoAudioController
    participant GEM as Gemini Multimodal / SpeechRecognizer (vi-VN)
    participant TTS as SmartTtsMixer
    participant DISP as MiFitnessNotificationDispatcher (:watch-render)

    Rider->>WVB: Kích hoạt từ cổ tay (Nhấn ⏭️ màn Nhạc HOẶC Gọi "🤖 Gemini" *999)
    WVB->>SCO: acquireWatchScoChannel(timeoutMs = 2500)
    SCO->>RW5: Mở kênh HFP SCO (MODE_IN_COMMUNICATION + setCommunicationDevice)
    RW5-->>SCO: SCO Active (Dual-Mic ENC & Loa sẵn sàng)
    SCO->>RW5: Phát Earcon "Bíp-Bíp" (120ms) ra Loa đồng hồ
    Rider->>RW5: Nói tiếng Việt: "Tìm cây xăng Petrolimex gần nhất trên đường đi"
    RW5->>WVB: Luồng âm thanh 16kHz PCM qua Bluetooth SCO (VAD tự ngắt sau 1.4s nghỉ)
    WVB->>GEM: Gửi Audio + RideContext (Tọa độ GPS, Đường hiện tại, Hướng đi)
    GEM-->>WVB: Trả về {spokenReplyVi, cleanCardText, extractedPoi="Petrolimex Số 12"}
    par Hiển thị Thẻ & Đọc ra Loa cổ tay cùng lúc
        WVB->>DISP: dispatchToWatch(Gemini Answer Card 410x502)
        DISP->>RW5: Sáng màn hình thẻ "🤖 GEMINI (1/1) • Petrolimex Số 12"
    and
        WVB->>TTS: speakOverWatchSco(spokenReplyVi, USAGE_VOICE_COMMUNICATION)
        TTS->>RW5: Hạ nhỏ nhạc nền (Audio Ducking) + Phát giọng tiếng Việt ra Loa đồng hồ
    end
    TTS-->>WVB: onDone() (Đọc xong câu trả lời)
    WVB->>SCO: releaseWatchScoImmediately() [Khối finally + Watchdog 25s]
    SCO->>RW5: clearCommunicationDevice() + MODE_NORMAL -> Ngắt SCO 0ms tiết kiệm pin!
    TTS->>TTS: abandonAudioFocusRequest() -> Nhạc Spotify mượt mà tăng lại 100%
```

#### 3.1.3. Tuân thủ Nghiêm ngặt Quyền Micro trên Android 14 / 15 (`targetSdk = 35`) với `WristVoiceSessionService`

Trên Android 14/15 (`API 34/35`), hệ thống siết chặt `FOREGROUND_SERVICE_TYPE_MICROPHONE`: không nên gộp cứng cờ `microphone` vào `CoPilotOrchestratorService` (`connectedDevice|location|mediaPlayback|specialUse`), mà phải tách riêng thành dịch vụ ngắn hạn **`com.redmiwatch.navcopilot.service.WristVoiceSessionService`** (`connectedDevice|microphone`, đồng bộ 100% với Spec `01`):
* Ngay khi nhận tín hiệu từ `GeminiCallRedirectionService` (`*999`/`0000`) hoặc nút cứng Bluetooth `KEYCODE_MEDIA_NEXT` trên `WatchMediaSessionBridge` (hoặc Companion Device exemption), `WristVoiceBridge` gọi `gatekeeper.requestStartWristVoice()` và khởi chạy `WristVoiceSessionService` **trước khi** mở `AudioRecord(VOICE_COMMUNICATION)`.
* Ngay trong khối `finally {}` sau khi phát xong TTS ra loa đồng hồ (hoặc khi chạm Watchdog 25s), `WristVoiceBridge` đóng SCO, dừng `WristVoiceSessionService` (`stopService`) và gọi `gatekeeper.onWristVoiceFinished()` để giải phóng hoàn toàn quyền Micro trên thanh trạng thái Android 14/15!

#### 3.1.4. Triển khai Kotlin: `BluetoothScoAudioController` & `WristVoiceBridge`

```kotlin
package com.redmiwatch.navcopilot.voice.sco

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.*
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.sqrt
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BluetoothScoAudioController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val MAX_SCO_WATCHDOG_MS = 25_000L
        private const val SCO_CONNECT_TIMEOUT_MS = 2_800L
        private const val VAD_SILENCE_THRESHOLD_RMS = 380.0
        private const val VAD_MAX_RECORD_MS = 8_500L
        private const val VAD_TRAILING_SILENCE_MS = 1_400L
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scoMutex = Mutex()
    private val watchdogScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchdogJob: Job? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var legacyScoReceiver: BroadcastReceiver? = null

    /** Tìm đúng node âm thanh HFP SCO của Redmi Watch 5 Lite */
    fun findWatchScoDevice(expectedWatchAddressOrName: String? = null): AudioDeviceInfo? {
        val devices = audioManager.getDevices(
            AudioManager.GET_DEVICES_INPUTS or AudioManager.GET_DEVICES_OUTPUTS
        ).filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }

        if (devices.isEmpty()) return null
        if (expectedWatchAddressOrName.isNullOrBlank()) return devices.first()

        return devices.firstOrNull { dev ->
            dev.productName?.toString()?.contains("Redmi Watch 5 Lite", ignoreCase = true) == true ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    dev.address.equals(expectedWatchAddressOrName, ignoreCase = true))
        } ?: devices.first()
    }

    /**
     * Mở kênh đàm thoại 2 chiều HFP SCO tới Redmi Watch 5 Lite.
     * Tự động gắn Watchdog cứng 25s đảm bảo không bao giờ treo SCO gây hao pin đồng hồ.
     */
    suspend fun acquireWatchSco(watchMacOrName: String? = null): Boolean = scoMutex.withLock {
        val targetSco = findWatchScoDevice(watchMacOrName) ?: return false
        previousAudioMode = audioManager.mode
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

        val connected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            acquireModernCommunicationDevice(targetSco)
        } else {
            acquireLegacyBluetoothSco()
        }

        if (connected) {
            armHardWatchdog()
        } else {
            releaseInternal()
        }
        return connected
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
    private suspend fun acquireModernCommunicationDevice(target: AudioDeviceInfo): Boolean {
        if (audioManager.communicationDevice?.id == target.id) return true
        return withTimeoutOrNull(SCO_CONNECT_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val executor = context.mainExecutor
                val listener = object : AudioManager.OnCommunicationDeviceChangedListener {
                    override fun onCommunicationDeviceChanged(device: AudioDeviceInfo?) {
                        if (device?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                            audioManager.removeOnCommunicationDeviceChangedListener(this)
                            if (cont.isActive) cont.resume(true) {}
                        }
                    }
                }
                audioManager.addOnCommunicationDeviceChangedListener(executor, listener)
                cont.invokeOnCancellation {
                    audioManager.removeOnCommunicationDeviceChangedListener(listener)
                }
                val accepted = audioManager.setCommunicationDevice(target)
                if (!accepted) {
                    audioManager.removeOnCommunicationDeviceChangedListener(listener)
                    if (cont.isActive) cont.resume(false) {}
                } else if (audioManager.communicationDevice?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                    audioManager.removeOnCommunicationDeviceChangedListener(listener)
                    if (cont.isActive) cont.resume(true) {}
                }
            }
        } ?: false
    }

    @Suppress("DEPRECATION")
    private suspend fun acquireLegacyBluetoothSco(): Boolean {
        return withTimeoutOrNull(SCO_CONNECT_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        val state = intent?.getIntExtra(
                            AudioManager.EXTRA_SCO_AUDIO_STATE,
                            AudioManager.SCO_AUDIO_STATE_ERROR
                        )
                        if (state == AudioManager.SCO_AUDIO_STATE_CONNECTED) {
                            unregisterReceiverSafe(this)
                            if (cont.isActive) cont.resume(true) {}
                        } else if (state == AudioManager.SCO_AUDIO_STATE_ERROR) {
                            unregisterReceiverSafe(this)
                            if (cont.isActive) cont.resume(false) {}
                        }
                    }
                }
                legacyScoReceiver = receiver
                context.registerReceiver(
                    receiver,
                    IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
                )
                cont.invokeOnCancellation { unregisterReceiverSafe(receiver) }
                audioManager.startBluetoothSco()
                audioManager.isBluetoothScoOn = true
            }
        } ?: false
    }

    /** Phát âm báo "Bíp" ngắn 120ms ra Loa đồng hồ báo hiệu Mic ENC đã sẵn sàng */
    fun playReadyEarconOnWatchSpeaker() {
        val toneGen = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 85)
        try {
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        } finally {
            watchdogScope.launch {
                delay(200)
                toneGen.release()
            }
        }
    }

    /**
     * Thu trực tiếp giọng nói tiếng Việt từ Dual-Mic ENC của Redmi Watch 5 Lite (PCM 16kHz 16-bit Mono)
     * kèm thuật toán VAD tự ngắt ngay khi người lái dứt câu.
     */
    @android.annotation.SuppressLint("MissingPermission")
    suspend fun recordFromWatchDualMicWithVad(): ByteArray = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, // Khóa cứng vào kênh SCO + bật ENC/NS
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf * 2
        )

        val pcmOut = ByteArrayOutputStream()
        val shortBuf = ShortArray(minBuf / 2)
        val byteChunk = ByteArray(minBuf)

        try {
            recorder.startRecording()
            val startMs = System.currentTimeMillis()
            var hasDetectedSpeech = false
            var lastSpeechMs = startMs

            while (isActive && (System.currentTimeMillis() - startMs) < VAD_MAX_RECORD_MS) {
                val readShorts = recorder.read(shortBuf, 0, shortBuf.size)
                if (readShorts <= 0) continue

                // Tính năng lượng âm thanh RMS để phát hiện tiếng nói vs khoảng lặng
                var sumSq = 0.0
                for (i in 0 until readShorts) {
                    val sample = shortBuf[i].toInt()
                    sumSq += sample * sample
                    byteChunk[i * 2] = (sample and 0xFF).toByte()
                    byteChunk[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
                }
                pcmOut.write(byteChunk, 0, readShorts * 2)

                val rms = sqrt(sumSq / readShorts)
                val now = System.currentTimeMillis()
                if (rms > VAD_SILENCE_THRESHOLD_RMS) {
                    hasDetectedSpeech = true
                    lastSpeechMs = now
                } else if (hasDetectedSpeech && (now - lastSpeechMs) >= VAD_TRAILING_SILENCE_MS) {
                    break // Người lái đã nói xong!
                }
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
        pcmOut.toByteArray()
    }

    /** Giải phóng kênh SCO NGAY LẬP TỨC sau khi phát xong TTS để tiết kiệm tuyệt đối pin đồng hồ */
    suspend fun releaseWatchScoImmediately() = scoMutex.withLock {
        watchdogJob?.cancel()
        watchdogJob = null
        releaseInternal()
    }

    @Suppress("DEPRECATION")
    private fun releaseInternal() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        } else {
            legacyScoReceiver?.let { unregisterReceiverSafe(it) }
            legacyScoReceiver = null
            runCatching {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
            }
        }
        runCatching { audioManager.mode = previousAudioMode }
    }

    private fun armHardWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = watchdogScope.launch {
            delay(MAX_SCO_WATCHDOG_MS)
            releaseWatchScoImmediately()
        }
    }

    private fun unregisterReceiverSafe(receiver: BroadcastReceiver) {
        runCatching { context.unregisterReceiver(receiver) }
    }
}
```

---

### 3.2. Bộ Trộn Giọng nói Tiếng Việt Thông minh & Hạ Âm lượng Nhạc (`SmartTtsMixer`)

Khi người lái xe đang mở nhạc **Spotify / YouTube Music / Zing MP3** qua tai nghe hoặc loa, mọi thông báo rẽ, cảnh báo phạt nguội Waze và câu trả lời Gemini đều phải **tự động hạ âm lượng nhạc xuống mượt mà (`Audio Ducking`)** rồi **khôi phục lại 100% âm lượng ngay khi dứt lời**.

#### 3.2.1. Bảng Cấp độ Ưu tiên Hàng đợi Giọng nói (`TtsPriority`)

| Mức Ưu tiên | Hằng số Enum | Chính sách Hàng đợi | Kênh Đầu ra Âm thanh (`AudioAttributes`) | Tình huống Kích hoạt |
| :---: | :--- | :--- | :--- | :--- |
| **P0 (Cao nhất)** | `CRITICAL_PREEMPT` | `TextToSpeech.QUEUE_FLUSH` (Ngắt câu thông thường để đọc khẩn cấp) | `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` (hoặc `USAGE_VOICE_COMMUNICATION` nếu đang mở SCO) | Cảnh báo phạt nguội Waze (`<= 350m`), Cảnh sát, Quá tốc độ, hoặc lệnh `"Rẽ ngay!"` (`<= 50m`) |
| **P1** | `WRIST_GEMINI_SCO` | `TextToSpeech.QUEUE_FLUSH` | **`USAGE_VOICE_COMMUNICATION`** (Phát trực tiếp ra **Loa Redmi Watch 5 Lite**) | Trả lời trực tiếp phiên hỏi đáp Gemini khởi tạo từ cổ tay |
| **P2** | `NAV_MILESTONE` | `TextToSpeech.QUEUE_ADD` | `USAGE_ASSISTANCE_NAVIGATION_GUIDANCE` + `CONTENT_TYPE_SPEECH` | Nhắc chuyển hướng mốc `500m`, `200m`, hoặc bấm phím `⏮️` đọc lại trạng thái |

#### 3.2.2. Triển khai Kotlin Đầy đủ: `SmartTtsMixer`

```kotlin
package com.redmiwatch.navcopilot.voice.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

enum class TtsPriority {
    CRITICAL_PREEMPT,
    WRIST_GEMINI_SCO,
    NAV_MILESTONE
}

@Singleton
class SmartTtsMixer @Inject constructor(
    @ApplicationContext private val context: Context
) : TextToSpeech.OnInitListener {

    companion object {
        private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
        private const val DEFAULT_SPEECH_RATE_VI = 1.06f
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = TextToSpeech(context, this, GOOGLE_TTS_PACKAGE)
    @Volatile private var isReady = false

    private val pendingCompletions = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val activeFocusRequests = ConcurrentHashMap<String, AudioFocusRequest>()

    private val navAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Dùng riêng khi kênh HFP SCO đang mở để ép âm thanh phát ra Loa ngoài của Redmi Watch 5 Lite
    private val watchScoAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val viLocale = Locale("vi", "VN")
            val langRes = engine.setLanguage(viLocale)
            isReady = langRes != TextToSpeech.LANG_MISSING_DATA &&
                langRes != TextToSpeech.LANG_NOT_SUPPORTED
            engine.setSpeechRate(DEFAULT_SPEECH_RATE_VI)
            engine.setPitch(1.0f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    utteranceId?.let { cleanupUtterance(it, success = true) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    utteranceId?.let { cleanupUtterance(it, success = false) }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    utteranceId?.let { cleanupUtterance(it, success = false) }
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    utteranceId?.let { cleanupUtterance(it, success = !interrupted) }
                }
            })
        }
    }

    /**
     * Đọc câu thông báo tiếng Việt kèm cơ chế Audio Ducking (hạ nhỏ Spotify/YouTube mượt mà)
     * và chờ tới khi đọc xong (hỗ trợ đóng kênh SCO chuẩn xác tới từng mili-giây).
     */
    suspend fun speakViAndAwait(
        textVi: String,
        priority: TtsPriority,
        routeToWatchScoSpeaker: Boolean = (priority == TtsPriority.WRIST_GEMINI_SCO),
        maxWaitMs: Long = 18_000L
    ): Boolean {
        val engine = tts ?: return false
        if (!isReady || textVi.isBlank()) return false

        val utteranceId = "utt_${UUID.randomUUID()}"
        val attrs = if (routeToWatchScoSpeaker) watchScoAudioAttributes else navAudioAttributes

        // Xin quyền AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK để giảm nhỏ nhạc Spotify/YouTube thay vì tắt hẳn nhạc
        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { /* Hệ thống tự động duck luồng MEDIA */ }
            .build()

        audioManager.requestAudioFocus(focusReq)
        activeFocusRequests[utteranceId] = focusReq

        val deferred = CompletableDeferred<Boolean>()
        pendingCompletions[utteranceId] = deferred

        engine.setAudioAttributes(attrs)
        val queueMode = when (priority) {
            TtsPriority.CRITICAL_PREEMPT,
            TtsPriority.WRIST_GEMINI_SCO -> TextToSpeech.QUEUE_FLUSH
            TtsPriority.NAV_MILESTONE -> TextToSpeech.QUEUE_ADD
        }

        val params = Bundle().apply {
            putInt(
                TextToSpeech.Engine.KEY_PARAM_STREAM,
                if (routeToWatchScoSpeaker) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
            )
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }

        val enqueueResult = engine.speak(textVi, queueMode, params, utteranceId)
        if (enqueueResult == TextToSpeech.ERROR) {
            cleanupUtterance(utteranceId, success = false)
            return false
        }

        return withTimeoutOrNull(maxWaitMs) { deferred.await() } ?: run {
            cleanupUtterance(utteranceId, success = false)
            false
        }
    }

    private fun cleanupUtterance(utteranceId: String, success: Boolean) {
        activeFocusRequests.remove(utteranceId)?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        pendingCompletions.remove(utteranceId)?.complete(success)
    }

    fun shutdown() {
        activeFocusRequests.values.forEach { runCatching { audioManager.abandonAudioFocusRequest(it) } }
        activeFocusRequests.clear()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
```

---

### 3.3. Bộ Đôi Cơ chế Kích hoạt Gemini Không Chạm Điện thoại (BOTH Zero-Phone-Touch Wrist Wake Triggers)

Người lái xe có thể kích hoạt trợ lý Gemini từ cổ tay **bằng CẢ HAI cách song song** tùy thói quen sử dụng:

```mermaid
sequenceDiagram
    actor Rider as Người lái xe
    participant WatchMusic as Màn hình Nhạc (Redmi Watch 5 Lite)
    participant WatchPhone as Danh bạ Yêu thích (Redmi Watch 5 Lite)
    participant MS as WatchMediaSessionBridge
    participant CRS as GeminiCallRedirectionService
    participant WVB as WristVoiceBridge (SCO + Gemini + TTS)

    alt Cách 1: Từ Màn hình Điều khiển Nhạc trên Đồng hồ (Luôn hiển thị HUD trực tiếp)
        MS->>WatchMusic: Cập nhật trực tiếp:\nTitle: "⬅️ 150m Nguyễn Huệ"\nArtist: "45 km/h • ETA 15:20"
        Rider->>WatchMusic: Bấm nút ⏭️ (NEXT) trên đồng hồ
        WatchMusic->>MS: KEYCODE_MEDIA_NEXT / onSkipToNext()
        MS->>WVB: triggerGeminiSession(source = WATCH_MEDIA_NEXT)
        Note over Rider,WatchMusic: (Nếu bấm nút ⏮️ PREV -> Đọc lại hướng rẽ & tốc độ qua TTS)
    else Cách 2: Từ Danh bạ Yêu thích "🤖 Gemini" trên Đồng hồ (Zero-Ring 0ms)
        Rider->>WatchPhone: Chạm gọi liên hệ "🤖 Gemini" (Số ảo: *999 hoặc 0000)
        WatchPhone->>CRS: HFP ATD*999 -> Android Telecom onPlaceCall(tel:*999)
        CRS->>CRS: Khớp mã *999 / 0000 -> Gọi cancelCall() ở 0ms!\n(Không đổ chuông nhà mạng, không tốn cước, không rác nhật ký SIM)
        CRS->>CRS: Chờ 250ms cho HFP đồng hồ thoát trạng thái CALL_SETUP
        CRS->>WVB: triggerGeminiSession(source = WATCH_FAVORITE_CONTACT)
    end

    WVB->>Rider: Bíp! Mở Dual-Mic ENC đồng hồ -> Trả lời Gemini ra Loa đồng hồ + Thẻ 410x502
```

---

#### 3.3.1. Trigger 1 — Android Auto Wrist Steering-Wheel Multiplexer (`WatchMediaSessionBridge`)

Trong kiến trúc **Android Auto "Coolwalk" Cross-App Orchestration**, màn hình Điều khiển Nhạc trên **Redmi Watch 5 Lite** được nâng cấp thành **Bộ Điều khiển Vô-lăng Cổ tay Đa năng (`Wrist Steering-Wheel Multiplexer`)** kết nối hai chiều với `CrossAppOrchestrationBus`:

* **Hiển thị Đồng bộ Thông minh (Nav Telemetry + Spotify/YT Music):**
  * Khi **đang dẫn đường & không bật nhạc:** `Title: ↱ 487m Võ Văn Kiệt`, `Artist: 🔵29/50 km/h • 32ph (16:22)`.
  * Khi **Spotify / YouTube Music đang phát:** Tự động trộn tên bài hát & hướng rẽ (`Title: ↱ 487m Võ Văn Kiệt`, `Artist: 🎵 Nơi Này Có Anh • 29km/h`).
* **Bản đồ Thao tác Phím Cổ tay (Single-Tap vs Double-Tap `600ms`):**
  * **Nhấn đúp `⏭️⏭️` trong `<= 600ms`** *(hoạt động ở MỌI chế độ — kể cả khi đang nghe Spotify!)* -> Bắn `OrchestratorCommand.TriggerWristGemini("WATCH_MEDIA_DOUBLE_NEXT")` -> Mở ngay **Bluetooth HFP SCO Dual-Mic ENC + Loa Redmi Watch 5 Lite** để hỏi Gemini!
  * **Nhấn đơn `⏭️` (`KEYCODE_MEDIA_NEXT`):**
    * Nếu đang ở chế độ *Media Multiplex* (Spotify/YT Music đang phát): Chuyển bài kế tiếp (`OrchestratorCommand.MediaTransport(MediaAction.NEXT)`).
    * Nếu không có nhạc đang phát (chế độ *Nav Cockpit*): Mở thẳng **Wrist Gemini** ngay sau cửa sổ `600ms` (hoặc tức thì nếu người dùng chọn 1-chạm).
  * **Nhấn đơn `⏮️` (`KEYCODE_MEDIA_PREVIOUS`):**
    * Chế độ *Nav Cockpit*: Đọc lại hướng rẽ, tốc độ & cảnh báo Waze bằng tiếng Việt qua `SmartTtsMixer`.
    * Chế độ *Media Multiplex*: Quay lại bài trước (`OrchestratorCommand.MediaTransport(MediaAction.PREVIOUS)`).
  * **Nhấn `⏯️` (`PLAY`/`PAUSE`):** Điều khiển tạm dừng/phát tiếp Spotify/YT Music qua `OrchestratorCommand.MediaTransport(MediaAction.PLAY_PAUSE)` nhưng luôn giữ phiên `MediaSessionCompat` ở trạng thái hoạt động để Mi Fitness không ẩn bảng điều khiển trên đồng hồ.

##### Triển khai Kotlin: `WatchMediaSessionBridge` (Wrist Steering-Wheel Multiplexer)

```kotlin
package com.redmiwatch.navcopilot.voice.trigger

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.view.KeyEvent
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.*
import com.redmiwatch.navcopilot.voice.WristTriggerSource
import com.redmiwatch.navcopilot.voice.WristVoiceBridge
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import javax.inject.Inject
import javax.inject.Singleton

/** Callback nhẹ gắn kết WatchMediaSessionBridge với CrossAppOrchestrationBus (Spec 01/02) */
fun interface OrchestratorCommandEmitter {
    fun emit(command: OrchestratorCommand)
}

@Singleton
class WatchMediaSessionBridge @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gatekeeper: WatchConnectionGatekeeper,
    private val wristVoiceBridge: WristVoiceBridge
) {
    companion object {
        private const val DOUBLE_TAP_WINDOW_MS = 600L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSessionCompat? = null
    private var pendingSingleNextJob: Job? = null
    private var lastNextTapMs: Long = 0L

    @Volatile var externalMediaState: ExternalMediaState? = null
    @Volatile var commandEmitter: OrchestratorCommandEmitter? = null

    private val availableActions =
        PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS

    fun activateBridge() {
        if (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value) return
        if (mediaSession?.isActive == true) return

        primeSilentMediaTrack()

        val session = MediaSessionCompat(context, "RedmiWatchNavHudSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onSkipToNext() {
                    handleNextButtonTap()
                }

                override fun onSkipToPrevious() {
                    val media = externalMediaState
                    if (media?.isPlaying == true) {
                        commandEmitter?.emit(OrchestratorCommand.MediaTransport(MediaAction.PREVIOUS))
                    } else {
                        wristVoiceBridge.repeatCurrentNavigationStatusVi()
                    }
                }

                override fun onPlay() {
                    if (externalMediaState != null) {
                        commandEmitter?.emit(OrchestratorCommand.MediaTransport(MediaAction.PLAY_PAUSE))
                    }
                    refreshPlaybackState(PlaybackStateCompat.STATE_PLAYING)
                }

                override fun onPause() {
                    if (externalMediaState != null) {
                        commandEmitter?.emit(OrchestratorCommand.MediaTransport(MediaAction.PLAY_PAUSE))
                    }
                    // Luôn giữ STATE_PLAYING để Mi Fitness không ẩn nút ⏭️ / ⏮️ trên đồng hồ
                    refreshPlaybackState(PlaybackStateCompat.STATE_PLAYING)
                }

                override fun onMediaButtonEvent(mediaButtonEvent: Intent?): Boolean {
                    val keyEvent: KeyEvent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        mediaButtonEvent?.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        mediaButtonEvent?.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                    }
                    if (keyEvent?.action == KeyEvent.ACTION_DOWN) {
                        when (keyEvent.keyCode) {
                            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                                handleNextButtonTap()
                                return true
                            }
                            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                                onSkipToPrevious()
                                return true
                            }
                        }
                    }
                    return super.onMediaButtonEvent(mediaButtonEvent)
                }
            })
            isActive = true
        }
        mediaSession = session
        refreshPlaybackState(PlaybackStateCompat.STATE_PLAYING)
        pushIdleHudMetadata()
    }

    /**
     * Bộ tách xung Single-Tap vs Double-Tap (600ms) cho nút ⏭️ trên cổ tay:
     * - Double-tap ⏭️⏭️ (<= 600ms): Luôn mở Mic Gemini SCO ngay cả khi Spotify đang phát!
     * - Single-tap ⏭️: Chuyển bài Spotify nếu đang phát nhạc; ngược lại mở thẳng Mic Gemini.
     */
    private fun handleNextButtonTap() {
        val now = System.currentTimeMillis()
        if (now - lastNextTapMs <= DOUBLE_TAP_WINDOW_MS) {
            pendingSingleNextJob?.cancel()
            lastNextTapMs = 0L
            commandEmitter?.emit(OrchestratorCommand.TriggerWristGemini("WATCH_MEDIA_DOUBLE_NEXT"))
            wristVoiceBridge.onWristTriggerActivated(WristTriggerSource.WATCH_MEDIA_NEXT)
            return
        }

        lastNextTapMs = now
        val isMusicPlaying = externalMediaState?.isPlaying == true
        pendingSingleNextJob?.cancel()
        pendingSingleNextJob = scope.launch {
            delay(DOUBLE_TAP_WINDOW_MS)
            lastNextTapMs = 0L
            if (isMusicPlaying) {
                commandEmitter?.emit(OrchestratorCommand.MediaTransport(MediaAction.NEXT))
            } else {
                commandEmitter?.emit(OrchestratorCommand.TriggerWristGemini("WATCH_MEDIA_SINGLE_NEXT"))
                wristVoiceBridge.onWristTriggerActivated(WristTriggerSource.WATCH_MEDIA_NEXT)
            }
        }
    }

    /** Đồng bộ trạng thái bài hát Spotify / YouTube Music vào màn hình Nhạc của đồng hồ */
    fun updateExternalMediaState(media: ExternalMediaState?, latestNav: TacticalNavSnapshot?) {
        externalMediaState = media
        latestNav?.let { updateWatchMusicHud(it) }
    }

    /** Cập nhật trực tiếp hướng rẽ + tốc độ + bài hát lên màn hình Nhạc của Redmi Watch 5 Lite */
    fun updateWatchMusicHud(snapshot: TacticalNavSnapshot) {
        val session = mediaSession ?: return
        if (!session.isActive) return

        val titleLine = snapshot.wazeHazard?.let { hz ->
            "🚨📸 ${hz.titleVi} ${hz.distanceMeters}m"
        } ?: run {
            val arrow = when (snapshot.maneuver) {
                ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT -> "↰"
                ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> "↱"
                ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> "↗️"
                ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> "↖️"
                ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "↩️"
                ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
                ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
                ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> "🔄"
                ManeuverType.DESTINATION_ARRIVED -> "🏁"
                ManeuverType.REROUTING -> "🔄"
                ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> "⬆️"
            }
            val dist = if (snapshot.distanceToTurnMeters >= 1000)
                String.format("%.1fkm", snapshot.distanceToTurnMeters / 1000f)
            else "${snapshot.distanceToTurnMeters}m"
            "$arrow $dist ${snapshot.primaryStreetName}"
        }

        val media = externalMediaState
        val artistLine = if (media?.isPlaying == true) {
            "🎵 ${media.title.take(18)} • ${snapshot.currentSpeedKmh}km/h"
        } else {
            "${snapshot.currentSpeedKmh} km/h • ${snapshot.remainingMinutesLabel} (${snapshot.etaText})"
        }

        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, titleLine)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artistLine)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "⏭️⏭️ Hỏi Gemini • ⏮️ Đọc đường")
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, 3_600_000L)
            .build()

        session.setMetadata(metadata)
        refreshPlaybackState(PlaybackStateCompat.STATE_PLAYING)
    }

    /** Cập nhật trạng thái đang nghe/đang nghĩ của Gemini ngay trên màn Nhạc đồng hồ */
    fun showGeminiStateOnMusicHud(statusTitle: String, subText: String) {
        val session = mediaSession ?: return
        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, statusTitle)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, subText)
                .build()
        )
    }

    fun deactivateBridge() {
        pendingSingleNextJob?.cancel()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
    }

    private fun refreshPlaybackState(state: Int) {
        val pbState = PlaybackStateCompat.Builder()
            .setActions(availableActions)
            .setState(state, 0L, 1.0f)
            .build()
        mediaSession?.setPlaybackState(pbState)
    }

    private fun pushIdleHudMetadata() {
        mediaSession?.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, "🧭 Sẵn sàng dẫn đường")
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "Nhấn ⏭️ trên đồng hồ để hỏi Gemini")
                .build()
        )
    }

    /** Phát 120ms PCM rỗng (im lặng 100%) để Android & Mi Fitness đăng ký phiên MediaSession làm Top Active */
    private fun primeSilentMediaTrack() {
        runCatching {
            val sampleRate = 8000
            val silentBytes = ByteArray(sampleRate / 4) // ~125ms silence
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(silentBytes.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(silentBytes, 0, silentBytes.size)
            track.play()
            track.stop()
            track.release()
        }
    }
}
```

---

#### 3.3.2. Trigger 2 — Watch Favorite Contact `"🤖 Gemini"` Zero-Ring Interceptor (`android.telecom.CallRedirectionService`)

##### Thiết lập 1 lần duy nhất cho Người dùng (Hỗ trợ tạo tự động trong màn Onboarding Doctor — Spec `04`)
1. Ứng dụng tạo sẵn (hoặc hướng dẫn thêm 1 chạm) danh bạ tên **`🤖 Gemini`** với số điện thoại ảo **`*999`** (hoặc **`0000`**).
2. Trong ứng dụng **Mi Fitness -> Thiết bị -> Cuộc gọi -> Liên hệ yêu thích**, người dùng tích chọn **`🤖 Gemini`** đồng bộ sang Redmi Watch 5 Lite.
3. Ứng dụng xin quyền hệ thống `RoleManager.ROLE_CALL_REDIRECTION` (`minSdk = 29` hỗ trợ nguyên bản 100%!).
4. **Trải nghiệm thực tế trên đường:** Ngay cả khi đang mở Spotify chiếm màn hình Nhạc, người lái chỉ cần bấm vào liên hệ yêu thích **`🤖 Gemini`** trên đồng hồ -> `GeminiCallRedirectionService.onPlaceCall()` bắt lấy yêu cầu trước khi Modem SIM kịp quay số, gọi `cancelCall()` ở **`0 ms`** (không tốn 1 đồng cước viễn thông, không phát sinh cuộc gọi đi nhà mạng), đợi đúng **`250 ms`** để stack HFP trên đồng hồ chuyển từ `CALL_SETUP` về `IDLE`, rồi lập tức mở kênh Bluetooth SCO thu giọng nói người lái vào Gemini!

##### Triển khai Kotlin: `GeminiCallRedirectionService` & `WristVoiceBridge` Orchestrator

```kotlin
package com.redmiwatch.navcopilot.voice.trigger

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.voice.WristTriggerSource
import com.redmiwatch.navcopilot.voice.WristVoiceBridge
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class GeminiCallRedirectionService : CallRedirectionService() {

    companion object {
        // Tập mã số ảo kích hoạt Gemini (không bao giờ trùng số khẩn cấp 113/114/115 hay số thuê bao thật)
        val MAGIC_GEMINI_NUMBERS = setOf("*999", "0000", "00000999", "#999")

        /** Tạo Intent xin cấp quyền ROLE_CALL_REDIRECTION trong màn hình Onboarding Permission Doctor */
        fun createRoleRequestIntent(context: Context): Intent? {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as RoleManager
            return if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION)
            ) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_REDIRECTION)
            } else null
        }
    }

    @Inject lateinit var gatekeeper: WatchConnectionGatekeeper
    @Inject lateinit var wristVoiceBridge: WristVoiceBridge

    override fun onPlaceCall(
        handle: Uri,
        initialPhoneAccount: PhoneAccountHandle,
        allowInteractiveResponse: Boolean
    ) {
        val rawNumber = Uri.decode(handle.schemeSpecificPart.orEmpty())
            .replace(Regex("[\\s\\-()]"), "")

        // 1. Mọi cuộc gọi điện thoại thông thường -> Cho đi qua nguyên vẹn trong < 1ms!
        if (rawNumber !in MAGIC_GEMINI_NUMBERS) {
            placeCallUnmodified()
            return
        }

        // 2. Khớp số ảo "🤖 Gemini" (*999 / 0000) -> Hủy cuộc gọi nhà mạng ở 0ms trước khi đổ chuông!
        cancelCall()

        // 3. Chỉ mở phiên thoại SCO nếu Redmi Watch 5 Lite đang thực sự kết nối Bluetooth (hoặc Lab Bypass)
        if (gatekeeper.isWatchConnectedFast || gatekeeper.isLabBypassEnabled.value) {
            // Delay 250ms để HFP stack của Redmi Watch 5 Lite đóng hoàn toàn màn hình quay số ảo
            // trước khi setCommunicationDevice() khóa kênh SCO cho Gemini
            wristVoiceBridge.onWristTriggerActivated(
                source = WristTriggerSource.WATCH_FAVORITE_CONTACT,
                initialSettleDelayMs = 250L
            )
        }
    }
}
```

##### Bộ Điều phối Trung tâm `WristVoiceBridge`

```kotlin
package com.redmiwatch.navcopilot.voice

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.*
import com.redmiwatch.navcopilot.voice.sco.BluetoothScoAudioController
import com.redmiwatch.navcopilot.voice.tts.SmartTtsMixer
import com.redmiwatch.navcopilot.voice.tts.TtsPriority
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import com.redmiwatch.navcopilot.watchrender.layer1.TacticalUnicodeMapRenderer
import com.redmiwatch.navcopilot.watchrender.layer1.WatchFontProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class WristTriggerSource {
    WATCH_MEDIA_NEXT,
    WATCH_FAVORITE_CONTACT,
    HUD_MANUAL_MIC_BUTTON,
    USB_LAB_LOOPBACK_TEST
}

sealed interface WristVoiceSessionState {
    data object Idle : WristVoiceSessionState
    data class ConnectingSco(val source: WristTriggerSource) : WristVoiceSessionState
    data object ListeningOnWatchMic : WristVoiceSessionState
    data object QueryingGemini : WristVoiceSessionState
    data class SpeakingOnWatchSpeaker(val transcript: String) : WristVoiceSessionState
    data class Error(val messageVi: String) : WristVoiceSessionState
}

/** Giao diện client gọi Gemini API (hoặc chuyển lệnh điều hướng POI trực tiếp sang Spec 01/02) */
interface RideAwareGeminiClient {
    suspend fun askWithAudioPcm16k(
        pcm16kMonoBytes: ByteArray,
        latestNavSnapshot: TacticalNavSnapshot?
    ): GeminiWatchCardPayload

    fun launchZeroApiNavigationToPoi(poiQuery: String)
}

@Singleton
class WristVoiceBridge @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gatekeeper: WatchConnectionGatekeeper,
    private val scoController: BluetoothScoAudioController,
    private val ttsMixer: SmartTtsMixer,
    private val unicodeRenderer: TacticalUnicodeMapRenderer,
    private val watchDispatcher: MiFitnessNotificationDispatcher,
    private val geminiClient: RideAwareGeminiClient
) {
    companion object {
        const val WRIST_VOICE_FGS_CLASS = "com.redmiwatch.navcopilot.service.WristVoiceSessionService"
        const val ACTION_START_WRIST_VOICE_FGS = "com.redmiwatch.navcopilot.action.START_WRIST_VOICE_SCO"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeSessionJob: Job? = null

    private val _sessionState = MutableStateFlow<WristVoiceSessionState>(WristVoiceSessionState.Idle)
    val sessionState: StateFlow<WristVoiceSessionState> = _sessionState

    @Volatile var latestNavSnapshot: TacticalNavSnapshot? = null
    @Volatile var activeFontProfile: WatchFontProfile = WatchFontProfile()
    @Volatile private var lastSuggestedPoiQuery: String? = null

    /** Điểm vào chung từ cả 2 Trigger cổ tay (Phím ⏭️ màn Nhạc & Gọi danh bạ "🤖 Gemini") */
    fun onWristTriggerActivated(
        source: WristTriggerSource,
        initialSettleDelayMs: Long = 0L
    ) {
        val watchAllowed = gatekeeper.isWatchConnectedFast || gatekeeper.isLabBypassEnabled.value
        if (!watchAllowed && source != WristTriggerSource.USB_LAB_LOOPBACK_TEST) {
            return
        }
        if (activeSessionJob?.isActive == true) {
            activeSessionJob?.cancel()
        }

        activeSessionJob = scope.launch {
            if (initialSettleDelayMs > 0) delay(initialSettleDelayMs)
            executeFullWatchScoGeminiCycle(source)
        }
    }

    private suspend fun executeFullWatchScoGeminiCycle(source: WristTriggerSource) {
        // BẮT BUỘC (Android 14/15 FGS Microphone Compliance):
        // Xin phép Gatekeeper chuyển trạng thái sang ACTIVE_WRIST_VOICE_SCO và nâng FGS
        // WristVoiceSessionService (connectedDevice|microphone) TRƯỚC khi mở AudioRecord!
        val canOpenVoice = gatekeeper.requestStartWristVoice() ||
            gatekeeper.isLabBypassEnabled.value ||
            source == WristTriggerSource.USB_LAB_LOOPBACK_TEST
        if (!canOpenVoice) return

        startWristVoiceForegroundService()
        _sessionState.value = WristVoiceSessionState.ConnectingSco(source)

        try {
            val watchAddress = gatekeeper.connectedWatch.value?.macAddress
            val scoOpened = scoController.acquireWatchSco(watchAddress)

            if (!scoOpened) {
                _sessionState.value = WristVoiceSessionState.Error("Không mở được Mic Bluetooth trên đồng hồ")
                delay(2000)
                return
            }

            // 1. Phát tiếng "Bíp" ra Loa Redmi Watch 5 Lite & thu âm từ Dual-Mic ENC
            _sessionState.value = WristVoiceSessionState.ListeningOnWatchMic
            scoController.playReadyEarconOnWatchSpeaker()
            delay(160)

            val pcmBytes = scoController.recordFromWatchDualMicWithVad()
            if (pcmBytes.size < 3200) {
                ttsMixer.speakViAndAwait(
                    textVi = "Tôi chưa nghe rõ, bạn hãy bấm lại khi cần nhé.",
                    priority = TtsPriority.WRIST_GEMINI_SCO,
                    routeToWatchScoSpeaker = true
                )
                return
            }

            // 2. Gửi âm thanh + ngữ cảnh vị trí/lộ trình sang Gemini
            _sessionState.value = WristVoiceSessionState.QueryingGemini
            val geminiReply = geminiClient.askWithAudioPcm16k(pcmBytes, latestNavSnapshot)

            // Nếu người lái nói "Chỉ đường tới đó" sau khi Gemini vừa gợi ý một POI trước đó
            if (geminiReply.promptSummary.contains("chỉ đường", ignoreCase = true) &&
                (geminiReply.extractedPoiName != null || lastSuggestedPoiQuery != null)
            ) {
                val targetPoi = geminiReply.extractedPoiName ?: lastSuggestedPoiQuery!!
                geminiClient.launchZeroApiNavigationToPoi(targetPoi)
            }
            geminiReply.extractedPoiName?.let { lastSuggestedPoiQuery = it }

            // 3. Đẩy đồng thời Thẻ trả lời lên màn hình AMOLED 410x502 + Đọc tiếng Việt ra Loa đồng hồ
            val cardSnapshot = TacticalNavSnapshot(
                timestampMs = System.currentTimeMillis(),
                scenario = WatchCardScenario.GEMINI_ANSWER,
                priority = DispatchPriority.PREEMPT_IMMEDIATE,
                maneuver = latestNavSnapshot?.maneuver ?: ManeuverType.STRAIGHT,
                distanceToTurnMeters = latestNavSnapshot?.distanceToTurnMeters ?: 0,
                primaryStreetName = latestNavSnapshot?.primaryStreetName.orEmpty(),
                currentSpeedKmh = latestNavSnapshot?.currentSpeedKmh ?: 0,
                etaText = latestNavSnapshot?.etaText ?: "--:--",
                geminiCard = geminiReply
            )
            val renderedCard = unicodeRenderer.render(cardSnapshot, activeFontProfile)
            scope.launch { watchDispatcher.dispatchToWatch(renderedCard) }

            _sessionState.value = WristVoiceSessionState.SpeakingOnWatchSpeaker(geminiReply.spokenReplyVi)
            ttsMixer.speakViAndAwait(
                textVi = geminiReply.spokenReplyVi,
                priority = TtsPriority.WRIST_GEMINI_SCO,
                routeToWatchScoSpeaker = true
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _sessionState.value = WristVoiceSessionState.Error("Lỗi kết nối Gemini: ${e.message}")
            ttsMixer.speakViAndAwait(
                textVi = "Xin lỗi, kết nối mạng đang chập chờn.",
                priority = TtsPriority.WRIST_GEMINI_SCO,
                routeToWatchScoSpeaker = true
            )
        } finally {
            // 4. BẮT BUỘC: Đóng kênh HFP SCO tức thì, hạ WristVoiceSessionService và báo Gatekeeper!
            scoController.releaseWatchScoImmediately()
            stopWristVoiceForegroundService()
            gatekeeper.onWristVoiceFinished()
            _sessionState.value = WristVoiceSessionState.Idle
        }
    }

    private fun startWristVoiceForegroundService() {
        runCatching {
            val intent = Intent().apply {
                setClassName(context.packageName, WRIST_VOICE_FGS_CLASS)
                action = ACTION_START_WRIST_VOICE_FGS
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    private fun stopWristVoiceForegroundService() {
        runCatching {
            val intent = Intent().apply {
                setClassName(context.packageName, WRIST_VOICE_FGS_CLASS)
            }
            context.stopService(intent)
        }
    }

    /** Kích hoạt khi người lái bấm phím ⏮️ (PREVIOUS) trên màn hình Nhạc của đồng hồ */
    fun repeatCurrentNavigationStatusVi() {
        val s = latestNavSnapshot ?: run {
            scope.launch {
                ttsMixer.speakViAndAwait(
                    "Hiện chưa có lộ trình dẫn đường nào đang chạy.",
                    TtsPriority.NAV_MILESTONE,
                    routeToWatchScoSpeaker = false
                )
            }
            return
        }

        val hazardPart = s.wazeHazard?.let { "Chú ý có ${it.titleVi} cách ${it.distanceMeters} mét. " }.orEmpty()
        val actionVi = when (s.maneuver) {
            ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT -> "rẽ trái"
            ManeuverType.SLIGHT_LEFT -> "chếch sang trái"
            ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT -> "rẽ phải"
            ManeuverType.SLIGHT_RIGHT -> "chếch sang phải"
            ManeuverType.ROUNDABOUT_EXIT_1 -> "vào vòng xuyến đi lối ra thứ nhất"
            ManeuverType.ROUNDABOUT_EXIT_2 -> "vào vòng xuyến đi lối ra thứ hai"
            ManeuverType.ROUNDABOUT_EXIT_3 -> "vào vòng xuyến đi lối ra thứ ba"
            ManeuverType.ROUNDABOUT_EXIT_4 -> "vào vòng xuyến đi lối ra thứ tư"
            ManeuverType.ROUNDABOUT_EXIT_5 -> "vào vòng xuyến đi lối ra thứ năm"
            ManeuverType.ROUNDABOUT_GENERIC -> "đi vào vòng xuyến"
            ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT -> "tách nhánh bên phải"
            ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT -> "tách nhánh bên trái"
            ManeuverType.MERGE_LEFT -> "nhập làn sang trái"
            ManeuverType.MERGE_RIGHT -> "nhập làn sang phải"
            ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "quay đầu"
            ManeuverType.DESTINATION_ARRIVED -> "đến đích"
            ManeuverType.REROUTING -> "đang tính lại lộ trình"
            ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> "đi thẳng"
        }
        val speech = "${hazardPart}Còn ${s.distanceToTurnMeters} mét nữa $actionVi vào ${s.primaryStreetName}. " +
            "Tốc độ hiện tại ${s.currentSpeedKmh} ki lô mét trên giờ, dự kiến đến nơi lúc ${s.etaText}."

        scope.launch {
            // Làm mới cả thẻ trên mặt đồng hồ và đọc TTS có Audio Ducking
            val card = unicodeRenderer.render(s.copy(priority = DispatchPriority.PREEMPT_IMMEDIATE), activeFontProfile)
            watchDispatcher.dispatchToWatch(card)
            ttsMixer.speakViAndAwait(speech, TtsPriority.NAV_MILESTONE, routeToWatchScoSpeaker = false)
        }
    }
}
```

---

## 4. Hợp đồng Tích hợp Phòng Lab USB (`:lab`), Khai báo `AndroidManifest.xml` & Nghiệm thu Kỹ thuật

### 4.1. Giao diện Kiểm thử Trực tiếp trên Bàn qua Cáp USB (`WatchAndVoiceLabBridge` cho Spec `04`)

Để người dùng cắm cáp USB Debugging vào điện thoại/tablet trên bàn làm việc và kiểm thử **100% tính năng đồng hồ thật ngay tại chỗ** (không cần nổ máy ra đường):

```kotlin
package com.redmiwatch.navcopilot.watchrender.lab

import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.watchrender.layer1.RenderedWatchTextCard
import com.redmiwatch.navcopilot.watchrender.layer1.WatchFontProfile
import com.redmiwatch.navcopilot.watchrender.layer2.RasterMapFrame

/** API cung cấp trực tiếp cho màn hình Interactive USB Bench Simulation & Calibration Lab (Spec 04) */
interface WatchAndVoiceLabController {
    /** Bắn ngay 1 trong 6 kịch bản thẻ mẫu (90° Turn, Roundabout, Fork, Waze Cam, Overspeed, Gemini) xuống đồng hồ */
    suspend fun fireScenarioTestCard(scenario: WatchCardScenario): RenderedWatchTextCard

    /** Bắn bộ 4 thẻ hiệu chuẩn Font & Thước đo độ rộng dòng để khử 100% ký tự lỗi '□' tofu */
    suspend fun fireGlyphCalibrationSuite(stepIndex: Int)

    /** Lưu cấu hình WatchFontProfile sau khi người dùng tích chọn kết quả trên HUD */
    suspend fun updateWatchFontProfile(profile: WatchFontProfile)

    /** Dựng khung ảnh 410x502 AMOLED Raster Preview hiển thị trực tiếp trên màn hình Tablet/Phone */
    fun generateLiveRasterPreview(snapshot: TacticalNavSnapshot): RasterMapFrame

    /** Kiểm tra vòng lặp phần cứng Bluetooth SCO: Thu 3 giây từ Mic đồng hồ -> Phát lại đúng giọng đó ra Loa đồng hồ + đọc TTS mẫu */
    suspend fun runWatchMicSpeakerScoLoopbackTest(): Result<Long> // Trả về độ trễ mở SCO (ms)
}
```

---

### 4.2. Khai báo `AndroidManifest.xml` Chuẩn Android 10–15 (`minSdk 29` – `targetSdk 35`)

Các khai báo bắt buộc của `:watch-render` và `:voice` hợp nhất vào `AndroidManifest.xml` gốc (đồng bộ hoàn toàn với `01-SYSTEM-ARCHITECTURE-AND-POWER.md`):

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <!-- Quyền Bluetooth & Thông báo đẩy xuống Redmi Watch 5 Lite -->
    <uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
    <uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />
    <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <!-- Quyền Âm thanh SCO, Micro Đồng hồ & Foreground Service Types (Android 14/15) -->
    <uses-permission android:name="android.permission.MODIFY_AUDIO_SETTINGS" />
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MICROPHONE" />

    <!-- Cho phép truy vấn engine Google TTS tiếng Việt trên Android 11+ (Package Visibility) -->
    <queries>
        <package android:name="com.google.android.tts" />
        <package android:name="com.xiaomi.wearable" />
        <package android:name="com.mi.health" />
        <intent>
            <action android:name="android.intent.action.TTS_SERVICE" />
        </intent>
    </queries>

    <application>
        <!-- Dịch vụ ngắn hạn giữ quyền FGS Microphone cho phiên thoại Bluetooth SCO Gemini (đồng bộ Spec 01) -->
        <service
            android:name="com.redmiwatch.navcopilot.service.WristVoiceSessionService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="connectedDevice|microphone" />

        <!-- Trigger 2: Chặn cuộc gọi danh bạ yêu thích "🤖 Gemini" (*999 / 0000) ở 0ms -->
        <service
            android:name="com.redmiwatch.navcopilot.voice.trigger.GeminiCallRedirectionService"
            android:exported="true"
            android:permission="android.permission.BIND_CALL_REDIRECTION_SERVICE">
            <intent-filter>
                <action android:name="android.telecom.CallRedirectionService" />
            </intent-filter>
        </service>

        <!-- Receiver nút bấm Media Bluetooth từ màn hình Nhạc của Redmi Watch 5 Lite -->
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

---

### 4.3. Ma trận Nghiệm thu Kỹ thuật & Hiệu năng Thực tế

| Hạng mục Kiểm chứng | Chỉ tiêu Thiết kế | Phương pháp Xác minh Thực tế (USB Lab & Thực địa) |
| :--- | :--- | :--- |
| **Độ trễ đẩy thẻ Layer 1 sang Redmi Watch 5 Lite** | **`< 200 ms`** từ lúc `NavFusionArbitrator` phát mốc | Đo timestamp `notify()` -> thời điểm đồng hồ sáng màn hình qua Mi Fitness BLE (`trung bình 110–175 ms`). |
| **Tỷ lệ lỗi font ô vuông `□` (Tofu) & Vỡ khung dòng** | **`0%`** trên mọi bản ROM Quốc tế / Nội địa / VN | Chạy `fireGlyphCalibrationSuite(1..4)` + kiểm thử tất cả 6 kịch bản thẻ với tên đường tiếng Việt có dấu dài nhất. |
| **Sạch khay thông báo đồng hồ** | Tối đa **1 thẻ dẫn đường + 1 thẻ cảnh báo/Gemini** | Cơ chế Ping-Pong Slot ID (`2101 <-> 2102`) gọi `cancel(prevId)` trước `40ms` xóa sạch thẻ mốc cũ trên đồng hồ. |
| **Độ trễ chặn cuộc gọi `"🤖 Gemini"` (`*999`)** | **`0 ms` đổ chuông**, `0 đ` cước nhà mạng | Gọi `"🤖 Gemini"` từ danh bạ đồng hồ -> `onPlaceCall` gọi `cancelCall()` tức thì, cuộc gọi thật tới số di động khác đi qua `< 1ms`. |
| **Chất lượng thu/phát HFP SCO & Bảo toàn Pin** | Thu rõ tiếng Việt khi có gió; đóng SCO **`0 ms`** sau TTS | Watchdog cứng `25s` + `finally { releaseWatchScoImmediately() }`; kiểm tra `adb shell dumpsys audio` xác nhận `CommunicationDevice: none` ngay sau khi đọc xong. |
| **Audio Ducking với Spotify / YouTube** | Nhạc giảm mượt xuống `~25%` khi đọc, tăng lại `100%` sau `onDone` | Phát nhạc Spotify nền -> bấm `⏮️` trên đồng hồ -> xác nhận nhạc không bị dừng đột ngột và tự khôi phục âm lượng sau câu đọc tiếng Việt. |
