# RedmiWatchNavCoPilot

Native Android **Coolwalk × Gnavi × Waze Mod** navigation cockpit and multi-app bridge for **Redmi Watch 5 Lite** (`1.96" AMOLED 410×502`, SiFli HyperOS RTOS, BT 5.3 BLE + Classic HFP Dual-Mic ENC & Speaker, 5-GNSS).

## Module Architecture (10 Gradle Modules)
- `:app` — Application entry (`com.redmiwatch.navcopilot`), Gatekeeper, Foreground Services, Zero-API Routing, GPS Speedometer
- `:core` — Unified domain models, `WatchConnectionGatekeeper`, `CrossAppOrchestrationBus`
- `:data` — Room database, DataStore Preferences, short-link resolver, Health Connect & `.gpx` importer
- `:map:engine` — MapLibre Native + OpenFreeMap Day/Night styling & 3D bearing-locked camera
- `:bridge` — `MultiAppNotificationBridgeService`, Google Maps parser, Waze/Waze Mod dynamic sniffer, Gemini pipeline
- `:fusion` — `DualNavArbitrator` & `500m → 200m → 50m` hysteresis throttler with instant hazard preemption
- `:watch-render` — Layer 1 (`CHROMATIC_EMOJI_GNAVI` / `MONO_TACTICAL_ASCII` + Mi Fitness Non-Ongoing Repost) & Layer 2 (`410×502` Full-Color Raster + 4-way `WatchDisplayRotation`)
- `:voice` — Bluetooth HFP SCO controller, Vietnamese TTS ducking mixer, wrist triggers (`⏭️⏭️` MediaSession & `*999` CallRedirection)
- `:hud` — Android Auto Coolwalk 3-pane cockpit, 4-way phone/tablet rotation (`0°/90°/180°/270°`), Xiaomi/Mi Fitness Permission Doctor
- `:lab` — Interactive USB Bench Simulator & Watch Glyph Calibration Lab

## Build & Test

### Linux / Cloud Environment
```bash
./gradlew :core:testDebugUnitTest :app:assembleDebug --parallel --build-cache
```

### Windows (Portable CLI Toolchain, no Android Studio required)
```powershell
.\scripts\setup-portable-sdk.ps1
.\scripts\deploy-usb.ps1 -TailLogs
```
