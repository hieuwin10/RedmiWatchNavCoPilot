package com.redmiwatch.navcopilot.fusion

import com.redmiwatch.navcopilot.core.model.HazardAlert
import com.redmiwatch.navcopilot.core.model.HazardType
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NavSourceMode
import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.core.model.RadarSourcePreference
import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import com.redmiwatch.navcopilot.core.model.WatchEventKind
import com.redmiwatch.navcopilot.core.model.WatchOutputEvent
import com.redmiwatch.navcopilot.core.model.WazeRadarTelemetrySnapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DualNavFusionEngineTest {

    private fun navFrame(
        source: NavSource,
        distanceM: Int = 450,
        maneuver: ManeuverType = ManeuverType.TURN_RIGHT,
        street: String = "Võ Văn Kiệt",
        nowMs: Long = 10_000L
    ) = NavigationFrame(
        source = source,
        sourcePackage = if (source == NavSource.GOOGLE_MAPS) "com.google.android.apps.maps" else "com.chisadin.wazemod",
        maneuver = maneuver,
        maneuverConfidence = 1f,
        distanceMeters = distanceM,
        distanceDisplay = "$distanceM m",
        streetName = street,
        instructionText = "",
        etaClockText = "16:22",
        remainingMinutes = 15,
        remainingDistanceMeters = 5_000,
        timestampMs = nowMs
    )

    private fun speed(kmh: Int, limit: Int = 50, nowMs: Long = 10_000L) = SpeedTelemetry(
        speedKmh = kmh,
        rawSpeedMps = kmh / 3.6f,
        configuredLimitKmh = limit,
        isOverspeed = kmh > limit,
        horizontalAccuracyMeters = 3f,
        timestampEpochMs = nowMs
    )

    @Test
    fun resolvesAll3ScenariosAnd4ParallelBranches() = runTest {
        var now = 10_000L
        val engine = DualNavFusionEngine(backgroundScope, nowProvider = { now })

        // Standby
        assertEquals(NavSourceMode.STANDBY, engine.resolveNavSourceMode(now))

        // Scenario 1: GMaps only
        engine.onNavigationFrame(navFrame(NavSource.GOOGLE_MAPS, nowMs = now))
        assertEquals(NavSourceMode.GMAPS_ONLY, engine.resolveNavSourceMode(now))

        // Scenario 3a: GMaps nav + Waze radar
        engine.onWazeAidlSnapshot(
            WazeRadarTelemetrySnapshot(
                source = NavSource.WAZE_MOD,
                sourcePackage = "com.chisadin.wazemod",
                timestampMs = now,
                navigating = false,
                speedKmh = 40,
                speedLimitKmh = 50,
                currentStreet = "Võ Văn Kiệt"
            )
        )
        assertEquals(NavSourceMode.PARALLEL_GMAPS_NAV_WAZE_RADAR, engine.resolveNavSourceMode(now))

        // Scenario 3b/3c: Both navigating (default GMaps primary, toggle Waze primary)
        engine.onWazeAidlSnapshot(
            WazeRadarTelemetrySnapshot(
                source = NavSource.WAZE_MOD,
                sourcePackage = "com.chisadin.wazemod",
                timestampMs = now,
                navigating = true,
                speedKmh = 40,
                speedLimitKmh = 50,
                currentStreet = "Võ Văn Kiệt",
                navigationFrame = navFrame(NavSource.WAZE_MOD, nowMs = now)
            )
        )
        assertEquals(NavSourceMode.PARALLEL_BOTH_NAV_GMAPS_PRIMARY, engine.resolveNavSourceMode(now))
        engine.setPreferWazeWhenBothNavigating(true)
        assertEquals(NavSourceMode.PARALLEL_BOTH_NAV_WAZE_PRIMARY, engine.resolveNavSourceMode(now))

        // Scenario 2: GMaps ends -> Waze full nav
        engine.onNavSessionEnded(NavSource.GOOGLE_MAPS)
        assertEquals(NavSourceMode.WAZE_FULL_NAV, engine.resolveNavSourceMode(now))

        // Scenario 2b / 3d: Waze not navigating -> Free drive radar
        engine.onWazeAidlSnapshot(
            WazeRadarTelemetrySnapshot(
                source = NavSource.WAZE_MOD,
                sourcePackage = "com.chisadin.wazemod",
                timestampMs = now,
                navigating = false,
                speedKmh = 35,
                speedLimitKmh = 60,
                currentStreet = "Lê Lợi"
            )
        )
        assertEquals(NavSourceMode.WAZE_FREE_DRIVE, engine.resolveNavSourceMode(now))
    }

    @Test
    fun wynExpiryClearsStaleRadarLimitAndFallsBackToPhoneGps() = runTest {
        var now = 20_000L
        val engine = DualNavFusionEngine(backgroundScope, nowProvider = { now })
        engine.setRadarSourcePreference(RadarSourcePreference.WYN)
        engine.onWazeAidlSnapshot(
            WazeRadarTelemetrySnapshot(
                source = NavSource.WYN,
                sourcePackage = "com.wynauto.wyn",
                timestampMs = now,
                navigating = false,
                speedKmh = 50,
                speedLimitKmh = 60,
                alerts = listOf(
                    HazardAlert("h1", NavSource.WYN, "com.wynauto.wyn", HazardType.SPEED_CAMERA, 250, "QL1A", "cam", 60, "📸", "CAM", true, now)
                )
            )
        )
        assertEquals(60, engine.activeRadarLimitKmh())

        now += 16_000L
        engine.onWynExpired()
        assertNull(engine.activeRadarLimitKmh())
        assertEquals(NavSourceMode.STANDBY, engine.resolveNavSourceMode(now))
    }

    @Test
    fun preemptHazardSilentRestoreNearCamOverspeedAndZeroTrafficTts() = runTest {
        var now = 100_000L
        val engine = DualNavFusionEngine(backgroundScope, nowProvider = { now })
        val emitted = mutableListOf<WatchOutputEvent>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            engine.watchEvents.collect { emitted.add(it) }
        }

        // Start GMaps nav
        engine.onNavigationFrame(navFrame(NavSource.GOOGLE_MAPS, distanceM = 480, nowMs = now))
        // Preempt hazard near camera (250m)
        engine.onHazardAlert(
            HazardAlert("cam1", NavSource.WAZE_MOD, "com.chisadin.wazemod", HazardType.SPEED_CAMERA, 250, "Võ Văn Kiệt", "cam", 50, "📸", "CAM", true, now)
        )
        // Near-cam overspeed (+5 km/h triggers because camera <= 300m!)
        engine.onSpeedTelemetry(speed(55, limit = 50, nowMs = now + 500L))
        // Advance past preempt TTL -> should emit silent restore card
        advanceTimeBy(DualNavFusionEngine.HAZARD_PREEMPT_TTL_MS + 100L)
        runCurrent()

        assertTrue(emitted.any { it.kind == WatchEventKind.TURN_GUIDANCE && !it.isSilentRestore })
        assertTrue(emitted.any { it.kind == WatchEventKind.HAZARD_PREEMPT })
        assertTrue(emitted.any { it.kind == WatchEventKind.OVERSPEED_WARNING })
        assertTrue(emitted.any { it.isSilentRestore && !it.shouldVibrate })

        // Hard invariant: ZERO TTS for all non-Gemini events!
        emitted.filter { it.kind != WatchEventKind.GEMINI_CARD }.forEach { ev ->
            assertNull("Non-Gemini event must have null ttsScriptVi: ${ev.kind}", ev.ttsScriptVi)
        }
        job.cancel()
    }

    @Test
    fun manualSpeedoWhenIdleEmitsSpeedometerCard() = runTest {
        var now = 10_000L
        val engine = DualNavFusionEngine(backgroundScope, nowProvider = { now })
        val emitted = mutableListOf<WatchOutputEvent>()
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            engine.watchEvents.collect { emitted.add(it) }
        }

        engine.setManualSpeedoWhenIdle(true)
        engine.onSpeedTelemetry(speed(36, limit = 50, nowMs = now))
        runCurrent()
        assertTrue(emitted.any { it.kind == WatchEventKind.MANUAL_SPEEDO_UPDATE && it.ttsScriptVi == null })
        job.cancel()
    }
}
