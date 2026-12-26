package com.redmiwatch.navcopilot.data.resolver

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

sealed interface ResolvedDestination {
    data class Coordinates(
        val lat: Double,
        val lng: Double,
        val label: String? = null
    ) : ResolvedDestination

    data class SearchQuery(val query: String) : ResolvedDestination
}

/**
 * Pure JVM-testable Zero-API resolver for Google Maps short-links, full URLs, geo: URIs,
 * raw coordinates, and Vietnamese natural-language queries (never uses android.net.Uri).
 */
class MapsShortLinkResolver(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private val EXTRACT_URL_REGEX = Regex("""https?://\S+""")
        private val RAW_LAT_LNG_REGEX =
            Regex("""(-?\d{1,2}\.\d{4,8})\s*,\s*(-?\d{1,3}\.\d{4,8})""")
        private val PIN_3D_4D_REGEX =
            Regex("""!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)""")
        private val VIEWPORT_AT_REGEX =
            Regex("""@(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)""")
        private val PLACE_PATH_REGEX =
            Regex("""/maps/(?:place|search)/([^/?#]+)""")
        private val SHORT_LINK_HOST_REGEX =
            Regex("""(?i)^(maps\.app\.goo\.gl|goo\.gl)$""")
        private const val MAX_REDIRECT_HOPS = 5
    }

    suspend fun resolveInput(rawText: String): ResolvedDestination = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return@withContext ResolvedDestination.SearchQuery("")

        // 1. Extract URL if text was copied from Zalo / Messenger / Gemini with extra words.
        val extractedUrl = EXTRACT_URL_REGEX.find(trimmed)?.value?.trimEnd(',', '.', ')', ']', '"', '\'')
        if (extractedUrl != null) {
            val host = extractedUrl.toHttpUrlOrNull()?.host.orEmpty()
            val expandedUrl = if (SHORT_LINK_HOST_REGEX.matches(host)) {
                expandShortUrl(extractedUrl) ?: extractedUrl
            } else {
                extractedUrl
            }
            parseExpandedGoogleMapsUrl(expandedUrl)?.let { return@withContext it }
        }

        // 2. Parse geo:lat,lng or geo:0,0?q=...
        if (trimmed.startsWith("geo:", ignoreCase = true)) {
            parseGeoUri(trimmed)?.let { return@withContext it }
        }

        // 3. Parse raw "lat, lng"
        RAW_LAT_LNG_REGEX.find(trimmed)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                return@withContext ResolvedDestination.Coordinates(lat!!, lng!!)
            }
        }

        // 4. Fallback: Vietnamese natural-language address/POI search.
        ResolvedDestination.SearchQuery(trimmed)
    }

    private fun expandShortUrl(startUrl: String): String? {
        var currentUrl = startUrl
        repeat(MAX_REDIRECT_HOPS) {
            val parsedCurrent = currentUrl.toHttpUrlOrNull() ?: return currentUrl
            val request = Request.Builder()
                .url(parsedCurrent)
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
                .header("Range", "bytes=0-0")
                .get()
                .build()

            val nextLocation = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (response.code in 300..399) {
                        response.header("Location")
                    } else {
                        null
                    }
                }
            }.getOrNull() ?: return currentUrl

            val resolvedUrl = parsedCurrent.resolve(nextLocation)?.toString() ?: nextLocation
            currentUrl = resolvedUrl

            val nextHost = currentUrl.toHttpUrlOrNull()?.host.orEmpty()
            if (!SHORT_LINK_HOST_REGEX.matches(nextHost)) {
                return currentUrl
            }
        }
        return currentUrl
    }

    internal fun parseExpandedGoogleMapsUrl(url: String): ResolvedDestination? {
        val label = PLACE_PATH_REGEX.find(url)?.groupValues?.getOrNull(1)?.let { encoded ->
            runCatching {
                URLDecoder.decode(encoded.replace('+', ' '), Charsets.UTF_8.name())
            }.getOrNull()?.takeIf { it.isNotBlank() }
        }

        // Priority 1: actual pin coordinates (!3d<lat>!4d<lng>) over viewport @lat,lng
        PIN_3D_4D_REGEX.findAll(url).lastOrNull()?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                return ResolvedDestination.Coordinates(lat!!, lng!!, label)
            }
        }

        // Priority 2: query parameters q / destination / daddr / query
        val httpUrl = url.toHttpUrlOrNull()
        val queryParam = httpUrl?.queryParameter("q")
            ?: httpUrl?.queryParameter("destination")
            ?: httpUrl?.queryParameter("daddr")
            ?: httpUrl?.queryParameter("query")

        if (!queryParam.isNullOrBlank()) {
            RAW_LAT_LNG_REGEX.find(queryParam)?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) {
                    return ResolvedDestination.Coordinates(lat!!, lng!!, label)
                }
            }
            return ResolvedDestination.SearchQuery(queryParam.trim())
        }

        // Priority 3: viewport @lat,lng (prefer place label when present)
        VIEWPORT_AT_REGEX.find(url)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                return if (!label.isNullOrBlank()) {
                    ResolvedDestination.SearchQuery(label)
                } else {
                    ResolvedDestination.Coordinates(lat!!, lng!!)
                }
            }
        }

        return label?.let { ResolvedDestination.SearchQuery(it) }
    }

    internal fun parseGeoUri(geoString: String): ResolvedDestination? {
        val ssp = geoString.substringAfter(':', missingDelimiterValue = "").trim()
        if (ssp.isEmpty()) return null

        val coordPart = ssp.substringBefore('?')
        val queryString = ssp.substringAfter('?', missingDelimiterValue = "")

        val qValue = queryString
            .split('&')
            .firstOrNull { it.startsWith("q=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.let { encoded ->
                runCatching {
                    URLDecoder.decode(encoded, Charsets.UTF_8.name())
                }.getOrDefault(encoded)
            }
            ?.trim()

        if (!qValue.isNullOrBlank()) {
            val labelMatch = Regex("""\(([^)]+)\)""").find(qValue)?.groupValues?.getOrNull(1)?.trim()
            RAW_LAT_LNG_REGEX.find(qValue)?.let { match ->
                val lat = match.groupValues[1].toDoubleOrNull()
                val lng = match.groupValues[2].toDoubleOrNull()
                if (isValidLatLng(lat, lng)) {
                    return ResolvedDestination.Coordinates(lat!!, lng!!, labelMatch ?: qValue)
                }
            }
            return ResolvedDestination.SearchQuery(qValue)
        }

        RAW_LAT_LNG_REGEX.find(coordPart)?.let { match ->
            val lat = match.groupValues[1].toDoubleOrNull()
            val lng = match.groupValues[2].toDoubleOrNull()
            if (isValidLatLng(lat, lng)) {
                return ResolvedDestination.Coordinates(lat!!, lng!!)
            }
        }
        return null
    }

    private fun isValidLatLng(lat: Double?, lng: Double?): Boolean =
        lat != null && lng != null && lat in -90.0..90.0 && lng in -180.0..180.0
}
