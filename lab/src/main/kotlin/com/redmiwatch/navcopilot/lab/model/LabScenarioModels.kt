package com.redmiwatch.navcopilot.lab.model

import androidx.compose.runtime.Immutable
import com.redmiwatch.navcopilot.core.model.AverageSpeedZoneInfo
import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode

enum class LabLogTag {
    BUS,
    BT_GATE,
    THROTTLE,
    WATCH,
    WAZE_API,
    MEDIA
}

@Immutable
data class LabLogEntry(
    val timestampMs: Long,
    val tag: LabLogTag,
    val message: String
)

@Immutable
data class LabScenario(
    val id: String,
    val titleVi: String,
    val descriptionVi: String,
    val configuredLimitKmh: Int = 50,
    val defaultMapColorMode: WatchMapColorMode = WatchMapColorMode.CHROMATIC_EMOJI_GNAVI,
    val events: List<LabScenarioEvent>
)

sealed interface LabScenarioEvent {
    val offsetMs: Long
    val labelVi: String

    data class NavUpdate(
        override val offsetMs: Long,
        override val labelVi: String,
        val source: NavSource = NavSource.GOOGLE_MAPS,
        val maneuver: ManeuverType,
        val distanceMeters: Int,
        val startDistanceMeters: Int,
        val streetName: String,
        val speedKmh: Int,
        val remainingMinutes: Int,
        val remainingDistanceKm: Float,
        val etaClock: String,
        val progressRatio: Float
    ) : LabScenarioEvent

    data class HazardInject(
        override val offsetMs: Long,
        override val labelVi: String,
        val hazardType: HazardType,
        val distanceMeters: Int,
        val roadLabel: String,
        val speedLimitKmh: Int? = 50,
        val sourcePkg: String = "com.chisadin.wazemod"
    ) : LabScenarioEvent

    data class WazeAidlInject(
        override val offsetMs: Long,
        override val labelVi: String,
        val source: NavSource = NavSource.WAZE_MOD,
        val sourcePackage: String = "com.chisadin.wazemod",
        val navigating: Boolean,
        val speedKmh: Int,
        val speedLimitKmh: Int?,
        val speedMinKmh: Int? = null,
        val currentStreet: String,
        val avgZone: AverageSpeedZoneInfo? = null,
        val hazardType: HazardType? = null,
        val hazardDistanceM: Int? = null
    ) : LabScenarioEvent

    data class WynExpire(
        override val offsetMs: Long,
        override val labelVi: String
    ) : LabScenarioEvent

    data class MediaUpdate(
        override val offsetMs: Long,
        override val labelVi: String,
        val mediaState: ExternalMediaState
    ) : LabScenarioEvent

    data class GeminiCrossAppCommand(
        override val offsetMs: Long,
        override val labelVi: String,
        val question: String,
        val answerShort: String,
        val navQuery: String? = null,
        val mode: TravelMode = TravelMode.TWO_WHEELER,
        val wakeWazeRadar: Boolean = true
    ) : LabScenarioEvent

    data class SwitchTab(
        override val offsetMs: Long,
        override val labelVi: String,
        val tab: CockpitViewTab
    ) : LabScenarioEvent

    data class BtStateChange(
        override val offsetMs: Long,
        override val labelVi: String,
        val connected: Boolean
    ) : LabScenarioEvent

    data class ArriveDestination(
        override val offsetMs: Long,
        override val labelVi: String
    ) : LabScenarioEvent
}

@Immutable
data class LabReplayUiState(
    val selectedScenarioId: String = "sg_gnavi_vovankiet",
    val isPlaying: Boolean = false,
    val speedMultiplier: Int = 3,
    val currentStepIndex: Int = 0,
    val totalSteps: Int = 0,
    val lastEventLabel: String = "Sẵn sàng chạy giả lập USB",
    val logs: List<LabLogEntry> = emptyList(),
    val logFilterTag: LabLogTag? = null
)
