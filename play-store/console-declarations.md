# Google Play Console Declarations — Copy & Paste Guide

## 1. Foreground Service Types (App Content -> Foreground service permissions)
- connectedDevice: Maintains active Bluetooth BLE / HFP link with the paired Redmi Watch 5 Lite so navigation cues arrive reliably while the phone screen is off.
- location: Computes live vehicle speedometer and keeps MapLibre map centered during an active ride initiated by the user.
- mediaPlayback: Bridges AVRCP media session metadata and playback buttons so the rider can control audio and double-skip to trigger Wrist Gemini.
- microphone: Active ONLY while the user explicitly triggers a wrist voice query over Bluetooth HFP SCO.
- specialUse (usb_bench_simulation_and_smartwatch_navigation_bridge_when_gps_disabled): Replays offline Vietnam demo routes inside the built-in USB Bench Calibration Lab when hardware GPS is unavailable.

Video Script (record ~60s on device):
1. Show active ride start -> notification bar displays CoPilotOrchestratorService.
2. Switch to Redmi Watch preview / physical watch showing turn arrow updating.
3. Demonstrate optional Wrist Gemini microphone button activation & clean stop.

## 2. Health Connect Declaration
- Scopes requested: READ_EXERCISE, READ_EXERCISE_ROUTES
- Justification: "Reads the user's own 5-GNSS workout tracks synced by Mi Fitness strictly to display past ride history locally in the app's on-device Room database. No health or route data is transmitted to external servers or used for advertising."
- Rationale Activity: Already declared in AndroidManifest.xml via ViewPermissionUsageActivity alias.

## 3. Notification Listener & Battery Optimization
- NotificationListenerService: "Reads active turn-by-turn navigation notifications from Google Maps / Waze solely on-device to format compact 3–4 line directional cards for the paired Redmi Watch 5 Lite. Other notifications are ignored."
- REQUEST_IGNORE_BATTERY_OPTIMIZATIONS: "Required on Xiaomi HyperOS / OEM ROMs to prevent the OS from killing the active smartwatch companion bridge while riding with the screen locked."
