package com.redmiwatch.navcopilot.hud.cockpit

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.hud.model.ActiveManeuverUiModel
import com.redmiwatch.navcopilot.hud.model.toGlyphAndViLabel

/**
 * Realistic Redmi Watch 5 Lite 1.96" AMOLED twin bezel preview (410x502 portrait / 502x410 landscape).
 * Shows live Layer 2 raster PNG bytes when FULL_COLOR_RASTER_410X502 is active, or crisp Layer 1 card preview.
 */
@Composable
fun RedmiWatchTwinFrame(
    watchMapColorMode: WatchMapColorMode,
    watchDisplayRotation: WatchDisplayRotation,
    clockText: String,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    hazardBannerText: String?,
    tripSummary: TripSummaryMetrics,
    renderedWatchCard: RenderedWatchTextCard?,
    layer2PreviewPngBytes: ByteArray?,
    modifier: Modifier = Modifier,
    onRequestRasterPreview: (() -> Unit)? = null
) {
    val isLandscape = watchDisplayRotation.isLandscapeWatch
    val aspect = if (isLandscape) 502f / 410f else 410f / 502f
    val maxBezelWidth = if (isLandscape) 246.dp else 188.dp

    val rasterBitmap = remember(layer2PreviewPngBytes) {
        layer2PreviewPngBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }

    val (glyph, _) = activeManeuver.maneuverType.toGlyphAndViLabel()

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Main watch chassis
            Box(
                modifier = Modifier
                    .widthIn(max = maxBezelWidth)
                    .fillMaxWidth(if (isLandscape) 0.92f else 0.72f)
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xFF272C36))
                    .border(
                        width = 1.5.dp,
                        brush = Brush.verticalGradient(listOf(Color(0xFF64748B), Color(0xFF1E293B))),
                        shape = RoundedCornerShape(26.dp)
                    )
                    .padding(6.dp)
            ) {
                // Inner AMOLED 1.96" display
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(21.dp))
                        .background(Color.Black)
                        .border(0.8.dp, Color(0xFF111827), RoundedCornerShape(21.dp))
                ) {
                    if (watchMapColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
                        if (rasterBitmap != null) {
                            Image(
                                bitmap = rasterBitmap,
                                contentDescription = "Redmi Watch 5 Lite Layer 2 Preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            // Stylized 6-zone Gnavi mini fallback until Layer 2 PNG is rendered
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF0B101B))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("🟢 $clockText", color = Color(0xFF00E676), fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                                    Text("${watchDisplayRotation.degrees}°", color = Color(0xFF38BDF8), fontSize = 9.sp)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xE61C1C20))
                                        .padding(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        ManeuverVectorIcon(activeManeuver.maneuverType, Color.White, Modifier.size(18.dp))
                                        Text(activeManeuver.distanceText, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Text(
                                        activeManeuver.streetName,
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0D47A1).copy(alpha = 0.72f))
                                        .clickable(enabled = onRequestRasterPreview != null) { onRequestRasterPreview?.invoke() }
                                        .padding(vertical = 4.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (onRequestRasterPreview != null) "Nhấn Render 410×502" else "Raster 410×502",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                            .border(2.dp, Color(0xFFFF3B30), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("$effectiveLimitKmh", color = Color.Black, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (isOverspeed) Color(0xFFFF1744) else Color(0xFF1A73E8))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("$speedKmh km/h", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(tripSummary.etaClockText, color = Color(0xFF00E676), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    } else {
                        // Layer 1 Stock Mi Fitness card preview inside AMOLED screen
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "🟢 $clockText GPS",
                                    color = Color(0xFF00E676),
                                    fontSize = 9.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    if (watchMapColorMode == WatchMapColorMode.MONO_TACTICAL_ASCII) "ASCII" else "CHROMA ${watchDisplayRotation.degrees}°",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (renderedWatchCard != null) {
                                Text(
                                    renderedWatchCard.title,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                renderedWatchCard.bodyLines.take(if (isLandscape) 6 else 8).forEach { line ->
                                    Text(
                                        text = line,
                                        color = if (line.contains("🟥") || line.contains("QUÁ TỐC ĐỘ")) Color(0xFFFF8A80) else Color(0xFFE2E8F0),
                                        fontSize = 9.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(
                                            fontFamily = if (watchMapColorMode == WatchMapColorMode.MONO_TACTICAL_ASCII) FontFamily.Monospace else FontFamily.Default,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                            } else {
                                Text(
                                    "$glyph ${activeManeuver.distanceText} ${activeManeuver.actionLabelVi}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "[${activeManeuver.streetName}]",
                                    color = Color(0xFFB0BEC5),
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!hazardBannerText.isNullOrBlank()) {
                                    Text(
                                        "🟥 $hazardBannerText",
                                        color = Color(0xFFFF5252),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (watchMapColorMode == WatchMapColorMode.MONO_TACTICAL_ASCII) {
                                        "===> [L:$effectiveLimitKmh] [$speedKmh]"
                                    } else {
                                        "🟨🟦⬜ ⭕$effectiveLimitKmh ${if (isOverspeed) "🔴" else "🔵"}$speedKmh"
                                    },
                                    color = if (isOverspeed) Color(0xFFFF5252) else Color.White,
                                    fontSize = 9.5.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                                Text(
                                    text = "🟢${tripSummary.remainingMinutesLabel}|${tripSummary.remainingDistanceLabel}|${tripSummary.etaClockText}",
                                    color = Color(0xFF00E676),
                                    fontSize = 9.5.sp,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Physical right-side crown pill button
            Box(
                modifier = Modifier
                    .padding(start = 1.dp)
                    .width(4.dp)
                    .height(if (isLandscape) 26.dp else 34.dp)
                    .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                    .background(Color(0xFF4B5563))
            )
        }
    }
}
