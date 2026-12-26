package com.redmiwatch.navcopilot.hud.cockpit

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.hud.orientation.OrientationMode
import com.redmiwatch.navcopilot.hud.orientation.OrientationUiState
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette

@Composable
fun M1CoolwalkCockpitScreen(
    activeTab: CockpitViewTab,
    gatekeeperState: GatekeeperState,
    isWatchConnected: Boolean,
    connectedWatch: ConnectedWatchInfo?,
    isLabBypassEnabled: Boolean,
    isOrchestratorRunning: Boolean,
    activeFgsMaskDescription: String,
    watchMapColorMode: WatchMapColorMode,
    watchDisplayRotation: WatchDisplayRotation,
    orientationState: OrientationUiState,
    simulatedSpeedKmh: Int,
    onSelectTab: (CockpitViewTab) -> Unit,
    onToggleLabBypass: (Boolean) -> Unit,
    onStartRide: () -> Unit,
    onSimulateArrival: () -> Unit,
    onStopRide: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onCycleWatchColorMode: () -> Unit,
    onCycleWatchRotation: () -> Unit,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onSelectOrientationMode: (OrientationMode) -> Unit,
    onToggleForceSensor: (Boolean) -> Unit,
    onSetAutoLockSpeed: (Int) -> Unit,
    onSimulateSpeed: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    var showOrientationDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.coolwalkGutter)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val isLandscape = maxWidth > maxHeight || maxWidth >= 720.dp

        Column(modifier = Modifier.fillMaxSize()) {
            if (isLabBypassEnabled) {
                LabOverrideWarningBanner()
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CoolwalkLeftRail(
                        activeTab = activeTab,
                        orientationState = orientationState,
                        onSelectTab = onSelectTab,
                        onCycleOrientation = onCycleOrientation,
                        onQuickLockOrientation = onQuickLockOrientation,
                        onLongPressOrientation = { showOrientationDialog = true },
                        modifier = Modifier
                            .width(76.dp)
                            .fillMaxHeight()
                    )

                    PrimaryGatekeeperPane(
                        activeTab = activeTab,
                        gatekeeperState = gatekeeperState,
                        isWatchConnected = isWatchConnected,
                        connectedWatch = connectedWatch,
                        isLabBypassEnabled = isLabBypassEnabled,
                        isOrchestratorRunning = isOrchestratorRunning,
                        activeFgsMaskDescription = activeFgsMaskDescription,
                        orientationState = orientationState,
                        simulatedSpeedKmh = simulatedSpeedKmh,
                        onToggleLabBypass = onToggleLabBypass,
                        onStartRide = onStartRide,
                        onSimulateArrival = onSimulateArrival,
                        onStopRide = onStopRide,
                        onRefreshBluetooth = onRefreshBluetooth,
                        onSimulateSpeed = onSimulateSpeed,
                        onOpenOrientationConfig = { showOrientationDialog = true },
                        modifier = Modifier
                            .weight(0.62f)
                            .fillMaxHeight()
                    )

                    SecondaryWatchColumn(
                        watchMapColorMode = watchMapColorMode,
                        watchDisplayRotation = watchDisplayRotation,
                        gatekeeperState = gatekeeperState,
                        orientationState = orientationState,
                        onCycleWatchColorMode = onCycleWatchColorMode,
                        onCycleWatchRotation = onCycleWatchRotation,
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PortraitTopStatusBar(
                        gatekeeperState = gatekeeperState,
                        orientationState = orientationState,
                        onCycleOrientation = onCycleOrientation,
                        onQuickLockOrientation = onQuickLockOrientation,
                        onLongPressOrientation = { showOrientationDialog = true }
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrimaryGatekeeperPane(
                            activeTab = activeTab,
                            gatekeeperState = gatekeeperState,
                            isWatchConnected = isWatchConnected,
                            connectedWatch = connectedWatch,
                            isLabBypassEnabled = isLabBypassEnabled,
                            isOrchestratorRunning = isOrchestratorRunning,
                            activeFgsMaskDescription = activeFgsMaskDescription,
                            orientationState = orientationState,
                            simulatedSpeedKmh = simulatedSpeedKmh,
                            onToggleLabBypass = onToggleLabBypass,
                            onStartRide = onStartRide,
                            onSimulateArrival = onSimulateArrival,
                            onStopRide = onStopRide,
                            onRefreshBluetooth = onRefreshBluetooth,
                            onSimulateSpeed = onSimulateSpeed,
                            onOpenOrientationConfig = { showOrientationDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        )

                        SecondaryWatchColumn(
                            watchMapColorMode = watchMapColorMode,
                            watchDisplayRotation = watchDisplayRotation,
                            gatekeeperState = gatekeeperState,
                            orientationState = orientationState,
                            onCycleWatchColorMode = onCycleWatchColorMode,
                            onCycleWatchRotation = onCycleWatchRotation,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    CoolwalkBottomDock(
                        activeTab = activeTab,
                        onSelectTab = onSelectTab,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showOrientationDialog) {
        OrientationConfigDialog(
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
}

@Composable
private fun LabOverrideWarningBanner() {
    val palette = LocalCoolwalkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.warningBannerBg)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "⚠️ LAB OVERRIDE ĐANG BẬT — Cho phép chạy FGS không cần đồng hồ BT",
            color = palette.warningBannerFg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CoolwalkLeftRail(
    activeTab: CockpitViewTab,
    orientationState: OrientationUiState,
    onSelectTab: (CockpitViewTab) -> Unit,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onLongPressOrientation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = orientationState.activeAngleLabel,
                    color = palette.etaAccentGreen,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                RailTabButton("🗺️", "Map", activeTab == CockpitViewTab.MAP_GNAVI_WAZE) {
                    onSelectTab(CockpitViewTab.MAP_GNAVI_WAZE)
                }
                RailTabButton("↱", "Turn", activeTab == CockpitViewTab.TURN_BY_TURN_FOCUS) {
                    onSelectTab(CockpitViewTab.TURN_BY_TURN_FOCUS)
                }
                RailTabButton("☰", "List", activeTab == CockpitViewTab.STEP_AND_HAZARD_LIST) {
                    onSelectTab(CockpitViewTab.STEP_AND_HAZARD_LIST)
                }
            }

            FourWayOrientationButton(
                orientationState = orientationState,
                onClick = onCycleOrientation,
                onDoubleClick = onQuickLockOrientation,
                onLongClick = onLongPressOrientation,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            )
        }
    }
}

@Composable
private fun RailTabButton(
    icon: String,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Box(
        modifier = Modifier
            .size(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) palette.routePolyline else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = icon, fontSize = 18.sp, color = palette.textPrimary)
            Text(
                text = label,
                fontSize = 10.sp,
                color = if (selected) Color.White else palette.textSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun PortraitTopStatusBar(
    gatekeeperState: GatekeeperState,
    orientationState: OrientationUiState,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onLongPressOrientation: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(stateColor(gatekeeperState))
                )
                Column {
                    Text(
                        text = "RedmiWatch Nav CoPilot • M1",
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Góc thực tế: ${orientationState.activeAngleLabel} • ${orientationState.lastFeedbackMessage ?: orientationState.selectedMode.descriptionVi}",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            FourWayOrientationButton(
                orientationState = orientationState,
                onClick = onCycleOrientation,
                onDoubleClick = onQuickLockOrientation,
                onLongClick = onLongPressOrientation,
                modifier = Modifier
                    .widthIn(min = 92.dp)
                    .heightIn(min = 56.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FourWayOrientationButton(
    orientationState: OrientationUiState,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    val badge = when {
        orientationState.isSpeedLocked -> "⚡${orientationState.lockedDegreesSnapshot ?: 0}°"
        orientationState.isQuickLocked -> "🔒${orientationState.lockedDegreesSnapshot ?: 0}°"
        else -> orientationState.selectedMode.shortLabel
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (orientationState.isSpeedLocked || orientationState.isQuickLocked) {
                    palette.accentMoto
                } else {
                    palette.streetPillBg
                }
            )
            .border(
                width = 1.dp,
                color = if (orientationState.selectedMode == OrientationMode.LOCK_REVERSE_PORTRAIT_180) {
                    palette.etaAccentGreen
                } else {
                    palette.divider
                },
                shape = RoundedCornerShape(16.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onDoubleClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "↻ 4W",
                color = if (orientationState.isSpeedLocked || orientationState.isQuickLocked) Color.Black else Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = badge,
                color = if (orientationState.isSpeedLocked || orientationState.isQuickLocked) Color.Black else palette.etaAccentGreen,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PrimaryGatekeeperPane(
    activeTab: CockpitViewTab,
    gatekeeperState: GatekeeperState,
    isWatchConnected: Boolean,
    connectedWatch: ConnectedWatchInfo?,
    isLabBypassEnabled: Boolean,
    isOrchestratorRunning: Boolean,
    activeFgsMaskDescription: String,
    orientationState: OrientationUiState,
    simulatedSpeedKmh: Int,
    onToggleLabBypass: (Boolean) -> Unit,
    onStartRide: () -> Unit,
    onSimulateArrival: () -> Unit,
    onStopRide: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onSimulateSpeed: (Int) -> Unit,
    onOpenOrientationConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    val badgeColor = stateColor(gatekeeperState)

    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Gatekeeper & FGS Monitor",
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tab: ${activeTab.name} • Xoay: ${orientationState.activeAngleLabel}",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeColor.copy(alpha = 0.18f))
                        .border(1.dp, badgeColor, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = gatekeeperState.name,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            HorizontalDivider(color = palette.divider)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isWatchConnected && connectedWatch != null) {
                        "⌚ ${connectedWatch.deviceName} (${connectedWatch.macAddress}) • HFP=${connectedWatch.isHfpConnected} ACL=${connectedWatch.isAclConnected}"
                    } else {
                        "⌚ Chưa kết nối đồng hồ (Redmi Watch 5 Lite)"
                    },
                    color = if (isWatchConnected) palette.etaAccentGreen else palette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (isOrchestratorRunning) {
                        "● CoPilotOrchestratorService: RUNNING [$activeFgsMaskDescription]"
                    } else {
                        "○ CoPilotOrchestratorService: STOPPED (0% Pin chờ)"
                    },
                    color = if (isOrchestratorRunning) palette.progressCyan else palette.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.streetPillBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lab Override (Không cần BT đồng hồ)",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Dùng khi test cáp USB trên bàn làm việc",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = isLabBypassEnabled,
                    onCheckedChange = onToggleLabBypass
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStartRide,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                ) {
                    Text("Bắt đầu chuyến đi", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, fontSize = 12.sp)
                }

                Button(
                    onClick = onSimulateArrival,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentMoto),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                ) {
                    Text(
                        "Giả lập tới đích\n(5s → 0%)",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStopRide,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.speedBubbleOverspeed),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                ) {
                    Text("Dừng ngay (0% Pin)", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onRefreshBluetooth,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                ) {
                    Text("Quét lại BT", color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }

            HorizontalDivider(color = palette.divider)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Test khóa xoay theo tốc độ: $simulatedSpeedKmh km/h",
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "Cấu hình 4W",
                        color = palette.progressCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenOrientationConfig)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0, 12, 20).forEach { speed ->
                        val active = simulatedSpeedKmh == speed
                        OutlinedButton(
                            onClick = { onSimulateSpeed(speed) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .background(
                                    color = if (active) palette.routePolyline.copy(alpha = 0.25f) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                        ) {
                            Text(
                                text = "$speed km/h",
                                color = if (active) palette.etaAccentGreen else palette.textPrimary,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryWatchColumn(
    watchMapColorMode: WatchMapColorMode,
    watchDisplayRotation: WatchDisplayRotation,
    gatekeeperState: GatekeeperState,
    orientationState: OrientationUiState,
    onCycleWatchColorMode: () -> Unit,
    onCycleWatchRotation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Redmi Watch 5 Lite (410×502)",
                color = palette.etaAccentGreen,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Color Mode: ${watchMapColorMode.name}",
                color = palette.textPrimary,
                fontSize = 12.sp
            )
            Text(
                text = "Watch Rotation: ${watchDisplayRotation.degrees}° (${if (watchDisplayRotation.isLandscapeWatch) "502×410" else "410×502"})",
                color = palette.textSecondary,
                fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = "HUD Rotation: ${orientationState.selectedMode.degreesLabel} • thực tế ${orientationState.activeAngleLabel}",
                color = palette.textSecondary,
                fontSize = 12.sp,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = "Lifecycle: ${gatekeeperState.name}",
                color = palette.progressCyan,
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = onCycleWatchColorMode,
                colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Text("Đổi chế độ màu Watch", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onCycleWatchRotation,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Text(
                    text = "Xoay màn hình Watch (${watchDisplayRotation.degrees}°)",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
private fun CoolwalkBottomDock(
    activeTab: CockpitViewTab,
    onSelectTab: (CockpitViewTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DockTabButton(
                label = "🗺️ Map",
                selected = activeTab == CockpitViewTab.MAP_GNAVI_WAZE,
                onClick = { onSelectTab(CockpitViewTab.MAP_GNAVI_WAZE) },
                modifier = Modifier.weight(1f)
            )
            DockTabButton(
                label = "↱ Turn",
                selected = activeTab == CockpitViewTab.TURN_BY_TURN_FOCUS,
                onClick = { onSelectTab(CockpitViewTab.TURN_BY_TURN_FOCUS) },
                modifier = Modifier.weight(1f)
            )
            DockTabButton(
                label = "☰ List",
                selected = activeTab == CockpitViewTab.STEP_AND_HAZARD_LIST,
                onClick = { onSelectTab(CockpitViewTab.STEP_AND_HAZARD_LIST) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DockTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) palette.routePolyline else palette.streetPillBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun OrientationConfigDialog(
    state: OrientationUiState,
    onDismiss: () -> Unit,
    onSelectMode: (OrientationMode) -> Unit,
    onToggleForceSensor: (Boolean) -> Unit,
    onSetAutoLockSpeed: (Int) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = palette.overlayCardBg,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.divider, RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Cấu hình xoay 4 hướng",
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Short Tap: xoay vòng • Double Tap: khóa nhanh góc hiện tại",
                    color = palette.textSecondary,
                    fontSize = 11.sp
                )

                OrientationMode.entries.forEach { mode ->
                    val selected = state.selectedMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) palette.routePolyline.copy(alpha = 0.30f) else palette.streetPillBg)
                            .border(
                                width = 1.dp,
                                color = if (selected) palette.routePolyline else Color.Transparent,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (mode == OrientationMode.LOCK_REVERSE_PORTRAIT_180) {
                                    "180° (USB ▲) — ${mode.degreesLabel}"
                                } else {
                                    "${mode.shortLabel} — ${mode.degreesLabel}"
                                },
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = mode.descriptionVi,
                                color = palette.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        if (selected) {
                            Text("✓", color = palette.etaAccentGreen, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                    }
                }

                HorizontalDivider(color = palette.divider)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ép cảm biến 4 hướng",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = state.forceSensorWhenHudActive,
                        onCheckedChange = onToggleForceSensor
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tự khóa khi > 15 km/h",
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = state.autoLockAboveSpeedKmh > 0,
                        onCheckedChange = { enabled -> onSetAutoLockSpeed(if (enabled) 15 else 0) }
                    )
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.streetPillBg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                ) {
                    Text("Đóng", color = palette.textPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun stateColor(state: GatekeeperState): Color {
    val palette = LocalCoolwalkPalette.current
    return when (state) {
        GatekeeperState.SLEEP_DISCONNECTED -> Color(0xFF78909C)
        GatekeeperState.WATCH_CONNECTED_STANDBY -> palette.progressCyan
        GatekeeperState.ACTIVE_RIDE_CO_PILOT -> palette.etaAccentGreen
        GatekeeperState.ACTIVE_WRIST_VOICE_SCO -> palette.routePolyline
        GatekeeperState.ARRIVAL_COOLDOWN -> palette.accentMoto
    }
}
