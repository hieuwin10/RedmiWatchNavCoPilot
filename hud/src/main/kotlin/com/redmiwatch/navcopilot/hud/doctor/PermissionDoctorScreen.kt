package com.redmiwatch.navcopilot.hud.doctor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.model.RadarSourcePreference
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette
import kotlinx.coroutines.delay

@Composable
fun PermissionDoctorScreen(
    report: DoctorReport,
    diagnosticJson: String,
    radarPreference: RadarSourcePreference,
    wazeHeadlessLeaseEnabled: Boolean,
    preferWazeWhenBothNavigating: Boolean,
    manualSpeedoWhenIdle: Boolean,
    statusToast: String?,
    onBack: () -> Unit,
    onRefreshChecks: () -> Unit,
    onFireChromaTestCard: () -> Unit,
    onItemPrimaryAction: (String) -> Unit,
    onItemSecondaryAction: (String) -> Unit,
    onSelectRadarPreference: (RadarSourcePreference) -> Unit,
    onToggleWazeHeadlessLease: (Boolean) -> Unit,
    onTogglePreferWazeBothNav: (Boolean) -> Unit,
    onToggleManualSpeedo: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    detectedWazePackages: List<String> = emptyList()
) {
    val palette = LocalCoolwalkPalette.current
    val clipboard = LocalClipboardManager.current
    var localCopiedToast by remember { mutableStateOf<String?>(null) }
    var pendingDisclosureItemId by remember { mutableStateOf<String?>(null) }

    val handlePrimaryAction: (String) -> Unit = { itemId ->
        if (itemId == PermissionDoctorEngine.CHECK_NLS || itemId == PermissionDoctorEngine.CHECK_CALL_REDIRECT) {
            pendingDisclosureItemId = itemId
        } else {
            onItemPrimaryAction(itemId)
        }
    }

    LaunchedEffect(localCopiedToast) {
        if (localCopiedToast != null) {
            delay(3_000L)
            localCopiedToast = null
        }
    }

    val progressRatio = if (report.totalApplicableCount > 0) {
        (report.passedCount.toFloat() / report.totalApplicableCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val readinessColor = when (report.readinessLevel) {
        DoctorReport.ReadinessLevel.READY_ROAD -> palette.etaAccentGreen
        DoctorReport.ReadinessLevel.READY_LAB -> Color(0xFFFFB300)
        DoctorReport.ReadinessLevel.BLOCKED -> palette.speedBubbleOverspeed
    }
    val mandatoryItems = report.items.filter { it.mandatory }
    val optionalItems = report.items.filter { !it.mandatory }
    val effectiveToast = localCopiedToast ?: statusToast

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.coolwalkGutter)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val useTwoColumns = maxWidth >= 700.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = palette.overlayCardBg,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("← HUD", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("PERMISSION DOCTOR", color = readinessColor, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                "${report.passedCount}/${report.totalApplicableCount} • ${report.readinessLevel.labelVi}",
                                color = palette.textPrimary,
                                fontSize = 11.5.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        OutlinedButton(onClick = onRefreshChecks, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Quét lại", color = palette.textPrimary, fontSize = 12.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.divider)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressRatio.coerceAtLeast(0.03f))
                                .fillMaxHeight()
                                .background(Brush.horizontalGradient(listOf(readinessColor, palette.progressCyan)))
                        )
                    }
                }
            }

            Surface(
                color = if (palette.isDark) Color(0xFF0E2A1E) else Color(0xFFE6F4EA),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, palette.etaAccentGreen.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            ) {
                Text(
                    text = "An toàn App Ngân hàng / VNeID: 0 AccessibilityService • 0 SYSTEM_ALERT_WINDOW • 0 TTS giao thông",
                    color = if (palette.isDark) Color(0xFF69F0AE) else Color(0xFF0E6245),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(10.dp)
                )
            }

            if (report.showRestrictedSettingsGuide) {
                Surface(
                    color = if (palette.isDark) Color(0xFF3E2723) else Color(0xFFFFF3E0),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Gỡ 'Cài đặt bị hạn chế' cho APK cài qua USB (API 33+):",
                            color = if (palette.isDark) Color(0xFFFFD54F) else Color(0xFF9A3412),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("1. Bấm 'App Info' ở mục Cầu nối thông báo", color = palette.textPrimary, fontSize = 11.sp)
                        Text("2. Bấm dấu ⋮ góc trên phải → 'Cho phép cài đặt bị hạn chế'", color = palette.textPrimary, fontSize = 11.sp)
                        Text("3. Quay lại bật 'RedmiWatch Nav Bridge'", color = palette.textPrimary, fontSize = 11.sp)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onFireChromaTestCard,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                ) {
                    Text("Bắn thẻ test gọn sang đồng hồ", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(diagnosticJson))
                        localCopiedToast = "Đã sao chép JSON chẩn đoán vào clipboard"
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.heightIn(min = 52.dp)
                ) {
                    Text("Copy JSON", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (!effectiveToast.isNullOrBlank()) {
                Surface(
                    color = if (palette.isDark) Color(0xFF102A43) else Color(0xFFE0F2FE),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        effectiveToast,
                        color = if (palette.isDark) palette.progressCyan else Color(0xFF0369A1),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Surface(
                color = palette.overlayCardBg,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("NGUỒN RADAR & KỊCH BẢN (WAZE MOD / WYN)", color = palette.accentMoto, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RadarSourcePreference.entries.forEach { pref ->
                            val selected = radarPreference == pref
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) palette.routePolyline else palette.streetPillBg)
                                    .clickable { onSelectRadarPreference(pref) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (pref) {
                                        RadarSourcePreference.AUTO -> "Auto"
                                        RadarSourcePreference.WAZE_MOD -> "Waze Mod"
                                        RadarSourcePreference.WYN -> "WYN"
                                    },
                                    color = if (selected) Color.White else palette.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (detectedWazePackages.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            detectedWazePackages.forEach { pkg ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.streetPillBg)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(pkg, color = palette.routePolyline, fontSize = 10.5.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.divider)

                    DoctorToggleRow(
                        title = "Waze Mod Headless Lease (25s/10s)",
                        subtitle = "Mặc định đọc thụ động. Chỉ giữ lease khi GMaps dẫn đường + đồng hồ nối.",
                        checked = wazeHeadlessLeaseEnabled,
                        onCheckedChange = onToggleWazeHeadlessLease
                    )
                    DoctorToggleRow(
                        title = "Ưu tiên Waze khi cả 2 cùng dẫn đường",
                        subtitle = "Tắt = GMaps turn/ETA + Waze radar. Bật = Waze full turn-by-turn.",
                        checked = preferWazeWhenBothNavigating,
                        onCheckedChange = onTogglePreferWazeBothNav
                    )
                    DoctorToggleRow(
                        title = "Đồng hồ tốc độ thủ công khi chờ (GMaps thuần)",
                        subtitle = "Hiện GPS km/h trên đồng hồ ngay cả khi không dẫn đường.",
                        checked = manualSpeedoWhenIdle,
                        onCheckedChange = onToggleManualSpeedo
                    )
                }
            }

            if (mandatoryItems.isNotEmpty()) {
                Text(
                    "1. QUYỀN BẮT BUỘC ĐI ĐƯỜNG (${mandatoryItems.count { it.status == CheckStatus.PASS }}/${mandatoryItems.size})",
                    color = palette.etaAccentGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                DoctorCheckGrid(mandatoryItems, useTwoColumns, handlePrimaryAction, onItemSecondaryAction)
            }

            if (optionalItems.isNotEmpty()) {
                Text(
                    "2. TÙY CHỌN NÂNG CAO (WAZE API • *999 • HEALTH CONNECT)",
                    color = palette.progressCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                DoctorCheckGrid(optionalItems, useTwoColumns, handlePrimaryAction, onItemSecondaryAction)
            }
        }
    }

    pendingDisclosureItemId?.let { targetId ->
        val isNls = targetId == PermissionDoctorEngine.CHECK_NLS
        AlertDialog(
            onDismissRequest = { pendingDisclosureItemId = null },
            containerColor = palette.overlayCardBg,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            title = {
                Text(
                    text = if (isNls) {
                        "Thông báo minh bạch: Quyền đọc thông báo"
                    } else {
                        "Thông báo minh bạch: Chuyển hướng cuộc gọi (*999)"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Text(
                    text = if (isNls) {
                        "RedmiWatch Nav CoPilot cần quyền Notification Listener để đọc chỉ dẫn rẽ từ Google Maps và cảnh báo tốc độ/camera phạt nguội từ Waze/Waze Mod nhằm đồng bộ lên Redmi Watch 5 Lite.\n\nMọi dữ liệu chỉ được xử lý 100% cục bộ trên thiết bị của bạn, không tải lên máy chủ bên ngoài và không chia sẻ cho bên thứ ba."
                    } else {
                        "RedmiWatch Nav CoPilot cần vai trò CallRedirectionService để nhận diện cuộc gọi ảo *999/0000 từ đồng hồ, hủy ngay lập tức (0đ cước) và mở trợ lý giọng nói Gemini qua Bluetooth HFP.\n\nỨng dụng không ghi âm, không đọc danh bạ ngoài số kích hoạt và không gửi dữ liệu cuộc gọi ra ngoài thiết bị."
                    },
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDisclosureItemId = null
                        onItemPrimaryAction(targetId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline)
                ) {
                    Text("Đồng ý & Tiếp tục", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDisclosureItemId = null }) {
                    Text("Hủy", color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun DoctorCheckGrid(
    items: List<DoctorCheckItem>,
    useTwoColumns: Boolean,
    onItemPrimaryAction: (String) -> Unit,
    onItemSecondaryAction: (String) -> Unit
) {
    if (!useTwoColumns) {
        items.forEach { item ->
            DoctorCheckCard(item, onItemPrimaryAction, onItemSecondaryAction)
        }
    } else {
        items.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { item ->
                    Box(modifier = Modifier.weight(1f)) {
                        DoctorCheckCard(item, onItemPrimaryAction, onItemSecondaryAction)
                    }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DoctorToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = palette.textSecondary, fontSize = 10.5.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun DoctorCheckCard(
    item: DoctorCheckItem,
    onItemPrimaryAction: (String) -> Unit,
    onItemSecondaryAction: (String) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    val statusColor = when (item.status) {
        CheckStatus.PASS -> palette.etaAccentGreen
        CheckStatus.WARN, CheckStatus.MANUAL_CONFIRM -> Color(0xFFD97706)
        CheckStatus.BLOCKED -> palette.speedBubbleOverspeed
        CheckStatus.NOT_APPLICABLE -> Color(0xFF64748B)
    }
    val statusLabel = when (item.status) {
        CheckStatus.PASS -> "PASS"
        CheckStatus.WARN -> "WARN"
        CheckStatus.MANUAL_CONFIRM -> "XÁC NHẬN"
        CheckStatus.BLOCKED -> "CHẶN"
        CheckStatus.NOT_APPLICABLE -> "N/A"
    }

    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(statusColor)
            )
            Column(
                modifier = Modifier.weight(1f).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        item.titleVi,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(statusColor.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(statusLabel, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(item.whyNeededVi, color = palette.textSecondary, fontSize = 11.sp)
                Text(item.detailText, color = palette.textPrimary, fontSize = 11.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onItemPrimaryAction(item.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.streetPillBg),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(item.actionLabel, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    item.secondaryActionLabel?.let { sec ->
                        OutlinedButton(
                            onClick = { onItemSecondaryAction(item.id) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(sec, color = palette.etaAccentGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
