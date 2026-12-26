# HANDOFF — RedmiWatchNavCoPilot

Tài liệu bàn giao để tiếp tục trên tài khoản / phiên agent mới.

## Trạng thái
- Roadmap M0→M6 + UI Polish. **Hoàn tất: M0, M1, M2, M3, M4, M5, M6 & UI Polish** (`97/97` unit test, `:app:assembleDebug` OK — `app-debug.apk` 76 MB, `versionCode = 2`, `versionName = "1.0.0-m6"`).
  - Phân bổ test: `app: 17`, `bridge: 16`, `core: 4`, `data: 5`, `fusion: 7`, `hud: 15`, `lab: 2`, `map/engine: 3`, `voice: 12`, `watch-render: 16` (0 failures, 0 errors, 0 skipped).
- Spec gốc: `docs/handoff/00..04-*.md`. Skill dự án (kiến trúc + kịch bản Waze/GMaps): `docs/handoff/SKILL.md`.
- Script dựng môi trường (idempotent): `tools/env-setup.sh` (Android SDK 34/35/36, JDK 21, Gradle 8.8).

## Cách tiếp tục trên acc mới
1. Clone repo, chạy `bash tools/env-setup.sh`.
   - **Lưu ý VM:** nếu `~/.gradle/init.d/maven-central-mirror.gradle` trả HTTP `403 Forbidden` (Google Maven Central mirror bị chặn), hãy xóa file `~/.gradle/init.d/maven-central-mirror.gradle` để Gradle tải trực tiếp từ `repo.maven.apache.org`.
2. Copy `docs/handoff/SKILL.md` vào `~/.agents/skills/redmi-watch-nav-copilot/SKILL.md` (script đã tự tạo).
3. Build/test: `./gradlew testDebugUnitTest :app:assembleDebug --no-daemon --parallel --build-cache`.
4. Kiểm thử thực địa trên thiết bị thật theo checklist `TC-01..TC-09` bên dưới.

## Thiết kế đã chốt với user
- User đi **xe máy**, Redmi Watch 5 Lite là HUD chính (Mi Fitness gốc).
- **Cấm** `AccessibilityService` và `SYSTEM_ALERT_WINDOW` (an toàn app ngân hàng / VNeID).
- **Không Hilt** (manual DI trong `NavCoPilotApplication.kt`).
- App **không bao giờ đọc TTS giao thông**; chỉ hiển thị HUD đồng hồ + rung (`WatchOutputEvent.ttsScriptVi = null` cho mọi event không phải Gemini). TTS chỉ dành cho Wrist Gemini (M5) và SCO Loopback test trong `:lab`.
- 3 kịch bản: (1) GMaps thuần (dẫn đường: thông báo; không: standby/Speedo thủ công); (2) Waze Mod thuần (dẫn đường: full AIDL; không: Free-Drive Radar); (3) Song song GMaps + Waze Mod (WYN tương thích) với 4 nhánh con — chi tiết trong SKILL.md.
- Waze Mod Data API (AIDL `com.wazemod.api.IWazeModData`, nguồn: github.com/ShindouAris/morphe-patches). Mặc định đọc thụ động; tùy chọn headless lease 25s (heartbeat 10s, transaction `FIRST_CALL_TRANSACTION + 5`, protocol `2`) khi GMaps dẫn đường + đồng hồ kết nối.
- WYN (`com.wynauto.wyn`): tối đa 6 alerts, dữ liệu hết hạn 15s (watchdog fallback về GPS điện thoại).

## Đã hoàn thành trong M3 + M4
- **`:core`, `:data`, Manifest:** `NavSource.WYN`, `WatchAndFusionModels.kt`, `NotificationBridgeSink.kt`, DataStore prefs (`radarSourcePreference`, `wazeHeadlessLeaseEnabled`, `wazeHeadlessMuteEnabled`, `preferWazeWhenBothNavigating`, `manualSpeedoWhenIdle`, `miFitnessConfirmed`, `oemAutostartConfirmed`, `wazeAutoDetectEnabled`, `wazeWhitelistMap`, `watchFontProfile`), `<queries>` Waze Mod/WYN.
- **`:watch-render` (Layer 1 Stock Mi Fitness):** `GlyphFallbackRegistry` (3 tầng chống `□`), `WatchLineWrapCalculator`, `GlyphCalibrationSuite` (5 thẻ), `TacticalUnicodeMapRenderer`, `ChromaticGnaviNotificationRenderer` (bù góc xoay `0°/90°/180°/270°`), `MiFitnessNotificationDispatcher` (ping-pong slots `2101/2102`, `2201/2202`, `2301/2302`, cancel-before-post `40ms`, ZWSP/ZWNJ nonce, non-ongoing, silent restore), `WatchOutputEventConsumer`.
- **`:bridge`:** AIDL `IWazeModData.aidl` / `IWazeModListener.aidl`, `WazeModSourceDetector`, `WazeModBundleParser`, `WazeModDataApiClient`, `WazePackageSniffer`, `WazeParser`, `GoogleMapsParser` VN/EN, `ManeuverBitmapClassifier` 32×32, `TripSummaryExtractor`, `GeminiPipeline` + `GeminiIntentActionRouter`, `ExternalMediaSessionBridge`, `SbnSnapshotMapper`, `NotificationRouter`, `MultiAppNotificationBridgeService`.
- **`:fusion`:** `MilestoneThrottleStateMachine` (đô thị `500/200/50`, cao tốc `800/350/100`), `DualNavFusionEngine` (3 kịch bản + 4 nhánh song song, WYN 15s expiry, hazard cooldown 45s, preempt TTL + silent restore).
- **`:hud` & `:lab`:** `OemSettingsNavigator`, `PermissionDoctorEngine`, `PermissionDoctorScreen`, `CoolwalkCockpitScreen`, `BuiltInLabScenarios` (6 kịch bản VN), `VietnamRouteReplayEngine`, `UsbBenchLabScreen`.

## Đã hoàn thành trong M5 (Wrist Gemini Voice)
- **`:core`:** `WristVoiceContract.kt` (`WristTriggerSource`, `WristVoiceSessionState`, `ScoLoopbackResult`, `WristVoiceTriggerSink`, `WristVoiceTriggerProvider`).
- **`:voice`:**
  - `BluetoothScoAudioController.kt`: `VadEnergyCalculator` (RMS/dBFS + trailing silence `1400ms`), `ScoAudioPlatform` + `AndroidScoAudioPlatform` (API 31+ `setCommunicationDevice` + legacy fallback API 29–30, PCM 16kHz capture & playback), watchdog cứng `25s`, `Mutex` serialized.
  - `SmartTtsMixer.kt`: `TtsPriority` chỉ gồm `WRIST_GEMINI_SCO` / `LAB_LOOPBACK_SAMPLE` (cấm TTS giao thông), `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, luôn `abandonAudioFocusRequest` trong `finally`.
  - `SilentAudioAnchor.kt`: `AudioTrack` PCM tĩnh `8000 Hz`, volume `0.0001f` chống HyperOS đá `MediaSessionCompat`.
  - `WatchMediaSessionBridge.kt`: `WristMediaButtonMultiplexer` (double-tap `⏭️⏭️ <= 600ms` mở Gemini ngay cả khi đang phát nhạc; `⏮️` làm mới thẻ đồng hồ khi không nghe nhạc, 0 TTS giao thông), `WatchMusicHudFormatter` (AVRCP `syncNonce`).
  - `GeminiCallRedirectionService.kt`: `GeminiMagicNumberMatcher` (`*999`/`0000`/`00000999`/`#999`), `cancelCall()` ở `0ms`, delay `250ms` HFP settle, số thật/khẩn cấp `113/114/115` đi qua nguyên vẹn.
  - `WristVoiceBridge.kt`: `LocalRideAwareGeminiClient` (offline zero-API), bật `WristVoiceSessionService` trước khi mở SCO/AudioRecord, cleanup `NonCancellable` trong `finally`, `runWatchMicSpeakerScoLoopbackTest()` (3s) và `dryRunCallRedirection()`.
- **`:app`, `:hud`, `:lab`, Manifest:**
  - `WristVoiceSessionService.kt` (`connectedDevice|microphone`), `ForegroundServiceTypeResolver.computeVoiceSessionMask()`, `<queries>` `com.google.android.tts` & `TTS_SERVICE`, đăng ký `WristVoiceSessionService`, `GeminiCallRedirectionService`, `MediaButtonReceiver`.
  - Nối dây `NavCoPilotApplication`, `CoPilotOrchestratorService`, `MainActivity` (`ROLE_CALL_REDIRECTION` launcher + live SCO state).
  - HUD thêm nút `🎙️ Voice` (NavRail + compact header) + banner trạng thái SCO live; Lab thêm mục `4. KIỂM THỬ ÂM THANH & PHÍM ĐỒNG HỒ (BT HFP SCO)` (nút 3s Loopback, Double-Tap, Refresh Card, `*999` Dry-Run).

## Đã hoàn thành trong M6 (Layer 2 Raster, `.bin 3652`, 5 Transports, Health Connect/`.gpx`, Hardening)
- **`:watch-render`:**
  - `layer2/GnaviWazeWatchRasterRenderer.kt`: render frame `410×502` AMOLED (xoay 4 chiều `WatchDisplayRotation`, bo góc `R=48f`), pure-JVM `renderSoftwarePreviewRgba`, `synthesizeFallbackGeometry`, và Android `renderFrame` fallback an toàn.
  - `layer2/FloydSteinbergQuantizer.kt`: bảng màu xác định `240` màu (24 màu Gnavi/Waze neo + 216 khối `6×6×6`), Floyd-Steinberg diffusion, `Gen2WatchfaceBinPackager` (`MAGIC = "RW5L"`, `FORMAT_VERSION = 2`, `DeviceType = 3652`, header `22 bytes` little-endian + CRC32 verify).
  - `transport/WatchTransportAdapters.kt`: 5 driver (`StockMiFitnessTextAdapter`, `WatchfacePhotoSyncAdapter`, `MiFitnessModRpkAdapter`, `GadgetbridgeBleAdapter`, `FutureVelaWearOsAdapter`) + `WatchTransportRegistry`.
- **`:data`:**
  - `data/build.gradle.kts` chuyển sang `api(libs.androidx.health.connect)`.
  - `health/WatchGnssModels.kt`, `health/GpxTrackParser.kt` (Haversine + SAX GPX 1.0/1.1 thuần JVM, tắt external entities, xuất GPX 1.1), `health/WatchGnssSyncRepository.kt` (Health Connect `READ_EXERCISE` + hằng chuỗi `"android.permission.health.READ_EXERCISE_ROUTES"`, xử lý `ConsentRequired`, SAF `.gpx` import).
  - `db/RideTrackEntity.kt` + `AppDatabase` v2 (`rideTrackDao()`).
- **`:hud`, `:lab`, `:app`, Manifest:**
  - `PermissionDoctorEngine.kt`: thêm check #10 (`CHECK_HEALTH_CONNECT`).
  - `UsbBenchLabScreen.kt`: thêm mục `5. LAYER 2 RASTER (410×502) • .BIN 3652 • GNSS / .GPX` (Console Log chuyển sang mục `6`).
  - `AndroidManifest.xml`: thêm `READ_EXERCISE`, `READ_EXERCISE_ROUTES`, `ACTION_SHOW_PERMISSIONS_RATIONALE`, `ViewPermissionUsageActivity` (`START_VIEW_PERMISSION_USAGE` / `HEALTH_PERMISSIONS`); giữ nguyên **0** `AccessibilityService` / `SYSTEM_ALERT_WINDOW` / Hilt.
  - `NavCoPilotApplication.kt` nối `rasterRenderer`, `watchTransportRegistry`, `watchGnssSyncRepository`, và `onTrimMemory()` hardening.
  - `MainActivity.kt` nối `PermissionController.createRequestPermissionResultContract()`, `OpenDocument` `.gpx`, collector Room `rideTracks`, và toàn bộ callback Lab Section 5.
  - `app/build.gradle.kts`: nâng `versionCode = 2`, `versionName = "1.0.0-m6"`.

## Đã hoàn thành trong UI Polish (Phone/Tablet Coolwalk + Watch Bezel + Adaptive Icon)
- **Adaptive Vector Launcher Icon (`:app`):** `ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`, nối `android:icon` / `android:roundIcon` trong Manifest, và `SystemBarStyle.dark(...)` cho `enableEdgeToEdge()`.
- **Tách module `:hud` & xóa `M1CoolwalkCockpitScreen.kt` cũ:**
  - `HudVisualHelpers.kt`: `resolveCockpitLayoutClass` (4 breakpoint), `computeAntiBurnInOffsetDp` (Lissajous `±4dp` sau 60s Night AMOLED), formatter media/khoảng cách/thời lượng, `normalizeMicRmsBars` 7 cột.
  - `ManeuverVectorCanvas.kt`: icon vector Compose Canvas cho đủ 24 `ManeuverType`.
  - `RedmiWatchTwinFrame.kt`: khung kim loại Redmi Watch 5 Lite `410×502` / `502×410` kèm núm xoay cạnh phải, hiển thị trực tiếp PNG Layer 2 (hoặc fallback).
  - `WristGeminiWaveformOverlay.kt`: banner sóng âm 7 cột theo RMS dBFS + strip trả lời Gemini có nút dẫn đường 1 chạm `mode=l`.
  - `HudDialogsAndCards.kt`: `UniversalMediaCard` (`DUCK 25%` + progress bar), `QuickDestinationAndPipCard`, `CoolwalkOrientationDialog` (grid 2 cột, nổi bật `180° USB ▲`), `SpeedLimitPresetDialog` (biển tròn VN), `AddSavedPlaceDialog` (tương phản rõ cả Day/Night + emoji chips).
- **4 bố cục thích ứng (`CoolwalkCockpitScreen.kt`):** ưu tiên Phone Portrait (`0°`/`180° USB▲`, header gọn không tràn, Utility Strip 48dp, dock đáy kèm nút tròn `🎙️`), Tablet Portrait (2 cột phụ), Phone Landscape & Tablet Landscape (NavRail fix lỗi lặp emoji `🩺🩺`). Tab `↱ Turn` dùng vector 136dp + lane highlight; tab `☰ List` thêm lịch sử hành trình GNSS/`.GPX` từ Room.
- **Permission Doctor & USB Lab:** progress bar sẵn sàng, tách nhóm Bắt buộc / Tùy chọn, chip gói Waze Mod/WYN, filter nhanh theo mục trong Lab, Canvas dBFS meter có vạch chia `-40/-20/-6 dB`, khung xem trước PNG `410×502` thật trong Lab mục 5.
- **Xoay 4 hướng giao diện đồng hồ (`0° / 90° / 180° / 270°`):** `WatchRotationVisualSpec` (`RIGHT`/`TOP`/`LEFT`/`BOTTOM` crown edge + counter-rotate degrees), bố cục ngang `502×410` không đè chữ trong `GnaviWazeWatchRasterRenderer`, tự counter-rotate PNG + bố cục 2 cột ngang trong `RedmiWatchTwinFrame`, thanh chọn trực tiếp `[0° | 90° | 180° | 270°]` + chạm bezel để xoay, chế độ `Xem upright / Xem thô 410×502 (.bin)` trong Lab mục 5, và live re-render Layer 1 khi đổi góc xoay.
- **Bỏ lưới emoji vuông & ASCII trên đồng hồ (2 chế độ sạch):**
  - Mặc định chuyển sang `WatchMapColorMode.FULL_COLOR_RASTER_410X502` trong `CrossAppOrchestrationBus` và `UserSettingsDataStore`.
  - Nâng cấp `GnaviWazeWatchRasterRenderer` với mảng công viên, nhánh sông, mũi tên chỉ hướng trắng trên tuyến, viền thẻ `1.5f` và bộ vẽ vector `drawVectorManeuverArrow(...)` thay glyph text.
  - `ChromaticGnaviNotificationRenderer`, `MainActivity` (`onFireChromaTestCard`) và `VietnamRouteReplayEngine` (`fireQuickTestCard`) bỏ hoàn toàn lưới `⬛🟨🟦🟦➡️`, chỉ gửi thẻ thông báo gọn 3–4 dòng (`↱ 487m • Rẽ phải` / `[GM+WZ] Võ Văn Kiệt` / `📸 Cam 50 • 300m` / `29/50 km/h • 32 ph • 16:22`). `TacticalUnicodeMapRenderer.rotateArrowToken` hỗ trợ xoay thêm nhóm mũi tên Unicode 8 hướng và mũi tên rẽ 4 góc (`↱/↴/↲/↰`).
  - `RedmiWatchTwinFrame`, `CoolwalkCockpitScreen` (thêm nút `⌚ Gửi Map` 1 chạm) và `UsbBenchLabScreen` thống nhất 2 chế độ: `🗺️ Bản đồ 410×502` | `🔔 Thông báo gọn`; `PermissionDoctorScreen` / `PermissionDoctorEngine` cập nhật nhãn thẻ test gọn.

## Checklist kiểm thử thực địa (`adb` — `TC-01..TC-09`)
- **TC-01 (Cài đặt):** `adb install -r -g app/build/outputs/apk/debug/app-debug.apk && adb shell am start -n com.redmiwatch.navcopilot/.MainActivity`
- **TC-02 (Xoay 4 chiều `0°/90°/180°/270°`):** `adb shell settings put system accelerometer_rotation 0`, đổi `user_rotation` `0..3`, kiểm tra `adb shell dumpsys window | grep mCurrentRotation`, bật lại auto-rotate.
- **TC-03 (NLS & Mi Fitness repost):** `adb shell cmd notification allow_listener com.redmiwatch.navcopilot/com.redmiwatch.navcopilot.bridge.listener.MultiAppNotificationBridgeService` và `adb logcat -s WatchNav:* BtGate:* Throttle:* WatchPush:* ScoBridge:* CrossBus:* MediaBridge:*`
- **TC-04 (FGS API 34/35 & 0% pin chờ):** `adb shell dumpsys activity services com.redmiwatch.navcopilot | grep -E "CoPilotOrchestratorService|WristVoiceSessionService|foregroundServiceType"` và `dumpsys power | grep -E "com.redmiwatch.navcopilot|PARTIAL_WAKE_LOCK"`
- **TC-05 (CallRedirection & Double-tap `⏭️⏭️`):** `adb shell cmd role get-role-holders android.app.role.CALL_REDIRECTION`, gửi 2 lần `adb shell input keyevent KEYCODE_MEDIA_NEXT` trong `<600ms`.
- **TC-06 (HFP SCO & Audio Ducking):** `adb shell dumpsys audio | grep -E "BT_SCO|mCommunicationDevice|AudioFocus"` và `dumpsys bluetooth_manager | grep -E "Redmi Watch|HFP|HeadsetService"`.
- **TC-07 (Doze survival):** `adb shell dumpsys deviceidle whitelist +com.redmiwatch.navcopilot`, thử `force-idle` rồi `unforce`.
- **TC-08 / TC-09 (Coolwalk Gnavi × Waze Mod & MediaSession):** `adb logcat -s HudCoolwalk:* MapEngine:* WatchPush:*` và `adb shell dumpsys media_session | grep -E "spotify|youtube.music|com.redmiwatch.navcopilot|Sessions Stack"`.
- **Thực địa M6:** Kiểm tra Permission Doctor mục #10 (`CHECK_HEALTH_CONNECT`), mở Lab mục `5` để xuất `410×502 PNG + .bin 3652`, chuyển đổi 5 transport adapter, đồng bộ Health Connect và import file `.gpx`.

## Lưu ý kỹ thuật
- Unit test JVM: không dùng `android.net.Uri`/`Location`/`Bundle`/`Bitmap` (dùng `HttpUrl`, Haversine thuần, `MapFieldSource`, `RawRgbaBitmap`, platform interfaces).
- `runTest` collectors cho `SharedFlow` cần `CoroutineStart.UNDISPATCHED` và gọi `runCurrent()` trước khi assert.
- API34+: `CoPilotOrchestratorService` dùng fallback `specialUse`; `WristVoiceSessionService` chỉ khai báo `connectedDevice|microphone` nên trả `0` và tự dừng an toàn nếu thiếu cả 2 quyền.
- MapLibre: gọi `MapLibre.getInstance(context)` trước `MapView`; GeoJSON là `[lng, lat]`.
- Commit style: `feat(mN): …`.
