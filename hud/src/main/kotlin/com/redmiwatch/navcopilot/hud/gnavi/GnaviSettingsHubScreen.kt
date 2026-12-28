package com.redmiwatch.navcopilot.hud.gnavi

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.redmiwatch.navcopilot.core.model.GnaviIncidentReportType
import com.redmiwatch.navcopilot.hud.cockpit.CoolwalkOrientationDialog
import com.redmiwatch.navcopilot.hud.cockpit.HudDoctorIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudLabIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudRotateIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudThemeIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudWatchIcon
import com.redmiwatch.navcopilot.hud.cockpit.SpeedLimitPresetDialog
import com.redmiwatch.navcopilot.hud.model.HudThemeMode
import com.redmiwatch.navcopilot.hud.model.RideTrackUiItem
import com.redmiwatch.navcopilot.hud.orientation.OrientationMode
import com.redmiwatch.navcopilot.hud.orientation.OrientationUiState
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette

/** Clean G Navigation Settings hub aggregating Doctor, Lab, Theme, Orientation, Speed Limit, and GNSS history. */
@Composable
fun GnaviSettingsHubScreen(
    themeMode: HudThemeMode,
    orientationState: OrientationUiState,
    configuredSpeedLimitKmh: Int,
    doctorScoreBadge: String,
    doctorBlockedCount: Int,
    watchKbSummaryText: String,
    rideTracks: List<RideTrackUiItem>,
    onCycleThemeMode: () -> Unit,
    onSelectOrientationMode: (OrientationMode) -> Unit,
    onToggleForceSensor: (Boolean) -> Unit,
    onSetAutoLockSpeed: (Int) -> Unit,
    onSetSpeedLimitPreset: (Int) -> Unit,
    onOpenDoctor: () -> Unit,
    onOpenLab: () -> Unit,
    onOpenWatchCustomize: () -> Unit,
    onDeleteRideTrack: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    var showOrientationDialog by remember { mutableStateOf(false) }
    var showSpeedLimitDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.coolwalkGutter)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(
                text = "Cài đặt & Chẩn đoán",
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Không Accessibility • Không Overlay • Zero traffic TTS • Manual DI",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
        }

        SettingsActionCard(
            title = "Permission Doctor ($doctorScoreBadge)",
            subtitle = if (doctorBlockedCount > 0) "$doctorBlockedCount quyền bắt buộc chưa sẵn sàng" else "Tất cả quyền bắt buộc đã ổn định",
            badgeText = if (doctorBlockedCount > 0) "$doctorBlockedCount lỗi" else "OK",
            badgeColor = if (doctorBlockedCount > 0) palette.wazeHazardBg else palette.etaAccentGreen,
            icon = { HudDoctorIcon(tint = palette.routePolyline, modifier = Modifier.size(22.dp)) },
            onClick = onOpenDoctor
        )

        SettingsActionCard(
            title = "USB Bench Lab & Transport",
            subtitle = "5 transport adapter, kiểm thử SCO HFP *999, console log trực tiếp",
            badgeText = "Mở Lab",
            badgeColor = palette.routePolyline,
            icon = { HudLabIcon(tint = palette.routePolyline, modifier = Modifier.size(22.dp)) },
            onClick = onOpenLab
        )

        SettingsActionCard(
            title = "Tùy chỉnh Redmi Watch 5 Lite",
            subtitle = "410×502 • Nén KB hiện tại: $watchKbSummaryText",
            badgeText = "RW5L",
            badgeColor = palette.etaAccentGreen,
            icon = { HudWatchIcon(tint = palette.etaAccentGreen, modifier = Modifier.size(22.dp)) },
            onClick = onOpenWatchCustomize
        )

        // Quick Preferences Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.overlayCardBg,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                    .clickable { onCycleThemeMode() }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudThemeIcon(mode = themeMode, tint = palette.routePolyline, modifier = Modifier.size(22.dp))
                    Text("Giao diện", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        when (themeMode) {
                            HudThemeMode.AUTO -> "Tự động"
                            HudThemeMode.DAY -> "Sáng (Day)"
                            HudThemeMode.NIGHT -> "Tối (AMOLED)"
                        },
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.overlayCardBg,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                    .clickable { showOrientationDialog = true }
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HudRotateIcon(tint = palette.routePolyline, modifier = Modifier.size(22.dp))
                    Text("Xoay máy 4 chiều", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(orientationState.selectedMode.shortLabel, color = palette.textSecondary, fontSize = 12.sp)
                }
            }
        }

        // VN Speed Limit Preset
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = palette.overlayCardBg,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                .clickable { showSpeedLimitDialog = true }
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(4.dp, palette.speedLimitRing, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$configuredSpeedLimitKmh",
                        color = Color.Black,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Giới hạn tốc độ mặc định (VN)", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Chạm để đổi mức 40 – 120 km/h khi chưa có Waze", color = palette.textSecondary, fontSize = 12.sp)
                }
            }
        }

        // GNSS / GPX History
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
                Text(
                    text = "Lịch sử hành trình GNSS / .GPX (${rideTracks.size})",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (rideTracks.isEmpty()) {
                    Text(
                        text = "Chưa có buổi tập nào. Đồng bộ Health Connect hoặc nhập file .gpx trong USB Bench Lab.",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    rideTracks.take(6).forEach { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.streetPillBg)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${"%.2f".format(track.totalDistanceMeters / 1000f)} km • max ${"%.0f".format(track.maxSpeedKmh)} km/h • ${track.pointCount} điểm",
                                    color = palette.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = "Xóa",
                                color = palette.wazeHazardBg,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onDeleteRideTrack(track.id) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }

    if (showOrientationDialog) {
        CoolwalkOrientationDialog(
            state = orientationState,
            onDismiss = { showOrientationDialog = false },
            onSelectMode = { mode ->
                onSelectOrientationMode(mode)
                showOrientationDialog = false
            },
            onToggleForceSensor = onToggleForceSensor,
            onSetAutoLockSpeed = onSetAutoLockSpeed
        )
    }
    if (showSpeedLimitDialog) {
        SpeedLimitPresetDialog(
            currentLimit = configuredSpeedLimitKmh,
            onDismiss = { showSpeedLimitDialog = false },
            onSelect = { limit ->
                onSetSpeedLimitPreset(limit)
                showSpeedLimitDialog = false
            }
        )
    }
}

@Composable
private fun SettingsActionCard(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = palette.overlayCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.streetPillBg),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = palette.textSecondary, fontSize = 12.sp)
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = badgeColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = badgeText,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/** Glove-friendly 1-tap incident report dialog pushing live alerts onto Phone + Watch 410×502 map. */
@Composable
fun GnaviIncidentReportDialog(
    onDismiss: () -> Unit,
    onReport: (GnaviIncidentReportType) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.overlayCardBg,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Báo sự cố trên tuyến",
                    color = palette.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "Cảnh báo sẽ ghim ngay lên bản đồ điện thoại & Redmi Watch 5 Lite.",
                    color = palette.textSecondary,
                    fontSize = 12.sp
                )
                GnaviIncidentReportType.entries.forEach { incident ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.streetPillBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                onReport(incident)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(incident.emoji, fontSize = 20.sp)
                            Text(
                                text = incident.labelVi,
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Hủy", color = palette.textPrimary)
                }
            }
        }
    }
}
