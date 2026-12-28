package com.redmiwatch.navcopilot

import android.app.Application
import com.redmiwatch.navcopilot.bridge.gemini.GeminiIntentActionRouter
import com.redmiwatch.navcopilot.bridge.gemini.GeminiResponsePipeline
import com.redmiwatch.navcopilot.bridge.gmaps.GoogleMapsParser
import com.redmiwatch.navcopilot.bridge.listener.NotificationRouter
import com.redmiwatch.navcopilot.bridge.media.ExternalMediaSessionBridge
import com.redmiwatch.navcopilot.bridge.waze.WazeModDataApiClient
import com.redmiwatch.navcopilot.bridge.waze.WazePackageSniffer
import com.redmiwatch.navcopilot.bridge.waze.WazeParser
import com.redmiwatch.navcopilot.bridge.waze.WazeTrustMode
import com.redmiwatch.navcopilot.bridge.waze.WazeWhitelistConfig
import com.redmiwatch.navcopilot.core.contract.NotificationBridgeSink
import com.redmiwatch.navcopilot.core.contract.NotificationBridgeSinkProvider
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeperProvider
import com.redmiwatch.navcopilot.core.contract.WristTriggerSource
import com.redmiwatch.navcopilot.core.contract.WristVoiceTriggerProvider
import com.redmiwatch.navcopilot.core.contract.WristVoiceTriggerSink
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.RadarSourcePreference
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBus
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBusImpl
import com.redmiwatch.navcopilot.data.datastore.UserSettingsDataStore
import com.redmiwatch.navcopilot.data.db.AppDatabase
import com.redmiwatch.navcopilot.data.health.WatchGnssSyncRepository
import com.redmiwatch.navcopilot.data.resolver.MapsShortLinkResolver
import com.redmiwatch.navcopilot.fusion.DualNavFusionEngine
import com.redmiwatch.navcopilot.gatekeeper.WatchConnectionGatekeeperImpl
import com.redmiwatch.navcopilot.hud.orientation.OrientationController
import com.redmiwatch.navcopilot.hud.orientation.OrientationMode
import com.redmiwatch.navcopilot.lab.simulator.VietnamRouteReplayEngine
import com.redmiwatch.navcopilot.location.PhoneGpsSpeedometerEngine
import com.redmiwatch.navcopilot.routing.ZeroApiRoutingEngine
import com.redmiwatch.navcopilot.voice.AndroidWristVoiceFgsController
import com.redmiwatch.navcopilot.voice.LocalRideAwareGeminiClient
import com.redmiwatch.navcopilot.voice.WristVoiceBridge
import com.redmiwatch.navcopilot.voice.sco.BluetoothScoAudioController
import com.redmiwatch.navcopilot.voice.trigger.WatchMediaSessionBridge
import com.redmiwatch.navcopilot.voice.tts.SmartTtsMixer
import com.redmiwatch.navcopilot.watchrender.consumer.WatchOutputEventConsumer
import com.redmiwatch.navcopilot.watchrender.layer1.AndroidWatchNotificationPoster
import com.redmiwatch.navcopilot.watchrender.layer1.ChromaticGnaviNotificationRenderer
import com.redmiwatch.navcopilot.watchrender.layer1.GlyphFallbackRegistry
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import com.redmiwatch.navcopilot.watchrender.layer1.TacticalUnicodeMapRenderer
import com.redmiwatch.navcopilot.watchrender.layer1.WatchLineWrapCalculator
import com.redmiwatch.navcopilot.watchrender.layer2.GeoPoint
import com.redmiwatch.navcopilot.watchrender.layer2.GnaviWazeWatchRasterRenderer
import com.redmiwatch.navcopilot.watchrender.transport.FutureVelaWearOsAdapter
import com.redmiwatch.navcopilot.watchrender.transport.GadgetbridgeBleAdapter
import com.redmiwatch.navcopilot.watchrender.transport.MiFitnessModRpkAdapter
import com.redmiwatch.navcopilot.watchrender.transport.StockMiFitnessTextAdapter
import com.redmiwatch.navcopilot.watchrender.transport.WatchTransportRegistry
import com.redmiwatch.navcopilot.watchrender.transport.WatchfacePhotoSyncAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class NavCoPilotApplication :
    Application(),
    WatchConnectionGatekeeperProvider,
    NotificationBridgeSinkProvider,
    WristVoiceTriggerProvider {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var latestFontProfile: WatchFontProfile = WatchFontProfile()

    @Volatile
    var isNightModeActive: Boolean = true

    @Volatile
    var activeRouteGeoPoints: List<GeoPoint> = emptyList()

    val userSettingsDataStore: UserSettingsDataStore by lazy {
        UserSettingsDataStore(applicationContext)
    }

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(applicationContext)
    }

    val mapsShortLinkResolver: MapsShortLinkResolver by lazy {
        MapsShortLinkResolver()
    }

    val orchestrationBus: CrossAppOrchestrationBus by lazy {
        CrossAppOrchestrationBusImpl()
    }

    override val gatekeeper: WatchConnectionGatekeeper by lazy {
        WatchConnectionGatekeeperImpl(
            appContext = applicationContext,
            appScope = applicationScope,
            pinnedMacProvider = { userSettingsDataStore.cachedPinnedWatchMac }
        )
    }

    val glyphFallbackRegistry: GlyphFallbackRegistry by lazy {
        GlyphFallbackRegistry()
    }

    val watchLineWrapCalculator: WatchLineWrapCalculator by lazy {
        WatchLineWrapCalculator()
    }

    val tacticalUnicodeMapRenderer: TacticalUnicodeMapRenderer by lazy {
        TacticalUnicodeMapRenderer(
            glyphs = glyphFallbackRegistry,
            lineCalc = watchLineWrapCalculator
        )
    }

    val chromaticGnaviNotificationRenderer: ChromaticGnaviNotificationRenderer by lazy {
        ChromaticGnaviNotificationRenderer(
            glyphs = glyphFallbackRegistry,
            lineCalc = watchLineWrapCalculator,
            monoRenderer = tacticalUnicodeMapRenderer
        )
    }

    val watchNotificationDispatcher: MiFitnessNotificationDispatcher by lazy {
        MiFitnessNotificationDispatcher(
            gatekeeper = gatekeeper,
            poster = AndroidWatchNotificationPoster(applicationContext)
        )
    }

    val rasterRenderer: GnaviWazeWatchRasterRenderer by lazy {
        GnaviWazeWatchRasterRenderer()
    }

    val watchTransportRegistry: WatchTransportRegistry by lazy {
        WatchTransportRegistry(
            listOf(
                StockMiFitnessTextAdapter(watchNotificationDispatcher),
                WatchfacePhotoSyncAdapter(applicationContext),
                MiFitnessModRpkAdapter(),
                GadgetbridgeBleAdapter(applicationContext),
                FutureVelaWearOsAdapter()
            )
        )
    }

    val watchGnssSyncRepository: WatchGnssSyncRepository by lazy {
        WatchGnssSyncRepository(applicationContext)
    }

    val dualNavFusionEngine: DualNavFusionEngine by lazy {
        DualNavFusionEngine(
            scope = applicationScope,
            onArrivedAutoSleepHook = {
                gatekeeper.stopRideImmediately(RideStopReason.DESTINATION_ARRIVED)
            }
        )
    }

    @Volatile
    var currentWatchCustomization: com.redmiwatch.navcopilot.core.model.WatchDisplayCustomization =
        com.redmiwatch.navcopilot.core.model.WatchDisplayCustomization()

    val watchOutputEventConsumer: WatchOutputEventConsumer by lazy {
        WatchOutputEventConsumer(
            gatekeeper = gatekeeper,
            renderer = chromaticGnaviNotificationRenderer,
            dispatcher = watchNotificationDispatcher,
            colorModeProvider = { orchestrationBus.watchMapColorMode.value },
            watchRotationProvider = { orchestrationBus.watchDisplayRotation.value },
            fontProfileProvider = { latestFontProfile },
            rasterRenderer = rasterRenderer,
            transportRegistry = watchTransportRegistry,
            isNightModeProvider = { isNightModeActive },
            routeGeometryProvider = {
                val gps = speedometerEngine.telemetry.value
                val route = activeRouteGeoPoints
                if (gps != null && gps.latitude != 0.0 && gps.longitude != 0.0 && route.size >= 2) {
                    rasterRenderer.projectRouteToLocalMeters(
                        vehicleLat = gps.latitude,
                        vehicleLng = gps.longitude,
                        bearingDegrees = gps.bearingDegrees,
                        routePoints = route
                    )
                } else {
                    null
                }
            },
            customizationProvider = { currentWatchCustomization }
        )
    }

    val speedometerEngine: PhoneGpsSpeedometerEngine by lazy {
        PhoneGpsSpeedometerEngine(
            context = applicationContext,
            speedLimitProviderKmh = { userSettingsDataStore.cachedSpeedLimitKmh },
            dynamicSpeedLimitProviderKmh = { dualNavFusionEngine.activeRadarLimitKmh() },
            onDestinationProximityReached = {
                gatekeeper.stopRideImmediately(RideStopReason.DESTINATION_ARRIVED)
            }
        )
    }

    val zeroApiRoutingEngine: ZeroApiRoutingEngine by lazy {
        ZeroApiRoutingEngine(
            appContext = applicationContext,
            appScope = applicationScope,
            linkResolver = mapsShortLinkResolver,
            gatekeeper = gatekeeper
        )
    }

    val orientationController: OrientationController by lazy {
        OrientationController(
            persistMode = { mode -> userSettingsDataStore.setOrientationModeName(mode.name) },
            persistForceSensor = { enabled -> userSettingsDataStore.setForceSensorWhenHudActive(enabled) },
            persistAutoLockSpeedKmh = { speed -> userSettingsDataStore.setAutoLockAboveSpeedKmh(speed) }
        )
    }

    val wazePackageSniffer: WazePackageSniffer by lazy {
        WazePackageSniffer(applicationContext)
    }

    val googleMapsParser: GoogleMapsParser by lazy {
        GoogleMapsParser()
    }

    val wazeParser: WazeParser by lazy {
        WazeParser(googleMapsParser)
    }

    val geminiPipeline: GeminiResponsePipeline by lazy {
        GeminiResponsePipeline()
    }

    val geminiIntentActionRouter: GeminiIntentActionRouter by lazy {
        GeminiIntentActionRouter()
    }

    override val notificationBridgeSink: NotificationBridgeSink by lazy {
        NotificationRouter(
            wazeWhitelistProvider = {
                val parsedEntries = userSettingsDataStore.cachedWazeWhitelistMap.mapValues { (_, modeName) ->
                    WazeTrustMode.entries.firstOrNull { it.name == modeName } ?: WazeTrustMode.FULL_WAZE
                }
                WazeWhitelistConfig(
                    autoDetectEnabled = userSettingsDataStore.cachedWazeAutoDetectEnabled,
                    entries = parsedEntries
                )
            },
            wazeSniffer = wazePackageSniffer,
            gmapsParser = googleMapsParser,
            wazeParser = wazeParser,
            geminiPipeline = geminiPipeline,
            onNavigationFrame = { frame ->
                dualNavFusionEngine.onNavigationFrame(frame)
                if (gatekeeper.isWatchConnectedFast) {
                    val reason = if (frame.source == NavSource.GOOGLE_MAPS) {
                        RideStartReason.GOOGLE_MAPS_NAVIGATION_DETECTED
                    } else {
                        RideStartReason.WAZE_MOD_ACTIVE_DETECTED
                    }
                    gatekeeper.requestStartRide(reason)
                }
            },
            onHazardAlert = { alert ->
                dualNavFusionEngine.onHazardAlert(alert)
            },
            onSpeedLimitOnly = { limitKmh, source ->
                dualNavFusionEngine.onSpeedLimitFromNotification(limitKmh, source)
            },
            onGeminiCard = { card ->
                dualNavFusionEngine.onGeminiCard(card)
            },
            onNavSessionEnded = { source ->
                dualNavFusionEngine.onNavSessionEnded(source)
            }
        )
    }

    val externalMediaSessionBridge: ExternalMediaSessionBridge by lazy {
        ExternalMediaSessionBridge(
            context = applicationContext,
            onMediaStateChanged = { state ->
                orchestrationBus.publishExternalMedia(state)
            }
        )
    }

    val wazeModDataApiClient: WazeModDataApiClient by lazy {
        WazeModDataApiClient(
            appContext = applicationContext,
            scope = applicationScope,
            onSnapshot = { snap ->
                dualNavFusionEngine.onWazeAidlSnapshot(snap)
                if (snap != null && gatekeeper.isWatchConnectedFast) {
                    gatekeeper.requestStartRide(RideStartReason.WAZE_MOD_ACTIVE_DETECTED)
                }
            },
            onWynExpired = {
                dualNavFusionEngine.onWynExpired()
            }
        )
    }

    val scoAudioController: BluetoothScoAudioController by lazy {
        BluetoothScoAudioController(
            context = applicationContext,
            watchdogScope = applicationScope
        )
    }

    val smartTtsMixer: SmartTtsMixer by lazy {
        SmartTtsMixer(applicationContext)
    }

    val wristVoiceBridge: WristVoiceBridge by lazy {
        WristVoiceBridge(
            scope = applicationScope,
            gatekeeper = gatekeeper,
            scoController = scoAudioController,
            ttsMixer = smartTtsMixer,
            fgsController = AndroidWristVoiceFgsController(applicationContext),
            geminiClient = LocalRideAwareGeminiClient(
                onStartNavigation = { poiQuery ->
                    orchestrationBus.dispatch(
                        OrchestratorCommand.StartNavigation(poiQuery, TravelMode.TWO_WHEELER, wakeWazeRadar = true)
                    )
                }
            ),
            onDispatchGeminiCard = { geminiSnapshot ->
                val rendered = chromaticGnaviNotificationRenderer.render(geminiSnapshot, latestFontProfile)
                watchNotificationDispatcher.dispatchToWatch(rendered, shouldVibrate = true)
            },
            onUpdateMusicHudStatus = { title, subText ->
                watchMediaSessionBridge.showGeminiStateOnMusicHud(title, subText)
            },
            onRepeatNavCard = {
                // Visual refresh only on the watch — strictly NO traffic/navigation TTS.
                val snap = watchOutputEventConsumer.latestSnapshot.value ?: return@WristVoiceBridge
                val card = chromaticGnaviNotificationRenderer.render(snap, latestFontProfile)
                watchNotificationDispatcher.dispatchToWatch(card, shouldVibrate = true)
            }
        )
    }

    override val wristVoiceTriggerSink: WristVoiceTriggerSink
        get() = wristVoiceBridge

    val watchMediaSessionBridge: WatchMediaSessionBridge by lazy {
        WatchMediaSessionBridge(
            context = applicationContext,
            scope = applicationScope,
            gatekeeper = gatekeeper,
            onCommand = { cmd -> orchestrationBus.dispatch(cmd) },
            onTriggerGemini = { source -> wristVoiceBridge.onWristTriggerActivated(source) },
            onRepeatNavCard = { wristVoiceBridge.triggerRepeatNavCard() }
        )
    }

    val vietnamRouteReplayEngine: VietnamRouteReplayEngine by lazy {
        VietnamRouteReplayEngine(
            scope = applicationScope,
            fusionEngine = dualNavFusionEngine,
            orchestrationBus = orchestrationBus,
            watchDispatcher = watchNotificationDispatcher,
            onSimulatedBtToggle = { connected ->
                gatekeeper.setLabBypassEnabled(connected)
                dualNavFusionEngine.setWatchConnected(connected)
            },
            onSimulateArrivalSleep = {
                gatekeeper.stopRideImmediately(RideStopReason.DESTINATION_ARRIVED)
            }
        )
    }

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            val savedColorMode = userSettingsDataStore.watchMapColorMode.first()
            val savedWatchRot = userSettingsDataStore.watchDisplayRotation.first()
            val savedOrientation = OrientationMode.fromNameOrDefault(
                userSettingsDataStore.orientationModeName.first()
            )
            val savedForceSensor = userSettingsDataStore.forceSensorWhenHudActive.first()
            val savedAutoLockSpeed = userSettingsDataStore.autoLockAboveSpeedKmh.first()
            userSettingsDataStore.configuredSpeedLimitKmh.first()
            userSettingsDataStore.wazeAutoDetectEnabled.first()
            userSettingsDataStore.wazeWhitelistMap.first()

            orchestrationBus.setWatchMapColorMode(savedColorMode)
            orchestrationBus.setWatchDisplayRotation(savedWatchRot)
            orientationController.hydrateSettings(
                mode = savedOrientation,
                forceSensor = savedForceSensor,
                autoLockSpeedKmh = savedAutoLockSpeed
            )
        }

        applicationScope.launch(Dispatchers.IO) {
            runCatching { database.seedDefaultVietnamPlacesIfEmpty() }
        }

        // Keep cachedPinnedWatchMac hot for non-blocking O(1) gatekeeper checks.
        applicationScope.launch {
            userSettingsDataStore.pinnedWatchMacAddress.collect {
                gatekeeper.refreshBluetoothState()
            }
        }

        // Keep font profile and notification whitelist caches hot.
        applicationScope.launch {
            userSettingsDataStore.watchFontProfile.collect { profile ->
                latestFontProfile = profile
            }
        }
        applicationScope.launch {
            userSettingsDataStore.wazeAutoDetectEnabled.collect {}
        }
        applicationScope.launch {
            userSettingsDataStore.wazeWhitelistMap.collect {}
        }
        applicationScope.launch {
            userSettingsDataStore.configuredSpeedLimitKmh.collect {}
        }

        // Sync fusion preferences from DataStore.
        applicationScope.launch {
            userSettingsDataStore.radarSourcePreference.collect { pref ->
                dualNavFusionEngine.setRadarSourcePreference(pref)
            }
        }
        applicationScope.launch {
            userSettingsDataStore.preferWazeWhenBothNavigating.collect { prefer ->
                dualNavFusionEngine.setPreferWazeWhenBothNavigating(prefer)
            }
        }
        applicationScope.launch {
            userSettingsDataStore.manualSpeedoWhenIdle.collect { enabled ->
                dualNavFusionEngine.setManualSpeedoWhenIdle(enabled)
            }
        }

        // Core telemetry & watch output pipeline.
        applicationScope.launch {
            speedometerEngine.telemetry.collect { sample ->
                if (sample != null) {
                    dualNavFusionEngine.onSpeedTelemetry(sample)
                }
            }
        }
        applicationScope.launch {
            dualNavFusionEngine.watchEvents.collect { event ->
                watchOutputEventConsumer.onWatchOutputEvent(event)
            }
        }
        applicationScope.launch {
            watchOutputEventConsumer.latestSnapshot.collect { snap ->
                wristVoiceBridge.latestNavSnapshot = snap
                watchMediaSessionBridge.updateWatchMusicHud(snap)
            }
        }
        applicationScope.launch {
            orchestrationBus.externalMediaState.collect { media ->
                watchMediaSessionBridge.updateExternalMediaState(
                    media = media,
                    latestNav = watchOutputEventConsumer.latestSnapshot.value
                )
            }
        }
        applicationScope.launch {
            wazeModDataApiClient.status.collect { status ->
                dualNavFusionEngine.updateWazeApiStatus(status)
            }
        }

        // Cross-app orchestration bus consumers.
        applicationScope.launch {
            orchestrationBus.commands.collect { cmd ->
                when (cmd) {
                    is OrchestratorCommand.MediaTransport -> {
                        externalMediaSessionBridge.dispatch(cmd.action)
                    }
                    is OrchestratorCommand.PreemptHazardAlert -> {
                        dualNavFusionEngine.onHazardAlert(cmd.hazard)
                    }
                    is OrchestratorCommand.StartNavigation -> {
                        launch {
                            zeroApiRoutingEngine.startZeroApiNavigation(
                                rawDestinationInput = cmd.query,
                                mode = cmd.mode,
                                autoReturnToHudWithPip = userSettingsDataStore.autoPipCoexistence.first(),
                                targetCoordinatesTracker = { lat, lng ->
                                    speedometerEngine.setTargetDestination(lat, lng)
                                }
                            )
                            if (cmd.wakeWazeRadar) {
                                wazeModDataApiClient.connectBestAvailable()
                            }
                        }
                    }
                    is OrchestratorCommand.TriggerWristGemini -> {
                        if (cmd.source == "HUD_MANUAL_MIC_BUTTON") {
                            wristVoiceBridge.onWristTriggerActivated(WristTriggerSource.HUD_MANUAL_MIC_BUTTON)
                        }
                    }
                    is OrchestratorCommand.SwitchCockpitTab -> Unit
                }
            }
        }

        // Reactive Waze Mod headless lease & watch gatekeeper synchronization.
        applicationScope.launch {
            val wazeRuntimeFlow = combine(
                userSettingsDataStore.radarSourcePreference,
                userSettingsDataStore.wazeHeadlessLeaseEnabled,
                userSettingsDataStore.wazeHeadlessMuteEnabled
            ) { pref, leaseEnabled, muteEnabled ->
                Triple(pref, leaseEnabled, muteEnabled)
            }
            val gateFlow = combine(
                gatekeeper.isWatchConnected,
                gatekeeper.isLabBypassEnabled,
                dualNavFusionEngine.uiState.map { it.gmapsOnline }
            ) { watchConnected, labBypass, gmapsOnline ->
                Triple(watchConnected || labBypass, gmapsOnline, watchConnected)
            }
            combine(wazeRuntimeFlow, gateFlow) { wazePrefs: Triple<RadarSourcePreference, Boolean, Boolean>, gateState ->
                Pair(wazePrefs, gateState)
            }.collect { (wazePrefs, gateState) ->
                val (pref, leaseEnabled, muteEnabled) = wazePrefs
                val (watchOrLab, gmapsOnline, _) = gateState
                dualNavFusionEngine.setWatchConnected(watchOrLab)
                wazeModDataApiClient.updateRuntimeConditions(
                    preference = pref,
                    headlessEnabled = leaseEnabled,
                    headlessMute = muteEnabled,
                    gmapsNavigating = gmapsOnline,
                    watchConnectedOrLab = watchOrLab
                )
            }
        }

        gatekeeper.refreshBluetoothState()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value &&
            level >= TRIM_MEMORY_BACKGROUND
        ) {
            wristVoiceBridge.cancelActiveSession()
            watchMediaSessionBridge.deactivateBridge()
        }
    }
}
