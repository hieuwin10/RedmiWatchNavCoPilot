package com.redmiwatch.navcopilot.lab.bench

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.contract.ScoLoopbackResult
import com.redmiwatch.navcopilot.core.contract.WristVoiceSessionState
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.lab.model.LabLogTag
import com.redmiwatch.navcopilot.lab.model.LabReplayUiState
import com.redmiwatch.navcopilot.lab.model.LabScenarioEvent
import com.redmiwatch.navcopilot.lab.simulator.BuiltInLabScenarios
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LabSectionFilter(val label: String) {
    ALL("Tất cả"),
    RASTER_GNSS("Bản đồ & GNSS"),
    REPLAY("Replay"),
    GLYPH("Ký tự"),
    VOICE("Âm thanh SCO"),
    LOG("Log")
}

@Composable
fun UsbBenchLabScreen(
    replayState: LabReplayUiState,
    isLabBypassEnabled: Boolean,
    watchColorMode: WatchMapColorMode,
    watchDisplayRotation: WatchDisplayRotation,
    fontProfile: WatchFontProfile,
    lastDispatchedCard: RenderedWatchTextCard?,
    lastLatencyMs: Long,
    onBack: () -> Unit,
    onToggleLabBypass: (Boolean) -> Unit,
    onSelectScenario: (String) -> Unit,
    onSetSpeedMultiplier: (Int) -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStepNext: () -> Unit,
    onReset: () -> Unit,
    onInjectEvent: (LabScenarioEvent) -> Unit,
    onFireQuickTestCard: () -> Unit,
    onFireGlyphCard: (Int) -> Unit,
    onSelectColorMode: (WatchMapColorMode) -> Unit,
    onCycleWatchRotation: () -> Unit,
    onUpdateFontProfile: (WatchFontProfile) -> Unit,
    onSetLogFilter: (LabLogTag?) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
    scoDeviceLabel: String = "Chưa phát hiện",
    wristVoiceState: WristVoiceSessionState = WristVoiceSessionState.Idle,
    micRmsDbfs: Float = -60f,
    lastScoLatencyMs: Long = 0L,
    lastLoopbackResult: ScoLoopbackResult? = null,
    onRunScoLoopbackTest: () -> Unit = {},
    onSimulateDoubleTapGemini: () -> Unit = {},
    onSimulatePrevRepeatNav: () -> Unit = {},
    onSimulateMagicCall999: () -> Unit = {},
    transportLabels: List<Pair<String, String>> = emptyList(),
    activeTransportId: String = "STOCK_MI_FITNESS_TEXT",
    lastLayer2Summary: String? = null,
    gnssTracksSummary: List<String> = emptyList(),
    gnssStatusMessage: String? = null,
    onSelectTransport: (String) -> Unit = {},
    onRenderLayer2AndExportBin: () -> Unit = {},
    onSyncHealthConnect: () -> Unit = {},
    onImportGpxFile: () -> Unit = {},
    layer2PreviewPngBytes: ByteArray? = null,
    onSelectWatchRotation: (WatchDisplayRotation) -> Unit = { onCycleWatchRotation() },
    isNightAmoled: Boolean = true,
    layer2PreviewBitmap: ImageBitmap? = null,
    layer2RawPreviewBitmap: ImageBitmap? = null
) {
    val clipboard = LocalClipboardManager.current
    val bg = if (isNightAmoled) Color(0xFF0A0D12) else Color(0xFFE7ECF2)
    val cardBg = if (isNightAmoled) Color(0xFF141923) else Color(0xF5FFFFFF)
    val pillBg = if (isNightAmoled) Color(0xFF212836) else Color(0xFFEFF3F8)
    val borderColor = if (isNightAmoled) Color(0xFF263042) else Color(0xFFCBD5E1)
    val textPrimary = if (isNightAmoled) Color.White else Color(0xFF0F172A)
    val textSecondary = if (isNightAmoled) Color(0xFF9AA4B2) else Color(0xFF475569)
    val consoleBg = if (isNightAmoled) Color.Black else Color(0xFF0F172A)
    val green = if (isNightAmoled) Color(0xFF00E676) else Color(0xFF0F7B3F)
    val blue = Color(0xFF1A73E8)
    val amber = if (isNightAmoled) Color(0xFFFFB300) else Color(0xFFD97706)

    var selectedFilter by remember { mutableStateOf(LabSectionFilter.ALL) }
    var showRawPanel by remember { mutableStateOf(false) }
    var fallbackTogglesExpanded by remember { mutableStateOf(false) }
    val filteredLogs = replayState.logFilterTag?.let { tag ->
        replayState.logs.filter { it.tag == tag }
    } ?: replayState.logs

    val preDecodedBitmap = if (showRawPanel) layer2RawPreviewBitmap else layer2PreviewBitmap
    val decodedRaster = remember(preDecodedBitmap, layer2PreviewPngBytes, watchDisplayRotation, showRawPanel) {
        if (preDecodedBitmap != null) {
            preDecodedBitmap
        } else {
            layer2PreviewPngBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
                runCatching {
                    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                    val result = if (!showRawPanel && watchDisplayRotation != WatchDisplayRotation.DEG_0) {
                        val matrix = Matrix().apply { postRotate(-watchDisplayRotation.degrees.toFloat()) }
                        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                            if (it !== raw) raw.recycle()
                        }
                    } else {
                        raw
                    }
                    result.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(20.dp))) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("← HUD", color = textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("USB BENCH & MAP LAB", color = green, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Độ trễ: ${lastLatencyMs}ms • 0 TTS giao thông", color = textSecondary, fontSize = 10.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("LAB", color = if (isLabBypassEnabled) amber else textSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Switch(checked = isLabBypassEnabled, onCheckedChange = onToggleLabBypass)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LabSectionFilter.entries.forEach { tab ->
                LabFilterChip(tab.label, selectedFilter == tab, pillBg, textPrimary) { selectedFilter = tab }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.RASTER_GNSS) {
            // Hero Watch Map Raster 410x502 / Gen2 .bin 3652 / Transport Drivers & Health Connect GNSS
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(20.dp))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. BẢN ĐỒ ĐỒNG HỒ 410×502 • .BIN 3652 • GNSS", color = Color(0xFF0284C7), fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    if (transportLabels.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            transportLabels.forEach { (id, label) ->
                                LabFilterChip(label, activeTransportId == id, pillBg, textPrimary) { onSelectTransport(id) }
                            }
                        }
                    }

                    Button(
                        onClick = onRenderLayer2AndExportBin,
                        colors = ButtonDefaults.buttonColors(containerColor = blue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text("Xuất 410×502 PNG + .bin (DeviceType 3652)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    lastLayer2Summary?.let { summary ->
                        Text(summary, color = green, fontSize = 10.5.sp, style = TextStyle(fontFamily = FontFamily.Monospace))
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatchDisplayRotation.entries.forEach { rot ->
                            val selected = watchDisplayRotation == rot
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) green else pillBg)
                                    .clickable { onSelectWatchRotation(rot) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${rot.degrees}°",
                                    color = if (selected) Color.Black else textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LabFilterChip("Xem upright (mắt đeo)", !showRawPanel, pillBg, textPrimary) { showRawPanel = false }
                        LabFilterChip("Xem thô 410×502 (.bin)", showRawPanel, pillBg, textPrimary) { showRawPanel = true }
                    }

                    if (decodedRaster != null) {
                        val isLand = !showRawPanel && watchDisplayRotation.isLandscapeWatch
                        val previewFrame: @Composable () -> Unit = {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = if (isLand) 292.dp else 224.dp)
                                    .fillMaxWidth(if (isLand) 0.90f else 0.72f)
                                    .aspectRatio(if (isLand) 502f / 410f else 410f / 502f)
                                    .clip(RoundedCornerShape(26.dp))
                                    .background(Color(0xFF272C36))
                                    .border(1.8.dp, Color(0xFF64748B), RoundedCornerShape(26.dp))
                                    .clickable { onCycleWatchRotation() }
                                    .padding(7.dp)
                            ) {
                                Image(
                                    bitmap = decodedRaster,
                                    contentDescription = "Rendered 410x502 PNG preview (${watchDisplayRotation.degrees}°)",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.Black)
                                )
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            when {
                                showRawPanel || watchDisplayRotation == WatchDisplayRotation.DEG_0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    previewFrame()
                                    Box(Modifier.padding(start = 1.dp).width(4.dp).height(36.dp).clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)).background(Color(0xFF64748B)))
                                }
                                watchDisplayRotation == WatchDisplayRotation.DEG_180 -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.padding(end = 1.dp).width(4.dp).height(36.dp).clip(RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp)).background(Color(0xFF64748B)))
                                    previewFrame()
                                }
                                watchDisplayRotation == WatchDisplayRotation.DEG_90 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.padding(bottom = 1.dp).width(36.dp).height(4.dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(Color(0xFF64748B)))
                                    previewFrame()
                                }
                                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    previewFrame()
                                    Box(Modifier.padding(top = 1.dp).width(36.dp).height(4.dp).clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)).background(Color(0xFF64748B)))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = borderColor)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LabInjectBtn("Sync Health Connect", Color(0xFF00695C), Color.White, Modifier.weight(1f), onSyncHealthConnect)
                        LabInjectBtn("Nhập file .GPX", Color(0xFF37474F), Color.White, Modifier.weight(1f), onImportGpxFile)
                    }
                    gnssStatusMessage?.let { msg ->
                        Text(msg, color = amber, fontSize = 10.5.sp)
                    }
                    if (gnssTracksSummary.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            gnssTracksSummary.take(6).forEach { line ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(consoleBg)
                                        .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Text(line, color = Color(0xFFCBD5E1), fontSize = 10.5.sp, style = TextStyle(fontFamily = FontFamily.Monospace))
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(pillBg).padding(10.dp)
                        ) {
                            Text(
                                "Chưa có lộ trình GNSS nào. Nhấn 'Sync Health Connect' hoặc chọn file .gpx 1.0/1.1.",
                                color = textSecondary,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.REPLAY) {
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(20.dp))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. ROUTE & SCENARIO PLAYER", color = blue, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BuiltInLabScenarios.all.forEach { sc ->
                            val selected = sc.id == replayState.selectedScenarioId
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) blue else pillBg)
                                    .clickable { onSelectScenario(sc.id) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(sc.titleVi, color = if (selected) Color.White else textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    val currentScenario = BuiltInLabScenarios.byId(replayState.selectedScenarioId)
                    Text(currentScenario.descriptionVi, color = textSecondary, fontSize = 11.sp)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = if (replayState.isPlaying) onPause else onPlay,
                            colors = ButtonDefaults.buttonColors(containerColor = if (replayState.isPlaying) amber else green),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (replayState.isPlaying) "Pause" else "Play", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = onStepNext, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Step", color = textPrimary)
                        }
                        OutlinedButton(onClick = onReset, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Reset", color = textPrimary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Bước ${replayState.currentStepIndex}/${replayState.totalSteps} • ${replayState.lastEventLabel}",
                            color = green,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(1, 3, 5).forEach { speed ->
                                val sel = replayState.speedMultiplier == speed
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (sel) amber else pillBg)
                                        .clickable { onSetSpeedMultiplier(speed) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("${speed}x", color = if (sel) Color.Black else textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(20.dp))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("3. BƠM SỰ KIỆN 1 CHẠM", color = amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LabInjectBtn("↱ 487m VVK", pillBg, textPrimary, Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.NavUpdate(0L, "↱ 487m Võ Văn Kiệt", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 487, startDistanceMeters = 500, streetName = "Võ Văn Kiệt", speedKmh = 29, remainingMinutes = 32, remainingDistanceKm = 15.0f, etaClock = "16:22", progressRatio = 0.35f))
                        }
                        LabInjectBtn("CSGT 300m", Color(0xFFB71C1C), Color.White, Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.HazardInject(0L, "CSGT 300m", HazardType.POLICE_TRAP, 300, "Võ Văn Kiệt"))
                        }
                        LabInjectBtn("Cam 50", Color(0xFFD84315), Color.White, Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.HazardInject(0L, "Cam phạt nguội 50", HazardType.RED_LIGHT_CAMERA, 250, "Võ Văn Kiệt", 50))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LabInjectBtn("68/50 km/h", Color(0xFFFF1744), Color.White, Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.NavUpdate(0L, "Quá tốc độ 68/50", maneuver = ManeuverType.STRAIGHT, distanceMeters = 300, startDistanceMeters = 500, streetName = "Võ Văn Kiệt", speedKmh = 68, remainingMinutes = 20, remainingDistanceKm = 9.0f, etaClock = "16:15", progressRatio = 0.5f))
                        }
                        LabInjectBtn("Free-Drive", Color(0xFF1B5E20), Color.White, Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.WazeAidlInject(0L, "Free-Drive Radar", source = NavSource.WAZE_MOD, navigating = false, speedKmh = 46, speedLimitKmh = 50, currentStreet = "Lê Lợi"))
                        }
                        LabInjectBtn("Đích 5s", pillBg, textPrimary, Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.ArriveDestination(0L, "Đã đến đích"))
                        }
                    }
                }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.GLYPH) {
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(20.dp))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("4. CHẾ ĐỘ HIỂN THỊ & KIỂM TRA KÝ TỰ", color = green, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            WatchMapColorMode.FULL_COLOR_RASTER_410X502 to "Bản đồ 410×502",
                            WatchMapColorMode.CHROMATIC_EMOJI_GNAVI to "Thông báo gọn"
                        ).forEach { (mode, label) ->
                            val selected = if (mode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
                                watchColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502
                            } else {
                                watchColorMode != WatchMapColorMode.FULL_COLOR_RASTER_410X502
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) blue else pillBg)
                                    .clickable { onSelectColorMode(mode) }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (selected) Color.White else textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    Button(
                        onClick = onFireQuickTestCard,
                        colors = ButtonDefaults.buttonColors(containerColor = blue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text("Bắn thẻ test gọn (487m + Waze)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Text("Bộ 5 thẻ kiểm tra ký tự □ tofu:", color = textSecondary, fontSize = 11.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { step ->
                            OutlinedButton(
                                onClick = { onFireGlyphCard(step) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Text("#$step", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(pillBg)
                            .clickable { fallbackTogglesExpanded = !fallbackTogglesExpanded }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hiệu chuẩn ký tự dự phòng (Fallback)", color = textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text(if (fallbackTogglesExpanded) "Thu gọn ▲" else "Mở ▼", color = textSecondary, fontSize = 10.5.sp)
                    }

                    AnimatedVisibility(visible = fallbackTogglesExpanded, enter = expandVertically(), exit = shrinkVertically()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LabGlyphToggleRow("Emoji cảnh báo & màu (🚨📸🚓🏁)", fontProfile.supportColorBlockEmojis, textPrimary) {
                                onUpdateFontProfile(fontProfile.copy(supportColorBlockEmojis = it))
                            }
                            LabGlyphToggleRow("Mũi tên rẽ & hướng (↱↰↗↖↩)", fontProfile.supportArrowEmojis, textPrimary) {
                                onUpdateFontProfile(fontProfile.copy(supportArrowEmojis = it))
                            }
                            LabGlyphToggleRow("Khung nét đậm (┏━┓┃)", fontProfile.supportHeavyBoxDrawing, textPrimary) {
                                onUpdateFontProfile(fontProfile.copy(supportHeavyBoxDrawing = it))
                            }
                            LabGlyphToggleRow("Bo góc & Braille pad (╭╮ ⠀)", fontProfile.supportRoundCorners && fontProfile.supportBrailleBlank, textPrimary) {
                                onUpdateFontProfile(fontProfile.copy(supportRoundCorners = it, supportBrailleBlank = it))
                            }
                            LabGlyphToggleRow("Thanh tiến độ khối (▓░█)", fontProfile.supportShadeBlocks, textPrimary) {
                                onUpdateFontProfile(fontProfile.copy(supportShadeBlocks = it))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Độ rộng dòng (vpx): ${fontProfile.maxLineVirtualPx}", color = textPrimary, fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf(280, 316, 348, 372).forEach { vpx ->
                                        val sel = fontProfile.maxLineVirtualPx == vpx
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (sel) green else pillBg)
                                                .clickable { onUpdateFontProfile(fontProfile.copy(maxLineVirtualPx = vpx)) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("$vpx", color = if (sel) Color.Black else textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    lastDispatchedCard?.let { card ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(consoleBg)
                                .border(1.dp, borderColor, RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Thẻ vừa bắn (${lastLatencyMs}ms):", color = green, fontSize = 10.sp)
                            Text(card.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            card.bodyLines.forEach { line ->
                                Text(line, color = Color(0xFFE2E8F0), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.VOICE) {
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(20.dp))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("5. KIỂM THỬ ÂM THANH & PHÍM ĐỒNG HỒ (BT HFP SCO)", color = green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("SCO Device: $scoDeviceLabel", color = textSecondary, fontSize = 11.sp)
                    val voiceLabel = when (wristVoiceState) {
                        WristVoiceSessionState.Idle -> "Trạng thái: Sẵn sàng"
                        is WristVoiceSessionState.ConnectingSco -> "Trạng thái: Đang nối HFP SCO..."
                        is WristVoiceSessionState.ListeningOnWatchMic -> "Trạng thái: Đang thu Mic (${"%.1f".format(wristVoiceState.rmsDbfs)} dBFS)"
                        WristVoiceSessionState.QueryingGemini -> "Trạng thái: Đang hỏi Gemini..."
                        is WristVoiceSessionState.SpeakingOnWatchSpeaker -> "Trạng thái: Đang đọc ra loa đồng hồ"
                        is WristVoiceSessionState.RunningScoLoopback -> "Loopback: ${wristVoiceState.phaseLabelVi} (${"%.1f".format(wristVoiceState.rmsDbfs)} dBFS)"
                        is WristVoiceSessionState.Error -> "Lỗi: ${wristVoiceState.messageVi}"
                    }
                    Text(voiceLabel, color = if (wristVoiceState is WristVoiceSessionState.Error) Color(0xFFDC2626) else amber, fontSize = 11.sp)

                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val normLevel = ((micRmsDbfs + 60f) / 60f).coerceIn(0f, 1f)
                        Canvas(
                            modifier = Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp))
                        ) {
                            drawRoundRect(consoleBg, cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()))
                            if (normLevel > 0.01f) {
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(listOf(Color(0xFF00E676), Color(0xFFFFB300), Color(0xFFFF1744))),
                                    size = Size(size.width * normLevel, size.height),
                                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                )
                            }
                            listOf(-40f, -20f, -6f).forEach { db ->
                                val x = ((db + 60f) / 60f) * size.width
                                drawLine(Color.White.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("-60 dB", color = textSecondary, fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                            Text("-40", color = textSecondary, fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                            Text("-20", color = textSecondary, fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                            Text("${"%.1f".format(micRmsDbfs)} dBFS • SCO ${lastScoLatencyMs}ms", color = textPrimary, fontSize = 9.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                        }
                    }

                    lastLoopbackResult?.let { res ->
                        Text(
                            "${if (res.success) "OK" else "WARN"} • ${res.detailVi} • Release: ${if (res.releasedCleanly) "OK" else "WAIT"}",
                            color = if (res.success) green else amber,
                            fontSize = 10.sp
                        )
                    }

                    Button(
                        onClick = onRunScoLoopbackTest,
                        colors = ButtonDefaults.buttonColors(containerColor = blue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Test Watch Mic/Speaker SCO Loop (3s)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LabInjectBtn("Double-Tap", pillBg, textPrimary, Modifier.weight(1f), onSimulateDoubleTapGemini)
                        LabInjectBtn("Refresh Card", pillBg, textPrimary, Modifier.weight(1f), onSimulatePrevRepeatNav)
                        LabInjectBtn("*999 Dry-Run", Color(0xFF4A148C), Color.White, Modifier.weight(1f), onSimulateMagicCall999)
                    }
                }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.LOG) {
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().border(1.dp, borderColor, RoundedCornerShape(20.dp))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("6. CONSOLE LOG (${filteredLogs.size})", color = Color(0xFF0284C7), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                val text = filteredLogs.joinToString("\n") { "${formatTime(it.timestampMs)} [${it.tag}] ${it.message}" }
                                clipboard.setText(AnnotatedString(text))
                            }, modifier = Modifier.heightIn(min = 38.dp)) {
                                Text("Copy", color = textPrimary, fontSize = 10.sp)
                            }
                            OutlinedButton(onClick = onClearLogs, modifier = Modifier.heightIn(min = 38.dp)) {
                                Text("Clear", color = textPrimary, fontSize = 10.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LabFilterChip("ALL", replayState.logFilterTag == null, pillBg, textPrimary) { onSetLogFilter(null) }
                        LabLogTag.entries.forEach { tag ->
                            LabFilterChip(tag.name, replayState.logFilterTag == tag, pillBg, textPrimary) { onSetLogFilter(tag) }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(consoleBg).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (filteredLogs.isEmpty()) {
                            Text("Chưa có log.", color = Color.Gray, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        } else {
                            filteredLogs.take(20).forEach { entry ->
                                Text(
                                    text = "${formatTime(entry.timestampMs)} ${entry.tag.name.padEnd(8)} ${entry.message}",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 10.sp,
                                    style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabInjectBtn(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun LabGlyphToggleRow(label: String, checked: Boolean, textPrimary: Color, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = textPrimary, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LabFilterChip(label: String, selected: Boolean, pillBg: Color, textPrimary: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF1A73E8) else pillBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) Color.White else textPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private fun formatTime(ms: Long): String =
    SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(ms))
