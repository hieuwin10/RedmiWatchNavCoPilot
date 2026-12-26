package com.redmiwatch.navcopilot.core.orchestrator

import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

interface CrossAppOrchestrationBus {
    val commands: SharedFlow<OrchestratorCommand>
    val activeCockpitTab: StateFlow<CockpitViewTab>
    val externalMediaState: StateFlow<ExternalMediaState?>
    val watchMapColorMode: StateFlow<WatchMapColorMode>
    val watchDisplayRotation: StateFlow<WatchDisplayRotation>

    fun dispatch(command: OrchestratorCommand)
    fun publishExternalMedia(state: ExternalMediaState?)
    fun setWatchMapColorMode(mode: WatchMapColorMode)
    fun setWatchDisplayRotation(rotation: WatchDisplayRotation)
}

class CrossAppOrchestrationBusImpl : CrossAppOrchestrationBus {
    private val _commands = MutableSharedFlow<OrchestratorCommand>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val commands: SharedFlow<OrchestratorCommand> = _commands.asSharedFlow()

    private val _activeCockpitTab = MutableStateFlow(CockpitViewTab.MAP_GNAVI_WAZE)
    override val activeCockpitTab: StateFlow<CockpitViewTab> = _activeCockpitTab.asStateFlow()

    private val _externalMediaState = MutableStateFlow<ExternalMediaState?>(null)
    override val externalMediaState: StateFlow<ExternalMediaState?> = _externalMediaState.asStateFlow()

    private val _watchMapColorMode = MutableStateFlow(WatchMapColorMode.FULL_COLOR_RASTER_410X502)
    override val watchMapColorMode: StateFlow<WatchMapColorMode> = _watchMapColorMode.asStateFlow()

    private val _watchDisplayRotation = MutableStateFlow(WatchDisplayRotation.DEG_0)
    override val watchDisplayRotation: StateFlow<WatchDisplayRotation> = _watchDisplayRotation.asStateFlow()

    override fun dispatch(command: OrchestratorCommand) {
        if (command is OrchestratorCommand.SwitchCockpitTab) {
            _activeCockpitTab.value = command.tab
        }
        _commands.tryEmit(command)
    }

    override fun publishExternalMedia(state: ExternalMediaState?) {
        _externalMediaState.value = state
    }

    override fun setWatchMapColorMode(mode: WatchMapColorMode) {
        _watchMapColorMode.value = mode
    }

    override fun setWatchDisplayRotation(rotation: WatchDisplayRotation) {
        _watchDisplayRotation.value = rotation
    }
}
