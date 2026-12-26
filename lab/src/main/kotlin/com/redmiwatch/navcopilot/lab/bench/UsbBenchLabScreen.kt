package com.redmiwatch.navcopilot.lab.bench

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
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
    REPLAY("▶ Replay"),
    GLYPH("🎨 Glyph"),
    VOICE("🎙️ Voice"),
    RASTER_GNSS("🖼️ Raster & GNSS"),
    LOG("📜 Log")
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
    onSelectWatchRotation: (WatchDisplayRotation) -> Unit = { onCycleWatchRotation() }
) {
    val clipboard = LocalClipboardManager.current
    val bg = Color(0xFF0A0D12)
    val cardBg = Color(0xFF161B22)
    val pillBg = Color(0xFF232934)
    val green = Color(0xFF00E676)
    val blue = Color(0xFF1A73E8)
    val amber = Color(0xFFFFB300)

    var selectedFilter by remember { mutableStateOf(LabSectionFilter.ALL) }
    var showRawPanel by remember { mutableStateOf(false) }
    val filteredLogs = replayState.logFilterTag?.let { tag ->
        replayState.logs.filter { it.tag == tag }
    } ?: replayState.logs

    val decodedRaster = remember(layer2PreviewPngBytes, watchDisplayRotation, showRawPanel) {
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
        Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 46.dp)) {
                    Text("← HUD", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("USB BENCH & GLYPH LAB", color = green, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Latency: ${lastLatencyMs}ms • 0 TTS giao thông", color = Color(0xFF9AA4B2), fontSize = 10.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("LAB", color = if (isLabBypassEnabled) amber else Color.Gray, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Switch(checked = isLabBypassEnabled, onCheckedChange = onToggleLabBypass)
                }
            }
        }

        // Quick section filter strip for compact phone navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LabSectionFilter.entries.forEach { tab ->
                FilterChip(tab.label, selectedFilter == tab) { selectedFilter = tab }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.REPLAY) {
            // 1. Route & Cross-App Scenario Player
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("1. ROUTE & SCENARIO PLAYER", color = blue, fontSize = 12.sp, fontWeight = FontWeight.Bold)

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
                                Text(sc.titleVi, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    val currentScenario = BuiltInLabScenarios.byId(replayState.selectedScenarioId)
                    Text(currentScenario.descriptionVi, color = Color(0xFFB8C0CC), fontSize = 11.sp)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = if (replayState.isPlaying) onPause else onPlay,
                            colors = ButtonDefaults.buttonColors(containerColor = if (replayState.isPlaying) amber else green),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text(if (replayState.isPlaying) "⏸ Pause" else "▶ Play", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = onStepNext, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("⏭ Step", color = Color.White)
                        }
                        OutlinedButton(onClick = onReset, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("↻ Reset", color = Color.White)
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
                                    Text("${speed}x", color = if (sel) Color.Black else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 2. 1-Tap Event Injector
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("2. BƠM SỰ KIỆN 1 CHẠM", color = amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InjectBtn("↱ 487m VVK", pillBg, Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.NavUpdate(0L, "↱ 487m Võ Văn Kiệt", maneuver = ManeuverType.TURN_RIGHT, distanceMeters = 487, startDistanceMeters = 500, streetName = "Võ Văn Kiệt", speedKmh = 29, remainingMinutes = 32, remainingDistanceKm = 15.0f, etaClock = "16:22", progressRatio = 0.35f))
                        }
                        InjectBtn("🚓 CSGT 300m", Color(0xFFB71C1C), Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.HazardInject(0L, "CSGT 300m", HazardType.POLICE_TRAP, 300, "Võ Văn Kiệt"))
                        }
                        InjectBtn("📸 Cam 50", Color(0xFFD84315), Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.HazardInject(0L, "Cam phạt nguội 50", HazardType.RED_LIGHT_CAMERA, 250, "Võ Văn Kiệt", 50))
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InjectBtn("⚡ 68/50", Color(0xFFFF1744), Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.NavUpdate(0L, "Quá tốc độ 68/50", maneuver = ManeuverType.STRAIGHT, distanceMeters = 300, startDistanceMeters = 500, streetName = "Võ Văn Kiệt", speedKmh = 68, remainingMinutes = 20, remainingDistanceKm = 9.0f, etaClock = "16:15", progressRatio = 0.5f))
                        }
                        InjectBtn("🟢 Free-Drive", Color(0xFF1B5E20), Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.WazeAidlInject(0L, "Free-Drive Radar", source = NavSource.WAZE_MOD, navigating = false, speedKmh = 46, speedLimitKmh = 50, currentStreet = "Lê Lợi"))
                        }
                        InjectBtn("🏁 Đích 5s", pillBg, Modifier.weight(1f)) {
                            onInjectEvent(LabScenarioEvent.ArriveDestination(0L, "Đã đến đích"))
                        }
                    }
                }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.GLYPH) {
            // 3. Watch Color Mode & Glyph Fallback Calibrator
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("3. WATCH GLYPH & COLOR CALIBRATOR", color = green, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            WatchMapColorMode.FULL_COLOR_RASTER_410X502 to "🗺️ Bản đồ 410×502",
                            WatchMapColorMode.CHROMATIC_EMOJI_GNAVI to "🔔 Thông báo gọn"
                        ).forEach { (mode, label) ->
                            val selected = if (mode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
                                watchColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502
                            } else {
                                watchColorMode != WatchMapColorMode.FULL_COLOR_RASTER_410X502
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) blue else pillBg)
                                    .clickable { onSelectColorMode(mode) }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatchDisplayRotation.entries.forEach { rot ->
                            val selected = watchDisplayRotation == rot
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) green else pillBg)
                                    .clickable { onSelectWatchRotation(rot) }
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "⌚ ${rot.degrees}°",
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onFireQuickTestCard,
                        colors = ButtonDefaults.buttonColors(containerColor = blue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text("🔥 Fire Watch Test Card (Gnavi 487m + Waze)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Text("Gửi bộ 5 thẻ kiểm tra ký tự □ tofu:", color = Color(0xFFB8C0CC), fontSize = 11.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..5).forEach { step ->
                            OutlinedButton(
                                onClick = { onFireGlyphCard(step) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Text("#$step", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFF2B313C))

                    GlyphToggleRow("Khối màu Gnavi (🟦🟨🟥🔵⭕)", fontProfile.supportColorBlockEmojis) {
                        onUpdateFontProfile(fontProfile.copy(supportColorBlockEmojis = it))
                    }
                    GlyphToggleRow("Mũi tên Emoji (⬅️⬆️➡️↗️)", fontProfile.supportArrowEmojis) {
                        onUpdateFontProfile(fontProfile.copy(supportArrowEmojis = it))
                    }
                    GlyphToggleRow("Khung nét đậm (┏━┓┃)", fontProfile.supportHeavyBoxDrawing) {
                        onUpdateFontProfile(fontProfile.copy(supportHeavyBoxDrawing = it))
                    }
                    GlyphToggleRow("Bo góc & Braille pad (╭╮ ⠀)", fontProfile.supportRoundCorners && fontProfile.supportBrailleBlank) {
                        onUpdateFontProfile(fontProfile.copy(supportRoundCorners = it, supportBrailleBlank = it))
                    }
                    GlyphToggleRow("Thanh tiến độ khối (▓░█)", fontProfile.supportShadeBlocks) {
                        onUpdateFontProfile(fontProfile.copy(supportShadeBlocks = it))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Độ rộng dòng (max vpx): ${fontProfile.maxLineVirtualPx}", color = Color.White, fontSize = 11.sp)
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
                                    Text("$vpx", color = if (sel) Color.Black else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    lastDispatchedCard?.let { card ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black)
                                .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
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
            // 4. BT HFP SCO Audio Loopback & Wrist Triggers (M5)
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("4. KIỂM THỬ ÂM THANH & PHÍM ĐỒNG HỒ (BT HFP SCO)", color = green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("SCO Device: $scoDeviceLabel", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                    val voiceLabel = when (wristVoiceState) {
                        WristVoiceSessionState.Idle -> "Trạng thái: Sẵn sàng"
                        is WristVoiceSessionState.ConnectingSco -> "Trạng thái: Đang nối HFP SCO..."
                        is WristVoiceSessionState.ListeningOnWatchMic -> "Trạng thái: Đang thu Mic (${"%.1f".format(wristVoiceState.rmsDbfs)} dBFS)"
                        WristVoiceSessionState.QueryingGemini -> "Trạng thái: Đang hỏi Gemini..."
                        is WristVoiceSessionState.SpeakingOnWatchSpeaker -> "Trạng thái: Đang đọc ra loa đồng hồ"
                        is WristVoiceSessionState.RunningScoLoopback -> "Loopback: ${wristVoiceState.phaseLabelVi} (${"%.1f".format(wristVoiceState.rmsDbfs)} dBFS)"
                        is WristVoiceSessionState.Error -> "Lỗi: ${wristVoiceState.messageVi}"
                    }
                    Text(voiceLabel, color = if (wristVoiceState is WristVoiceSessionState.Error) Color(0xFFFF5252) else amber, fontSize = 11.sp)

                    // Smooth Canvas dBFS level meter with -40 / -20 / -6 ticks
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        val normLevel = ((micRmsDbfs + 60f) / 60f).coerceIn(0f, 1f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                        ) {
                            drawRoundRect(Color(0xFF0B0F17), cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()))
                            if (normLevel > 0.01f) {
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(
                                        listOf(Color(0xFF00E676), Color(0xFFFFB300), Color(0xFFFF1744))
                                    ),
                                    size = Size(size.width * normLevel, size.height),
                                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                )
                            }
                            listOf(-40f, -20f, -6f).forEach { db ->
                                val x = ((db + 60f) / 60f) * size.width
                                drawLine(
                                    color = Color.White.copy(alpha = 0.45f),
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = 2f
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("-60 dB", color = Color(0xFF64748B), fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                            Text("-40", color = Color(0xFF64748B), fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                            Text("-20", color = Color(0xFF64748B), fontSize = 9.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                            Text(
                                "${"%.1f".format(micRmsDbfs)} dBFS • SCO ${lastScoLatencyMs}ms",
                                color = Color(0xFFCBD5E1),
                                fontSize = 9.5.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }

                    lastLoopbackResult?.let { res ->
                        Text(
                            "${if (res.success) "✅" else "⚠️"} ${res.detailVi} • Release: ${if (res.releasedCleanly) "OK" else "WAIT"}",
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
                        Text("🎙️🔊 Test Watch Mic/Speaker SCO Loop (3s)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        InjectBtn("⏭️ Double-Tap", pillBg, Modifier.weight(1f), onSimulateDoubleTapGemini)
                        InjectBtn("⏮️ Refresh Card", pillBg, Modifier.weight(1f), onSimulatePrevRepeatNav)
                        InjectBtn("📞 *999 Dry-Run", Color(0xFF4A148C), Modifier.weight(1f), onSimulateMagicCall999)
                    }
                }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.RASTER_GNSS) {
            // 5. Layer 2 Raster 410x502 / Gen2 .bin 3652 / Transport Drivers & Health Connect GNSS (M6)
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("5. LAYER 2 RASTER (410×502) • .BIN 3652 • GNSS / .GPX", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    if (transportLabels.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            transportLabels.forEach { (id, label) ->
                                FilterChip(label, activeTransportId == id) { onSelectTransport(id) }
                            }
                        }
                    }

                    Button(
                        onClick = onRenderLayer2AndExportBin,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D47A1)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("🖼️ Xuất 410×502 PNG + .bin (DeviceType 3652)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    lastLayer2Summary?.let { summary ->
                        Text(summary, color = green, fontSize = 10.sp, style = TextStyle(fontFamily = FontFamily.Monospace))
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatchDisplayRotation.entries.forEach { rot ->
                            val selected = watchDisplayRotation == rot
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) green else pillBg)
                                    .clickable { onSelectWatchRotation(rot) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${rot.degrees}°",
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip("Xem upright (mắt đeo)", !showRawPanel) { showRawPanel = false }
                        FilterChip("Xem thô 410×502 (.bin)", showRawPanel) { showRawPanel = true }
                    }

                    if (decodedRaster != null) {
                        val isLand = !showRawPanel && watchDisplayRotation.isLandscapeWatch
                        val previewFrame: @Composable () -> Unit = {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = if (isLand) 260.dp else 196.dp)
                                    .fillMaxWidth(if (isLand) 0.85f else 0.62f)
                                    .aspectRatio(if (isLand) 502f / 410f else 410f / 502f)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color(0xFF272C36))
                                    .border(1.5.dp, Color(0xFF475569), RoundedCornerShape(24.dp))
                                    .clickable { onCycleWatchRotation() }
                                    .padding(6.dp)
                            ) {
                                Image(
                                    bitmap = decodedRaster,
                                    contentDescription = "Rendered 410x502 PNG preview (${watchDisplayRotation.degrees}°)",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(19.dp))
                                        .background(Color.Black)
                                )
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            when {
                                showRawPanel || watchDisplayRotation == WatchDisplayRotation.DEG_0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    previewFrame()
                                    Box(Modifier.padding(start = 1.dp).width(4.dp).height(34.dp).clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)).background(Color(0xFF4B5563)))
                                }
                                watchDisplayRotation == WatchDisplayRotation.DEG_180 -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.padding(end = 1.dp).width(4.dp).height(34.dp).clip(RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp)).background(Color(0xFF4B5563)))
                                    previewFrame()
                                }
                                watchDisplayRotation == WatchDisplayRotation.DEG_90 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.padding(bottom = 1.dp).width(34.dp).height(4.dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(Color(0xFF4B5563)))
                                    previewFrame()
                                }
                                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    previewFrame()
                                    Box(Modifier.padding(top = 1.dp).width(34.dp).height(4.dp).clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp)).background(Color(0xFF4B5563)))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFF263238))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InjectBtn("⌚ Sync Health Connect", Color(0xFF00695C), Modifier.weight(1f), onSyncHealthConnect)
                        InjectBtn("📂 Nhập file .GPX", Color(0xFF37474F), Modifier.weight(1f), onImportGpxFile)
                    }
                    gnssStatusMessage?.let { msg ->
                        Text(msg, color = amber, fontSize = 10.sp)
                    }
                    if (gnssTracksSummary.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            gnssTracksSummary.take(6).forEach { line ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.Black)
                                        .border(1.dp, Color(0xFF232934), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Text(line, color = Color(0xFFCBD5E1), fontSize = 10.5.sp, style = TextStyle(fontFamily = FontFamily.Monospace))
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black)
                                .padding(10.dp)
                        ) {
                            Text(
                                "Chưa có lộ trình GNSS nào. Nhấn 'Sync Health Connect' (Android 14+) hoặc chọn file .gpx 1.0/1.1.",
                                color = Color(0xFF64748B),
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }
        }

        if (selectedFilter == LabSectionFilter.ALL || selectedFilter == LabSectionFilter.LOG) {
            // 6. Filterable Console Log
            Surface(color = cardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("6. CONSOLE LOG (${filteredLogs.size})", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                val text = filteredLogs.joinToString("\n") { "${formatTime(it.timestampMs)} [${it.tag}] ${it.message}" }
                                clipboard.setText(AnnotatedString(text))
                            }, modifier = Modifier.heightIn(min = 36.dp)) {
                                Text("Copy", color = Color.White, fontSize = 10.sp)
                            }
                            OutlinedButton(onClick = onClearLogs, modifier = Modifier.heightIn(min = 36.dp)) {
                                Text("Clear", color = Color.White, fontSize = 10.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip("ALL", replayState.logFilterTag == null) { onSetLogFilter(null) }
                        LabLogTag.entries.forEach { tag ->
                            FilterChip(tag.name, replayState.logFilterTag == tag) { onSetLogFilter(tag) }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black)
                            .padding(8.dp),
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
private fun InjectBtn(label: String, bg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun GlyphToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF1A73E8) else Color(0xFF232934))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private fun formatTime(ms: Long): String =
    SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(ms))
