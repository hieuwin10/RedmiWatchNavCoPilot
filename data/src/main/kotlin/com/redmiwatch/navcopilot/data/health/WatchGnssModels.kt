package com.redmiwatch.navcopilot.data.health

data class WatchGnssPoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val timestampEpochMs: Long,
    val computedSpeedKmh: Float
)

data class ImportedWatchWorkoutTrack(
    val sessionId: String,
    val title: String,
    val sourcePackage: String,
    val startTimeEpochMs: Long,
    val endTimeEpochMs: Long,
    val totalDistanceMeters: Float,
    val maxSpeedKmh: Float,
    val avgSpeedKmh: Float,
    val points: List<WatchGnssPoint>,
    val needsRouteConsentSessionId: String? = null
)
