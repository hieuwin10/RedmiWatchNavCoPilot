package com.redmiwatch.navcopilot.lab.simulator

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.GeminiOrigin
import com.redmiwatch.navcopilot.core.model.GeminiWatchCard
import com.redmiwatch.navcopilot.core.model.HazardAlert
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.core.model.WazeRadarTelemetrySnapshot
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBus
import com.redmiwatch.navcopilot.fusion.DualNavFusionEngine
import com.redmiwatch.navcopilot.lab.model.LabLogEntry
import com.redmiwatch.navcopilot.lab.model.LabLogTag
import com.redmiwatch.navcopilot.lab.model.LabReplayUiState
import com.redmiwatch.navcopilot.lab.model.LabScenario
import com.redmiwatch.navcopilot.lab.model.LabScenarioEvent
import com.redmiwatch.navcopilot.watchrender.layer1.GlyphCalibrationSuite
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Drives the real DualNavFusionEngine, CrossAppOrchestrationBus, and MiFitnessNotificationDispatcher
 * from built-in Vietnam route scenarios and 1-tap desk injectors.
 */
class VietnamRouteReplayEngine(
    private val scope: CoroutineScope,
    private val fusionEngine: DualNavFusionEngine,
    private val orchestrationBus: CrossAppOrchestrationBus,
    private val watchDispatcher: MiFitnessNotificationDispatcher,
    private val onSimulatedBtToggle: (Boolean) -> Unit = {},
    private val onSimulateArrivalSleep: () -> Unit = {},
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        private const val MAX_LOG_ENTRIES = 120
    }

    private val _state = MutableStateFlow(
        LabReplayUiState(
            selectedScenarioId = BuiltInLabScenarios.all.first().id,
            totalSteps = BuiltInLabScenarios.all.first().events.size
        )
    )
    val state: StateFlow<LabReplayUiState> = _state.asStateFlow()

    private var replayJob: Job? = null

    fun selectScenario(scenarioId: String) {
        stopPlayback()
        val scenario = BuiltInLabScenarios.byId(scenarioId)
        _state.value = _state.value.copy(
            selectedScenarioId = scenario.id,
            isPlaying = false,
            currentStepIndex = 0,
            totalSteps = scenario.events.size,
            lastEventLabel = "Đã chọn: ${scenario.titleVi}"
        )
        appendLog(LabLogTag.BUS, "Scenario selected: ${scenario.id} (${scenario.events.size} steps)")
    }

    fun setSpeedMultiplier(multiplier: Int) {
        val clamped = multiplier.coerceIn(1, 5)
        _state.value = _state.value.copy(speedMultiplier = clamped)
    }

    fun setLogFilter(tag: LabLogTag?) {
        _state.value = _state.value.copy(logFilterTag = tag)
    }

    fun clearLogs() {
        _state.value = _state.value.copy(logs = emptyList())
    }

    fun play() {
        val scenario = BuiltInLabScenarios.byId(_state.value.selectedScenarioId)
        if (_state.value.isPlaying) return
        val startIdx = if (_state.value.currentStepIndex >= scenario.events.size) 0 else _state.value.currentStepIndex
        _state.value = _state.value.copy(isPlaying = true, currentStepIndex = startIdx)

        replayJob = scope.launch {
            var prevOffset = if (startIdx == 0) 0L else scenario.events[startIdx - 1].offsetMs
            for (i in startIdx until scenario.events.size) {
                val ev = scenario.events[i]
                val waitMs = ((ev.offsetMs - prevOffset).coerceAtLeast(0L) / _state.value.speedMultiplier)
                if (waitMs > 0L) delay(waitMs)
                applyEvent(scenario, ev, i + 1)
                prevOffset = ev.offsetMs
            }
            _state.value = _state.value.copy(isPlaying = false, lastEventLabel = "Hoàn tất kịch bản ${scenario.id}")
        }
    }

    fun pause() {
        stopPlayback()
        _state.value = _state.value.copy(isPlaying = false, lastEventLabel = "Đã tạm dừng")
    }

    fun stepNext() {
        stopPlayback()
        val scenario = BuiltInLabScenarios.byId(_state.value.selectedScenarioId)
        val idx = _state.value.currentStepIndex
        if (idx >= scenario.events.size) {
            reset()
            return
        }
        applyEvent(scenario, scenario.events[idx], idx + 1)
    }

    fun reset() {
        stopPlayback()
        val scenario = BuiltInLabScenarios.byId(_state.value.selectedScenarioId)
        _state.value = _state.value.copy(
            isPlaying = false,
            currentStepIndex = 0,
            totalSteps = scenario.events.size,
            lastEventLabel = "Đã reset ${scenario.id}"
        )
        fusionEngine.onNavSessionEnded(NavSource.GOOGLE_MAPS)
        appendLog(LabLogTag.THROTTLE, "Reset scenario ${scenario.id}")
    }

    fun injectEvent(event: LabScenarioEvent) {
        val scenario = BuiltInLabScenarios.byId(_state.value.selectedScenarioId)
        applyEvent(scenario, event, _state.value.currentStepIndex)
    }

    suspend fun fireGlyphCalibrationCard(stepIndex: Int): RenderedWatchTextCard {
        val card = GlyphCalibrationSuite.buildCard(stepIndex)
        val ok = watchDispatcher.dispatchToWatch(card, shouldVibrate = true, isSilentRestore = false)
        appendLog(
            LabLogTag.WATCH,
            "Glyph card #$stepIndex/5 dispatched=${ok} (${watchDispatcher.lastDispatchLatencyMs.value}ms)"
        )
        return card
    }

    suspend fun fireQuickTestCard(title: String = "↱ 487m • Rẽ phải", street: String = "Võ Văn Kiệt"): Boolean {
        val card = RenderedWatchTextCard(
            title = title,
            bodyLines = listOf(
                "🛣️ [GM+WZ] $street",
                "🟥📸 CAM 50 • 300m",
                "⬛🟥🟦🟦➡️",
                "⬛🟨🟦⬛⬛",
                "⬛⬛🔵⬛⬛",
                "⭕50 🔵29km/h",
                "🟢32ph │ 15km │ 16:22"
            ),
            scenario = WatchCardScenario.STANDARD_MANEUVER,
            priority = DispatchPriority.PREEMPT_IMMEDIATE
        )
        val ok = watchDispatcher.dispatchToWatch(card, shouldVibrate = true, isSilentRestore = false)
        appendLog(LabLogTag.WATCH, "Fire Chroma test card ok=$ok latency=${watchDispatcher.lastDispatchLatencyMs.value}ms")
        return ok
    }

    private fun stopPlayback() {
        replayJob?.cancel()
        replayJob = null
    }

    private fun applyEvent(scenario: LabScenario, event: LabScenarioEvent, newStepIndex: Int) {
        val now = nowProvider()
        when (event) {
            is LabScenarioEvent.NavUpdate -> {
                fusionEngine.onSpeedTelemetry(
                    SpeedTelemetry(
                        speedKmh = event.speedKmh,
                        rawSpeedMps = event.speedKmh / 3.6f,
                        configuredLimitKmh = scenario.configuredLimitKmh,
                        isOverspeed = event.speedKmh > scenario.configuredLimitKmh,
                        horizontalAccuracyMeters = 3.0f,
                        timestampEpochMs = now
                    )
                )
                fusionEngine.onNavigationFrame(
                    NavigationFrame(
                        source = event.source,
                        sourcePackage = "com.google.android.apps.maps",
                        maneuver = event.maneuver,
                        maneuverConfidence = 0.99f,
                        distanceMeters = event.distanceMeters,
                        distanceDisplay = "${event.distanceMeters} m",
                        streetName = event.streetName,
                        instructionText = event.labelVi,
                        etaClockText = event.etaClock,
                        remainingMinutes = event.remainingMinutes,
                        remainingDistanceMeters = (event.remainingDistanceKm * 1000f).roundToInt(),
                        timestampMs = now
                    )
                )
                appendLog(LabLogTag.THROTTLE, "Nav ${event.maneuver.name} ${event.distanceMeters}m • ${event.speedKmh}km/h")
            }
            is LabScenarioEvent.HazardInject -> {
                val alert = HazardAlert(
                    id = "${event.hazardType.name}|${event.roadLabel.lowercase()}",
                    source = NavSource.WAZE_MOD,
                    sourcePackage = event.sourcePkg,
                    type = event.hazardType,
                    distanceMeters = event.distanceMeters,
                    streetOrContext = event.roadLabel,
                    rawText = event.labelVi,
                    speedLimitKmh = event.speedLimitKmh,
                    emoji = when (event.hazardType) {
                        HazardType.POLICE_TRAP -> "🚓"
                        HazardType.RED_LIGHT_CAMERA, HazardType.SPEED_CAMERA -> "📸"
                        else -> "⚠️"
                    },
                    shortTitleVi = when (event.hazardType) {
                        HazardType.POLICE_TRAP -> "CẢNH SÁT"
                        HazardType.RED_LIGHT_CAMERA -> "PHẠT NGUỘI"
                        HazardType.SPEED_CAMERA -> "CAM TỐC ĐỘ"
                        else -> "CẢNH BÁO"
                    },
                    isCritical = true,
                    timestampMs = now
                )
                fusionEngine.onHazardAlert(alert)
                orchestrationBus.dispatch(OrchestratorCommand.PreemptHazardAlert(alert))
                appendLog(LabLogTag.WAZE_API, "Preempt ${event.hazardType.name} ${event.distanceMeters}m")
            }
            is LabScenarioEvent.WazeAidlInject -> {
                val alerts = if (event.hazardType != null && event.hazardDistanceM != null) {
                    listOf(
                        HazardAlert(
                            id = "${event.source.name}_${event.hazardType.name}_${event.currentStreet}",
                            source = event.source,
                            sourcePackage = event.sourcePackage,
                            type = event.hazardType,
                            distanceMeters = event.hazardDistanceM,
                            streetOrContext = event.currentStreet,
                            rawText = event.labelVi,
                            speedLimitKmh = event.speedLimitKmh,
                            emoji = if (event.hazardType == HazardType.POLICE_TRAP) "🚓" else "📸",
                            shortTitleVi = if (event.hazardType == HazardType.POLICE_TRAP) "CẢNH SÁT" else "CAM TỐC ĐỘ",
                            isCritical = true,
                            timestampMs = now
                        )
                    )
                } else emptyList()
                val snap = WazeRadarTelemetrySnapshot(
                    source = event.source,
                    sourcePackage = event.sourcePackage,
                    timestampMs = now,
                    navigating = event.navigating,
                    speedKmh = event.speedKmh,
                    speedLimitKmh = event.speedLimitKmh,
                    speedMinKmh = event.speedMinKmh,
                    overspeed = event.speedLimitKmh != null && event.speedKmh > event.speedLimitKmh,
                    currentStreet = event.currentStreet,
                    averageSpeedZone = event.avgZone,
                    alerts = alerts
                )
                fusionEngine.onWazeAidlSnapshot(snap)
                appendLog(LabLogTag.WAZE_API, "AIDL ${event.source.name} nav=${event.navigating} ${event.speedKmh}/${event.speedLimitKmh ?: "-"} km/h")
            }
            is LabScenarioEvent.WynExpire -> {
                fusionEngine.onWynExpired()
                appendLog(LabLogTag.WAZE_API, "WYN expired (>15s) -> fallback to phone GPS")
            }
            is LabScenarioEvent.MediaUpdate -> {
                orchestrationBus.publishExternalMedia(event.mediaState)
                appendLog(LabLogTag.MEDIA, "${event.mediaState.appLabel}: ${event.mediaState.title}")
            }
            is LabScenarioEvent.GeminiCrossAppCommand -> {
                fusionEngine.onGeminiCard(
                    GeminiWatchCard(
                        sessionId = "lab_gem",
                        pageIndex = 1,
                        totalPages = 1,
                        headerTitle = "GEMINI (1/1)",
                        bodyLines = listOf(event.answerShort),
                        fullSanitizedText = event.answerShort,
                        sourceOrigin = GeminiOrigin.ASSIST_VOICE_BRIDGE,
                        timestampMs = now
                    )
                )
                event.navQuery?.let { query ->
                    orchestrationBus.dispatch(OrchestratorCommand.StartNavigation(query, event.mode, event.wakeWazeRadar))
                }
                appendLog(LabLogTag.BUS, "Gemini command: ${event.question}")
            }
            is LabScenarioEvent.SwitchTab -> {
                orchestrationBus.dispatch(OrchestratorCommand.SwitchCockpitTab(event.tab))
                appendLog(LabLogTag.BUS, "SwitchTab -> ${event.tab.name}")
            }
            is LabScenarioEvent.BtStateChange -> {
                onSimulatedBtToggle(event.connected)
                appendLog(LabLogTag.BT_GATE, "BT Watch connected=${event.connected}")
            }
            is LabScenarioEvent.ArriveDestination -> {
                fusionEngine.onNavigationFrame(
                    NavigationFrame(
                        source = NavSource.GOOGLE_MAPS,
                        sourcePackage = "com.google.android.apps.maps",
                        maneuver = ManeuverType.DESTINATION_ARRIVED,
                        maneuverConfidence = 1f,
                        distanceMeters = 0,
                        distanceDisplay = "0 m",
                        streetName = "Đích đến",
                        instructionText = "Bạn đã đến đích",
                        etaClockText = "--:--",
                        remainingMinutes = 0,
                        remainingDistanceMeters = 0,
                        isArrived = true,
                        timestampMs = now
                    )
                )
                onSimulateArrivalSleep()
                appendLog(LabLogTag.BT_GATE, "DESTINATION_ARRIVED -> auto-sleep 5s")
            }
        }
        _state.value = _state.value.copy(
            currentStepIndex = newStepIndex,
            lastEventLabel = event.labelVi
        )
    }

    private fun appendLog(tag: LabLogTag, message: String) {
        val next = (listOf(LabLogEntry(nowProvider(), tag, message)) + _state.value.logs).take(MAX_LOG_ENTRIES)
        _state.value = _state.value.copy(logs = next)
    }
}
