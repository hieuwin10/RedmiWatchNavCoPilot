package com.redmiwatch.navcopilot.routing

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.redmiwatch.navcopilot.MainActivity
import com.redmiwatch.navcopilot.core.contract.RideStartReason
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.model.TravelMode
import com.redmiwatch.navcopilot.data.resolver.MapsShortLinkResolver
import com.redmiwatch.navcopilot.data.resolver.ResolvedDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLEncoder

class ZeroApiRoutingEngine(
    private val appContext: Context,
    private val appScope: CoroutineScope,
    private val linkResolver: MapsShortLinkResolver,
    private val gatekeeper: WatchConnectionGatekeeper
) {
    companion object {
        const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
        const val EXTRA_PIP_COEXISTENCE_ACTIVE = "EXTRA_PIP_COEXISTENCE_ACTIVE"
        private const val PIP_RETURN_TO_HUD_DELAY_MS = 2_400L

        /** Pure JVM-testable builder for google.navigation: URI (default mode=l for Vietnam motorbikes). */
        fun buildGoogleNavigationUriString(
            resolved: ResolvedDestination,
            mode: TravelMode = TravelMode.TWO_WHEELER,
            avoidTolls: Boolean = false,
            avoidHighways: Boolean = false
        ): String {
            val qValue = when (resolved) {
                is ResolvedDestination.Coordinates -> "${resolved.lat},${resolved.lng}"
                is ResolvedDestination.SearchQuery -> URLEncoder.encode(resolved.query, Charsets.UTF_8.name())
            }
            val avoidFlags = buildString {
                if (avoidTolls) append('t')
                if (avoidHighways) append('h')
            }
            return buildString {
                append("google.navigation:q=").append(qValue)
                append("&mode=").append(mode.gmapsCode)
                if (avoidFlags.isNotEmpty()) {
                    append("&avoid=").append(avoidFlags)
                }
            }
        }

        fun buildWebMapsFallbackUrl(
            resolved: ResolvedDestination,
            mode: TravelMode = TravelMode.TWO_WHEELER
        ): String {
            val qValue = when (resolved) {
                is ResolvedDestination.Coordinates -> "${resolved.lat},${resolved.lng}"
                is ResolvedDestination.SearchQuery -> URLEncoder.encode(resolved.query, Charsets.UTF_8.name())
            }
            val travelMode = when (mode) {
                TravelMode.TWO_WHEELER -> "two-wheeler"
                TravelMode.CAR -> "driving"
                TravelMode.WALK -> "walking"
                TravelMode.BICYCLE -> "bicycling"
            }
            return "https://www.google.com/maps/dir/?api=1&destination=$qValue&travelmode=$travelMode"
        }

        fun buildWazeUriString(resolved: ResolvedDestination): String = when (resolved) {
            is ResolvedDestination.Coordinates -> "waze://?ll=${resolved.lat},${resolved.lng}&navigate=yes"
            is ResolvedDestination.SearchQuery ->
                "waze://?q=${URLEncoder.encode(resolved.query, Charsets.UTF_8.name())}&navigate=yes"
        }
    }

    suspend fun startZeroApiNavigation(
        rawDestinationInput: String,
        mode: TravelMode = TravelMode.TWO_WHEELER,
        avoidTolls: Boolean = false,
        avoidHighways: Boolean = false,
        autoReturnToHudWithPip: Boolean = true,
        targetCoordinatesTracker: ((Double, Double) -> Unit)? = null
    ): Result<Uri> = runCatching {
        val resolved = linkResolver.resolveInput(rawDestinationInput)
        if (resolved is ResolvedDestination.Coordinates) {
            targetCoordinatesTracker?.invoke(resolved.lat, resolved.lng)
        }

        val navUriString = buildGoogleNavigationUriString(
            resolved = resolved,
            mode = mode,
            avoidTolls = avoidTolls,
            avoidHighways = avoidHighways
        )
        val navUri = Uri.parse(navUriString)

        gatekeeper.requestStartRide(RideStartReason.ZERO_API_HUD_LAUNCH)

        val mapsIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (mapsIntent.resolveActivity(appContext.packageManager) != null) {
            appContext.startActivity(mapsIntent)
        } else {
            val webFallback = Uri.parse(buildWebMapsFallbackUrl(resolved, mode))
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW, webFallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        if (autoReturnToHudWithPip) {
            appScope.launch {
                delay(PIP_RETURN_TO_HUD_DELAY_MS)
                val bringHudFront = Intent(appContext, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    putExtra(EXTRA_PIP_COEXISTENCE_ACTIVE, true)
                }
                runCatching { appContext.startActivity(bringHudFront) }
            }
        }

        navUri
    }

    suspend fun handoffToWazeOrMod(
        rawDestinationInput: String,
        detectedWazePackage: String? = null
    ): Result<String> = runCatching {
        val resolved = linkResolver.resolveInput(rawDestinationInput)
        val wazeUriString = buildWazeUriString(resolved)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(wazeUriString)).apply {
            if (!detectedWazePackage.isNullOrBlank()) {
                setPackage(detectedWazePackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        wazeUriString
    }
}
