package com.redmiwatch.navcopilot.hud.cockpit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
 * Realistic Redmi Watch 5 Lite 1.96" AMOLED twin bezel preview supporting full 4-way rotation
 * (0°/90°/180°/270°): repositions the physical crown pill, counter-rotates pre-rotated 410x502
 * Layer 2 PNG frames so they appear upright on wrist/handlebar, and renders dedicated 2-column
 * landscape fallback layouts for 502x410.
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
    onRequestRasterPreview: (() -> Unit)? = null,
    onTapRotateWatch: (() -> Unit)? = null
) {
    val rotSpec = resolveWatchRotationVisualSpec(watchDisplayRotation)
    val isLandscape = rotSpec.isLandscape
    val maxBezelWidth = if (isLandscape) 248.dp else 188.dp

    val rasterBitmap = remember(layer2PreviewPngBytes, watchDisplayRotation) {
        layer2PreviewPngBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
            runCatching {
                val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                val upright = if (rotSpec.counterRotatePreviewDegrees != 0f) {
                    val matrix = Matrix().apply { postRotate(rotSpec.counterRotatePreviewDegrees) }
                    Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                        if (it !== raw) raw.recycle()
                    }
                } else {
                    raw
                }
                upright.asImageBitmap()
            }.getOrNull()
        }
    }

    val (glyph, _) = activeManeuver.maneuverType.toGlyphAndViLabel()

    val bezelContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .widthIn(max = maxBezelWidth)
                .fillMaxWidth(if (isLandscape) 0.94f else 0.72f)
                .aspectRatio(rotSpec.aspectRatio)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF272C36))
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(listOf(Color(0xFF64748B), Color(0xFF1E293B))),
                    shape = RoundedCornerShape(26.dp)
                )
                .clickable(enabled = onTapRotateWatch != null) { onTapRotateWatch?.invoke() }
                .padding(6.dp)
        ) {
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
                            contentDescription = "Redmi Watch 5 Lite Layer 2 Preview (${rotSpec.degrees}°)",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (isLandscape) {
                        // Dedicated 2-column landscape raster fallback (502x410)
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF0B101B))
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1.4f).fillMaxHeight(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("🟢 $clockText • ${rotSpec.degrees}°", color = Color(0xFF00E676), fontSize = 8.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color(0xE61C1C20))
                                        .padding(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        ManeuverVectorIcon(activeManeuver.maneuverType, Color.White, Modifier.size(16.dp))
                                        Text(activeManeuver.distanceText, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                    Text(activeManeuver.streetName, color = Color(0xFFCBD5E1), fontSize = 8.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(0xFF0D47A1).copy(alpha = 0.78f))
                                        .clickable(enabled = onRequestRasterPreview != null) { onRequestRasterPreview?.invoke() }
                                        .padding(vertical = 3.dp, horizontal = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Render 502×410", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            Column(
                                modifier = Modifier.weight(0.6f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .border(2.5.dp, Color(0xFFFF3B30), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("$effectiveLimitKmh", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isOverspeed) Color(0xFFFF1744) else Color(0xFF1A73E8))
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("$speedKmh", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Text(tripSummary.etaClockText, color = Color(0xFF00E676), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        // Portrait raster fallback (410x502)
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF0B101B))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("🟢 $clockText", color = Color(0xFF00E676), fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                                Text("${rotSpec.degrees}°", color = Color(0xFF38BDF8), fontSize = 9.sp)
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
                                Text(activeManeuver.streetName, color = Color(0xFFCBD5E1), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    val modeTag = if (watchMapColorMode == WatchMapColorMode.MONO_TACTICAL_ASCII) "ASCII ${rotSpec.degrees}°" else "CHROMA ${rotSpec.degrees}°"
                    val isMono = watchMapColorMode == WatchMapColorMode.MONO_TACTICAL_ASCII
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1.45f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("🟢 $clockText • $modeTag", color = Color(0xFF00E676), fontSize = 8.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                                if (renderedWatchCard != null) {
                                    Text(renderedWatchCard.title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    renderedWatchCard.bodyLines.take(5).forEach { line ->
                                        Text(
                                            text = line,
                                            color = if (line.contains("🟥") || line.contains("QUÁ TỐC ĐỘ")) Color(0xFFFF8A80) else Color(0xFFE2E8F0),
                                            fontSize = 8.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFamily = if (isMono) FontFamily.Monospace else FontFamily.Default, fontFeatureSettings = "tnum")
                                        )
                                    }
                                } else {
                                    Text("$glyph ${activeManeuver.distanceText} ${activeManeuver.actionLabelVi}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    Text("[${activeManeuver.streetName}]", color = Color(0xFFB0BEC5), fontSize = 8.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!hazardBannerText.isNullOrBlank()) {
                                        Text("🟥 $hazardBannerText", color = Color(0xFFFF5252), fontSize = 8.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(0.55f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("⭕$effectiveLimitKmh", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                                Text(
                                    "${if (isOverspeed) "🔴" else "🔵"}$speedKmh",
                                    color = if (isOverspeed) Color(0xFFFF5252) else Color(0xFF93C5FD),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Text(tripSummary.remainingMinutesLabel, color = Color(0xFF00E676), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                Text(tripSummary.etaClockText, color = Color(0xFF00E676), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("🟢 $clockText GPS", color = Color(0xFF00E676), fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                                Text(modeTag, color = Color(0xFF38BDF8), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            }
                            if (renderedWatchCard != null) {
                                Text(renderedWatchCard.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                renderedWatchCard.bodyLines.take(8).forEach { line ->
                                    Text(
                                        text = line,
                                        color = if (line.contains("🟥") || line.contains("QUÁ TỐC ĐỘ")) Color(0xFFFF8A80) else Color(0xFFE2E8F0),
                                        fontSize = 9.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = TextStyle(fontFamily = if (isMono) FontFamily.Monospace else FontFamily.Default, fontFeatureSettings = "tnum")
                                    )
                                }
                            } else {
                                Text("$glyph ${activeManeuver.distanceText} ${activeManeuver.actionLabelVi}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("[${activeManeuver.streetName}]", color = Color(0xFFB0BEC5), fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!hazardBannerText.isNullOrBlank()) {
                                    Text("🟥 $hazardBannerText", color = Color(0xFFFF5252), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(
                                    text = if (isMono) "===> [L:$effectiveLimitKmh] [$speedKmh]" else "🟨🟦⬜ ⭕$effectiveLimitKmh ${if (isOverspeed) "🔴" else "🔵"}$speedKmh",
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
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        when (rotSpec.crownEdge) {
            WatchCrownEdge.RIGHT -> Row(verticalAlignment = Alignment.CenterVertically) {
                bezelContent()
                Box(
                    modifier = Modifier
                        .padding(start = 1.dp)
                        .width(4.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                        .background(Color(0xFF4B5563))
                )
            }
            WatchCrownEdge.LEFT -> Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .padding(end = 1.dp)
                        .width(4.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp))
                        .background(Color(0xFF4B5563))
                )
                bezelContent()
            }
            WatchCrownEdge.TOP -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 1.dp)
                        .width(34.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(Color(0xFF4B5563))
                )
                bezelContent()
            }
            WatchCrownEdge.BOTTOM -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                bezelContent()
                Box(
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .width(34.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                        .background(Color(0xFF4B5563))
                )
            }
        }
        Text(
            text = "${rotSpec.shortLabelVi} • ${rotSpec.mountHintVi}${if (onTapRotateWatch != null) " • Chạm để xoay" else ""}",
            color = Color(0xFF94A3B8),
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
