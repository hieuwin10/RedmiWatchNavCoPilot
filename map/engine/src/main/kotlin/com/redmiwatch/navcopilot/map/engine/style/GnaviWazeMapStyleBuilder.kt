package com.redmiwatch.navcopilot.map.engine.style

import java.util.Locale

data class RouteLatLng(
    val lat: Double,
    val lng: Double
)

data class MapHazardPin(
    val id: String,
    val lat: Double,
    val lng: Double,
    val label: String,
    val isCritical: Boolean
)

/**
 * Dynamic Style JSON + GeoJSON builder for MapLibre Native + OpenFreeMap (Zero-API).
 * Colors match Spec 01 §4.5 and Spec 04 §1.1 (Google-Maps Warm Day / AMOLED Night).
 */
object GnaviWazeMapStyleBuilder {

    const val OPEN_FREE_MAP_TILEJSON = "https://tiles.openfreemap.org/planet"
    const val ROUTE_SOURCE_ID = "gnavi-route-source"
    const val ROUTE_CASING_LAYER_ID = "gnavi-route-casing"
    const val ROUTE_LINE_LAYER_ID = "gnavi-route-line"
    const val ROUTE_CHEVRON_LAYER_ID = "gnavi-route-chevrons"
    const val WAZE_HAZARD_SOURCE_ID = "waze-hazard-pins-source"
    const val WAZE_HAZARD_CIRCLE_LAYER_ID = "waze-hazard-pins-circle"
    const val WAZE_HAZARD_LAYER_ID = "waze-hazard-pins-layer"
    const val VEHICLE_SOURCE_ID = "gnavi-vehicle-puck-source"
    const val VEHICLE_HALO_LAYER_ID = "gnavi-vehicle-puck-halo"
    const val VEHICLE_CORE_LAYER_ID = "gnavi-vehicle-puck-core"
    const val VEHICLE_ARROW_LAYER_ID = "gnavi-vehicle-puck-arrow"
    const val CAMERA_PITCH_3D_DEGREES = 60.0
    const val CAMERA_DEFAULT_ZOOM = 16.8

    fun buildStyleJson(isNightAmoled: Boolean): String {
        val landBg = if (isNightAmoled) "#0B1018" else "#F8F4F0"
        val waterColor = if (isNightAmoled) "#112233" else "#AADAFF"
        val parkColor = if (isNightAmoled) "#132A1E" else "#C8E6C9"
        val minorRoad = if (isNightAmoled) "#1F2937" else "#FFFFFF"
        val majorRoadFill = if (isNightAmoled) "#3B4252" else "#FDE293"
        val majorRoadCasing = if (isNightAmoled) "#4C566A" else "#F6AD55"
        val labelColor = if (isNightAmoled) "#E5E9F0" else "#3C4043"

        return """
        {
          "version": 8,
          "name": "${if (isNightAmoled) "GnaviWazeNightAMOLED" else "GnaviWazeDayGoogle"}",
          "sources": {
            "openmaptiles": {
              "type": "vector",
              "url": "$OPEN_FREE_MAP_TILEJSON"
            }
          },
          "layers": [
            { "id": "background", "type": "background", "paint": { "background-color": "$landBg" } },
            { "id": "water", "type": "fill", "source": "openmaptiles", "source-layer": "water", "paint": { "fill-color": "$waterColor" } },
            { "id": "park", "type": "fill", "source": "openmaptiles", "source-layer": "park", "paint": { "fill-color": "$parkColor" } },
            {
              "id": "road-minor", "type": "line", "source": "openmaptiles", "source-layer": "transportation",
              "filter": ["in", "class", "minor", "service", "tertiary"],
              "paint": { "line-color": "$minorRoad", "line-width": ["interpolate", ["linear"], ["zoom"], 13, 2, 17, 9] }
            },
            {
              "id": "road-major-casing", "type": "line", "source": "openmaptiles", "source-layer": "transportation",
              "filter": ["in", "class", "primary", "secondary", "trunk", "motorway"],
              "paint": { "line-color": "$majorRoadCasing", "line-width": ["interpolate", ["linear"], ["zoom"], 12, 4, 17, 15] }
            },
            {
              "id": "road-major-fill", "type": "line", "source": "openmaptiles", "source-layer": "transportation",
              "filter": ["in", "class", "primary", "secondary", "trunk", "motorway"],
              "paint": { "line-color": "$majorRoadFill", "line-width": ["interpolate", ["linear"], ["zoom"], 12, 2.5, 17, 12] }
            },
            {
              "id": "road-label", "type": "symbol", "source": "openmaptiles", "source-layer": "transportation_name",
              "layout": { "symbol-placement": "line", "text-field": "{name}", "text-size": 12 },
              "paint": { "text-color": "$labelColor", "text-halo-color": "$landBg", "text-halo-width": 1.5 }
            }
          ]
        }
        """.trimIndent()
    }

    /** GeoJSON FeatureCollection with LineString coordinates strictly in [lng, lat] order. */
    fun buildRouteLineGeoJson(points: List<RouteLatLng>): String {
        if (points.size < 2) {
            return """{"type":"FeatureCollection","features":[]}"""
        }
        val coords = points.joinToString(",") { pt ->
            String.format(Locale.US, "[%.6f,%.6f]", pt.lng, pt.lat)
        }
        return """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"LineString","coordinates":[$coords]}}]}"""
    }

    /** GeoJSON FeatureCollection of Waze Mod hazard point features with [lng, lat] coordinates. */
    fun buildHazardPinsGeoJson(pins: List<MapHazardPin>): String {
        if (pins.isEmpty()) {
            return """{"type":"FeatureCollection","features":[]}"""
        }
        val features = pins.joinToString(",") { pin ->
            val escapedId = jsonEscape(pin.id)
            val escapedLabel = jsonEscape(pin.label)
            val coord = String.format(Locale.US, "[%.6f,%.6f]", pin.lng, pin.lat)
            """{"type":"Feature","properties":{"id":"$escapedId","label":"$escapedLabel","critical":${pin.isCritical}},"geometry":{"type":"Point","coordinates":$coord}}"""
        }
        return """{"type":"FeatureCollection","features":[$features]}"""
    }

    /** GeoJSON FeatureCollection with a single live vehicle puck Point in [lng, lat] order and bearing. */
    fun buildVehiclePuckGeoJson(lat: Double, lng: Double, bearingDegrees: Float): String {
        val coord = String.format(Locale.US, "[%.6f,%.6f]", lng, lat)
        val normBearing = ((bearingDegrees % 360f) + 360f) % 360f
        val bearingStr = String.format(Locale.US, "%.1f", normBearing)
        return """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{"bearing":$bearingStr},"geometry":{"type":"Point","coordinates":$coord}}]}"""
    }

    /** Starter Saigon Võ Văn Kiệt -> Chợ Bến Thành corridor for live desk/HUD preview. */
    fun defaultSaigonVoVanKietDemoRoute(): List<RouteLatLng> = listOf(
        RouteLatLng(10.750500, 106.666400),
        RouteLatLng(10.753800, 106.675200),
        RouteLatLng(10.759600, 106.685900),
        RouteLatLng(10.766200, 106.693800),
        RouteLatLng(10.770300, 106.697400),
        RouteLatLng(10.772500, 106.698000)
    )

    fun defaultSaigonDemoHazards(): List<MapHazardPin> = listOf(
        MapHazardPin(
            id = "demo_cam_vvk_50",
            lat = 10.759600,
            lng = 106.685900,
            label = "📸 CAM 50",
            isCritical = true
        ),
        MapHazardPin(
            id = "demo_police_calmette",
            lat = 10.767500,
            lng = 106.695200,
            label = "🚓 CSGT",
            isCritical = true
        )
    )

    private fun jsonEscape(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
