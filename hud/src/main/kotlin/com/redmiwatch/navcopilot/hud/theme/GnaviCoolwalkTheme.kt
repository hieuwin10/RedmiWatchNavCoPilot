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
    val warningBannerFg: Color
)

val GnaviWarmDayPalette = GnaviCoolwalkPalette(
    isDark = false,
    coolwalkGutter = Color(0xFF0E1116),
    mapCanvasBase = Color(0xFFF8F4F0),
    mapRoadArterial = Color(0xFFFDE293),
    mapRoadHighway = Color(0xFFF6AD55),
    routePolyline = Color(0xFF1A73E8),
    overlayCardBg = Color(0xE01C1C20),
    streetPillBg = Color(0xCC2E3036),
    speedLimitRing = Color(0xFFD93025),
    speedLimitFill = Color(0xFFFFFFFF),
    speedBubbleNormal = Color(0xFF1A73E8),
    speedBubbleOverspeed = Color(0xFFFF1744),
    wazeHazardBg = Color(0xFFB71C1C),
    etaAccentGreen = Color(0xFF34A853),
    progressCyan = Color(0xFF00BCD4),
    statusGpsDot = Color(0xFF34A853),
    accentMoto = Color(0xFFFF8F00),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB8C0CC),
    divider = Color(0xFF2B313C),
    warningBannerBg = Color(0xFFFFB300),
    warningBannerFg = Color(0xFF1A1200)
)

val AmoledNightPalette = GnaviCoolwalkPalette(
    isDark = true,
    coolwalkGutter = Color(0xFF000000),
    mapCanvasBase = Color(0xFF0B1018),
    mapRoadArterial = Color(0xFF1F2937),
    mapRoadHighway = Color(0xFF334155),
    routePolyline = Color(0xFF3B82F6),
    overlayCardBg = Color(0xE616181D),
    streetPillBg = Color(0xCC232730),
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
    divider = Color(0xFF232934),
    warningBannerBg = Color(0xFFFFB300),
    warningBannerFg = Color(0xFF1A1200)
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
