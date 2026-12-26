package com.redmiwatch.navcopilot.fusion

import com.redmiwatch.navcopilot.core.model.AverageSpeedZoneInfo
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.FusedUiState
import com.redmiwatch.navcopilot.core.model.FusionMode
import com.redmiwatch.navcopilot.core.model.GeminiWatchCard
import com.redmiwatch.navcopilot.core.model.HapticMilestone
import com.redmiwatch.navcopilot.core.model.HazardAlert
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NavSourceMode
import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.OverspeedPayload
import com.redmiwatch.navcopilot.core.model.RadarSourcePreference
import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import com.redmiwatch.navcopilot.core.model.TripSummaryMetrics
import com.redmiwatch.navcopilot.core.model.WatchEventKind
import com.redmiwatch.navcopilot.core.model.WatchOutputEvent
import com.redmiwatch.navcopilot.core.model.WazeDataApiStatus
import com.redmiwatch.navcopilot.core.model.WazeRadarTelemetrySnapshot
import com.redmiwatch.navcopilot.fusion.throttle.MilestoneThrottleStateMachine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Dual-Nav Arbitrator covering all 3 runtime scenarios (+ 4 parallel branches):
 * 1. GMaps only: nav -> GMAPS_ONLY; idle -> STANDBY (or manual speedo HUD if enabled).
 * 2. Waze Mod only: nav -> WAZE_FULL_NAV; idle -> WAZE_FREE_DRIVE.
 * 3. Parallel GMaps + Waze Mod / WYN:
 *    - GMaps nav + Waze/WYN radar -> PARALLEL_GMAPS_NAV_WAZE_RADAR
 *    - GMaps idle + Waze nav -> WAZE_FULL_NAV
 *    - Both nav -> PARALLEL_BOTH_NAV_GMAPS_PRIMARY (default) or PARALLEL_BOTH_NAV_WAZE_PRIMARY
 *    - Neither nav + Waze/WYN online -> WAZE_FREE_DRIVE
 *
 * Policy: strictly sets ttsScriptVi = null for all navigation/hazard/overspeed/arrival events.
 */
class DualNavFusionEngine(
    private val scope: CoroutineScope,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val onArrivedAutoSleepHook: () -> Unit = {}
) {
    companion object {
        const val SOURCE_STALE_MS = 15_000L
        const val WYN_EXPIRY_MS = 15_000L
        const val HAZARD_COOLDOWN_MS = 45_000L
        const val OVERSPEED_REPEAT_MS = 15_000L
        const val HAZARD_PREEMPT_TTL_MS = 6_000L
        const val GEMINI_PREEMPT_TTL_MS = 8_000L
        const val OVERSPEED_PREEMPT_TTL_MS = 4_500L
        private const val FREE_DRIVE_EMIT_GAP_MS = 3_000L
    }

    private val throttle = MilestoneThrottleStateMachine()
    private val hazardLastFired = ConcurrentHashMap<String, Pair<Long, Int?>>()

    private val _uiState = MutableStateFlow(FusedUiState())
    val uiState: StateFlow<FusedUiState> = _uiState.asStateFlow()

    private val _watchEvents = MutableSharedFlow<WatchOutputEvent>(extraBufferCapacity = 64)
    val watchEvents: SharedFlow<WatchOutputEvent> = _watchEvents.asSharedFlow()

    private var radarPreference: RadarSourcePreference = RadarSourcePreference.AUTO
    private var preferWazeWhenBothNavigating: Boolean = false
    private var manualSpeedoWhenIdle: Boolean = false

    private var latestGmapsFrame: NavigationFrame? = null
    private var latestWazeFrame: NavigationFrame? = null
    private var latestWazeAidlSnapshot: WazeRadarTelemetrySnapshot? = null
    private var latestWynSnapshot: WazeRadarTelemetrySnapshot? = null

    private var lastGmapsSeenMs: Long = 0L
    private var lastWazeSeenMs: Long = 0L
    private var lastWazeAidlSeenMs: Long = 0L
    private var lastWynSeenMs: Long = 0L
    private var lastNotifHazardMs: Long = 0L

    private var lastPhoneSpeedKmh: Int = 0
    private var lastConfiguredLimitKmh: Int = 50
    private var lastRadarLimitKmh: Int? = null
    private var lastNotifWazeLimitKmh: Int? = null
    private var lastSpeedMinKmh: Int? = null
    private var lastCurrentStreet: String = ""
    private var activeAvgZone: AverageSpeedZoneInfo? = null
    private var activeSpeedCamMeters: Int? = null
    private var activeAlerts: List<HazardAlert> = emptyList()

    private var baselineDistanceMeters: Int? = null
    private var isOverspeedLatched: Boolean = false
    private var lastOverspeedBuzzMs: Long = Long.MIN_VALUE / 2
    private var lastFreeDriveEmitMs: Long = Long.MIN_VALUE / 2
    private var activePreemptRestoreJob: Job? = null

    fun setFusionMode(mode: FusionMode) {
        _uiState.value = _uiState.value.copy(fusionMode = mode, updatedAtMs = nowProvider())
        refreshDerivedState()
    }

    fun setRadarSourcePreference(preference: RadarSourcePreference) {
        radarPreference = preference
        _uiState.value = _uiState.value.copy(radarSourcePreference = preference, updatedAtMs = nowProvider())
        refreshDerivedState()
    }

    fun setPreferWazeWhenBothNavigating(prefer: Boolean) {
        preferWazeWhenBothNavigating = prefer
        refreshDerivedState()
    }

    fun setManualSpeedoWhenIdle(enabled: Boolean) {
        manualSpeedoWhenIdle = enabled
        refreshDerivedState()
    }

    fun updateWazeApiStatus(status: WazeDataApiStatus) {
        _uiState.value = _uiState.value.copy(wazeApiStatus = status, updatedAtMs = nowProvider())
    }

    fun setWatchConnected(connected: Boolean) {
        _uiState.value = _uiState.value.copy(isWatchConnected = connected, updatedAtMs = nowProvider())
    }

    /** Returns the active radar speed limit (Waze Mod / WYN / notif fallback) or null if expired. */
    fun activeRadarLimitKmh(): Int? {
        val now = nowProvider()
        val chosen = selectActiveRadarSnapshot(now)
        if (chosen?.speedLimitKmh != null) return chosen.speedLimitKmh
        if ((now - lastNotifHazardMs) <= SOURCE_STALE_MS && lastNotifWazeLimitKmh != null) {
            return lastNotifWazeLimitKmh
        }
        return null
    }

    fun onNavigationFrame(frame: NavigationFrame) {
        val now = nowProvider()
        when (frame.source) {
            NavSource.GOOGLE_MAPS -> {
                latestGmapsFrame = frame
                lastGmapsSeenMs = now
            }
            NavSource.WAZE, NavSource.WAZE_MOD -> {
                latestWazeFrame = frame
                lastWazeSeenMs = now
                frame.speedLimitKmh?.let { lastNotifWazeLimitKmh = it }
            }
            else -> Unit
        }

        val mode = resolveNavSourceMode(now)
        val primarySource = primaryNavSourceFor(mode, frame.source)
        val isPrimary = frame.source == primarySource

        if (isPrimary) {
            val speed = currentEffectiveSpeedKmh(now)
            val decision = throttle.evaluate(frame, speed, now)
            val summary = updateTripSummary(frame, now)
            _uiState.value = _uiState.value.copy(
                sourceMode = mode,
                activeNavSource = frame.source,
                currentNav = frame,
                tripSummary = summary ?: _uiState.value.tripSummary,
                currentStreet = lastCurrentStreet.ifBlank { frame.streetName },
                lastMilestone = decision.milestone,
                gmapsOnline = isFresh(lastGmapsSeenMs, now),
                wazeOnline = isWazeOnline(now),
                wynOnline = isWynOnline(now),
                updatedAtMs = now
            )

            if (!decision.shouldEmitWatchCard) return
            if (activePreemptRestoreJob?.isActive == true && decision.priority != DispatchPriority.PREEMPT_IMMEDIATE) {
                return
            }

            val kind = if (frame.isArrived) WatchEventKind.ARRIVED_SUMMARY else WatchEventKind.TURN_GUIDANCE
            emitWatchEvent(
                WatchOutputEvent(
                    eventId = nextId(),
                    kind = kind,
                    priority = decision.priority,
                    shouldVibrate = decision.shouldVibrate,
                    sourceMode = mode,
                    navFrame = frame,
                    averageSpeedZone = activeAvgZone,
                    speedKmh = speed,
                    speedMinKmh = lastSpeedMinKmh,
                    effectiveLimitKmh = effectiveLimit(now),
                    currentStreet = lastCurrentStreet.ifBlank { frame.streetName },
                    milestone = decision.milestone,
                    ttsScriptVi = null,
                    timestampMs = now
                )
            )
            if (frame.isArrived) onArrivedAutoSleepHook()
        } else {
            refreshDerivedState(now)
        }
    }

    /** Handles snapshots arriving from Waze Mod IWazeModData or WYN AIDL. */
    fun onWazeAidlSnapshot(snapshot: WazeRadarTelemetrySnapshot?) {
        val now = nowProvider()
        if (snapshot == null) {
            latestWazeAidlSnapshot = null
            lastWazeAidlSeenMs = 0L
            latestWynSnapshot = null
            lastWynSeenMs = 0L
            activeAvgZone = null
            lastSpeedMinKmh = null
            lastRadarLimitKmh = null
            activeAlerts = emptyList()
            refreshDerivedState(now)
            return
        }

        if (snapshot.source == NavSource.WYN) {
            latestWynSnapshot = snapshot
            lastWynSeenMs = now
        } else {
            latestWazeAidlSnapshot = snapshot
            lastWazeAidlSeenMs = now
            lastWazeSeenMs = now
            if (snapshot.navigating && snapshot.navigationFrame != null) {
                latestWazeFrame = snapshot.navigationFrame
            } else if (!snapshot.navigating) {
                latestWazeFrame = null
            }
        }

        val activeRadar = selectActiveRadarSnapshot(now)
        if (activeRadar != null) {
            lastRadarLimitKmh = activeRadar.speedLimitKmh
            lastSpeedMinKmh = activeRadar.speedMinKmh
            if (activeRadar.currentStreet.isNotBlank()) lastCurrentStreet = activeRadar.currentStreet
            activeAvgZone = activeRadar.averageSpeedZone
            activeAlerts = activeRadar.alerts
        }

        val mode = resolveNavSourceMode(now)
        _uiState.value = _uiState.value.copy(
            sourceMode = mode,
            wazeDetectedPackage = activeRadar?.sourcePackage ?: snapshot.sourcePackage,
            activeAlerts = activeAlerts,
            averageSpeedZone = activeAvgZone,
            speedMinKmh = lastSpeedMinKmh,
            currentStreet = lastCurrentStreet,
            currentSpeedKmh = currentEffectiveSpeedKmh(now),
            effectiveLimitKmh = effectiveLimit(now),
            gmapsOnline = isFresh(lastGmapsSeenMs, now),
            wazeOnline = isWazeOnline(now),
            wynOnline = isWynOnline(now),
            updatedAtMs = now
        )

        // Dispatch nearest alert through standard hazard cooldown & preempt logic
        activeRadar?.alerts?.firstOrNull()?.let { nearest ->
            onHazardAlert(nearest, fromAidl = true)
        }

        // Handle full turn-by-turn from Waze Mod when Waze is the active primary source
        val navFrame = activeRadar?.navigationFrame
        if (activeRadar?.navigating == true && navFrame != null &&
            (mode == NavSourceMode.WAZE_FULL_NAV || mode == NavSourceMode.PARALLEL_BOTH_NAV_WAZE_PRIMARY)
        ) {
            onNavigationFrame(navFrame)
            return
        }

        // Free-Drive Radar update when neither app is navigating
        if (mode == NavSourceMode.WAZE_FREE_DRIVE &&
            activePreemptRestoreJob?.isActive != true &&
            (now - lastFreeDriveEmitMs) >= FREE_DRIVE_EMIT_GAP_MS
        ) {
            lastFreeDriveEmitMs = now
            emitWatchEvent(
                WatchOutputEvent(
                    eventId = nextId(),
                    kind = WatchEventKind.FREE_DRIVE_UPDATE,
                    priority = DispatchPriority.MILESTONE_NORMAL,
                    shouldVibrate = false,
                    sourceMode = mode,
                    hazardAlert = activeRadar?.alerts?.firstOrNull(),
                    averageSpeedZone = activeAvgZone,
                    speedKmh = currentEffectiveSpeedKmh(now),
                    speedMinKmh = lastSpeedMinKmh,
                    effectiveLimitKmh = effectiveLimit(now),
                    currentStreet = lastCurrentStreet,
                    ttsScriptVi = null,
                    timestampMs = now
                )
            )
        }
    }

    /** Called by WazeModDataApiClient 15s watchdog when WYN stops sending updates. */
    fun onWynExpired() {
        val now = nowProvider()
        latestWynSnapshot = null
        lastWynSeenMs = 0L
        if (selectActiveRadarSnapshot(now) == null) {
            lastRadarLimitKmh = null
            activeAvgZone = null
            lastSpeedMinKmh = null
            activeAlerts = emptyList()
        }
        refreshDerivedState(now)
    }

    fun onHazardAlert(alert: HazardAlert, fromAidl: Boolean = false) {
        val now = nowProvider()
        when (alert.source) {
            NavSource.WYN -> if (!fromAidl) lastWynSeenMs = now
            NavSource.WAZE, NavSource.WAZE_MOD -> {
                if (!fromAidl) {
                    lastWazeSeenMs = now
                    lastNotifHazardMs = now
                    alert.speedLimitKmh?.let { lastNotifWazeLimitKmh = it }
                }
            }
            else -> Unit
        }
        if (!fromAidl && alert.source == NavSource.WYN && radarPreference == RadarSourcePreference.WYN) {
            alert.speedLimitKmh?.let { lastRadarLimitKmh = it }
        }

        if (alert.type in setOf(HazardType.POLICE_TRAP, HazardType.SPEED_CAMERA, HazardType.RED_LIGHT_CAMERA)) {
            activeSpeedCamMeters = alert.distanceMeters
        }

        if (_uiState.value.fusionMode == FusionMode.GMAPS_ONLY && alert.source != NavSource.GOOGLE_MAPS) {
            return
        }

        val prev = hazardLastFired[alert.id]
        val enteredFinalZone = prev != null &&
            (prev.second ?: Int.MAX_VALUE) > 300 &&
            (alert.distanceMeters ?: 999) <= 200
        if (prev != null && !enteredFinalZone && (now - prev.first) < HAZARD_COOLDOWN_MS) {
            return
        }
        hazardLastFired[alert.id] = now to alert.distanceMeters

        val priority = if (alert.isCritical || (alert.distanceMeters ?: 999) <= 300) {
            DispatchPriority.PREEMPT_IMMEDIATE
        } else {
            DispatchPriority.ADVISORY_LOW
        }

        val mode = resolveNavSourceMode(now)
        _uiState.value = _uiState.value.copy(
            sourceMode = mode,
            activeHazard = alert,
            wazeOnline = isWazeOnline(now),
            wynOnline = isWynOnline(now),
            wazeDetectedPackage = alert.sourcePackage,
            effectiveLimitKmh = effectiveLimit(now),
            updatedAtMs = now
        )

        if (priority == DispatchPriority.PREEMPT_IMMEDIATE) {
            schedulePreemptRestore(HAZARD_PREEMPT_TTL_MS)
        }

        emitWatchEvent(
            WatchOutputEvent(
                eventId = nextId(),
                kind = WatchEventKind.HAZARD_PREEMPT,
                priority = priority,
                shouldVibrate = priority == DispatchPriority.PREEMPT_IMMEDIATE,
                preemptTtlMs = if (priority == DispatchPriority.PREEMPT_IMMEDIATE) HAZARD_PREEMPT_TTL_MS else 0L,
                sourceMode = mode,
                navFrame = activePrimaryNavFrame(mode),
                hazardAlert = alert,
                averageSpeedZone = activeAvgZone,
                speedKmh = currentEffectiveSpeedKmh(now),
                speedMinKmh = lastSpeedMinKmh,
                effectiveLimitKmh = effectiveLimit(now),
                currentStreet = lastCurrentStreet.ifBlank { alert.streetOrContext },
                ttsScriptVi = null,
                timestampMs = now
            )
        )
    }

    fun onSpeedLimitFromNotification(limitKmh: Int, source: NavSource) {
        val now = nowProvider()
        if (source == NavSource.WAZE || source == NavSource.WAZE_MOD) {
            lastWazeSeenMs = now
            lastNotifHazardMs = now
            lastNotifWazeLimitKmh = limitKmh
        }
        refreshDerivedState(now)
    }

    fun onGeminiCard(card: GeminiWatchCard) {
        val now = nowProvider()
        val mode = resolveNavSourceMode(now)
        _uiState.value = _uiState.value.copy(
            activeGeminiCard = card,
            latestDestinations = card.destinations.ifEmpty { _uiState.value.latestDestinations },
            updatedAtMs = now
        )
        schedulePreemptRestore(GEMINI_PREEMPT_TTL_MS)
        emitWatchEvent(
            WatchOutputEvent(
                eventId = nextId(),
                kind = WatchEventKind.GEMINI_CARD,
                priority = DispatchPriority.PREEMPT_IMMEDIATE,
                shouldVibrate = true,
                preemptTtlMs = GEMINI_PREEMPT_TTL_MS,
                sourceMode = mode,
                geminiCard = card,
                speedKmh = currentEffectiveSpeedKmh(now),
                effectiveLimitKmh = effectiveLimit(now),
                ttsScriptVi = if (card.pageIndex == 1) card.fullSanitizedText else null,
                timestampMs = now
            )
        )
    }

    fun onSpeedTelemetry(telemetry: SpeedTelemetry) {
        val now = if (telemetry.timestampEpochMs > 0L) telemetry.timestampEpochMs else nowProvider()
        lastPhoneSpeedKmh = telemetry.speedKmh
        lastConfiguredLimitKmh = telemetry.configuredLimitKmh
        telemetry.dynamicLimitKmh?.let { lastRadarLimitKmh = it }

        val speed = currentEffectiveSpeedKmh(now)
        val limit = effectiveLimit(now)
        val delta = speed - limit
        val nearCam = activeSpeedCamMeters != null && activeSpeedCamMeters!! <= 300

        if (delta <= -5) isOverspeedLatched = false

        val isCriticalOverspeed = limit >= 10 && (delta >= 10 || (nearCam && delta >= 5))
        val shouldBuzz = isCriticalOverspeed && (!isOverspeedLatched || (now - lastOverspeedBuzzMs) >= OVERSPEED_REPEAT_MS)
        val mode = resolveNavSourceMode(now)

        _uiState.value = _uiState.value.copy(
            sourceMode = mode,
            currentSpeedKmh = speed,
            effectiveLimitKmh = limit,
            isOverspeeding = limit >= 10 && delta > 0,
            updatedAtMs = now
        )

        if (shouldBuzz) {
            isOverspeedLatched = true
            lastOverspeedBuzzMs = now
            schedulePreemptRestore(OVERSPEED_PREEMPT_TTL_MS)
            emitWatchEvent(
                WatchOutputEvent(
                    eventId = nextId(),
                    kind = WatchEventKind.OVERSPEED_WARNING,
                    priority = DispatchPriority.PREEMPT_IMMEDIATE,
                    shouldVibrate = true,
                    preemptTtlMs = OVERSPEED_PREEMPT_TTL_MS,
                    sourceMode = mode,
                    navFrame = activePrimaryNavFrame(mode),
                    overspeedAlert = OverspeedPayload(speed, limit, delta, activeSpeedCamMeters, true),
                    speedKmh = speed,
                    speedMinKmh = lastSpeedMinKmh,
                    effectiveLimitKmh = limit,
                    currentStreet = lastCurrentStreet,
                    ttsScriptVi = null,
                    timestampMs = now
                )
            )
        } else if (mode == NavSourceMode.STANDBY && manualSpeedoWhenIdle &&
            (now - lastFreeDriveEmitMs) >= FREE_DRIVE_EMIT_GAP_MS
        ) {
            lastFreeDriveEmitMs = now
            emitWatchEvent(
                WatchOutputEvent(
                    eventId = nextId(),
                    kind = WatchEventKind.MANUAL_SPEEDO_UPDATE,
                    priority = DispatchPriority.MILESTONE_NORMAL,
                    shouldVibrate = false,
                    sourceMode = mode,
                    speedKmh = speed,
                    effectiveLimitKmh = limit,
                    currentStreet = lastCurrentStreet,
                    ttsScriptVi = null,
                    timestampMs = now
                )
            )
        }
    }

    fun onNavSessionEnded(source: NavSource) {
        val now = nowProvider()
        when (source) {
            NavSource.GOOGLE_MAPS -> {
                latestGmapsFrame = null
                lastGmapsSeenMs = 0L
            }
            NavSource.WAZE, NavSource.WAZE_MOD -> {
                latestWazeFrame = null
                lastWazeSeenMs = 0L
                activeSpeedCamMeters = null
            }
            else -> return
        }

        val cur = _uiState.value
        val nextMode = resolveNavSourceMode(now)
        if (cur.activeNavSource == source) {
            throttle.reset()
            baselineDistanceMeters = null
            val fallbackNav = activePrimaryNavFrame(nextMode)
            _uiState.value = cur.copy(
                sourceMode = nextMode,
                activeNavSource = fallbackNav?.source,
                currentNav = fallbackNav,
                lastMilestone = HapticMilestone.IDLE,
                gmapsOnline = isFresh(lastGmapsSeenMs, now),
                wazeOnline = isWazeOnline(now),
                wynOnline = isWynOnline(now),
                updatedAtMs = now
            )
            if (fallbackNav == null && nextMode == NavSourceMode.STANDBY) {
                emitWatchEvent(
                    WatchOutputEvent(
                        eventId = nextId(),
                        kind = WatchEventKind.SESSION_CLEARED,
                        priority = DispatchPriority.SILENT_HUD_ONLY,
                        shouldVibrate = false,
                        sourceMode = nextMode,
                        ttsScriptVi = null,
                        timestampMs = now
                    )
                )
            }
        } else {
            refreshDerivedState(now)
        }
    }

    /** Public resolver implementing the 3 core scenarios and 4 parallel sub-branches. */
    fun resolveNavSourceMode(nowMs: Long = nowProvider()): NavSourceMode {
        val gmapsNav = latestGmapsFrame != null && isFresh(lastGmapsSeenMs, nowMs)
        val activeRadar = selectActiveRadarSnapshot(nowMs)
        val wazeAidlNav = activeRadar?.source != NavSource.WYN && activeRadar?.navigating == true && activeRadar.navigationFrame != null
        val wazeNotifNav = latestWazeFrame != null && isFresh(lastWazeSeenMs, nowMs)
        val wazeNav = wazeAidlNav || wazeNotifNav
        val radarOnline = activeRadar != null || (isFresh(lastNotifHazardMs, nowMs))

        return when (_uiState.value.fusionMode) {
            FusionMode.STANDBY_COCKPIT -> NavSourceMode.STANDBY
            FusionMode.GMAPS_ONLY -> if (gmapsNav) NavSourceMode.GMAPS_ONLY else NavSourceMode.STANDBY
            FusionMode.WAZE_ONLY -> when {
                wazeNav -> NavSourceMode.WAZE_FULL_NAV
                radarOnline -> NavSourceMode.WAZE_FREE_DRIVE
                else -> NavSourceMode.STANDBY
            }
            FusionMode.AUTO_FUSION -> when {
                gmapsNav && wazeNav ->
                    if (preferWazeWhenBothNavigating) NavSourceMode.PARALLEL_BOTH_NAV_WAZE_PRIMARY
                    else NavSourceMode.PARALLEL_BOTH_NAV_GMAPS_PRIMARY
                gmapsNav && radarOnline -> NavSourceMode.PARALLEL_GMAPS_NAV_WAZE_RADAR
                gmapsNav -> NavSourceMode.GMAPS_ONLY
                wazeNav -> NavSourceMode.WAZE_FULL_NAV
                radarOnline -> NavSourceMode.WAZE_FREE_DRIVE
                else -> NavSourceMode.STANDBY
            }
        }
    }

    private fun selectActiveRadarSnapshot(nowMs: Long): WazeRadarTelemetrySnapshot? {
        val wazeFresh = latestWazeAidlSnapshot?.takeIf { isFresh(lastWazeAidlSeenMs, nowMs) }
        val wynFresh = latestWynSnapshot?.takeIf { (nowMs - lastWynSeenMs) <= WYN_EXPIRY_MS && lastWynSeenMs > 0L }
        return when (radarPreference) {
            RadarSourcePreference.AUTO -> wazeFresh ?: wynFresh
            RadarSourcePreference.WAZE_MOD -> wazeFresh
            RadarSourcePreference.WYN -> wynFresh
        }
    }

    private fun primaryNavSourceFor(mode: NavSourceMode, incomingSource: NavSource): NavSource? = when (mode) {
        NavSourceMode.GMAPS_ONLY,
        NavSourceMode.PARALLEL_GMAPS_NAV_WAZE_RADAR,
        NavSourceMode.PARALLEL_BOTH_NAV_GMAPS_PRIMARY -> NavSource.GOOGLE_MAPS
        NavSourceMode.WAZE_FULL_NAV,
        NavSourceMode.PARALLEL_BOTH_NAV_WAZE_PRIMARY ->
            if (incomingSource == NavSource.WAZE) NavSource.WAZE else NavSource.WAZE_MOD
        NavSourceMode.WAZE_FREE_DRIVE,
        NavSourceMode.STANDBY -> null
    }

    private fun activePrimaryNavFrame(mode: NavSourceMode): NavigationFrame? = when (mode) {
        NavSourceMode.GMAPS_ONLY,
        NavSourceMode.PARALLEL_GMAPS_NAV_WAZE_RADAR,
        NavSourceMode.PARALLEL_BOTH_NAV_GMAPS_PRIMARY -> latestGmapsFrame
        NavSourceMode.WAZE_FULL_NAV,
        NavSourceMode.PARALLEL_BOTH_NAV_WAZE_PRIMARY -> latestWazeAidlSnapshot?.navigationFrame ?: latestWazeFrame
        else -> null
    }

    private fun currentEffectiveSpeedKmh(nowMs: Long): Int {
        val activeRadar = selectActiveRadarSnapshot(nowMs)
        return activeRadar?.speedKmh ?: lastPhoneSpeedKmh
    }

    private fun effectiveLimit(nowMs: Long): Int {
        val activeRadar = selectActiveRadarSnapshot(nowMs)
        return activeRadar?.speedLimitKmh
            ?: lastNotifWazeLimitKmh.takeIf { isFresh(lastNotifHazardMs, nowMs) }
            ?: lastConfiguredLimitKmh
    }

    private fun isFresh(seenMs: Long, nowMs: Long): Boolean =
        seenMs > 0L && (nowMs - seenMs) <= SOURCE_STALE_MS

    private fun isWazeOnline(nowMs: Long): Boolean =
        isFresh(lastWazeAidlSeenMs, nowMs) || isFresh(lastWazeSeenMs, nowMs)

    private fun isWynOnline(nowMs: Long): Boolean =
        lastWynSeenMs > 0L && (nowMs - lastWynSeenMs) <= WYN_EXPIRY_MS

    private fun refreshDerivedState(now: Long = nowProvider()) {
        val mode = resolveNavSourceMode(now)
        _uiState.value = _uiState.value.copy(
            sourceMode = mode,
            activeNavSource = activePrimaryNavFrame(mode)?.source,
            currentNav = activePrimaryNavFrame(mode),
            activeAlerts = activeAlerts,
            averageSpeedZone = activeAvgZone,
            speedMinKmh = lastSpeedMinKmh,
            currentSpeedKmh = currentEffectiveSpeedKmh(now),
            effectiveLimitKmh = effectiveLimit(now),
            gmapsOnline = isFresh(lastGmapsSeenMs, now),
            wazeOnline = isWazeOnline(now),
            wynOnline = isWynOnline(now),
            updatedAtMs = now
        )
    }

    private fun schedulePreemptRestore(ttlMs: Long) {
        activePreemptRestoreJob?.cancel()
        activePreemptRestoreJob = scope.launch {
            delay(ttlMs)
            val now = nowProvider()
            val mode = resolveNavSourceMode(now)
            val nav = activePrimaryNavFrame(mode) ?: return@launch
            emitWatchEvent(
                WatchOutputEvent(
                    eventId = nextId(),
                    kind = WatchEventKind.TURN_GUIDANCE,
                    priority = DispatchPriority.MILESTONE_NORMAL,
                    shouldVibrate = false,
                    isSilentRestore = true,
                    sourceMode = mode,
                    navFrame = nav,
                    averageSpeedZone = activeAvgZone,
                    speedKmh = currentEffectiveSpeedKmh(now),
                    speedMinKmh = lastSpeedMinKmh,
                    effectiveLimitKmh = effectiveLimit(now),
                    currentStreet = lastCurrentStreet.ifBlank { nav.streetName },
                    milestone = throttle.currentMilestone,
                    ttsScriptVi = null,
                    timestampMs = now
                )
            )
        }
    }

    private fun updateTripSummary(frame: NavigationFrame, nowMs: Long): TripSummaryMetrics? {
        val remMin = frame.remainingMinutes
        val remDist = frame.remainingDistanceMeters
        val eta = frame.etaClockText
        if (remMin == null && remDist == null && eta == null) return null

        if (frame.isRerouting) {
            baselineDistanceMeters = remDist
        } else if (remDist != null) {
            val prev = baselineDistanceMeters
            baselineDistanceMeters = when {
                prev == null -> remDist
                remDist > prev * 1.2f && (remDist - prev) > 1000 -> remDist
                else -> max(prev, remDist)
            }
        }
        val progress = if (baselineDistanceMeters != null && remDist != null && baselineDistanceMeters!! > 0) {
            (1f - remDist.toFloat() / baselineDistanceMeters!!.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val minLabel = when {
            remMin == null -> "-- ph"
            remMin >= 60 -> {
                val h = remMin / 60
                val m = remMin % 60
                if (m == 0) "${h}g" else "${h}g ${m}p"
            }
            else -> "$remMin ph"
        }
        val distLabel = when {
            remDist == null -> "-- km"
            remDist >= 10_000 -> "${(remDist / 1000f).roundToInt()} km"
            remDist >= 1_000 -> String.format(Locale("vi", "VN"), "%.1f km", remDist / 1000f)
            else -> "$remDist m"
        }
        return TripSummaryMetrics(
            remainingMinutes = remMin,
            remainingMinutesLabel = minLabel,
            remainingDistanceMeters = remDist,
            remainingDistanceLabel = distLabel,
            etaClockText = eta ?: "--:--",
            baselineDistanceMeters = baselineDistanceMeters,
            progressRatio = progress,
            updatedAtMs = nowMs
        )
    }

    private fun emitWatchEvent(event: WatchOutputEvent) {
        _watchEvents.tryEmit(event)
    }

    private fun nextId(): String = UUID.randomUUID().toString().take(8)
}
