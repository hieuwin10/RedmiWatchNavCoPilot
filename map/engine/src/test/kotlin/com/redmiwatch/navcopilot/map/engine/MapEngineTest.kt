package com.redmiwatch.navcopilot.map.engine

import com.redmiwatch.navcopilot.map.engine.camera.BearingLocked3DCameraController
import com.redmiwatch.navcopilot.map.engine.style.GnaviWazeMapStyleBuilder
import com.redmiwatch.navcopilot.map.engine.style.MapHazardPin
import com.redmiwatch.navcopilot.map.engine.style.RouteLatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapEngineTest {

    @Test
    fun styleJsonUsesOpenFreeMapAndDistinctDayNightColors() {
        val day = GnaviWazeMapStyleBuilder.buildStyleJson(isNightAmoled = false)
        assertTrue(day.contains(GnaviWazeMapStyleBuilder.OPEN_FREE_MAP_TILEJSON))
        assertTrue(day.contains("#F8F4F0"))
        assertTrue(day.contains("#FDE293"))
        assertTrue(day.contains("#F6AD55"))

        val night = GnaviWazeMapStyleBuilder.buildStyleJson(isNightAmoled = true)
        assertTrue(night.contains(GnaviWazeMapStyleBuilder.OPEN_FREE_MAP_TILEJSON))
        assertTrue(night.contains("#0B1018"))
        assertTrue(night.contains("#3B4252"))
    }

    @Test
    fun routeAndHazardGeoJsonUseLngLatOrder() {
        val routeJson = GnaviWazeMapStyleBuilder.buildRouteLineGeoJson(
            listOf(
                RouteLatLng(lat = 10.7505, lng = 106.6664),
                RouteLatLng(lat = 10.7725, lng = 106.6980)
            )
        )
        assertTrue(routeJson.contains("\"type\":\"LineString\""))
        assertTrue(routeJson.contains("[106.666400,10.750500]"))
        assertTrue(routeJson.contains("[106.698000,10.772500]"))

        val hazardJson = GnaviWazeMapStyleBuilder.buildHazardPinsGeoJson(
            listOf(
                MapHazardPin(id = "h1", lat = 10.7596, lng = 106.6859, label = "📸 CAM 50", isCritical = true)
            )
        )
        assertTrue(hazardJson.contains("\"type\":\"Point\""))
        assertTrue(hazardJson.contains("[106.685900,10.759600]"))
        assertTrue(hazardJson.contains("\"label\":\"📸 CAM 50\""))
        assertTrue(hazardJson.contains("\"critical\":true"))
    }

    @Test
    fun cameraControllerInterpolatesShortestArcAndTracksFollowState() {
        val interpolated = BearingLocked3DCameraController.interpolateBearingShortestArc(
            fromDeg = 350f,
            toDeg = 10f,
            fraction = 0.5f
        )
        assertEquals(0f, interpolated, 0.01f)

        val controller = BearingLocked3DCameraController()
        assertTrue(controller.isFollowingVehicle.value)
        controller.onUserGesturePan()
        assertFalse(controller.isFollowingVehicle.value)
        controller.recenter()
        assertTrue(controller.isFollowingVehicle.value)
    }

    @Test
    fun vehiclePuckGeoJsonUsesLngLatAndNormalizedBearing() {
        val json = GnaviWazeMapStyleBuilder.buildVehiclePuckGeoJson(10.7505, 106.6664, -30f)
        assertTrue(json.contains("\"type\":\"Point\""))
        assertTrue(json.contains("[106.666400,10.750500]"))
        assertTrue(json.contains("\"bearing\":330.0"))
    }
}
