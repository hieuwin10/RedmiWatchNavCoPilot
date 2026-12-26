package com.redmiwatch.navcopilot.hud.cockpit

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.hud.model.ActiveManeuverUiModel

/**
 * Realistic Redmi Watch 5 Lite 1.96" AMOLED twin bezel preview supporting full 4-way rotation
 * (0°/90°/180°/270°) with two clean modes only:
 * 1) Full-Color Map 410x502 (FULL_COLOR_RASTER_410X502) — default
 * 2) Clean minimal HyperOS notification card (zero emoji square grids, zero ASCII)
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
    val maxBezelWidth = if (isLandscape) 252.dp else 192.dp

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

    val bezelContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .widthIn(max = maxBezelWidth)
                .fillMaxWidth(if (isLandscape) 0.94f else 0.74f)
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
                            contentDescription = "Redmi Watch 5 Lite Map Preview (${rotSpec.degrees}°)",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        StylizedWatchMapFallback(
                            isLandscape = isLandscape,
                            rotDegrees = rotSpec.degrees,
                            clockText = clockText,
                            activeManeuver = activeManeuver,
                            effectiveLimitKmh = effectiveLimitKmh,
                            speedKmh = speedKmh,
                            isOverspeed = isOverspeed,
                            hazardBannerText = hazardBannerText,
                            tripSummary = tripSummary,
                            onRequestRasterPreview = onRequestRasterPreview
                        )
                    }
                } else {
                    CleanHyperOsNotificationCard(
                        isLandscape = isLandscape,
                        rotDegrees = rotSpec.degrees,
                        clockText = clockText,
                        activeManeuver = activeManeuver,
                        effectiveLimitKmh = effectiveLimitKmh,
                        speedKmh = speedKmh,
                        isOverspeed = isOverspeed,
                        hazardBannerText = hazardBannerText,
                        tripSummary = tripSummary,
                        renderedWatchCard = renderedWatchCard
                    )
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

@Composable
private fun StylizedWatchMapFallback(
    isLandscape: Boolean,
    rotDegrees: Int,
    clockText: String,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    hazardBannerText: String?,
    tripSummary: TripSummaryMetrics,
    onRequestRasterPreview: (() -> Unit)?
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B101B))
    ) {
        // Layered mini-map roads, park accent, blue route + rider puck
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawCircle(Color(0xFF102A24), radius = minOf(w, h) * 0.22f, center = Offset(w * 0.80f, h * 0.62f))
            drawLine(Color(0xFF1E293B), Offset(w * 0.14f, 0f), Offset(w * 0.34f, h), strokeWidth = 8f, cap = StrokeCap.Round)
            drawLine(Color(0xFF334155), Offset(0f, h * 0.56f), Offset(w, h * 0.44f), strokeWidth = 12f, cap = StrokeCap.Round)
            val route = Path().apply {
                moveTo(w * 0.48f, h * 0.90f)
                lineTo(w * 0.48f, h * 0.50f)
                lineTo(w * 0.80f, h * 0.47f)
            }
            drawPath(route, Color(0xFF0D47A1), style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(route, Color(0xFF1A73E8), style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(Color.White, radius = 9f, center = Offset(w * 0.48f, h * 0.64f))
            drawCircle(Color(0xFF1A73E8), radius = 5.5f, center = Offset(w * 0.48f, h * 0.64f))
        }

        if (isLandscape) {
            Row(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(modifier = Modifier.weight(1.4f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("● $clockText • $rotDegrees°", color = Color(0xFF00E676), fontSize = 8.5.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xE0141820))
                            .border(0.8.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ManeuverVectorIcon(activeManeuver.maneuverType, Color.White, Modifier.size(18.dp))
                            Text(activeManeuver.distanceText, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Text(activeManeuver.streetName, color = Color(0xFFCBD5E1), fontSize = 8.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!hazardBannerText.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFFD50000))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(hazardBannerText, color = Color.White, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else if (onRequestRasterPreview != null) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFF0D47A1))
                                    .clickable { onRequestRasterPreview() }
                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Gửi Map 502×410", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(0.55f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.size(28.dp).clip(CircleShape).background(Color.White).border(2.5.dp, Color(0xFFFF3B30), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$effectiveLimitKmh", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isOverspeed) Color(0xFFFF1744) else Color(0xFF1A73E8))
                            .border(1.5.dp, Color.White, CircleShape)
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$speedKmh", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(tripSummary.etaClockText, color = Color(0xFF00E676), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("● $clockText", color = Color(0xFF00E676), fontSize = 9.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                    Text("$rotDegrees°", color = Color(0xFF38BDF8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xE0141820))
                        .border(0.8.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                        .padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ManeuverVectorIcon(activeManeuver.maneuverType, Color.White, Modifier.size(20.dp))
                        Text(activeManeuver.distanceText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                    Text(activeManeuver.streetName, color = Color(0xFFCBD5E1), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!hazardBannerText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xE6DC2626))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(hazardBannerText, color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onRequestRasterPreview != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC0D47A1))
                                .clickable { onRequestRasterPreview() }
                                .padding(vertical = 3.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Xuất ảnh 410×502", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xE0141820))
                            .border(0.8.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.White).border(2.dp, Color(0xFFFF3B30), CircleShape),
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
        }
    }
}

@Composable
private fun CleanHyperOsNotificationCard(
    isLandscape: Boolean,
    rotDegrees: Int,
    clockText: String,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    hazardBannerText: String?,
    tripSummary: TripSummaryMetrics,
    renderedWatchCard: RenderedWatchTextCard?
) {
    val cleanHazard = hazardBannerText?.takeIf { it.isNotBlank() }
    val headlineText = "${activeManeuver.distanceText} • ${activeManeuver.actionLabelVi}"
    val footerText = "$speedKmh/$effectiveLimitKmh km/h • ${tripSummary.remainingMinutesLabel} • ${tripSummary.etaClockText}"
    val cardTitle = renderedWatchCard?.title?.takeIf { it.isNotBlank() } ?: headlineText
    val streetLine = activeManeuver.streetName.ifBlank { "Đang dẫn đường" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "● $clockText",
                color = Color(0xFF00E676),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = "Thông báo • $rotDegrees°",
                color = Color(0xFF94A3B8),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Authentic HyperOS rounded notification card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF151A24))
                .border(1.dp, Color(0xFF273244), RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = if (isLandscape) 8.dp else 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF1A73E8)))
                    Text("Nav CoPilot", color = Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Text("Vừa xong", color = Color(0xFF64748B), fontSize = 8.sp)
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ManeuverVectorIcon(activeManeuver.maneuverType, Color.White, Modifier.size(22.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(cardTitle, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(streetLine, color = Color(0xFFCBD5E1), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ManeuverVectorIcon(activeManeuver.maneuverType, Color.White, Modifier.size(20.dp))
                        Text(cardTitle, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(streetLine, color = Color(0xFFCBD5E1), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (cleanHazard != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isOverspeed) Color(0xFFD50000) else Color(0xFFB71C1C))
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(cleanHazard, color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Text(
                text = footerText,
                color = if (isOverspeed) Color(0xFFFF8A80) else Color(0xFF00E676),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}
