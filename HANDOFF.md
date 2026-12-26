# HANDOFF — RedmiWatchNavCoPilot

Tài liệu bàn giao để tiếp tục trên tài khoản / phiên agent mới.

## Trạng thái
- Roadmap M0→M6. **Xong: M0, M1, M2, M3, M4, M5** (83/83 unit test, `:app:assembleDebug` OK — `app-debug.apk` 74 MB, `versionName = 0.5.0-m5`). **Còn: M6.**
  - Phân bổ test: `app: 17`, `bridge: 16`, `core: 4`, `data: 3`, `fusion: 7`, `hud: 8`, `lab: 2`, `map/engine: 3`, `voice: 12`, `watch-render: 11` (0 failures, 0 errors).
- Spec gốc: `docs/handoff/00..04-*.md`. Skill dự án (kiến trúc + kịch bản Waze/GMaps): `docs/handoff/SKILL.md`.
- Script dựng môi trường (idempotent): `tools/env-setup.sh` (Android SDK 34/35/36, JDK 21, Gradle 8.8).

## Cách tiếp tục trên acc mới
1. Clone repo, chạy `bash tools/env-setup.sh`.
   - **Lưu ý VM:** nếu `~/.gradle/init.d/maven-central-mirror.gradle` trả HTTP `403 Forbidden` (Google Maven Central mirror bị chặn), hãy xóa file `~/.gradle/init.d/maven-central-mirror.gradle` để Gradle tải trực tiếp từ `repo.maven.apache.org`.
2. Copy `docs/handoff/SKILL.md` vào `~/.agents/skills/redmi-watch-nav-copilot/SKILL.md` (script đã tự tạo).
3. Build/test: `./gradlew testDebugUnitTest :app:assembleDebug --no-daemon --parallel --build-cache`.
4. Prompt gợi ý cho agent: "Đọc HANDOFF.md và docs/handoff, tiếp tục M6".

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

## Việc tiếp theo
- **M6:** Layer 2 raster `410×502` AMOLED / watchface `.bin` (`DeviceType = 3652`, Floyd-Steinberg 240 màu), Health Connect / `.gpx`, hardening & tối ưu pin/field test.

## Lưu ý kỹ thuật
- Unit test JVM: không dùng `android.net.Uri`/`Location`/`Bundle`/`Bitmap` (dùng `HttpUrl`, Haversine thuần, `MapFieldSource`, `RawRgbaBitmap`, platform interfaces).
- `runTest` collectors cho `SharedFlow` cần `CoroutineStart.UNDISPATCHED` và gọi `runCurrent()` trước khi assert.
- API34+: `CoPilotOrchestratorService` dùng fallback `specialUse`; `WristVoiceSessionService` chỉ khai báo `connectedDevice|microphone` nên trả `0` và tự dừng an toàn nếu thiếu cả 2 quyền.
- MapLibre: gọi `MapLibre.getInstance(context)` trước `MapView`; GeoJSON là `[lng, lat]`.
- Commit style: `feat(mN): …`.
