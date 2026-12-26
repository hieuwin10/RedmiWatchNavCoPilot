package com.redmiwatch.navcopilot

import android.app.Application
import com.redmiwatch.navcopilot.core.contract.RideStopReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeperProvider
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBus
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBusImpl
import com.redmiwatch.navcopilot.data.datastore.UserSettingsDataStore
import com.redmiwatch.navcopilot.data.db.AppDatabase
import com.redmiwatch.navcopilot.data.resolver.MapsShortLinkResolver
import com.redmiwatch.navcopilot.gatekeeper.WatchConnectionGatekeeperImpl
import com.redmiwatch.navcopilot.hud.orientation.OrientationController
import com.redmiwatch.navcopilot.hud.orientation.OrientationMode
import com.redmiwatch.navcopilot.location.PhoneGpsSpeedometerEngine
import com.redmiwatch.navcopilot.routing.ZeroApiRoutingEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NavCoPilotApplication : Application(), WatchConnectionGatekeeperProvider {

    val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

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

    val speedometerEngine: PhoneGpsSpeedometerEngine by lazy {
        PhoneGpsSpeedometerEngine(
            context = applicationContext,
            speedLimitProviderKmh = { userSettingsDataStore.cachedSpeedLimitKmh },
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

        gatekeeper.refreshBluetoothState()
    }
}
