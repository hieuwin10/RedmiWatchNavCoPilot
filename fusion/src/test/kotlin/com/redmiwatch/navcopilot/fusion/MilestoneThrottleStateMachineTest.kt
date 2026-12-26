package com.redmiwatch.navcopilot.fusion

import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.HapticMilestone
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.NavSource
import com.redmiwatch.navcopilot.core.model.NavigationFrame
import com.redmiwatch.navcopilot.fusion.throttle.MilestoneThrottleStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilestoneThrottleStateMachineTest {

    private fun frame(
        maneuver: ManeuverType = ManeuverType.TURN_RIGHT,
        street: String = "Võ Văn Kiệt",
        distanceM: Int? = 600,
        arrived: Boolean = false
    ) = NavigationFrame(
        source = NavSource.GOOGLE_MAPS,
        sourcePackage = "com.google.android.apps.maps",
        maneuver = maneuver,
        maneuverConfidence = 1f,
        distanceMeters = distanceM,
        distanceDisplay = distanceM?.let { "$it m" },
        streetName = street,
        instructionText = "",
        etaClockText = "16:22",
        remainingMinutes = 10,
        remainingDistanceMeters = 3000,
        isArrived = arrived
    )

    @Test
    fun urbanHysteresisAndBuzzGapPreventSpam() {
        val sm = MilestoneThrottleStateMachine()

        // First frame at 600m -> NEW_MANEUVER (emits & buzzes)
        val d0 = sm.evaluate(frame(distanceM = 600), speedKmh = 35, nowMs = 0L)
        assertTrue(d0.shouldEmitWatchCard)
        assertTrue(d0.shouldVibrate)
        assertEquals(HapticMilestone.NEW_MANEUVER, d0.milestone)

        // Drops to 495m within 2s (<4s buzz gap) -> emits card without vibrating
        val d1 = sm.evaluate(frame(distanceM = 495), speedKmh = 35, nowMs = 2_000L)
        assertTrue(d1.shouldEmitWatchCard)
        assertFalse(d1.shouldVibrate)
        assertEquals(HapticMilestone.M500, d1.milestone)

        // Advances to 195m at 7s -> M200 buzzes
        val d2 = sm.evaluate(frame(distanceM = 195), speedKmh = 35, nowMs = 7_000L)
        assertTrue(d2.shouldEmitWatchCard)
        assertTrue(d2.shouldVibrate)
        assertEquals(HapticMilestone.M200, d2.milestone)

        // GPS drifts back slightly to 215m (within hysteresis 40m -> stays M200, silent)
        val d3 = sm.evaluate(frame(distanceM = 215), speedKmh = 35, nowMs = 8_000L)
        assertFalse(d3.shouldEmitWatchCard)
        assertEquals(HapticMilestone.M200, d3.milestone)

        // Drops to 45m just 1s after M200 -> M50_NOW bypasses buzz gap and preempts!
        val d4 = sm.evaluate(frame(distanceM = 45), speedKmh = 35, nowMs = 8_500L)
        assertTrue(d4.shouldEmitWatchCard)
        assertTrue(d4.shouldVibrate)
        assertEquals(DispatchPriority.PREEMPT_IMMEDIATE, d4.priority)
        assertEquals(HapticMilestone.M50_NOW, d4.milestone)
    }

    @Test
    fun highwayUses800_350_100Thresholds() {
        val sm = MilestoneThrottleStateMachine()
        assertEquals(HapticMilestone.NEW_MANEUVER, sm.evaluate(frame(distanceM = 900), speedKmh = 80, nowMs = 0L).milestone)
        assertEquals(HapticMilestone.M500, sm.evaluate(frame(distanceM = 780), speedKmh = 80, nowMs = 5_000L).milestone)
        assertEquals(HapticMilestone.M200, sm.evaluate(frame(distanceM = 340), speedKmh = 80, nowMs = 10_000L).milestone)
        assertEquals(HapticMilestone.M50_NOW, sm.evaluate(frame(distanceM = 95), speedKmh = 80, nowMs = 15_000L).milestone)
    }

    @Test
    fun debouncesManeuverSwitchAndEmitsArrivedOnlyOnce() {
        val sm = MilestoneThrottleStateMachine()
        sm.evaluate(frame(ManeuverType.TURN_RIGHT, "A", 400), 30, 0L)

        // Switch to far maneuver B -> debounced at 0ms, accepted after 600ms
        val pending = sm.evaluate(frame(ManeuverType.TURN_LEFT, "B", 600), 30, 5_000L)
        assertFalse(pending.shouldEmitWatchCard)
        val accepted = sm.evaluate(frame(ManeuverType.TURN_LEFT, "B", 600), 30, 5_700L)
        assertTrue(accepted.shouldEmitWatchCard)

        // Arrival emits only once
        val arr1 = sm.evaluate(frame(ManeuverType.DESTINATION_ARRIVED, "B", 0, arrived = true), 5, 10_000L)
        val arr2 = sm.evaluate(frame(ManeuverType.DESTINATION_ARRIVED, "B", 0, arrived = true), 0, 12_000L)
        assertTrue(arr1.shouldEmitWatchCard)
        assertFalse(arr2.shouldEmitWatchCard)
    }
}
