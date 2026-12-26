package com.redmiwatch.navcopilot.location

import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneGpsSpeedometerEngineTest {

    @Test
    fun zeroClampsLowSpeedAndInaccurateSamples() {
        val engine = PhoneGpsSpeedometerEngine(speedLimitProviderKmh = { 50 })

        engine.processGpsSample(
            GpsSample(10.75, 106.66, speedMps = 0.4f, accuracyMeters = 4f, bearingDegrees = 0f, timestampEpochMs = 1_000L)
        )
        assertEquals(0, engine.telemetry.value?.speedKmh)

        engine.processGpsSample(
            GpsSample(10.75, 106.66, speedMps = 15f, accuracyMeters = 40f, bearingDegrees = 0f, timestampEpochMs = 2_000L)
        )
        assertEquals(0, engine.telemetry.value?.speedKmh)
    }

    @Test
    fun emaSmoothingStabilizesSpeedTransitions() {
        val engine = PhoneGpsSpeedometerEngine(speedLimitProviderKmh = { 60 })

        // First sample seeds smoothedSpeedMps = 10 m/s -> 36 km/h
        engine.processGpsSample(
            GpsSample(10.75, 106.66, speedMps = 10f, accuracyMeters = 5f, bearingDegrees = 90f, timestampEpochMs = 1_000L)
        )
        assertEquals(36, engine.telemetry.value?.speedKmh)

        // Second sample: 0.65 * 20 + 0.35 * 10 = 16.5 m/s -> 59 km/h
        engine.processGpsSample(
            GpsSample(10.75, 106.66, speedMps = 20f, accuracyMeters = 5f, bearingDegrees = 90f, timestampEpochMs = 2_000L)
        )
        assertEquals(59, engine.telemetry.value?.speedKmh)
    }

    @Test
    fun overspeedRequiresTwoSamplesRespectsCooldownAndClearsWithHysteresis() {
        val alerts = mutableListOf<SpeedTelemetry>()
        var dynamicLimit: Int? = 50
        val engine = PhoneGpsSpeedometerEngine(
            speedLimitProviderKmh = { 60 },
            dynamicSpeedLimitProviderKmh = { dynamicLimit },
            onOverspeedAlertTriggered = { alerts.add(it) }
        )

        // Sample 1 at ~54 km/h (15 m/s) over dynamic limit 50 -> not yet triggered
        engine.processGpsSample(GpsSample(10.75, 106.66, 15f, 4f, 0f, 10_000L))
        assertFalse(engine.telemetry.value!!.isOverspeed)
        assertEquals(50, engine.telemetry.value!!.effectiveLimitKmh)
        assertEquals(0, alerts.size)

        // Sample 2 at ~54 km/h -> triggers overspeed & alert
        engine.processGpsSample(GpsSample(10.75, 106.66, 15f, 4f, 0f, 11_000L))
        assertTrue(engine.telemetry.value!!.isOverspeed)
        assertEquals(1, alerts.size)

        // Sample 3 within 15s cooldown -> still overspeed, no duplicate alert
        engine.processGpsSample(GpsSample(10.75, 106.66, 15f, 4f, 0f, 20_000L))
        assertTrue(engine.telemetry.value!!.isOverspeed)
        assertEquals(1, alerts.size)

        // Sample 4 after 15s cooldown -> fires second alert
        engine.processGpsSample(GpsSample(10.75, 106.66, 15f, 4f, 0f, 26_000L))
        assertEquals(2, alerts.size)

        // Dropping to 48 km/h (13.33 m/s -> smoothed still >47) keeps overspeed active
        engine.processGpsSample(GpsSample(10.75, 106.66, 48f / 3.6f, 4f, 0f, 27_000L))
        assertTrue(engine.telemetry.value!!.isOverspeed)

        // Dropping cleanly to 45 km/h twice clears hysteresis (<= 47 km/h)
        engine.processGpsSample(GpsSample(10.75, 106.66, 45f / 3.6f, 4f, 0f, 28_000L))
        engine.processGpsSample(GpsSample(10.75, 106.66, 45f / 3.6f, 4f, 0f, 29_000L))
        assertFalse(engine.telemetry.value!!.isOverspeed)

        dynamicLimit = null
        engine.processGpsSample(GpsSample(10.75, 106.66, 45f / 3.6f, 4f, 0f, 30_000L))
        assertEquals(60, engine.telemetry.value!!.effectiveLimitKmh)
    }

    @Test
    fun proximityArrivalTriggersAfter15SecondsWithin25Meters() {
        var arrivedCount = 0
        val engine = PhoneGpsSpeedometerEngine(
            speedLimitProviderKmh = { 50 },
            onDestinationProximityReached = { arrivedCount++ }
        )
        engine.setTargetDestination(10.772500, 106.698000)

        // ~5m away at t=0
        engine.processGpsSample(GpsSample(10.772540, 106.698000, 1f, 3f, 0f, 1_000L))
        assertEquals(0, arrivedCount)

        // 14s later -> still waiting
        engine.processGpsSample(GpsSample(10.772540, 106.698000, 1f, 3f, 0f, 15_000L))
        assertEquals(0, arrivedCount)

        // 15s elapsed -> triggers arrival once and clears destination
        engine.processGpsSample(GpsSample(10.772540, 106.698000, 0f, 3f, 0f, 16_000L))
        assertEquals(1, arrivedCount)

        // Subsequent samples do not re-trigger
        engine.processGpsSample(GpsSample(10.772540, 106.698000, 0f, 3f, 0f, 40_000L))
        assertEquals(1, arrivedCount)
    }
}
