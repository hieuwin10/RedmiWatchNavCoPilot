package com.redmiwatch.navcopilot.hud.cockpit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.MediaAction
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.hud.model.SavedPlaceUiItem
import com.redmiwatch.navcopilot.hud.orientation.OrientationMode
import com.redmiwatch.navcopilot.hud.orientation.OrientationUiState
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette

private val SPEED_LIMIT_PRESETS_VN = listOf(40, 50, 60, 70, 80, 100, 120)
private val QUICK_PLACE_EMOJIS = listOf("🏠", "🏢", "⛽", "🍜", "☕", "🏥", "⭐")

@Composable
fun UniversalMediaCard(
    mediaState: ExternalMediaState?,
    isAudioDucking: Boolean,
    onMediaAction: (MediaAction) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    val progress = computeMediaProgress(mediaState?.positionMs ?: 0L, mediaState?.durationMs ?: 0L)

    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 9.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🎵 ${mediaState?.appLabel ?: "Universal Media"}",
                    color = palette.progressCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isAudioDucking) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.warningBannerBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "DUCK 25%",
                            color = palette.warningBannerFg,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            if (compact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaState?.title ?: "Chưa phát nhạc (Spotify / YT Music)",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!mediaState?.artist.isNullOrBlank()) {
                            Text(
                                text = mediaState?.artist.orEmpty(),
                                color = palette.textSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        CompactMediaBtn("⏮") { onMediaAction(MediaAction.PREVIOUS) }
                        CompactMediaBtn(
                            label = if (mediaState?.isPlaying == true) "⏸" else "▶",
                            highlighted = true
                        ) { onMediaAction(MediaAction.PLAY_PAUSE) }
                        CompactMediaBtn("⏭") { onMediaAction(MediaAction.NEXT) }
                    }
                }
            } else {
                Text(
                    text = mediaState?.title ?: "Chưa phát nhạc (Spotify / YT Music / Zing MP3)",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!mediaState?.artist.isNullOrBlank()) {
                    Text(mediaState?.artist.orEmpty(), color = palette.textSecondary, fontSize = 11.sp, maxLines = 1)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onMediaAction(MediaAction.PREVIOUS) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) { Text("⏮", fontSize = 18.sp) }
                    Button(
                        onClick = { onMediaAction(MediaAction.PLAY_PAUSE) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.streetPillBg),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) { Text(if (mediaState?.isPlaying == true) "⏸" else "▶", fontSize = 18.sp, color = Color.White) }
                    OutlinedButton(
                        onClick = { onMediaAction(MediaAction.NEXT) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) { Text("⏭", fontSize = 18.sp) }
                }
            }

            // Progress bar & timestamps
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF2D333B))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .background(if (isAudioDucking) palette.warningBannerBg else palette.progressCyan)
                    )
                }
                if ((mediaState?.durationMs ?: 0L) > 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            formatMediaDuration(mediaState?.positionMs ?: 0L),
                            color = palette.textSecondary,
                            fontSize = 9.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Text(
                            formatMediaDuration(mediaState?.durationMs ?: 0L),
                            color = palette.textSecondary,
                            fontSize = 9.sp,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactMediaBtn(label: String, highlighted: Boolean = false, onClick: () -> Unit) {
    val palette = LocalCoolwalkPalette.current
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) palette.routePolyline else palette.streetPillBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun QuickDestinationAndPipCard(
    destinationInput: String,
    preferredTravelMode: TravelMode,
    autoPipCoexistence: Boolean,
    savedPlaces: List<SavedPlaceUiItem>,
    routingStatusMessage: String?,
    onDestinationInputChanged: (String) -> Unit,
    onSelectTravelMode: (TravelMode) -> Unit,
    onToggleAutoPip: (Boolean) -> Unit,
    onLaunchGoogleMapsNav: (String, TravelMode) -> Unit,
    onLaunchWazeHandoff: (String) -> Unit,
    onOpenAddPlaceDialog: () -> Unit,
    onDeleteSavedPlace: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    val clipboard = LocalClipboardManager.current

    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "ZERO-API NAVIGATION (mode=${preferredTravelMode.gmapsCode})",
                color = palette.accentMoto,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = destinationInput,
                onValueChange = onDestinationInputChanged,
                placeholder = { Text("Link maps.app.goo.gl, geo:, địa chỉ...", fontSize = 12.sp, color = palette.textSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = palette.routePolyline,
                    unfocusedBorderColor = palette.divider,
                    cursorColor = palette.etaAccentGreen
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) onDestinationInputChanged(pasted)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 52.dp)
                ) { Text("📋 Dán", color = Color.White, fontSize = 12.sp) }

                Button(
                    onClick = { onLaunchGoogleMapsNav(destinationInput, preferredTravelMode) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                ) { Text("🚀 Đi ngay", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                OutlinedButton(
                    onClick = { onLaunchWazeHandoff(destinationInput) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 52.dp)
                ) { Text("🚓 Waze", color = Color.White, fontSize = 12.sp) }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TravelMode.entries.forEach { mode ->
                    val selected = mode == preferredTravelMode
                    val label = when (mode) {
                        TravelMode.TWO_WHEELER -> "🛵 Xe máy (l)"
                        TravelMode.CAR -> "🚗 Ô tô (d)"
                        TravelMode.WALK -> "🚶 Đi bộ (w)"
                        TravelMode.BICYCLE -> "🚲 Xe đạp (b)"
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.accentMoto else palette.streetPillBg)
                            .clickable { onSelectTravelMode(mode) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.Black else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tự quay về HUD (Google Maps PiP)", color = Color.White, fontSize = 11.sp)
                Switch(checked = autoPipCoexistence, onCheckedChange = onToggleAutoPip)
            }

            if (!routingStatusMessage.isNullOrBlank()) {
                Text(routingStatusMessage, color = palette.progressCyan, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            HorizontalDivider(color = palette.divider)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                savedPlaces.forEach { place ->
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.streetPillBg)
                            .clickable { onLaunchGoogleMapsNav(place.rawQueryOrAddress, place.preferredMode) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("${place.iconEmoji} ${place.title}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "✕",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { onDeleteSavedPlace(place.id) }
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.routePolyline.copy(alpha = 0.35f))
                        .clickable(onClick = onOpenAddPlaceDialog)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("+ Lưu", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun CoolwalkOrientationDialog(
    state: OrientationUiState,
    onDismiss: () -> Unit,
    onSelectMode: (OrientationMode) -> Unit,
    onToggleForceSensor: (Boolean) -> Unit,
    onSetAutoLockSpeed: (Int) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Xoay 4 hướng (0°/90°/180°/270°)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)

                OrientationMode.entries.chunked(2).forEach { rowModes ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowModes.forEach { mode ->
                            val selected = state.selectedMode == mode
                            val isUsbUp = mode == OrientationMode.LOCK_REVERSE_PORTRAIT_180
                            val bg = when {
                                selected -> palette.routePolyline.copy(alpha = 0.35f)
                                isUsbUp -> Color(0xFF1E293B)
                                else -> palette.streetPillBg
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(bg)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) palette.routePolyline else if (isUsbUp) palette.accentMoto else palette.divider,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectMode(mode) }
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isUsbUp) "180° USB ▲" else mode.shortLabel,
                                        color = if (isUsbUp) palette.accentMoto else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    if (selected) Text("✓", color = palette.etaAccentGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                Text(
                                    text = mode.descriptionVi,
                                    color = palette.textSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (rowModes.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }

                HorizontalDivider(color = palette.divider)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Ép cảm biến 4 hướng", color = Color.White, fontSize = 12.sp)
                    Switch(checked = state.forceSensorWhenHudActive, onCheckedChange = onToggleForceSensor)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Tự khóa khi > 15 km/h", color = Color.White, fontSize = 12.sp)
                    Switch(checked = state.autoLockAboveSpeedKmh > 0, onCheckedChange = { onSetAutoLockSpeed(if (it) 15 else 0) })
                }
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                    Text("Đóng")
                }
            }
        }
    }
}

@Composable
fun SpeedLimitPresetDialog(
    currentLimit: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Chọn giới hạn tốc độ (km/h)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                SPEED_LIMIT_PRESETS_VN.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { preset ->
                            val isSelected = preset == currentLimit
                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) palette.speedLimitRing else Color.White)
                                    .border(
                                        width = 6.dp,
                                        color = if (isSelected) Color.White else palette.speedLimitRing,
                                        shape = CircleShape
                                    )
                                    .clickable { onSelect(preset) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$preset",
                                    color = if (isSelected) Color.White else Color(0xFF111111),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                        repeat(3 - row.size) { Spacer(modifier = Modifier.size(66.dp)) }
                    }
                }
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Đóng", color = Color.White)
                }
            }
        }
    }
}

@Composable
fun AddSavedPlaceDialog(
    defaultMode: TravelMode,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, TravelMode) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    var title by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("⭐") }
    var address by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedLabelColor = palette.progressCyan,
        unfocusedLabelColor = palette.textSecondary,
        focusedBorderColor = palette.routePolyline,
        unfocusedBorderColor = palette.divider,
        cursorColor = palette.etaAccentGreen
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Thêm địa điểm yêu thích", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUICK_PLACE_EMOJIS.forEach { preset ->
                        val selected = emoji == preset
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) palette.routePolyline else palette.streetPillBg)
                                .clickable { emoji = preset },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(preset, fontSize = 18.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tên (vd: Công ty)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emoji,
                    onValueChange = { emoji = it.take(2) },
                    label = { Text("Emoji tùy chỉnh") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Link GG Maps / tọa độ / địa chỉ") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
                        Text("Hủy", color = Color.White)
                    }
                    Button(
                        onClick = {
                            if (title.isNotBlank() && address.isNotBlank()) {
                                onConfirm(title.trim(), emoji.ifBlank { "⭐" }, address.trim(), defaultMode)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                    ) {
                        Text("Lưu", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
