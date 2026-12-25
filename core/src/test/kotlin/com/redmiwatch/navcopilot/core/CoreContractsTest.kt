package com.redmiwatch.navcopilot.core

import com.redmiwatch.navcopilot.core.model.CockpitViewTab
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.core.model.WatchDisplayRotation
import com.redmiwatch.navcopilot.core.model.WatchMapColorMode
import com.redmiwatch.navcopilot.core.orchestrator.CrossAppOrchestrationBusImpl
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreContractsTest {

    @Test
    fun travelModeTwoWheelerUsesVietnamMotorbikeCodeL() {
        assertEquals("l", TravelMode.TWO_WHEELER.gmapsCode)
        assertEquals("Xe máy", TravelMode.TWO_WHEELER.displayNameVi)
    }

    @Test
    fun speedTelemetryPrefersDynamicLimitOverConfiguredLimit() {
        val withDynamic = SpeedTelemetry(
            speedKmh = 58,
            rawSpeedMps = 16.1f,
            configuredLimitKmh = 60,
            dynamicLimitKmh = 50,
            isOverspeed = true,
            horizontalAccuracyMeters = 4.5f,
            timestampEpochMs = 1_700_000_000_000L
        )
        assertEquals(50, withDynamic.effectiveLimitKmh)

        val fallbackConfigured = withDynamic.copy(dynamicLimitKmh = null)
        assertEquals(60, fallbackConfigured.effectiveLimitKmh)
    }

    @Test
    fun watchDisplayRotationSupportsAllFourOrientations() {
        assertFalse(WatchDisplayRotation.DEG_0.isLandscapeWatch)
        assertTrue(WatchDisplayRotation.DEG_90.isLandscapeWatch)
        assertFalse(WatchDisplayRotation.DEG_180.isLandscapeWatch)
        assertTrue(WatchDisplayRotation.DEG_270.isLandscapeWatch)
        assertEquals(listOf(0, 90, 180, 270), WatchDisplayRotation.entries.map { it.degrees })
    }

    @Test
    fun orchestrationBusDispatchesCommandsAndUpdatesStateFlows() = runTest {
        val bus = CrossAppOrchestrationBusImpl()
        val received = async(start = CoroutineStart.UNDISPATCHED) { bus.commands.first() }

        bus.dispatch(OrchestratorCommand.SwitchCockpitTab(CockpitViewTab.TURN_BY_TURN_FOCUS))
        assertEquals(CockpitViewTab.TURN_BY_TURN_FOCUS, bus.activeCockpitTab.value)
        assertTrue(received.await() is OrchestratorCommand.SwitchCockpitTab)

        val media = ExternalMediaState(
            packageName = "com.spotify.music",
            appLabel = "Spotify",
            title = "Test Track",
            artist = "Artist",
            isPlaying = true
        )
        bus.publishExternalMedia(media)
        assertEquals(media, bus.externalMediaState.value)

        bus.setWatchMapColorMode(WatchMapColorMode.FULL_COLOR_RASTER_410X502)
        assertEquals(WatchMapColorMode.FULL_COLOR_RASTER_410X502, bus.watchMapColorMode.value)

        bus.setWatchDisplayRotation(WatchDisplayRotation.DEG_90)
        assertEquals(WatchDisplayRotation.DEG_90, bus.watchDisplayRotation.value)
    }
}
