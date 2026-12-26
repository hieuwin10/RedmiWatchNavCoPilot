package com.redmiwatch.navcopilot.map.engine.camera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap

class BearingLocked3DCameraController(
    val currentPitchDegrees: Double = 60.0,
    val currentZoom: Double = 16.8
) {
    private val _isFollowingVehicle = MutableStateFlow(true)
    val isFollowingVehicle: StateFlow<Boolean> = _isFollowingVehicle.asStateFlow()

    private var lastBearingDeg: Float = 0f

    fun onUserGesturePan() {
        _isFollowingVehicle.value = false
    }

    fun recenter() {
        _isFollowingVehicle.value = true
    }

    fun updateCameraIfFollowing(
        map: MapLibreMap,
        lat: Double,
        lng: Double,
        bearingDeg: Float,
        animate: Boolean = true
    ) {
        if (!_isFollowingVehicle.value) return
        val smoothBearing = interpolateBearingShortestArc(lastBearingDeg, bearingDeg, fraction = 0.6f)
        lastBearingDeg = smoothBearing

        val target = CameraPosition.Builder()
            .target(LatLng(lat, lng))
            .bearing(smoothBearing.toDouble())
            .tilt(currentPitchDegrees)
            .zoom(currentZoom)
            .build()

        val update = CameraUpdateFactory.newCameraPosition(target)
        if (animate) {
            map.animateCamera(update, 650)
        } else {
            map.moveCamera(update)
        }
    }

    companion object {
        /** Interpolates between two headings along the shortest arc across the 0°/360° boundary. */
        fun interpolateBearingShortestArc(
            fromDeg: Float,
            toDeg: Float,
            fraction: Float
        ): Float {
            val f = fraction.coerceIn(0f, 1f)
            val start = normalizeDegrees(fromDeg)
            val end = normalizeDegrees(toDeg)
            var delta = end - start
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            return normalizeDegrees(start + delta * f)
        }

        fun normalizeDegrees(deg: Float): Float {
            val mod = deg % 360f
            return if (mod < 0f) mod + 360f else mod
        }
    }
}
