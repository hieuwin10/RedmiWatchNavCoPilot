package com.redmiwatch.navcopilot.hud.cockpit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redmiwatch.navcopilot.core.contract.WristVoiceSessionState
import com.redmiwatch.navcopilot.core.model.AverageSpeedZoneInfo
import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ConnectedWatchInfo
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.GeminiWatchCard
import com.redmiwatch.navcopilot.core.model.HazardAlert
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
import com.redmiwatch.navcopilot.hud.model.RideTrackUiItem
import com.redmiwatch.navcopilot.hud.model.SavedPlaceUiItem
import com.redmiwatch.navcopilot.hud.model.toGlyphAndViLabel
import com.redmiwatch.navcopilot.hud.orientation.OrientationMode
import com.redmiwatch.navcopilot.hud.orientation.OrientationUiState
import com.redmiwatch.navcopilot.hud.theme.LocalCoolwalkPalette
import com.redmiwatch.navcopilot.map.engine.camera.BearingLocked3DCameraController
import com.redmiwatch.navcopilot.map.engine.compose.GnaviWazeMapLibreCanvas
import com.redmiwatch.navcopilot.map.engine.style.MapHazardPin
import com.redmiwatch.navcopilot.map.engine.style.RouteLatLng
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    doctorScoreBadge: String = "0/10",
    onOpenDoctor: () -> Unit = {},
    onOpenLab: () -> Unit = {},
    wristVoiceState: WristVoiceSessionState = WristVoiceSessionState.Idle,
    onTriggerWristVoice: () -> Unit = {},
    micRmsDbfs: Float = -60f,
    activeAlerts: List<HazardAlert> = emptyList(),
    activeGeminiCard: GeminiWatchCard? = null,
    rideTracks: List<RideTrackUiItem> = emptyList(),
    layer2PreviewPngBytes: ByteArray? = null,
    doctorBlockedCount: Int = 0,
    nextManeuverType: ManeuverType? = null,
    onLaunchGeminiDestination: (String) -> Unit = {},
    onDeleteRideTrack: (Long) -> Unit = {},
    onGenerateWatchRasterPreview: () -> Unit = {},
    onSelectWatchRotation: (WatchDisplayRotation) -> Unit = { onCycleWatchRotation() },
    onSelectWatchColorMode: (WatchMapColorMode) -> Unit = { onCycleWatchColorMode() }
) {
    val palette = LocalCoolwalkPalette.current
    val cameraController = remember { BearingLocked3DCameraController() }
    val isFollowingVehicle by cameraController.isFollowingVehicle.collectAsState()

    var showOrientationDialog by remember { mutableStateOf(false) }
    var showSpeedLimitDialog by remember { mutableStateOf(false) }
    var showAddPlaceDialog by remember { mutableStateOf(false) }
    var clockText by remember { mutableStateOf(formatCurrentClock()) }
    var nightElapsedSeconds by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatCurrentClock()
            delay(15_000L)
        }
    }

    LaunchedEffect(isNightAmoled) {
        nightElapsedSeconds = 0L
        if (isNightAmoled) {
            while (true) {
                delay(15_000L)
                nightElapsedSeconds += 15L
            }
        }
    }

    val (burnDx, burnDy) = computeAntiBurnInOffsetDp(nightElapsedSeconds, isNightAmoled)

    val effectiveLimitKmh = speedTelemetry?.effectiveLimitKmh ?: configuredSpeedLimitKmh
    val speedKmh = speedTelemetry?.speedKmh ?: 29
    val accuracyMeters = speedTelemetry?.horizontalAccuracyMeters?.toInt() ?: 3
    val isOverspeed = speedTelemetry?.isOverspeed == true
    val vehicleLat = speedTelemetry?.latitude?.takeIf { it != 0.0 } ?: routePoints.firstOrNull()?.lat ?: 10.7505
    val vehicleLng = speedTelemetry?.longitude?.takeIf { it != 0.0 } ?: routePoints.firstOrNull()?.lng ?: 106.6664
    val bearingDeg = speedTelemetry?.bearingDegrees ?: 52f
    val cleanDoctorBadge = doctorScoreBadge.replace("🩺", "").trim().ifBlank { "OK" }
    val isAudioDucking = wristVoiceState is WristVoiceSessionState.ConnectingSco ||
        wristVoiceState is WristVoiceSessionState.ListeningOnWatchMic ||
        wristVoiceState is WristVoiceSessionState.SpeakingOnWatchSpeaker ||
        wristVoiceState is WristVoiceSessionState.RunningScoLoopback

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
        val layoutClass = resolveCockpitLayoutClass(maxWidth.value, maxHeight.value)

        Column(modifier = Modifier.fillMaxSize()) {
            if (isLabBypassEnabled) {
                CoolwalkLabWarningBanner()
            }

            WristGeminiVoiceBanner(
                wristVoiceState = wristVoiceState,
                micRmsDbfs = micRmsDbfs,
                activeGeminiCard = activeGeminiCard,
                onLaunchDestination = onLaunchGeminiDestination
            )

            if (doctorBlockedCount > 0 &&
                (layoutClass == CockpitLayoutClass.PHONE_PORTRAIT || layoutClass == CockpitLayoutClass.TABLET_PORTRAIT)
            ) {
                DoctorReadinessNudgePill(
                    blockedCount = doctorBlockedCount,
                    onOpenDoctor = onOpenDoctor
                )
            }

            when (layoutClass) {
                CockpitLayoutClass.TABLET_LANDSCAPE, CockpitLayoutClass.PHONE_LANDSCAPE -> {
                    val isTablet = layoutClass == CockpitLayoutClass.TABLET_LANDSCAPE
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
                            doctorScoreBadge = cleanDoctorBadge,
                            onSelectTab = onSelectTab,
                            onCycleThemeMode = onCycleThemeMode,
                            onCycleTravelMode = {
                                val all = TravelMode.entries
                                onSelectTravelMode(all[(all.indexOf(preferredTravelMode) + 1) % all.size])
                            },
                            onOpenDoctor = onOpenDoctor,
                            onOpenLab = onOpenLab,
                            onTriggerWristVoice = onTriggerWristVoice,
                            onCycleOrientation = onCycleOrientation,
                            onQuickLockOrientation = onQuickLockOrientation,
                            onLongPressOrientation = { showOrientationDialog = true },
                            modifier = Modifier
                                .width(if (isTablet) 76.dp else 66.dp)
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
                            nextManeuverType = nextManeuverType,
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
                            activeAlerts = activeAlerts,
                            rideTracks = rideTracks,
                            savedPlaces = savedPlaces,
                            cameraController = cameraController,
                            showCompactHeaderControls = false,
                            showDoctorLabChipsInHeader = false,
                            themeMode = themeMode,
                            burnDxDp = burnDx,
                            burnDyDp = burnDy,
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
                            onDeleteRideTrack = onDeleteRideTrack,
                            modifier = Modifier
                                .weight(if (isTablet) 0.62f else 0.60f)
                                .fillMaxHeight()
                        )

                        Column(
                            modifier = Modifier
                                .weight(if (isTablet) 0.38f else 0.40f)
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
                                layer2PreviewPngBytes = layer2PreviewPngBytes,
                                collapseLabControlsByDefault = false,
                                onCycleWatchColorMode = onCycleWatchColorMode,
                                onSelectWatchColorMode = onSelectWatchColorMode,
                                onCycleWatchRotation = onCycleWatchRotation,
                                onSelectWatchRotation = onSelectWatchRotation,
                                onToggleLabBypass = onToggleLabBypass,
                                onStartRide = onStartRide,
                                onSimulateArrival = onSimulateArrival,
                                onStopRide = onStopRide,
                                onRefreshBluetooth = onRefreshBluetooth,
                                onSimulateSpeedSpike = onSimulateSpeedSpike,
                                onGenerateWatchRasterPreview = onGenerateWatchRasterPreview
                            )

                            UniversalMediaCard(
                                mediaState = externalMediaState,
                                isAudioDucking = isAudioDucking,
                                onMediaAction = onMediaAction,
                                compact = !isTablet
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
                }

                CockpitLayoutClass.TABLET_PORTRAIT -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                            nextManeuverType = nextManeuverType,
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
                            activeAlerts = activeAlerts,
                            rideTracks = rideTracks,
                            savedPlaces = savedPlaces,
                            cameraController = cameraController,
                            showCompactHeaderControls = true,
                            showDoctorLabChipsInHeader = true,
                            themeMode = themeMode,
                            burnDxDp = burnDx,
                            burnDyDp = burnDy,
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
                            onDeleteRideTrack = onDeleteRideTrack,
                            modifier = Modifier
                                .weight(0.60f)
                                .fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier
                                .weight(0.40f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.44f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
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
                                    layer2PreviewPngBytes = layer2PreviewPngBytes,
                                    collapseLabControlsByDefault = true,
                                    onCycleWatchColorMode = onCycleWatchColorMode,
                                onSelectWatchColorMode = onSelectWatchColorMode,
                                    onCycleWatchRotation = onCycleWatchRotation,
                                onSelectWatchRotation = onSelectWatchRotation,
                                    onToggleLabBypass = onToggleLabBypass,
                                    onStartRide = onStartRide,
                                    onSimulateArrival = onSimulateArrival,
                                    onStopRide = onStopRide,
                                    onRefreshBluetooth = onRefreshBluetooth,
                                    onSimulateSpeedSpike = onSimulateSpeedSpike,
                                    onGenerateWatchRasterPreview = onGenerateWatchRasterPreview
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(0.56f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UniversalMediaCard(
                                    mediaState = externalMediaState,
                                    isAudioDucking = isAudioDucking,
                                    onMediaAction = onMediaAction,
                                    compact = true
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

                        CoolwalkBottomDock(
                            activeTab = activeTab,
                            showVoiceLabel = true,
                            onSelectTab = onSelectTab,
                            onTriggerWristVoice = onTriggerWristVoice,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                CockpitLayoutClass.PHONE_PORTRAIT -> {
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
                            nextManeuverType = nextManeuverType,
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
                            activeAlerts = activeAlerts,
                            rideTracks = rideTracks,
                            savedPlaces = savedPlaces,
                            cameraController = cameraController,
                            showCompactHeaderControls = true,
                            showDoctorLabChipsInHeader = false,
                            themeMode = themeMode,
                            burnDxDp = burnDx,
                            burnDyDp = burnDy,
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
                            onDeleteRideTrack = onDeleteRideTrack,
                            modifier = Modifier
                                .weight(0.62f)
                                .fillMaxWidth()
                        )

                        Column(
                            modifier = Modifier
                                .weight(0.38f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PhoneQuickUtilityStrip(
                                doctorBadge = cleanDoctorBadge,
                                doctorBlockedCount = doctorBlockedCount,
                                isLabBypassEnabled = isLabBypassEnabled,
                                preferredTravelMode = preferredTravelMode,
                                isWatchConnected = isWatchConnected,
                                onOpenDoctor = onOpenDoctor,
                                onOpenLab = onOpenLab,
                                onCycleTravelMode = {
                                    val all = TravelMode.entries
                                    onSelectTravelMode(all[(all.indexOf(preferredTravelMode) + 1) % all.size])
                                },
                                onRefreshBluetooth = onRefreshBluetooth
                            )

                            UniversalMediaCard(
                                mediaState = externalMediaState,
                                isAudioDucking = isAudioDucking,
                                onMediaAction = onMediaAction,
                                compact = true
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
                                layer2PreviewPngBytes = layer2PreviewPngBytes,
                                collapseLabControlsByDefault = true,
                                onCycleWatchColorMode = onCycleWatchColorMode,
                                onSelectWatchColorMode = onSelectWatchColorMode,
                                onCycleWatchRotation = onCycleWatchRotation,
                                onSelectWatchRotation = onSelectWatchRotation,
                                onToggleLabBypass = onToggleLabBypass,
                                onStartRide = onStartRide,
                                onSimulateArrival = onSimulateArrival,
                                onStopRide = onStopRide,
                                onRefreshBluetooth = onRefreshBluetooth,
                                onSimulateSpeedSpike = onSimulateSpeedSpike,
                                onGenerateWatchRasterPreview = onGenerateWatchRasterPreview
                            )
                        }

                        CoolwalkBottomDock(
                            activeTab = activeTab,
                            showVoiceLabel = false,
                            onSelectTab = onSelectTab,
                            onTriggerWristVoice = onTriggerWristVoice,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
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
private fun DoctorReadinessNudgePill(blockedCount: Int, onOpenDoctor: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF3E2723))
            .clickable(onClick = onOpenDoctor)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "🩺 Còn $blockedCount quyền bắt buộc chưa bật",
            color = Color(0xFFFFD54F),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text("Mở Doctor →", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun PhoneQuickUtilityStrip(
    doctorBadge: String,
    doctorBlockedCount: Int,
    isLabBypassEnabled: Boolean,
    preferredTravelMode: TravelMode,
    isWatchConnected: Boolean,
    onOpenDoctor: () -> Unit,
    onOpenLab: () -> Unit,
    onCycleTravelMode: () -> Unit,
    onRefreshBluetooth: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        QuickUtilityChip(
            label = "🩺 Doctor $doctorBadge",
            bg = if (doctorBlockedCount > 0) Color(0xFF4A2511) else palette.overlayCardBg,
            fg = if (doctorBlockedCount > 0) Color(0xFFFFD54F) else palette.etaAccentGreen,
            onClick = onOpenDoctor
        )
        QuickUtilityChip(
            label = "🧪 Lab",
            bg = if (isLabBypassEnabled) palette.warningBannerBg else palette.overlayCardBg,
            fg = if (isLabBypassEnabled) palette.warningBannerFg else Color.White,
            onClick = onOpenLab
        )
        QuickUtilityChip(
            label = when (preferredTravelMode) {
                TravelMode.TWO_WHEELER -> "🛵 l"
                TravelMode.CAR -> "🚗 d"
                TravelMode.WALK -> "🚶 w"
                TravelMode.BICYCLE -> "🚲 b"
            },
            bg = palette.accentMoto,
            fg = Color.Black,
            onClick = onCycleTravelMode
        )
        QuickUtilityChip(
            label = if (isWatchConnected) "⌚ Đã nối" else "⌚ Chờ BT",
            bg = if (isWatchConnected) Color(0xFF0E2A1E) else palette.overlayCardBg,
            fg = if (isWatchConnected) palette.etaAccentGreen else palette.textSecondary,
            onClick = onRefreshBluetooth
        )
    }
}

@Composable
private fun QuickUtilityChip(
    label: String,
    bg: Color,
    fg: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
    nextManeuverType: ManeuverType?,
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
    activeAlerts: List<HazardAlert>,
    rideTracks: List<RideTrackUiItem>,
    savedPlaces: List<SavedPlaceUiItem>,
    cameraController: BearingLocked3DCameraController,
    showCompactHeaderControls: Boolean,
    showDoctorLabChipsInHeader: Boolean,
    themeMode: HudThemeMode,
    burnDxDp: Float,
    burnDyDp: Float,
    onCycleThemeMode: () -> Unit,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onLongPressOrientation: () -> Unit,
    onOpenDoctor: () -> Unit,
    onOpenLab: () -> Unit,
    onOpenSpeedLimitDialog: () -> Unit,
    onRecenterCamera: () -> Unit,
    onLaunchSavedPlace: (SavedPlaceUiItem) -> Unit,
    onDeleteRideTrack: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    val pulseTransition = rememberInfiniteTransition(label = "overspeed_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.28f,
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

                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = burnDxDp.dp, y = burnDyDp.dp)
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
                        showDoctorLabChips = showDoctorLabChipsInHeader,
                        themeMode = themeMode,
                        onCycleThemeMode = onCycleThemeMode,
                        onCycleOrientation = onCycleOrientation,
                        onQuickLockOrientation = onQuickLockOrientation,
                        onLongPressOrientation = onLongPressOrientation,
                        onOpenDoctor = onOpenDoctor,
                        onOpenLab = onOpenLab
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
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = hazardBannerText.orEmpty(),
                                color = Color.White,
                                fontSize = 12.sp,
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

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = burnDxDp.dp, y = burnDyDp.dp)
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

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(x = burnDxDp.dp, y = burnDyDp.dp)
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
                    burnDxDp = burnDxDp,
                    burnDyDp = burnDyDp,
                    onOpenSpeedLimitDialog = onOpenSpeedLimitDialog
                )
            }

            CockpitViewTab.STEP_AND_HAZARD_LIST -> {
                StepAndHazardListPane(
                    activeManeuver = activeManeuver,
                    nextManeuverType = nextManeuverType,
                    activeAlerts = activeAlerts,
                    hazardPins = hazardPins,
                    rideTracks = rideTracks,
                    savedPlaces = savedPlaces,
                    onLaunchSavedPlace = onLaunchSavedPlace,
                    onDeleteRideTrack = onDeleteRideTrack,
                    onOpenLab = onOpenLab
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
    showDoctorLabChips: Boolean,
    themeMode: HudThemeMode,
    onCycleThemeMode: () -> Unit,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onLongPressOrientation: () -> Unit,
    onOpenDoctor: () -> Unit,
    onOpenLab: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.overlayCardBg)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(palette.statusGpsDot)
            )
            Text(
                text = "$clockText • GPS ±${accuracyMeters}m",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.streetPillBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = sourceMode.shortBadge,
                    color = palette.etaAccentGreen,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.streetPillBg)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (isWatchConnected) "⌚BT🟢" else "⌚BT⚪",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        if (showCompactHeaderControls) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showDoctorLabChips) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.streetPillBg)
                            .clickable(onClick = onOpenDoctor)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("🩺", fontSize = 13.sp) }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.streetPillBg)
                            .clickable(onClick = onOpenLab)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("🧪", fontSize = 13.sp) }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.streetPillBg)
                        .clickable(onClick = onCycleThemeMode)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when (themeMode) {
                            HudThemeMode.AUTO -> "🌓"
                            HudThemeMode.DAY -> "☀️"
                            HudThemeMode.NIGHT -> "🌙"
                        },
                        fontSize = 13.sp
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
    val (_, fallbackLabel) = activeManeuver.maneuverType.toGlyphAndViLabel()
    val label = activeManeuver.actionLabelVi.ifBlank { fallbackLabel }

    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.streetPillBg),
                    contentAlignment = Alignment.Center
                ) {
                    ManeuverVectorIcon(
                        maneuver = activeManeuver.maneuverType,
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeManeuver.distanceText,
                        color = Color.White,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = label,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(palette.streetPillBg)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activeManeuver.streetName,
                    color = Color.White,
                    fontSize = 13.sp,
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
                .size(54.dp)
                .clip(CircleShape)
                .background(palette.speedLimitFill)
                .border(5.dp, palette.speedLimitRing, CircleShape)
                .clickable(onClick = onOpenSpeedLimitDialog),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = effectiveLimitKmh.toString(),
                color = Color(0xFF111111),
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(bubbleColor)
                .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = speedKmh.toString(),
                    color = Color.White,
                    fontSize = 21.sp,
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
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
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
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
        Text(
            text = caption,
            color = palette.textSecondary,
            fontSize = 9.5.sp,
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
    burnDxDp: Float,
    burnDyDp: Float,
    onOpenSpeedLimitDialog: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    val lanes = activeManeuver.recommendedLanes.ifEmpty {
        activeManeuver.laneHints.mapIndexed { idx, g ->
            com.redmiwatch.navcopilot.hud.model.LaneUiItem(g, isRecommended = idx == activeManeuver.laneHints.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .offset(x = burnDxDp.dp, y = burnDyDp.dp)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            lanes.forEach { lane ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (lane.isRecommended) palette.routePolyline else palette.streetPillBg)
                        .border(
                            width = if (lane.isRecommended) 1.5.dp else 0.dp,
                            color = if (lane.isRecommended) Color.White else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        lane.glyph,
                        color = if (lane.isRecommended) Color.White else palette.textSecondary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ManeuverVectorIcon(
                maneuver = activeManeuver.maneuverType,
                tint = if (isOverspeed) Color(0xFFFF1744) else Color(0xFF00E676),
                modifier = Modifier.size(136.dp)
            )
            Text(
                text = activeManeuver.distanceText,
                color = Color.White,
                fontSize = 44.sp,
                fontWeight = FontWeight.ExtraBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF1F2937))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(tripSummary.progressRatio.coerceIn(0.08f, 1f))
                        .fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(palette.etaAccentGreen, palette.progressCyan)))
                )
            }
            Text(
                text = "${activeManeuver.actionLabelVi} • ${activeManeuver.streetName}",
                color = palette.etaAccentGreen,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!hazardBannerText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.wazeHazardBg)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = hazardBannerText,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
    nextManeuverType: ManeuverType?,
    activeAlerts: List<HazardAlert>,
    hazardPins: List<MapHazardPin>,
    rideTracks: List<RideTrackUiItem>,
    savedPlaces: List<SavedPlaceUiItem>,
    onLaunchSavedPlace: (SavedPlaceUiItem) -> Unit,
    onDeleteRideTrack: (Long) -> Unit,
    onOpenLab: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1116))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Bước rẽ hiện tại", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ManeuverVectorIcon(activeManeuver.maneuverType, palette.etaAccentGreen, Modifier.size(34.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${activeManeuver.distanceText} — ${activeManeuver.actionLabelVi}",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(activeManeuver.streetName, color = palette.textSecondary, fontSize = 12.sp)
                }
            }
        }

        if (nextManeuverType != null) {
            val (_, nextLabel) = nextManeuverType.toGlyphAndViLabel()
            Surface(color = palette.streetPillBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ManeuverVectorIcon(nextManeuverType, Color(0xFFCBD5E1), Modifier.size(26.dp))
                    Text("Sau đó: $nextLabel", color = Color(0xFFE2E8F0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Text("Cảnh báo Waze Mod / WYN phía trước", color = Color(0xFFFF8A80), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (activeAlerts.isNotEmpty()) {
            activeAlerts.forEach { alert ->
                Surface(
                    color = if (alert.isCritical) palette.wazeHazardBg.copy(alpha = 0.85f) else palette.streetPillBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${alert.emoji} ${alert.shortTitleVi}${alert.speedLimitKmh?.let { " • $it km/h" }.orEmpty()}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        alert.distanceMeters?.let { dist ->
                            Text(
                                text = formatDistanceCompact(dist.toFloat()),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        } else if (hazardPins.isNotEmpty()) {
            hazardPins.forEach { pin ->
                Surface(
                    color = if (pin.isCritical) palette.wazeHazardBg.copy(alpha = 0.7f) else palette.streetPillBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = pin.label,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        } else {
            Text("Chưa có cảnh báo trực tiếp nào phía trước.", color = palette.textSecondary, fontSize = 12.sp)
        }

        Text("Lịch sử hành trình GNSS / .GPX", color = palette.progressCyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (rideTracks.isEmpty()) {
            Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Chưa có bản ghi GNSS / .GPX nào được lưu.", color = palette.textSecondary, fontSize = 12.sp)
                    OutlinedButton(onClick = onOpenLab, modifier = Modifier.heightIn(min = 44.dp)) {
                        Text("📂 Mở Lab nhập .GPX / Health Connect", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            rideTracks.forEach { track ->
                Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(track.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${formatDistanceCompact(track.totalDistanceMeters)} • ${formatTrackDurationVi(track.startTimeEpochMs, track.endTimeEpochMs)} • TB ${"%.0f".format(track.avgSpeedKmh)} / Max ${"%.0f".format(track.maxSpeedKmh)} km/h • ${track.pointCount} điểm",
                                color = palette.textSecondary,
                                fontSize = 10.5.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Text(
                            text = "✕",
                            color = palette.textSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clickable { onDeleteRideTrack(track.id) }
                                .padding(start = 10.dp)
                        )
                    }
                }
            }
        }

        Text("Địa điểm đã lưu (1 chạm mode=l)", color = palette.etaAccentGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        savedPlaces.forEach { place ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.streetPillBg)
                    .clickable { onLaunchSavedPlace(place) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${place.iconEmoji} ${place.title}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("mode=${place.preferredMode.gmapsCode} ▶", color = palette.accentMoto, fontWeight = FontWeight.Bold, fontSize = 11.sp)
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
    layer2PreviewPngBytes: ByteArray?,
    collapseLabControlsByDefault: Boolean,
    onCycleWatchColorMode: () -> Unit,
    onSelectWatchColorMode: (WatchMapColorMode) -> Unit,
    onCycleWatchRotation: () -> Unit,
    onSelectWatchRotation: (WatchDisplayRotation) -> Unit,
    onToggleLabBypass: (Boolean) -> Unit,
    onStartRide: () -> Unit,
    onSimulateArrival: () -> Unit,
    onStopRide: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onSimulateSpeedSpike: (Int) -> Unit,
    onGenerateWatchRasterPreview: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    var labExpanded by remember(collapseLabControlsByDefault, isLabBypassEnabled) {
        mutableStateOf(!collapseLabControlsByDefault || isLabBypassEnabled)
    }

    Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("WATCH TWIN (410×502)", color = palette.etaAccentGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = gatekeeperState.name,
                    color = if (isWatchConnected) palette.etaAccentGreen else palette.textSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            RedmiWatchTwinFrame(
                watchMapColorMode = watchMapColorMode,
                watchDisplayRotation = watchDisplayRotation,
                clockText = clockText,
                activeManeuver = activeManeuver,
                effectiveLimitKmh = effectiveLimitKmh,
                speedKmh = speedKmh,
                isOverspeed = isOverspeed,
                hazardBannerText = hazardBannerText,
                tripSummary = tripSummary,
                renderedWatchCard = renderedWatchCard,
                layer2PreviewPngBytes = layer2PreviewPngBytes,
                onRequestRasterPreview = onGenerateWatchRasterPreview,
                onTapRotateWatch = onCycleWatchRotation
            )

            // Clean 2-mode watch UI selector (zero emoji-grid / zero ASCII)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    WatchMapColorMode.FULL_COLOR_RASTER_410X502 to "🗺️ Bản đồ 410×502",
                    WatchMapColorMode.CHROMATIC_EMOJI_GNAVI to "🔔 Thông báo gọn"
                ).forEach { (mode, label) ->
                    val selected = if (mode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
                        watchMapColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502
                    } else {
                        watchMapColorMode != WatchMapColorMode.FULL_COLOR_RASTER_410X502
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.routePolyline else palette.streetPillBg)
                            .clickable { onSelectWatchColorMode(mode) }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // Direct 4-way watch rotation selector [0° | 90° | 180° | 270°]
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                WatchDisplayRotation.entries.forEach { rot ->
                    val selected = watchDisplayRotation == rot
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.etaAccentGreen else palette.streetPillBg)
                            .clickable { onSelectWatchRotation(rot) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${rot.degrees}°",
                            color = if (selected) Color.Black else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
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

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onStartRide,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.routePolyline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Start", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                Button(
                    onClick = onGenerateWatchRasterPreview,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00695C)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.25f).heightIn(min = 48.dp)
                ) { Text("⌚ Gửi Map", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                Button(
                    onClick = onStopRide,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.speedBubbleOverspeed),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("0% Pin", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.streetPillBg)
                    .clickable { labExpanded = !labExpanded }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🧪 Điều khiển Lab nhanh", color = palette.warningBannerBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(if (labExpanded) "▲ Thu gọn" else "▼ Mở rộng", color = Color.White, fontSize = 10.sp)
            }

            AnimatedVisibility(visible = labExpanded, enter = expandVertically(), exit = shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Lab Override (Chạy không BT)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Switch(checked = isLabBypassEnabled, onCheckedChange = onToggleLabBypass)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = onSimulateArrival,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accentMoto),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("Đích 5s", color = Color.Black, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { onSimulateSpeedSpike(68) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("⚡ 68/50", color = Color(0xFFFF5252), fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { onSimulateSpeedSpike(29) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) { Text("↺ 29", color = palette.etaAccentGreen, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
                    }
                    OutlinedButton(
                        onClick = onRefreshBluetooth,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp)
                    ) { Text("↻ Quét lại Bluetooth đồng hồ", color = Color.White, fontSize = 11.sp) }
                }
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
                Text(clockText, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                RailIconBtn("🗺️", activeTab == CockpitViewTab.MAP_GNAVI_WAZE) { onSelectTab(CockpitViewTab.MAP_GNAVI_WAZE) }
                RailIconBtn("↱", activeTab == CockpitViewTab.TURN_BY_TURN_FOCUS) { onSelectTab(CockpitViewTab.TURN_BY_TURN_FOCUS) }
                RailIconBtn("☰", activeTab == CockpitViewTab.STEP_AND_HAZARD_LIST) { onSelectTab(CockpitViewTab.STEP_AND_HAZARD_LIST) }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RailChipBtn("🎙️", "Voice", Color(0xFF1565C0), Color.White, onTriggerWristVoice)
                RailChipBtn("🩺", doctorScoreBadge, palette.streetPillBg, palette.etaAccentGreen, onOpenDoctor)
                RailChipBtn("🧪", "Lab", if (isLabBypassEnabled) palette.warningBannerBg else palette.streetPillBg, if (isLabBypassEnabled) Color.Black else Color.White, onOpenLab)
                RailChipBtn(
                    if (travelMode == TravelMode.TWO_WHEELER) "🛵" else "🚗",
                    travelMode.gmapsCode,
                    palette.accentMoto,
                    Color.Black,
                    onCycleTravelMode
                )
                RailChipBtn(
                    when (themeMode) {
                        HudThemeMode.AUTO -> "🌓"
                        HudThemeMode.DAY -> "☀️"
                        HudThemeMode.NIGHT -> "🌙"
                    },
                    "",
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
            .size(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) palette.routePolyline else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(icon, fontSize = 20.sp, color = Color.White)
    }
}

@Composable
private fun RailChipBtn(emoji: String, caption: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(56.dp)
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(emoji, fontSize = 12.sp, color = fg, maxLines = 1)
        if (caption.isNotBlank()) {
            Text(caption, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
        }
    }
}

@Composable
private fun CoolwalkBottomDock(
    activeTab: CockpitViewTab,
    showVoiceLabel: Boolean,
    onSelectTab: (CockpitViewTab) -> Unit,
    onTriggerWristVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalCoolwalkPalette.current
    Surface(color = palette.overlayCardBg, shape = RoundedCornerShape(22.dp), modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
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
                    Text(
                        label,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }

            if (showVoiceLabel) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1565C0))
                        .clickable(onClick = onTriggerWristVoice)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎙️ Gemini", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1565C0))
                        .border(1.5.dp, Color(0xFF60A5FA), CircleShape)
                        .clickable(onClick = onTriggerWristVoice),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎙️", fontSize = 20.sp)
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
        orientationState.selectedMode == OrientationMode.LOCK_REVERSE_PORTRAIT_180 -> "180°▲"
        else -> orientationState.selectedMode.shortLabel
    }
    Box(
        modifier = Modifier
            .widthIn(min = 54.dp)
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (orientationState.isSpeedLocked || orientationState.isQuickLocked) palette.accentMoto else palette.streetPillBg)
            .combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick, onLongClick = onLongClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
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

private fun formatCurrentClock(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
