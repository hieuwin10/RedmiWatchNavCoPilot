package com.redmiwatch.navcopilot.watchrender.layer2

import com.redmiwatch.navcopilot.core.model.ManeuverType
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.roundToInt

/**
 * Pure-JVM compact KB vector route codec (origin Int32 + delta Int16 lat/lng + Deflate).
 * Compresses a ~300-point 20km navigation polyline + maneuver index list down to ~1-3 KB.
 */
object CompactVectorRouteCodec {
    private const val MAGIC = "RWVR"
    private const val VERSION: Byte = 1
    private const val COORD_SCALE = 100_000.0 // ~1.1m resolution at equator

    fun encodeRouteToKb(
        points: List<GeoPoint>,
        maneuvers: List<Pair<Int, ManeuverType>> = emptyList()
    ): ByteArray {
        if (points.isEmpty()) return ByteArray(0)
        val raw = ByteArrayOutputStream()
        val header = ByteBuffer.allocate(4 + 1 + 2 + 2 + 8).order(ByteOrder.LITTLE_ENDIAN)
        header.put(MAGIC.toByteArray(Charsets.US_ASCII))
        header.put(VERSION)
        header.putShort(points.size.coerceAtMost(65535).toShort())
        header.putShort(maneuvers.size.coerceAtMost(1024).toShort())

        val count = points.size.coerceAtMost(65535)
        var prevLatE5 = (points[0].lat * COORD_SCALE).roundToInt()
        var prevLngE5 = (points[0].lng * COORD_SCALE).roundToInt()
        header.putInt(prevLatE5)
        header.putInt(prevLngE5)
        raw.write(header.array())

        val deltaBuf = ByteBuffer.allocate((count - 1) * 4 + maneuvers.size.coerceAtMost(1024) * 3)
            .order(ByteOrder.LITTLE_ENDIAN)
        for (i in 1 until count) {
            val latE5 = (points[i].lat * COORD_SCALE).roundToInt()
            val lngE5 = (points[i].lng * COORD_SCALE).roundToInt()
            val dLat = (latE5 - prevLatE5).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            val dLng = (lngE5 - prevLngE5).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            deltaBuf.putShort(dLat.toShort())
            deltaBuf.putShort(dLng.toShort())
            prevLatE5 += dLat
            prevLngE5 += dLng
        }
        val mCount = maneuvers.size.coerceAtMost(1024)
        for (i in 0 until mCount) {
            val (idx, type) = maneuvers[i]
            deltaBuf.putShort(idx.coerceIn(0, 65535).toShort())
            deltaBuf.put(type.ordinal.coerceIn(0, 255).toByte())
        }
        raw.write(deltaBuf.array())

        val input = raw.toByteArray()
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        val out = ByteArrayOutputStream()
        try {
            deflater.setInput(input)
            deflater.finish()
            val chunk = ByteArray(1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(chunk)
                if (n > 0) out.write(chunk, 0, n)
            }
        } finally {
            deflater.end()
        }
        return out.toByteArray()
    }

    fun decodeRouteFromKb(compressed: ByteArray): Pair<List<GeoPoint>, List<Pair<Int, ManeuverType>>>? {
        if (compressed.isEmpty()) return null
        val inflater = Inflater()
        val out = ByteArrayOutputStream()
        val inflatedBytes = try {
            inflater.setInput(compressed)
            val chunk = ByteArray(2048)
            while (!inflater.finished()) {
                val n = inflater.inflate(chunk)
                if (n > 0) out.write(chunk, 0, n)
                else if (inflater.needsInput() || inflater.needsDictionary()) break
            }
            out.toByteArray()
        } catch (_: Exception) {
            return null
        } finally {
            inflater.end()
        }

        if (inflatedBytes.size < 17) return null
        val buf = ByteBuffer.wrap(inflatedBytes).order(ByteOrder.LITTLE_ENDIAN)
        val magicBytes = ByteArray(4)
        buf.get(magicBytes)
        if (String(magicBytes, Charsets.US_ASCII) != MAGIC) return null
        val ver = buf.get()
        if (ver != VERSION) return null
        val pointCount = buf.getShort().toInt() and 0xFFFF
        val maneuverCount = buf.getShort().toInt() and 0xFFFF
        if (pointCount <= 0) return emptyList<GeoPoint>() to emptyList()

        val expectedMin = 17 + (pointCount - 1) * 4 + maneuverCount * 3
        if (inflatedBytes.size < expectedMin) return null

        var latE5 = buf.getInt()
        var lngE5 = buf.getInt()
        val points = ArrayList<GeoPoint>(pointCount)
        points.add(GeoPoint(latE5 / COORD_SCALE, lngE5 / COORD_SCALE))
        for (i in 1 until pointCount) {
            latE5 += buf.getShort().toInt()
            lngE5 += buf.getShort().toInt()
            points.add(GeoPoint(latE5 / COORD_SCALE, lngE5 / COORD_SCALE))
        }
        val maneuvers = ArrayList<Pair<Int, ManeuverType>>(maneuverCount)
        val entries = ManeuverType.entries
        for (i in 0 until maneuverCount) {
            val idx = buf.getShort().toInt() and 0xFFFF
            val ord = buf.get().toInt() and 0xFF
            val type = entries.getOrNull(ord) ?: ManeuverType.UNKNOWN
            maneuvers.add(idx to type)
        }
        return points to maneuvers
    }
}
