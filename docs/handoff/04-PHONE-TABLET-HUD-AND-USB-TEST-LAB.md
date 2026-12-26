# 04 — Phone/Tablet Android Auto "Coolwalk" HUD (Gnavi × Waze Mod), 4-Way Orientation & USB Test Lab

> **Tài liệu đặc tả thành phần:** `:hud` (Android Auto "Coolwalk" Multi-Pane Cockpit + Gnavi × Waze Mod Full-Color UI + 4-Way Orientation Engine), `:onboarding` (Permission Doctor cho Xiaomi HyperOS/Mi Fitness), `:lab` (USB Bench Simulator & Watch Calibration Lab) và **Lộ trình triển khai + Kiểm thử `adb`**.  
> **Hình tham chiếu UI gốc:** Gnavi trên Xiaomi Mi Band (`media_1798187271825_b9891f71.jpg`) — được mở rộng đầy đủ màu sắc cho **Redmi Watch 5 Lite (1.96" AMOLED 410×502)** và buồng lái **Phone / Tablet Android Auto "Coolwalk"**.  
> **Đối tượng phần cứng:** Điện thoại & Máy tính bảng Android (Min SDK 29 / Android 10, Target SDK 34–35 / Android 14–15) kết nối **Redmi Watch 5 Lite** (SiFli HyperOS RTOS, BT 5.3 BLE + Classic HFP Dual-Mic ENC & Loa ngoài, GNSS 5 hệ thống).  
> **Root Package / `applicationId`:** `com.redmiwatch.navcopilot`  
> **Ngôn ngữ & Stack UI:** Kotlin 2.x, Jetpack Compose, Material 3, `WindowSizeClass`, `MapLibre Native Compose` (`org.maplibre.android`) + `OpenFreeMap` Vector Tiles, DataStore Preferences, Kotlin Coroutines & `StateFlow`.

---

## Mục lục

1. [Bảng màu Lai Google-Maps × Gnavi × Waze Mod & Coolwalk Design Tokens](#1-bảng-màu-lai-google-maps--gnavi--waze-mod--coolwalk-design-tokens)
2. [Full 4-Way Orientation Engine (`0°`, `90°`, `180°`, `270°`)](#2-full-4-way-orientation-engine-0-90-180-270)
3. [Wireframe Buồng lái Android Auto "Coolwalk" Thích ứng (4 Hướng)](#3-wireframe-buồng-lái-android-auto-coolwalk-thích-ứng-4-hướng)
4. [Chi tiết 6 Vùng Gnavi × Waze Mod & Secondary Cards Coolwalk](#4-chi-tiết-6-vùng-gnavi--waze-mod--secondary-cards-coolwalk)
5. [Onboarding & Xiaomi / Mi Fitness Permission Doctor](#5-onboarding--xiaomi--mi-fitness-permission-doctor)
6. [Interactive USB Bench Simulation & Watch Calibration Lab](#6-interactive-usb-bench-simulation--watch-calibration-lab)
7. [Hợp đồng Dữ liệu & Tích hợp Liên mô-đun (`#11` + `#16`)](#7-hợp-đồng-dữ-liệu--tích-hợp-liên-mô-đun-11--16)
8. [Lộ trình Triển khai (M0 → M6) & Kiểm thử Nghiệm thu `adb`](#8-lộ-trình-triển-khai-m0--m6--kiểm-thử-nghiệm-thu-adb)
9. [Rủi ro Kỹ thuật & Phương án Dự phòng (Fallback Matrix)](#9-rủi-ro-kỹ-thuật--phương-án-dự-phòng-fallback-matrix)

---

## 1. Bảng màu Lai Google-Maps × Gnavi × Waze Mod & Coolwalk Design Tokens

Thiết kế lấy cảm hứng trực tiếp từ bố cục thực chiến **Gnavi** (`media_1798187271825_b9891f71.jpg`), nâng cấp thêm **lớp cảnh báo Waze Mod** và **khung đa ngăn Android Auto "Coolwalk"** tối ưu cho cả 3 bối cảnh:
1. **Trên bàn làm việc cắm cáp USB Debugging** (tablet ngang `90°/270°` hoặc điện thoại cắm sạc ngược `180°`, xem song song bản đồ Full-Color + **Live Twin Preview 410×502 của Redmi Watch 5 Lite** + trình phát nhạc Spotify/YouTube Music).
2. **Gắn ghi-đông xe máy / taplo ô tô** (nút chạm `>= 56dp` cho găng tay, liếc mắt `< 0.5s` thấy ngay mũi tên trắng, đường xanh `#1A73E8`, biển tròn giới hạn tốc độ viền đỏ `50`, tốc độ xanh `29 km/h` nháy đỏ `#FF1744` khi vượt tốc, và thanh `32 ph | 15 km | 16:22`).
3. **Chế độ ngủ 0% pin** ngay khi **Redmi Watch 5 Lite** ngắt Bluetooth hoặc nhận `ManeuverType.DESTINATION_ARRIVED`.

### 1.1 Bộ Token Màu Sắc (`GnaviCoolwalkTheme`)

| Token | Ban ngày (Google-Maps Warm Day) | Ban đêm (AMOLED Night Cockpit) | Vai trò (đối chiếu ảnh Gnavi) |
| :--- | :--- | :--- | :--- |
| `CoolwalkGutter` | `#0E1116` | `#000000` (True OLED Black) | Khe nền & Rail ngoài bao quanh các thẻ Coolwalk bo góc `24dp` |
| `MapCanvasBase` | `#F8F4F0` (Kem ấm Google Maps) | `#0B1018` (Xanh đêm sâu) | Nền bản đồ vector `OpenFreeMap` |
| `MapRoadArterial` | `#FDE293` (Vàng ấm) | `#1F2937` | Đường nhánh / phố lớn |
| `MapRoadHighway` | `#F6AD55` (Cam vàng) | `#334155` | Trục chính như Võ Văn Kiệt, Bến Thành |
| `RoutePolyline` | `#1A73E8` (Xanh Google vivid) | `#3B82F6` | Đường dẫn tuyến kèm **mũi tên chevron trắng** |
| `OverlayCardBg` | `#E01C1C20` (Tối mờ ~88%) | `#E616181D` | Card chỉ hướng trên cùng, thanh 3 cột đáy, pill nút `[🗺️\|↱\|☰]` |
| `StreetPillBg` | `#CC2E3036` | `#CC232730` | Pill tên đường lồng bên trong card maneuver (`Võ Văn Kiệt`) |
| `SpeedLimitRing` | `#D93025` / `#FFFFFF` fill | `#FF3B30` / `#FFFFFF` fill | Biển tròn giới hạn tốc độ (`50`) xếp trên bong bóng tốc độ |
| `SpeedBubbleNormal` | `#1A73E8` (Royal Blue) | `#1E6FFF` | Bong bóng tốc độ hiện tại (`29 km/h`) |
| `SpeedBubbleOverspeed` | `#FF1744` (Đỏ nháy neon) | `#FF1744` | Nháy khi `isOverspeed == true` (`speed > effectiveLimit + 2`) |
| `WazeHazardBg` | `#B71C1C` / `#E65100` | `#D50000` / `#FF6D00` | Pill trượt cảnh báo Waze Mod (`🚓 Cảnh sát 300m`, `📸 Phạt nguội`) |
| `EtaAccentGreen` | `#34A853` | `#00E676` | Chữ **`32 ph`** (`Còn lại`) & thanh tiến trình xanh-cyan |
| `ProgressCyan` | `#00BCD4` | `#29B6F6` | Đuôi gradient thanh tiến trình chuyến đi |
| `StatusGpsDot` | `#34A853` | `#00E676` | Chấm xanh đầu status strip `● 15:49 GPS` |
| `AccentMoto` | `#FF8F00` | `#FFA000` | Chip `TravelMode.TWO_WHEELER ("l", "Xe máy")` |

### 1.2 Quy chuẩn Công thái học & Chống lưu ảnh (Burn-in Protection)

- **Kích thước chạm tối thiểu:** Mọi nút điều khiển Coolwalk đạt `>= 56dp × 56dp` (an toàn khi đeo găng tay xe máy).
- **Chữ số tốc độ đẳng rộng (`tnum`):** `fontFeatureSettings = "tnum"` chống giật ngang khi số nhảy `9 → 10 → 100 km/h` hoặc `32 ph → 31 ph`.
- **Anti-Burn-in Pixel Shifter:** Ở chế độ Night AMOLED liên tục > 60 giây, các overlay tĩnh dịch chuyển vi mô `dx, dy ∈ [-4dp..+4dp]` theo quỹ đạo Lissajous chậm.
- **Điều khiển `FLAG_KEEP_SCREEN_ON`:** Chỉ giữ sáng màn hình khi đang ở màn hình HUD **VÀ** (`gatekeeper.isWatchConnectedFast` **HOẶC** `gatekeeper.isLabBypassEnabled.value` khi chạy Lab Simulator). Ngay khi ngắt BT đồng hồ hoặc nhận `ManeuverType.DESTINATION_ARRIVED`, nhả `keepScreenOn` tức thì.
- **Tự động chuyển Ngày / Đêm:** Theo cảm biến `Sensor.TYPE_LIGHT` (hysteresis `120 lux` → `400 lux` trong `5s`) hoặc ghi đè thủ công (`Tự động / Ngày Gnavi / Đêm AMOLED`).
- **Chuyển đổi chế độ bản đồ 1 chạm:** Khi đi đường trường tối mưa gió, chạm tab **`↱ Turn`** (`CockpitViewTab.TURN_BY_TURN_FOCUS`) để chuyển ngay sang giao diện mũi tên vector khổng lồ nền `#000000` giảm chói tuyệt đối.

---

## 2. Full 4-Way Orientation Engine (`0°`, `90°`, `180°`, `270°`)

Trên hầu hết điện thoại và tablet Android, launcher mặc định **chặn xoay ngược 180° (Reverse Portrait)** vì `SCREEN_ORIENTATION_USER` hoặc `SCREEN_ORIENTATION_SENSOR` không bật góc ngược. Khi gắn thiết bị lên giá đỡ sạc USB trên bàn làm việc, ghi-đông xe máy hoặc khay cốc ô tô, dây cáp USB-C có thể cần **đi từ đỉnh xuống (`180°`)** hoặc **sang trái/phải (`90°` / `270°`)** để tránh gập cáp.

Do đó, ứng dụng triển khai **Full 4-Way Orientation Engine** hỗ trợ đủ 4 góc và **nút xoay/khóa 1 chạm ngay trên thanh Coolwalk Rail/Dock**.

### 2.1 Khai báo `AndroidManifest.xml` bắt buộc

```xml
<activity
    android:name=".MainActivity"
    android:exported="true"
    android:launchMode="singleTop"
    android:resizeableActivity="true"
    android:supportsPictureInPicture="false"
    android:screenOrientation="fullUser"
    android:windowSoftInputMode="adjustResize"
    android:theme="@style/Theme.RedmiWatchNavCoPilot">
    <!--
      GHI CHÚ ĐỒNG BỘ KIẾN TRÚC (#11 + #16):
      1. FQCN chính thức: com.redmiwatch.navcopilot.MainActivity
      2. android:screenOrientation="fullUser" mở khóa đủ 4 góc 0° / 90° / 180° / 270°.
      3. android:resizeableActivity="true" bắt buộc cho chia đôi màn hình tablet & Google Maps PiP.
      4. android:supportsPictureInPicture="false" (bản thân app là buồng lái nền; Google Maps đóng vai trò cửa sổ PiP).
      5. Service nền (CoPilotOrchestratorService, WristVoiceSessionService, MultiAppNotificationBridgeService)
         sống độc lập với Activity; UI state được bảo toàn qua ViewModel + SavedStateHandle + DataStore.
    -->
</activity>
```

> **Lưu ý về `edgeToEdge` & Camera Cutout khi xoay ngược `180°`:** Khi xoay `180° Reverse Portrait`, cụm camera đục lỗ / tai thỏ chuyển xuống **cạnh dưới** (gần thanh điều hướng), còn thanh cử chỉ / loa thoại đảo lên đỉnh. Bắt buộc bật `enableEdgeToEdge()` và áp dụng `Modifier.windowInsetsPadding(WindowInsets.safeDrawing)` để card `32 ph | 15 km | 16:22` và thanh `[🗺️ | ↱ | ☰]` không bao giờ bị che bởi cụm camera.

### 2.2 Sơ đồ Máy trạng thái 4-Way Orientation

```mermaid
stateDiagram-v2
    [*] --> AUTO_FULL_USER : Khởi động lần đầu (DataStore)

    AUTO_FULL_USER --> LOCK_0 : 1-Tap Cycle
    LOCK_0 --> LOCK_90 : 1-Tap Cycle
    LOCK_90 --> LOCK_180 : 1-Tap Cycle (USB hướng lên)
    LOCK_180 --> LOCK_270 : 1-Tap Cycle
    LOCK_270 --> AUTO_FULL_USER : 1-Tap Cycle

    state AUTO_FULL_USER {
        [*] --> RespectSystem
        RespectSystem --> IgnoreSystemLock : Bật "Ép cảm biến 4 hướng trong HUD"
        IgnoreSystemLock --> RespectSystem : Tắt
    }

    note right of LOCK_180
        ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
        Cutout/Notch đảo xuống đáy -> safeDrawing tự né
    end note

    note right of AUTO_FULL_USER
        Mặc định: SCREEN_ORIENTATION_FULL_USER
        Tùy chọn ép cảm biến: SCREEN_ORIENTATION_FULL_SENSOR
    end note

    AUTO_FULL_USER --> SPEED_AUTO_LOCK : Tốc độ > 15 km/h & bật chống rung
    SPEED_AUTO_LOCK --> AUTO_FULL_USER : Tốc độ < 8 km/h trong 8s
```

### 2.3 Cài đặt Kotlin `OrientationController`

```kotlin
package com.redmiwatch.navcopilot.hud.orientation

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.Surface
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
enum class OrientationMode(
    val shortLabel: String,
    val degreesLabel: String,
    val descriptionVi: String,
    val activityInfoValue: Int,
) {
    AUTO_FULL_4WAY(
        shortLabel = "AUTO 4W",
        degreesLabel = "4 hướng",
        descriptionVi = "Xoay tự do 0°/90°/180°/270° theo hệ thống",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_FULL_USER,
    ),
    AUTO_FORCE_SENSOR(
        shortLabel = "SENSOR",
        degreesLabel = "Cảm biến",
        descriptionVi = "Ép xoay 4 hướng bất chấp khóa xoay hệ thống",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR,
    ),
    LOCK_PORTRAIT_0(
        shortLabel = "0°",
        degreesLabel = "0° Dọc",
        descriptionVi = "Khóa dọc chuẩn (USB ở dưới)",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
    ),
    LOCK_LANDSCAPE_90(
        shortLabel = "90°",
        degreesLabel = "90° Ngang",
        descriptionVi = "Khóa ngang trái (USB bên phải)",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
    ),
    LOCK_REVERSE_PORTRAIT_180(
        shortLabel = "180°",
        degreesLabel = "180° Ngược",
        descriptionVi = "Khóa dọc ngược (USB hướng lên trên)",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT,
    ),
    LOCK_REVERSE_LANDSCAPE_270(
        shortLabel = "270°",
        degreesLabel = "270° Ngang",
        descriptionVi = "Khóa ngang phải (USB bên trái)",
        activityInfoValue = ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE,
    );

    fun nextCycle(): OrientationMode = when (this) {
        AUTO_FULL_4WAY, AUTO_FORCE_SENSOR -> LOCK_PORTRAIT_0
        LOCK_PORTRAIT_0 -> LOCK_LANDSCAPE_90
        LOCK_LANDSCAPE_90 -> LOCK_REVERSE_PORTRAIT_180
        LOCK_REVERSE_PORTRAIT_180 -> LOCK_REVERSE_LANDSCAPE_270
        LOCK_REVERSE_LANDSCAPE_270 -> AUTO_FULL_4WAY
    }
}

@Immutable
data class OrientationUiState(
    val selectedMode: OrientationMode = OrientationMode.AUTO_FULL_4WAY,
    val forceSensorWhenHudActive: Boolean = false,
    val autoLockAboveSpeedKmh: Int = 15, // 0 = tắt khóa theo tốc độ
    val isSpeedLocked: Boolean = false,
    val currentSurfaceRotation: Int = Surface.ROTATION_0,
    val lockedDegreesSnapshot: Int? = null,
) {
    val activeAngleLabel: String
        get() = when (currentSurfaceRotation) {
            Surface.ROTATION_0 -> "0°"
            Surface.ROTATION_90 -> "90°"
            Surface.ROTATION_180 -> "180°"
            Surface.ROTATION_270 -> "270°"
            else -> "0°"
        }
}

class OrientationController(
    private val persistMode: suspend (OrientationMode) -> Unit,
) {
    private val _state = MutableStateFlow(OrientationUiState())
    val state: StateFlow<OrientationUiState> = _state.asStateFlow()

    fun applyTo(activity: Activity) {
        val st = _state.value
        val targetInfo = when {
            st.isSpeedLocked -> st.lockedDegreesSnapshot?.toActivityInfo()
                ?: ActivityInfo.SCREEN_ORIENTATION_LOCKED
            st.selectedMode == OrientationMode.AUTO_FULL_4WAY && st.forceSensorWhenHudActive ->
                ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            else -> st.selectedMode.activityInfoValue
        }
        if (activity.requestedOrientation != targetInfo) {
            activity.requestedOrientation = targetInfo
        }
    }

    suspend fun cycleNext(activity: Activity): OrientationMode {
        val next = _state.value.selectedMode.nextCycle()
        _state.value = _state.value.copy(selectedMode = next, isSpeedLocked = false, lockedDegreesSnapshot = null)
        persistMode(next)
        applyTo(activity)
        return next
    }

    suspend fun setMode(mode: OrientationMode, activity: Activity) {
        _state.value = _state.value.copy(selectedMode = mode, isSpeedLocked = false, lockedDegreesSnapshot = null)
        persistMode(mode)
        applyTo(activity)
    }

    fun onSpeedUpdate(speedKmh: Int, activity: Activity) {
        val st = _state.value
        val threshold = st.autoLockAboveSpeedKmh
        if (threshold <= 0 || st.selectedMode !in setOf(
                OrientationMode.AUTO_FULL_4WAY,
                OrientationMode.AUTO_FORCE_SENSOR
            )
        ) return

        val shouldLock = speedKmh >= threshold
        val shouldUnlock = speedKmh <= (threshold - 7).coerceAtLeast(5)
        if (shouldLock && !st.isSpeedLocked) {
            val deg = surfaceRotationToDegrees(activity.display?.rotation ?: Surface.ROTATION_0)
            _state.value = st.copy(isSpeedLocked = true, lockedDegreesSnapshot = deg)
            applyTo(activity)
        } else if (shouldUnlock && st.isSpeedLocked) {
            _state.value = st.copy(isSpeedLocked = false, lockedDegreesSnapshot = null)
            applyTo(activity)
        }
    }

    private fun surfaceRotationToDegrees(rot: Int): Int = when (rot) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

    private fun Int.toActivityInfo(): Int = when (this) {
        90 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        180 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
        270 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}
```

### 2.4 Bảng Breakpoint Bố cục Coolwalk Thích ứng (`WindowSizeClass`)

| Lớp màn hình | Ví dụ thiết bị | Bố cục Android Auto "Coolwalk" | Tỷ lệ Pane | Vị trí Rail / Switcher |
| :--- | :--- | :--- | :--- | :--- |
| `Compact` width + dọc (`0°` / `180°`) | Phone 6.1"–6.8" | `CoolwalkPhonePortrait` (Xếp dọc) | **66%** Map Gnavi × Waze Mod (trên) + **34%** Media & Gemini card strip (dưới) | Thanh dock đáy `[🗺️ \| ↱ \| ☰]` + nút `[↻ 4W]` góc trên |
| `Compact/Medium` height + ngang (`90°`/`270°`) | Phone ngang gắn ghi-đông | `CoolwalkPhoneLandscape` (2 cột) | **62%** Map Gnavi × Waze Mod + **38%** Cột thẻ phụ (Media + Watch Mini) | **Left Coolwalk Rail** mỏng (`64dp`) |
| `Medium` width (`>= 600dp`) + dọc (`0°`/`180°`) | Tablet 8"–11" dọc | `CoolwalkTabletPortrait` (Trên/Dưới) | **60%** Map Gnavi × Waze Mod + **40%** Hàng đôi `[Watch 410×502 Twin \| Media + Gemini]` | Bottom Coolwalk Dock lớn (`68dp`) |
| `Expanded` width (`>= 840dp`) + ngang (`90°`/`270°`) | Tablet 10"–12.4" ngang bàn/taplo | `CoolwalkTabletLandscape` (Full 3-Pane) | **62%** Primary Map Pane + **38%** Secondary Stack (`410×502 Twin` + `Fusion/Media` + `Gemini`) | **Left Coolwalk Rail** (`76dp`) gồm `[🗺️\|↱\|☰]`, Mode, Lab, 4-Way Lock |

---

## 3. Wireframe Buồng lái Android Auto "Coolwalk" Thích ứng (4 Hướng)

### 3.1 Tablet Landscape (`90°` / `270°` — 1280×800 dp, Full 3-Pane Coolwalk)

> **Cấu trúc giống Android Auto Coolwalk thật:** Rail điều khiển tối ở cạnh trái (`76dp`) + **Primary Pane 62%** (bản đồ Full-Color Gnavi × Waze Mod giữ nguyên 6 vùng trực quan như ảnh tham chiếu) + **Secondary Column 38%** (Live Watch Twin `410×502`, Universal Media Player Spotify/YT Music, và Gemini Waveform / Dual-Nav Card).

```text
+--------+---------------------------------------------+-------------------------------+
| COOL-  |  ╭───────────────────────────────────────╮  |  ╭─────────────────────────╮  |
| WALK   |  │       🟢 15:49  GPS ±3m  [GG+Waze]    │  |  │ WATCH TWIN (410×502)    │  |
| RAIL   |  │  ╭─────────────────────────────────╮  │  |  │  [●Chroma|ASCII|Raster] │  |
|        |  │  │  ↱  487 m        Rẽ phải        │  │  |  │  ┌───────────────────┐  │  |
|  15:49 |  │  │     ╭─────────────────────╮     │  │  |  │  │ 🟢15:49   GPS     │  │  |
|        |  │  │     │    Võ Văn Kiệt      │     │  │  |  │  │ ↱487m Rẽ phải     │  │  |
| [ 🗺️ ] |  │  │     ╰─────────────────────╯     │  │  |  │  │ [Võ Văn Kiệt]     │  │  |
|  (Map) |  │  ╰─────────────────────────────────╯  │  |  │  │ 🟥📸 CAM 50 300m  │  │  |
|        |  │   ╭───────────────────────────────╮   │  |  │  │ 🟨🟦⬜ ⭕50 🔵29  │  │  |
| [ ↱  ] |  │   │ 🚓 Cảnh sát 300m • 📸 Cam 50  │   │  |  │  │ 🟢32ph|15km|16:22 │  │  |
|  (Turn)|  │   ╰───────────────────────────────╯   │  |  │  └───────────────────┘  │  |
|        |  │    Warm Cream #F8F4F0 / Amber #FDE293 │  |  │  BT: 🟢 HFP Sẵn sàng    │  |
| [ ☰  ] |  │         ║┃ ║  Bến Thành   (🎯)        │  |  ╰─────────────────────────╯  |
|  (List)|  │         ║▲ ║  Blue #1A73E8 + chevrons │  |  ╭─────────────────────────╮  |
|        |  │   ╭──╮  ║┃ ║   + Waze Hazard Pins     │  |  │ 🎵 SPOTIFY  [DUCK 25%]  │  |
|  ────  |  │   │50│  ╚╬═╝   (3D Puck)              │  |  │ Em Của Ngày Hôm Qua     │  |
| [🛵 l] |  │   ╰──╯                                │  |  │ Sơn Tùng M-TP           │  |
| [☀️/🌙]|  │   ╭──╮  ╭──────────────────────────╮  │  |  │ ▓▓▓▓▓▓░░░░░  1:24/3:50  │  |
| [🧪Lab]|  │   │29│  │ 32 ph  │  15 km │ 16:22  │  │  |  │   [ ⏮ ]  [ ⏸ ]  [ ⏭ ]   │  |
| [↻ 90°]|  │   │km│  │Còn lại │Quãng đ.│Dự kiến │  │  |  ╰─────────────────────────╯  |
| [ 🔒 ] |  │   ╰──╯  │▓▓▓▓▓▓▓▓▓░░░░░░░░░░░░░░░░░│  │  |  ╭─────────────────────────╮  |
|        |  │         ╰──────────────────────────╯  │  |  │ 🤖 GEMINI & QUICK NAV   │  |
| [🎙️Mic]|  │            [ 🗺️ | ↱ | ☰ ]             │  |  │ ▂▃▅▇▅▃  "Mic Watch OK"  │  |
| [⭐][📋]|  ╰───────────────────────────────────────╯  |  │ [⭐Lưu] [📋Link] [PiP]  │  |
+--------+---------------------------------------------+-------------------------------+
|  [◀ Cổng USB-C bên trái (270°) hoặc phải (90°) — khe Coolwalk #000000 chống burn-in] |
+--------------------------------------------------------------------------------------+
```

> **Ghi chú:** Trên Tablet Landscape cũng có thể bật **Chế độ Google Maps PiP / Split** ở nút `[PiP]` trong card phụ — vùng Watch Twin thu gọn để dành khung tỷ lệ `16:9` đậu cửa sổ nổi Google Maps bên cạnh `MapLibre` hoặc thay thế Primary Pane hoàn toàn.

### 3.2 Phone Portrait (`0°` — 412×915 dp, Coolwalk Xếp Dọc)

```text
+------------------------------------------+
|  [Status Bar / Camera Cutout (Top)]      |
+------------------------------------------+
|  ╭────────────────────────────────────╮  |
|  │ 🟢 15:49 GPS ±4m  [BT🟢] [↻0°][🧪] │  |  <- Status strip Gnavi + 4-Way Cycle
|  │ ╭────────────────────────────────╮ │  |
|  │ │ ↱  487 m        Rẽ phải        │ │  |  <- Rounded Dark Card #E01C1C20
|  │ │     ┌────────────────────┐     │ │  |
|  │ │     │    Võ Văn Kiệt     │     │ │  |  <- Inset street pill
|  │ │     └────────────────────┘     │ │  |
|  │ ╰────────────────────────────────╯ │  |
|  │ ╭────────────────────────────────╮ │  |
|  │ │ 📸 Cam phạt nguội 50 • 300 m   │ │  |  <- Waze Mod hazard slide-down pill
|  │ ╰────────────────────────────────╯ │  |
|  │                                    │  |
|  │   Warm Cream #F8F4F0 / Night Dark  │  |  <- Primary Gnavi × Waze Mod Map
|  │          ║┃ ║   Bến Thành          │  |     (66% chiều cao — MapLibre)
|  │          ║▲ ║   #1A73E8 + chevrons │  |
|  │          ║┃ ║               (🎯)   │  |  <- Right-center circular recenter
|  │   ╭──╮   ╚╬═╝   3D Puck            │  |
|  │   │50│                             │  |  <- Red-border speed limit circle
|  │   ╰──╯                             │  |
|  │   ╭──╮  ╭───────────────────────╮  │  |
|  │   │29│  │ 32 ph │ 15 km │ 16:22 │  │  |  <- Royal-blue speed bubble
|  │   │km│  │Còn lại│Quãng d│Dự kiến│  │  |     (nháy #FF1744 khi quá tốc độ)
|  │   ╰──╯  │▓▓▓▓▓▓▓▓░░░░░░░░░░░░░░░│  │  |  <- Green->Cyan progress bar
|  │         ╰───────────────────────╯  │  |
|  ╰────────────────────────────────────╯  |
+------------------------------------------+
|  ╭────────────────────────────────────╮  |
|  │ 🎵 Spotify • Em Của Ngày... [⏮⏸⏭] │  |  <- Secondary Coolwalk Media Strip
|  │ 🤖 Gemini Mic OK  [⭐][📋][🛵 l]   │  |  <- Quick Destination + TravelMode
|  ╰────────────────────────────────────╯  |
+------------------------------------------+
|  [  🗺️ Map  |  ↱ Turn  |  ☰ List  ]      |  <- Bottom 3-Mode Switcher + Voice
|  [Gesture Bar]           [USB-C ▼]       |
+------------------------------------------+
```

### 3.3 `180° Reverse Portrait` HUD (USB-C hướng LÊN — 412×915 dp)

> Kịch bản: cắm cáp sạc USB-C từ đỉnh xuống trên bàn làm việc / ngàm ghi-đông / taplo để không gập dây. Bố cục Gnavi × Waze Mod giữ nguyên chiều thuận mắt, `WindowInsets.safeDrawing` tự đẩy phần đáy lên trên cụm camera đục lỗ.

```text
+------------------------------------------+
|  [=== Cổng USB-C / Cáp sạc hướng LÊN ===]|  <- USB cable thoát cạnh trên
|  [Gesture Bar đảo lên đỉnh • safeTop]    |  <- Tự né bởi WindowInsets.safeDrawing
+------------------------------------------+
|  ╭────────────────────────────────────╮  |
|  │ 🟢 15:49 GPS  [↻180°🔒USB▲][BT🟢]  │  |  <- Nhãn USB▲ rõ ràng góc trên
|  │ ╭────────────────────────────────╮ │  |
|  │ │ ↱  487 m        Rẽ phải        │ │  |  <- Maneuver Card xuôi mắt
|  │ │     [     Võ Văn Kiệt    ]     │ │  |
|  │ ╰────────────────────────────────╯ │  |
|  │  [ 🚓 Cảnh sát 300m • Waze Mod ]   │  |
|  │                                    │  |
|  │          ║┃ ║   #1A73E8 Route      │  |  <- Full-Color MapLibre Pane
|  │          ║▲ ║               (🎯)   │  |
|  │   ╭──╮   ╚╬═╝                      │  |
|  │   │50│                             │  |
|  │   ╰──╯  ╭───────────────────────╮  │  |
|  │   ╭──╮  │ 32 ph │ 15 km │ 16:22 │  │  |  <- Stacked 50 / 29 km/h + Summary
|  │   │29│  │▓▓▓▓▓▓▓▓░░░░░░░░░░░░░░░│  │  |
|  │   ╰──╯  ╰───────────────────────╯  │  |
|  ╰────────────────────────────────────╯  |
+------------------------------------------+
|  ╭────────────────────────────────────╮  |
|  │ 🎵 Spotify [⏮⏸⏭] | 🎙️Gemini [🛵 l]│  |  <- Coolwalk Compact Action Strip
|  ╰────────────────────────────────────╯  |
+------------------------------------------+
|  [  🗺️ Map  |  ↱ Turn  |  ☰ List  ]      |  <- Vẫn bấm ngón cái cực dễ
|  [       (●) Camera Cutout (Bottom)     ]|  <- Cutout ở đáy; safeBottom tự đệm
+------------------------------------------+
```

### 3.4 Hai Chế độ Tab Phụ của Switcher `[🗺️ Map | ↱ Turn | ☰ List]` (`CockpitViewTab`)

| Tab (`CockpitViewTab`) | Nội dung Primary Pane | Tình huống sử dụng tối ưu |
| :--- | :--- | :--- |
| **`MAP_GNAVI_WAZE`** (`🗺️`) | Bản đồ vector Full-Color `MapLibre` (`OpenFreeMap`), đủ 6 vùng Gnavi + Waze hazard pins + nút `🎯` recenter | Đi phố ban ngày/đêm, cắm bàn USB test giao diện |
| **`TURN_BY_TURN_FOCUS`** (`↱`) | Mũi tên Compose `Canvas` khổng lồ (24 giá trị `ManeuverType`), thanh tiến độ `▓▓▓░░`, lane chips `[↖\|⬆️\|↗]`, đồng hồ số `km/h` cỡ lớn trên nền `#000000` | Chạy đêm đường dài, trời mưa, chống lóa tối đa |
| **`STEP_AND_HAZARD_LIST`** (`☰`) | Danh sách các bước rẽ sắp tới + danh sách cảnh báo Waze Mod đang phía trước + lịch sử Gemini Q&A & nút handoff `mode=l` | Kiểm tra trước chặng đường, dừng đèn đỏ xem danh sách cam phạt nguội |

---

## 4. Chi tiết 6 Vùng Gnavi × Waze Mod & Secondary Cards Coolwalk

### 4.1 Giải phẫu 6 Vùng UI Gnavi × Waze Mod (Primary Map Pane)

1. **Vùng 1 — Top Micro Status Strip:** Chấm xanh lá `🟢` (`StatusGpsDot`), đồng hồ hệ thống `15:49`, chữ `GPS` (kèm sai số `±3m` khi chạm), chip trạng thái cầu nối `GG+Waze`.
2. **Vùng 2 — Top Maneuver Card + Waze Hazard Ribbon:**
   - Card bo góc `22dp`, nền mờ `#E01C1C20`: mũi tên trắng đậm từ 24 giá trị **`ManeuverType`** (`STRAIGHT`, `SLIGHT_LEFT`, `SLIGHT_RIGHT`, `TURN_LEFT`, `TURN_RIGHT`, `SHARP_LEFT`, `SHARP_RIGHT`, `U_TURN_LEFT`, `U_TURN_RIGHT`, `ROUNDABOUT_EXIT_1..5`, `ROUNDABOUT_GENERIC`, `FORK_LEFT`, `FORK_RIGHT`, `MERGE_LEFT`, `MERGE_RIGHT`, `RAMP_LEFT`, `RAMP_RIGHT`, `DESTINATION_ARRIVED`, `REROUTING`, `UNKNOWN`).
   - Khoảng cách **`487 m`** cỡ lớn trắng đậm + nhãn thao tác tiếng Việt **`Rẽ phải`** bên dưới.
   - Inset pill nền `#CC2E3036` chứa tên đường đậm **`Võ Văn Kiệt`**.
   - **Waze Mod Slide-Down Hazard Pill:** Khi `DualNavFusionEngine` có cảnh báo `HazardType` (`SPEED_CAMERA`, `RED_LIGHT_CAMERA`, `POLICE_TRAP`, `OVERSPEED_LIMIT`, `ACCIDENT`, `POTHOLE_ROAD_HAZARD`, `STOPPED_VEHICLE`, `HEAVY_TRAFFIC`, `RAILROAD_OR_TOLL`, `UNKNOWN_HAZARD`), pill đỏ/cam trượt mượt từ mép dưới card maneuver (vd: `🚓 Cảnh sát 300m` / `📸 Cam phạt nguội 50 km/h`) theo cơ chế `DispatchPriority.PREEMPT_IMMEDIATE`.
3. **Vùng 3 — Full-Color Map Canvas (`MapLibre Native Compose` + `OpenFreeMap`):**
   - Style JSON tùy biến: **Day** nền kem ấm `#F8F4F0`, đường nhánh `#FDE293`, trục chính `#F6AD55`; **Night** nền AMOLED `#0B1018`, đường tối tương phản.
   - Đường tuyến **#1A73E8 vivid blue** kèm **white directional chevrons**, camera nghiêng 3D `60°` xoay theo `bearingDegrees`, Waze hazard pins vẽ trực tiếp lên tọa độ (nếu có) và puck định vị 3D.
   - **Nút tròn Recenter `🎯`** ở mép phải giữa bản đồ: chạm để khóa lại camera theo hướng xe chạy; tự hiện chấm xanh khi người dùng vuốt bản đồ đi chỗ khác.
4. **Vùng 4 — Bottom-Left Speed Limit & Live Speed Bubble Stack:**
   - **Trên:** Biển tròn nền trắng viền đỏ **`50`** lấy từ `SpeedTelemetry.effectiveLimitKmh` (`dynamicLimitKmh ?: configuredLimitKmh`). Chạm để chọn nhanh preset VN: `50 / 60 / 70 / 80 / 100 / 120 / Tuỳ chỉnh`.
   - **Dưới:** Bong bóng tròn **Royal Blue `#1A73E8`** hiển thị **`29 km/h`** (`SpeedTelemetry.speedKmh`, `tnum`). Nguồn: `FusedLocationProviderClient` (`interval=1000ms`, EMA `alpha=0.35`, dưới `2.0 km/h` ép về `0`).
   - **Quá tốc độ (Hysteresis):** Kích hoạt khi `speed > effectiveLimit + 2`; xóa khi `speed < effectiveLimit - 3`; cooldown âm thanh `10s`. Khi quá tốc độ: bong bóng xanh **chớp `#FF1744`**, viền ngoài Primary Pane nháy đỏ dịu, phát tiếng bip/TTS tiếng Việt (qua `AudioFocusRequest` ducking), đồng thời đẩy `HazardType.OVERSPEED_LIMIT` (`PREEMPT_IMMEDIATE`) lên đồng hồ.
5. **Vùng 5 — Bottom Dark 3-Column Trip Summary Bar:**
   - Card mờ `#E01C1C20` 3 cột cân đối: **`32 ph`** (`#34A853` — `Còn lại`) | **`15 km`** (`Quãng đường`) | **`16:22`** (`Dự kiến`).
   - Dải **progress bar gradient xanh lá → cyan** chạy ngay bên dưới theo `progressRatio (0f..1f)` trích xuất từ Google Maps / Waze.
6. **Vùng 6 — Bottom 3-Mode Pill Switcher (`CockpitViewTab`):**
   - `[ 🗺️ Map | ↱ Turn | ☰ List ]` nền `#E01C1C20`, tab đang chọn nổi bật với vòng tròn xanh `#1A73E8` (giống nút Map trên ảnh Gnavi gốc).

### 4.2 Các Card Phụ (Secondary Column trong Coolwalk)

| Card phụ | Dữ liệu / Hợp đồng liên kết | Chức năng tương tác |
| :--- | :--- | :--- |
| **Live `410×502` Redmi Watch 5 Lite Twin Preview** | `WatchMapColorMode` + `WatchRenderEngine` | Hiển thị bản sao trực tiếp của mặt đồng hồ 410×502 ngay cạnh bản đồ! Nút chuyển nhanh giữa `CHROMATIC_EMOJI_GNAVI`, `MONO_TACTICAL_ASCII`, và `FULL_COLOR_RASTER_410X502` + pill trạng thái `WatchConnectionGatekeeper`. |
| **Universal Media Player Card** | `ExternalMediaState` (`MediaSessionManager` qua `MultiAppNotificationBridgeService`) + `OrchestratorCommand.MediaTransport` | Hiển thị Spotify / YouTube Music / Zing MP3 đang phát: tên bài, ca sĩ, thanh tiến độ, nút `⏮` / `⏸/▶` / `⏭`. Hiện badge **`DUCK 25%`** khi đang đọc TTS chỉ đường, cảnh báo Waze hoặc trả lời Gemini! |
| **Gemini Voice Waveform Pill & Dual-Nav Card** | `OrchestratorCommand.TriggerWristGemini`, `StartNavigation` | Sóng âm khi `WristVoiceSessionService` đang mở mic Dual-Mic ENC của đồng hồ; hiển thị thẻ trả lời Gemini mới nhất với nút 1 chạm **`Dẫn đường (mode=l) + Bật Waze Radar`**. |
| **Quick Destination & PiP Control** | `ZeroApiRoutingEngine` + `TravelMode` | `🎙️ Voice`, `⭐ Saved Places`, `📋 Paste GG Maps Link` (giải mã `maps.app.goo.gl`, `geo:`, `lat,lng`), Toggle **`TravelMode`** (`TWO_WHEELER="l"`, `CAR="d"`, `WALK="w"`, `BICYCLE="b"`), nút mở **Google Maps PiP** (chừa khung `16:9` trong Tablet). |

### 4.3 Hành vi Nút **1-Tap 4-Way Cycle / Lock Button**

| Thao tác | Hành vi | Phản hồi |
| :--- | :--- | :--- |
| **Short Tap** | Xoay vòng tuần tự: `AUTO 4W → 0° → 90° → 180° → 270° → AUTO 4W` | Haptic tick + chip toast `Đã khóa 180° (USB ▲)` |
| **Long Press** | Mở sheet chọn thẳng góc + bật/tắt `Ép cảm biến 4 hướng` + `Tự khóa khi > 15 km/h` | Haptic confirm + lưu DataStore |
| **Double Tap** | Khóa nhanh góc hiện tại (`SCREEN_ORIENTATION_LOCKED`) | Tiện lợi khi vừa kẹp máy vào giá đỡ |

---

## 5. Onboarding & Xiaomi / Mi Fitness Permission Doctor

Trên Xiaomi HyperOS / MIUI, Samsung OneUI và máy tính bảng Android 13–15, cầu nối thông báo, điều khiển media qua `MediaSessionManager`, và trigger Gemini rảnh tay dễ bị hệ điều hành chặn ngầm. **Permission Doctor** tự động kiểm tra và dẫn người dùng tới đúng màn hình cài đặt chỉ bằng 1 chạm.

### 5.1 Luồng Kiểm tra & Tự động Sửa lỗi

```mermaid
flowchart TD
    Start["Mở App lần đầu / Bấm Badge Cảnh báo"] --> Scan["PermissionDoctorEngine.runAllChecks()"]
    Scan --> C1{"BT Connect + Redmi Watch 5 Lite?"}
    C1 -- "Chưa" --> Fix1["Xin BLUETOOTH_CONNECT & mở Cài đặt BT"]
    C1 -- "OK" --> C2{"Precise Location + GPS?"}
    C2 -- "Chưa" --> Fix2["Xin ACCESS_FINE_LOCATION + bật GPS"]
    C2 -- "OK" --> C3{"MultiAppNotificationBridgeService bật?"}
    C3 -- "Chưa" --> Fix3["Hướng dẫn 'Cho phép cài đặt bị hạn chế' (API 33+) -> Mở NLS"]
    C3 -- "OK" --> C4{"Mi Fitness đã bật thông báo App?"}
    C4 -- "Chưa xác nhận" --> Fix4["Mở com.xiaomi.wearable + Bắn thẻ Gnavi Chroma test -> User tick PASS"]
    C4 -- "OK" --> C5{"ROLE_CALL_REDIRECTION? (Tùy chọn)"}
    C5 -- "Chưa" --> Fix5["RoleManager intent (fallback: MediaSession double-tap ⏭⏭)"]
    C5 -- "OK/Skip" --> C6{"OEM Autostart & Battery No Restrictions?"}
    C6 -- "Chưa" --> Fix6["Mở Autostart HyperOS / Pin Không hạn chế"]
    C6 -- "OK" --> Ready["Score >= 8/10 • Sẵn sàng chạy Coolwalk HUD & USB Lab"]
```

### 5.2 Bảng Checklist Chi tiết

| # | Hạng mục | Kiểu kiểm tra | Bắt buộc? | Cách phát hiện tự động | Hành động 1 chạm / Deep-link |
| :---: | :--- | :--- | :---: | :--- | :--- |
| 1 | **Bluetooth Connect & Scan** (API 31+) | `AUTO` | Có | `checkSelfPermission(BLUETOOTH_CONNECT)` + `bondedDevices` có `"Redmi Watch 5 Lite"` | Xin runtime permission → `ACTION_BLUETOOTH_SETTINGS` |
| 2 | **Vị trí chính xác (`ACCESS_FINE_LOCATION`)** | `AUTO` | Có | `checkSelfPermission` + `isProviderEnabled(GPS_PROVIDER)` | Xin runtime permission → `ACTION_LOCATION_SOURCE_SETTINGS` |
| 3 | **Micro & Thông báo (`RECORD_AUDIO`, `POST_NOTIFICATIONS`)** | `AUTO` | Có | `checkSelfPermission` (Android 13+ bắt buộc `POST_NOTIFICATIONS`) | Xin runtime permission trực tiếp |
| 4 | **`MultiAppNotificationBridgeService` (NLS + MediaSession)** | `AUTO` | Có | `NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(pkg)` + `requestRebind()` (tự cấp luôn quyền `MediaSessionManager.getActiveSessions` cho Coolwalk Media Card!) | Mở `ACTION_NOTIFICATION_LISTENER_SETTINGS` + hướng dẫn **"Cho phép cài đặt bị hạn chế"** (sideload APK API 33–35) |
| 5 | **Mi Fitness → Thông báo ứng dụng** (`com.xiaomi.wearable`) | `MANUAL_CONFIRM` | Có | Android không cho đọc cấu hình bên trong Mi Fitness → yêu cầu gửi thẻ thật | `[Mở Mi Fitness]` + chỉ dẫn: *Thiết bị → Thông báo ứng dụng → Bật "Redmi Watch CoPilot" & TẮT "Chỉ nhận khi màn hình khóa"* + **`[Bắn thẻ test Gnavi Chroma]`** → `[Đã thấy trên đồng hồ]` |
| 6 | **`GeminiCallRedirectionService` Role** (`*999` 0ms) | `AUTO` | Khuyến nghị | `RoleManager.isRoleHeld(ROLE_CALL_REDIRECTION)` (check `isRoleAvailable` — tablet Wi-Fi có thể không có Telephony) | `createRequestRoleIntent(...)` — nếu không hỗ trợ, hiển thị `Không khả dụng trên tablet Wi-Fi; dùng double-tap ⏭️⏭️ MediaSession` |
| 7 | **Bỏ tối ưu Pin (`No Restrictions`)** | `AUTO` | Có | `PowerManager.isIgnoringBatteryOptimizations(pkg)` | `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` |
| 8 | **OEM Autostart & Khóa đa nhiệm** | `MANUAL_CONFIRM` | Có (Xiaomi) | Phát hiện `Build.MANUFACTURER` | **Xiaomi/Redmi/POCO:** `AutoStartManagementActivity` + khóa ổ khóa Recents; **Samsung:** loại trừ *Sleeping Apps*; **Tablet thuần:** tự bỏ qua |
| 9 | **Waze / Waze Mod Package Picker** | `AUTO` | Tùy chọn | Quét gói `*waze*` & kết quả sniff từ NLS | Mở modal tick chọn mọi bản Waze gốc/mod |
| 10 | **Health Connect (SiFli 5-System GNSS)** | `AUTO` | Tùy chọn | `HealthConnectClient.getSdkStatus(ctx)` | Mở Health Connect cấp quyền đọc Workout/GPX |

### 5.3 Mã Kotlin `OemSettingsNavigator`

```kotlin
package com.redmiwatch.navcopilot.hud.doctor

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable

enum class CheckStatus { PASS, WARN, BLOCKED, MANUAL_CONFIRM, NOT_APPLICABLE }

@Immutable
data class DoctorCheckItem(
    val id: String,
    val titleVi: String,
    val whyNeededVi: String,
    val status: CheckStatus,
    val mandatory: Boolean,
    val detailText: String,
    val actionLabel: String,
    val secondaryActionLabel: String? = null,
)

object OemSettingsNavigator {

    const val MI_FITNESS_PKG = "com.xiaomi.wearable"

    fun openOemAutostart(context: Context): Boolean {
        val brand = Build.MANUFACTURER.lowercase()
        val candidates = when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                ),
                Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT),
            )
            brand.contains("oppo") || brand.contains("realme") -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.coloros.safecenter",
                        "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                    )
                )
            )
            brand.contains("vivo") -> listOf(
                Intent().setComponent(
                    ComponentName(
                        "com.iqoo.secure",
                        "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                    )
                )
            )
            else -> emptyList()
        }

        for (intent in candidates) {
            runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            }
        }
        return openAppDetails(context)
    }

    fun openMiFitnessApp(context: Context): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(MI_FITNESS_PKG)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$MI_FITNESS_PKG"))
        return runCatching {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    fun openNotificationListenerSettings(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    fun openAppDetails(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)

    fun openIgnoreBatteryOptimizations(context: Context): Boolean {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(direct); true }
            .recoverCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
    }
}
```

### 5.4 Doctor Health Score & Xuất JSON Chẩn đoán

- **Health Score (`X/10 Sẵn sàng`):** 🟢 *Sẵn sàng đi đường* (đủ mục bắt buộc + Mi Fitness đã xác nhận thấy thẻ test) / 🟡 *Sẵn sàng chạy Lab* / 🔴 *Bị chặn*.
- **Restricted Settings Helper (API 33–35):** Do cài qua `adb install`, hiển thị hướng dẫn 3 bước (*App Info → 3 chấm → Cho phép cài đặt bị hạn chế → Bật NLS*).
- **Export JSON ẩn thông tin cá nhân:** Chép `SDK`, `brand/model`, `NLS`, `Role`, `BatteryOpt`, `Watch BT/HFP`, `Detected Waze packages`, `Active MediaSession apps` ra clipboard để debug qua USB.

---

## 6. Interactive USB Bench Simulation & Watch Calibration Lab

Mô-đun `:lab` (`WatchAndVoiceLabController`) cho phép lập trình và kiểm thử **ngay tại bàn làm việc với cáp USB Debugging cắm vào tablet/điện thoại**, đi qua **chính xác cùng pipeline dữ liệu thật** (`CrossAppOrchestrationBus` → `DualNavFusionEngine` → `Coolwalk HUD` & `WatchRenderEngine` → `Mi Fitness Notification Repost` & `WristVoiceBridge`).

### 6.1 Kiến trúc Pipeline Chung (Live vs. USB Bench Lab)

```mermaid
flowchart LR
    subgraph Sources ["Nguồn dữ liệu"]
        Live["Live Sensors<br/>(NLS + MediaSessionManager +<br/>FusedLocation + BT Gate)"]
        Sim["USB Bench Simulator<br/>(VN Route Player + Coolwalk<br/>Cross-App Event Injector)"]
    end

    Bus["CrossAppOrchestrationBus<br/>(OrchestratorCommand &<br/>ExternalMediaState)"]
    Fusion["DualNavFusionEngine<br/>(500m -> 200m -> 50m<br/>+ Waze Preemption)"]
    HUD["Android Auto Coolwalk HUD<br/>(Gnavi × Waze Mod + Twin<br/>+ Media + 4-Way)"]
    Watch["WatchRenderEngine<br/>(Chromatic Emoji Gnavi /<br/>Mono ASCII / Raster 410×502)"]
    Voice["WristVoiceBridge<br/>(WristVoiceSessionService<br/>BT SCO HFP + Ducking)"]
    Log["Lab Logcat Console<br/>(Lọc tag & Export)"]

    Live --> Bus
    Sim --> Bus
    Bus --> Fusion
    Fusion --> HUD
    Fusion --> Watch
    Bus --> HUD
    Sim -- "Test Card / Glyph Calibrator" --> Watch
    Sim -- "SCO Loop / Triggers" --> Voice
    Fusion --> Log
    Watch --> Log
    Voice --> Log
```

### 6.2 Wireframe Màn hình USB Bench Simulation & Calibration Lab

```text
+------------------------------------------------------------------------------+
| [<- HUD]   🧪 USB BENCH & WATCH CALIBRATION LAB       [LIVE | ● LAB MODE]    |
+------------------------------------------------------------------------------+
| 1. ROUTE & CROSS-APP SCENARIO PLAYER                                         |
|  Kịch bản: [ Coolwalk Cross-App (Gnavi+Waze+Spotify) ▼ ] Tốc độ: [1x][●3x][5x]|
|  [▶ Play] [⏸ Pause] [⏭ Step] [↻ Reset]  [x] Mock Speed/Map  [☀️ Day | 🌙 Night]|
|  Tiến độ: ▓▓▓▓▓▓▓▓░░░░░░ 18/30 • ↱ 487m Võ Văn Kiệt | Spotify: DUCKED 25%   |
+------------------------------------------------------------------------------+
| 2. BƠM SỰ KIỆN 1 CHẠM (Gnavi × Waze Mod × Coolwalk Injector)                 |
|  [↱ 487m Võ Văn Kiệt] [↻ Vòng xoay 3] [🏁 DESTINATION_ARRIVED (Auto-Sleep)]  |
|  [🚓 POLICE_TRAP 300m] [📸 RED_LIGHT 50] [💨 Spike 68/50 (#FF1744)]           |
|  [🎵 Spotify Play/Next] [🤖 Gemini -> StartNav(l)+Waze] [Tab: 🗺️|↱|☰]       |
|  [🔌 Giả lập Ngắt BT]   [🟢 Giả lập Kết nối BT]                              |
+------------------------------------------------------------------------------+
| 3. HIỆU CHUẨN ĐỒNG HỒ & CHẾ ĐỘ MÀU (WatchMapColorMode)                       |
|  Chế độ: [● CHROMATIC_EMOJI_GNAVI] [MONO_TACTICAL_ASCII] [RASTER_410X502]    |
|  [🔥 Fire Watch Test Card]  Mẫu: [ Gnavi 487m + Waze ▼ ]   Latency: ~180 ms  |
|  Glyph & Color-Emoji Calibrator (Chống ô vuông □ tofu):                      |
|   Khối màu: [● 🟦🟨🟩🟥🔵] [⬜⬛]  Biển: [● ⭕50 🔵29]  Cỡ dòng: [16|18|●20]  |
|   [Gửi bảng test ký tự]   -> Đánh dấu: [PASS 0 tofu] [Có □ -> Fallback ASCII]|
+------------------------------------------------------------------------------+
| 4. KIỂM THỬ ÂM THANH & PHÍM ĐỒNG HỒ (BT HFP SCO Loop)                        |
|  SCO Device: Redmi Watch 5 Lite (TYPE_BLUETOOTH_SCO) — ● Sẵn sàng (mSBC 16k) |
|  [🎙️🔊 Test Watch Mic/Speaker SCO Loop (3s)]                                 |
|   Mic RMS: [|||||||||||.......] -18 dBFS | SCO Connect: 420 ms | Release: OK |
|  Triggers: [⏭️ Double-Tap -> Gemini] [⏮️ Repeat Nav] [📞 *999 Dry-Run 0ms]    |
+------------------------------------------------------------------------------+
| 5. CONSOLE LOG TRỰC TIẾP  [ALL][BUS][BT_GATE][THROTTLE][WATCH][SCO][MEDIA]   |
|  15:49:02.110 BUS        PreemptHazardAlert(RED_LIGHT_CAMERA, 300m)          |
|  15:49:02.135 MEDIA      Spotify ducked 100% -> 25% (TRANSIENT_MAY_DUCK)     |
|  15:49:02.310 WATCH_PUSH CHROMATIC_EMOJI_GNAVI preempt id=9042 (175ms)       |
|  15:49:06.100 WATCH_PUSH Silent restore GG Maps 487m (shouldVibrate=false)   |
|                                                         [📋 Copy] [🗑 Clear]  |
+------------------------------------------------------------------------------+
```

### 6.3 Bộ Kịch bản Kiểm thử Việt Nam Tích hợp sẵn (`BuiltInLabScenarios`)

| ID Kịch bản | Tuyến đường & Kịch bản | Các thành phần được kiểm chứng | Thời lượng (`1x`) |
| :--- | :--- | :--- | :---: |
| `sg_gnavi_vovankiet` | **Sài Gòn — Võ Văn Kiệt / Bến Thành (`TWO_WHEELER="l"`)** (tái hiện đúng ảnh tham chiếu!) | Card `↱ 487 m Rẽ phải • Võ Văn Kiệt`, `50` / `29 km/h`, `32 ph \| 15 km \| 16:22` + progress bar, chuyển đổi **Day `#F8F4F0` ↔ Night `#0B1018`**, chuyển tab **`[🗺️ \| ↱ \| ☰]`**, spike `68/50 km/h` nháy `#FF1744`, và `DESTINATION_ARRIVED` | ~85s |
| `coolwalk_cross_app` | **Android Auto Cross-App Orchestration (GG Maps + Waze Mod + Spotify + Gemini)** | Spotify đang phát (`ExternalMediaState`) → Waze Mod bắn `POLICE_TRAP` + `RED_LIGHT_CAMERA` (`PreemptHazardAlert`) → **duck Spotify xuống 25%**, trượt pill đỏ trên Coolwalk & Watch → **khôi phục im lặng** (`shouldVibrate=false`) thẻ GG Maps → double-tap `⏭️⏭️` mở Gemini → phát `OrchestratorCommand.StartNavigation(..., TravelMode.TWO_WHEELER, wakeWazeRadar=true)` + `MediaTransport(NEXT)` | ~90s |
| `throttle_ql1` | **Quốc lộ 1A — Test Chống Spam Rung** | Đếm lùi `1200m → 500m → 480m → 350m → 200m → 180m → 50m → 20m` → khẳng định Mi Fitness chỉ rung đúng **4 lần** (`New`, `500m`, `200m`, `50m / Rẽ ngay!`) | ~45s |
| `preempt_stress` | **Stress Test Hàng đợi Ưu tiên** | `TURN_LEFT 50m` + `RED_LIGHT_CAMERA 300m` + `OVERSPEED_LIMIT 74/50` + Gemini Card đồng thời → khẳng định `PREEMPT_IMMEDIATE` chen ngang an toàn & không làm mất thẻ chỉ đường gốc | ~35s |

### 6.4 Cấu trúc Dữ liệu `LabScenarioEvent`

```kotlin
package com.redmiwatch.navcopilot.lab.model

import androidx.compose.runtime.Immutable
import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode

@Immutable
data class LabScenario(
    val id: String,
    val titleVi: String,
    val descriptionVi: String,
    val configuredLimitKmh: Int = 50,
    val defaultMapColorMode: WatchMapColorMode = WatchMapColorMode.CHROMATIC_EMOJI_GNAVI,
    val events: List<LabScenarioEvent>,
)

sealed interface LabScenarioEvent {
    val offsetMs: Long
    val labelVi: String

    data class NavUpdate(
        override val offsetMs: Long,
        override val labelVi: String,
        val maneuver: ManeuverType,         // vd: TURN_RIGHT, ROUNDABOUT_EXIT_3, U_TURN_LEFT
        val distanceMeters: Int,
        val startDistanceMeters: Int,
        val streetName: String,             // vd: "Võ Văn Kiệt"
        val speedKmh: Int,                  // vd: 29
        val remainingMinutes: Int,          // vd: 32
        val remainingDistanceKm: Float,     // vd: 15.0f
        val etaClock: String,               // vd: "16:22"
        val progressRatio: Float,           // 0f..1f
        val lanes: List<String> = emptyList(),
    ) : LabScenarioEvent

    data class HazardInject(
        override val offsetMs: Long,
        override val labelVi: String,
        val hazardType: HazardType,         // POLICE_TRAP, RED_LIGHT_CAMERA, SPEED_CAMERA, OVERSPEED_LIMIT...
        val distanceMeters: Int,
        val roadLabel: String,
        val sourcePkg: String = "app.rvx.waze",
    ) : LabScenarioEvent

    data class MediaUpdate(
        override val offsetMs: Long,
        override val labelVi: String,
        val mediaState: ExternalMediaState,
        val simulateDuckPercent: Int? = null, // vd: 25 khi đang đọc cảnh báo Waze
    ) : LabScenarioEvent

    data class GeminiCrossAppCommand(
        override val offsetMs: Long,
        override val labelVi: String,
        val question: String,
        val answerShort: String,
        val navQuery: String? = null,
        val mode: TravelMode = TravelMode.TWO_WHEELER,
        val wakeWazeRadar: Boolean = true,
    ) : LabScenarioEvent

    data class SwitchTab(
        override val offsetMs: Long,
        override val labelVi: String,
        val tab: CockpitViewTab,
    ) : LabScenarioEvent

    data class BtStateChange(
        override val offsetMs: Long,
        override val labelVi: String,
        val connected: Boolean,
        val hfpReady: Boolean = connected,
    ) : LabScenarioEvent

    data class ArriveDestination(
        override val offsetMs: Long,
        override val labelVi: String,
    ) : LabScenarioEvent
}
```

### 6.5 Hai Công cụ Hiệu chuẩn Bàn làm việc

#### A. **Chromatic Glyph & Line-Wrap Calibrator (`WatchMapColorMode`)**
1. Chọn chế độ **`CHROMATIC_EMOJI_GNAVI`** (mặc định trên Mi Fitness gốc), **`MONO_TACTICAL_ASCII`**, hoặc kiểm thử thẻ **`FULL_COLOR_RASTER_410X502`** trên Watch Twin Preview.
2. Bắn thẻ test kiểm chứng các nhóm emoji màu dùng trong Gnavi Watch Card: khối mini-map (`🟦`, `🟨`, `🟩`, `🟥`, `🔵`, `⬛`), biển tốc độ (`⭕50`, `🔵29km/h`), cảnh báo Waze (`🚓`, `📸`, `⚠️`), và thanh tiến độ (`▓/░`, `█/▒`).
3. Người dùng tick những ký tự hiển thị sạch trên **Redmi Watch 5 Lite** (zero `□` tofu, không tràn dòng). Nếu firmware SiFli hiển thị `□` cho emoji nào, calibrator tự động đổi sang fallback (`MONO_TACTICAL_ASCII` hoặc ký tự thay thế) và lưu **`WatchDisplayProfile`** vào DataStore.

#### B. **Test Watch Mic / Speaker SCO Loop (`3 giây`)**
1. Gọi `gatekeeper.requestStartWristVoice()` & khởi chạy `WristVoiceSessionService` (`connectedDevice|microphone` chuẩn Android 14/15).
2. Định tuyến `audioManager.setCommunicationDevice(watchScoDevice)` (`TYPE_BLUETOOTH_SCO`, fallback `startBluetoothSco()` trên API 29–30). Đo độ trễ kết nối (`ms`, timeout `3000ms`).
3. Thu `3000ms` từ **Dual-Mic ENC** của đồng hồ (hiển thị thước đo dBFS live), sau đó phát lại / đọc TTS tiếng Việt qua loa đồng hồ (ducking Spotify xuống 25%).
4. Trong block `finally {}`: bắt buộc giải phóng `clearCommunicationDevice()`, dừng `WristVoiceSessionService`, và gọi `gatekeeper.onWristVoiceFinished()`.

---

## 7. Hợp đồng Dữ liệu & Tích hợp Liên mô-đun (`#11` + `#16`)

Mọi trạng thái của `:hud` và `:lab` tuân thủ tuyệt đối các hợp đồng dùng chung trong `com.redmiwatch.navcopilot.core.model` & `com.redmiwatch.navcopilot.core.contract`:

| Interface / Model / Flow | Mô-đun cung cấp | Vai trò trong `:hud` / `:lab` |
| :--- | :--- | :--- |
| `WatchConnectionGatekeeper` (`isWatchConnectedFast`, `isWatchConnected`, `isLabBypassEnabled`, `setLabBypassEnabled(Boolean)`, `state: StateFlow<GatekeeperState>`, `connectedWatch: StateFlow<ConnectedWatchInfo?>`, `requestStartRide(...)`, `requestStartWristVoice()`, `onWristVoiceFinished()`, `stopRideImmediately(...)`) | `:core:contract` | Cập nhật pill `Redmi Watch 5 Lite BT`, điều khiển `keepScreenOn`, ngủ 0% pin, handoff `WristVoiceSessionService`, Lab Bypass |
| `CrossAppOrchestrationBus` (`commands: SharedFlow<OrchestratorCommand>`) | `:core:orchestrator` | Trung tâm phối hợp Android Auto "Coolwalk": `StartNavigation(query, mode, wakeWazeRadar)`, `MediaTransport(action)`, `TriggerWristGemini(source)`, `PreemptHazardAlert(hazard)`, `SwitchCockpitTab(tab)` |
| `ZeroApiRoutingEngine.launch(dest, travelMode)` / `resolveShortLink(url)` | `:core` | Phục vụ `Saved Places`, `Paste GG Maps Link`, `TravelMode` (`TWO_WHEELER="l"`, `CAR="d"`, `WALK="w"`, `BICYCLE="b"`), handoff từ Gemini |
| `PhoneGpsSpeedometerEngine.telemetry: StateFlow<SpeedTelemetry?>` | `:core` | Cấp `speedKmh`, `rawSpeedMps`, `configuredLimitKmh`, `dynamicLimitKmh`, `effectiveLimitKmh`, `isOverspeed`, `latitude`, `longitude`, `bearingDegrees`, `horizontalAccuracyMeters`, `timestampEpochMs` cho biển `50` + bong bóng `29 km/h` |
| `DualNavFusionEngine.uiState: StateFlow<FusedUiState>` | `:fusion` | Cấp `ManeuverType` (24 giá trị), `HazardType` (10 giá trị), `DispatchPriority` (4 giá trị), tóm tắt chuyến đi (`32 ph \| 15 km \| 16:22`, `progressRatio`), `ExternalMediaState` & thẻ Gemini |
| `MapLibre` (`:map:engine`) | `:map:engine` | Vẽ Primary Map Pane Full-Color Gnavi × Waze Mod (`OpenFreeMap` Day `#F8F4F0` / Night `#0B1018`, tuyến `#1A73E8` + chevron trắng, 60° bearing-lock) |
| `WatchRenderEngine` (`ChromaticGnaviNotificationRenderer` & `GnaviWazeWatchRasterRenderer`) / `MiFitnessNotificationDispatcher` | `:watch-render` | Nuôi Live `410×502` Watch Twin Preview (`WatchMapColorMode`), nút `Fire Watch Test Card`, `Glyph Calibrator` (tôn trọng `shouldVibrate`, `isSilentRestore`) |
| `WristVoiceBridge` (+ `WristVoiceSessionService` type `connectedDevice\|microphone` + `WatchMediaSessionBridge`) | `:voice` | Nút `🎙️ Voice`, `Test Watch Mic/Speaker SCO Loop`, double-tap `⏭️⏭️` & `GeminiCallRedirectionService` (`*999` 0ms) |
| `WatchAndVoiceLabController` | `:lab` | Route Player, Injector kịch bản Coolwalk Cross-App, chuyển đổi `Live` / `Lab` |
| `DisplayProfileStore` (DataStore Preferences) | `:data` | Lưu `OrientationMode`, `CockpitViewTab`, `WatchMapColorMode`, `configuredLimitKmh`, `TravelMode`, `ThemeMode`, `WatchDisplayProfile` |

> **Quy tắc biên (Boundary Rule):** Module `:hud` không chứa regex parse notification hay trực tiếp gọi `BluetoothAdapter` / `AudioRecord` / `MediaSessionManager`. Chế độ Lab Bypass (`gatekeeper.setLabBypassEnabled(true)`) luôn hiển thị banner vàng `"LAB OVERRIDE ĐANG BẬT"` để tránh bỏ quên khi ra đường.

---

## 8. Lộ trình Triển khai (M0 → M6) & Kiểm thử Nghiệm thu `adb`

### 8.1 Các Mốc Triển khai (Windows + USB Debugging)

| Mốc | Phạm vi bàn giao | Tiêu chí hoàn thành (Definition of Done) |
| :---: | :--- | :--- |
| **M0** | Portable JDK 17 + Android Command-Line Tools (`platforms;android-34`, `build-tools;34.0.0`, `adb`). Tạo skeleton Gradle đa mô-đun. | Build APK debug sạch, `adb install -r` lên tablet/điện thoại thành công. |
| **M1** | `WatchConnectionGatekeeper` + `CoPilotOrchestratorService` (`connectedDevice\|location\|mediaPlayback\|specialUse`) + **Full 4-Way Orientation Engine (`0°/90°/180°/270°`)**. | Xoay đủ 4 hướng (kể cả `180° Reverse Portrait`), không rớt state; ngắt BT đồng hồ → Service ngủ 0% pin. |
| **M2** | **Android Auto "Coolwalk" HUD + Gnavi × Waze Mod Full-Color Map (`MapLibre` + `OpenFreeMap`)**: 6 vùng Gnavi, `50`/`29 km/h` nháy `#FF1744`, `32 ph\|15 km\|16:22`, `[🗺️\|↱\|☰]`, Zero-API `TravelMode.TWO_WHEELER ("l")`. | Render mượt bản đồ Day/Night, phóng thẳng Google Maps xe máy từ Saved Places hoặc link `maps.app.goo.gl`. |
| **M3** | **Permission Doctor (Xiaomi HyperOS/Mi Fitness)** + **USB Bench Lab** (`sg_gnavi_vovankiet`, `coolwalk_cross_app`, `Watch Twin Preview`, Chromatic Glyph Calibrator). | Gửi thẻ `CHROMATIC_EMOJI_GNAVI` thật lên Redmi Watch 5 Lite, lưu profile zero `□` tofu. |
| **M4** | **Multi-App Bridge & Cross-App Bus** (`MultiAppNotificationBridgeService`, Arrow Bitmap Classifier, Waze Mod Sniffer, `MediaSessionManager` cho Spotify/YT Music, `500m→200m→50m` throttling + silent restore). | Chạy `throttle_ql1` thấy đúng 4 nhịp rung; chạy `coolwalk_cross_app` thấy Spotify duck 25%, Waze preempt đỏ, GG Maps restore im lặng. |
| **M5** | **Wrist Gemini Voice** (`WatchMediaSessionBridge` double-tap `⏭️⏭️` + `GeminiCallRedirectionService` `*999` 0ms + `WristVoiceSessionService` (`connectedDevice\|microphone`) + BT SCO HFP + TTS Ducking). | `Test Watch Mic/Speaker SCO Loop` thu rõ từ Dual-Mic ENC, phát loa đồng hồ, nhả SCO & dừng FGS `< 100ms`. |
| **M6** | **Advanced Lab & Field Hardening** (`GnaviWazeWatchRasterRenderer` 410×502, Health Connect / `.gpx` SiFli GNSS, chạy thực địa 30–60 phút). | Ổn định nhiệt độ, không bị HyperOS kill trong 60 phút tắt màn hình. |

### 8.2 Bộ Lệnh Kiểm thử Nghiệm thu `adb` (Windows PowerShell 5.1)

> Sử dụng `applicationId` chuẩn `com.redmiwatch.navcopilot` (đúng cú pháp **Windows PowerShell 5.1** — không dùng `&&` hay `grep`).

#### TC-01: Cài đặt sạch APK & mở `.MainActivity`
```powershell
adb devices
adb install -r -g .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.redmiwatch.navcopilot/.MainActivity
```
**Kỳ vọng:** `Success`, ứng dụng mở không crash (`AndroidRuntime:E` trống).

#### TC-02: Kiểm chứng Full 4-Way Orientation (`0°`, `90°`, `180°`, `270°`)
```powershell
adb shell settings put system accelerometer_rotation 0
foreach ($rot in 0, 1, 2, 3) {
    adb shell settings put system user_rotation $rot
    Start-Sleep -Seconds 2
    adb shell dumpsys window | Select-String "mCurrentRotation"
}
adb shell settings put system accelerometer_rotation 1
```
**Kỳ vọng:** Khớp cả 4 góc `ROTATION_0`, `ROTATION_90`, `ROTATION_180` (USB hướng lên, cutout dưới không che switcher `[🗺️|↱|☰]`), `ROTATION_270`.

#### TC-03: Notification Listener & Mi Fitness Repost Log
```powershell
adb shell cmd notification allow_listener com.redmiwatch.navcopilot/com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService
adb shell dumpsys notification --noredact | Select-String "MultiAppNotificationBridgeService|com.redmiwatch.navcopilot"
adb logcat -c
adb logcat -s WatchNav:* BtGate:* Throttle:* WatchPush:* ScoBridge:* CrossBus:* MediaBridge:*
```
**Kỳ vọng:** Thấy log không có `FLAG_ONGOING_EVENT`, đúng nhịp `500m → 200m → 50m`, `PREEMPT_IMMEDIATE` rung đỏ, và `silent restore` (`shouldVibrate=false`) không rung lặp.

#### TC-04: `ForegroundService` Types (Android 14/15) & Ngủ 0% Pin
```powershell
adb shell dumpsys activity services com.redmiwatch.navcopilot | Select-String "CoPilotOrchestratorService|WristVoiceSessionService|foregroundServiceType|isForeground"
adb shell dumpsys power | Select-String "com.redmiwatch.navcopilot|PARTIAL_WAKE_LOCK"
```
**Kỳ vọng:** `CoPilotOrchestratorService` (`connectedDevice|location|mediaPlayback|specialUse`), `WristVoiceSessionService` (`connectedDevice|microphone`). Ngắt BT đồng hồ → dừng service, **0 wake lock**.

#### TC-05: `GeminiCallRedirectionService` Role & Double-Tap `⏭️⏭️` Wrist Trigger
```powershell
adb shell cmd role get-role-holders android.app.role.CALL_REDIRECTION
# Giả lập double-tap NEXT trong 600ms để gọi Gemini qua BT SCO
adb shell input keyevent KEYCODE_MEDIA_NEXT
Start-Sleep -Milliseconds 250
adb shell input keyevent KEYCODE_MEDIA_NEXT
```
**Kỳ vọng:** Mở phiên Gemini (`WristVoiceSessionService`), `KEYCODE_MEDIA_PREVIOUS` đọc lại bước rẽ & tốc độ.

#### TC-06: Bluetooth HFP SCO Routing & Audio Ducking
```powershell
adb shell dumpsys audio | Select-String "BT_SCO|mCommunicationDevice|AudioFocus"
adb shell dumpsys bluetooth_manager | Select-String "Redmi Watch|HFP|HeadsetService"
```
**Kỳ vọng:** Trong 3s SCO Loop, `CommunicationDevice` trỏ tới `TYPE_BLUETOOTH_SCO` (`Redmi Watch 5 Lite`); kết thúc lập tức trả về `null`.

#### TC-07: Doze Mode Survival
```powershell
adb shell dumpsys deviceidle whitelist +com.redmiwatch.navcopilot
adb shell dumpsys deviceidle force-idle
# Bắn thẻ test sau 30s rồi thoát Doze
adb shell dumpsys deviceidle unforce
```
**Kỳ vọng:** Thông báo vẫn chuyển tiếp lên đồng hồ bình thường; `MultiAppNotificationBridgeService` không bị đóng băng.

#### TC-08: Coolwalk Gnavi × Waze Mod UI & `WatchMapColorMode`
```powershell
# Mở màn hình chính và theo dõi log chuyển tab + mode màu Watch + render MapLibre
adb logcat -c
adb logcat -s HudCoolwalk:* MapEngine:* WatchPush:*
```
**Thao tác nghiệm thu:** Chạy kịch bản `sg_gnavi_vovankiet` ở `1x`, bật lần lượt `Day #F8F4F0` / `Night #0B1018`, chuyển cả 3 tab `[🗺️ | ↱ | ☰]`, bấm spike `68/50 km/h` xác nhận bong bóng tốc độ nháy `#FF1744`, kiểm tra Watch Twin khớp 100% với thẻ đẩy sang Redmi Watch 5 Lite (`CHROMATIC_EMOJI_GNAVI`).

#### TC-09: Android Auto Cross-App Orchestration & `MediaSessionManager`
```powershell
# Kiểm tra Spotify / YouTube Music session đang được lắng nghe bởi NLS
adb shell dumpsys media_session | Select-String "spotify|youtube.music|com.redmiwatch.navcopilot|Sessions Stack"
```
**Thao tác nghiệm thu:** Phát Spotify thật (hoặc inject `coolwalk_cross_app`), kích hoạt Waze `RED_LIGHT_CAMERA` → xác nhận log `MEDIA` báo `DUCKED 25%`, sau đó chạy `Gemini -> StartNavigation(TWO_WHEELER, wakeWazeRadar=true)` → xác nhận chuyển đúng Google Maps `mode=l` + đánh thức Waze Mod.

---

## 9. Rủi ro Kỹ thuật & Phương án Dự phòng (Fallback Matrix)

| Rủi ro thực tế | Tác động | Phát hiện sớm | Phương án dự phòng (Fallback) |
| :--- | :--- | :--- | :--- |
| **Xiaomi HyperOS tắt `MultiAppNotificationBridgeService` sau 1–2 ngày** | Mất cầu nối Nav & mất quyền `MediaSessionManager` | Doctor báo `BLOCKED` | `requestRebind()`, khóa ổ khóa Recents, bật Autostart + Pin *Không hạn chế* |
| **APK sideload API 33–35 bị khóa nút NLS ("Restricted Settings")** | Không bật được listener | Từ chối bật + SDK >= 33 | Hướng dẫn 3 bước + nút `[Mở App Info]` ngay trong Doctor |
| **Firmware SiFli trên Redmi Watch 5 Lite hiển thị `□` cho emoji khối màu (`🟦🟨`)** | Mất thẩm mỹ thẻ `CHROMATIC_EMOJI_GNAVI` | Chromatic Glyph Calibrator | 1 chạm chuyển sang `MONO_TACTICAL_ASCII` (ASCII/Unicode BMP sạch) và lưu DataStore |
| **Bản đồ `OpenFreeMap` mất sóng 4G khi đi hầm/tỉnh xa** | Nền trắng không tải kịp tile | `MapEngine` timeout | Tự động chuyển tile cache cục bộ hoặc gợi ý chuyển sang tab **`↱ Turn`** (vector thuần `#000000`) |
| **Tablet Wi-Fi không có Telephony (`ROLE_CALL_REDIRECTION` unavailable)** | Không dùng được `*999` | `isRoleAvailable() == false` | Doctor đánh dấu `NOT_APPLICABLE`; dùng double-tap `⏭️⏭️` hoặc nút `🎙️ Voice` |
| **Mi Fitness nuốt thông báo khi gửi dồn `< 500ms`** | Mất cảnh báo Waze hoặc không khôi phục thẻ GG Maps | Kịch bản `preempt_stress` | Debounce `>= 700ms` cho update thường; `PREEMPT_IMMEDIATE` đổi unique Notification ID; silent restore dùng `shouldVibrate=false` |
| **Camera cutout che thanh `[🗺️\|↱\|☰]` khi xoay `180° Reverse Portrait`** | Khó bấm chuyển tab | TC-02 `user_rotation=2` | `enableEdgeToEdge()` + `WindowInsets.safeDrawing` bắt buộc trên mọi Scaffold |
