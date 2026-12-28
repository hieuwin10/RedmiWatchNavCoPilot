# RedmiWatchNavCoPilot

Native Android **Coolwalk × Gnavi × Waze Mod** navigation cockpit and multi-app bridge for **Redmi Watch 5 Lite** (`1.96" AMOLED 410×502`, SiFli HyperOS RTOS, BT 5.3 BLE + Classic HFP Dual-Mic ENC & Speaker, 5-GNSS).

## Module Architecture (10 Gradle Modules)
- `:app` — Application entry (`com.redmiwatch.navcopilot`), Gatekeeper, Foreground Services, Zero-API Routing, GPS Speedometer
- `:core` — Unified domain models, `WatchConnectionGatekeeper`, `CrossAppOrchestrationBus`
- `:data` — Room database, DataStore Preferences, short-link resolver, Health Connect & `.gpx` importer
- `:map:engine` — MapLibre Native + OpenFreeMap Day/Night styling & 3D bearing-locked camera
- `:bridge` — `MultiAppNotificationBridgeService`, Google Maps parser, Waze/Waze Mod dynamic sniffer, Gemini pipeline
- `:fusion` — `DualNavArbitrator` & `500m → 200m → 50m` hysteresis throttler with instant hazard preemption
- `:watch-render` — Layer 1 (`CHROMATIC_EMOJI_GNAVI` / `MONO_TACTICAL_ASCII` + Mi Fitness Non-Ongoing Repost), Layer 2 (`410×502` Full-Color Raster + `TEXT_LARGE_ARROW` + 4-way `WatchDisplayRotation`), and KB compression codecs (`Gen2WatchfaceBinPackager` `.bin v3` flat 16/32-color + Deflate & `CompactVectorRouteCodec` `RWVR`)
- `:voice` — Bluetooth HFP SCO controller, Vietnamese TTS ducking mixer, wrist triggers (`⏭️⏭️` MediaSession & `*999` CallRedirection)
- `:hud` — **G Navigation 4-tab shell** (`Khám phá` / `Dẫn đường` / `Đồng hồ` / `Cài đặt`), Android Auto Coolwalk 3-pane cockpit, Watch Customize Screen, Incident Reporting dialog, 4-way phone/tablet rotation (`0°/90°/180°/270°`), Xiaomi/Mi Fitness Permission Doctor
- `:lab` — Interactive USB Bench Simulator & Watch Glyph Calibration Lab

## G Navigation UI × Exclusive Redmi Watch 5 Lite (`410×502` / `502×410`)
- **4-Tab Dock** (`GnaviBottomNavBar`):
  - **Khám phá** (`GnaviHomeScreen`): MapLibre live stage, `"Bạn muốn đi đâu?"` search, 4 travel mode chips (`mode=l` motorbike prioritized), 8 Vietnamese quick POI chips (`trạm xăng`, `trạm sạc`, `đổi pin`, `bãi đỗ xe`, `cà phê`, `ATM`, `bệnh viện`, `nhà thuốc`), Hero Watch Map pathway card with live KB badge, Google Maps/Waze Mod bridge card, and Saved Places management.
  - **Dẫn đường** (`CoolwalkCockpitScreen`): 3-pane Coolwalk cockpit with `48dp` red incident-report button (`Kẹt xe`, `Tai nạn`, `Ngập nước`, `Camera`, `CSGT`), recenter button, live speedometer, and embedded `RedmiWatchTwinFrame`.
  - **Đồng hồ** (`GnaviWatchCustomizeScreen`): Exclusive **Redmi Watch 5 Lite (`410×502`, SiFli SF32LB523, 5-GNSS)** customize screen with display mode (`Bản đồ Mini 410×502` vs `Chữ & mũi tên lớn`), accent theme, zoom preset, font scale, brightness (`40–100%`), vibration distance (`50–500m`), 7 visibility/bridge toggles, `"Test connection"`, and KB compression preset selector.
  - **Cài đặt** (`GnaviSettingsHubScreen`): Permission Doctor, USB Bench Lab, Theme & 4-Way Orientation controls, VN Speed Limit presets, and GNSS/`.gpx` history list.
- **KB-Level Compression Engine**:
  - **`.bin v3` (`RW5L`, DeviceType `3652`, 28-byte header + Deflate `BEST_COMPRESSION`)**: `ULTRA_KB_16` (16 flat colors, 4-bit packed) & `BALANCED_KB_32` (32 flat colors) compress `410×502` frames from `~804 KB` RGBA / `~206 KB` v2 down to `< 45 KB` (and `< 20 KB` in `TEXT_LARGE_ARROW` mode).
  - **`RWVR` (`CompactVectorRouteCodec`)**: Origin `Int32` + delta `Int16` coordinates + maneuver list + Deflate encodes 300 route points (~20 km) under `3 KB` (~1.8 KB typical).

## Build & Test

### Linux / Cloud Environment
```bash
./gradlew testDebugUnitTest :app:assembleDebug --parallel --build-cache
```

### Windows (Portable CLI Toolchain, no Android Studio required)
```powershell
.\scripts\setup-portable-sdk.ps1
.\scripts\deploy-usb.ps1 -TailLogs
```

## Interactive Web UI Demo

Open [docs/demo/index.html](docs/demo/index.html) directly in any browser (zero external dependencies, works offline) to preview the full **G Navigation × Redmi Watch 5 Lite (`410×502`)** UI:
- Hero **Redmi Watch 5 Lite `410×502` / `502×410`** live canvas map, **`Chữ & mũi tên lớn`** mode, honest `0°` **HyperOS Notification Card**, and **AVRCP Music HUD** (`⏭️⏭️` Wrist Gemini trigger)
- Live **KB Compression** estimator strip (`.bin v3` presets + `RWVR` vector route readout) and full Watch Customize Screen controls
- **4-tab G Navigation** phone/tablet shell (`Khám phá` / `Dẫn đường` / `Đồng hồ` / `Cài đặt`) with `AMOLED Night` / `Warm Day`, 8 VN Quick POIs, 4-way rotation, and native `<dialog closedby="any">` modals

## Latest Verification
- `testDebugUnitTest`: **106/106 passed** across all 10 modules (0 failures, 0 errors, 0 skipped)
  - `:app` (17), `:bridge` (16), `:core` (4), `:data` (5), `:fusion` (7), `:hud` (16), `:lab` (2), `:map:engine` (4), `:voice` (13), `:watch-render` (22)
- `:app:assembleDebug`: `app/build/outputs/apk/debug/app-debug.apk` built cleanly


