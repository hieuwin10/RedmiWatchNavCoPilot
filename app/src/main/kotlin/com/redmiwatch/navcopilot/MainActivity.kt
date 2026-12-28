package com.redmiwatch.navcopilot

import android.Manifest
import android.app.role.RoleManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.redmiwatch.navcopilot.bridge.listener.NotificationListenerRebindWatchdog
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.core.model.WazeDataApiStatus
import com.redmiwatch.navcopilot.data.db.SavedPlaceEntity
import com.redmiwatch.navcopilot.hud.cockpit.CoolwalkCockpitScreen
import com.redmiwatch.navcopilot.hud.doctor.CheckStatus
import com.redmiwatch.navcopilot.hud.doctor.DoctorEnvironmentSnapshot
import com.redmiwatch.navcopilot.hud.doctor.OemSettingsNavigator
import com.redmiwatch.navcopilot.hud.doctor.PermissionDoctorEngine
import com.redmiwatch.navcopilot.hud.doctor.PermissionDoctorScreen
import com.redmiwatch.navcopilot.hud.model.ActiveManeuverUiModel
import com.redmiwatch.navcopilot.hud.model.HudThemeMode
import com.redmiwatch.navcopilot.hud.model.LaneUiItem
import com.redmiwatch.navcopilot.hud.model.RideTrackUiItem
import com.redmiwatch.navcopilot.hud.model.SavedPlaceUiItem
import com.redmiwatch.navcopilot.hud.model.toGlyphAndViLabel
import com.redmiwatch.navcopilot.hud.orientation.ActivityOrientationApplier
import com.redmiwatch.navcopilot.hud.theme.GnaviCoolwalkTheme
import com.redmiwatch.navcopilot.lab.bench.UsbBenchLabScreen
import com.redmiwatch.navcopilot.map.engine.style.GnaviWazeMapStyleBuilder
import com.redmiwatch.navcopilot.service.CoPilotOrchestratorService
import com.redmiwatch.navcopilot.service.ForegroundServiceTypeResolver
import com.redmiwatch.navcopilot.core.contract.WristTriggerSource
import com.redmiwatch.navcopilot.voice.trigger.GeminiCallRedirectionService
import androidx.health.connect.client.PermissionController
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.data.db.RideTrackEntity
import com.redmiwatch.navcopilot.data.health.ImportedWatchWorkoutTrack
import com.redmiwatch.navcopilot.data.health.WatchGnssSyncRepository
import com.redmiwatch.navcopilot.watchrender.layer2.FloydSteinbergQuantizer
import com.redmiwatch.navcopilot.watchrender.layer2.Gen2WatchfaceBinPackager
import com.redmiwatch.navcopilot.watchrender.layer2.GeoPoint
import com.redmiwatch.navcopilot.watchrender.transport.TransportKind
import com.redmiwatch.navcopilot.watchrender.transport.WatchfacePhotoSyncAdapter
import com.redmiwatch.navcopilot.core.model.NavSourceMode
import com.redmiwatch.navcopilot.map.engine.style.MapHazardPin
import com.redmiwatch.navcopilot.voice.trigger.WatchMusicHudFormatter
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.redmiwatch.navcopilot.core.model.GnaviIncidentReportType
import com.redmiwatch.navcopilot.core.model.HazardAlert
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.WatchDisplayCustomization
import com.redmiwatch.navcopilot.hud.gnavi.GnaviBottomNavBar
import com.redmiwatch.navcopilot.hud.gnavi.GnaviBottomTab
import com.redmiwatch.navcopilot.hud.gnavi.GnaviHomeScreen
import com.redmiwatch.navcopilot.hud.gnavi.GnaviSettingsHubScreen
import com.redmiwatch.navcopilot.hud.gnavi.GnaviWatchCustomizeScreen
import com.redmiwatch.navcopilot.hud.gnavi.WatchKbTelemetryUi
import com.redmiwatch.navcopilot.watchrender.layer2.CompactVectorRouteCodec
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ActiveScreen { HUD, DOCTOR, LAB }

class MainActivity : ComponentActivity() {

    private val app: NavCoPilotApplication
        get() = application as NavCoPilotApplication

    private var displayManager: DisplayManager? = null
    private var sensorManager: SensorManager? = null
    private var lightSensor: Sensor? = null

    private val sharedDestinationState = mutableStateOf("")
    private val ambientPrefersNight = mutableStateOf(true)
    private val doctorRefreshTick = mutableIntStateOf(0)
    private var lastLuxChangeTimeMs = 0L

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
        }
    }

    private val lightListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            val lux = event?.values?.firstOrNull() ?: return
            val now = System.currentTimeMillis()
            if (now - lastLuxChangeTimeMs < 5_000L) return
            if (lux < 120f && !ambientPrefersNight.value) {
                ambientPrefersNight.value = true
                lastLuxChangeTimeMs = now
            } else if (lux > 400f && ambientPrefersNight.value) {
                ambientPrefersNight.value = false
                lastLuxChangeTimeMs = now
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        displayManager = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

        app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
        app.orientationController.applyTo(this)
        NotificationListenerRebindWatchdog.ensureBoundIfPermitted(this)
        extractIncomingDestination(intent)

        setContent {
            val scope = rememberCoroutineScope()
            var activeScreen by remember { mutableStateOf(ActiveScreen.HUD) }
            var activeGnaviTab by remember { mutableStateOf(GnaviBottomTab.HOME) }
            var doctorStatusToast by remember { mutableStateOf<String?>(null) }

            BackHandler(enabled = activeScreen != ActiveScreen.HUD || activeGnaviTab != GnaviBottomTab.HOME) {
                if (activeScreen != ActiveScreen.HUD) {
                    activeScreen = ActiveScreen.HUD
                } else {
                    activeGnaviTab = GnaviBottomTab.HOME
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                doctorRefreshTick.intValue++
                app.gatekeeper.refreshBluetoothState()
                val grantedCount = results.values.count { it }
                doctorStatusToast = "Đã cấp $grantedCount/${results.size} quyền yêu cầu"
            }

            val roleLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                doctorRefreshTick.intValue++
                doctorStatusToast = if (GeminiCallRedirectionService.isRoleHeld(this@MainActivity)) {
                    "Đã bật ROLE_CALL_REDIRECTION (*999 Gemini 0ms)"
                } else {
                    "Chưa cấp ROLE_CALL_REDIRECTION"
                }
            }

            val activeTab by app.orchestrationBus.activeCockpitTab.collectAsState()
            val watchColorMode by app.orchestrationBus.watchMapColorMode.collectAsState()
            val watchDisplayRotation by app.orchestrationBus.watchDisplayRotation.collectAsState()
            val watchCustomization by app.userSettingsDataStore.watchDisplayCustomization.collectAsState(
                initial = WatchDisplayCustomization()
            )
            var watchKbTelemetry by remember { mutableStateOf(WatchKbTelemetryUi()) }
            LaunchedEffect(watchCustomization) {
                app.currentWatchCustomization = watchCustomization
            }
            val externalMediaState by app.orchestrationBus.externalMediaState.collectAsState()

            val gatekeeperState by app.gatekeeper.state.collectAsState()
            val isWatchConnected by app.gatekeeper.isWatchConnected.collectAsState()
            val connectedWatch by app.gatekeeper.connectedWatch.collectAsState()
            val isLabBypassEnabled by app.gatekeeper.isLabBypassEnabled.collectAsState()

            val isOrchestratorRunning by CoPilotOrchestratorService.isRunning.collectAsState()
            val activeFgsMask by CoPilotOrchestratorService.activeFgsMask.collectAsState()

            val orientationState by app.orientationController.state.collectAsState()
            val speedTelemetry by app.speedometerEngine.telemetry.collectAsState()

            val fusedUiState by app.dualNavFusionEngine.uiState.collectAsState()
            val latestWatchSnapshot by app.watchOutputEventConsumer.latestSnapshot.collectAsState()
            val latestRenderedCard by app.watchOutputEventConsumer.latestRenderedCard.collectAsState()
            val lastDispatchedCard by app.watchNotificationDispatcher.lastDispatchedCard.collectAsState()
            val lastDispatchLatencyMs by app.watchNotificationDispatcher.lastDispatchLatencyMs.collectAsState()
            val wazeApiStatus by app.wazeModDataApiClient.status.collectAsState()
            val replayState by app.vietnamRouteReplayEngine.state.collectAsState()
            val wristVoiceState by app.wristVoiceBridge.sessionState.collectAsState()
            val lastLoopbackResult by app.wristVoiceBridge.lastLoopbackResult.collectAsState()
            val micRmsDbfs by app.scoAudioController.micRmsDbfs.collectAsState()
            val lastScoLatencyMs by app.scoAudioController.lastScoConnectLatencyMs.collectAsState()
            val activeTransportKind by app.watchTransportRegistry.activeKind.collectAsState()
            val rideTracks by app.database.rideTrackDao().observeRecent().collectAsState(initial = emptyList())
            var hasHealthConnectPerms by remember { mutableStateOf(false) }
            var lastLayer2Summary by remember { mutableStateOf<String?>(null) }
            var latestLayer2PngBytes by remember { mutableStateOf<ByteArray?>(null) }
            var latestLayer2UprightBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
            var latestLayer2RawBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
            var isDemoPreviewEnabled by remember { mutableStateOf(false) }
            var watchMapFeedback by remember { mutableStateOf<String?>(null) }
            var gnssStatusMessage by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(watchMapFeedback) {
                if (watchMapFeedback != null) {
                    delay(4_000L)
                    watchMapFeedback = null
                }
            }

            val persistTrack: suspend (ImportedWatchWorkoutTrack) -> Unit = { track ->
                app.database.rideTrackDao().upsert(
                    RideTrackEntity(
                        sessionId = track.sessionId,
                        title = track.title,
                        sourcePackage = track.sourcePackage,
                        startTimeEpochMs = track.startTimeEpochMs,
                        endTimeEpochMs = track.endTimeEpochMs,
                        totalDistanceMeters = track.totalDistanceMeters,
                        maxSpeedKmh = track.maxSpeedKmh,
                        avgSpeedKmh = track.avgSpeedKmh,
                        pointCount = track.points.size
                    )
                )
            }

            val healthPermLauncher = rememberLauncherForActivityResult(
                contract = PermissionController.createRequestPermissionResultContract()
            ) { granted ->
                hasHealthConnectPerms = granted.containsAll(WatchGnssSyncRepository.REQUIRED_HEALTH_PERMISSIONS)
                doctorRefreshTick.intValue++
                if (hasHealthConnectPerms) {
                    scope.launch {
                        val synced = app.watchGnssSyncRepository.syncRecentWatchGnssWorkouts(
                            Instant.now().minusSeconds(30L * 86_400L)
                        )
                        synced.forEach { persistTrack(it) }
                        gnssStatusMessage = "Đã đồng bộ ${synced.size} buổi tập từ Health Connect"
                    }
                } else {
                    gnssStatusMessage = "Chưa cấp đủ quyền Health Connect"
                }
            }

            val gpxPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        val res = app.watchGnssSyncRepository.importGpxUri(uri)
                        res.fold(
                            onSuccess = { track ->
                                persistTrack(track)
                                gnssStatusMessage = "Đã nhập GPX: ${track.title} (${track.points.size} điểm, ${"%.2f".format(track.totalDistanceMeters / 1000f)} km)"
                            },
                            onFailure = { err ->
                                gnssStatusMessage = "Lỗi đọc GPX: ${err.message}"
                            }
                        )
                    }
                }
            }

            val savedPlaceEntities by app.database.savedPlaceDao().observeAll().collectAsState(initial = emptyList())
            val configuredSpeedLimitKmh by app.userSettingsDataStore.configuredSpeedLimitKmh.collectAsState(initial = 50)
            val preferredTravelMode by app.userSettingsDataStore.preferredTravelMode.collectAsState(
                initial = TravelMode.TWO_WHEELER
            )
            val hudThemePref by app.userSettingsDataStore.hudThemePreference.collectAsState(initial = "NIGHT")
            val autoPipCoexistence by app.userSettingsDataStore.autoPipCoexistence.collectAsState(initial = true)
            val watchFontProfile by app.userSettingsDataStore.watchFontProfile.collectAsState(initial = WatchFontProfile())
            val radarSourcePref by app.userSettingsDataStore.radarSourcePreference.collectAsState(
                initial = com.redmiwatch.navcopilot.core.model.RadarSourcePreference.AUTO
            )
            val wazeHeadlessLeaseEnabled by app.userSettingsDataStore.wazeHeadlessLeaseEnabled.collectAsState(initial = false)
            val preferWazeBothNav by app.userSettingsDataStore.preferWazeWhenBothNavigating.collectAsState(initial = false)
            val manualSpeedoWhenIdle by app.userSettingsDataStore.manualSpeedoWhenIdle.collectAsState(initial = false)
            val miFitnessConfirmed by app.userSettingsDataStore.miFitnessConfirmed.collectAsState(initial = false)
            val oemAutostartConfirmed by app.userSettingsDataStore.oemAutostartConfirmed.collectAsState(initial = false)

            val refreshKey = doctorRefreshTick.intValue
            val isHealthAvailable = remember(refreshKey) { app.watchGnssSyncRepository.isHealthConnectAvailable() }
            LaunchedEffect(refreshKey) {
                hasHealthConnectPerms = app.watchGnssSyncRepository.hasAllPermissions()
            }
            val doctorEnv = remember(
                refreshKey,
                isWatchConnected,
                miFitnessConfirmed,
                oemAutostartConfirmed,
                wazeApiStatus,
                isHealthAvailable,
                hasHealthConnectPerms
            ) {
                buildDoctorEnvironment(
                    isWatchConnected = isWatchConnected,
                    isMiFitnessConfirmed = miFitnessConfirmed,
                    isOemAutostartConfirmed = oemAutostartConfirmed,
                    wazeApiStatus = wazeApiStatus,
                    isHealthConnectAvailable = isHealthAvailable,
                    hasHealthConnectPermissions = hasHealthConnectPerms
                )
            }
            val doctorReport = remember(doctorEnv) { PermissionDoctorEngine.evaluate(doctorEnv) }
            val diagnosticJson = remember(doctorEnv, doctorReport) {
                PermissionDoctorEngine.exportAnonymizedJson(doctorEnv, doctorReport)
            }

            val themeMode = HudThemeMode.fromNameOrDefault(hudThemePref)
            val isNightAmoled = when (themeMode) {
                HudThemeMode.NIGHT -> true
                HudThemeMode.DAY -> false
                HudThemeMode.AUTO -> ambientPrefersNight.value
            }

            var destinationInput by remember { mutableStateOf("") }
            var routingStatusMessage by remember { mutableStateOf<String?>(null) }

            val incomingShared by sharedDestinationState
            LaunchedEffect(incomingShared) {
                if (incomingShared.isNotBlank()) {
                    destinationInput = incomingShared
                    routingStatusMessage = "Đã nhận địa điểm chia sẻ từ intent"
                    sharedDestinationState.value = ""
                }
            }

            val savedPlaces = remember(savedPlaceEntities) {
                savedPlaceEntities.map {
                    SavedPlaceUiItem(
                        id = it.id,
                        title = it.title,
                        iconEmoji = it.iconEmoji,
                        rawQueryOrAddress = it.rawQueryOrAddress,
                        preferredMode = it.preferredMode
                    )
                }
            }

            LaunchedEffect(isNightAmoled) {
                app.isNightModeActive = isNightAmoled
            }

            val isLiveNavigating = fusedUiState.currentNav != null ||
                fusedUiState.sourceMode != NavSourceMode.STANDBY ||
                (manualSpeedoWhenIdle && (speedTelemetry?.speedKmh ?: 0) > 0)
            val isStandby = !isLiveNavigating && !isLabBypassEnabled && !isDemoPreviewEnabled

            val demoRoute = remember { GnaviWazeMapStyleBuilder.defaultSaigonVoVanKietDemoRoute() }
            val demoHazards = remember { GnaviWazeMapStyleBuilder.defaultSaigonDemoHazards() }
            val standbyManeuver = remember {
                ActiveManeuverUiModel(
                    maneuverType = ManeuverType.STRAIGHT,
                    distanceText = "--",
                    distanceMeters = null,
                    actionLabelVi = "Sẵn sàng",
                    streetName = "Mở Google Maps / Waze",
                    laneHints = emptyList(),
                    recommendedLanes = emptyList()
                )
            }
            val defaultManeuver = remember { ActiveManeuverUiModel(distanceMeters = 487) }
            val defaultTripSummary = remember {
                TripSummaryMetrics(
                    remainingMinutes = 32,
                    remainingMinutesLabel = "32 ph",
                    remainingDistanceMeters = 15_000,
                    remainingDistanceLabel = "15 km",
                    etaClockText = "16:22",
                    baselineDistanceMeters = 22_000,
                    progressRatio = 0.34f
                )
            }

            val activeRoutePoints = remember(isStandby, isDemoPreviewEnabled, isLabBypassEnabled, demoRoute) {
                if (isDemoPreviewEnabled || isLabBypassEnabled) demoRoute else emptyList()
            }
            LaunchedEffect(activeRoutePoints) {
                app.activeRouteGeoPoints = activeRoutePoints.map { GeoPoint(it.lat, it.lng) }
            }

            val activeHazardPins = remember(isStandby, isDemoPreviewEnabled, isLabBypassEnabled, fusedUiState.activeAlerts, speedTelemetry?.latitude, speedTelemetry?.longitude, demoHazards) {
                val baseLat = speedTelemetry?.latitude?.takeIf { it != 0.0 }
                val baseLng = speedTelemetry?.longitude?.takeIf { it != 0.0 }
                when {
                    fusedUiState.activeAlerts.isNotEmpty() && baseLat != null && baseLng != null -> {
                        fusedUiState.activeAlerts.take(6).mapIndexed { idx, hz ->
                            val offsetNorthDeg = ((hz.distanceMeters ?: (180 + idx * 120)) / 111_320.0)
                            MapHazardPin(
                                id = hz.id,
                                lat = baseLat + offsetNorthDeg,
                                lng = baseLng,
                                label = "${hz.emoji} ${hz.shortTitleVi}${hz.speedLimitKmh?.let { " $it" }.orEmpty()}",
                                isCritical = hz.isCritical
                            )
                        }
                    }
                    isDemoPreviewEnabled || isLabBypassEnabled -> demoHazards
                    else -> emptyList()
                }
            }

            val liveManeuver = remember(
                fusedUiState.currentNav,
                fusedUiState.sourceMode,
                fusedUiState.currentStreet,
                isStandby,
                isDemoPreviewEnabled,
                isLabBypassEnabled
            ) {
                val nav = fusedUiState.currentNav
                if (nav == null) {
                    return@remember when {
                        isDemoPreviewEnabled || isLabBypassEnabled -> defaultManeuver
                        fusedUiState.sourceMode == NavSourceMode.WAZE_FREE_DRIVE -> ActiveManeuverUiModel(
                            maneuverType = ManeuverType.STRAIGHT,
                            distanceText = "--",
                            distanceMeters = null,
                            actionLabelVi = "Radar tự do",
                            streetName = fusedUiState.currentStreet.ifBlank { "Đang chạy tự do" },
                            laneHints = emptyList(),
                            recommendedLanes = emptyList()
                        )
                        else -> standbyManeuver
                    }
                }
                val (_, labelVi) = nav.maneuver.toGlyphAndViLabel()
                val distText = nav.distanceDisplay?.takeIf { it.isNotBlank() }
                    ?: nav.distanceMeters?.let { m -> if (m >= 1000) "%.1f km".format(m / 1000f) else "$m m" }
                    ?: "--"
                val laneItems = nav.laneGuidance.map { hint ->
                    LaneUiItem(
                        glyph = hint.allowedDirections.firstOrNull()?.toGlyphAndViLabel()?.first ?: "↑",
                        isRecommended = hint.isRecommended
                    )
                }
                ActiveManeuverUiModel(
                    maneuverType = nav.maneuver,
                    distanceText = distText,
                    distanceMeters = nav.distanceMeters,
                    actionLabelVi = labelVi,
                    streetName = nav.streetName.ifBlank { fusedUiState.currentStreet.ifBlank { "Đang dẫn đường" } },
                    laneHints = laneItems.map { it.glyph },
                    recommendedLanes = laneItems
                )
            }

            val rideTrackUiItems = remember(rideTracks) {
                rideTracks.map { t ->
                    RideTrackUiItem(
                        id = t.id,
                        title = t.title,
                        sourcePackage = t.sourcePackage,
                        startTimeEpochMs = t.startTimeEpochMs,
                        endTimeEpochMs = t.endTimeEpochMs,
                        totalDistanceMeters = t.totalDistanceMeters,
                        maxSpeedKmh = t.maxSpeedKmh,
                        avgSpeedKmh = t.avgSpeedKmh,
                        pointCount = t.pointCount
                    )
                }
            }

            val doctorBlockedCount = remember(doctorReport) {
                doctorReport.items.count { it.mandatory && it.status == CheckStatus.BLOCKED }
            }

            val buildWatchSnapshotForRaster: () -> TacticalNavSnapshot = {
                val base = app.watchOutputEventConsumer.latestSnapshot.value
                when {
                    base != null && !isDemoPreviewEnabled -> base.copy(watchDisplayRotation = watchDisplayRotation)
                    isStandby -> TacticalNavSnapshot(
                        timestampMs = System.currentTimeMillis(),
                        scenario = WatchCardScenario.STANDARD_MANEUVER,
                        priority = DispatchPriority.SILENT_HUD_ONLY,
                        watchDisplayRotation = watchDisplayRotation,
                        maneuver = ManeuverType.STRAIGHT,
                        distanceToTurnMeters = 0,
                        primaryStreetName = "",
                        currentSpeedKmh = speedTelemetry?.speedKmh ?: 0,
                        speedLimitKmh = configuredSpeedLimitKmh,
                        etaText = "--:--",
                        remainingMinutesLabel = "-- ph",
                        remainingDistanceLabel = "-- km",
                        routeProgressRatio = 0.05f
                    )
                    else -> TacticalNavSnapshot(
                        timestampMs = System.currentTimeMillis(),
                        scenario = WatchCardScenario.STANDARD_MANEUVER,
                        priority = DispatchPriority.MILESTONE_NORMAL,
                        watchDisplayRotation = watchDisplayRotation,
                        maneuver = liveManeuver.maneuverType,
                        distanceToTurnMeters = fusedUiState.currentNav?.distanceMeters ?: 487,
                        primaryStreetName = liveManeuver.streetName,
                        currentSpeedKmh = speedTelemetry?.speedKmh ?: 29,
                        speedLimitKmh = fusedUiState.effectiveLimitKmh.takeIf { it > 0 } ?: configuredSpeedLimitKmh,
                        etaText = (fusedUiState.tripSummary ?: defaultTripSummary).etaClockText,
                        remainingMinutesLabel = (fusedUiState.tripSummary ?: defaultTripSummary).remainingMinutesLabel,
                        remainingDistanceLabel = (fusedUiState.tripSummary ?: defaultTripSummary).remainingDistanceLabel,
                        routeProgressRatio = (fusedUiState.tripSummary ?: defaultTripSummary).progressRatio
                    )
                }
            }

            val renderLayer2Async: suspend (exportBin: Boolean) -> Unit = { exportBin ->
                val snap = buildWatchSnapshotForRaster()
                val gpsSample = speedTelemetry
                val routeForWatch = activeRoutePoints
                val currentCust = watchCustomization
                val result = withContext(Dispatchers.Default) {
                    val projected = if (gpsSample != null && gpsSample.latitude != 0.0 && gpsSample.longitude != 0.0 && routeForWatch.size >= 2) {
                        app.rasterRenderer.projectRouteToLocalMeters(
                            vehicleLat = gpsSample.latitude,
                            vehicleLng = gpsSample.longitude,
                            bearingDegrees = gpsSample.bearingDegrees,
                            routePoints = routeForWatch.map { GeoPoint(it.lat, it.lng) },
                            hazardPoints = activeHazardPins.map { GeoPoint(it.lat, it.lng) }
                        )
                    } else {
                        null
                    }
                    val geom = projected ?: app.rasterRenderer.synthesizeFallbackGeometry(snap)
                    val frame = app.rasterRenderer.renderFrameFast(
                        snapshot = snap,
                        geometry = geom,
                        isNightMode = isNightAmoled,
                        encodePng = exportBin,
                        customization = currentCust
                    )
                    val rawBmp = frame.bitmap
                    val uprightBmp: Bitmap? = if (rawBmp != null) {
                        if (snap.watchDisplayRotation != WatchDisplayRotation.DEG_0) {
                            val matrix = Matrix().apply { postRotate(-snap.watchDisplayRotation.degrees.toFloat()) }
                            Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                        } else {
                            rawBmp
                        }
                    } else {
                        null
                    }
                    val compactBin = Gen2WatchfaceBinPackager.packCompactKbBin(
                        rgba = frame.rawRgba,
                        preset = currentCust.compressionPreset,
                        rotationDegrees = frame.rotation.degrees
                    )
                    val vecSource = (if (routeForWatch.size >= 2) routeForWatch else demoRoute).map { GeoPoint(it.lat, it.lng) }
                    val vecBytes = CompactVectorRouteCodec.encodeRouteToKb(vecSource)
                    val kbUi = WatchKbTelemetryUi(
                        presetLabel = currentCust.compressionPreset.labelVi,
                        compressedKbText = compactBin.sizeKbFormatted,
                        legacyV2KbText = "${compactBin.legacyV2Bytes / 1024} KB",
                        rawRgbaKbText = "${compactBin.rawRgbaBytes / 1024} KB",
                        savedPercent = compactBin.savedPercentVsV2,
                        vectorRouteKbText = String.format(Locale.US, "%.1f KB", vecBytes.size / 1024f),
                        crcOk = compactBin.crc32Ok,
                        compressedBytes = compactBin.compressedBytes,
                        legacyV2Bytes = compactBin.legacyV2Bytes
                    )
                    Triple(frame, uprightBmp, kbUi)
                }
                val (frame, uprightBmp, kbUi) = result
                watchKbTelemetry = kbUi
                if (frame.bitmap != null) {
                    latestLayer2RawBitmap = frame.bitmap!!.asImageBitmap()
                }
                if (uprightBmp != null) {
                    latestLayer2UprightBitmap = uprightBmp.asImageBitmap()
                }
                if (frame.compressedPngBytes.isNotEmpty()) {
                    latestLayer2PngBytes = frame.compressedPngBytes
                }
                if (exportBin) {
                    val activeAdapter = app.watchTransportRegistry.activeAdapter()
                    val photoSync = app.watchTransportRegistry.adapterFor(TransportKind.WATCHFACE_PHOTO_SYNC) as? WatchfacePhotoSyncAdapter
                    val exported = photoSync?.pushRasterFrame(frame, snap) ?: false
                    var pushedStockCard = false
                    if (activeAdapter.capabilities.supportsRasterPngFrames && activeAdapter.kind != TransportKind.WATCHFACE_PHOTO_SYNC) {
                        activeAdapter.pushRasterFrame(frame, snap)
                    } else if (activeAdapter.kind == TransportKind.STOCK_MI_FITNESS_TEXT && !isStandby) {
                        val card = app.chromaticGnaviNotificationRenderer.render(snap, watchFontProfile)
                        pushedStockCard = app.watchNotificationDispatcher.dispatchToWatch(card, shouldVibrate = true, isSilentRestore = false)
                    }
                    lastLayer2Summary = "${frame.width}×${frame.height} rot=${frame.rotation.degrees}° | PNG=${frame.compressedPngBytes.size / 1024}KB | .binV3=${kbUi.compressedKbText} (-${kbUi.savedPercent}%) | Vec=${kbUi.vectorRouteKbText} | CRC=${if (kbUi.crcOk) "OK" else "ERR"} | Saved=$exported"
                    watchMapFeedback = when {
                        pushedStockCard -> "Đã xuất 410×502 (${kbUi.compressedKbText}) & đồng bộ thẻ Mi Fitness"
                        exported -> "Đã xuất Map ${frame.width}×${frame.height} • .bin v3 ${kbUi.compressedKbText} (-${kbUi.savedPercent}%)"
                        else -> "Xem trước Map ${frame.width}×${frame.height} • ${kbUi.compressedKbText}"
                    }
                }
            }

            val reportIncident: (GnaviIncidentReportType) -> Unit = { incident ->
                val alert = HazardAlert(
                    id = "user_report_${incident.name}_${System.currentTimeMillis()}",
                    source = NavSource.BENCH_SIMULATOR,
                    sourcePackage = packageName,
                    type = incident.hazardType,
                    distanceMeters = 180,
                    streetOrContext = liveManeuver.streetName.ifBlank { "Đoạn đường phía trước" },
                    rawText = "Báo sự cố người dùng: ${incident.labelVi}",
                    speedLimitKmh = fusedUiState.effectiveLimitKmh.takeIf { it > 0 } ?: configuredSpeedLimitKmh,
                    emoji = incident.emoji,
                    shortTitleVi = incident.labelVi,
                    isCritical = true
                )
                app.dualNavFusionEngine.onHazardAlert(alert, fromAidl = false)
                watchMapFeedback = "Đã báo ${incident.emoji} ${incident.labelVi} lên bản đồ & đồng hồ"
                routingStatusMessage = "Đã ghim cảnh báo: ${incident.emoji} ${incident.labelVi} (180m)"
                scope.launch { renderLayer2Async(false) }
            }

            val pushCleanWatchTestCard: () -> Unit = {
                scope.launch {
                    val testCard = RenderedWatchTextCard(
                        title = "↱ 487m • Rẽ phải",
                        bodyLines = listOf(
                            "Võ Văn Kiệt",
                            "📸 Cam 50 • 300m",
                            "29/50 km/h • 32 ph • 16:22 [GM+WZ]"
                        ),
                        scenario = WatchCardScenario.STANDARD_MANEUVER,
                        priority = DispatchPriority.PREEMPT_IMMEDIATE
                    )
                    val ok = app.watchNotificationDispatcher.dispatchToWatch(
                        card = testCard,
                        shouldVibrate = true,
                        isSilentRestore = false
                    )
                    val msg = if (ok) {
                        "Đã đẩy thẻ test gọn sang Mi Fitness (${app.watchNotificationDispatcher.lastDispatchLatencyMs.value}ms)"
                    } else {
                        "Chưa đẩy được: hãy bật Lab Bypass hoặc kết nối đồng hồ & cấp POST_NOTIFICATIONS"
                    }
                    doctorStatusToast = msg
                    watchMapFeedback = msg
                }
            }

            val setWatchRotation: (WatchDisplayRotation) -> Unit = { rot ->
                app.orchestrationBus.setWatchDisplayRotation(rot)
                scope.launch { app.userSettingsDataStore.setWatchDisplayRotation(rot) }
            }

            val setWatchColorMode: (WatchMapColorMode) -> Unit = { mode ->
                app.orchestrationBus.setWatchMapColorMode(mode)
                scope.launch { app.userSettingsDataStore.setWatchMapColorMode(mode) }
            }

            LaunchedEffect(watchColorMode, watchDisplayRotation, watchFontProfile) {
                val baseSnap = app.watchOutputEventConsumer.latestSnapshot.value
                    ?: if (latestRenderedCard != null) buildWatchSnapshotForRaster() else null
                if (baseSnap != null) {
                    app.watchOutputEventConsumer.previewSnapshot(
                        baseSnap.copy(
                            colorMode = watchColorMode,
                            watchDisplayRotation = watchDisplayRotation
                        )
                    )
                }
            }

            val throttledSpeedBucket = (speedTelemetry?.speedKmh ?: -1) / 3
            LaunchedEffect(
                watchColorMode,
                watchDisplayRotation,
                watchCustomization,
                isNightAmoled,
                isStandby,
                isDemoPreviewEnabled,
                fusedUiState.currentNav?.maneuverKey,
                fusedUiState.activeHazard?.id,
                throttledSpeedBucket
            ) {
                if (watchColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
                    renderLayer2Async(false)
                }
            }

            val liveHazardBannerText = remember(fusedUiState.activeHazard, fusedUiState.activeAlerts, isStandby, isDemoPreviewEnabled) {
                val hz = fusedUiState.activeHazard ?: fusedUiState.activeAlerts.firstOrNull()
                when {
                    hz != null -> {
                        val limitPart = hz.speedLimitKmh?.let { " $it" }.orEmpty()
                        val distPart = hz.distanceMeters?.let { " • $it m" }.orEmpty()
                        "${hz.emoji} ${hz.shortTitleVi}$limitPart$distPart"
                    }
                    isDemoPreviewEnabled -> "📸 Cam phạt nguội 50 • 300 m (Demo)"
                    else -> null
                }
            }

            val (musicHudTitle, musicHudSubtitle) = remember(
                latestWatchSnapshot,
                externalMediaState,
                isStandby,
                isDemoPreviewEnabled
            ) {
                val snap = if (isStandby && !isDemoPreviewEnabled) null else buildWatchSnapshotForRaster()
                val formatted = WatchMusicHudFormatter.formatMetadata(snap, externalMediaState, 0)
                formatted.first.replace("\u200B", "").replace("\u200C", "") to formatted.second
            }

            LaunchedEffect(speedTelemetry?.speedKmh) {
                speedTelemetry?.speedKmh?.let { kmh ->
                    app.orientationController.onSpeedUpdate(kmh, this@MainActivity)
                }
            }

            val shouldKeepScreenOn = (isWatchConnected || isLabBypassEnabled) &&
                gatekeeperState != GatekeeperState.SLEEP_DISCONNECTED &&
                gatekeeperState != GatekeeperState.ARRIVAL_COOLDOWN

            LaunchedEffect(shouldKeepScreenOn) {
                if (shouldKeepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val clockNowText = remember(speedTelemetry?.timestampEpochMs) {
                java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date())
            }
            val effectiveLimitNow = fusedUiState.effectiveLimitKmh.takeIf { it > 0 } ?: configuredSpeedLimitKmh
            val launchNavToQuery: (String, TravelMode) -> Unit = { rawQuery, mode ->
                if (rawQuery.isBlank()) {
                    routingStatusMessage = "Nhập địa chỉ, tọa độ hoặc link maps.app.goo.gl trước"
                } else {
                    destinationInput = rawQuery
                    scope.launch {
                        val res = app.zeroApiRoutingEngine.startZeroApiNavigation(
                            rawDestinationInput = rawQuery,
                            mode = mode,
                            autoReturnToHudWithPip = autoPipCoexistence,
                            targetCoordinatesTracker = { lat, lng ->
                                app.speedometerEngine.setTargetDestination(lat, lng)
                            }
                        )
                        routingStatusMessage = res.fold(
                            onSuccess = { uri -> "Đã mở Google Maps: $uri" },
                            onFailure = { err -> "Lỗi mở Maps: ${err.message}" }
                        )
                    }
                    activeGnaviTab = GnaviBottomTab.NAVIGATE
                }
            }

            GnaviCoolwalkTheme(darkTheme = isNightAmoled) {
                when (activeScreen) {
                    ActiveScreen.HUD -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.weight(1f)) {
                                when (activeGnaviTab) {
                                    GnaviBottomTab.HOME -> {
                                        GnaviHomeScreen(
                                            isNightAmoled = isNightAmoled,
                                            isWatchConnected = isWatchConnected,
                                            watchKbTelemetry = watchKbTelemetry,
                                            watchCustomization = watchCustomization,
                                            watchDisplayRotation = watchDisplayRotation,
                                            watchMapColorMode = watchColorMode,
                                            speedTelemetry = speedTelemetry,
                                            effectiveLimitKmh = effectiveLimitNow,
                                            activeManeuver = liveManeuver,
                                            tripSummary = fusedUiState.tripSummary ?: defaultTripSummary,
                                            hazardBannerText = liveHazardBannerText,
                                            renderedWatchCard = latestRenderedCard ?: lastDispatchedCard,
                                            layer2PreviewBitmap = latestLayer2UprightBitmap,
                                            layer2PreviewPngBytes = latestLayer2PngBytes,
                                            routePoints = activeRoutePoints,
                                            hazardPins = activeHazardPins,
                                            savedPlaces = savedPlaces,
                                            destinationInput = destinationInput,
                                            preferredTravelMode = preferredTravelMode,
                                            clockText = clockNowText,
                                            isStandby = isStandby,
                                            wazeApiConnectedLabel = if (wazeApiStatus.availablePackages.isNotEmpty()) {
                                                "Sẵn sàng (${wazeApiStatus.availablePackages.size} gói)"
                                            } else {
                                                "Chế độ thụ động"
                                            },
                                            routingStatusMessage = routingStatusMessage,
                                            onDestinationInputChanged = { destinationInput = it },
                                            onSelectTravelMode = { mode ->
                                                scope.launch { app.userSettingsDataStore.setPreferredTravelMode(mode) }
                                            },
                                            onStartSearchNavigation = launchNavToQuery,
                                            onLaunchQuickPoi = { poi ->
                                                launchNavToQuery(poi.searchQueryVi, preferredTravelMode)
                                            },
                                            onAddSavedPlace = { title, emoji, address, mode ->
                                                scope.launch {
                                                    app.database.savedPlaceDao().upsert(
                                                        SavedPlaceEntity(
                                                            title = title,
                                                            iconEmoji = emoji,
                                                            rawQueryOrAddress = address,
                                                            latitude = null,
                                                            longitude = null,
                                                            preferredMode = mode
                                                        )
                                                    )
                                                    routingStatusMessage = "Đã lưu địa điểm: $emoji $title"
                                                }
                                            },
                                            onDeleteSavedPlace = { id ->
                                                scope.launch { app.database.savedPlaceDao().deleteById(id) }
                                            },
                                            onOpenNavigateHud = { activeGnaviTab = GnaviBottomTab.NAVIGATE },
                                            onOpenWatchCustomize = { activeGnaviTab = GnaviBottomTab.WATCH },
                                            onLaunchWazeHandoff = { query ->
                                                scope.launch {
                                                    val res = app.zeroApiRoutingEngine.handoffToWazeOrMod(query)
                                                    routingStatusMessage = res.fold(
                                                        onSuccess = { uri -> "Đã chuyển sang Waze: $uri" },
                                                        onFailure = { err -> "Chưa cài Waze: ${err.message}" }
                                                    )
                                                }
                                            },
                                            onTriggerWristVoice = {
                                                app.orchestrationBus.dispatch(OrchestratorCommand.TriggerWristGemini("GNAVI_HOME_MIC"))
                                            },
                                            onToggleDemoPreview = {
                                                isDemoPreviewEnabled = !isDemoPreviewEnabled
                                            },
                                            onGenerateWatchPreview = {
                                                scope.launch { renderLayer2Async(true) }
                                            }
                                        )
                                    }

                                    GnaviBottomTab.NAVIGATE -> {
                        CoolwalkCockpitScreen(
                            watchKbBadgeText = watchKbTelemetry.compressedKbText,
                            onReportIncident = reportIncident,
                            onOpenWatchCustomize = { activeGnaviTab = GnaviBottomTab.WATCH },
                            activeTab = activeTab,
                            themeMode = themeMode,
                            isNightAmoled = isNightAmoled,
                            gatekeeperState = gatekeeperState,
                            isWatchConnected = isWatchConnected,
                            connectedWatch = connectedWatch,
                            isLabBypassEnabled = isLabBypassEnabled,
                            isOrchestratorRunning = isOrchestratorRunning,
                            activeFgsMaskDescription = ForegroundServiceTypeResolver.describeMask(activeFgsMask),
                            watchMapColorMode = watchColorMode,
                            watchDisplayRotation = watchDisplayRotation,
                            orientationState = orientationState,
                            speedTelemetry = speedTelemetry,
                            configuredSpeedLimitKmh = fusedUiState.effectiveLimitKmh.takeIf { it > 0 } ?: configuredSpeedLimitKmh,
                            activeManeuver = liveManeuver,
                            tripSummary = fusedUiState.tripSummary ?: defaultTripSummary,
                            hazardBannerText = liveHazardBannerText,
                            routePoints = activeRoutePoints,
                            hazardPins = activeHazardPins,
                            savedPlaces = savedPlaces,
                            destinationInput = destinationInput,
                            preferredTravelMode = preferredTravelMode,
                            autoPipCoexistence = autoPipCoexistence,
                            externalMediaState = externalMediaState,
                            routingStatusMessage = routingStatusMessage,
                            sourceMode = fusedUiState.sourceMode,
                            averageSpeedZone = fusedUiState.averageSpeedZone,
                            renderedWatchCard = latestRenderedCard ?: lastDispatchedCard,
                            doctorScoreBadge = "${doctorReport.passedCount}/${doctorReport.totalApplicableCount}",
                            onOpenDoctor = {
                                doctorRefreshTick.intValue++
                                app.wazeModDataApiClient.refreshAvailability()
                                activeScreen = ActiveScreen.DOCTOR
                            },
                            onOpenLab = { activeScreen = ActiveScreen.LAB },
                            wristVoiceState = wristVoiceState,
                            onTriggerWristVoice = {
                                app.orchestrationBus.dispatch(OrchestratorCommand.TriggerWristGemini("HUD_MANUAL_MIC_BUTTON"))
                            },
                            micRmsDbfs = micRmsDbfs,
                            activeAlerts = fusedUiState.activeAlerts,
                            activeGeminiCard = fusedUiState.activeGeminiCard,
                            rideTracks = rideTrackUiItems,
                            layer2PreviewPngBytes = latestLayer2PngBytes,
                            doctorBlockedCount = doctorBlockedCount,
                            nextManeuverType = fusedUiState.currentNav?.nextManeuver,
                            isStandby = isStandby,
                            layer2PreviewBitmap = latestLayer2UprightBitmap,
                            watchMapFeedbackMessage = watchMapFeedback,
                            activeTransportLabel = activeTransportKind.labelVi,
                            musicHudTitle = musicHudTitle,
                            musicHudSubtitle = musicHudSubtitle,
                            isDemoPreviewEnabled = isDemoPreviewEnabled,
                            onToggleDemoPreview = { enabled -> isDemoPreviewEnabled = enabled },
                            onPushQuickWatchCard = pushCleanWatchTestCard,
                            onLaunchGeminiDestination = { query ->
                                destinationInput = query
                                scope.launch {
                                    val res = app.zeroApiRoutingEngine.startZeroApiNavigation(
                                        rawDestinationInput = query,
                                        mode = TravelMode.TWO_WHEELER,
                                        autoReturnToHudWithPip = autoPipCoexistence,
                                        targetCoordinatesTracker = { lat, lng ->
                                            app.speedometerEngine.setTargetDestination(lat, lng)
                                        }
                                    )
                                    routingStatusMessage = res.fold(
                                        onSuccess = { uri -> "Gemini dẫn đường (mode=l): $uri" },
                                        onFailure = { err -> "Lỗi mở Maps: ${err.message}" }
                                    )
                                }
                            },
                            onDeleteRideTrack = { trackId ->
                                scope.launch { app.database.rideTrackDao().deleteById(trackId) }
                            },
                            onGenerateWatchRasterPreview = {
                                scope.launch { renderLayer2Async(true) }
                            },
                            onSelectTab = { tab ->
                                app.orchestrationBus.dispatch(OrchestratorCommand.SwitchCockpitTab(tab))
                            },
                            onCycleThemeMode = {
                                val next = themeMode.nextCycle()
                                scope.launch { app.userSettingsDataStore.setHudThemePreference(next.name) }
                            },
                            onToggleLabBypass = { enabled ->
                                app.gatekeeper.setLabBypassEnabled(enabled)
                            },
                            onStartRide = {
                                val reason = if (isWatchConnected) {
                                    RideStartReason.ZERO_API_HUD_LAUNCH
                                } else {
                                    RideStartReason.USB_BENCH_LAB_SIMULATION
                                }
                                app.gatekeeper.requestStartRide(reason = reason, allowLabBypass = isLabBypassEnabled)
                            },
                            onSimulateArrival = {
                                app.gatekeeper.stopRideImmediately(RideStopReason.DESTINATION_ARRIVED)
                            },
                            onStopRide = {
                                app.gatekeeper.stopRideImmediately(RideStopReason.USER_MANUAL_STOP)
                            },
                            onRefreshBluetooth = {
                                app.gatekeeper.refreshBluetoothState()
                            },
                            onCycleWatchColorMode = {
                                val next = if (watchColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
                                    WatchMapColorMode.CHROMATIC_EMOJI_GNAVI
                                } else {
                                    WatchMapColorMode.FULL_COLOR_RASTER_410X502
                                }
                                setWatchColorMode(next)
                            },
                            onSelectWatchColorMode = setWatchColorMode,
                            onCycleWatchRotation = {
                                val rots = WatchDisplayRotation.entries
                                val next = rots[(rots.indexOf(watchDisplayRotation) + 1) % rots.size]
                                setWatchRotation(next)
                            },
                            onSelectWatchRotation = setWatchRotation,
                            onCycleOrientation = {
                                scope.launch { app.orientationController.cycleNext(this@MainActivity) }
                            },
                            onQuickLockOrientation = {
                                app.orientationController.quickLockCurrentAngle(this@MainActivity)
                            },
                            onSelectOrientationMode = { mode ->
                                scope.launch { app.orientationController.setMode(mode, this@MainActivity) }
                            },
                            onToggleForceSensor = { enabled ->
                                scope.launch {
                                    app.orientationController.setForceSensorWhenHudActive(
                                        enabled = enabled,
                                        applier = ActivityOrientationApplier(this@MainActivity)
                                    )
                                }
                            },
                            onSetAutoLockSpeed = { speed ->
                                scope.launch {
                                    app.orientationController.setAutoLockAboveSpeedKmh(
                                        speedKmh = speed,
                                        applier = ActivityOrientationApplier(this@MainActivity)
                                    )
                                }
                            },
                            onSetSpeedLimitPreset = { limit ->
                                scope.launch { app.userSettingsDataStore.setConfiguredSpeedLimitKmh(limit) }
                            },
                            onSimulateSpeedSpike = { kmh ->
                                app.speedometerEngine.injectSimulatedSpeedKmh(speedKmh = kmh)
                            },
                            onDestinationInputChanged = { destinationInput = it },
                            onSelectTravelMode = { mode ->
                                scope.launch { app.userSettingsDataStore.setPreferredTravelMode(mode) }
                            },
                            onToggleAutoPip = { enabled ->
                                scope.launch { app.userSettingsDataStore.setAutoPipCoexistence(enabled) }
                            },
                            onLaunchGoogleMapsNav = { rawQuery, mode ->
                                if (rawQuery.isBlank()) {
                                    routingStatusMessage = "Nhập địa chỉ, tọa độ hoặc link maps.app.goo.gl trước"
                                } else {
                                    scope.launch {
                                        val res = app.zeroApiRoutingEngine.startZeroApiNavigation(
                                            rawDestinationInput = rawQuery,
                                            mode = mode,
                                            autoReturnToHudWithPip = autoPipCoexistence,
                                            targetCoordinatesTracker = { lat, lng ->
                                                app.speedometerEngine.setTargetDestination(lat, lng)
                                            }
                                        )
                                        routingStatusMessage = res.fold(
                                            onSuccess = { uri -> "Đã mở Google Maps: $uri" },
                                            onFailure = { err -> "Lỗi mở Maps: ${err.message}" }
                                        )
                                    }
                                }
                            },
                            onLaunchWazeHandoff = { rawQuery ->
                                if (rawQuery.isBlank()) {
                                    routingStatusMessage = "Nhập địa chỉ để chuyển sang Waze"
                                } else {
                                    scope.launch {
                                        val res = app.zeroApiRoutingEngine.handoffToWazeOrMod(rawQuery)
                                        routingStatusMessage = res.fold(
                                            onSuccess = { uri -> "Đã chuyển sang Waze: $uri" },
                                            onFailure = { err -> "Chưa cài Waze: ${err.message}" }
                                        )
                                    }
                                }
                            },
                            onAddSavedPlace = { title, emoji, address, mode ->
                                scope.launch {
                                    app.database.savedPlaceDao().upsert(
                                        SavedPlaceEntity(
                                            title = title,
                                            iconEmoji = emoji,
                                            rawQueryOrAddress = address,
                                            latitude = null,
                                            longitude = null,
                                            preferredMode = mode
                                        )
                                    )
                                    routingStatusMessage = "Đã lưu địa điểm: $emoji $title"
                                }
                            },
                            onDeleteSavedPlace = { id ->
                                scope.launch { app.database.savedPlaceDao().deleteById(id) }
                            },
                            onMediaAction = { action ->
                                app.orchestrationBus.dispatch(OrchestratorCommand.MediaTransport(action))
                            }
                        )
                                    }

                                    GnaviBottomTab.WATCH -> {
                                        GnaviWatchCustomizeScreen(
                                            isWatchConnected = isWatchConnected,
                                            connectedWatch = connectedWatch,
                                            watchCustomization = watchCustomization,
                                            watchKbTelemetry = watchKbTelemetry,
                                            watchDisplayRotation = watchDisplayRotation,
                                            watchMapColorMode = watchColorMode,
                                            isNightAmoled = isNightAmoled,
                                            isStandby = isStandby,
                                            clockText = clockNowText,
                                            activeManeuver = liveManeuver,
                                            effectiveLimitKmh = effectiveLimitNow,
                                            speedKmh = speedTelemetry?.speedKmh ?: 0,
                                            hazardBannerText = liveHazardBannerText,
                                            tripSummary = fusedUiState.tripSummary ?: defaultTripSummary,
                                            renderedWatchCard = latestRenderedCard ?: lastDispatchedCard,
                                            layer2PreviewBitmap = latestLayer2UprightBitmap,
                                            layer2PreviewPngBytes = latestLayer2PngBytes,
                                            musicHudTitle = musicHudTitle,
                                            musicHudSubtitle = musicHudSubtitle,
                                            activeTransportLabel = activeTransportKind.labelVi,
                                            feedbackMessage = watchMapFeedback,
                                            onUpdateCustomization = { updated ->
                                                scope.launch { app.userSettingsDataStore.setWatchDisplayCustomization(updated) }
                                            },
                                            onSelectWatchRotation = setWatchRotation,
                                            onToggleTheme = {
                                                val next = themeMode.nextCycle()
                                                scope.launch { app.userSettingsDataStore.setHudThemePreference(next.name) }
                                            },
                                            onTestConnection = {
                                                pushCleanWatchTestCard()
                                                scope.launch { renderLayer2Async(true) }
                                            },
                                            onRefreshBluetooth = { app.gatekeeper.refreshBluetoothState() },
                                            onExportCompactBin = { scope.launch { renderLayer2Async(true) } },
                                            onOpenDoctor = {
                                                doctorRefreshTick.intValue++
                                                app.wazeModDataApiClient.refreshAvailability()
                                                activeScreen = ActiveScreen.DOCTOR
                                            }
                                        )
                                    }

                                    GnaviBottomTab.SETTINGS -> {
                                        GnaviSettingsHubScreen(
                                            themeMode = themeMode,
                                            orientationState = orientationState,
                                            configuredSpeedLimitKmh = effectiveLimitNow,
                                            doctorScoreBadge = "${doctorReport.passedCount}/${doctorReport.totalApplicableCount}",
                                            doctorBlockedCount = doctorBlockedCount,
                                            watchKbSummaryText = "${watchKbTelemetry.compressedKbText} (-${watchKbTelemetry.savedPercent}%)",
                                            rideTracks = rideTrackUiItems,
                                            onCycleThemeMode = {
                                                val next = themeMode.nextCycle()
                                                scope.launch { app.userSettingsDataStore.setHudThemePreference(next.name) }
                                            },
                                            onSelectOrientationMode = { mode ->
                                                scope.launch { app.orientationController.setMode(mode, this@MainActivity) }
                                            },
                                            onToggleForceSensor = { enabled ->
                                                scope.launch {
                                                    app.orientationController.setForceSensorWhenHudActive(
                                                        enabled = enabled,
                                                        applier = ActivityOrientationApplier(this@MainActivity)
                                                    )
                                                }
                                            },
                                            onSetAutoLockSpeed = { speed ->
                                                scope.launch {
                                                    app.orientationController.setAutoLockAboveSpeedKmh(
                                                        speedKmh = speed,
                                                        applier = ActivityOrientationApplier(this@MainActivity)
                                                    )
                                                }
                                            },
                                            onSetSpeedLimitPreset = { limit ->
                                                scope.launch { app.userSettingsDataStore.setConfiguredSpeedLimitKmh(limit) }
                                            },
                                            onOpenDoctor = {
                                                doctorRefreshTick.intValue++
                                                app.wazeModDataApiClient.refreshAvailability()
                                                activeScreen = ActiveScreen.DOCTOR
                                            },
                                            onOpenLab = { activeScreen = ActiveScreen.LAB },
                                            onOpenWatchCustomize = { activeGnaviTab = GnaviBottomTab.WATCH },
                                            onDeleteRideTrack = { trackId ->
                                                scope.launch { app.database.rideTrackDao().deleteById(trackId) }
                                            }
                                        )
                                    }
                                }
                            }
                            GnaviBottomNavBar(
                                activeTab = activeGnaviTab,
                                doctorBlockedCount = doctorBlockedCount,
                                onSelectTab = { activeGnaviTab = it }
                            )
                        }
                    }

                    ActiveScreen.DOCTOR -> {
                        PermissionDoctorScreen(
                            report = doctorReport,
                            diagnosticJson = diagnosticJson,
                            radarPreference = radarSourcePref,
                            wazeHeadlessLeaseEnabled = wazeHeadlessLeaseEnabled,
                            preferWazeWhenBothNavigating = preferWazeBothNav,
                            manualSpeedoWhenIdle = manualSpeedoWhenIdle,
                            statusToast = doctorStatusToast,
                            detectedWazePackages = wazeApiStatus.availablePackages,
                            onBack = { activeScreen = ActiveScreen.HUD },
                            onRefreshChecks = {
                                doctorRefreshTick.intValue++
                                app.gatekeeper.refreshBluetoothState()
                                app.wazeModDataApiClient.connectBestAvailable()
                                NotificationListenerRebindWatchdog.ensureBoundIfPermitted(this@MainActivity)
                                doctorStatusToast = "Đã quét lại trạng thái quyền & Waze Data API"
                            },
                            onFireChromaTestCard = {
                                pushCleanWatchTestCard()
                            },
                            onItemPrimaryAction = { id ->
                                when (id) {
                                    PermissionDoctorEngine.CHECK_BT -> {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                            ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.BLUETOOTH_CONNECT)
                                            != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
                                        } else {
                                            OemSettingsNavigator.openBluetoothSettings(this@MainActivity)
                                        }
                                    }
                                    PermissionDoctorEngine.CHECK_LOCATION -> {
                                        if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.ACCESS_FINE_LOCATION)
                                            != PackageManager.PERMISSION_GRANTED
                                        ) {
                                            permissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        } else {
                                            OemSettingsNavigator.openLocationSettings(this@MainActivity)
                                        }
                                    }
                                    PermissionDoctorEngine.CHECK_NOTIF_AUDIO -> {
                                        val req = buildList {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                add(Manifest.permission.POST_NOTIFICATIONS)
                                            }
                                            add(Manifest.permission.RECORD_AUDIO)
                                        }.toTypedArray()
                                        permissionLauncher.launch(req)
                                    }
                                    PermissionDoctorEngine.CHECK_NLS -> {
                                        OemSettingsNavigator.openNotificationListenerSettings(this@MainActivity)
                                    }
                                    PermissionDoctorEngine.CHECK_MI_FITNESS -> {
                                        OemSettingsNavigator.openMiFitnessApp(this@MainActivity)
                                    }
                                    PermissionDoctorEngine.CHECK_BATTERY -> {
                                        OemSettingsNavigator.openIgnoreBatteryOptimizations(this@MainActivity)
                                    }
                                    PermissionDoctorEngine.CHECK_AUTOSTART -> {
                                        OemSettingsNavigator.openOemAutostart(this@MainActivity)
                                    }
                                    PermissionDoctorEngine.CHECK_WAZE_API -> {
                                        val consentPkg = wazeApiStatus.consentPackageNeeded
                                        if (consentPkg != null) {
                                            val launched = OemSettingsNavigator.openWazeModOrWynAccessConsent(
                                                context = this@MainActivity,
                                                targetPackage = consentPkg,
                                                includeBackgroundSession = wazeHeadlessLeaseEnabled
                                            )
                                            doctorStatusToast = if (launched) {
                                                "Đã mở xin quyền Data API cho $consentPkg"
                                            } else {
                                                "Không mở được màn cấp quyền của $consentPkg"
                                            }
                                        } else {
                                            app.wazeModDataApiClient.connectBestAvailable()
                                            doctorStatusToast = "Đã thử kết nối lại Waze Mod / WYN Data API"
                                        }
                                    }
                                    PermissionDoctorEngine.CHECK_CALL_REDIRECT -> {
                                        val intent = GeminiCallRedirectionService.createRoleRequestIntent(this@MainActivity)
                                        if (intent != null) {
                                            roleLauncher.launch(intent)
                                        } else if (GeminiCallRedirectionService.isRoleHeld(this@MainActivity)) {
                                            doctorStatusToast = "Đã giữ ROLE_CALL_REDIRECTION (*999 sẵn sàng)"
                                        } else {
                                            doctorStatusToast = "Thiết bị không hỗ trợ ROLE_CALL_REDIRECTION (dùng ⏭️⏭️ hoặc nút 🎙️)"
                                        }
                                    }
                                    PermissionDoctorEngine.CHECK_HEALTH_CONNECT -> {
                                        if (!isHealthAvailable) {
                                            doctorStatusToast = "Chưa cài Health Connect — bạn vẫn nhập được file .gpx trong Lab"
                                        } else if (!hasHealthConnectPerms) {
                                            healthPermLauncher.launch(WatchGnssSyncRepository.REQUIRED_HEALTH_PERMISSIONS)
                                        } else {
                                            scope.launch {
                                                val synced = app.watchGnssSyncRepository.syncRecentWatchGnssWorkouts(
                                                    Instant.now().minusSeconds(30L * 86_400L)
                                                )
                                                synced.forEach { persistTrack(it) }
                                                doctorStatusToast = "Đã đồng bộ ${synced.size} buổi tập GNSS từ Health Connect"
                                            }
                                        }
                                    }
                                }
                            },
                            onItemSecondaryAction = { id ->
                                when (id) {
                                    PermissionDoctorEngine.CHECK_NLS -> {
                                        OemSettingsNavigator.openAppDetails(this@MainActivity)
                                    }
                                    PermissionDoctorEngine.CHECK_MI_FITNESS -> {
                                        scope.launch {
                                            app.userSettingsDataStore.setMiFitnessConfirmed(!miFitnessConfirmed)
                                            doctorStatusToast = if (!miFitnessConfirmed) {
                                                "Đã xác nhận Mi Fitness hiển thị thẻ"
                                            } else {
                                                "Đã đặt lại xác nhận Mi Fitness"
                                            }
                                        }
                                    }
                                    PermissionDoctorEngine.CHECK_AUTOSTART -> {
                                        scope.launch {
                                            app.userSettingsDataStore.setOemAutostartConfirmed(!oemAutostartConfirmed)
                                            doctorStatusToast = if (!oemAutostartConfirmed) {
                                                "Đã xác nhận bật Autostart OEM"
                                            } else {
                                                "Đã đặt lại xác nhận Autostart"
                                            }
                                        }
                                    }
                                }
                            },
                            onSelectRadarPreference = { pref ->
                                scope.launch { app.userSettingsDataStore.setRadarSourcePreference(pref) }
                                doctorStatusToast = "Nguồn radar: ${pref.labelVi}"
                            },
                            onToggleWazeHeadlessLease = { enabled ->
                                scope.launch { app.userSettingsDataStore.setWazeHeadlessLeaseEnabled(enabled) }
                            },
                            onTogglePreferWazeBothNav = { enabled ->
                                scope.launch { app.userSettingsDataStore.setPreferWazeWhenBothNavigating(enabled) }
                            },
                            onToggleManualSpeedo = { enabled ->
                                scope.launch { app.userSettingsDataStore.setManualSpeedoWhenIdle(enabled) }
                            }
                        )
                    }

                    ActiveScreen.LAB -> {
                        UsbBenchLabScreen(
                            replayState = replayState,
                            isLabBypassEnabled = isLabBypassEnabled,
                            watchColorMode = watchColorMode,
                            watchDisplayRotation = watchDisplayRotation,
                            fontProfile = watchFontProfile,
                            lastDispatchedCard = lastDispatchedCard ?: latestRenderedCard,
                            lastLatencyMs = lastDispatchLatencyMs,
                            onBack = { activeScreen = ActiveScreen.HUD },
                            onToggleLabBypass = { enabled -> app.gatekeeper.setLabBypassEnabled(enabled) },
                            onSelectScenario = { id -> app.vietnamRouteReplayEngine.selectScenario(id) },
                            onSetSpeedMultiplier = { mult -> app.vietnamRouteReplayEngine.setSpeedMultiplier(mult) },
                            onPlay = { app.vietnamRouteReplayEngine.play() },
                            onPause = { app.vietnamRouteReplayEngine.pause() },
                            onStepNext = { app.vietnamRouteReplayEngine.stepNext() },
                            onReset = { app.vietnamRouteReplayEngine.reset() },
                            onInjectEvent = { ev -> app.vietnamRouteReplayEngine.injectEvent(ev) },
                            onFireQuickTestCard = {
                                scope.launch { app.vietnamRouteReplayEngine.fireQuickTestCard() }
                            },
                            onFireGlyphCard = { idx ->
                                scope.launch { app.vietnamRouteReplayEngine.fireGlyphCalibrationCard(idx) }
                            },
                            onSelectColorMode = { mode ->
                                app.orchestrationBus.setWatchMapColorMode(mode)
                                scope.launch { app.userSettingsDataStore.setWatchMapColorMode(mode) }
                            },
                            onCycleWatchRotation = {
                                val rots = WatchDisplayRotation.entries
                                val next = rots[(rots.indexOf(watchDisplayRotation) + 1) % rots.size]
                                setWatchRotation(next)
                            },
                            onSelectWatchRotation = setWatchRotation,
                            onUpdateFontProfile = { updated ->
                                scope.launch { app.userSettingsDataStore.setWatchFontProfile(updated) }
                            },
                            onSetLogFilter = { tag -> app.vietnamRouteReplayEngine.setLogFilter(tag) },
                            onClearLogs = { app.vietnamRouteReplayEngine.clearLogs() },
                            scoDeviceLabel = app.scoAudioController.describeDevice(connectedWatch?.macAddress),
                            wristVoiceState = wristVoiceState,
                            micRmsDbfs = micRmsDbfs,
                            lastScoLatencyMs = lastScoLatencyMs,
                            lastLoopbackResult = lastLoopbackResult,
                            onRunScoLoopbackTest = {
                                scope.launch { app.wristVoiceBridge.runWatchMicSpeakerScoLoopbackTest() }
                            },
                            onSimulateDoubleTapGemini = {
                                app.watchMediaSessionBridge.simulateDoubleTapNext()
                            },
                            onSimulatePrevRepeatNav = {
                                app.wristVoiceBridge.triggerRepeatNavCard()
                            },
                            onSimulateMagicCall999 = {
                                app.wristVoiceBridge.dryRunCallRedirection("*999")
                            },
                            transportLabels = TransportKind.entries.map { it.name to it.labelVi },
                            activeTransportId = activeTransportKind.name,
                            lastLayer2Summary = lastLayer2Summary,
                            gnssTracksSummary = rideTracks.map { t ->
                                "${t.title} • ${"%.2f".format(t.totalDistanceMeters / 1000f)}km • ${t.pointCount}pt • max ${"%.0f".format(t.maxSpeedKmh)}km/h"
                            },
                            gnssStatusMessage = gnssStatusMessage,
                            onSelectTransport = { id ->
                                TransportKind.entries.firstOrNull { it.name == id }?.let { kind ->
                                    app.watchTransportRegistry.selectTransport(kind)
                                }
                            },
                            onRenderLayer2AndExportBin = {
                                scope.launch { renderLayer2Async(true) }
                            },
                            layer2PreviewPngBytes = latestLayer2PngBytes,
                            isNightAmoled = isNightAmoled,
                            layer2PreviewBitmap = latestLayer2UprightBitmap,
                            layer2RawPreviewBitmap = latestLayer2RawBitmap,
                            onSyncHealthConnect = {
                                if (!isHealthAvailable) {
                                    gnssStatusMessage = "Health Connect chưa khả dụng trên thiết bị này"
                                } else if (!hasHealthConnectPerms) {
                                    healthPermLauncher.launch(WatchGnssSyncRepository.REQUIRED_HEALTH_PERMISSIONS)
                                } else {
                                    scope.launch {
                                        val synced = app.watchGnssSyncRepository.syncRecentWatchGnssWorkouts(
                                            Instant.now().minusSeconds(30L * 86_400L)
                                        )
                                        synced.forEach { persistTrack(it) }
                                        gnssStatusMessage = "Đã đồng bộ ${synced.size} buổi tập Health Connect"
                                    }
                                }
                            },
                            onImportGpxFile = {
                                gpxPickerLauncher.launch(arrayOf("*/*"))
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingDestination(intent)
    }

    override fun onStart() {
        super.onStart()
        displayManager?.registerDisplayListener(displayListener, null)
        lightSensor?.let { sensor ->
            sensorManager?.registerListener(lightListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
    }

    override fun onResume() {
        super.onResume()
        doctorRefreshTick.intValue++
        NotificationListenerRebindWatchdog.ensureBoundIfPermitted(this)
    }

    override fun onStop() {
        displayManager?.unregisterDisplayListener(displayListener)
        sensorManager?.unregisterListener(lightListener)
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
    }

    private fun buildDoctorEnvironment(
        isWatchConnected: Boolean,
        isMiFitnessConfirmed: Boolean,
        isOemAutostartConfirmed: Boolean,
        wazeApiStatus: WazeDataApiStatus,
        isHealthConnectAvailable: Boolean = false,
        hasHealthConnectPermissions: Boolean = false
    ): DoctorEnvironmentSnapshot {
        val hasBtConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val hasBondedWatch = if (hasBtConnect) {
            runCatching {
                val bm = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                bm?.adapter?.bondedDevices?.any {
                    val name = it.name.orEmpty().lowercase()
                    name.contains("redmi watch") || name.contains("watch 5 lite") || name.contains("mi watch")
                } == true
            }.getOrDefault(false)
        } else {
            false
        }
        val hasFineLocation = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val isGpsEnabled = runCatching {
            lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        }.getOrDefault(false)
        val hasPostNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val hasRecordAudio = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val nlsEnabled = NotificationListenerRebindWatchdog.isPermissionGrantedInSettings(this)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBatteryOpt = runCatching {
            pm?.isIgnoringBatteryOptimizations(packageName) == true
        }.getOrDefault(false)

        var callRedirectAvailable = false
        var callRedirectHeld = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            callRedirectAvailable = roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_REDIRECTION) == true
            callRedirectHeld = roleManager?.isRoleHeld(RoleManager.ROLE_CALL_REDIRECTION) == true
        }

        return DoctorEnvironmentSnapshot(
            sdkInt = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            hasBtConnectPermission = hasBtConnect,
            isWatchConnectedOrBonded = isWatchConnected || hasBondedWatch,
            hasFineLocationPermission = hasFineLocation,
            isGpsEnabled = isGpsEnabled,
            hasPostNotificationsPermission = hasPostNotif,
            hasRecordAudioPermission = hasRecordAudio,
            isNotificationListenerEnabled = nlsEnabled,
            isMiFitnessConfirmed = isMiFitnessConfirmed,
            isIgnoringBatteryOptimizations = ignoringBatteryOpt,
            isOemAutostartConfirmed = isOemAutostartConfirmed,
            isCallRedirectionAvailable = callRedirectAvailable,
            isCallRedirectionHeld = callRedirectHeld,
            wazeApiStatus = wazeApiStatus,
            isHealthConnectAvailable = isHealthConnectAvailable,
            hasHealthConnectPermissions = hasHealthConnectPermissions
        )
    }

    private fun extractIncomingDestination(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                if (!text.isNullOrBlank()) {
                    sharedDestinationState.value = text
                }
            }
            Intent.ACTION_VIEW -> {
                val data = intent.dataString?.trim()
                if (!data.isNullOrBlank() && data.startsWith("geo:", ignoreCase = true)) {
                    sharedDestinationState.value = data
                }
            }
        }
    }

    private fun currentSurfaceRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
}
