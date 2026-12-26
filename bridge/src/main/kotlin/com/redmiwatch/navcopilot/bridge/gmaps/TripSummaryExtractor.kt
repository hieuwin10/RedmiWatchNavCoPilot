package com.redmiwatch.navcopilot.bridge.gmaps

import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Extracts Gnavi 3-column trip summary ("32 ph | 15 km | 16:22") with smart baseline progress tracking. */
class TripSummaryExtractor {
    private var baselineDistanceMeters: Int? = null

    fun updateFromFrame(frame: NavigationFrame, nowMs: Long): TripSummaryMetrics? {
        val remMin = frame.remainingMinutes
        val remDist = frame.remainingDistanceMeters
        val eta = frame.etaClockText
        if (remMin == null && remDist == null && eta == null) return null

        if (frame.isRerouting) {
            baselineDistanceMeters = remDist
        } else if (remDist != null) {
            val prev = baselineDistanceMeters
            baselineDistanceMeters = when {
                prev == null -> remDist
                remDist > prev * 1.2f && (remDist - prev) > 1000 -> remDist
                else -> max(prev, remDist)
            }
        }

        val progress = if (baselineDistanceMeters != null && remDist != null && baselineDistanceMeters!! > 0) {
            (1f - remDist.toFloat() / baselineDistanceMeters!!.toFloat()).coerceIn(0f, 1f)
        } else 0f

        return TripSummaryMetrics(
            remainingMinutes = remMin,
            remainingMinutesLabel = formatMinutesVi(remMin),
            remainingDistanceMeters = remDist,
            remainingDistanceLabel = formatDistanceVi(remDist),
            etaClockText = eta ?: "--:--",
            baselineDistanceMeters = baselineDistanceMeters,
            progressRatio = progress,
            updatedAtMs = nowMs
        )
    }

    fun reset() {
        baselineDistanceMeters = null
    }

    private fun formatMinutesVi(min: Int?): String = when {
        min == null -> "-- ph"
        min >= 60 -> {
            val h = min / 60
            val m = min % 60
            if (m == 0) "${h}g" else "${h}g ${m}p"
        }
        else -> "$min ph"
    }

    private fun formatDistanceVi(meters: Int?): String = when {
        meters == null -> "-- km"
        meters >= 10_000 -> "${(meters / 1000f).roundToInt()} km"
        meters >= 1_000 -> String.format(Locale("vi", "VN"), "%.1f km", meters / 1000f)
        else -> "$meters m"
    }
}
