package com.redmiwatch.navcopilot.hud.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class GnaviCoolwalkPalette(
    val isDark: Boolean,
    val coolwalkGutter: Color,
    val mapCanvasBase: Color,
    val mapRoadArterial: Color,
    val mapRoadHighway: Color,
    val routePolyline: Color,
    val overlayCardBg: Color,
    val streetPillBg: Color,
    val speedLimitRing: Color,
    val speedLimitFill: Color,
    val speedBubbleNormal: Color,
    val speedBubbleOverspeed: Color,
    val wazeHazardBg: Color,
    val etaAccentGreen: Color,
    val progressCyan: Color,
    val statusGpsDot: Color,
    val accentMoto: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,
    val warningBannerBg: Color,
    val warningBannerFg: Color,
    val maneuverCardBg: Color = overlayCardBg,
    val maneuverCardFg: Color = Color.White,
    val maneuverCardSubFg: Color = Color(0xFFD1FAE5),
    val maneuverStreetPillBg: Color = streetPillBg,
    val cardBorder: Color = divider,
    val chipSelectedBg: Color = routePolyline,
    val chipSelectedFg: Color = Color.White,
    val textOnMapOverlay: Color = textPrimary
)

/**
 * High-contrast Daylight palette tuned for outdoor Vietnamese midday sun (>10,000 lux).
 * Uses opaque crisp white cards + deep ink text + classic emerald Google Maps maneuver card.
 */
val GnaviWarmDayPalette = GnaviCoolwalkPalette(
    isDark = false,
    coolwalkGutter = Color(0xFFE7ECF2),
    mapCanvasBase = Color(0xFFF6F2EC),
    mapRoadArterial = Color(0xFFFDE293),
    mapRoadHighway = Color(0xFFF6AD55),
    routePolyline = Color(0xFF1A73E8),
    overlayCardBg = Color(0xF5FFFFFF),
    streetPillBg = Color(0xFFEFF3F8),
    speedLimitRing = Color(0xFFD93025),
    speedLimitFill = Color(0xFFFFFFFF),
    speedBubbleNormal = Color(0xFF1A73E8),
    speedBubbleOverspeed = Color(0xFFE53935),
    wazeHazardBg = Color(0xFFC62828),
    etaAccentGreen = Color(0xFF0F7B3F),
    progressCyan = Color(0xFF00838F),
    statusGpsDot = Color(0xFF0F7B3F),
    accentMoto = Color(0xFFEF6C00),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    divider = Color(0xFFCBD5E1),
    warningBannerBg = Color(0xFFFFB300),
    warningBannerFg = Color(0xFF1A1200),
    maneuverCardBg = Color(0xFF0E6245),
    maneuverCardFg = Color(0xFFFFFFFF),
    maneuverCardSubFg = Color(0xFFD1FAE5),
    maneuverStreetPillBg = Color(0x33000000),
    cardBorder = Color(0xFFCBD5E1),
    chipSelectedBg = Color(0xFF1A73E8),
    chipSelectedFg = Color(0xFFFFFFFF),
    textOnMapOverlay = Color(0xFF0F172A)
)

/**
 * True OLED black night cockpit minimizing windshield/helmet glare and AMOLED power draw.
 */
val AmoledNightPalette = GnaviCoolwalkPalette(
    isDark = true,
    coolwalkGutter = Color(0xFF000000),
    mapCanvasBase = Color(0xFF0B1018),
    mapRoadArterial = Color(0xFF1F2937),
    mapRoadHighway = Color(0xFF334155),
    routePolyline = Color(0xFF3B82F6),
    overlayCardBg = Color(0xEB12161E),
    streetPillBg = Color(0xCC212734),
    speedLimitRing = Color(0xFFFF3B30),
    speedLimitFill = Color(0xFFFFFFFF),
    speedBubbleNormal = Color(0xFF1E6FFF),
    speedBubbleOverspeed = Color(0xFFFF1744),
    wazeHazardBg = Color(0xFFD50000),
    etaAccentGreen = Color(0xFF00E676),
    progressCyan = Color(0xFF29B6F6),
    statusGpsDot = Color(0xFF00E676),
    accentMoto = Color(0xFFFFA000),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF9AA4B2),
    divider = Color(0xFF242C3A),
    warningBannerBg = Color(0xFFFFB300),
    warningBannerFg = Color(0xFF1A1200),
    maneuverCardBg = Color(0xF0121822),
    maneuverCardFg = Color(0xFFFFFFFF),
    maneuverCardSubFg = Color(0xFFCBD5E1),
    maneuverStreetPillBg = Color(0xCC232B3A),
    cardBorder = Color(0xFF283244),
    chipSelectedBg = Color(0xFF2563EB),
    chipSelectedFg = Color(0xFFFFFFFF),
    textOnMapOverlay = Color(0xFFFFFFFF)
)

val LocalCoolwalkPalette = staticCompositionLocalOf { AmoledNightPalette }

@Composable
fun GnaviCoolwalkTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) AmoledNightPalette else GnaviWarmDayPalette
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            background = palette.coolwalkGutter,
            surface = palette.overlayCardBg,
            primary = palette.routePolyline,
            secondary = palette.etaAccentGreen,
            tertiary = palette.accentMoto,
            error = palette.speedBubbleOverspeed,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    } else {
        lightColorScheme(
            background = palette.coolwalkGutter,
            surface = palette.overlayCardBg,
            primary = palette.routePolyline,
            secondary = palette.etaAccentGreen,
            tertiary = palette.accentMoto,
            error = palette.speedBubbleOverspeed,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    }

    CompositionLocalProvider(LocalCoolwalkPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
