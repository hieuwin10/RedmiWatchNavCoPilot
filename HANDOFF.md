# HANDOFF — RedmiWatchNavCoPilot

Tài liệu bàn giao để tiếp tục trên tài khoản / phiên agent mới.

## Trạng thái
- Roadmap M0→M6. **Xong: M0, M1, M2, M3, M4** (70/70 unit test, `:app:assembleDebug` OK — `app-debug.apk` 74 MB, `versionName = 0.4.0-m3m4`). **Còn: M5, M6.**
  - Phân bổ test: `app: 16`, `bridge: 16`, `core: 4`, `data: 3`, `fusion: 7`, `hud: 8`, `lab: 2`, `map/engine: 3`, `watch-render: 11` (0 failures, 0 errors).
- Spec gốc: `docs/handoff/00..04-*.md`. Skill dự án (kiến trúc + kịch bản Waze/GMaps): `docs/handoff/SKILL.md`.
- Script dựng môi trường (idempotent): `tools/env-setup.sh` (Android SDK 34/35/36, JDK 21, Gradle 8.8).

## Cách tiếp tục trên acc mới
1. Clone repo, chạy `bash tools/env-setup.sh`.
   - **Lưu ý VM:** nếu `~/.gradle/init.d/maven-central-mirror.gradle` trả HTTP `403 Forbidden` (Google Maven Central mirror bị chặn), hãy xóa file `~/.gradle/init.d/maven-central-mirror.gradle` để Gradle tải trực tiếp từ `repo.maven.apache.org`.
2. Copy `docs/handoff/SKILL.md` vào `~/.agents/skills/redmi-watch-nav-copilot/SKILL.md` (script đã tự tạo).
3. Build/test: `./gradlew testDebugUnitTest :app:assembleDebug --no-daemon --parallel --build-cache`.
4. Prompt gợi ý cho agent: "Đọc HANDOFF.md và docs/handoff, tiếp tục M5".

## Thiết kế đã chốt với user
- User đi **xe máy**, Redmi Watch 5 Lite là HUD chính (Mi Fitness gốc).
- **Cấm** `AccessibilityService` và `SYSTEM_ALERT_WINDOW` (an toàn app ngân hàng / VNeID).
- **Không Hilt** (manual DI trong `NavCoPilotApplication.kt`).
- App **không bao giờ đọc TTS giao thông**; chỉ hiển thị HUD đồng hồ + rung (`WatchOutputEvent.ttsScriptVi = null` cho mọi event không phải Gemini). TTS chỉ dành cho Wrist Gemini (M5).
- 3 kịch bản: (1) GMaps thuần (dẫn đường: thông báo; không: standby/Speedo thủ công); (2) Waze Mod thuần (dẫn đường: full AIDL; không: Free-Drive Radar); (3) Song song GMaps + Waze Mod (WYN tương thích) với 4 nhánh con — chi tiết trong SKILL.md.
- Waze Mod Data API (AIDL `com.wazemod.api.IWazeModData`, nguồn: github.com/ShindouAris/morphe-patches). Mặc định đọc thụ động; tùy chọn headless lease 25s (heartbeat 10s, transaction `FIRST_CALL_TRANSACTION + 5`, protocol `2`) khi GMaps dẫn đường + đồng hồ kết nối.
- WYN (`com.wynauto.wyn`): tối đa 6 alerts, dữ liệu hết hạn 15s (watchdog fallback về GPS điện thoại).

## Đã hoàn thành trong M3 + M4
- **`:core` & `:data` & Manifest:** thêm `NavSource.WYN`, `WatchAndFusionModels.kt`, `NotificationBridgeSink.kt`, DataStore prefs (`radarSourcePreference`, `wazeHeadlessLeaseEnabled`, `wazeHeadlessMuteEnabled`, `preferWazeWhenBothNavigating`, `manualSpeedoWhenIdle`, `miFitnessConfirmed`, `oemAutostartConfirmed`, `wazeAutoDetectEnabled`, `wazeWhitelistMap`, `watchFontProfile`), `<queries>` cho `com.chisadin.wazemod`, `com.chisadin.linhtinh`, `com.wynauto.wyn` và các intent bind/consent (0 `AccessibilityService`, 0 `SYSTEM_ALERT_WINDOW`).
- **`:watch-render` (Layer 1 Stock Mi Fitness):** `GlyphFallbackRegistry` (3 tầng chống ô vuông `□`), `WatchLineWrapCalculator`, `GlyphCalibrationSuite` (5 thẻ), `TacticalUnicodeMapRenderer`, `ChromaticGnaviNotificationRenderer` (bù góc xoay `0°/90°/180°/270°`), `MiFitnessNotificationDispatcher` (ping-pong slots `2101/2102`, `2201/2202`, `2301/2302`, cancel-before-post `40ms`, ZWSP/ZWNJ nonce, non-ongoing, silent restore), `WatchOutputEventConsumer`.
- **`:bridge`:** AIDL `IWazeModData.aidl` / `IWazeModListener.aidl`, `WazeModSourceDetector`, `WazeModBundleParser` (pure-JVM `MapFieldSource` + `HudTurnCodec`/`HudLaneCodec`/`HudAlertCodec`), `WazeModDataApiClient`, `WazePackageSniffer`, `WazeParser`, `GoogleMapsParser` VN/EN (đã chặn `km/h` không bị parse thành `km`), `ManeuverBitmapClassifier` 32×32 (dHash LRU 64, chuẩn hóa bbox template, BFS đếm lỗ vòng xuyến), `TripSummaryExtractor`, `GeminiPipeline` + `GeminiIntentActionRouter`, `ExternalMediaSessionBridge`, `SbnSnapshotMapper`, `NotificationRouter`, cập nhật `MultiAppNotificationBridgeService`.
- **`:fusion`:** `MilestoneThrottleStateMachine` (đô thị `500/200/50`, cao tốc `800/350/100`, hysteresis, debounce `600ms`, buzz gap `4000ms`), `DualNavFusionEngine` (3 kịch bản + 4 nhánh song song, WYN 15s expiry, hazard cooldown 45s + re-fire `>300m → <=200m`, preempt TTL + silent restore, overspeed near-cam, `ttsScriptVi = null`).
- **`:hud`:** `OemSettingsNavigator`, `PermissionDoctorEngine` (9 mục + export JSON ẩn danh), `PermissionDoctorScreen`, tích hợp `sourceMode`/`averageSpeedZone`/`renderedWatchCard`/nút Doctor & Lab vào `CoolwalkCockpitScreen`.
- **`:lab`:** `BuiltInLabScenarios` (6 kịch bản VN gồm `wyn_expiry_fallback`), `VietnamRouteReplayEngine`, `UsbBenchLabScreen`.
- **`:app`:** nối dây đầy đủ trong `NavCoPilotApplication`, `CoPilotOrchestratorService`, và 3 màn hình `HUD` / `DOCTOR` / `LAB` trong `MainActivity`.

## Việc tiếp theo
- **M5:** Wrist Gemini voice (HFP SCO, `CallRedirectionService` `*999`, TTS dành riêng cho Gemini).
- **M6:** Layer 2 raster 410×502 / watchface `.bin`, Health Connect / `.gpx`, hardening.

## Lưu ý kỹ thuật
- Unit test JVM: không dùng `android.net.Uri`/`Location`/`Bundle`/`Bitmap` (dùng `HttpUrl`, Haversine thuần, `MapFieldSource`, `RawRgbaBitmap`).
- `runTest` collectors cho `SharedFlow` cần `CoroutineStart.UNDISPATCHED` và gọi `runCurrent()` trước khi assert.
- API34+: `startForeground` dùng fallback `specialUse`.
- MapLibre: gọi `MapLibre.getInstance(context)` trước `MapView`; GeoJSON là `[lng, lat]`.
- Commit style: `feat(mN): …`.
