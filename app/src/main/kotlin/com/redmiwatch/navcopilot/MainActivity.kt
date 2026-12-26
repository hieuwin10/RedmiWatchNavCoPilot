package com.redmiwatch.navcopilot

import android.content.Context
import android.content.res.Configuration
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.redmiwatch.navcopilot.bridge.listener.NotificationListenerRebindWatchdog
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.model.GatekeeperState
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.hud.cockpit.M1CoolwalkCockpitScreen
import com.redmiwatch.navcopilot.hud.theme.GnaviCoolwalkTheme
import com.redmiwatch.navcopilot.service.CoPilotOrchestratorService
import com.redmiwatch.navcopilot.service.ForegroundServiceTypeResolver
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val app: NavCoPilotApplication
        get() = application as NavCoPilotApplication

    private var displayManager: DisplayManager? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        displayManager = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
        app.orientationController.applyTo(this)
        NotificationListenerRebindWatchdog.ensureBoundIfPermitted(this)

        setContent {
            val scope = rememberCoroutineScope()
            val activeTab by app.orchestrationBus.activeCockpitTab.collectAsState()
            val watchColorMode by app.orchestrationBus.watchMapColorMode.collectAsState()
            val watchDisplayRotation by app.orchestrationBus.watchDisplayRotation.collectAsState()

            val gatekeeperState by app.gatekeeper.state.collectAsState()
            val isWatchConnected by app.gatekeeper.isWatchConnected.collectAsState()
            val connectedWatch by app.gatekeeper.connectedWatch.collectAsState()
            val isLabBypassEnabled by app.gatekeeper.isLabBypassEnabled.collectAsState()

            val isOrchestratorRunning by CoPilotOrchestratorService.isRunning.collectAsState()
            val activeFgsMask by CoPilotOrchestratorService.activeFgsMask.collectAsState()

            val orientationState by app.orientationController.state.collectAsState()
            var simulatedSpeedKmh by remember { mutableIntStateOf(0) }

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

            GnaviCoolwalkTheme(darkTheme = true) {
                M1CoolwalkCockpitScreen(
                    activeTab = activeTab,
                    gatekeeperState = gatekeeperState,
                    isWatchConnected = isWatchConnected,
                    connectedWatch = connectedWatch,
                    isLabBypassEnabled = isLabBypassEnabled,
                    isOrchestratorRunning = isOrchestratorRunning,
                    activeFgsMaskDescription = ForegroundServiceTypeResolver.describeMask(activeFgsMask),
                    watchMapColorMode = watchColorMode,
                    watchDisplayRotation = watchDisplayRotation,
                    orientationState = orientationState,
                    simulatedSpeedKmh = simulatedSpeedKmh,
                    onSelectTab = { tab ->
                        app.orchestrationBus.dispatch(OrchestratorCommand.SwitchCockpitTab(tab))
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
                        app.gatekeeper.requestStartRide(
                            reason = reason,
                            allowLabBypass = isLabBypassEnabled
                        )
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
                                applier = com.redmiwatch.navcopilot.hud.orientation.ActivityOrientationApplier(this@MainActivity)
                            )
                        }
                    },
                    onSetAutoLockSpeed = { speed ->
                        scope.launch {
                            app.orientationController.setAutoLockAboveSpeedKmh(
                                speedKmh = speed,
                                applier = com.redmiwatch.navcopilot.hud.orientation.ActivityOrientationApplier(this@MainActivity)
                            )
                        }
                    },
                    onSimulateSpeed = { speed ->
                        simulatedSpeedKmh = speed
                        app.orientationController.onSpeedUpdate(speed, this@MainActivity)
                    }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        displayManager?.registerDisplayListener(displayListener, null)
        app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
    }

    override fun onStop() {
        displayManager?.unregisterDisplayListener(displayListener)
        super.onStop()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        app.orientationController.onSurfaceRotationChanged(currentSurfaceRotation())
    }

    private fun currentSurfaceRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
}
