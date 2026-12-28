package com.redmiwatch.navcopilot.hud.gnavi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchCompressionPreset
import com.redmiwatch.navcopilot.core.model.WatchDisplayCustomization
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchFontScale
import com.redmiwatch.navcopilot.core.model.WatchMapAccentStyle
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.core.model.WatchScreenDisplayMode
import com.redmiwatch.navcopilot.core.model.WatchZoomPreset
import com.redmiwatch.navcopilot.hud.cockpit.RedmiWatchTwinFrame
import com.redmiwatch.navcopilot.hud.cockpit.WatchMapFullscreenDialog
import com.redmiwatch.navcopilot.hud.cockpit.WatchTwinSurfaceTab
import com.redmiwatch.navcopilot.hud.model.ActiveManeuverUiModel
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette

/**
 * Full G Navigation "Kết nối & Tùy chỉnh màn hình" exclusively engineered for Redmi Watch 5 Lite (410×502).
 * Integrates live KB compression (.bin v3 Deflate + 4-bit packing + vector route codec) with every visual setting.
 */
@Composable
fun GnaviWatchCustomizeScreen(
    isWatchConnected: Boolean,
    connectedWatch: ConnectedWatchInfo?,
    watchCustomization: WatchDisplayCustomization,
    watchKbTelemetry: WatchKbTelemetryUi,
    watchDisplayRotation: WatchDisplayRotation,
    watchMapColorMode: WatchMapColorMode,
    isNightAmoled: Boolean,
    isStandby: Boolean,
    clockText: String,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    hazardBannerText: String?,
    tripSummary: TripSummaryMetrics,
    renderedWatchCard: RenderedWatchTextCard?,
    layer2PreviewBitmap: ImageBitmap?,
    layer2PreviewPngBytes: ByteArray?,
    musicHudTitle: String?,
    musicHudSubtitle: String?,
    activeTransportLabel: String,
    feedbackMessage: String?,
    onUpdateCustomization: (WatchDisplayCustomization) -> Unit,
    onSelectWatchRotation: (WatchDisplayRotation) -> Unit,
    onToggleTheme: () -> Unit,
    onTestConnection: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onExportCompactBin: () -> Unit,
    onOpenDoctor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    var surfaceTab by remember { mutableStateOf(WatchTwinSurfaceTab.MAP_410X502) }
    var showFullscreen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.coolwalkGutter)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Screen Header
        Column {
            Text(
                text = "Redmi Watch 5 Lite (410×502)",
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "SiFli SF32LB523 • 1.96\" AMOLED • 5-GNSS • Nén khung theo KB",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }

        // 1. Live Hardware Twin Preview Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.overlayCardBg,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.cardBorder, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 3 Surface Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.streetPillBg)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WatchTwinSurfaceTab.entries.forEach { tab ->
                        val active = tab == surfaceTab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.chipSelectedBg else Color.Transparent)
                                .clickable { surfaceTab = tab }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.shortLabel,
                                color = if (active) palette.chipSelectedFg else palette.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                RedmiWatchTwinFrame(
                    watchMapColorMode = watchMapColorMode,
                    watchDisplayRotation = watchDisplayRotation,
                    clockText = clockText,
                    activeManeuver = activeManeuver,
                    effectiveLimitKmh = effectiveLimitKmh,
                    speedKmh = speedKmh,
                    isOverspeed = speedKmh > effectiveLimitKmh && !isStandby,
                    hazardBannerText = hazardBannerText,
                    tripSummary = tripSummary,
                    renderedWatchCard = renderedWatchCard,
                    layer2PreviewPngBytes = layer2PreviewPngBytes,
                    layer2PreviewBitmap = layer2PreviewBitmap,
                    surfaceTab = surfaceTab,
                    musicHudTitle = musicHudTitle,
                    musicHudSubtitle = musicHudSubtitle,
                    isNightAmoled = isNightAmoled,
                    isStandby = isStandby,
                    maxPortraitBezelWidth = 212.dp,
                    maxLandscapeBezelWidth = 286.dp,
                    onRequestRasterPreview = onExportCompactBin,
                    onExpandWatchMap = { showFullscreen = true }
                )

                // 4-Way Rotation Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WatchDisplayRotation.entries.forEach { rot ->
                        val selected = rot == watchDisplayRotation
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.chipSelectedBg else palette.streetPillBg)
                                .border(1.dp, if (selected) palette.chipSelectedBg else palette.cardBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelectWatchRotation(rot) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${rot.degrees}°",
                                color = if (selected) palette.chipSelectedFg else palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (!feedbackMessage.isNullOrBlank()) {
                    Text(
                        text = feedbackMessage,
                        color = palette.etaAccentGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 2. Connection Card (G Navigation Test connection)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.overlayCardBg,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isWatchConnected) palette.etaAccentGreen else palette.wazeHazardBg)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isWatchConnected) {
                                connectedWatch?.deviceName ?: "Redmi Watch 5 Lite"
                            } else {
                                "Chưa kết nối Redmi Watch 5 Lite"
                            },
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isWatchConnected) {
                                "HFP: ${if (connectedWatch?.isHfpConnected == true) "OK" else "Tắt"} • Pin: ${connectedWatch?.batteryPercent?.let { "$it%" } ?: "--"} • $activeTransportLabel"
                            } else {
                                "Ghép đôi qua Mi Fitness rồi bấm Kiểm tra kết nối"
                            },
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onTestConnection,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.maneuverCardBg),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                    ) {
                        Text("Test connection", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onRefreshBluetooth,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 46.dp)
                    ) {
                        Text("Quét BT", color = palette.textPrimary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenDoctor,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 46.dp)
                    ) {
                        Text("Doctor", color = palette.textPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        // 3. KB Compression Engine Card (.bin v3 Deflate + 4-bit packing + Vector Route)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.overlayCardBg,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, palette.routePolyline.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Nén khung bản đồ theo KB (.bin v3)",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (watchKbTelemetry.crcOk) "CRC32 OK" else "CRC ERR",
                        color = if (watchKbTelemetry.crcOk) palette.etaAccentGreen else palette.wazeHazardBg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // 3 Compression Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WatchCompressionPreset.entries.forEach { preset ->
                        val active = preset == watchCustomization.compressionPreset
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) palette.chipSelectedBg.copy(alpha = 0.16f) else palette.streetPillBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    if (active) 1.5.dp else 1.dp,
                                    if (active) palette.chipSelectedBg else palette.cardBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    onUpdateCustomization(watchCustomization.copy(compressionPreset = preset))
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preset.labelVi,
                                    color = palette.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(
                                    text = preset.targetKbLabel,
                                    color = if (active) palette.routePolyline else palette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Live Byte Breakdown Meter
                val ratio = if (watchKbTelemetry.legacyV2Bytes > 0) {
                    (watchKbTelemetry.compressedBytes.toFloat() / watchKbTelemetry.legacyV2Bytes.toFloat()).coerceIn(0.03f, 1f)
                } else {
                    0.15f
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "RGBA ${watchKbTelemetry.rawRgbaKbText} → .bin v2 ${watchKbTelemetry.legacyV2KbText} → .bin v3 ${watchKbTelemetry.compressedKbText} (-${watchKbTelemetry.savedPercent}%)",
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = palette.etaAccentGreen,
                        trackColor = palette.divider,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = "Tuyến vector nén (RWVR Delta Int16): ${watchKbTelemetry.vectorRouteKbText} • Lưu ý: HyperOS gốc vẫn cần điện thoại giữ BLE.",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }

                ToggleRow(
                    title = "Chế độ bộ nhớ thấp (nén KB phẳng)",
                    subtitle = "Tự động đóng gói .bin v3 sau mỗi lần dựng khung",
                    checked = watchCustomization.lowMemoryKbMode,
                    onCheckedChange = { onUpdateCustomization(watchCustomization.copy(lowMemoryKbMode = it)) }
                )

                Button(
                    onClick = onExportCompactBin,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Xuất PNG + .bin v3 (${watchKbTelemetry.compressedKbText})", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Customize Screen Controls (Display mode, Accent, Zoom, Font, Brightness, Vibration, Toggles)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.overlayCardBg,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Tùy chỉnh màn hình đồng hồ",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                // Display Mode: Map vs Large Arrow
                SectionLabel("Chế độ hiển thị")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WatchScreenDisplayMode.entries.forEach { mode ->
                        ChoiceChip(
                            label = mode.labelVi,
                            selected = watchCustomization.displayMode == mode,
                            onClick = { onUpdateCustomization(watchCustomization.copy(displayMode = mode)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Accent Style
                SectionLabel("Màu nhấn bản đồ")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WatchMapAccentStyle.entries.forEach { style ->
                        ChoiceChip(
                            label = style.labelVi,
                            selected = watchCustomization.accentStyle == style,
                            onClick = { onUpdateCustomization(watchCustomization.copy(accentStyle = style)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Zoom Preset
                SectionLabel("Mức thu phóng (Zoom)")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WatchZoomPreset.entries.forEach { zoom ->
                        ChoiceChip(
                            label = zoom.labelVi,
                            selected = watchCustomization.zoomPreset == zoom,
                            onClick = { onUpdateCustomization(watchCustomization.copy(zoomPreset = zoom)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Font Scale
                SectionLabel("Cỡ chữ đồng hồ")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WatchFontScale.entries.forEach { scale ->
                        ChoiceChip(
                            label = scale.labelVi,
                            selected = watchCustomization.fontScale == scale,
                            onClick = { onUpdateCustomization(watchCustomization.copy(fontScale = scale)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Brightness Slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionLabel("Độ sáng xem trước")
                        Text(
                            text = "${watchCustomization.brightnessPercent}%",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = watchCustomization.brightnessPercent.toFloat(),
                        onValueChange = {
                            onUpdateCustomization(watchCustomization.copy(brightnessPercent = it.toInt()))
                        },
                        valueRange = 40f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.routePolyline,
                            activeTrackColor = palette.routePolyline
                        )
                    )
                }

                // Vibrate Before Turn Distance
                SectionLabel("Rung báo trước ngã rẽ")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(50, 100, 200, 300, 500).forEach { meters ->
                        ChoiceChip(
                            label = "${meters}m",
                            selected = watchCustomization.vibrateBeforeTurnMeters == meters,
                            onClick = { onUpdateCustomization(watchCustomization.copy(vibrateBeforeTurnMeters = meters)) }
                        )
                    }
                }

                // Feature Toggles
                ToggleRow(
                    title = "Hiển thị giờ hiện tại",
                    subtitle = "Đồng hồ nhỏ góc phải / đỉnh màn hình",
                    checked = watchCustomization.showClockOnWatch,
                    onCheckedChange = { onUpdateCustomization(watchCustomization.copy(showClockOnWatch = it)) }
                )
                ToggleRow(
                    title = "Tốc độ GPS & biển giới hạn",
                    subtitle = "Vòng đỏ VN & cảnh báo quá tốc độ",
                    checked = watchCustomization.showSpeedOnWatch,
                    onCheckedChange = { onUpdateCustomization(watchCustomization.copy(showSpeedOnWatch = it)) }
                )
                ToggleRow(
                    title = "Thời gian đến dự kiến (ETA)",
                    subtitle = "3 cột: Còn lại • Quãng đường • Dự kiến",
                    checked = watchCustomization.showEtaOnWatch,
                    onCheckedChange = { onUpdateCustomization(watchCustomization.copy(showEtaOnWatch = it)) }
                )
                ToggleRow(
                    title = "Cảnh báo Camera / Waze",
                    subtitle = "Dải đỏ phạt nguội, CSGT, kẹt xe, ngập nước",
                    checked = watchCustomization.showCameraAlertsOnWatch,
                    onCheckedChange = { onUpdateCustomization(watchCustomization.copy(showCameraAlertsOnWatch = it)) }
                )
                ToggleRow(
                    title = "Tiết kiệm pin (AMOLED đen)",
                    subtitle = "Tắt lưới đô thị nền khi chạy đêm",
                    checked = watchCustomization.batterySaverMode,
                    onCheckedChange = { onUpdateCustomization(watchCustomization.copy(batterySaverMode = it)) }
                )
                ToggleRow(
                    title = "Đưa cổ tay để xem dẫn đường",
                    subtitle = "Ưu tiên đánh thức thông báo khi sắp rẽ",
                    checked = watchCustomization.raiseWristForNav,
                    onCheckedChange = { onUpdateCustomization(watchCustomization.copy(raiseWristForNav = it)) }
                )
                ToggleRow(
                    title = "Báo người gọi Zalo / Messenger / Telegram",
                    subtitle = "Tùy chọn • Không ghi âm cuộc gọi",
                    checked = watchCustomization.callBridgeNotifications,
                    onCheckedChange = { onUpdateCustomization(watchCustomization.copy(callBridgeNotifications = it)) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }

    if (showFullscreen) {
        WatchMapFullscreenDialog(
            watchMapColorMode = watchMapColorMode,
            watchDisplayRotation = watchDisplayRotation,
            isNightAmoled = isNightAmoled,
            isStandby = isStandby,
            clockText = clockText,
            activeManeuver = activeManeuver,
            effectiveLimitKmh = effectiveLimitKmh,
            speedKmh = speedKmh,
            isOverspeed = speedKmh > effectiveLimitKmh && !isStandby,
            hazardBannerText = hazardBannerText,
            tripSummary = tripSummary,
            renderedWatchCard = renderedWatchCard,
            layer2PreviewBitmap = layer2PreviewBitmap,
            layer2PreviewPngBytes = layer2PreviewPngBytes,
            activeTransportLabel = activeTransportLabel,
            feedbackMessage = feedbackMessage,
            onDismiss = { showFullscreen = false },
            onSelectRotation = onSelectWatchRotation,
            onToggleTheme = onToggleTheme,
            onExportOrPushMap = onExportCompactBin
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    val palette = LocalCoolwalkPalette.current
    Text(
        text = text,
        color = palette.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) palette.chipSelectedBg else palette.streetPillBg,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, if (selected) palette.chipSelectedBg else palette.cardBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) palette.chipSelectedFg else palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 11.sp
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
