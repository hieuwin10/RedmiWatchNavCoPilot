package com.redmiwatch.navcopilot.watchrender.consumer

import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.GeminiWatchCardPayload
import com.redmiwatch.navcopilot.core.model.LaneSlot
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchEventKind
import com.redmiwatch.navcopilot.core.model.WatchFontProfile
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.core.model.WatchOutputEvent
import com.redmiwatch.navcopilot.core.model.WazeHazardBanner
import com.redmiwatch.navcopilot.watchrender.layer1.ChromaticGnaviNotificationRenderer
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Consumes WatchOutputEvent from DualNavFusionEngine, renders Layer 1 tactical cards,
 * dispatches them via MiFitnessNotificationDispatcher, and exposes live state for Watch Twin Preview.
 * Policy: NEVER speaks navigation/traffic TTS (only watch HUD + haptics).
 */
class WatchOutputEventConsumer(
    private val gatekeeper: WatchConnectionGatekeeper,
    private val renderer: ChromaticGnaviNotificationRenderer,
    private val dispatcher: MiFitnessNotificationDispatcher,
    private val colorModeProvider: () -> WatchMapColorMode = { WatchMapColorMode.CHROMATIC_EMOJI_GNAVI },
    private val watchRotationProvider: () -> WatchDisplayRotation = { WatchDisplayRotation.DEG_0 },
    private val fontProfileProvider: () -> WatchFontProfile = { WatchFontProfile() }
) {
    private val _latestSnapshot = MutableStateFlow<TacticalNavSnapshot?>(null)
    val latestSnapshot: StateFlow<TacticalNavSnapshot?> = _latestSnapshot.asStateFlow()

    private val _latestRenderedCard = MutableStateFlow<RenderedWatchTextCard?>(null)
    val latestRenderedCard: StateFlow<RenderedWatchTextCard?> = _latestRenderedCard.asStateFlow()

    fun mapToSnapshot(event: WatchOutputEvent): TacticalNavSnapshot {
        val nav = event.navFrame
        val maneuver = nav?.maneuver ?: ManeuverType.STRAIGHT
        val scenario = when (event.kind) {
            WatchEventKind.HAZARD_PREEMPT -> WatchCardScenario.WAZE_HAZARD_PREEMPT
            WatchEventKind.OVERSPEED_WARNING -> WatchCardScenario.OVERSPEED_WARNING
            WatchEventKind.FREE_DRIVE_UPDATE -> WatchCardScenario.FREE_DRIVE_RADAR
            WatchEventKind.MANUAL_SPEEDO_UPDATE -> WatchCardScenario.MANUAL_SPEEDO
            WatchEventKind.GEMINI_CARD -> WatchCardScenario.GEMINI_ANSWER
            WatchEventKind.ARRIVED_SUMMARY -> WatchCardScenario.ARRIVAL
            WatchEventKind.TURN_GUIDANCE, WatchEventKind.SESSION_CLEARED -> when (maneuver) {
                ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
                ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
                ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> WatchCardScenario.ROUNDABOUT
                ManeuverType.FORK_LEFT, ManeuverType.FORK_RIGHT,
                ManeuverType.RAMP_LEFT, ManeuverType.RAMP_RIGHT,
                ManeuverType.MERGE_LEFT, ManeuverType.MERGE_RIGHT -> WatchCardScenario.HIGHWAY_FORK
                ManeuverType.DESTINATION_ARRIVED -> WatchCardScenario.ARRIVAL
                else -> WatchCardScenario.STANDARD_MANEUVER
            }
        }

        val mappedLanes = nav?.laneGuidance?.map { hint ->
            LaneSlot(
                direction = hint.allowedDirections.firstOrNull() ?: ManeuverType.STRAIGHT,
                isRecommended = hint.isRecommended
            )
        }.orEmpty()

        val mappedHazard = event.hazardAlert?.let { hz ->
            WazeHazardBanner(
                type = hz.type,
                titleVi = hz.shortTitleVi,
                distanceMeters = hz.distanceMeters ?: 0,
                speedLimitKmh = hz.speedLimitKmh
            )
        }

        val mappedGemini = event.geminiCard?.let { gc ->
            val firstPoi = gc.destinations.firstOrNull()
            GeminiWatchCardPayload(
                sessionId = gc.sessionId,
                pageIndex = gc.pageIndex,
                totalPages = gc.totalPages,
                promptSummary = gc.headerTitle,
                cleanAnswerText = gc.bodyLines.joinToString(" "),
                extractedPoiName = firstPoi?.displayName,
                extractedPoiDistance = firstPoi?.fullAddress,
                spokenReplyVi = gc.fullSanitizedText
            )
        }

        val effectiveLimit = event.overspeedAlert?.limitKmh
            ?: event.hazardAlert?.speedLimitKmh
            ?: nav?.speedLimitKmh
            ?: event.effectiveLimitKmh.takeIf { it > 0 }

        val remMinLabel = nav?.remainingMinutes?.let { "$it ph" } ?: "-- ph"
        val remDistLabel = nav?.remainingDistanceMeters?.let { m ->
            if (m >= 1000) String.format(Locale.US, "%.1f km", m / 1000f).replace(".0 km", " km")
            else "$m m"
        } ?: "-- km"

        val clockText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(event.timestampMs))
        val street = nav?.streetName?.takeIf { it.isNotBlank() }
            ?: event.currentStreet.takeIf { it.isNotBlank() }
            ?: event.hazardAlert?.streetOrContext.orEmpty()

        return TacticalNavSnapshot(
            timestampMs = event.timestampMs,
            scenario = scenario,
            priority = event.priority,
            shouldVibrate = event.shouldVibrate,
            isSilentRestore = event.isSilentRestore,
            sourceMode = event.sourceMode,
            watchDisplayRotation = watchRotationProvider(),
            maneuver = maneuver,
            distanceToTurnMeters = nav?.distanceMeters ?: 0,
            primaryStreetName = street,
            lanes = mappedLanes,
            currentSpeedKmh = event.overspeedAlert?.currentKmh ?: event.speedKmh,
            speedLimitKmh = effectiveLimit,
            speedMinKmh = event.speedMinKmh,
            etaText = nav?.etaClockText ?: "--:--",
            remainingMinutesLabel = remMinLabel,
            remainingDistanceLabel = remDistLabel,
            gpsTimeText = clockText,
            colorMode = colorModeProvider(),
            wazeHazard = mappedHazard,
            averageSpeedZone = event.averageSpeedZone,
            geminiCard = mappedGemini
        )
    }

    suspend fun onWatchOutputEvent(event: WatchOutputEvent) {
        if (event.kind == WatchEventKind.SESSION_CLEARED) {
            dispatcher.clearAllWatchCards()
            _latestSnapshot.value = null
            _latestRenderedCard.value = null
            return
        }

        val snapshot = mapToSnapshot(event)
        val rendered = renderer.render(snapshot, fontProfileProvider())
        _latestSnapshot.value = snapshot
        _latestRenderedCard.value = rendered

        if (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value) return
        if (event.priority == DispatchPriority.SILENT_HUD_ONLY) return

        // Silent restore clears preempt cards without re-vibrating the watch.
        dispatcher.dispatchToWatch(
            card = rendered,
            shouldVibrate = event.shouldVibrate,
            isSilentRestore = event.isSilentRestore
        )
        // Intentionally NO traffic/navigation TTS here (reserved exclusively for Wrist Gemini in M5).
    }

    /** Directly renders & updates Watch Twin Preview without pushing to Mi Fitness. */
    fun previewSnapshot(snapshot: TacticalNavSnapshot): RenderedWatchTextCard {
        val rendered = renderer.render(snapshot, fontProfileProvider())
        _latestSnapshot.value = snapshot
        _latestRenderedCard.value = rendered
        return rendered
    }
}
