# HANDOFF — RedmiWatchNavCoPilot

Tài liệu bàn giao để tiếp tục trên tài khoản / phiên agent mới.

## Trạng thái
- Roadmap M0→M6. **Xong: M0, M1, M2** (30/30 unit test, `:app:assembleDebug` OK). **Còn: M3, M4, M5, M6.**
- Spec gốc: `docs/handoff/00..04-*.md`. Skill dự án (kiến trúc + kịch bản Waze/GMaps): `docs/handoff/SKILL.md`.
- Script dựng môi trường (idempotent): `tools/env-setup.sh` (Android SDK 34/35/36, JDK 21, Gradle 8.8, Maven Central mirror chống HTTP 429).

## Cách tiếp tục trên acc mới
1. Clone repo, chạy `bash tools/env-setup.sh`.
2. Copy `docs/handoff/SKILL.md` vào `~/.agents/skills/redmi-watch-nav-copilot/SKILL.md` (script đã tự tạo).
3. Build/test: `./gradlew testDebugUnitTest :app:assembleDebug --no-daemon --parallel --build-cache`.
4. Prompt gợi ý cho agent: "Đọc HANDOFF.md và docs/handoff, tiếp tục M3".

## Thiết kế đã chốt với user
- User đi **xe máy**, Redmi Watch 5 Lite là HUD chính (Mi Fitness gốc).
- **Cấm** `AccessibilityService` và `SYSTEM_ALERT_WINDOW` (an toàn app ngân hàng / VNeID).
- App **không bao giờ đọc TTS giao thông**; chỉ hiển thị HUD đồng hồ + rung. TTS chỉ dành cho Wrist Gemini (M5).
- 3 kịch bản: (1) GMaps thuần (dẫn đường: thông báo; không: standby/Speedo thủ công); (2) Waze Mod thuần (dẫn đường: full AIDL; không: Free-Drive Radar); (3) Song song GMaps + Waze Mod (WYN tương thích) với 4 nhánh con — chi tiết trong SKILL.md.
- Waze Mod Data API (AIDL `com.wazemod.api.IWazeModData`, nguồn: github.com/ShindouAris/morphe-patches). Mặc định đọc thụ động; tùy chọn headless lease 25s (heartbeat 10s) khi GMaps dẫn đường + đồng hồ kết nối.
- WYN (`com.wynauto.wyn`): dữ liệu hết hạn 15s.

## Việc tiếp theo
- **M3:** `:watch-render` Layer 1 (`TacticalNavSnapshot` với các source mode GMAPS_ONLY / WAZE_FULL_NAV / WAZE_FREE_DRIVE / PARALLEL_*, `GlyphFallbackCalibrator`, `ChromaticGnaviNotificationRenderer`, `TacticalUnicodeMapRenderer`, `MiFitnessNotificationDispatcher` repost ping-pong slot + ZWSP nonce + cancel-before-post), `:hud` Permission Doctor (kiểm tra Waze Mod/WYN), `:lab` (`BuiltInLabScenarios`, `VietnamRouteReplayEngine`, `UsbBenchLabScreen`), DataStore `radarSourcePreference`/`wazeHeadlessLeaseEnabled`, manifest `<queries>` cho `com.chisadin.wazemod`, `com.chisadin.linhtinh`, `com.wynauto.wyn`.
- **M4:** `WazeModDataApiClient` (AIDL), parser thông báo GMaps đầy đủ, MediaSession, `DualNavFusionEngine` + throttle 500→200→50m + chọn nguồn Auto/Waze Mod/WYN.
- **M5:** Wrist Gemini voice (HFP SCO, `CallRedirectionService` `*999`).
- **M6:** Layer 2 raster 410×502 / watchface `.bin`, Health Connect/.gpx, hardening.

## Lưu ý kỹ thuật
- Unit test JVM: không dùng `android.net.Uri`/`Location` (dùng `HttpUrl`, Haversine thuần).
- `runTest` collectors cần `CoroutineStart.UNDISPATCHED`.
- API34+: `startForeground` dùng fallback `specialUse`.
- MapLibre: gọi `MapLibre.getInstance(context)` trước `MapView`; GeoJSON là `[lng, lat]`.
- Commit style: `feat(mN): …`.
