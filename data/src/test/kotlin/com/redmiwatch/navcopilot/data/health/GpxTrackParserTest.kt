package com.redmiwatch.navcopilot.data.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class GpxTrackParserTest {

    @Test
    fun parsesGpx11TrackComputesDistanceSpeedsAndRoundTripsExport() {
        val sampleGpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="MiFitness">
              <trk>
                <name>Chạy sáng Võ Văn Kiệt</name>
                <trkseg>
                  <trkpt lat="10.7500" lon="106.6600">
                    <ele>5.0</ele>
                    <time>2026-12-26T00:00:00Z</time>
                  </trkpt>
                  <trkpt lat="10.7510" lon="106.6600">
                    <ele>5.5</ele>
                    <time>2026-12-26T00:00:20Z</time>
                  </trkpt>
                  <trkpt lat="10.7520" lon="106.6600">
                    <ele>6.0</ele>
                    <time>2026-12-26T00:00:40Z</time>
                  </trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val parsed = GpxTrackParser.parseGpxStream(
            inputStream = ByteArrayInputStream(sampleGpx.toByteArray(Charsets.UTF_8)),
            defaultTitle = "fallback.gpx",
            sessionId = "s_gpx_1"
        )

        assertEquals("s_gpx_1", parsed.sessionId)
        assertEquals("Chạy sáng Võ Văn Kiệt", parsed.title)
        assertEquals(3, parsed.points.size)
        // ~0.002 deg latitude is ~222m
        assertTrue("Unexpected distance ${parsed.totalDistanceMeters}", parsed.totalDistanceMeters in 200f..250f)
        // ~222m in 40s is ~20 km/h
        assertTrue("Unexpected avg speed ${parsed.avgSpeedKmh}", parsed.avgSpeedKmh in 16f..24f)
        assertTrue("Unexpected max speed ${parsed.maxSpeedKmh}", parsed.maxSpeedKmh in 16f..24f)
        assertEquals(5.0, parsed.points.first().altitudeMeters!!, 0.01)

        // Round-trip GPX 1.1 export
        val exportedXml = GpxTrackParser.exportToGpxXml(parsed)
        assertTrue(exportedXml.contains("version=\"1.1\""))
        val reparsed = GpxTrackParser.parseGpxStream(
            ByteArrayInputStream(exportedXml.toByteArray(Charsets.UTF_8)),
            "roundtrip.gpx"
        )
        assertEquals(3, reparsed.points.size)
        assertEquals(parsed.totalDistanceMeters, reparsed.totalDistanceMeters, 1.0f)
    }

    @Test
    fun handlesEmptyGpxSafely() {
        val empty = """<gpx version="1.1"><trk><name>Empty</name><trkseg/></trk></gpx>"""
        val track = GpxTrackParser.parseGpxStream(
            ByteArrayInputStream(empty.toByteArray(Charsets.UTF_8)),
            "empty.gpx"
        )
        assertEquals("Empty", track.title)
        assertEquals(0, track.points.size)
        assertEquals(0f, track.totalDistanceMeters, 0.01f)
        assertEquals(0f, track.avgSpeedKmh, 0.01f)
    }
}
