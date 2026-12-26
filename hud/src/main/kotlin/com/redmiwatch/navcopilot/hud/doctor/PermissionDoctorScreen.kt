package com.redmiwatch.navcopilot.hud.doctor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.coolwalkGutter)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header bar
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("← HUD", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PERMISSION DOCTOR", color = palette.etaAccentGreen, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${report.passedCount}/${report.totalApplicableCount} • ${report.readinessLevel.labelVi}",
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }
                OutlinedButton(onClick = onRefreshChecks, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("↻ Quét", color = Color.White, fontSize = 12.sp)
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

        // API 33+ Restricted settings helper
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

        // Quick actions
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onFireChromaTestCard,
                colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).heightIn(min = 56.dp)
            ) {
                Text("🔥 Bắn thẻ Gnavi Chroma", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(diagnosticJson)) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.heightIn(min = 56.dp)
            ) {
                Text("📋 Copy JSON", color = Color.White, fontSize = 12.sp)
            }
        }

        if (!statusToast.isNullOrBlank()) {
            Text(statusToast, color = palette.progressCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                                .heightIn(min = 48.dp)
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

                HorizontalDivider(color = palette.divider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Waze Mod Headless Lease (25s/10s)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Mặc định đọc thụ động. Chỉ giữ lease khi GMaps dẫn đường + đồng hồ nối.", color = palette.textSecondary, fontSize = 10.sp)
                    }
                    Switch(checked = wazeHeadlessLeaseEnabled, onCheckedChange = onToggleWazeHeadlessLease)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ưu tiên Waze khi cả 2 cùng dẫn đường", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Tắt = GMaps turn/ETA + Waze radar. Bật = Waze full turn-by-turn.", color = palette.textSecondary, fontSize = 10.sp)
                    }
                    Switch(checked = preferWazeWhenBothNavigating, onCheckedChange = onTogglePreferWazeBothNav)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Đồng hồ tốc độ thủ công khi chờ (GMaps thuần)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Hiện GPS km/h trên đồng hồ ngay cả khi không dẫn đường.", color = palette.textSecondary, fontSize = 10.sp)
                    }
                    Switch(checked = manualSpeedoWhenIdle, onCheckedChange = onToggleManualSpeedo)
                }
            }
        }

        // Checklist items
        report.items.forEach { item ->
            val statusColor = when (item.status) {
                CheckStatus.PASS -> Color(0xFF00E676)
                CheckStatus.WARN, CheckStatus.MANUAL_CONFIRM -> Color(0xFFFFD54F)
                CheckStatus.BLOCKED -> Color(0xFFFF5252)
                CheckStatus.NOT_APPLICABLE -> Color(0xFF90A4AE)
            }
            val statusEmoji = when (item.status) {
                CheckStatus.PASS -> "PASS"
                CheckStatus.WARN -> "WARN"
                CheckStatus.MANUAL_CONFIRM -> "XÁC NHẬN"
                CheckStatus.BLOCKED -> "CHẶN"
                CheckStatus.NOT_APPLICABLE -> "N/A"
            }

            Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.titleVi, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(statusColor.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(statusEmoji, color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    Text(item.whyNeededVi, color = palette.textSecondary, fontSize = 11.sp)
                    Text(item.detailText, color = Color(0xFFCFD8DC), fontSize = 11.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onItemPrimaryAction(item.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.streetPillBg),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(item.actionLabel, color = Color.White, fontSize = 12.sp)
                        }
                        item.secondaryActionLabel?.let { sec ->
                            OutlinedButton(
                                onClick = { onItemSecondaryAction(item.id) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(sec, color = palette.etaAccentGreen, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
