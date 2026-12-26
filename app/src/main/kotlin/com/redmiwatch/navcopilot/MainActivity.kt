package com.redmiwatch.navcopilot

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.redmiwatch.navcopilot.bridge.listener.NotificationListenerRebindWatchdog
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.data.db.SavedPlaceEntity
import com.redmiwatch.navcopilot.hud.cockpit.CoolwalkCockpitScreen
import com.redmiwatch.navcopilot.hud.model.ActiveManeuverUiModel
import com.redmiwatch.navcopilot.hud.model.HudThemeMode
import com.redmiwatch.navcopilot.hud.model.SavedPlaceUiItem
import com.redmiwatch.navcopilot.hud.orientation.ActivityOrientationApplier
import com.redmiwatch.navcopilot.hud.theme.GnaviCoolwalkTheme
import com.redmiwatch.navcopilot.map.engine.style.GnaviWazeMapStyleBuilder
import com.redmiwatch.navcopilot.service.CoPilotOrchestratorService
import com.redmiwatch.navcopilot.service.ForegroundServiceTypeResolver
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val app: NavCoPilotApplication
        get() = application as NavCoPilotApplication

    private var displayManager: DisplayManager? = null
    private var sensorManager: SensorManager? = null
    private var lightSensor: Sensor? = null

    private val sharedDestinationState = mutableStateOf("")
    private val ambientPrefersNight = mutableStateOf(true)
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
        enableEdgeToEdge()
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

            val savedPlaceEntities by app.database.savedPlaceDao().observeAll().collectAsState(initial = emptyList())
            val configuredSpeedLimitKmh by app.userSettingsDataStore.configuredSpeedLimitKmh.collectAsState(initial = 50)
            val preferredTravelMode by app.userSettingsDataStore.preferredTravelMode.collectAsState(
                initial = com.redmiwatch.navcopilot.core.model.TravelMode.TWO_WHEELER
            )
            val hudThemePref by app.userSettingsDataStore.hudThemePreference.collectAsState(initial = "NIGHT")
            val autoPipCoexistence by app.userSettingsDataStore.autoPipCoexistence.collectAsState(initial = true)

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
                    configuredSpeedLimitKmh = configuredSpeedLimitKmh,
                    activeManeuver = defaultManeuver,
                    tripSummary = defaultTripSummary,
                    hazardBannerText = "📸 Cam phạt nguội 50 • 300 m (Waze Mod Demo)",
                    routePoints = demoRoute,
                    hazardPins = demoHazards,
                    savedPlaces = savedPlaces,
                    destinationInput = destinationInput,
                    preferredTravelMode = preferredTravelMode,
                    autoPipCoexistence = autoPipCoexistence,
                    externalMediaState = externalMediaState,
                    routingStatusMessage = routingStatusMessage,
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
                        val modes = WatchMapColorMode.entries
                        val next = modes[(modes.indexOf(watchColorMode) + 1) % modes.size]
                        app.orchestrationBus.setWatchMapColorMode(next)
                        scope.launch { app.userSettingsDataStore.setWatchMapColorMode(next) }
                    },
                    onCycleWatchRotation = {
                        val rots = WatchDisplayRotation.entries
                        val next = rots[(rots.indexOf(watchDisplayRotation) + 1) % rots.size]
                        app.orchestrationBus.setWatchDisplayRotation(next)
                        scope.launch { app.userSettingsDataStore.setWatchDisplayRotation(next) }
                    },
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

    override fun onStop() {
        displayManager?.unregisterDisplayListener(displayListener)
        sensorManager?.unregisterListener(lightListener)
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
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
