---
name: redmi-watch-nav-copilot
description: Architecture, pinned specification index, build toolchain, and watch/phone development conventions for RedmiWatchNavCoPilot (Native Android + Redmi Watch 5 Lite).
---
# RedmiWatchNavCoPilot Project Guide

## Pinned Specifications (`/home/antigravity/upload/`)
- `00-MASTER-SPECIFICATION.md`: Master blueprint, unified Kotlin contracts (`:core:model`, `:core:contract`, `:core:orchestrator`), AndroidManifest FQCNs, feature matrix, and addenda (4-way watch display rotation `WatchDisplayRotation`, zero-Accessibility/zero-Overlay bank safety, `SilentAudioAnchor`, `requestRebind()`, Gen2 Watchface `DeviceType = 3652`).
- `01-SYSTEM-ARCHITECTURE-AND-POWER.md`: 10-module Gradle layout (`:app`, `:core`, `:data`, `:map:engine`, `:bridge`, `:fusion`, `:watch-render`, `:voice`, `:hud`, `:lab`), Android 14/15 FGS compliance, `WatchConnectionGatekeeper` (0% standby battery), `CrossAppOrchestrationBus`, Zero-API Google Maps (`mode=l`), MapLibre + OpenFreeMap styling, GPS Speedometer, Health Connect/`.gpx`, `gradle/libs.versions.toml`, and Windows USB deploy scripts.
- `02-MULTI-APP-BRIDGE-AND-CO-PILOT.md`: `MultiAppNotificationBridgeService`, Google Maps parser + 32x32/dHash `ManeuverBitmapClassifier`, Waze/Waze Mod dynamic sniffer, Gemini response pipeline + POI extractor, `ExternalMediaSessionBridge`, `DualNavFusionEngine`, `500m->200m->50m` hysteresis throttler.
- `03-WATCH-TACTICAL-MAP-AND-WRIST-GEMINI.md`: Layer 1 `ChromaticGnaviNotificationRenderer` + `TacticalUnicodeMapRenderer` + Mi Fitness Non-Ongoing Ping-Pong Repost; Layer 2 `GnaviWazeWatchRasterRenderer` (410x502 AMOLED) + 5 `WatchTransportAdapter` implementations (StockText, PhotoSync, ModRpk, Gadgetbridge, Vela/WearOS); `BluetoothScoAudioController`, `SmartTtsMixer`, `WatchMediaSessionBridge` (`⏭️⏭️` 600ms), `GeminiCallRedirectionService` (`*999` 0ms).
- `04-PHONE-TABLET-HUD-AND-USB-TEST-LAB.md`: Coolwalk 3-pane HUD, 4-way phone/tablet rotation (`0°/90°/180°/270°`), Xiaomi/Mi Fitness Permission Doctor, USB Bench Simulator scenarios, M0–M6 roadmap, and `adb` test cases `TC-01`..`TC-09`.

## Core Technical Parameters
- **Namespace / `applicationId`:** `com.redmiwatch.navcopilot`
- **Target Watch:** Redmi Watch 5 Lite (SiFli SF32LB5xx, Xiaomi HyperOS RTOS, 1.96" AMOLED `410×502`, BT 5.3 BLE + Classic HFP Dual-Mic ENC & Speaker, 5-GNSS)
- **Android SDK:** `minSdk = 29`, `targetSdk = 34`, `compileSdk = 35`
- **Toolchain Versions (`gradle/libs.versions.toml`):** AGP `8.5.2`, Kotlin `2.0.20`, KSP `2.0.20-1.0.25`, Compose BOM `2024.09.02`, Coroutines `1.8.1`, Room `2.6.1`, DataStore `1.1.1`, Health Connect `1.1.0-alpha10`, Play Services Location `21.3.0`, OkHttp `4.12.0`, AndroidX Media `1.7.0`, MapLibre `11.5.1`.
- **Hard Security Constraints:** Never use `AccessibilityService` or `SYSTEM_ALERT_WINDOW` (required for Vietnamese banking apps / VNeID compatibility).

## Cloud Environment & Build Commands
- **Android SDK:** `/opt/android-sdk` (`ANDROID_HOME` & `ANDROID_SDK_ROOT` set; `platforms;android-34`, `android-35`, `android-36`, `build-tools;34.0.0`, `35.0.0`, `platform-tools` preinstalled).
- **JDK & Gradle:** OpenJDK 21 (`JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`), Gradle `8.8` (`/usr/share/gradle/bin/gradle`). Set `sourceCompatibility`/`targetCompatibility = JavaVersion.VERSION_17` and `jvmTarget = "17"` in Gradle modules, and add `android.suppressUnsupportedCompileSdk=35` to `gradle.properties` when using AGP `8.5.2` with `compileSdk = 35`.
- **Maven Central Mirror:** `~/.gradle/init.d/maven-central-mirror.gradle` automatically redirects Maven Central to `https://maven-central.storage-download.googleapis.com/maven2/` to avoid HTTP 429 rate limiting.
- **Android CLI:** `~/.local/bin/android` (use `android docs search`, `android info`, `android describe`, `android sdk`).
- **Watch Asset/Binary Tooling:** Python 3.12 + Pillow (`PIL`) is preinstalled for verifying `410×502` watch raster outputs, Floyd-Steinberg 240-color palette quantization, and Gen2 Watchface `DeviceType = 3652` `.bin` templates.
- **Build & Test Commands:**
  - Debug APK: `./gradlew :app:assembleDebug --parallel --build-cache` (or `gradle :app:assembleDebug`)
  - Unit tests: `./gradlew testDebugUnitTest`

## Waze Mod / WYN / Runtime Scenarios
- **Waze Mod AIDL** (`com.wazemod.api.IWazeModData`: getApiVersion=1, getSnapshot=2, registerListener=3, unregisterListener=4; listener `onUpdate(Bundle)`, `onRevoked()`). Bind action `com.wazemod.api.action.BIND`, consent `com.wazemod.api.action.REQUEST_ACCESS`. Packages: `com.waze`, `com.chisadin.wazemod`, `com.chisadin.linhtinh`.
- **Bundle always:** api, timestamp, navigating, speed, speed_limit, speed_min, overspeed, current_street, avg_zone(+avg_remaining_m, avg_recommended_speed, avg_percent), alerts[] (type, distance_m, value, jam_severity, jam_delay_min, icon_base64). **Only when navigating:** turn, then_turn, turn_distance_m, roundabout_exit, lanes[], next_street, eta_clock, eta_minutes, remaining_m.
- **Background:** passive read by default. Optional headless lease: SYNC_BACKGROUND_SESSION (FIRST_CALL_TRANSACTION+5) heartbeat ~10s, lease 25s, only while GMaps navigating AND watch connected. Status busy/consent_required/permission_required means fall back to passive read.
- **WYN** (`com.wynauto.wyn`): speed, speed_limit, overspeed, alerts (max 6); data expires 15s after window closes, then fall back to phone GPS.
- **3 core scenarios:** (1) GMaps only: navigating = notification turn/ETA + phone GPS speed; not navigating = standby (optional manual Speedo HUD). (2) Waze Mod only: navigating = full turn-by-turn via AIDL; not navigating = Free-Drive Radar. (3) Parallel GMaps+Waze Mod (WYN compatible): GMaps nav + Waze not nav = GMaps turn/ETA + Waze limit/street/alerts; GMaps idle + Waze nav = Waze full nav; both nav = GMaps turn/ETA + Waze radar/lanes (optional switch); neither = Free-Drive Radar.
- **Source selector:** Auto (prefer Waze Mod, switch to WYN when active) / Waze Mod / WYN; notification sniffer fallback.
- **Policy:** app never speaks traffic/nav TTS (TTS only for Wrist Gemini); watch HUD + haptics only.
