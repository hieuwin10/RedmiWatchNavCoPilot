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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ImageBitmap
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
import com.redmiwatch.navcopilot.core.model.GnaviIncidentReportType
import com.redmiwatch.navcopilot.core.model.HazardAlert
import com.redmiwatch.navcopilot.hud.gnavi.GnaviIncidentReportDialog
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
import com.redmiwatch.navcopilot.hud.model.LaneUiItem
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

private enum class PhoneCompanionTab(val label: String) {
    WATCH_MAP("Map Đồng hồ"),
    DESTINATION("Điểm đến"),
    MEDIA_TOOLS("Nhạc & Tiện ích")
}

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
    onSelectWatchColorMode: (WatchMapColorMode) -> Unit = { onCycleWatchColorMode() },
    isStandby: Boolean = false,
    layer2PreviewBitmap: ImageBitmap? = null,
    watchMapFeedbackMessage: String? = null,
    activeTransportLabel: String = "Stock Mi Fitness",
    musicHudTitle: String? = null,
    musicHudSubtitle: String? = null,
    isDemoPreviewEnabled: Boolean = false,
    onToggleDemoPreview: (Boolean) -> Unit = {},
    onPushQuickWatchCard: () -> Unit = {},
    watchKbBadgeText: String? = null,
    onReportIncident: ((GnaviIncidentReportType) -> Unit)? = null,
    onOpenWatchCustomize: (() -> Unit)? = null
) {
    val palette = LocalCoolwalkPalette.current
    val cameraController = remember { BearingLocked3DCameraController() }
    val isFollowingVehicle by cameraController.isFollowingVehicle.collectAsState()

    var showOrientationDialog by remember { mutableStateOf(false) }
    var showSpeedLimitDialog by remember { mutableStateOf(false) }
    var showAddPlaceDialog by remember { mutableStateOf(false) }
    var showWatchFullscreen by remember { mutableStateOf(false) }
    var showIncidentDialog by remember { mutableStateOf(false) }
    var isMapFullscreen by remember { mutableStateOf(false) }
    var phonePanelTab by remember { mutableStateOf(PhoneCompanionTab.WATCH_MAP) }
    var watchSurfaceTab by remember(watchMapColorMode) {
        mutableStateOf(
            if (watchMapColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
                WatchTwinSurfaceTab.MAP_410X502
            } else {
                WatchTwinSurfaceTab.HYPEROS_CARD
            }
        )
    }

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
    val effectiveStandby = isStandby && !isDemoPreviewEnabled
    val effectiveLimitKmh = speedTelemetry?.effectiveLimitKmh ?: configuredSpeedLimitKmh
    val speedKmhDisplay: Int? = when {
        speedTelemetry != null -> speedTelemetry.speedKmh
        isDemoPreviewEnabled || isLabBypassEnabled -> 29
        else -> null
    }
    val watchSpeedKmh = speedKmhDisplay ?: 0
    val accuracyMeters = speedTelemetry?.horizontalAccuracyMeters?.toInt()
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
        isOverspeed && speedKmhDisplay != null -> "QUÁ TỐC ĐỘ $speedKmhDisplay/$effectiveLimitKmh km/h — GIẢM TỐC!"
        !effectiveStandby && !hazardBannerText.isNullOrBlank() -> hazardBannerText
        else -> null
    }

    val onSelectWatchSurface: (WatchTwinSurfaceTab) -> Unit = { tab ->
        watchSurfaceTab = tab
        when (tab) {
            WatchTwinSurfaceTab.MAP_410X502 -> onSelectWatchColorMode(WatchMapColorMode.FULL_COLOR_RASTER_410X502)
            WatchTwinSurfaceTab.HYPEROS_CARD -> onSelectWatchColorMode(WatchMapColorMode.CHROMATIC_EMOJI_GNAVI)
            WatchTwinSurfaceTab.MUSIC_HUD -> Unit
        }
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
                CoolwalkLabWarningBanner(onOpenLab = onOpenLab)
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
                            doctorBlockedCount = doctorBlockedCount,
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
                                .width(if (isTablet) 78.dp else 68.dp)
                                .fillMaxHeight()
                        )

                        PrimaryGnaviPane(
                            activeTab = activeTab,
                            clockText = clockText,
                            accuracyMeters = accuracyMeters,
                            isNightAmoled = isNightAmoled,
                            isWatchConnected = isWatchConnected,
                            isFollowingVehicle = isFollowingVehicle,
                            isStandby = effectiveStandby,
                            isDemoPreviewEnabled = isDemoPreviewEnabled,
                            isMapFullscreen = false,
                            showFullscreenToggle = false,
                            orientationState = orientationState,
                            activeManeuver = activeManeuver,
                            nextManeuverType = nextManeuverType,
                            tripSummary = tripSummary,
                            speedKmhDisplay = speedKmhDisplay,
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
                            onToggleFullscreen = {},
                            onToggleDemoPreview = onToggleDemoPreview,
                            onCycleThemeMode = onCycleThemeMode,
                            onCycleOrientation = onCycleOrientation,
                            onQuickLockOrientation = onQuickLockOrientation,
                            onLongPressOrientation = { showOrientationDialog = true },
                            onOpenDoctor = onOpenDoctor,
                            onOpenLab = onOpenLab,
                            onOpenSpeedLimitDialog = { showSpeedLimitDialog = true },
                            onRecenterCamera = { cameraController.recenter() },
                            onOpenIncidentDialog = if (onReportIncident != null) ({ showIncidentDialog = true }) else null,
                            onLaunchSavedPlace = { place ->
                                onLaunchGoogleMapsNav(place.rawQueryOrAddress, place.preferredMode)
                            },
                            onDeleteRideTrack = onDeleteRideTrack,
                            modifier = Modifier
                                .weight(if (isTablet) 0.60f else 0.58f)
                                .fillMaxHeight()
                        )

                        Column(
                            modifier = Modifier
                                .weight(if (isTablet) 0.40f else 0.42f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WatchTwinAndGatekeeperCard(
                                surfaceTab = watchSurfaceTab,
                                watchMapColorMode = watchMapColorMode,
                                watchDisplayRotation = watchDisplayRotation,
                                gatekeeperState = gatekeeperState,
                                isWatchConnected = isWatchConnected,
                                connectedWatch = connectedWatch,
                                isOrchestratorRunning = isOrchestratorRunning,
                                activeTransportLabel = activeTransportLabel,
                                feedbackMessage = watchMapFeedbackMessage,
                                isNightAmoled = isNightAmoled,
                                isStandby = effectiveStandby,
                                isDemoPreviewEnabled = isDemoPreviewEnabled,
                                clockText = clockText,
                                activeManeuver = activeManeuver,
                                effectiveLimitKmh = effectiveLimitKmh,
                                speedKmh = watchSpeedKmh,
                                isOverspeed = isOverspeed,
                                hazardBannerText = effectiveHazardBanner,
                                tripSummary = tripSummary,
                                renderedWatchCard = renderedWatchCard,
                                layer2PreviewBitmap = layer2PreviewBitmap,
                                layer2PreviewPngBytes = layer2PreviewPngBytes,
                                musicHudTitle = musicHudTitle,
                                musicHudSubtitle = musicHudSubtitle,
                                onSelectSurfaceTab = onSelectWatchSurface,
                                onSelectWatchRotation = onSelectWatchRotation,
                                onCycleWatchRotation = onCycleWatchRotation,
                                onExpandWatchMap = { showWatchFullscreen = true },
                                onStartRide = onStartRide,
                                onStopRide = onStopRide,
                                onRefreshBluetooth = onRefreshBluetooth,
                                onGenerateWatchRasterPreview = onGenerateWatchRasterPreview,
                                onPushQuickWatchCard = onPushQuickWatchCard,
                                onToggleDemoPreview = onToggleDemoPreview,
                                onOpenLab = onOpenLab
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
                            isStandby = effectiveStandby,
                            isDemoPreviewEnabled = isDemoPreviewEnabled,
                            isMapFullscreen = isMapFullscreen,
                            showFullscreenToggle = true,
                            orientationState = orientationState,
                            activeManeuver = activeManeuver,
                            nextManeuverType = nextManeuverType,
                            tripSummary = tripSummary,
                            speedKmhDisplay = speedKmhDisplay,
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
                            onToggleFullscreen = { isMapFullscreen = !isMapFullscreen },
                            onToggleDemoPreview = onToggleDemoPreview,
                            onCycleThemeMode = onCycleThemeMode,
                            onCycleOrientation = onCycleOrientation,
                            onQuickLockOrientation = onQuickLockOrientation,
                            onLongPressOrientation = { showOrientationDialog = true },
                            onOpenDoctor = onOpenDoctor,
                            onOpenLab = onOpenLab,
                            onOpenSpeedLimitDialog = { showSpeedLimitDialog = true },
                            onRecenterCamera = { cameraController.recenter() },
                            onOpenIncidentDialog = if (onReportIncident != null) ({ showIncidentDialog = true }) else null,
                            onLaunchSavedPlace = { place ->
                                onLaunchGoogleMapsNav(place.rawQueryOrAddress, place.preferredMode)
                            },
                            onDeleteRideTrack = onDeleteRideTrack,
                            modifier = Modifier
                                .weight(if (isMapFullscreen) 1f else 0.56f)
                                .fillMaxWidth()
                        )

                        if (!isMapFullscreen) {
                            Row(
                                modifier = Modifier
                                    .weight(0.44f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(0.47f)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    WatchTwinAndGatekeeperCard(
                                        surfaceTab = watchSurfaceTab,
                                        watchMapColorMode = watchMapColorMode,
                                        watchDisplayRotation = watchDisplayRotation,
                                        gatekeeperState = gatekeeperState,
                                        isWatchConnected = isWatchConnected,
                                        connectedWatch = connectedWatch,
                                        isOrchestratorRunning = isOrchestratorRunning,
                                        activeTransportLabel = activeTransportLabel,
                                        feedbackMessage = watchMapFeedbackMessage,
                                        isNightAmoled = isNightAmoled,
                                        isStandby = effectiveStandby,
                                        isDemoPreviewEnabled = isDemoPreviewEnabled,
                                        clockText = clockText,
                                        activeManeuver = activeManeuver,
                                        effectiveLimitKmh = effectiveLimitKmh,
                                        speedKmh = watchSpeedKmh,
                                        isOverspeed = isOverspeed,
                                        hazardBannerText = effectiveHazardBanner,
                                        tripSummary = tripSummary,
                                        renderedWatchCard = renderedWatchCard,
                                        layer2PreviewBitmap = layer2PreviewBitmap,
                                        layer2PreviewPngBytes = layer2PreviewPngBytes,
                                        musicHudTitle = musicHudTitle,
                                        musicHudSubtitle = musicHudSubtitle,
                                        onSelectSurfaceTab = onSelectWatchSurface,
                                        onSelectWatchRotation = onSelectWatchRotation,
                                        onCycleWatchRotation = onCycleWatchRotation,
                                        onExpandWatchMap = { showWatchFullscreen = true },
                                        onStartRide = onStartRide,
                                        onStopRide = onStopRide,
                                        onRefreshBluetooth = onRefreshBluetooth,
                                        onGenerateWatchRasterPreview = onGenerateWatchRasterPreview,
                                        onPushQuickWatchCard = onPushQuickWatchCard,
                                        onToggleDemoPreview = onToggleDemoPreview,
                                        onOpenLab = onOpenLab
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(0.53f)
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
                            isStandby = effectiveStandby,
                            isDemoPreviewEnabled = isDemoPreviewEnabled,
                            isMapFullscreen = isMapFullscreen,
                            showFullscreenToggle = true,
                            orientationState = orientationState,
                            activeManeuver = activeManeuver,
                            nextManeuverType = nextManeuverType,
                            tripSummary = tripSummary,
                            speedKmhDisplay = speedKmhDisplay,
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
                            onToggleFullscreen = { isMapFullscreen = !isMapFullscreen },
                            onToggleDemoPreview = onToggleDemoPreview,
                            onCycleThemeMode = onCycleThemeMode,
                            onCycleOrientation = onCycleOrientation,
                            onQuickLockOrientation = onQuickLockOrientation,
                            onLongPressOrientation = { showOrientationDialog = true },
                            onOpenDoctor = onOpenDoctor,
                            onOpenLab = onOpenLab,
                            onOpenSpeedLimitDialog = { showSpeedLimitDialog = true },
                            onRecenterCamera = { cameraController.recenter() },
                            onOpenIncidentDialog = if (onReportIncident != null) ({ showIncidentDialog = true }) else null,
                            onLaunchSavedPlace = { place ->
                                onLaunchGoogleMapsNav(place.rawQueryOrAddress, place.preferredMode)
                            },
                            onDeleteRideTrack = onDeleteRideTrack,
                            modifier = Modifier
                                .weight(if (isMapFullscreen) 1f else 0.50f)
                                .fillMaxWidth()
                        )

                        if (!isMapFullscreen) {
                            Column(
                                modifier = Modifier
                                    .weight(0.50f)
                                    .fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Glove-friendly 3-tab companion switcher (Watch Map is DEFAULT)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PhoneCompanionTab.entries.forEach { tab ->
                                        val selected = phonePanelTab == tab
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (selected) palette.chipSelectedBg else palette.overlayCardBg)
                                                .border(
                                                    width = 1.dp,
                                                    color = if (selected) palette.chipSelectedBg else palette.cardBorder,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .clickable { phonePanelTab = tab }
                                                .padding(horizontal = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = tab.label,
                                                color = if (selected) palette.chipSelectedFg else palette.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    when (phonePanelTab) {
                                        PhoneCompanionTab.WATCH_MAP -> {
                                            WatchTwinAndGatekeeperCard(
                                                surfaceTab = watchSurfaceTab,
                                                watchMapColorMode = watchMapColorMode,
                                                watchDisplayRotation = watchDisplayRotation,
                                                gatekeeperState = gatekeeperState,
                                                isWatchConnected = isWatchConnected,
                                                connectedWatch = connectedWatch,
                                                isOrchestratorRunning = isOrchestratorRunning,
                                                activeTransportLabel = activeTransportLabel,
                                                feedbackMessage = watchMapFeedbackMessage,
                                                isNightAmoled = isNightAmoled,
                                                isStandby = effectiveStandby,
                                                isDemoPreviewEnabled = isDemoPreviewEnabled,
                                                clockText = clockText,
                                                activeManeuver = activeManeuver,
                                                effectiveLimitKmh = effectiveLimitKmh,
                                                speedKmh = watchSpeedKmh,
                                                isOverspeed = isOverspeed,
                                                hazardBannerText = effectiveHazardBanner,
                                                tripSummary = tripSummary,
                                                renderedWatchCard = renderedWatchCard,
                                                layer2PreviewBitmap = layer2PreviewBitmap,
                                                layer2PreviewPngBytes = layer2PreviewPngBytes,
                                                musicHudTitle = musicHudTitle,
                                                musicHudSubtitle = musicHudSubtitle,
                                                onSelectSurfaceTab = onSelectWatchSurface,
                                                onSelectWatchRotation = onSelectWatchRotation,
                                                onCycleWatchRotation = onCycleWatchRotation,
                                                onExpandWatchMap = { showWatchFullscreen = true },
                                                onStartRide = onStartRide,
                                                onStopRide = onStopRide,
                                                onRefreshBluetooth = onRefreshBluetooth,
                                                onGenerateWatchRasterPreview = onGenerateWatchRasterPreview,
                                                onPushQuickWatchCard = onPushQuickWatchCard,
                                                onToggleDemoPreview = onToggleDemoPreview,
                                                onOpenLab = onOpenLab
                                            )
                                        }

                                        PhoneCompanionTab.DESTINATION -> {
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

                                        PhoneCompanionTab.MEDIA_TOOLS -> {
                                            UniversalMediaCard(
                                                mediaState = externalMediaState,
                                                isAudioDucking = isAudioDucking,
                                                onMediaAction = onMediaAction,
                                                compact = true
                                            )
                                            PhoneQuickUtilityStrip(
                                                doctorBadge = cleanDoctorBadge,
                                                doctorBlockedCount = doctorBlockedCount,
                                                isLabBypassEnabled = isLabBypassEnabled,
                                                isDemoPreviewEnabled = isDemoPreviewEnabled,
                                                preferredTravelMode = preferredTravelMode,
                                                isWatchConnected = isWatchConnected,
                                                onOpenDoctor = onOpenDoctor,
                                                onOpenLab = onOpenLab,
                                                onToggleDemoPreview = { onToggleDemoPreview(!isDemoPreviewEnabled) },
                                                onCycleTravelMode = {
                                                    val all = TravelMode.entries
                                                    onSelectTravelMode(all[(all.indexOf(preferredTravelMode) + 1) % all.size])
                                                },
                                                onRefreshBluetooth = onRefreshBluetooth
                                            )
                                        }
                                    }
                                }
                            }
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

    if (showWatchFullscreen) {
        WatchMapFullscreenDialog(
            watchMapColorMode = watchMapColorMode,
            watchDisplayRotation = watchDisplayRotation,
            isNightAmoled = isNightAmoled,
            isStandby = effectiveStandby,
            clockText = clockText,
            activeManeuver = activeManeuver,
            effectiveLimitKmh = effectiveLimitKmh,
            speedKmh = watchSpeedKmh,
            isOverspeed = isOverspeed,
            hazardBannerText = effectiveHazardBanner,
            tripSummary = tripSummary,
            renderedWatchCard = renderedWatchCard,
            layer2PreviewBitmap = layer2PreviewBitmap,
            layer2PreviewPngBytes = layer2PreviewPngBytes,
            activeTransportLabel = activeTransportLabel,
            feedbackMessage = watchMapFeedbackMessage,
            onDismiss = { showWatchFullscreen = false },
            onSelectRotation = onSelectWatchRotation,
            onToggleTheme = onCycleThemeMode,
            onExportOrPushMap = onGenerateWatchRasterPreview
        )
    }

    if (showIncidentDialog && onReportIncident != null) {
        GnaviIncidentReportDialog(
            onDismiss = { showIncidentDialog = false },
            onReport = { incident ->
                showIncidentDialog = false
                onReportIncident(incident)
            }
        )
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
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Còn $blockedCount quyền bắt buộc chưa bật",
            color = Color(0xFFFFD54F),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text("Mở Doctor →", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun PhoneQuickUtilityStrip(
    doctorBadge: String,
    doctorBlockedCount: Int,
    isLabBypassEnabled: Boolean,
    isDemoPreviewEnabled: Boolean,
    preferredTravelMode: TravelMode,
    isWatchConnected: Boolean,
    onOpenDoctor: () -> Unit,
    onOpenLab: () -> Unit,
    onToggleDemoPreview: () -> Unit,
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
            label = "Doctor $doctorBadge",
            bg = if (doctorBlockedCount > 0) Color(0xFF4A2511) else palette.overlayCardBg,
            fg = if (doctorBlockedCount > 0) Color(0xFFFFD54F) else palette.etaAccentGreen,
            borderColor = palette.cardBorder,
            onClick = onOpenDoctor
        )
        QuickUtilityChip(
            label = "Mở Lab",
            bg = if (isLabBypassEnabled) palette.warningBannerBg else palette.overlayCardBg,
            fg = if (isLabBypassEnabled) palette.warningBannerFg else palette.textPrimary,
            borderColor = palette.cardBorder,
            onClick = onOpenLab
        )
        QuickUtilityChip(
            label = if (isDemoPreviewEnabled) "Tắt Demo" else "Xem Demo",
            bg = if (isDemoPreviewEnabled) palette.routePolyline else palette.overlayCardBg,
            fg = if (isDemoPreviewEnabled) Color.White else palette.textPrimary,
            borderColor = palette.cardBorder,
            onClick = onToggleDemoPreview
        )
        QuickUtilityChip(
            label = preferredTravelMode.displayNameVi,
            bg = palette.accentMoto,
            fg = Color.Black,
            borderColor = Color.Transparent,
            onClick = onCycleTravelMode
        )
        QuickUtilityChip(
            label = if (isWatchConnected) "BT Đã nối" else "Quét BT",
            bg = if (isWatchConnected) palette.etaAccentGreen.copy(alpha = 0.2f) else palette.overlayCardBg,
            fg = if (isWatchConnected) palette.etaAccentGreen else palette.textSecondary,
            borderColor = palette.cardBorder,
            onClick = onRefreshBluetooth
        )
    }
}

@Composable
private fun QuickUtilityChip(
    label: String,
    bg: Color,
    fg: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun OverspeedBorderOverlay(isOverspeed: Boolean, modifier: Modifier = Modifier) {
    if (!isOverspeed) return
    val palette = LocalCoolwalkPalette.current
    val pulseTransition = rememberInfiniteTransition(label = "overspeed_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "overspeed_alpha"
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .border(3.5.dp, palette.speedBubbleOverspeed.copy(alpha = pulseAlpha), RoundedCornerShape(24.dp))
    )
}

@Composable
private fun PrimaryGnaviPane(
    activeTab: CockpitViewTab,
    clockText: String,
    accuracyMeters: Int?,
    isNightAmoled: Boolean,
    isWatchConnected: Boolean,
    isFollowingVehicle: Boolean,
    isStandby: Boolean,
    isDemoPreviewEnabled: Boolean,
    isMapFullscreen: Boolean,
    showFullscreenToggle: Boolean,
    orientationState: OrientationUiState,
    activeManeuver: ActiveManeuverUiModel,
    nextManeuverType: ManeuverType?,
    tripSummary: TripSummaryMetrics,
    speedKmhDisplay: Int?,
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
    onToggleFullscreen: () -> Unit,
    onToggleDemoPreview: (Boolean) -> Unit,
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
    modifier: Modifier = Modifier,
    onOpenIncidentDialog: (() -> Unit)? = null
) {
    val palette = LocalCoolwalkPalette.current

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .border(width = 1.dp, color = palette.cardBorder, shape = RoundedCornerShape(24.dp))
            .background(if (activeTab == CockpitViewTab.TURN_BY_TURN_FOCUS) Color.Black else palette.mapCanvasBase)
    ) {
        when (activeTab) {
            CockpitViewTab.MAP_GNAVI_WAZE -> {
                GnaviWazeMapLibreCanvas(
                    isNightAmoled = isNightAmoled,
                    vehicleLat = vehicleLat,
                    vehicleLng = vehicleLng,
                    bearingDegrees = bearingDeg,
                    routePoints = if (isStandby) emptyList() else routePoints,
                    hazardPins = if (isStandby) emptyList() else hazardPins,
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
                        isMapFullscreen = isMapFullscreen,
                        showFullscreenToggle = showFullscreenToggle,
                        orientationState = orientationState,
                        showCompactHeaderControls = showCompactHeaderControls,
                        showDoctorLabChips = showDoctorLabChipsInHeader,
                        themeMode = themeMode,
                        onToggleFullscreen = onToggleFullscreen,
                        onCycleThemeMode = onCycleThemeMode,
                        onCycleOrientation = onCycleOrientation,
                        onQuickLockOrientation = onQuickLockOrientation,
                        onLongPressOrientation = onLongPressOrientation,
                        onOpenDoctor = onOpenDoctor,
                        onOpenLab = onOpenLab
                    )

                    if (isStandby && !isDemoPreviewEnabled) {
                        StandbyBannerCard(onEnableDemo = { onToggleDemoPreview(true) })
                    } else {
                        Zone2ManeuverCard(activeManeuver = activeManeuver)
                    }

                    AnimatedVisibility(
                        visible = !hazardBannerText.isNullOrBlank(),
                        enter = slideInVertically(initialOffsetY = { -it }),
                        exit = slideOutVertically(targetOffsetY = { -it })
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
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

                    if (!isStandby) {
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
                                    text = "AVG ${avg.recommendedSpeedKmh} km/h • Còn ${avg.remainingMeters} m (${avg.progressPercent}%)",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = burnDxDp.dp, y = burnDyDp.dp)
                        .padding(end = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenIncidentDialog != null) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.wazeHazardBg)
                                .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                .clickable(onClick = onOpenIncidentDialog),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "🚨",
                                fontSize = 20.sp
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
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
                        HudRecenterIcon(
                            tint = if (isFollowingVehicle) palette.etaAccentGreen else palette.routePolyline,
                            modifier = Modifier.size(24.dp)
                        )
                    }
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
                        speedKmhDisplay = speedKmhDisplay,
                        isOverspeed = isOverspeed,
                        onOpenSpeedLimitDialog = onOpenSpeedLimitDialog
                    )
                    if (!isStandby) {
                        Zone5TripSummaryCard(
                            tripSummary = tripSummary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            CockpitViewTab.TURN_BY_TURN_FOCUS -> {
                TurnByTurnFocusPane(
                    clockText = clockText,
                    isWatchConnected = isWatchConnected,
                    themeMode = themeMode,
                    orientationState = orientationState,
                    activeManeuver = activeManeuver,
                    effectiveLimitKmh = effectiveLimitKmh,
                    speedKmhDisplay = speedKmhDisplay,
                    isOverspeed = isOverspeed,
                    isStandby = isStandby,
                    tripSummary = tripSummary,
                    hazardBannerText = hazardBannerText,
                    burnDxDp = burnDxDp,
                    burnDyDp = burnDyDp,
                    onOpenSpeedLimitDialog = onOpenSpeedLimitDialog,
                    onCycleThemeMode = onCycleThemeMode,
                    onCycleOrientation = onCycleOrientation,
                    onQuickLockOrientation = onQuickLockOrientation,
                    onLongPressOrientation = onLongPressOrientation
                )
            }

            CockpitViewTab.STEP_AND_HAZARD_LIST -> {
                StepAndHazardListPane(
                    activeManeuver = activeManeuver,
                    nextManeuverType = nextManeuverType,
                    activeAlerts = activeAlerts,
                    hazardPins = if (isStandby) emptyList() else hazardPins,
                    rideTracks = rideTracks,
                    savedPlaces = savedPlaces,
                    onLaunchSavedPlace = onLaunchSavedPlace,
                    onDeleteRideTrack = onDeleteRideTrack,
                    onOpenLab = onOpenLab
                )
            }
        }

        // Only runs rememberInfiniteTransition while overspeed is actively true.
        OverspeedBorderOverlay(isOverspeed = isOverspeed)
    }
}

@Composable
private fun StandbyBannerCard(onEnableDemo: () -> Unit) {
    val palette = LocalCoolwalkPalette.current
    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Sẵn sàng dẫn đường",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "Mở Google Maps / Waze hoặc chọn điểm đến nhanh",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.routePolyline)
                    .clickable(onClick = onEnableDemo)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Xem Demo", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Zone1StatusStrip(
    clockText: String,
    accuracyMeters: Int?,
    isWatchConnected: Boolean,
    sourceMode: NavSourceMode,
    isMapFullscreen: Boolean,
    showFullscreenToggle: Boolean,
    orientationState: OrientationUiState,
    showCompactHeaderControls: Boolean,
    showDoctorLabChips: Boolean,
    themeMode: HudThemeMode,
    onToggleFullscreen: () -> Unit,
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
            .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 9.dp, vertical = 5.dp),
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
                    .background(if (accuracyMeters != null) palette.statusGpsDot else palette.textSecondary)
            )
            Text(
                text = if (accuracyMeters != null) "$clockText • ±${accuracyMeters}m" else clockText,
                color = palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(palette.streetPillBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = sourceMode.shortBadge,
                    color = palette.etaAccentGreen,
                    fontSize = 9.5.sp,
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    HudWatchIcon(
                        tint = if (isWatchConnected) palette.etaAccentGreen else palette.textSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = if (isWatchConnected) "BT" else "--",
                        color = if (isWatchConnected) palette.etaAccentGreen else palette.textSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        if (showCompactHeaderControls) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showDoctorLabChips) {
                    HeaderIconBtn(onClick = onOpenDoctor) {
                        HudDoctorIcon(palette.textPrimary, Modifier.size(18.dp))
                    }
                    HeaderIconBtn(onClick = onOpenLab) {
                        HudLabIcon(palette.textPrimary, Modifier.size(18.dp))
                    }
                }
                HeaderIconBtn(onClick = onCycleThemeMode) {
                    HudThemeIcon(themeMode, palette.textPrimary, Modifier.size(18.dp))
                }
                if (showFullscreenToggle) {
                    HeaderIconBtn(onClick = onToggleFullscreen) {
                        HudFullscreenIcon(isMapFullscreen, palette.textPrimary, Modifier.size(18.dp))
                    }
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
private fun HeaderIconBtn(onClick: () -> Unit, content: @Composable () -> Unit) {
    val palette = LocalCoolwalkPalette.current
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.streetPillBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun Zone2ManeuverCard(activeManeuver: ActiveManeuverUiModel) {
    val palette = LocalCoolwalkPalette.current
    val (_, fallbackLabel) = activeManeuver.maneuverType.toGlyphAndViLabel()
    val label = activeManeuver.actionLabelVi.ifBlank { fallbackLabel }

    Surface(
        color = palette.maneuverCardBg,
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
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.maneuverStreetPillBg),
                    contentAlignment = Alignment.Center
                ) {
                    ManeuverVectorIcon(
                        maneuver = activeManeuver.maneuverType,
                        tint = palette.maneuverCardFg,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeManeuver.distanceText,
                        color = palette.maneuverCardFg,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Text(
                        text = label,
                        color = palette.maneuverCardSubFg,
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
                    .background(palette.maneuverStreetPillBg)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activeManeuver.streetName,
                    color = palette.maneuverCardFg,
                    fontSize = 13.5.sp,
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
    speedKmhDisplay: Int?,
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
                .border(2.5.dp, Color.White.copy(alpha = 0.90f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = speedKmhDisplay?.toString() ?: "--",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = "km/h",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 9.5.sp,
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
        modifier = modifier.border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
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
                    valueColor = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                SummaryCol(
                    value = tripSummary.etaClockText,
                    caption = "Dự kiến",
                    valueColor = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(palette.divider)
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
            fontSize = 15.5.sp,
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
    clockText: String,
    isWatchConnected: Boolean,
    themeMode: HudThemeMode,
    orientationState: OrientationUiState,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmhDisplay: Int?,
    isOverspeed: Boolean,
    isStandby: Boolean,
    tripSummary: TripSummaryMetrics,
    hazardBannerText: String?,
    burnDxDp: Float,
    burnDyDp: Float,
    onOpenSpeedLimitDialog: () -> Unit,
    onCycleThemeMode: () -> Unit,
    onCycleOrientation: () -> Unit,
    onQuickLockOrientation: () -> Unit,
    onLongPressOrientation: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current
    val lanes = activeManeuver.recommendedLanes.ifEmpty {
        activeManeuver.laneHints.mapIndexed { idx, g ->
            LaneUiItem(g, isRecommended = idx == activeManeuver.laneHints.lastIndex)
        }
    }
    val turnApproachRatio = computeTurnApproachProgress(activeManeuver.distanceMeters)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .offset(x = burnDxDp.dp, y = burnDyDp.dp)
            .padding(12.dp)
    ) {
        val compactLandscape = maxHeight < 420.dp

        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            // Compact top status bar preserved in Focus mode
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(clockText, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                    Box(
                        modifier = Modifier.size(9.dp).clip(CircleShape)
                            .background(if (isWatchConnected) Color(0xFF00E676) else Color(0xFF64748B))
                    )
                    Text(if (isWatchConnected) "Đồng hồ nối" else "Chờ BT", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    HeaderIconBtn(onClick = onCycleThemeMode) {
                        HudThemeIcon(themeMode, Color.White, Modifier.size(18.dp))
                    }
                    CompactOrientationButton(
                        orientationState = orientationState,
                        onClick = onCycleOrientation,
                        onDoubleClick = onQuickLockOrientation,
                        onLongClick = onLongPressOrientation
                    )
                }
            }

            if (compactLandscape) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ManeuverVectorIcon(
                            maneuver = activeManeuver.maneuverType,
                            tint = if (isOverspeed) Color(0xFFFF1744) else Color(0xFF00E676),
                            modifier = Modifier.size(96.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            lanes.forEach { lane ->
                                LaneBadge(lane)
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isStandby) "Sẵn sàng" else activeManeuver.distanceText,
                            color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        TurnApproachBar(ratio = if (isStandby) 0.05f else turnApproachRatio, isOverspeed = isOverspeed)
                        Text(
                            text = if (isStandby) "Mở Google Maps / Waze" else "${activeManeuver.actionLabelVi} • ${activeManeuver.streetName}",
                            color = Color(0xFF00E676), fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        if (!hazardBannerText.isNullOrBlank()) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(palette.wazeHazardBg)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(hazardBannerText, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        lanes.forEach { lane -> LaneBadge(lane) }
                    }
                    Spacer(Modifier.height(14.dp))
                    ManeuverVectorIcon(
                        maneuver = activeManeuver.maneuverType,
                        tint = if (isOverspeed) Color(0xFFFF1744) else Color(0xFF00E676),
                        modifier = Modifier.size(120.dp)
                    )
                    Text(
                        text = if (isStandby) "Sẵn sàng" else activeManeuver.distanceText,
                        color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Spacer(Modifier.height(6.dp))
                    TurnApproachBar(
                        ratio = if (isStandby) 0.05f else turnApproachRatio,
                        isOverspeed = isOverspeed,
                        modifier = Modifier.fillMaxWidth(0.76f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isStandby) "Mở Google Maps / Waze để bắt đầu" else "${activeManeuver.actionLabelVi} • ${activeManeuver.streetName}",
                        color = Color(0xFF00E676), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    if (!hazardBannerText.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(palette.wazeHazardBg)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(hazardBannerText, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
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
                    speedKmhDisplay = speedKmhDisplay,
                    isOverspeed = isOverspeed,
                    onOpenSpeedLimitDialog = onOpenSpeedLimitDialog
                )
                if (!isStandby) {
                    Zone5TripSummaryCard(tripSummary = tripSummary, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun LaneBadge(lane: LaneUiItem) {
    val palette = LocalCoolwalkPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (lane.isRecommended) palette.routePolyline else Color(0xFF1F2937))
            .border(
                width = if (lane.isRecommended) 1.5.dp else 0.dp,
                color = if (lane.isRecommended) Color.White else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            lane.glyph,
            color = if (lane.isRecommended) Color.White else Color(0xFF94A3B8),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TurnApproachBar(ratio: Float, isOverspeed: Boolean, modifier: Modifier = Modifier.fillMaxWidth()) {
    val palette = LocalCoolwalkPalette.current
    Box(
        modifier = modifier
            .height(7.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF1F2937))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(ratio.coerceIn(0.05f, 1f))
                .fillMaxHeight()
                .background(
                    if (isOverspeed) {
                        Brush.horizontalGradient(listOf(Color(0xFFFF1744), Color(0xFFFF8A80)))
                    } else {
                        Brush.horizontalGradient(listOf(Color(0xFF00E676), palette.progressCyan))
                    }
                )
        )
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
            .background(palette.coolwalkGutter)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Bước rẽ hiện tại", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Surface(
            color = palette.overlayCardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ManeuverVectorIcon(activeManeuver.maneuverType, palette.etaAccentGreen, Modifier.size(34.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${activeManeuver.distanceText} — ${activeManeuver.actionLabelVi}",
                        color = palette.textPrimary,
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
                    ManeuverVectorIcon(nextManeuverType, palette.textSecondary, Modifier.size(26.dp))
                    Text("Sau đó: $nextLabel", color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Text("Cảnh báo phía trước", color = palette.wazeHazardBg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (activeAlerts.isNotEmpty()) {
            activeAlerts.forEach { alert ->
                Surface(
                    color = if (alert.isCritical) palette.wazeHazardBg else palette.overlayCardBg,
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
                            color = if (alert.isCritical) Color.White else palette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        alert.distanceMeters?.let { dist ->
                            Text(
                                text = formatDistanceCompact(dist.toFloat()),
                                color = if (alert.isCritical) Color.White else palette.textPrimary,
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
                    color = if (pin.isCritical) palette.wazeHazardBg else palette.overlayCardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = pin.label,
                        color = if (pin.isCritical) Color.White else palette.textPrimary,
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
            Surface(
                color = palette.overlayCardBg,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Chưa có bản ghi GNSS / .GPX nào được lưu.", color = palette.textSecondary, fontSize = 12.sp)
                    OutlinedButton(onClick = onOpenLab, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Mở Lab nhập .GPX / Health Connect", color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            rideTracks.forEach { track ->
                Surface(
                    color = palette.overlayCardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(track.title, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${formatDistanceCompact(track.totalDistanceMeters)} • ${formatTrackDurationVi(track.startTimeEpochMs, track.endTimeEpochMs)} • TB ${"%.0f".format(track.avgSpeedKmh)} / Max ${"%.0f".format(track.maxSpeedKmh)} km/h • ${track.pointCount} điểm",
                                color = palette.textSecondary,
                                fontSize = 10.5.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onDeleteRideTrack(track.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            HudCloseIcon(tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        Text("Địa điểm đã lưu", color = palette.etaAccentGreen, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        savedPlaces.forEach { place ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.overlayCardBg)
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(14.dp))
                    .clickable { onLaunchSavedPlace(place) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${place.iconEmoji} ${place.title}", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text("${place.preferredMode.displayNameVi} →", color = palette.accentMoto, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
            }
        }
    }
}

@Composable
private fun WatchTwinAndGatekeeperCard(
    surfaceTab: WatchTwinSurfaceTab,
    watchMapColorMode: WatchMapColorMode,
    watchDisplayRotation: WatchDisplayRotation,
    gatekeeperState: GatekeeperState,
    isWatchConnected: Boolean,
    connectedWatch: ConnectedWatchInfo?,
    isOrchestratorRunning: Boolean,
    activeTransportLabel: String,
    feedbackMessage: String?,
    isNightAmoled: Boolean,
    isStandby: Boolean,
    isDemoPreviewEnabled: Boolean,
    clockText: String,
    activeManeuver: ActiveManeuverUiModel,
    effectiveLimitKmh: Int,
    speedKmh: Int,
    isOverspeed: Boolean,
    hazardBannerText: String?,
    tripSummary: TripSummaryMetrics,
    renderedWatchCard: RenderedWatchTextCard?,
    layer2PreviewBitmap: ImageBitmap?,
    layer2PreviewPngBytes: ByteArray?,
    musicHudTitle: String?,
    musicHudSubtitle: String?,
    onSelectSurfaceTab: (WatchTwinSurfaceTab) -> Unit,
    onSelectWatchRotation: (WatchDisplayRotation) -> Unit,
    onCycleWatchRotation: () -> Unit,
    onExpandWatchMap: () -> Unit,
    onStartRide: () -> Unit,
    onStopRide: () -> Unit,
    onRefreshBluetooth: () -> Unit,
    onGenerateWatchRasterPreview: () -> Unit,
    onPushQuickWatchCard: () -> Unit,
    onToggleDemoPreview: (Boolean) -> Unit,
    onOpenLab: () -> Unit
) {
    val palette = LocalCoolwalkPalette.current

    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "ĐỒNG HỒ • 410×502",
                        color = palette.etaAccentGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = connectedWatch?.deviceName?.let { "$it • ${formatGatekeeperStatusVi(gatekeeperState)}" }
                            ?: formatGatekeeperStatusVi(gatekeeperState),
                        color = palette.textSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.streetPillBg)
                        .clickable(onClick = onExpandWatchMap),
                    contentAlignment = Alignment.Center
                ) {
                    HudExpandIcon(tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                }
            }

            // 3 Watch Surfaces: Hero Map 410x502 | Honest HyperOS Card | Music HUD
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                WatchTwinSurfaceTab.entries.forEach { tab ->
                    val selected = surfaceTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.chipSelectedBg else palette.streetPillBg)
                            .clickable { onSelectSurfaceTab(tab) }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            tab.shortLabel,
                            color = if (selected) palette.chipSelectedFg else palette.textPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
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
                surfaceTab = surfaceTab,
                layer2PreviewBitmap = layer2PreviewBitmap,
                musicHudTitle = musicHudTitle,
                musicHudSubtitle = musicHudSubtitle,
                isNightAmoled = isNightAmoled,
                isStandby = isStandby,
                onRequestRasterPreview = onGenerateWatchRasterPreview,
                onTapRotateWatch = onCycleWatchRotation,
                onExpandWatchMap = onExpandWatchMap
            )

            // Direct 4-way watch rotation selector (relevant for the 410x502 Watch Map)
            if (surfaceTab == WatchTwinSurfaceTab.MAP_410X502) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    WatchDisplayRotation.entries.forEach { rot ->
                        val selected = watchDisplayRotation == rot
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) palette.etaAccentGreen else palette.streetPillBg)
                                .clickable { onSelectWatchRotation(rot) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${rot.degrees}°",
                                color = if (selected) Color.Black else palette.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }

            Text(
                text = "Kênh: $activeTransportLabel • ${if (isOrchestratorRunning) "Đang chạy" else "0% pin chờ"}",
                color = palette.textSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!feedbackMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.etaAccentGreen.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(feedbackMessage, color = palette.etaAccentGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = if (isOrchestratorRunning) onStopRide else onStartRide,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isOrchestratorRunning) palette.speedBubbleOverspeed else palette.routePolyline
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Text(if (isOrchestratorRunning) "Dừng" else "Bắt đầu", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(
                    onClick = if (surfaceTab == WatchTwinSurfaceTab.HYPEROS_CARD) onPushQuickWatchCard else onGenerateWatchRasterPreview,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E6245)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.3f).heightIn(min = 48.dp)
                ) {
                    Text(
                        if (surfaceTab == WatchTwinSurfaceTab.HYPEROS_CARD) "Bắn thẻ" else "Gửi Map",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                OutlinedButton(
                    onClick = onOpenLab,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    HudLabIcon(palette.textPrimary, Modifier.size(18.dp))
                }
            }

            if (isStandby || isDemoPreviewEnabled) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { onToggleDemoPreview(!isDemoPreviewEnabled) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                    ) {
                        Text(
                            if (isDemoPreviewEnabled) "Tắt Demo" else "Xem Demo",
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!isWatchConnected) {
                        OutlinedButton(
                            onClick = onRefreshBluetooth,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                        ) {
                            Text("Quét lại BT", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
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
    doctorBlockedCount: Int,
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
    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier.border(1.dp, palette.cardBorder, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(clockText, color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, style = TextStyle(fontFeatureSettings = "tnum"))
                RailIconBtn(activeTab == CockpitViewTab.MAP_GNAVI_WAZE, { onSelectTab(CockpitViewTab.MAP_GNAVI_WAZE) }) { fg ->
                    HudMapIcon(fg, Modifier.size(22.dp))
                }
                RailIconBtn(activeTab == CockpitViewTab.TURN_BY_TURN_FOCUS, { onSelectTab(CockpitViewTab.TURN_BY_TURN_FOCUS) }) { fg ->
                    HudTurnIcon(fg, Modifier.size(22.dp))
                }
                RailIconBtn(activeTab == CockpitViewTab.STEP_AND_HAZARD_LIST, { onSelectTab(CockpitViewTab.STEP_AND_HAZARD_LIST) }) { fg ->
                    HudListIcon(fg, Modifier.size(22.dp))
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RailChipBtn("Voice", Color(0xFF1565C0), Color.White, badgeCount = 0, onClick = onTriggerWristVoice) { fg ->
                    HudMicIcon(fg, Modifier.size(18.dp))
                }
                RailChipBtn(
                    doctorScoreBadge,
                    palette.streetPillBg,
                    if (doctorBlockedCount > 0) Color(0xFFD97706) else palette.etaAccentGreen,
                    badgeCount = doctorBlockedCount,
                    onClick = onOpenDoctor
                ) { fg ->
                    HudDoctorIcon(fg, Modifier.size(18.dp))
                }
                RailChipBtn(
                    "Lab",
                    if (isLabBypassEnabled) palette.warningBannerBg else palette.streetPillBg,
                    if (isLabBypassEnabled) palette.warningBannerFg else palette.textPrimary,
                    badgeCount = 0,
                    onClick = onOpenLab
                ) { fg ->
                    HudLabIcon(fg, Modifier.size(18.dp))
                }
                RailChipBtn(
                    travelMode.gmapsCode.uppercase(),
                    palette.accentMoto,
                    Color.Black,
                    badgeCount = 0,
                    onClick = onCycleTravelMode
                ) { fg ->
                    Text(if (travelMode == TravelMode.TWO_WHEELER) "XM" else "OT", color = fg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
                RailChipBtn("", palette.streetPillBg, palette.textPrimary, badgeCount = 0, onClick = onCycleThemeMode) { fg ->
                    HudThemeIcon(themeMode, fg, Modifier.size(18.dp))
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
private fun RailIconBtn(selected: Boolean, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val palette = LocalCoolwalkPalette.current
    val fg = if (selected) palette.chipSelectedFg else palette.textPrimary
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) palette.chipSelectedBg else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon(fg)
    }
}

@Composable
private fun RailChipBtn(
    caption: String,
    bg: Color,
    fg: Color,
    badgeCount: Int,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit
) {
    Box(contentAlignment = Alignment.TopEnd) {
        Column(
            modifier = Modifier
                .width(58.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .clickable(onClick = onClick)
                .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            icon(fg)
            if (caption.isNotBlank()) {
                Text(caption, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
            }
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFDC2626)),
                contentAlignment = Alignment.Center
            ) {
                Text("$badgeCount", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
            }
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
    Surface(
        color = palette.overlayCardBg,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier.border(1.dp, palette.cardBorder, RoundedCornerShape(22.dp))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                CockpitViewTab.MAP_GNAVI_WAZE to "Bản đồ",
                CockpitViewTab.TURN_BY_TURN_FOCUS to "Chỉ rẽ",
                CockpitViewTab.STEP_AND_HAZARD_LIST to "Danh sách"
            ).forEach { (tab, label) ->
                val selected = activeTab == tab
                val fg = if (selected) palette.chipSelectedFg else palette.textPrimary
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) palette.chipSelectedBg else palette.streetPillBg)
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (tab) {
                        CockpitViewTab.MAP_GNAVI_WAZE -> HudMapIcon(fg, Modifier.size(18.dp))
                        CockpitViewTab.TURN_BY_TURN_FOCUS -> HudTurnIcon(fg, Modifier.size(18.dp))
                        CockpitViewTab.STEP_AND_HAZARD_LIST -> HudListIcon(fg, Modifier.size(18.dp))
                    }
                    Text(
                        label,
                        color = fg,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            if (showVoiceLabel) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1565C0))
                        .clickable(onClick = onTriggerWristVoice)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudMicIcon(Color.White, Modifier.size(18.dp))
                    Text("Gemini", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
                    HudMicIcon(Color.White, Modifier.size(22.dp))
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
        orientationState.isSpeedLocked -> "${orientationState.lockedDegreesSnapshot ?: 0}°"
        orientationState.isQuickLocked -> "${orientationState.lockedDegreesSnapshot ?: 0}°"
        orientationState.selectedMode == OrientationMode.LOCK_REVERSE_PORTRAIT_180 -> "180°▲"
        else -> orientationState.selectedMode.shortLabel
    }
    val locked = orientationState.isSpeedLocked || orientationState.isQuickLocked
    val fg = if (locked) Color.Black else palette.etaAccentGreen
    Row(
        modifier = Modifier
            .widthIn(min = 56.dp)
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (locked) palette.accentMoto else palette.streetPillBg)
            .combinedClickable(onClick = onClick, onDoubleClick = onDoubleClick, onLongClick = onLongClick)
            .padding(horizontal = 7.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        HudRotateIcon(tint = fg, modifier = Modifier.size(14.dp))
        Text(
            text = badge,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1
        )
    }
}

@Composable
private fun CoolwalkLabWarningBanner(onOpenLab: () -> Unit) {
    val palette = LocalCoolwalkPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.warningBannerBg)
            .clickable(onClick = onOpenLab)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "CHẾ ĐỘ LAB ĐANG BẬT — Cho phép chạy thử không cần BT",
            color = palette.warningBannerFg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text("Mở Lab →", color = palette.warningBannerFg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
    }
}

private fun formatCurrentClock(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
