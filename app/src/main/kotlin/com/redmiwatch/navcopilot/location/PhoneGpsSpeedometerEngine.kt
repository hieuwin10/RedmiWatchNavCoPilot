package com.redmiwatch.navcopilot.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.redmiwatch.navcopilot.core.model.SpeedTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class GpsSample(
    val latitude: Double,
    val longitude: Double,
    val speedMps: Float?,
    val accuracyMeters: Float,
    val bearingDegrees: Float?,
    val timestampEpochMs: Long
)

class PhoneGpsSpeedometerEngine(
    private val context: Context? = null,
    private val speedLimitProviderKmh: () -> Int,
    private val dynamicSpeedLimitProviderKmh: () -> Int? = { null },
    private val onOverspeedAlertTriggered: (SpeedTelemetry) -> Unit = {},
    private val onDestinationProximityReached: () -> Unit = {}
) {
    companion object {
        const val MIN_MOVING_SPEED_MPS = 0.50f
        const val MAX_ACCEPTABLE_ACCURACY_M = 28.0f
        const val EMA_ALPHA = 0.65f
        const val OVERSPEED_CLEAR_HYSTERESIS_KMH = 3
        const val OVERSPEED_ALERT_COOLDOWN_MS = 15_000L
        const val ARRIVAL_RADIUS_METERS = 25.0f
        const val ARRIVAL_DWELL_MS = 15_000L
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        /** Pure JVM Haversine distance formula so proximity checks run cleanly in unit tests. */
        fun haversineDistanceMeters(
            lat1: Double,
            lng1: Double,
            lat2: Double,
            lng2: Double
        ): Float {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLng = Math.toRadians(lng2 - lng1)
            val rLat1 = Math.toRadians(lat1)
            val rLat2 = Math.toRadians(lat2)
            val a = sin(dLat / 2.0).pow(2) +
                cos(rLat1) * cos(rLat2) * sin(dLng / 2.0).pow(2)
            val c = 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
            return (EARTH_RADIUS_METERS * c).toFloat()
        }
    }

    private val fusedClient: FusedLocationProviderClient? by lazy {
        context?.let { runCatching { LocationServices.getFusedLocationProviderClient(it) }.getOrNull() }
    }

    private val locationManager: LocationManager? by lazy {
        context?.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    private val _telemetry = MutableStateFlow<SpeedTelemetry?>(null)
    val telemetry: StateFlow<SpeedTelemetry?> = _telemetry.asStateFlow()

    private var smoothedSpeedMps = 0f
    private var consecutiveOverspeedSamples = 0
    private var isCurrentlyOverspeed = false
    private var lastOverspeedAlertEpochMs = 0L

    private var targetDestinationLat: Double? = null
    private var targetDestinationLng: Double? = null
    private var enteredArrivalZoneSinceMs: Long? = null
    private var isRunningFused = false
    private var isRunningLegacy = false

    private val fusedCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            processLocationSample(loc)
        }
    }

    private val legacyListener = LocationListener { loc ->
        processLocationSample(loc)
    }

    fun setTargetDestination(lat: Double?, lng: Double?) {
        targetDestinationLat = lat
        targetDestinationLng = lng
        enteredArrivalZoneSinceMs = null
    }

    @SuppressLint("MissingPermission")
    fun startSpeedometer() {
        if (isRunningFused || isRunningLegacy) return
        val client = fusedClient
        if (client != null) {
            val started = runCatching {
                val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L)
                    .setMinUpdateIntervalMillis(500L)
                    .setWaitForAccurateLocation(false)
                    .build()
                client.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
                isRunningFused = true
            }.isSuccess
            if (started) return
        }

        val lm = locationManager ?: return
        runCatching {
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                1_000L,
                0f,
                legacyListener,
                Looper.getMainLooper()
            )
            isRunningLegacy = true
        }
    }

    fun stopSpeedometerImmediate() {
        if (isRunningFused) {
            runCatching { fusedClient?.removeLocationUpdates(fusedCallback) }
            isRunningFused = false
        }
        if (isRunningLegacy) {
            runCatching { locationManager?.removeUpdates(legacyListener) }
            isRunningLegacy = false
        }
        resetState()
    }

    fun resetState() {
        smoothedSpeedMps = 0f
        consecutiveOverspeedSamples = 0
        isCurrentlyOverspeed = false
        lastOverspeedAlertEpochMs = 0L
        enteredArrivalZoneSinceMs = null
        _telemetry.value = null
    }

    fun processLocationSample(loc: Location) {
        processGpsSample(
            GpsSample(
                latitude = loc.latitude,
                longitude = loc.longitude,
                speedMps = if (loc.hasSpeed()) loc.speed else null,
                accuracyMeters = loc.accuracy,
                bearingDegrees = if (loc.hasBearing()) loc.bearing else null,
                timestampEpochMs = if (loc.time > 0L) loc.time else System.currentTimeMillis()
            )
        )
    }

    fun processGpsSample(sample: GpsSample) {
        val rawMps = when {
            sample.accuracyMeters > MAX_ACCEPTABLE_ACCURACY_M -> 0f
            sample.speedMps == null -> 0f
            sample.speedMps < MIN_MOVING_SPEED_MPS -> 0f
            else -> sample.speedMps
        }

        smoothedSpeedMps = when {
            rawMps == 0f -> 0f
            smoothedSpeedMps == 0f -> rawMps
            else -> (EMA_ALPHA * rawMps) + ((1f - EMA_ALPHA) * smoothedSpeedMps)
        }

        val speedKmh = (smoothedSpeedMps * 3.6f).roundToInt()
        val configuredLimitKmh = speedLimitProviderKmh()
        val dynamicLimitKmh = dynamicSpeedLimitProviderKmh()
        val effectiveLimitKmh = dynamicLimitKmh ?: configuredLimitKmh

        if (effectiveLimitKmh > 0 && speedKmh > effectiveLimitKmh) {
            consecutiveOverspeedSamples++
            if (consecutiveOverspeedSamples >= 2) {
                isCurrentlyOverspeed = true
            }
        } else if (speedKmh <= (effectiveLimitKmh - OVERSPEED_CLEAR_HYSTERESIS_KMH)) {
            consecutiveOverspeedSamples = 0
            isCurrentlyOverspeed = false
        }

        val telemetrySample = SpeedTelemetry(
            speedKmh = speedKmh,
            rawSpeedMps = rawMps,
            configuredLimitKmh = configuredLimitKmh,
            dynamicLimitKmh = dynamicLimitKmh,
            isOverspeed = isCurrentlyOverspeed,
            latitude = sample.latitude,
            longitude = sample.longitude,
            bearingDegrees = sample.bearingDegrees ?: 0f,
            horizontalAccuracyMeters = sample.accuracyMeters,
            timestampEpochMs = sample.timestampEpochMs
        )
        _telemetry.value = telemetrySample

        val now = sample.timestampEpochMs
        if (isCurrentlyOverspeed &&
            (lastOverspeedAlertEpochMs == 0L || now - lastOverspeedAlertEpochMs >= OVERSPEED_ALERT_COOLDOWN_MS)
        ) {
            lastOverspeedAlertEpochMs = now
            onOverspeedAlertTriggered(telemetrySample)
        }

        val destLat = targetDestinationLat
        val destLng = targetDestinationLng
        if (destLat != null && destLng != null) {
            val distanceMeters = haversineDistanceMeters(sample.latitude, sample.longitude, destLat, destLng)
            if (distanceMeters <= ARRIVAL_RADIUS_METERS) {
                val enteredAt = enteredArrivalZoneSinceMs ?: now.also { enteredArrivalZoneSinceMs = it }
                if (now - enteredAt >= ARRIVAL_DWELL_MS) {
                    targetDestinationLat = null
                    targetDestinationLng = null
                    enteredArrivalZoneSinceMs = null
                    onDestinationProximityReached()
                }
            } else {
                enteredArrivalZoneSinceMs = null
            }
        }
    }

    /** Bench-test helper for TC-08 (e.g., 68/50 km/h overspeed flash). */
    fun injectSimulatedSpeedKmh(
        speedKmh: Int,
        limitOverrideKmh: Int? = null,
        lat: Double = 10.7596,
        lng: Double = 106.6859,
        bearingDegrees: Float = 52f
    ) {
        val mps = speedKmh.coerceAtLeast(0) / 3.6f
        val configured = speedLimitProviderKmh()
        val effective = limitOverrideKmh ?: dynamicSpeedLimitProviderKmh() ?: configured
        val overspeed = effective > 0 && speedKmh > effective
        smoothedSpeedMps = mps
        consecutiveOverspeedSamples = if (overspeed) 2 else 0
        isCurrentlyOverspeed = overspeed

        val sample = SpeedTelemetry(
            speedKmh = speedKmh.coerceAtLeast(0),
            rawSpeedMps = mps,
            configuredLimitKmh = configured,
            dynamicLimitKmh = limitOverrideKmh,
            isOverspeed = overspeed,
            latitude = lat,
            longitude = lng,
            bearingDegrees = bearingDegrees,
            horizontalAccuracyMeters = 3.0f,
            timestampEpochMs = System.currentTimeMillis()
        )
        _telemetry.value = sample
        if (overspeed) {
            onOverspeedAlertTriggered(sample)
        }
    }
}
