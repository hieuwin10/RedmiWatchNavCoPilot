package com.redmiwatch.navcopilot.hud.gnavi

/** Top-level 4-tab navigation shell mirroring G Navigation's rider-first workflow. */
enum class GnaviBottomTab(val labelVi: String) {
    HOME("Khám phá"),
    NAVIGATE("Dẫn đường"),
    WATCH("Đồng hồ"),
    SETTINGS("Cài đặt")
}

/** UI telemetry summary for Redmi Watch 5 Lite KB compression engine (.bin v3 + vector route). */
data class WatchKbTelemetryUi(
    val presetLabel: String = "Cân bằng 32 màu",
    val compressedKbText: String = "-- KB",
    val legacyV2KbText: String = "206 KB",
    val rawRgbaKbText: String = "804 KB",
    val savedPercent: Int = 0,
    val vectorRouteKbText: String = "-- KB",
    val crcOk: Boolean = true,
    val compressedBytes: Int = 0,
    val legacyV2Bytes: Int = 211_362
)
