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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.hud.model.ActiveManeuverUiModel
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette

/**
 * The 3 watch surfaces shown on the Watch Twin:
 * 1) MAP_410X502 — Hero Full-Color AMOLED Map (default, supports 0°/90°/180°/270°)
 * 2) HYPEROS_CARD — Honest WYSIWYG stock Mi Fitness notification (always vertical 0°)
 * 3) MUSIC_HUD — Real AVRCP Music Screen HUD with wrist button multiplexer (always vertical 0°)
 */
enum class WatchTwinSurfaceTab(val shortLabel: String) {
    MAP_410X502("Map 410×502"),
    HYPEROS_CARD("Thẻ HyperOS"),
    MUSIC_HUD("Màn Nhạc")
}

/**
 * Realistic Redmi Watch 5 Lite 1.96" AMOLED metallic twin bezel.
 * Prefers pre-decoded/pre-rotated [layer2PreviewBitmap] to keep UI thread completely jank-free.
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
    surfaceTab: WatchTwinSurfaceTab = if (watchMapColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
        WatchTwinSurfaceTab.MAP_410X502
    } else {
        WatchTwinSurfaceTab.HYPEROS_CARD
    },
    layer2PreviewBitmap: ImageBitmap? = null,
    musicHudTitle: String? = null,
    musicHudSubtitle: String? = null,
    isNightAmoled: Boolean = true,
    isStandby: Boolean = false,
    maxPortraitBezelWidth: Dp = 224.dp,
    maxLandscapeBezelWidth: Dp = 296.dp,
    onRequestRasterPreview: (() -> Unit)? = null,
    onTapRotateWatch: (() -> Unit)? = null,
    onExpandWatchMap: (() -> Unit)? = null
) {
    val effectiveRotation = if (surfaceTab == WatchTwinSurfaceTab.MAP_410X502) {
        watchDisplayRotation
    } else {
        WatchDisplayRotation.DEG_0
    }
    val rotSpec = resolveWatchRotationVisualSpec(effectiveRotation)
    val isLandscape = rotSpec.isLandscape
    val maxBezelWidth = if (isLandscape) maxLandscapeBezelWidth else maxPortraitBezelWidth

    val fallbackDecodedBitmap = remember(layer2PreviewBitmap, layer2PreviewPngBytes, watchDisplayRotation, surfaceTab) {
        if (layer2PreviewBitmap != null || surfaceTab != WatchTwinSurfaceTab.MAP_410X502) {
            null
        } else {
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
    }
    val rasterBitmap = layer2PreviewBitmap ?: fallbackDecodedBitmap
    val palette = LocalCoolwalkPalette.current

    val bezelContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .widthIn(max = maxBezelWidth)
                .fillMaxWidth(if (isLandscape) 0.96f else 0.80f)
                .aspectRatio(rotSpec.aspectRatio)
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF394150), Color(0xFF1F242E), Color(0xFF333B48))
                    )
                )
                .border(
                    width = 1.8.dp,
                    brush = Brush.verticalGradient(listOf(Color(0xFF94A3B8), Color(0xFF1E293B), Color(0xFF475569))),
                    shape = RoundedCornerShape(30.dp)
                )
                .clickable(
                    enabled = onExpandWatchMap != null || onTapRotateWatch != null
                ) {
                    if (onExpandWatchMap != null && surfaceTab == WatchTwinSurfaceTab.MAP_410X502) {
                        onExpandWatchMap()
                    } else {
                        onTapRotateWatch?.invoke()
                    }
                }
                .padding(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(23.dp))
                    .background(Color.Black)
                    .border(0.8.dp, Color(0xFF0F172A), RoundedCornerShape(23.dp))
            ) {
                when (surfaceTab) {
                    WatchTwinSurfaceTab.MAP_410X502 -> {
                        if (rasterBitmap != null) {
                            Image(
                                bitmap = rasterBitmap,
                                contentDescription = "Redmi Watch 5 Lite Map 410x502 (${rotSpec.degrees}°)",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            StylizedWatchMapFallback(
                                isLandscape = isLandscape,
                                isNightAmoled = isNightAmoled,
                                isStandby = isStandby,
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
                    }

                    WatchTwinSurfaceTab.HYPEROS_CARD -> {
                        HonestHyperOsNotificationCard(
                            clockText = clockText,
                            renderedWatchCard = renderedWatchCard,
                            requestedRotation = watchDisplayRotation
                        )
                    }

                    WatchTwinSurfaceTab.MUSIC_HUD -> {
                        WatchMusicScreenPreview(
                            clockText = clockText,
                            title = musicHudTitle,
                            subtitle = musicHudSubtitle
                        )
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
                CrownPip(vertical = true, startSide = false)
            }
            WatchCrownEdge.LEFT -> Row(verticalAlignment = Alignment.CenterVertically) {
                CrownPip(vertical = true, startSide = true)
                bezelContent()
            }
            WatchCrownEdge.TOP -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CrownPip(vertical = false, startSide = true)
                bezelContent()
            }
            WatchCrownEdge.BOTTOM -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                bezelContent()
                CrownPip(vertical = false, startSide = false)
            }
        }
        val caption = when (surfaceTab) {
            WatchTwinSurfaceTab.MAP_410X502 -> "${rotSpec.shortLabelVi} • ${rotSpec.mountHintVi}"
            WatchTwinSurfaceTab.HYPEROS_CARD -> if (watchDisplayRotation != WatchDisplayRotation.DEG_0) {
                "Thông báo HyperOS luôn hiển thị dọc 0°"
            } else {
                "Bản xem trước thật từ thẻ Mi Fitness"
            }
            WatchTwinSurfaceTab.MUSIC_HUD -> "Màn điều khiển Nhạc • ⏭️⏭️ Gemini • ⏮️ Làm mới"
        }
        Text(
            text = caption,
            color = palette.textSecondary,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CrownPip(vertical: Boolean, startSide: Boolean) {
    val shape = when {
        vertical && startSide -> RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp)
        vertical -> RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)
        startSide -> RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
        else -> RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)
    }
    Box(
        modifier = if (vertical) {
            Modifier
                .padding(start = if (startSide) 0.dp else 1.dp, end = if (startSide) 1.dp else 0.dp)
                .width(4.5.dp)
                .height(38.dp)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF94A3B8), Color(0xFF475569))))
        } else {
            Modifier
                .padding(top = if (startSide) 0.dp else 1.dp, bottom = if (startSide) 1.dp else 0.dp)
                .width(38.dp)
                .height(4.5.dp)
                .clip(shape)
                .background(Brush.horizontalGradient(listOf(Color(0xFF94A3B8), Color(0xFF475569))))
        }
    )
}

/**
 * Chrome-free fallback preview matching the new GnaviWazeWatchRasterRenderer layout
 * (big readable typography, no fake bottom switcher, no fake recenter button).
 */
@Composable
private fun StylizedWatchMapFallback(
    isLandscape: Boolean,
    isNightAmoled: Boolean,
    isStandby: Boolean,
    clockText: String,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    hazardBannerText: String?,
    tripSummary: TripSummaryMetrics,
    onRequestRasterPreview: (() -> Unit)?
) {
    val mapBg = if (isNightAmoled) Color(0xFF0B101B) else Color(0xFFF6F2EC)
    val gridColor = if (isNightAmoled) Color(0xFF131D2E) else Color(0xFFE6DFD5)
    val roadMinor = if (isNightAmoled) Color(0xFF1E293B) else Color.White
    val roadMajor = if (isNightAmoled) Color(0xFF334155) else Color(0xFFFDE293)
    val topCardBg = if (isNightAmoled) Color(0xF0121822) else Color(0xF20E6245)
    val bottomCardBg = if (isNightAmoled) Color(0xF0121822) else Color(0xF5FFFFFF)
    val bottomTextPrimary = if (isNightAmoled) Color.White else Color(0xFF0F172A)
    val bottomEtaColor = if (isNightAmoled) Color(0xFF00E676) else Color(0xFF0F7B3F)

    Box(modifier = Modifier.fillMaxSize().background(mapBg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            var x = w * 0.16f
            while (x < w) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1.5f)
                x += w * 0.18f
            }
            var y = h * 0.20f
            while (y < h) {
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
                y += h * 0.16f
            }
            val ax = if (isLandscape) w * 0.37f else w * 0.50f
            val ay = if (isLandscape) h * 0.72f else h * 0.62f
            if (!isStandby) {
                drawLine(roadMinor, Offset(0f, h * 0.56f), Offset(w, h * 0.56f), strokeWidth = 8f)
                drawLine(roadMajor, Offset(0f, h * 0.44f), Offset(w, h * 0.44f), strokeWidth = 14f)
                val route = Path().apply {
                    moveTo(ax, h * 0.85f)
                    lineTo(ax, h * 0.44f)
                    lineTo(if (isLandscape) w * 0.68f else w * 0.82f, h * 0.44f)
                }
                drawPath(route, Color(0xFF0D47A1), style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(route, Color(0xFF1A73E8), style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            drawCircle(Color(0x381A73E8), radius = 16f, center = Offset(ax, ay))
            drawCircle(Color.White, radius = 9f, center = Offset(ax, ay))
            drawCircle(Color(0xFF1A73E8), radius = 6f, center = Offset(ax, ay))
        }

        if (isLandscape) {
            Row(modifier = Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(modifier = Modifier.weight(1.45f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(topCardBg)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.weight(1f)) {
                                if (!isStandby) {
                                    ManeuverVectorIcon(activeManeuver.maneuverType, Color.White, Modifier.size(22.dp))
                                }
                                Text(
                                    if (isStandby) "Sẵn sàng" else activeManeuver.distanceText,
                                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1
                                )
                            }
                            Text("● $clockText", color = Color(0xFF00E676), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            if (isStandby) "Mở GMaps / Waze" else activeManeuver.streetName,
                            color = Color(0xFFE2E8F0), fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!hazardBannerText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xE6DC2626))
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Text(hazardBannerText, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else if (onRequestRasterPreview != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC1A73E8))
                                .clickable { onRequestRasterPreview() }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Tạo bản đồ 502×410", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF334155))
                    ) {
                        Box(Modifier.fillMaxWidth(tripSummary.progressRatio.coerceIn(0.08f, 1f)).fillMaxHeight().background(Color(0xFF00E676)))
                    }
                }
                Column(
                    modifier = Modifier.weight(0.50f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.size(28.dp).clip(CircleShape).background(Color.White).border(3.dp, Color(0xFFE53935), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$effectiveLimitKmh", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (isOverspeed) Color(0xFFFF1744) else Color(0xFF1A73E8))
                            .border(2.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (isStandby && speedKmh == 0) "--" else "$speedKmh", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text("km/h", color = Color(0xFFE2E8F0), fontSize = 6.5.sp)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(bottomCardBg)
                            .padding(vertical = 5.dp, horizontal = 3.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(tripSummary.remainingMinutesLabel, color = bottomEtaColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text(tripSummary.remainingDistanceLabel, color = bottomTextPrimary, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(tripSummary.etaClockText, color = bottomTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(topCardBg)
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                if (!isStandby) {
                                    ManeuverVectorIcon(activeManeuver.maneuverType, Color.White, Modifier.size(24.dp))
                                }
                                Text(
                                    if (isStandby) "Sẵn sàng" else activeManeuver.distanceText,
                                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1
                                )
                            }
                            Text("● $clockText", color = Color(0xFF00E676), fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            if (isStandby) "Mở GMaps / Waze" else activeManeuver.streetName,
                            color = Color(0xFFE2E8F0), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!hazardBannerText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color(0xE6DC2626))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(hazardBannerText, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.White).border(3.dp, Color(0xFFE53935), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$effectiveLimitKmh", color = Color.Black, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (isOverspeed) Color(0xFFFF1744) else Color(0xFF1A73E8))
                                .border(2.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (isStandby && speedKmh == 0) "--" else "$speedKmh", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                                Text("km/h", color = Color(0xFFE2E8F0), fontSize = 6.sp)
                            }
                        }
                    }
                    if (onRequestRasterPreview != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC1A73E8))
                                .clickable { onRequestRasterPreview() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Xuất 410×502", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(bottomCardBg)
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(tripSummary.remainingMinutesLabel, color = bottomEtaColor, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                        Text(tripSummary.remainingDistanceLabel, color = bottomTextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Text(tripSummary.etaClockText, color = bottomTextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF334155))) {
                        Box(Modifier.fillMaxWidth(tripSummary.progressRatio.coerceIn(0.08f, 1f)).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF00E676), Color(0xFF00E5FF)))))
                    }
                }
            }
        }
    }
}

/**
 * Honest WYSIWYG preview of the stock HyperOS notification card on Redmi Watch 5 Lite.
 * Always renders vertical 0° plain text directly from [renderedWatchCard] without fake vector icons or color rows.
 */
@Composable
private fun HonestHyperOsNotificationCard(
    clockText: String,
    renderedWatchCard: RenderedWatchTextCard?,
    requestedRotation: WatchDisplayRotation
) {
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
                text = clockText,
                color = Color.White,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = if (requestedRotation != WatchDisplayRotation.DEG_0) "Dọc 0° (cố định)" else "Mi Fitness",
                color = Color(0xFF94A3B8),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF181B22))
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(modifier = Modifier.size(11.dp).clip(CircleShape).background(Color(0xFF60A5FA)))
                    Text("Nav CoPilot", color = Color(0xFF94A3B8), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                }
                Text("Bây giờ", color = Color(0xFF64748B), fontSize = 8.sp)
            }

            if (renderedWatchCard == null) {
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "Chưa có thẻ thông báo nào được gửi xuống đồng hồ.",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.weight(1f))
            } else {
                Text(
                    text = renderedWatchCard.title,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    renderedWatchCard.bodyLines.forEach { line ->
                        Text(
                            text = line,
                            color = Color(0xFFD6DCE5),
                            fontSize = 10.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Authentic Redmi Watch 5 Lite AVRCP Music Screen HUD preview (realtime updates without notification spam).
 */
@Composable
private fun WatchMusicScreenPreview(
    clockText: String,
    title: String?,
    subtitle: String?
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF172554), Color(0xFF0A0F1A), Color.Black))
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$clockText • Màn Nhạc",
            color = Color(0xFFCBD5E1),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum")
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E3A8A))
                    .border(1.5.dp, Color(0xFF60A5FA), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                HudWatchIcon(tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Text(
                text = title?.takeIf { it.isNotBlank() } ?: "Sẵn sàng dẫn đường",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle?.takeIf { it.isNotBlank() } ?: "Nhấn ⏭️ để hỏi Gemini",
                color = Color(0xFF93C5FD),
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF334155))) {
                Box(Modifier.fillMaxWidth(0.45f).fillMaxHeight().background(Color(0xFF60A5FA)))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF1E293B)), contentAlignment = Alignment.Center) {
                    HudMediaPrevIcon(Color.White, Modifier.size(14.dp))
                }
                Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF2563EB)), contentAlignment = Alignment.Center) {
                    HudMediaPlayPauseIcon(isPlaying = true, tint = Color.White, modifier = Modifier.size(16.dp))
                }
                Box(Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF1E293B)), contentAlignment = Alignment.Center) {
                    HudMediaNextIcon(Color.White, Modifier.size(14.dp))
                }
            }
        }
    }
}

/**
 * Full-screen inspector dialog allowing the rider or tester to inspect the 410x502 / 502x410
 * Watch Map at large physical scale with 4-way rotation, Day/Night preview, and export/dispatch.
 */
@Composable
fun WatchMapFullscreenDialog(
    watchMapColorMode: WatchMapColorMode,
    watchDisplayRotation: WatchDisplayRotation,
    isNightAmoled: Boolean,
    isStandby: Boolean,
    clockText: String,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    hazardBannerText: String?,
    tripSummary: TripSummaryMetrics,
    renderedWatchCard: RenderedWatchTextCard?,
    layer2PreviewBitmap: ImageBitmap?,
    layer2PreviewPngBytes: ByteArray?,
    activeTransportLabel: String,
    feedbackMessage: String?,
    onDismiss: () -> Unit,
    onSelectRotation: (WatchDisplayRotation) -> Unit,
    onToggleTheme: () -> Unit,
    onExportOrPushMap: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = palette.overlayCardBg,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Bản đồ Đồng hồ 410×502",
                            color = palette.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            "Kênh: $activeTransportLabel",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(palette.streetPillBg)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        HudCloseIcon(palette.textPrimary, Modifier.size(16.dp))
                    }
                }

                RedmiWatchTwinFrame(
                    watchMapColorMode = watchMapColorMode,
                    watchDisplayRotation = watchDisplayRotation,
                    clockText = clockText,
                    activeManeuver = activeManeuver,
                    effectiveLimitKmh = effectiveLimitKmh,
                    speedKmh = speedKmh,
                    isOverspeed = isOverspeed,
                    hazardBannerText = hazardBannerText,
                    tripSummary = tripSummary,
                    renderedWatchCard = renderedWatchCard,
                    layer2PreviewPngBytes = layer2PreviewPngBytes,
                    surfaceTab = WatchTwinSurfaceTab.MAP_410X502,
                    layer2PreviewBitmap = layer2PreviewBitmap,
                    isNightAmoled = isNightAmoled,
                    isStandby = isStandby,
                    maxPortraitBezelWidth = 300.dp,
                    maxLandscapeBezelWidth = 360.dp,
                    onRequestRasterPreview = onExportOrPushMap,
                    onTapRotateWatch = {
                        val rots = WatchDisplayRotation.entries
                        onSelectRotation(rots[(rots.indexOf(watchDisplayRotation) + 1) % rots.size])
                    }
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WatchDisplayRotation.entries.forEach { rot ->
                        val selected = watchDisplayRotation == rot
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.etaAccentGreen else palette.streetPillBg)
                                .clickable { onSelectRotation(rot) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${rot.degrees}°",
                                color = if (selected) Color.Black else palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }

                if (!feedbackMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.streetPillBg)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(feedbackMessage, color = palette.etaAccentGreen, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onToggleTheme,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 52.dp)
                    ) {
                        Text(if (isNightAmoled) "Chế độ Ngày" else "Chế độ Đêm", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onExportOrPushMap,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text("Xuất / Gửi Map", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
