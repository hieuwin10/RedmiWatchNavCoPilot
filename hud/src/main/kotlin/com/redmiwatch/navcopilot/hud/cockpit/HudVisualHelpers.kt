package com.redmiwatch.navcopilot.hud.cockpit

import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/** Adaptive Coolwalk layout breakpoints covering phones and tablets across 4-way rotation. */
enum class CockpitLayoutClass {
    PHONE_PORTRAIT,
    PHONE_LANDSCAPE,
    TABLET_PORTRAIT,
    TABLET_LANDSCAPE
}

fun resolveCockpitLayoutClass(widthDp: Float, heightDp: Float): CockpitLayoutClass = when {
    widthDp >= 840f && widthDp > heightDp -> CockpitLayoutClass.TABLET_LANDSCAPE
    widthDp > heightDp -> CockpitLayoutClass.PHONE_LANDSCAPE
    widthDp >= 600f -> CockpitLayoutClass.TABLET_PORTRAIT
    else -> CockpitLayoutClass.PHONE_PORTRAIT
}

/**
 * Slow Lissajous pixel shifter for AMOLED night mode anti-burn-in protection (spec 04 §1.2).
 * Engages only after 60 continuous seconds in night mode and stays strictly within [-4dp, +4dp].
 */
fun computeAntiBurnInOffsetDp(elapsedSeconds: Long, isNightAmoled: Boolean): Pair<Float, Float> {
    if (!isNightAmoled || elapsedSeconds < 60L) return 0f to 0f
    val t = elapsedSeconds.toDouble()
    val dx = (3.5 * sin(t * 0.05)).toFloat().coerceIn(-4f, 4f)
    val dy = (3.5 * sin(t * 0.037 + 1.1)).toFloat().coerceIn(-4f, 4f)
    return dx to dy
}

fun formatMediaDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun computeMediaProgress(positionMs: Long, durationMs: Long): Float {
    if (durationMs <= 0L) return 0f
    return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

fun formatDistanceCompact(meters: Float): String {
    val safe = meters.coerceAtLeast(0f)
    return if (safe < 1000f) {
        String.format(Locale.US, "%.0f m", safe)
    } else {
        String.format(Locale.US, "%.1f km", safe / 1000f)
    }
}

fun formatTrackDurationVi(startMs: Long, endMs: Long): String {
    val diffMinutes = ((endMs - startMs).coerceAtLeast(0L) / 60_000L).toInt()
    if (diffMinutes < 60) {
        return "$diffMinutes ph"
    }
    val hours = diffMinutes / 60
    val mins = diffMinutes % 60
    return "${hours}g ${mins}p"
}

/**
 * Computes normalized vertical waveform bars (0.15f..1.0f) for Wrist Gemini voice capture.
 * Uses a centered bell envelope modulated by mic RMS dBFS and animation phase.
 */
fun normalizeMicRmsBars(rmsDbfs: Float, phaseRad: Float, barCount: Int = 7): List<Float> {
    if (barCount <= 0) return emptyList()
    val energy = ((rmsDbfs + 55f) / 45f).coerceIn(0f, 1f)
    val center = (barCount - 1) / 2f
    return List(barCount) { idx ->
        val distRatio = if (center <= 0f) 0f else kotlin.math.abs(idx - center) / center
        val bell = (1f - distRatio * 0.55f).coerceIn(0.35f, 1f)
        val wave = 0.5f + 0.5f * sin(phaseRad + idx * (PI.toFloat() * 0.55f))
        val value = 0.15f + (0.20f + 0.65f * energy) * bell * (0.45f + 0.55f * wave)
        value.coerceIn(0.15f, 1f)
    }
}
