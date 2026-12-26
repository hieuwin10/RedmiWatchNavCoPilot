package com.redmiwatch.navcopilot.hud.doctor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    val progressRatio = if (report.totalApplicableCount > 0) {
        (report.passedCount.toFloat() / report.totalApplicableCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val readinessColor = when (report.readinessLevel) {
        DoctorReport.ReadinessLevel.READY_ROAD -> Color(0xFF00E676)
        DoctorReport.ReadinessLevel.READY_LAB -> Color(0xFFFFD54F)
        DoctorReport.ReadinessLevel.BLOCKED -> Color(0xFFFF5252)
    }
    val mandatoryItems = report.items.filter { it.mandatory }
    val optionalItems = report.items.filter { !it.mandatory }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.coolwalkGutter)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header bar with visual readiness progress
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 46.dp)) {
                        Text("← HUD", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("PERMISSION DOCTOR", color = readinessColor, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            "${report.passedCount}/${report.totalApplicableCount} • ${report.readinessLevel.labelVi}",
                            color = Color.White,
                            fontSize = 11.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    OutlinedButton(onClick = onRefreshChecks, modifier = Modifier.heightIn(min = 46.dp)) {
                        Text("↻ Quét", color = Color.White, fontSize = 12.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF232934))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressRatio.coerceAtLeast(0.03f))
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(readinessColor, palette.progressCyan)
                                )
                            )
                    )
                }
            }
        }

        // Security pledge banner
        Surface(color = Color(0xFF0E2A1E), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "🛡️ An toàn App Ngân hàng / VNeID: 0 AccessibilityService • 0 SYSTEM_ALERT_WINDOW • 0 TTS giao thông",
                color = Color(0xFF69F0AE),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(10.dp)
            )
        }

        if (report.showRestrictedSettingsGuide) {
            Surface(color = Color(0xFF3E2723), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Gỡ 'Cài đặt bị hạn chế' cho APK cài qua USB (API 33+):", color = Color(0xFFFFD54F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("1. Bấm 'App Info' ở mục Cầu nối thông báo", color = Color.White, fontSize = 11.sp)
                    Text("2. Bấm dấu ⋮ góc trên phải → 'Cho phép cài đặt bị hạn chế'", color = Color.White, fontSize = 11.sp)
                    Text("3. Quay lại bật 'RedmiWatch Nav Bridge'", color = Color.White, fontSize = 11.sp)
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
                Text("🔔 Bắn thẻ test gọn sang đồng hồ", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(diagnosticJson)) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 52.dp)
            ) {
                Text("📋 Copy JSON", color = Color.White, fontSize = 12.sp)
            }
        }

        if (!statusToast.isNullOrBlank()) {
            Surface(color = Color(0xFF102A43), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(statusToast, color = palette.progressCyan, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(10.dp))
            }
        }

        // Radar source & Scenario configuration card
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NGUỒN RADAR & KỊCH BẢN (WAZE MOD / WYN)", color = palette.accentMoto, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RadarSourcePreference.entries.forEach { pref ->
                        val selected = radarPreference == pref
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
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
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (detectedWazePackages.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        detectedWazePackages.forEach { pkg ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1E293B))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("📦 $pkg", color = Color(0xFF93C5FD), fontSize = 10.sp, maxLines = 1)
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
            mandatoryItems.forEach { item ->
                DoctorCheckCard(item, onItemPrimaryAction, onItemSecondaryAction)
            }
        }

        if (optionalItems.isNotEmpty()) {
            Text(
                "2. TÙY CHỌN NÂNG CAO (WAZE API • *999 • HEALTH CONNECT)",
                color = palette.progressCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
            optionalItems.forEach { item ->
                DoctorCheckCard(item, onItemPrimaryAction, onItemSecondaryAction)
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
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = palette.textSecondary, fontSize = 10.sp)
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
        CheckStatus.PASS -> Color(0xFF00E676)
        CheckStatus.WARN, CheckStatus.MANUAL_CONFIRM -> Color(0xFFFFD54F)
        CheckStatus.BLOCKED -> Color(0xFFFF5252)
        CheckStatus.NOT_APPLICABLE -> Color(0xFF90A4AE)
    }
    val statusLabel = when (item.status) {
        CheckStatus.PASS -> "PASS"
        CheckStatus.WARN -> "WARN"
        CheckStatus.MANUAL_CONFIRM -> "XÁC NHẬN"
        CheckStatus.BLOCKED -> "CHẶN"
        CheckStatus.NOT_APPLICABLE -> "N/A"
    }

    Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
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
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(statusColor.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(statusLabel, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                Text(item.whyNeededVi, color = palette.textSecondary, fontSize = 11.sp)
                Text(item.detailText, color = Color(0xFFCFD8DC), fontSize = 11.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onItemPrimaryAction(item.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.streetPillBg),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 46.dp)
                    ) {
                        Text(item.actionLabel, color = Color.White, fontSize = 12.sp)
                    }
                    item.secondaryActionLabel?.let { sec ->
                        OutlinedButton(
                            onClick = { onItemSecondaryAction(item.id) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 46.dp)
                        ) {
                            Text(sec, color = palette.etaAccentGreen, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
