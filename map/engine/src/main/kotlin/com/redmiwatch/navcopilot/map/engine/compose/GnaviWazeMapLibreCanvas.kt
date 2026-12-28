package com.redmiwatch.navcopilot.map.engine.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.redmiwatch.navcopilot.map.engine.camera.BearingLocked3DCameraController
import com.redmiwatch.navcopilot.map.engine.style.GnaviWazeMapStyleBuilder
import com.redmiwatch.navcopilot.map.engine.style.MapHazardPin
import com.redmiwatch.navcopilot.map.engine.style.RouteLatLng
import org.maplibre.android.MapLibre
import org.maplibre.android.gestures.MoveGestureDetector
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

@Composable
fun GnaviWazeMapLibreCanvas(
    isNightAmoled: Boolean,
    vehicleLat: Double,
    vehicleLng: Double,
    bearingDegrees: Float,
    routePoints: List<RouteLatLng>,
    hazardPins: List<MapHazardPin>,
    cameraController: BearingLocked3DCameraController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val lifecycleOwner = LocalLifecycleOwner.current
    val isFollowing by cameraController.isFollowingVehicle.collectAsState()

    var mapLibreRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }

    val mapView = remember {
        runCatching {
            MapLibre.getInstance(context.applicationContext)
            MapView(context).apply {
                onCreate(null)
            }
        }.getOrNull()
    }

    if (mapView == null) {
        FallbackStylizedGnaviMapCanvas(
            isNightAmoled = isNightAmoled,
            hazardPins = hazardPins,
            modifier = modifier
        )
        return
    }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            runCatching {
                when (event) {
                    Lifecycle.Event.ON_START -> mapView.onStart()
                    Lifecycle.Event.ON_RESUME -> mapView.onResume()
                    Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                    Lifecycle.Event.ON_STOP -> mapView.onStop()
                    Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mapView.onDestroy() }
        }
    }

    LaunchedEffect(mapLibreRef, isNightAmoled) {
        val map = mapLibreRef ?: return@LaunchedEffect
        styleReady = false
        val styleJson = GnaviWazeMapStyleBuilder.buildStyleJson(isNightAmoled)
        map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            installRouteAndHazardLayers(
                style = style,
                routePoints = routePoints,
                hazardPins = hazardPins,
                vehicleLat = vehicleLat,
                vehicleLng = vehicleLng,
                bearingDegrees = bearingDegrees
            )
            styleReady = true
            cameraController.updateCameraIfFollowing(
                map = map,
                lat = vehicleLat,
                lng = vehicleLng,
                bearingDeg = bearingDegrees,
                animate = false
            )
        }
    }

    LaunchedEffect(mapLibreRef, styleReady, routePoints) {
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val source = map.style?.getSourceAs<GeoJsonSource>(GnaviWazeMapStyleBuilder.ROUTE_SOURCE_ID)
        source?.setGeoJson(GnaviWazeMapStyleBuilder.buildRouteLineGeoJson(routePoints))
    }

    LaunchedEffect(mapLibreRef, styleReady, hazardPins) {
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val source = map.style?.getSourceAs<GeoJsonSource>(GnaviWazeMapStyleBuilder.WAZE_HAZARD_SOURCE_ID)
        source?.setGeoJson(GnaviWazeMapStyleBuilder.buildHazardPinsGeoJson(hazardPins))
    }

    LaunchedEffect(mapLibreRef, styleReady, vehicleLat, vehicleLng, bearingDegrees) {
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val source = map.style?.getSourceAs<GeoJsonSource>(GnaviWazeMapStyleBuilder.VEHICLE_SOURCE_ID)
        source?.setGeoJson(GnaviWazeMapStyleBuilder.buildVehiclePuckGeoJson(vehicleLat, vehicleLng, bearingDegrees))
    }

    LaunchedEffect(mapLibreRef, styleReady, isFollowing, vehicleLat, vehicleLng, bearingDegrees) {
        val map = mapLibreRef ?: return@LaunchedEffect
        if (!styleReady || !isFollowing) return@LaunchedEffect
        cameraController.updateCameraIfFollowing(
            map = map,
            lat = vehicleLat,
            lng = vehicleLng,
            bearingDeg = bearingDegrees,
            animate = true
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        map.uiSettings.isCompassEnabled = false
                        map.uiSettings.isLogoEnabled = false
                        map.uiSettings.isAttributionEnabled = false
                        map.addOnMoveListener(object : MapLibreMap.OnMoveListener {
                            override fun onMoveBegin(detector: MoveGestureDetector) {
                                cameraController.onUserGesturePan()
                            }

                            override fun onMove(detector: MoveGestureDetector) = Unit
                            override fun onMoveEnd(detector: MoveGestureDetector) = Unit
                        })
                        mapLibreRef = map
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun installRouteAndHazardLayers(
    style: Style,
    routePoints: List<RouteLatLng>,
    hazardPins: List<MapHazardPin>,
    vehicleLat: Double,
    vehicleLng: Double,
    bearingDegrees: Float
) {
    val routeSource = GeoJsonSource(
        GnaviWazeMapStyleBuilder.ROUTE_SOURCE_ID,
        GnaviWazeMapStyleBuilder.buildRouteLineGeoJson(routePoints)
    )
    style.addSource(routeSource)

    val casingLayer = LineLayer(
        GnaviWazeMapStyleBuilder.ROUTE_CASING_LAYER_ID,
        GnaviWazeMapStyleBuilder.ROUTE_SOURCE_ID
    ).withProperties(
        PropertyFactory.lineColor("#0D47A1"),
        PropertyFactory.lineWidth(10f),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
    )
    style.addLayer(casingLayer)

    val routeLineLayer = LineLayer(
        GnaviWazeMapStyleBuilder.ROUTE_LINE_LAYER_ID,
        GnaviWazeMapStyleBuilder.ROUTE_SOURCE_ID
    ).withProperties(
        PropertyFactory.lineColor("#1A73E8"),
        PropertyFactory.lineWidth(6.5f),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
    )
    style.addLayerAbove(routeLineLayer, GnaviWazeMapStyleBuilder.ROUTE_CASING_LAYER_ID)

    val chevronLayer = SymbolLayer(
        GnaviWazeMapStyleBuilder.ROUTE_CHEVRON_LAYER_ID,
        GnaviWazeMapStyleBuilder.ROUTE_SOURCE_ID
    ).withProperties(
        PropertyFactory.symbolPlacement(Property.SYMBOL_PLACEMENT_LINE),
        PropertyFactory.symbolSpacing(48f),
        PropertyFactory.textField("▶"),
        PropertyFactory.textColor("#FFFFFF"),
        PropertyFactory.textSize(12f),
        PropertyFactory.textAllowOverlap(true),
        PropertyFactory.textIgnorePlacement(true)
    )
    style.addLayerAbove(chevronLayer, GnaviWazeMapStyleBuilder.ROUTE_LINE_LAYER_ID)

    val hazardSource = GeoJsonSource(
        GnaviWazeMapStyleBuilder.WAZE_HAZARD_SOURCE_ID,
        GnaviWazeMapStyleBuilder.buildHazardPinsGeoJson(hazardPins)
    )
    style.addSource(hazardSource)

    val hazardCircleLayer = CircleLayer(
        GnaviWazeMapStyleBuilder.WAZE_HAZARD_CIRCLE_LAYER_ID,
        GnaviWazeMapStyleBuilder.WAZE_HAZARD_SOURCE_ID
    ).withProperties(
        PropertyFactory.circleRadius(14f),
        PropertyFactory.circleColor("#D50000"),
        PropertyFactory.circleStrokeColor("#FFFFFF"),
        PropertyFactory.circleStrokeWidth(2f)
    )
    style.addLayer(hazardCircleLayer)

    val hazardLabelLayer = SymbolLayer(
        GnaviWazeMapStyleBuilder.WAZE_HAZARD_LAYER_ID,
        GnaviWazeMapStyleBuilder.WAZE_HAZARD_SOURCE_ID
    ).withProperties(
        PropertyFactory.textField(Expression.get("label")),
        PropertyFactory.textColor("#FFFFFF"),
        PropertyFactory.textSize(11f),
        PropertyFactory.textHaloColor("#B71C1C"),
        PropertyFactory.textHaloWidth(1.5f),
        PropertyFactory.textOffset(arrayOf(0f, -1.8f)),
        PropertyFactory.textAllowOverlap(true),
        PropertyFactory.textIgnorePlacement(true)
    )
    style.addLayerAbove(hazardLabelLayer, GnaviWazeMapStyleBuilder.WAZE_HAZARD_CIRCLE_LAYER_ID)

    val vehicleSource = GeoJsonSource(
        GnaviWazeMapStyleBuilder.VEHICLE_SOURCE_ID,
        GnaviWazeMapStyleBuilder.buildVehiclePuckGeoJson(vehicleLat, vehicleLng, bearingDegrees)
    )
    style.addSource(vehicleSource)

    val vehicleHaloLayer = CircleLayer(
        GnaviWazeMapStyleBuilder.VEHICLE_HALO_LAYER_ID,
        GnaviWazeMapStyleBuilder.VEHICLE_SOURCE_ID
    ).withProperties(
        PropertyFactory.circleRadius(20f),
        PropertyFactory.circleColor("#1A73E8"),
        PropertyFactory.circleOpacity(0.24f),
        PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP)
    )
    style.addLayerAbove(vehicleHaloLayer, GnaviWazeMapStyleBuilder.WAZE_HAZARD_LAYER_ID)

    val vehicleCoreLayer = CircleLayer(
        GnaviWazeMapStyleBuilder.VEHICLE_CORE_LAYER_ID,
        GnaviWazeMapStyleBuilder.VEHICLE_SOURCE_ID
    ).withProperties(
        PropertyFactory.circleRadius(10f),
        PropertyFactory.circleColor("#1A73E8"),
        PropertyFactory.circleStrokeColor("#FFFFFF"),
        PropertyFactory.circleStrokeWidth(2.5f),
        PropertyFactory.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP)
    )
    style.addLayerAbove(vehicleCoreLayer, GnaviWazeMapStyleBuilder.VEHICLE_HALO_LAYER_ID)

    val vehicleArrowLayer = SymbolLayer(
        GnaviWazeMapStyleBuilder.VEHICLE_ARROW_LAYER_ID,
        GnaviWazeMapStyleBuilder.VEHICLE_SOURCE_ID
    ).withProperties(
        PropertyFactory.textField("▲"),
        PropertyFactory.textColor("#FFFFFF"),
        PropertyFactory.textSize(10f),
        PropertyFactory.textRotate(Expression.get("bearing")),
        PropertyFactory.textRotationAlignment(Property.TEXT_ROTATION_ALIGNMENT_MAP),
        PropertyFactory.textAllowOverlap(true),
        PropertyFactory.textIgnorePlacement(true)
    )
    style.addLayerAbove(vehicleArrowLayer, GnaviWazeMapStyleBuilder.VEHICLE_CORE_LAYER_ID)
}

@Composable
private fun FallbackStylizedGnaviMapCanvas(
    isNightAmoled: Boolean,
    hazardPins: List<MapHazardPin>,
    modifier: Modifier = Modifier
) {
    val bg = if (isNightAmoled) Color(0xFF0B1018) else Color(0xFFF8F4F0)
    val arterial = if (isNightAmoled) Color(0xFF1F2937) else Color(0xFFFDE293)
    val highway = if (isNightAmoled) Color(0xFF334155) else Color(0xFFF6AD55)
    val routeBlue = Color(0xFF1A73E8)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawLine(highway, Offset(0f, h * 0.62f), Offset(w, h * 0.34f), strokeWidth = 22f, cap = StrokeCap.Round)
            drawLine(arterial, Offset(w * 0.22f, 0f), Offset(w * 0.54f, h), strokeWidth = 14f)
            drawLine(arterial, Offset(w * 0.72f, 0f), Offset(w * 0.65f, h), strokeWidth = 12f)

            val routePath = Path().apply {
                moveTo(w * 0.44f, h * 0.90f)
                lineTo(w * 0.49f, h * 0.56f)
                lineTo(w * 0.56f, h * 0.44f)
                lineTo(w * 0.78f, h * 0.36f)
            }
            drawPath(routePath, Color(0xFF0D47A1), style = Stroke(width = 24f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(routePath, routeBlue, style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round))

            // Vehicle 3D puck
            drawCircle(Color.White, radius = 18f, center = Offset(w * 0.47f, h * 0.66f))
            drawCircle(routeBlue, radius = 12f, center = Offset(w * 0.47f, h * 0.66f))

            if (hazardPins.isNotEmpty()) {
                drawCircle(Color(0xFFD50000), radius = 16f, center = Offset(w * 0.60f, h * 0.42f))
                drawCircle(Color.White, radius = 16f, center = Offset(w * 0.60f, h * 0.42f), style = Stroke(width = 3f))
            }
        }
        Text(
            text = "OpenFreeMap Fallback Canvas",
            color = if (isNightAmoled) Color(0xFF9AA4B2) else Color(0xFF5F6368),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        )
    }
}
