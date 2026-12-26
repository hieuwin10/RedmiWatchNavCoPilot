package com.redmiwatch.navcopilot.hud.cockpit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.redmiwatch.navcopilot.core.contract.WristVoiceSessionState
import com.redmiwatch.navcopilot.core.model.AverageSpeedZoneInfo
import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.MediaAction
import com.redmiwatch.navcopilot.core.model.NavSourceMode
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.hud.model.ActiveManeuverUiModel
import com.redmiwatch.navcopilot.hud.model.HudThemeMode
import com.redmiwatch.navcopilot.hud.model.SavedPlaceUiItem
import com.redmiwatch.navcopilot.hud.model.toGlyphAndViLabel
import com.redmiwatch.navcopilot.hud.orientation.OrientationMode
import com.redmiwatch.navcopilot.hud.orientation.OrientationUiState
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette
import com.redmiwatch.navcopilot.map.engine.camera.BearingLocked3DCameraController
import com.redmiwatch.navcopilot.map.engine.compose.GnaviWazeMapLibreCanvas
import com.redmiwatch.navcopilot.map.engine.style.GnaviWazeMapStyleBuilder
import com.redmiwatch.navcopilot.map.engine.style.MapHazardPin
import com.redmiwatch.navcopilot.map.engine.style.RouteLatLng
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SPEED_LIMIT_PRESETS_VN = listOf(40, 50, 60, 70, 80, 100, 120)

@Composable
fun CoolwalkCockpitScreen(
    activeTab: CockpitViewTab,
    themeMode: HudThemeMode,
    isNightAmoled: Boolean,
    gatekeeperState: GatekeeperState,
    isWatchConnected: Boolean,
    connectedWatch: ConnectedWatchInfo?,
    isLabBypassEnabled: Boolean,
    isOrchestratorRunning: Boolean,
    activeFgsMaskDescription: String,
    watchMapColorMode: WatchMapColorMode,
    watchDisplayRotation: WatchDisplayRotation,
    orientationState: OrientationUiState,
    speedTelemetry: SpeedTelemetry?,
    configuredSpeedLimitKmh: Int,
    activeManeuver: ActiveManeuverUiModel,
    tripSummary: TripSummaryMetrics,
    hazardBannerText: String?,
    routePoints: List<RouteLatLng>,
    hazardPins: List<MapHazardPin>,
    savedPlaces: List<SavedPlaceUiItem>,
    destinationInput: String,
    preferredTravelMode: TravelMode,
    autoPipCoexistence: Boolean,
    externalMediaState: ExternalMediaState?,
    routingStatusMessage: String?,
    onSelectTab: (CockpitViewTab) -> Unit,
    onCycleThemeMode: () -> Unit,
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
    onSetSpeedLimitPreset: (Int) -> Unit,
    onSimulateSpeedSpike: (Int) -> Unit,
    onDestinationInputChanged: (String) -> Unit,
    onSelectTravelMode: (TravelMode) -> Unit,
    onToggleAutoPip: (Boolean) -> Unit,
    onLaunchGoogleMapsNav: (String, TravelMode) -> Unit,
    onLaunchWazeHandoff: (String) -> Unit,
    onAddSavedPlace: (title: String, emoji: String, address: String, mode: TravelMode) -> Unit,
    onDeleteSavedPlace: (Long) -> Unit,
    onMediaAction: (MediaAction) -> Unit,
    modifier: Modifier = Modifier,
    sourceMode: NavSourceMode = NavSourceMode.GMAPS_ONLY,
    averageSpeedZone: AverageSpeedZoneInfo? = null,
    renderedWatchCard: RenderedWatchTextCard? = null,
    doctorScoreBadge: String = "Doctor",
    onOpenDoctor: () -> Unit = {},
    onOpenLab: () -> Unit = {},
    wristVoiceState: WristVoiceSessionState = WristVoiceSessionState.Idle,
    onTriggerWristVoice: () -> Unit = {}
) {
    val palette = LocalCoolwalkPalette.current
    val cameraController = remember { BearingLocked3DCameraController() }
    val isFollowingVehicle by cameraController.isFollowingVehicle.collectAsState()

    var showOrientationDialog by remember { mutableStateOf(false) }
    var showSpeedLimitDialog by remember { mutableStateOf(false) }
    var showAddPlaceDialog by remember { mutableStateOf(false) }
    var clockText by remember { mutableStateOf(formatCurrentClock()) }

    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatCurrentClock()
            delay(15_000L)
        }
    }

    val effectiveLimitKmh = speedTelemetry?.effectiveLimitKmh ?: configuredSpeedLimitKmh
    val speedKmh = speedTelemetry?.speedKmh ?: 29
    val accuracyMeters = speedTelemetry?.horizontalAccuracyMeters?.toInt() ?: 3
    val isOverspeed = speedTelemetry?.isOverspeed == true
    val vehicleLat = speedTelemetry?.latitude?.takeIf { it != 0.0 } ?: routePoints.firstOrNull()?.lat ?: 10.7505
    val vehicleLng = speedTelemetry?.longitude?.takeIf { it != 0.0 } ?: routePoints.firstOrNull()?.lng ?: 106.6664
    val bearingDeg = speedTelemetry?.bearingDegrees ?: 52f

    val effectiveHazardBanner = when {
        isOverspeed -> "🚨 QUÁ TỐC ĐỘ ${speedKmh}/${effectiveLimitKmh} km/h — GIẢM TỐC!"
        !hazardBannerText.isNullOrBlank() -> hazardBannerText
        else -> null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.coolwalkGutter)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val isLandscape = maxWidth > maxHeight || maxWidth >= 720.dp

        Column(modifier = Modifier.fillMaxSize()) {
            if (isLabBypassEnabled) {
                CoolwalkLabWarningBanner()
            }
            if (wristVoiceState != WristVoiceSessionState.Idle) {
                val voiceBanner = when (wristVoiceState) {
                    is WristVoiceSessionState.ConnectingSco -> "🎙️ Đang mở Mic đồng hồ (HFP SCO)..."
                    is WristVoiceSessionState.ListeningOnWatchMic -> "🎙️ Đang nghe Gemini (${"%.0f".format(wristVoiceState.rmsDbfs)} dBFS)..."
                    WristVoiceSessionState.QueryingGemini -> "🤖 Gemini đang xử lý..."
                    is WristVoiceSessionState.SpeakingOnWatchSpeaker -> "🔊 Đang đọc trả lời qua loa đồng hồ"
                    is WristVoiceSessionState.RunningScoLoopback -> "🧪 SCO Loopback: ${wristVoiceState.phaseLabelVi}"
                    is WristVoiceSessionState.Error -> "⚠️ ${wristVoiceState.messageVi}"
                    WristVoiceSessionState.Idle -> ""
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (wristVoiceState is WristVoiceSessionState.Error) Color(0xFF8E0000) else Color(0xFF1565C0))
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(voiceBanner, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CoolwalkNavRail(
                        clockText = clockText,
                        activeTab = activeTab,
                        themeMode = themeMode,
                        travelMode = preferredTravelMode,
                        isLabBypassEnabled = isLabBypassEnabled,
                        orientationState = orientationState,
                        doctorScoreBadge = doctorScoreBadge,
                        onSelectTab = onSelectTab,
                        onCycleThemeMode = onCycleThemeMode,
                        onCycleTravelMode = {
                            val all = TravelMode.entries
                            onSelectTravelMode(all[(all.indexOf(preferredTravelMode) + 1) % all.size])
                        },
                        onToggleLabBypass = { onToggleLabBypass(!isLabBypassEnabled) },
                        onOpenDoctor = onOpenDoctor,
                        onOpenLab = onOpenLab,
                        onTriggerWristVoice = onTriggerWristVoice,
                        onCycleOrientation = onCycleOrientation,
                        onQuickLockOrientation = onQuickLockOrientation,
                        onLongPressOrientation = { showOrientationDialog = true },
                        modifier = Modifier
                            .width(74.dp)
                            .fillMaxHeight()
                    )

                    PrimaryGnaviPane(
                        activeTab = activeTab,
                        clockText = clockText,
                        accuracyMeters = accuracyMeters,
                        isNightAmoled = isNightAmoled,
                        isWatchConnected = isWatchConnected,
                        isFollowingVehicle = isFollowingVehicle,
                        orientationState = orientationState,
                        activeManeuver = activeManeuver,
                        tripSummary = tripSummary,
                        speedKmh = speedKmh,
                        effectiveLimitKmh = effectiveLimitKmh,
                        isOverspeed = isOverspeed,
                        hazardBannerText = effectiveHazardBanner,
                        sourceMode = sourceMode,
                        averageSpeedZone = averageSpeedZone,
                        vehicleLat = vehicleLat,
                        vehicleLng = vehicleLng,
                        bearingDeg = bearingDeg,
                        routePoints = routePoints,
                        hazardPins = hazardPins,
                        savedPlaces = savedPlaces,
                        cameraController = cameraController,
                        showCompactHeaderControls = false,
                        themeMode = themeMode,
                        onCycleThemeMode = onCycleThemeMode,
                        onCycleOrientation = onCycleOrientation,
                        onQuickLockOrientation = onQuickLockOrientation,
                        onLongPressOrientation = { showOrientationDialog = true },
                        onOpenDoctor = onOpenDoctor,
                        onOpenLab = onOpenLab,
                        onOpenSpeedLimitDialog = { showSpeedLimitDialog = true },
                        onRecenterCamera = { cameraController.recenter() },
                        onLaunchSavedPlace = { place ->
                            onLaunchGoogleMapsNav(place.rawQueryOrAddress, place.preferredMode)
                        },
                        modifier = Modifier
                            .weight(0.62f)
                            .fillMaxHeight()
                    )

                    Column(
                        modifier = Modifier
                            .weight(0.38f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WatchTwinAndGatekeeperCard(
                            watchMapColorMode = watchMapColorMode,
                            watchDisplayRotation = watchDisplayRotation,
                            gatekeeperState = gatekeeperState,
                            isWatchConnected = isWatchConnected,
                            connectedWatch = connectedWatch,
                            isLabBypassEnabled = isLabBypassEnabled,
                            isOrchestratorRunning = isOrchestratorRunning,
                            activeFgsMaskDescription = activeFgsMaskDescription,
                            clockText = clockText,
                            activeManeuver = activeManeuver,
                            effectiveLimitKmh = effectiveLimitKmh,
                            speedKmh = speedKmh,
                            isOverspeed = isOverspeed,
                            hazardBannerText = effectiveHazardBanner,
                            tripSummary = tripSummary,
                            renderedWatchCard = renderedWatchCard,
                            onCycleWatchColorMode = onCycleWatchColorMode,
                            onCycleWatchRotation = onCycleWatchRotation,
                            onToggleLabBypass = onToggleLabBypass,
                            onStartRide = onStartRide,
                            onSimulateArrival = onSimulateArrival,
                            onStopRide = onStopRide,
                            onRefreshBluetooth = onRefreshBluetooth,
                            onSimulateSpeedSpike = onSimulateSpeedSpike
                        )

                        UniversalMediaCard(
                            mediaState = externalMediaState,
                            onMediaAction = onMediaAction
                        )

                        QuickDestinationAndPipCard(
                            destinationInput = destinationInput,
                            preferredTravelMode = preferredTravelMode,
                            autoPipCoexistence = autoPipCoexistence,
                            savedPlaces = savedPlaces,
                            routingStatusMessage = routingStatusMessage,
                            onDestinationInputChanged = onDestinationInputChanged,
                            onSelectTravelMode = onSelectTravelMode,
                            onToggleAutoPip = onToggleAutoPip,
                            onLaunchGoogleMapsNav = onLaunchGoogleMapsNav,
                            onLaunchWazeHandoff = onLaunchWazeHandoff,
                            onOpenAddPlaceDialog = { showAddPlaceDialog = true },
                            onDeleteSavedPlace = onDeleteSavedPlace
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrimaryGnaviPane(
                        activeTab = activeTab,
                        clockText = clockText,
                        accuracyMeters = accuracyMeters,
                        isNightAmoled = isNightAmoled,
                        isWatchConnected = isWatchConnected,
                        isFollowingVehicle = isFollowingVehicle,
                        orientationState = orientationState,
                        activeManeuver = activeManeuver,
                        tripSummary = tripSummary,
                        speedKmh = speedKmh,
                        effectiveLimitKmh = effectiveLimitKmh,
                        isOverspeed = isOverspeed,
                        hazardBannerText = effectiveHazardBanner,
                        sourceMode = sourceMode,
                        averageSpeedZone = averageSpeedZone,
                        vehicleLat = vehicleLat,
                        vehicleLng = vehicleLng,
                        bearingDeg = bearingDeg,
                        routePoints = routePoints,
                        hazardPins = hazardPins,
                        savedPlaces = savedPlaces,
                        cameraController = cameraController,
                        showCompactHeaderControls = true,
                        themeMode = themeMode,
                        onCycleThemeMode = onCycleThemeMode,
                        onCycleOrientation = onCycleOrientation,
                        onQuickLockOrientation = onQuickLockOrientation,
                        onLongPressOrientation = { showOrientationDialog = true },
                        onOpenDoctor = onOpenDoctor,
                        onOpenLab = onOpenLab,
                        onTriggerWristVoice = onTriggerWristVoice,
                        onOpenSpeedLimitDialog = { showSpeedLimitDialog = true },
                        onRecenterCamera = { cameraController.recenter() },
                        onLaunchSavedPlace = { place ->
                            onLaunchGoogleMapsNav(place.rawQueryOrAddress, place.preferredMode)
                        },
                        modifier = Modifier
                            .weight(0.60f)
                            .fillMaxWidth()
                    )

                    Column(
                        modifier = Modifier
                            .weight(0.40f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickDestinationAndPipCard(
                            destinationInput = destinationInput,
                            preferredTravelMode = preferredTravelMode,
                            autoPipCoexistence = autoPipCoexistence,
                            savedPlaces = savedPlaces,
                            routingStatusMessage = routingStatusMessage,
                            onDestinationInputChanged = onDestinationInputChanged,
                            onSelectTravelMode = onSelectTravelMode,
                            onToggleAutoPip = onToggleAutoPip,
                            onLaunchGoogleMapsNav = onLaunchGoogleMapsNav,
                            onLaunchWazeHandoff = onLaunchWazeHandoff,
                            onOpenAddPlaceDialog = { showAddPlaceDialog = true },
                            onDeleteSavedPlace = onDeleteSavedPlace
                        )

                        UniversalMediaCard(
                            mediaState = externalMediaState,
                            onMediaAction = onMediaAction
                        )

                        WatchTwinAndGatekeeperCard(
                            watchMapColorMode = watchMapColorMode,
                            watchDisplayRotation = watchDisplayRotation,
                            gatekeeperState = gatekeeperState,
                            isWatchConnected = isWatchConnected,
                            connectedWatch = connectedWatch,
                            isLabBypassEnabled = isLabBypassEnabled,
                            isOrchestratorRunning = isOrchestratorRunning,
                            activeFgsMaskDescription = activeFgsMaskDescription,
                            clockText = clockText,
                            activeManeuver = activeManeuver,
                            effectiveLimitKmh = effectiveLimitKmh,
                            speedKmh = speedKmh,
                            isOverspeed = isOverspeed,
                            hazardBannerText = effectiveHazardBanner,
                            tripSummary = tripSummary,
                            renderedWatchCard = renderedWatchCard,
                            onCycleWatchColorMode = onCycleWatchColorMode,
                            onCycleWatchRotation = onCycleWatchRotation,
                            onToggleLabBypass = onToggleLabBypass,
                            onStartRide = onStartRide,
                            onSimulateArrival = onSimulateArrival,
                            onStopRide = onStopRide,
                            onRefreshBluetooth = onRefreshBluetooth,
                            onSimulateSpeedSpike = onSimulateSpeedSpike
                        )
                    }

                    CoolwalkTabSwitcherPill(
                        activeTab = activeTab,
                        onSelectTab = onSelectTab,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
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
            onSelect = { preset ->
                onSetSpeedLimitPreset(preset)
                showSpeedLimitDialog = false
            }
        )
    }

    if (showAddPlaceDialog) {
        AddSavedPlaceDialog(
            defaultMode = preferredTravelMode,
            onDismiss = { showAddPlaceDialog = false },
            onConfirm = { title, emoji, address, mode ->
                onAddSavedPlace(title, emoji, address, mode)
                showAddPlaceDialog = false
            }
        )
    }
}

@Composable
private fun PrimaryGnaviPane(
    activeTab: CockpitViewTab,
    clockText: String,
    accuracyMeters: Int,
    isNightAmoled: Boolean,
    isWatchConnected: Boolean,
    isFollowingVehicle: Boolean,
    orientationState: OrientationUiState,
    activeManeuver: ActiveManeuverUiModel,
    tripSummary: TripSummaryMetrics,
    speedKmh: Int,
    effectiveLimitKmh: Int,
    isOverspeed: Boolean,
    hazardBannerText: String?,
    sourceMode: NavSourceMode,
    averageSpeedZone: AverageSpeedZoneInfo?,
    vehicleLat: Double,
    vehicleLng: Double,
    bearingDeg: Float,
    routePoints: List<RouteLatLng>,
    hazardPins: List<MapHazardPin>,
    savedPlaces: List<SavedPlaceUiItem>,
    cameraController: BearingLocked3DCameraController,
    showCompactHeaderControls: Boolean,
    themeMode: HudThemeMode,
    onCycleThemeMode: () -> Unit,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onLongPressOrientation: () -> Unit,
    onOpenDoctor: () -> Unit,
    onOpenLab: () -> Unit,
    onOpenSpeedLimitDialog: () -> Unit,
    onRecenterCamera: () -> Unit,
    onLaunchSavedPlace: (SavedPlaceUiItem) -> Unit,
    modifier: Modifier = Modifier,
    onTriggerWristVoice: () -> Unit = {}
) {
    val palette = LocalCoolwalkPalette.current
    val pulseTransition = rememberInfiniteTransition(label = "overspeed_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "overspeed_alpha"
    )
    val paneBorderColor = if (isOverspeed) {
        palette.speedBubbleOverspeed.copy(alpha = pulseAlpha)
    } else {
        palette.divider
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .border(width = if (isOverspeed) 3.dp else 1.dp, color = paneBorderColor, shape = RoundedCornerShape(24.dp))
            .background(if (activeTab == CockpitViewTab.TURN_BY_TURN_FOCUS) Color.Black else palette.mapCanvasBase)
    ) {
        when (activeTab) {
            CockpitViewTab.MAP_GNAVI_WAZE -> {
                // Zone 3: Full-Color MapLibre + OpenFreeMap Canvas
                GnaviWazeMapLibreCanvas(
                    isNightAmoled = isNightAmoled,
                    vehicleLat = vehicleLat,
                    vehicleLng = vehicleLng,
                    bearingDegrees = bearingDeg,
                    routePoints = routePoints,
                    hazardPins = hazardPins,
                    cameraController = cameraController,
                    modifier = Modifier.fillMaxSize()
                )

                // Zone 1 & Zone 2: Status Strip + Maneuver Card + Waze Hazard Slide-Down Pill
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Zone1StatusStrip(
                        clockText = clockText,
                        accuracyMeters = accuracyMeters,
                        isWatchConnected = isWatchConnected,
                        sourceMode = sourceMode,
                        orientationState = orientationState,
                        showCompactHeaderControls = showCompactHeaderControls,
                        themeMode = themeMode,
                        onCycleThemeMode = onCycleThemeMode,
                        onCycleOrientation = onCycleOrientation,
                        onQuickLockOrientation = onQuickLockOrientation,
                        onLongPressOrientation = onLongPressOrientation,
                        onOpenDoctor = onOpenDoctor,
                        onOpenLab = onOpenLab,
                        onTriggerWristVoice = onTriggerWristVoice
                    )

                    Zone2ManeuverCard(activeManeuver = activeManeuver)

                    AnimatedVisibility(
                        visible = !hazardBannerText.isNullOrBlank(),
                        enter = slideInVertically(initialOffsetY = { -it }),
                        exit = slideOutVertically(targetOffsetY = { -it })
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.wazeHazardBg)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = hazardBannerText.orEmpty(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    averageSpeedZone?.let { avg ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFE65100))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "🟨 AVG ${avg.recommendedSpeedKmh} km/h • Còn ${avg.remainingMeters} m (${avg.progressPercent}%)",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Right-center circular recenter button (🎯)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(palette.overlayCardBg)
                        .border(
                            width = 2.dp,
                            color = if (isFollowingVehicle) palette.etaAccentGreen else palette.routePolyline,
                            shape = CircleShape
                        )
                        .clickable(onClick = onRecenterCamera),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "🎯", fontSize = 22.sp)
                }

                // Zone 4 (Speed stack) + Zone 5 (3-column trip summary)
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Zone4SpeedStack(
                        effectiveLimitKmh = effectiveLimitKmh,
                        speedKmh = speedKmh,
                        isOverspeed = isOverspeed,
                        onOpenSpeedLimitDialog = onOpenSpeedLimitDialog
                    )
                    Zone5TripSummaryCard(
                        tripSummary = tripSummary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            CockpitViewTab.TURN_BY_TURN_FOCUS -> {
                TurnByTurnFocusPane(
                    activeManeuver = activeManeuver,
                    effectiveLimitKmh = effectiveLimitKmh,
                    speedKmh = speedKmh,
                    isOverspeed = isOverspeed,
                    tripSummary = tripSummary,
                    hazardBannerText = hazardBannerText,
                    onOpenSpeedLimitDialog = onOpenSpeedLimitDialog
                )
            }

            CockpitViewTab.STEP_AND_HAZARD_LIST -> {
                StepAndHazardListPane(
                    activeManeuver = activeManeuver,
                    hazardPins = hazardPins,
                    savedPlaces = savedPlaces,
                    onLaunchSavedPlace = onLaunchSavedPlace
                )
            }
        }
    }
}

@Composable
private fun Zone1StatusStrip(
    clockText: String,
    accuracyMeters: Int,
    isWatchConnected: Boolean,
    sourceMode: NavSourceMode,
    orientationState: OrientationUiState,
    showCompactHeaderControls: Boolean,
    themeMode: HudThemeMode,
    onCycleThemeMode: () -> Unit,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onLongPressOrientation: () -> Unit,
    onOpenDoctor: () -> Unit,
    onOpenLab: () -> Unit,
    onTriggerWristVoice: () -> Unit = {}
) {
    val palette = LocalCoolwalkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.overlayCardBg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(palette.statusGpsDot)
            )
            Text(
                text = "$clockText GPS ±${accuracyMeters}m",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.streetPillBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${sourceMode.shortBadge} • ${if (isWatchConnected) "BT🟢" else "BT⚪"}",
                    color = palette.etaAccentGreen,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (showCompactHeaderControls) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1565C0))
                        .clickable(onClick = onTriggerWristVoice)
                        .padding(horizontal = 7.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎙️", fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.streetPillBg)
                        .clickable(onClick = onOpenDoctor)
                        .padding(horizontal = 7.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🩺", fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.streetPillBg)
                        .clickable(onClick = onOpenLab)
                        .padding(horizontal = 7.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🧪", fontSize = 12.sp)
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.streetPillBg)
                        .clickable(onClick = onCycleThemeMode)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when (themeMode) {
                            HudThemeMode.AUTO -> "🌓"
                            HudThemeMode.DAY -> "☀️"
                            HudThemeMode.NIGHT -> "🌙"
                        },
                        fontSize = 12.sp
                    )
                }
                CompactOrientationButton(
                    orientationState = orientationState,
                    onClick = onCycleOrientation,
                    onDoubleClick = onQuickLockOrientation,
                    onLongClick = onLongPressOrientation
                )
            }
        }
    }
}

@Composable
private fun Zone2ManeuverCard(activeManeuver: ActiveManeuverUiModel) {
    val palette = LocalCoolwalkPalette.current
    val (glyph, fallbackLabel) = activeManeuver.maneuverType.toGlyphAndViLabel()
    val label = activeManeuver.actionLabelVi.ifBlank { fallbackLabel }

    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = glyph,
                    color = Color.White,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeManeuver.distanceText,
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = label,
                        color = palette.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.streetPillBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activeManeuver.streetName,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun Zone4SpeedStack(
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    onOpenSpeedLimitDialog: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    val bubbleColor by animateColorAsState(
        targetValue = if (isOverspeed) palette.speedBubbleOverspeed else palette.speedBubbleNormal,
        animationSpec = tween(220),
        label = "speed_bubble_color"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(palette.speedLimitFill)
                .border(5.dp, palette.speedLimitRing, CircleShape)
                .clickable(onClick = onOpenSpeedLimitDialog),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = effectiveLimitKmh.toString(),
                color = Color(0xFF111111),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(bubbleColor)
                .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = speedKmh.toString(),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "km/h",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun Zone5TripSummaryCard(
    tripSummary: TripSummaryMetrics,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryCol(
                    value = tripSummary.remainingMinutesLabel,
                    caption = "Còn lại",
                    valueColor = palette.etaAccentGreen,
                    modifier = Modifier.weight(1f)
                )
                SummaryCol(
                    value = tripSummary.remainingDistanceLabel,
                    caption = "Quãng đường",
                    valueColor = Color.White,
                    modifier = Modifier.weight(1f)
                )
                SummaryCol(
                    value = tripSummary.etaClockText,
                    caption = "Dự kiến",
                    valueColor = Color.White,
                    modifier = Modifier.weight(1f)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF2D333B))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(tripSummary.progressRatio.coerceIn(0.05f, 1f))
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.etaAccentGreen, palette.progressCyan)
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun SummaryCol(
    value: String,
    caption: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = valueColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
        Text(
            text = caption,
            color = palette.textSecondary,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun TurnByTurnFocusPane(
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    tripSummary: TripSummaryMetrics,
    hazardBannerText: String?,
    onOpenSpeedLimitDialog: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            activeManeuver.laneHints.forEachIndexed { idx, lane ->
                val highlight = idx == activeManeuver.laneHints.lastIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (highlight) palette.routePolyline else palette.streetPillBg)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(lane, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(modifier = Modifier.size(120.dp)) {
                val color = if (isOverspeed) Color(0xFFFF1744) else Color(0xFF00E676)
                val cx = size.width * 0.5f
                val path = Path().apply {
                    when (activeManeuver.maneuverType) {
                        ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.RAMP_LEFT -> {
                            moveTo(cx + 22f, size.height - 16f)
                            lineTo(cx + 22f, size.height * 0.42f)
                            lineTo(size.width * 0.22f, size.height * 0.42f)
                        }
                        ManeuverType.STRAIGHT -> {
                            moveTo(cx, size.height - 16f)
                            lineTo(cx, size.height * 0.16f)
                        }
                        else -> {
                            moveTo(cx - 22f, size.height - 16f)
                            lineTo(cx - 22f, size.height * 0.42f)
                            lineTo(size.width * 0.78f, size.height * 0.42f)
                        }
                    }
                }
                drawPath(path, color = color, style = Stroke(width = 18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val tip = when (activeManeuver.maneuverType) {
                    ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.RAMP_LEFT -> Offset(size.width * 0.22f, size.height * 0.42f)
                    ManeuverType.STRAIGHT -> Offset(cx, size.height * 0.16f)
                    else -> Offset(size.width * 0.78f, size.height * 0.42f)
                }
                drawCircle(Color.White, radius = 10f, center = tip)
            }

            Text(
                text = activeManeuver.distanceText,
                color = Color.White,
                fontSize = 44.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Text(
                text = "${activeManeuver.actionLabelVi} • ${activeManeuver.streetName}",
                color = palette.etaAccentGreen,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            if (!hazardBannerText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = hazardBannerText,
                    color = Color(0xFFFF5252),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Zone4SpeedStack(
                effectiveLimitKmh = effectiveLimitKmh,
                speedKmh = speedKmh,
                isOverspeed = isOverspeed,
                onOpenSpeedLimitDialog = onOpenSpeedLimitDialog
            )
            Zone5TripSummaryCard(tripSummary = tripSummary, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepAndHazardListPane(
    activeManeuver: ActiveManeuverUiModel,
    hazardPins: List<MapHazardPin>,
    savedPlaces: List<SavedPlaceUiItem>,
    onLaunchSavedPlace: (SavedPlaceUiItem) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1116))
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Các bước tiếp theo", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            val (glyph, fallback) = activeManeuver.maneuverType.toGlyphAndViLabel()
            Text(
                text = "$glyph ${activeManeuver.distanceText} — ${activeManeuver.actionLabelVi.ifBlank { fallback }} vào ${activeManeuver.streetName}",
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier.padding(12.dp)
            )
        }
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Text("⬆️ 1.2 km — Tiếp tục theo trục đường chính", color = palette.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
        }

        Text("Cảnh báo Waze Mod phía trước", color = Color(0xFFFF8A80), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        if (hazardPins.isEmpty()) {
            Text("Không có cảnh báo đang hoạt động", color = palette.textSecondary, fontSize = 12.sp)
        } else {
            hazardPins.forEach { pin ->
                Surface(
                    color = if (pin.isCritical) palette.wazeHazardBg.copy(alpha = 0.85f) else palette.streetPillBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${pin.label} (${String.format(Locale.US, "%.4f, %.4f", pin.lat, pin.lng)})",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        Text("Địa điểm đã lưu (1 chạm mode=l)", color = palette.etaAccentGreen, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        savedPlaces.forEach { place ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.streetPillBg)
                    .clickable { onLaunchSavedPlace(place) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${place.iconEmoji} ${place.title}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("mode=${place.preferredMode.gmapsCode} ▶", color = palette.accentMoto, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun WatchTwinAndGatekeeperCard(
    watchMapColorMode: WatchMapColorMode,
    watchDisplayRotation: WatchDisplayRotation,
    gatekeeperState: GatekeeperState,
    isWatchConnected: Boolean,
    connectedWatch: ConnectedWatchInfo?,
    isLabBypassEnabled: Boolean,
    isOrchestratorRunning: Boolean,
    activeFgsMaskDescription: String,
    clockText: String,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    hazardBannerText: String?,
    tripSummary: TripSummaryMetrics,
    renderedWatchCard: RenderedWatchTextCard?,
    onCycleWatchColorMode: () -> Unit,
    onCycleWatchRotation: () -> Unit,
    onToggleLabBypass: (Boolean) -> Unit,
    onStartRide: () -> Unit,
    onSimulateArrival: () -> Unit,
    onStopRide: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onSimulateSpeedSpike: (Int) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    val (glyph, _) = activeManeuver.maneuverType.toGlyphAndViLabel()

    Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("WATCH TWIN (410×502)", color = palette.etaAccentGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = gatekeeperState.name,
                    color = if (isWatchConnected) palette.etaAccentGreen else palette.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Scaled AMOLED bezel preview
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .border(2.dp, Color(0xFF2D333B), RoundedCornerShape(16.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("🟢 $clockText GPS  •  ${watchDisplayRotation.degrees}°", color = Color(0xFF00E676), fontSize = 10.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                if (renderedWatchCard != null) {
                    Text(renderedWatchCard.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    renderedWatchCard.bodyLines.forEach { line ->
                        Text(
                            text = line,
                            color = if (line.contains("🟥") || line.contains("QUÁ TỐC ĐỘ")) Color(0xFFFF8A80) else Color(0xFFE2E8F0),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                } else {
                    Text("$glyph ${activeManeuver.distanceText} ${activeManeuver.actionLabelVi}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("[${activeManeuver.streetName}]", color = Color(0xFFB0BEC5), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!hazardBannerText.isNullOrBlank()) {
                        Text("🟥 $hazardBannerText", color = Color(0xFFFF5252), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        text = if (watchMapColorMode == WatchMapColorMode.MONO_TACTICAL_ASCII) {
                            "===> [L:$effectiveLimitKmh] [$speedKmh km/h]"
                        } else {
                            "🟨🟦⬜ ⭕$effectiveLimitKmh ${if (isOverspeed) "🔴" else "🔵"}$speedKmh km/h"
                        },
                        color = if (isOverspeed) Color(0xFFFF5252) else Color.White,
                        fontSize = 10.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = "🟢${tripSummary.remainingMinutesLabel} | ${tripSummary.remainingDistanceLabel} | ${tripSummary.etaClockText}",
                        color = Color(0xFF00E676),
                        fontSize = 10.sp,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onCycleWatchColorMode,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(
                        text = when (watchMapColorMode) {
                            WatchMapColorMode.CHROMATIC_EMOJI_GNAVI -> "Chroma"
                            WatchMapColorMode.MONO_TACTICAL_ASCII -> "ASCII"
                            WatchMapColorMode.FULL_COLOR_RASTER_410X502 -> "Raster"
                        },
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }
                OutlinedButton(
                    onClick = onCycleWatchRotation,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text("Watch ${watchDisplayRotation.degrees}°", color = Color.White, fontSize = 11.sp)
                }
            }

            Text(
                text = if (isWatchConnected && connectedWatch != null) {
                    "⌚ ${connectedWatch.deviceName} • FGS: ${if (isOrchestratorRunning) activeFgsMaskDescription else "0% Pin"}"
                } else {
                    "⌚ Chưa nối BT • FGS: ${if (isOrchestratorRunning) activeFgsMaskDescription else "0% Pin chờ"}"
                },
                color = palette.textSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lab Override", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Switch(checked = isLabBypassEnabled, onCheckedChange = onToggleLabBypass)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onStartRide,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Start", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                Button(
                    onClick = onSimulateArrival,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentMoto),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Đích 5s", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                Button(
                    onClick = onStopRide,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.speedBubbleOverspeed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("0% Pin", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { onSimulateSpeedSpike(68) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("⚡ 68/50", color = Color(0xFFFF5252), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onSimulateSpeedSpike(29) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("↺ 29 km/h", color = palette.etaAccentGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = onRefreshBluetooth,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Quét BT", color = Color.White, fontSize = 11.sp) }
            }
        }
    }
}

@Composable
private fun QuickDestinationAndPipCard(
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
    onDeleteSavedPlace: (Long) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    val clipboard = LocalClipboardManager.current

    Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ZERO-API NAVIGATION (mode=${preferredTravelMode.gmapsCode})", color = palette.accentMoto, fontSize = 12.sp, fontWeight = FontWeight.Bold)

            OutlinedTextField(
                value = destinationInput,
                onValueChange = onDestinationInputChanged,
                placeholder = { Text("Link maps.app.goo.gl, geo:, địa chỉ...", fontSize = 12.sp, color = palette.textSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = palette.routePolyline,
                    unfocusedBorderColor = palette.divider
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
                    modifier = Modifier.heightIn(min = 56.dp)
                ) { Text("📋 Dán", color = Color.White, fontSize = 12.sp) }

                Button(
                    onClick = { onLaunchGoogleMapsNav(destinationInput, preferredTravelMode) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                ) { Text("🚀 Đi ngay", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                OutlinedButton(
                    onClick = { onLaunchWazeHandoff(destinationInput) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 56.dp)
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
private fun UniversalMediaCard(
    mediaState: ExternalMediaState?,
    onMediaAction: (MediaAction) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "🎵 ${mediaState?.appLabel ?: "Universal Media"} • MediaSession",
                color = palette.progressCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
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
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                ) { Text("⏮", fontSize = 18.sp) }
                Button(
                    onClick = { onMediaAction(MediaAction.PLAY_PAUSE) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.streetPillBg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                ) { Text(if (mediaState?.isPlaying == true) "⏸" else "▶", fontSize = 18.sp, color = Color.White) }
                OutlinedButton(
                    onClick = { onMediaAction(MediaAction.NEXT) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                ) { Text("⏭", fontSize = 18.sp) }
            }
        }
    }
}

@Composable
private fun CoolwalkNavRail(
    clockText: String,
    activeTab: CockpitViewTab,
    themeMode: HudThemeMode,
    travelMode: TravelMode,
    isLabBypassEnabled: Boolean,
    orientationState: OrientationUiState,
    doctorScoreBadge: String,
    onSelectTab: (CockpitViewTab) -> Unit,
    onCycleThemeMode: () -> Unit,
    onCycleTravelMode: () -> Unit,
    onToggleLabBypass: () -> Unit,
    onOpenDoctor: () -> Unit,
    onOpenLab: () -> Unit,
    onTriggerWristVoice: () -> Unit,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onLongPressOrientation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(22.dp), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(clockText, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                RailIconBtn("🗺️", activeTab == CockpitViewTab.MAP_GNAVI_WAZE) { onSelectTab(CockpitViewTab.MAP_GNAVI_WAZE) }
                RailIconBtn("↱", activeTab == CockpitViewTab.TURN_BY_TURN_FOCUS) { onSelectTab(CockpitViewTab.TURN_BY_TURN_FOCUS) }
                RailIconBtn("☰", activeTab == CockpitViewTab.STEP_AND_HAZARD_LIST) { onSelectTab(CockpitViewTab.STEP_AND_HAZARD_LIST) }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RailChipBtn("🎙️ Voice", Color(0xFF1565C0), Color.White, onTriggerWristVoice)
                RailChipBtn("🩺$doctorScoreBadge", palette.streetPillBg, palette.etaAccentGreen, onOpenDoctor)
                RailChipBtn("🧪 Lab", if (isLabBypassEnabled) palette.warningBannerBg else palette.streetPillBg, if (isLabBypassEnabled) Color.Black else Color.White, onOpenLab)
                RailChipBtn(if (travelMode == TravelMode.TWO_WHEELER) "🛵 l" else travelMode.gmapsCode, palette.accentMoto, Color.Black, onCycleTravelMode)
                RailChipBtn(
                    when (themeMode) {
                        HudThemeMode.AUTO -> "🌓"
                        HudThemeMode.DAY -> "☀️"
                        HudThemeMode.NIGHT -> "🌙"
                    },
                    palette.streetPillBg,
                    Color.White,
                    onCycleThemeMode
                )
                CompactOrientationButton(
                    orientationState = orientationState,
                    onClick = onCycleOrientation,
                    onDoubleClick = onQuickLockOrientation,
                    onLongClick = onLongPressOrientation
                )
            }
        }
    }
}

@Composable
private fun RailIconBtn(icon: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalCoolwalkPalette.current
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) palette.routePolyline else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(icon, fontSize = 20.sp, color = Color.White)
    }
}

@Composable
private fun RailChipBtn(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg)
    }
}

@Composable
private fun CoolwalkTabSwitcherPill(
    activeTab: CockpitViewTab,
    onSelectTab: (CockpitViewTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(22.dp), modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                CockpitViewTab.MAP_GNAVI_WAZE to "🗺️ Map",
                CockpitViewTab.TURN_BY_TURN_FOCUS to "↱ Turn",
                CockpitViewTab.STEP_AND_HAZARD_LIST to "☰ List"
            ).forEach { (tab, label) ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) palette.routePolyline else palette.streetPillBg)
                        .clickable { onSelectTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = Color.White, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactOrientationButton(
    orientationState: OrientationUiState,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    val badge = when {
        orientationState.isSpeedLocked -> "⚡${orientationState.lockedDegreesSnapshot ?: 0}°"
        orientationState.isQuickLocked -> "🔒${orientationState.lockedDegreesSnapshot ?: 0}°"
        else -> orientationState.selectedMode.shortLabel
    }
    Box(
        modifier = Modifier
            .widthIn(min = 56.dp)
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (orientationState.isSpeedLocked || orientationState.isQuickLocked) palette.accentMoto else palette.streetPillBg)
            .combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "↻$badge",
            color = if (orientationState.isSpeedLocked || orientationState.isQuickLocked) Color.Black else palette.etaAccentGreen,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

@Composable
private fun CoolwalkLabWarningBanner() {
    val palette = LocalCoolwalkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.warningBannerBg)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = "⚠️ LAB OVERRIDE ĐANG BẬT — Cho phép chạy FGS không cần đồng hồ BT",
            color = palette.warningBannerFg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CoolwalkOrientationDialog(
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Xoay 4 hướng (0°/90°/180°/270°)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                OrientationMode.entries.forEach { mode ->
                    val selected = state.selectedMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) palette.routePolyline.copy(alpha = 0.3f) else palette.streetPillBg)
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (mode == OrientationMode.LOCK_REVERSE_PORTRAIT_180) "180° (USB ▲) — ${mode.degreesLabel}" else "${mode.shortLabel} — ${mode.degreesLabel}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(mode.descriptionVi, color = palette.textSecondary, fontSize = 10.sp)
                        }
                        if (selected) Text("✓", color = palette.etaAccentGreen, fontWeight = FontWeight.Bold)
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
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Đóng")
                }
            }
        }
    }
}

@Composable
private fun SpeedLimitPresetDialog(
    currentLimit: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chọn giới hạn tốc độ (km/h)", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                SPEED_LIMIT_PRESETS_VN.chunked(3).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { preset ->
                            Button(
                                onClick = { onSelect(preset) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (preset == currentLimit) palette.speedBubbleOverspeed else palette.streetPillBg
                                ),
                                modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                            ) {
                                Text("$preset", fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                            }
                        }
                        repeat(3 - row.size) { Spacer(modifier = Modifier.weight(1f)) }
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
private fun AddSavedPlaceDialog(
    defaultMode: TravelMode,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, TravelMode) -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    var title by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("⭐") }
    var address by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Thêm địa điểm yêu thích", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tên (vd: Công ty)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emoji,
                    onValueChange = { emoji = it.take(2) },
                    label = { Text("Emoji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Link GG Maps / tọa độ / địa chỉ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text("Hủy", color = Color.White)
                    }
                    Button(
                        onClick = {
                            if (title.isNotBlank() && address.isNotBlank()) {
                                onConfirm(title.trim(), emoji.ifBlank { "⭐" }, address.trim(), defaultMode)
                            }
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text("Lưu")
                    }
                }
            }
        }
    }
}

private fun formatCurrentClock(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
