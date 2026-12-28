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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.model.GnaviPoiCategory
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchDisplayCustomization
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.hud.cockpit.AddSavedPlaceDialog
import com.redmiwatch.navcopilot.hud.cockpit.HudCloseIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudMicIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudSearchIcon
import com.redmiwatch.navcopilot.hud.cockpit.HudWatchIcon
import com.redmiwatch.navcopilot.hud.cockpit.RedmiWatchTwinFrame
import com.redmiwatch.navcopilot.hud.cockpit.WatchTwinSurfaceTab
import com.redmiwatch.navcopilot.hud.model.ActiveManeuverUiModel
import com.redmiwatch.navcopilot.hud.model.SavedPlaceUiItem
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette
import com.redmiwatch.navcopilot.map.engine.camera.BearingLocked3DCameraController
import com.redmiwatch.navcopilot.map.engine.compose.GnaviWazeMapLibreCanvas
import com.redmiwatch.navcopilot.map.engine.style.MapHazardPin
import com.redmiwatch.navcopilot.map.engine.style.RouteLatLng

/**
 * Full G Navigation "Khám phá / Home" screen exclusively featuring Redmi Watch 5 Lite (410×502)
 * with live KB badge, 8 VN quick POI categories, dual guidance pathways, and saved places.
 */
@Composable
fun GnaviHomeScreen(
    isNightAmoled: Boolean,
    isWatchConnected: Boolean,
    watchKbTelemetry: WatchKbTelemetryUi,
    watchCustomization: WatchDisplayCustomization,
    watchDisplayRotation: WatchDisplayRotation,
    watchMapColorMode: WatchMapColorMode,
    speedTelemetry: SpeedTelemetry?,
    effectiveLimitKmh: Int,
    activeManeuver: ActiveManeuverUiModel,
    tripSummary: TripSummaryMetrics,
    hazardBannerText: String?,
    renderedWatchCard: RenderedWatchTextCard?,
    layer2PreviewBitmap: ImageBitmap?,
    layer2PreviewPngBytes: ByteArray?,
    routePoints: List<RouteLatLng>,
    hazardPins: List<MapHazardPin>,
    savedPlaces: List<SavedPlaceUiItem>,
    destinationInput: String,
    preferredTravelMode: TravelMode,
    clockText: String,
    isStandby: Boolean,
    wazeApiConnectedLabel: String,
    routingStatusMessage: String?,
    onDestinationInputChanged: (String) -> Unit,
    onSelectTravelMode: (TravelMode) -> Unit,
    onStartSearchNavigation: (String, TravelMode) -> Unit,
    onLaunchQuickPoi: (GnaviPoiCategory) -> Unit,
    onAddSavedPlace: (String, String, String, TravelMode) -> Unit,
    onDeleteSavedPlace: (Long) -> Unit,
    onOpenNavigateHud: () -> Unit,
    onOpenWatchCustomize: () -> Unit,
    onLaunchWazeHandoff: (String) -> Unit,
    onTriggerWristVoice: () -> Unit,
    onToggleDemoPreview: () -> Unit,
    onGenerateWatchPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    val cameraController = remember { BearingLocked3DCameraController() }
    var showAddPlaceDialog by remember { mutableStateOf(false) }

    val mapLat = speedTelemetry?.latitude?.takeIf { it != 0.0 } ?: 10.7689
    val mapLng = speedTelemetry?.longitude?.takeIf { it != 0.0 } ?: 106.6952
    val mapBearing = speedTelemetry?.bearingDegrees ?: 0f
    val speedKmh = speedTelemetry?.speedKmh ?: 0

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.coolwalkGutter)
            .verticalScroll(rememberScrollState())
    ) {
        // Hero Map Stage + Top Floating Watch Status Pill & Search Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(256.dp)
        ) {
            GnaviWazeMapLibreCanvas(
                isNightAmoled = isNightAmoled,
                vehicleLat = mapLat,
                vehicleLng = mapLng,
                bearingDegrees = mapBearing,
                routePoints = routePoints,
                hazardPins = hazardPins,
                cameraController = cameraController,
                modifier = Modifier.fillMaxSize()
            )

            // Top row: Brand pill + Watch 410×502 KB pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = palette.maneuverCardBg,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(palette.etaAccentGreen)
                        )
                        Text(
                            text = "G Navigation • RW5L",
                            color = palette.maneuverCardFg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = palette.overlayCardBg,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                        .clickable { onOpenWatchCustomize() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HudWatchIcon(
                            tint = if (isWatchConnected) palette.etaAccentGreen else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "410×502 • ${watchKbTelemetry.compressedKbText}",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Bottom floating voice shortcut + Demo toggle
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.overlayCardBg,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                        .clickable { onToggleDemoPreview() }
                ) {
                    Text(
                        text = if (isStandby) "Xem Demo" else "Đang Demo",
                        color = palette.routePolyline,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF4F46E5),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { onTriggerWristVoice() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        HudMicIcon(tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Search Card ("Bạn muốn đi đâu?") + 4 vehicle mode pills
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.overlayCardBg,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Bạn muốn đi đâu?",
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = destinationInput,
                            onValueChange = onDestinationInputChanged,
                            singleLine = true,
                            placeholder = {
                                Text(
                                    "Nhập địa chỉ hoặc dán link maps.app.goo.gl",
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { HudSearchIcon(tint = palette.textSecondary, modifier = Modifier.size(18.dp)) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary,
                                focusedBorderColor = palette.routePolyline,
                                unfocusedBorderColor = palette.cardBorder,
                                cursorColor = palette.routePolyline
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { onStartSearchNavigation(destinationInput, preferredTravelMode) },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.maneuverCardBg),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.heightIn(min = 52.dp)
                        ) {
                            Text("Đi", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    // 4 Travel Mode chips (Xe máy mode=l prioritized for VN)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TravelMode.entries.forEach { mode ->
                            val active = mode == preferredTravelMode
                            val emoji = when (mode) {
                                TravelMode.TWO_WHEELER -> "🛵"
                                TravelMode.CAR -> "🚗"
                                TravelMode.BICYCLE -> "🚲"
                                TravelMode.WALK -> "🚶"
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (active) palette.chipSelectedBg else palette.streetPillBg,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        1.dp,
                                        if (active) palette.chipSelectedBg else palette.cardBorder,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectTravelMode(mode) }
                            ) {
                                Text(
                                    text = "$emoji ${mode.displayNameVi}",
                                    color = if (active) palette.chipSelectedFg else palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    if (!routingStatusMessage.isNullOrBlank()) {
                        Text(
                            text = routingStatusMessage,
                            color = palette.etaAccentGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // 8 Quick POI Categories (Vietnamese motorcycle rider focused)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tìm nhanh quanh bạn",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GnaviPoiCategory.entries.forEach { poi ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.overlayCardBg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                                .clickable { onLaunchQuickPoi(poi) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(poi.emoji, fontSize = 15.sp)
                                Text(
                                    text = poi.labelVi,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Pathway 1 (Hero): Direct 410×502 Watch Map + KB Compression Badge
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.overlayCardBg,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, palette.etaAccentGreen.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bản đồ 410×502 trên Redmi Watch 5 Lite",
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${watchCustomization.displayMode.labelVi} • ${watchCustomization.compressionPreset.labelVi}",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.etaAccentGreen.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${watchKbTelemetry.compressedKbText} (-${watchKbTelemetry.savedPercent}%)",
                                color = palette.etaAccentGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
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
                            surfaceTab = WatchTwinSurfaceTab.MAP_410X502,
                            isNightAmoled = isNightAmoled,
                            isStandby = isStandby,
                            maxPortraitBezelWidth = 176.dp,
                            maxLandscapeBezelWidth = 236.dp,
                            onRequestRasterPreview = onGenerateWatchPreview,
                            onExpandWatchMap = onOpenWatchCustomize
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenNavigateHud,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.maneuverCardBg),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Bắt đầu dẫn đường", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onOpenWatchCustomize,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Tùy chỉnh", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Pathway 2: Bridge Google Maps & Waze Mod (Text + Radar)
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
                        text = "Cầu nối Google Maps & Waze Mod (Text + Radar)",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Trạng thái: $wazeApiConnectedLabel • Tự động nhận chỉ dẫn và cảnh báo phạt nguội khi bạn mở Google Maps hoặc Waze Mod.",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onStartSearchNavigation(destinationInput.ifBlank { "Chợ Bến Thành" }, preferredTravelMode) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Mở Google Maps", fontSize = 12.sp, color = palette.textPrimary)
                        }
                        OutlinedButton(
                            onClick = { onLaunchWazeHandoff(destinationInput.ifBlank { "Võ Văn Kiệt" }) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Mở Waze Mod", fontSize = 12.sp, color = palette.textPrimary)
                        }
                    }
                }
            }

            // Saved Places (Điểm đến nhanh) with separated delete hit box
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Điểm đến nhanh",
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "+ Thêm mới",
                        color = palette.routePolyline,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showAddPlaceDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    savedPlaces.forEach { place ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.overlayCardBg,
                            modifier = Modifier.border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(
                                    modifier = Modifier
                                        .clickable {
                                            onStartSearchNavigation(place.rawQueryOrAddress, place.preferredMode)
                                        }
                                        .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(place.iconEmoji, fontSize = 15.sp)
                                    Text(
                                        text = place.title,
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clickable { onDeleteSavedPlace(place.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    HudCloseIcon(tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showAddPlaceDialog) {
        AddSavedPlaceDialog(
            defaultMode = preferredTravelMode,
            onDismiss = { showAddPlaceDialog = false },
            onConfirm = { title, emoji, address, mode ->
                showAddPlaceDialog = false
                onAddSavedPlace(title, emoji, address, mode)
            }
        )
    }
}
