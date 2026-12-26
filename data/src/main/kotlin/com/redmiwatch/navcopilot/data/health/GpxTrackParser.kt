package com.redmiwatch.navcopilot.data.health

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.time.Instant
import java.util.Locale
import javax.xml.parsers.SAXParserFactory
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-JVM GPX 1.0/1.1 parser, Haversine metrics calculator, and GPX 1.1 XML exporter
 * for Redmi Watch 5 Lite standalone 5-GNSS workout tracks.
 */
object GpxTrackParser {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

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

    fun parseGpxStream(
        inputStream: InputStream,
        defaultTitle: String,
        sessionId: String = "gpx_${System.currentTimeMillis()}"
    ): ImportedWatchWorkoutTrack {
        val rawNodes = mutableListOf<Triple<Double, Double, Pair<Double?, Long>>>()
        var trackName = defaultTitle

        val handler = object : DefaultHandler() {
            private var insideTrkPt = false
            private var currentTag = ""
            private val textBuf = StringBuilder()
            private var curLat: Double? = null
            private var curLon: Double? = null
            private var curEle: Double? = null
            private var curTimeMs: Long = 0L

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty()).substringAfterLast(':')
                currentTag = tag.lowercase(Locale.US)
                textBuf.setLength(0)
                if (currentTag == "trkpt") {
                    insideTrkPt = true
                    curLat = attributes?.getValue("lat")?.toDoubleOrNull()
                    curLon = attributes?.getValue("lon")?.toDoubleOrNull()
                    curEle = null
                    curTimeMs = 0L
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                textBuf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = (localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty())
                    .substringAfterLast(':')
                    .lowercase(Locale.US)
                val value = textBuf.toString().trim()
                if (value.isNotEmpty()) {
                    if (!insideTrkPt && tag == "name") {
                        trackName = value
                    } else if (insideTrkPt) {
                        when (tag) {
                            "ele" -> curEle = value.toDoubleOrNull()
                            "time" -> curTimeMs = runCatching { Instant.parse(value).toEpochMilli() }.getOrDefault(0L)
                        }
                    }
                }
                if (tag == "trkpt") {
                    val lat = curLat
                    val lon = curLon
                    if (lat != null && lon != null) {
                        rawNodes.add(Triple(lat, lon, curEle to curTimeMs))
                    }
                    insideTrkPt = false
                }
                currentTag = ""
                textBuf.setLength(0)
            }
        }

        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = false
            // Disable external entities for safe local GPX parsing
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        factory.newSAXParser().parse(inputStream, handler)

        return computeMetricsFromRawNodes(
            sessionId = sessionId,
            title = trackName,
            sourcePackage = "gpx.import",
            nodes = rawNodes
        )
    }

    fun computeMetricsFromRawNodes(
        sessionId: String,
        title: String,
        sourcePackage: String,
        nodes: List<Triple<Double, Double, Pair<Double?, Long>>>,
        fallbackStartMs: Long = 0L,
        fallbackEndMs: Long = 0L
    ): ImportedWatchWorkoutTrack {
        var totalDistM = 0f
        var maxKmh = 0f
        val points = ArrayList<WatchGnssPoint>(nodes.size)

        nodes.forEachIndexed { idx, (lat, lon, eleAndTime) ->
            val (ele, ts) = eleAndTime
            var segSpeedKmh = 0f
            if (idx > 0) {
                val (prevLat, prevLon, prevEleTime) = nodes[idx - 1]
                val segDist = haversineDistanceMeters(prevLat, prevLon, lat, lon)
                totalDistM += segDist
                val dtSec = (ts - prevEleTime.second) / 1000.0f
                if (dtSec > 0.2f) {
                    segSpeedKmh = (segDist / dtSec) * 3.6f
                    if (segSpeedKmh in 0f..180f && segSpeedKmh > maxKmh) {
                        maxKmh = segSpeedKmh
                    }
                }
            }
            points.add(
                WatchGnssPoint(
                    latitude = lat,
                    longitude = lon,
                    altitudeMeters = ele,
                    timestampEpochMs = ts,
                    computedSpeedKmh = segSpeedKmh
                )
            )
        }

        val startMs = points.firstOrNull()?.timestampEpochMs?.takeIf { it > 0L } ?: fallbackStartMs
        val endMs = points.lastOrNull()?.timestampEpochMs?.takeIf { it > 0L } ?: fallbackEndMs
        val avgKmh = if (endMs > startMs) {
            val hours = ((endMs - startMs) / 3_600_000.0f).coerceAtLeast(0.0001f)
            (totalDistM / 1000f) / hours
        } else {
            0f
        }

        return ImportedWatchWorkoutTrack(
            sessionId = sessionId,
            title = title,
            sourcePackage = sourcePackage,
            startTimeEpochMs = startMs,
            endTimeEpochMs = endMs,
            totalDistanceMeters = totalDistM,
            maxSpeedKmh = maxKmh,
            avgSpeedKmh = avgKmh,
            points = points
        )
    }

    fun exportToGpxXml(track: ImportedWatchWorkoutTrack): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<gpx version="1.1" creator="RedmiWatchNavCoPilot" xmlns="http://www.topografix.com/GPX/1/1">""")
        sb.appendLine("  <trk>")
        sb.appendLine("    <name>${escapeXml(track.title)}</name>")
        sb.appendLine("    <trkseg>")
        for (p in track.points) {
            sb.appendLine(String.format(Locale.US, """      <trkpt lat="%.7f" lon="%.7f">""", p.latitude, p.longitude))
            p.altitudeMeters?.let { ele ->
                sb.appendLine(String.format(Locale.US, "        <ele>%.1f</ele>", ele))
            }
            if (p.timestampEpochMs > 0L) {
                sb.appendLine("        <time>${Instant.ofEpochMilli(p.timestampEpochMs)}</time>")
            }
            sb.appendLine("      </trkpt>")
        }
        sb.appendLine("    </trkseg>")
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    private fun escapeXml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
