package com.redmiwatch.navcopilot.hud.orientation

import android.content.pm.ActivityInfo
import android.view.Surface
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrientationControllerTest {

    private class FakeOrientationApplier(
        var rotation: Int = Surface.ROTATION_0
    ) : OrientationApplier {
        val appliedHistory = mutableListOf<Int>()
        override fun applyRequestedOrientation(activityInfoValue: Int) {
            appliedHistory.add(activityInfoValue)
        }
        override fun currentSurfaceRotation(): Int = rotation
    }

    @Test
    fun cycleNextTraversesAllFourAnglesAndReturnsToAuto4W() = runTest {
        val persisted = mutableListOf<OrientationMode>()
        val controller = OrientationController(persistMode = { persisted.add(it) })
        val applier = FakeOrientationApplier()

        assertEquals(OrientationMode.LOCK_PORTRAIT_0, controller.cycleNext(applier))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, applier.appliedHistory.last())

        assertEquals(OrientationMode.LOCK_LANDSCAPE_90, controller.cycleNext(applier))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, applier.appliedHistory.last())

        assertEquals(OrientationMode.LOCK_REVERSE_PORTRAIT_180, controller.cycleNext(applier))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT, applier.appliedHistory.last())

        assertEquals(OrientationMode.LOCK_REVERSE_LANDSCAPE_270, controller.cycleNext(applier))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE, applier.appliedHistory.last())

        assertEquals(OrientationMode.AUTO_FULL_4WAY, controller.cycleNext(applier))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_USER, applier.appliedHistory.last())

        assertEquals(
            listOf(
                OrientationMode.LOCK_PORTRAIT_0,
                OrientationMode.LOCK_LANDSCAPE_90,
                OrientationMode.LOCK_REVERSE_PORTRAIT_180,
                OrientationMode.LOCK_REVERSE_LANDSCAPE_270,
                OrientationMode.AUTO_FULL_4WAY
            ),
            persisted
        )
    }

    @Test
    fun forceSensorOverridesAutoFull4WayToFullSensor() = runTest {
        var persistedForce = false
        val controller = OrientationController(
            persistMode = {},
            persistForceSensor = { persistedForce = it }
        )
        val applier = FakeOrientationApplier()

        controller.setForceSensorWhenHudActive(true, applier)
        assertTrue(persistedForce)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR, applier.appliedHistory.last())

        controller.setForceSensorWhenHudActive(false, applier)
        assertFalse(persistedForce)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_USER, applier.appliedHistory.last())
    }

    @Test
    fun quickLockAtReversePortraitLocksReversePortrait() {
        val controller = OrientationController(persistMode = {})
        val applier = FakeOrientationApplier(rotation = Surface.ROTATION_180)

        controller.quickLockCurrentAngle(applier)

        assertTrue(controller.state.value.isQuickLocked)
        assertEquals(180, controller.state.value.lockedDegreesSnapshot)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT, applier.appliedHistory.last())
    }

    @Test
    fun speedUpdateHysteresisLocksAt16StaysLockedAt10AndUnlocksAt8() {
        val controller = OrientationController(persistMode = {})
        val applier = FakeOrientationApplier(rotation = Surface.ROTATION_270)

        controller.onSpeedUpdate(16, applier)
        assertTrue(controller.state.value.isSpeedLocked)
        assertEquals(270, controller.state.value.lockedDegreesSnapshot)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE, applier.appliedHistory.last())

        controller.onSpeedUpdate(10, applier)
        assertTrue(controller.state.value.isSpeedLocked)

        controller.onSpeedUpdate(8, applier)
        assertFalse(controller.state.value.isSpeedLocked)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_FULL_USER, applier.appliedHistory.last())
    }
}
