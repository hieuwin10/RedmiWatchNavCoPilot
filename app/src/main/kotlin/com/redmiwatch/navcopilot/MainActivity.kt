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
import com.redmiwatch.navcopilot.watchrender.transport.TransportKind
import com.redmiwatch.navcopilot.watchrender.transport.WatchfacePhotoSyncAdapter
import java.time.Instant
import kotlinx.coroutines.Dispatchers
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
            var doctorStatusToast by remember { mutableStateOf<String?>(null) }

            BackHandler(enabled = activeScreen != ActiveScreen.HUD) {
                activeScreen = ActiveScreen.HUD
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
            var gnssStatusMessage by remember { mutableStateOf<String?>(null) }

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

            val demoRoute = remember { GnaviWazeMapStyleBuilder.defaultSaigonVoVanKietDemoRoute() }
            val demoHazards = remember { GnaviWazeMapStyleBuilder.defaultSaigonDemoHazards() }
            val defaultManeuver = remember { ActiveManeuverUiModel() }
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

            val liveManeuver = remember(fusedUiState.currentNav) {
                val nav = fusedUiState.currentNav ?: return@remember defaultManeuver
                val (_, labelVi) = nav.maneuver.toGlyphAndViLabel()
                val distText = nav.distanceDisplay?.takeIf { it.isNotBlank() }
                    ?: nav.distanceMeters?.let { m -> if (m >= 1000) "%.1f km".format(m / 1000f) else "$m m" }
                    ?: "--"
                val laneItems = nav.laneGuidance.map { hint ->
                    LaneUiItem(
                        glyph = hint.allowedDirections.firstOrNull()?.toGlyphAndViLabel()?.first ?: "⬆️",
                        isRecommended = hint.isRecommended
                    )
                }.ifEmpty {
                    listOf(
                        LaneUiItem("↖", isRecommended = false),
                        LaneUiItem("⬆️", isRecommended = false),
                        LaneUiItem("↗", isRecommended = true)
                    )
                }
                ActiveManeuverUiModel(
                    maneuverType = nav.maneuver,
                    distanceText = distText,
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
                (app.watchOutputEventConsumer.latestSnapshot.value
                    ?: TacticalNavSnapshot(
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
                    )).copy(watchDisplayRotation = watchDisplayRotation)
            }

            val renderLayer2Async: suspend (exportBin: Boolean) -> Unit = { exportBin ->
                val snap = buildWatchSnapshotForRaster()
                val result = withContext(Dispatchers.Default) {
                    val frame = app.rasterRenderer.renderFrame(snap, isNightMode = isNightAmoled)
                    if (exportBin) {
                        val quantized = FloydSteinbergQuantizer.quantize240(frame.rawRgba)
                        val binBytes = Gen2WatchfaceBinPackager.packExperimentalBin(quantized, frame.rotation.degrees)
                        val hdr = Gen2WatchfaceBinPackager.parseAndVerifyHeader(binBytes)
                        Triple(frame, binBytes.size, hdr != null)
                    } else {
                        Triple(frame, 0, true)
                    }
                }
                val (frame, binSize, crcOk) = result
                latestLayer2PngBytes = frame.compressedPngBytes
                if (exportBin) {
                    val photoSync = app.watchTransportRegistry.adapterFor(TransportKind.WATCHFACE_PHOTO_SYNC) as? WatchfacePhotoSyncAdapter
                    val exported = photoSync?.pushRasterFrame(frame, snap) ?: false
                    lastLayer2Summary = "${frame.width}×${frame.height} rot=${frame.rotation.degrees}° | PNG=${frame.compressedPngBytes.size / 1024}KB | .bin3652=${binSize / 1024}KB | CRC=${if (crcOk) "OK" else "ERR"} | Saved=$exported"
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

            LaunchedEffect(watchColorMode, watchDisplayRotation, isNightAmoled, fusedUiState.currentNav?.maneuverKey, speedTelemetry?.speedKmh) {
                if (watchColorMode == WatchMapColorMode.FULL_COLOR_RASTER_410X502) {
                    renderLayer2Async(false)
                }
            }

            val liveHazardBannerText = remember(fusedUiState.activeHazard, fusedUiState.activeAlerts) {
                val hz = fusedUiState.activeHazard ?: fusedUiState.activeAlerts.firstOrNull()
                if (hz != null) {
                    val limitPart = hz.speedLimitKmh?.let { " $it" }.orEmpty()
                    val distPart = hz.distanceMeters?.let { " • $it m" }.orEmpty()
                    "${hz.emoji} ${hz.shortTitleVi}$limitPart$distPart"
                } else {
                    "📸 Cam phạt nguội 50 • 300 m (Chờ radar Waze/WYN)"
                }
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

            GnaviCoolwalkTheme(darkTheme = isNightAmoled) {
                when (activeScreen) {
                    ActiveScreen.HUD -> {
                        CoolwalkCockpitScreen(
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
                            routePoints = demoRoute,
                            hazardPins = demoHazards,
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
                                scope.launch {
                                    val testCard = RenderedWatchTextCard(
                                        title = "↱ 487m • Rẽ phải",
                                        bodyLines = listOf(
                                            "[GM+WZ] Võ Văn Kiệt",
                                            "📸 Cam 50 • 300m",
                                            "29/50 km/h • 32 ph • 16:22"
                                        ),
                                        scenario = WatchCardScenario.STANDARD_MANEUVER,
                                        priority = DispatchPriority.PREEMPT_IMMEDIATE
                                    )
                                    val ok = app.watchNotificationDispatcher.dispatchToWatch(
                                        card = testCard,
                                        shouldVibrate = true,
                                        isSilentRestore = false
                                    )
                                    doctorStatusToast = if (ok) {
                                        "Đã đẩy thẻ test gọn sang Mi Fitness (${app.watchNotificationDispatcher.lastDispatchLatencyMs.value}ms)"
                                    } else {
                                        "Chưa đẩy được: hãy bật Lab Bypass hoặc kết nối đồng hồ & cấp POST_NOTIFICATIONS"
                                    }
                                }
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
