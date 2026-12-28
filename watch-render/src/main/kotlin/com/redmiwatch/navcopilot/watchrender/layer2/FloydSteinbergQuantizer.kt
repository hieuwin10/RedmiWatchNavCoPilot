package com.redmiwatch.navcopilot.watchrender.layer2

import com.redmiwatch.navcopilot.core.model.RawRgbaBitmap
import com.redmiwatch.navcopilot.core.model.WatchCompressionPreset
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.roundToInt

/**
 * Indexed 240-color palette image prepared for Gen2 Redmi Watch 5 Lite `.bin` packaging.
 * Palette quantization and Gen2 `DeviceType = 3652` experimental container inspired by
 * `quanbt4567/watch5-super-hub` (MIT License).
 */
data class QuantizedIndexedImage(
    val width: Int,
    val height: Int,
    val paletteRgb: IntArray,
    val indices: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QuantizedIndexedImage) return false
        return width == other.width &&
            height == other.height &&
            paletteRgb.contentEquals(other.paletteRgb) &&
            indices.contentEquals(other.indices)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + paletteRgb.contentHashCode()
        result = 31 * result + indices.contentHashCode()
        return result
    }
}

data class Gen2BinHeader(
    val magic: String,
    val deviceType: Int,
    val version: Int,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val paletteSize: Int,
    val payloadCrc32: Long
)

data class CompactWatchBinHeader(
    val magic: String,
    val deviceType: Int,
    val version: Int,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val paletteSize: Int,
    val flags: Int,
    val uncompressedBytes: Int,
    val payloadCrc32: Long
)

data class CompactWatchBinResult(
    val bytes: ByteArray,
    val rawRgbaBytes: Int,
    val legacyV2Bytes: Int,
    val compressedBytes: Int,
    val preset: WatchCompressionPreset,
    val crc32Ok: Boolean
) {
    val savedPercentVsV2: Int
        get() = if (legacyV2Bytes <= 0) 0 else (((legacyV2Bytes - compressedBytes) * 100f) / legacyV2Bytes).roundToInt().coerceIn(0, 99)

    val sizeKbFormatted: String
        get() = String.format(Locale.US, "%.1f KB", compressedBytes / 1024f)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CompactWatchBinResult) return false
        return bytes.contentEquals(other.bytes) &&
            rawRgbaBytes == other.rawRgbaBytes &&
            legacyV2Bytes == other.legacyV2Bytes &&
            compressedBytes == other.compressedBytes &&
            preset == other.preset &&
            crc32Ok == other.crc32Ok
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + rawRgbaBytes
        result = 31 * result + legacyV2Bytes
        result = 31 * result + compressedBytes
        result = 31 * result + preset.hashCode()
        result = 31 * result + crc32Ok.hashCode()
        return result
    }
}

/**
 * Pure-JVM deterministic 240-color Floyd-Steinberg error-diffusion quantizer tuned for
 * Google Maps x Gnavi x Waze Mod AMOLED palettes.
 */
object FloydSteinbergQuantizer {
    const val MAX_COLORS = 240

    private val anchorColorsRgb: IntArray = intArrayOf(
        0x0B101B, // Night AMOLED map bg
        0x121822, // Night maneuver card bg
        0x1E293B, // Night minor road
        0x334155, // Night major road
        0x475569, // Night major border
        0xF6F2EC, // Day Google Maps bg
        0xFDE293, // Day major road fill
        0xF6AD55, // Day major road border
        0x1A73E8, // Google Maps route blue
        0x0D47A1, // Route blue border
        0x0E6245, // Gnavi emerald day card
        0x00E676, // Progress emerald green
        0x34A853, // Classic green / GPS dot
        0x00E5FF, // Progress cyan
        0xDC2626, // Waze hazard pill
        0xE53935, // Speed limit ring
        0xFF1744, // Overspeed alert red
        0x1C1C20, // Dark surface card
        0x2A2B32, // Street pill bg
        0x94A3B8, // Muted label gray
        0xCBD5E1, // Secondary text gray
        0xFFFFFF, // Pure white
        0x000000, // Pure black
        0xFFB300  // Amber warning
    )

    /** Deterministic 240-color palette: 24 Gnavi/Waze anchor colors + 216 uniform 6x6x6 RGB cube colors. */
    val palette240: IntArray by lazy {
        val list = ArrayList<Int>(MAX_COLORS)
        anchorColorsRgb.forEach { list.add(it and 0xFFFFFF) }
        val steps = intArrayOf(0, 51, 102, 153, 204, 255)
        for (r in steps) {
            for (g in steps) {
                for (b in steps) {
                    if (list.size >= MAX_COLORS) break
                    list.add((r shl 16) or (g shl 8) or b)
                }
            }
        }
        list.toIntArray()
    }

    /** High-contrast 16-color flat palette tuned for ~10-22 KB Gnavi/Waze AMOLED/Day maps. */
    val palette16: IntArray = intArrayOf(
        0x000000, // Pure black AMOLED
        0x0B101B, // Night map bg
        0x121822, // Night card / grid
        0x1E293B, // Minor road night
        0x334155, // Major road night
        0xF6F2EC, // Day map bg
        0xFDE293, // Day major road
        0x0E6245, // Gnavi emerald header
        0x1A73E8, // Google route blue
        0x0D47A1, // Route border dark blue
        0x00E676, // Emerald progress / free-drive
        0x22D3EE, // Cyan highlight / route core
        0xDC2626, // Hazard / limit red
        0xFACC15, // High-contrast amber warning
        0x94A3B8, // Secondary muted gray
        0xFFFFFF  // Pure white text / icons
    )

    /** Crisp 32-color flat palette: 24 anchor colors + 8 intermediate UI/road tones. */
    val palette32: IntArray = (anchorColorsRgb + intArrayOf(
        0x131C2B, // Night grid subtle
        0xE6DFD5, // Day grid subtle
        0x22D3EE, // Cyan route core
        0xB45309, // High-contrast amber header
        0xFACC15, // Sunny amber route core
        0x134E4A, // Free-drive ring
        0x475569, // Slate border
        0xF1F5F9  // Soft white surface
    )).distinct().take(32).toIntArray()

    /**
     * Dither-free nearest-color quantization so solid map blocks compress dramatically under Deflate.
     */
    fun quantizeFlat(rgba: RawRgbaBitmap, maxColors: Int = 32): QuantizedIndexedImage {
        val w = rgba.width.coerceAtLeast(1)
        val h = rgba.height.coerceAtLeast(1)
        val count = w * h
        val pal = if (maxColors <= 16) palette16 else palette32
        val indices = ByteArray(count)
        for (i in 0 until count) {
            val c = if (i < rgba.pixels.size) rgba.pixels[i] else 0xFF000000.toInt()
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            indices[i] = findNearestPaletteIndex(r, g, b, pal).toByte()
        }
        return QuantizedIndexedImage(w, h, pal.copyOf(), indices)
    }

    fun quantize240(rgba: RawRgbaBitmap): QuantizedIndexedImage {
        val w = rgba.width.coerceAtLeast(1)
        val h = rgba.height.coerceAtLeast(1)
        val count = w * h
        val pal = palette240

        val rBuf = FloatArray(count)
        val gBuf = FloatArray(count)
        val bBuf = FloatArray(count)

        for (i in 0 until count) {
            val c = if (i < rgba.pixels.size) rgba.pixels[i] else 0xFF000000.toInt()
            rBuf[i] = ((c ushr 16) and 0xFF).toFloat()
            gBuf[i] = ((c ushr 8) and 0xFF).toFloat()
            bBuf[i] = (c and 0xFF).toFloat()
        }

        val indices = ByteArray(count)
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val idx = rowOffset + x
                val oldR = rBuf[idx].coerceIn(0f, 255f)
                val oldG = gBuf[idx].coerceIn(0f, 255f)
                val oldB = bBuf[idx].coerceIn(0f, 255f)

                val pIdx = findNearestPaletteIndex(oldR.roundToInt(), oldG.roundToInt(), oldB.roundToInt(), pal)
                indices[idx] = pIdx.toByte()

                val chosen = pal[pIdx]
                val newR = (chosen ushr 16) and 0xFF
                val newG = (chosen ushr 8) and 0xFF
                val newB = chosen and 0xFF

                val errR = oldR - newR
                val errG = oldG - newG
                val errB = oldB - newB

                if (x + 1 < w) {
                    diffuse(rBuf, gBuf, bBuf, idx + 1, errR, errG, errB, 7f / 16f)
                }
                if (y + 1 < h) {
                    val down = idx + w
                    if (x > 0) diffuse(rBuf, gBuf, bBuf, down - 1, errR, errG, errB, 3f / 16f)
                    diffuse(rBuf, gBuf, bBuf, down, errR, errG, errB, 5f / 16f)
                    if (x + 1 < w) diffuse(rBuf, gBuf, bBuf, down + 1, errR, errG, errB, 1f / 16f)
                }
            }
        }
        return QuantizedIndexedImage(w, h, pal.copyOf(), indices)
    }

    private fun diffuse(
        rBuf: FloatArray,
        gBuf: FloatArray,
        bBuf: FloatArray,
        idx: Int,
        errR: Float,
        errG: Float,
        errB: Float,
        weight: Float
    ) {
        rBuf[idx] = (rBuf[idx] + errR * weight).coerceIn(0f, 255f)
        gBuf[idx] = (gBuf[idx] + errG * weight).coerceIn(0f, 255f)
        bBuf[idx] = (bBuf[idx] + errB * weight).coerceIn(0f, 255f)
    }

    private fun findNearestPaletteIndex(r: Int, g: Int, b: Int, palette: IntArray): Int {
        var bestIdx = 0
        var bestDist = Int.MAX_VALUE
        for (i in palette.indices) {
            val c = palette[i]
            val pr = (c ushr 16) and 0xFF
            val pg = (c ushr 8) and 0xFF
            val pb = c and 0xFF
            val dr = r - pr
            val dg = g - pg
            val db = b - pb
            // Weighted perceptual RGB squared distance
            val dist = dr * dr * 3 + dg * dg * 4 + db * db * 2
            if (dist < bestDist) {
                bestDist = dist
                bestIdx = i
                if (dist == 0) break
            }
        }
        return bestIdx
    }
}

/**
 * Experimental Gen2 Watchface `.bin` container packager for Redmi Watch 5 Lite (`DeviceType = 3652`).
 * Header layout (22 bytes, little-endian):
 *   [0..3]   ASCII magic "RW5L"
 *   [4..7]   deviceType (uint32 = 3652)
 *   [8..9]   formatVersion (uint16 = 2)
 *   [10..11] width (uint16)
 *   [12..13] height (uint16)
 *   [14..15] rotationDegrees (uint16)
 *   [16..17] paletteSize (uint16, max 240)
 *   [18..21] payloadCrc32 (uint32)
 */
object Gen2WatchfaceBinPackager {
    const val DEVICE_TYPE_REDMI_WATCH_5_LITE = 3652
    const val MAGIC_HEADER = "RW5L"
    const val FORMAT_VERSION = 2
    const val HEADER_BYTES = 22

    fun packExperimentalBin(
        image: QuantizedIndexedImage,
        rotationDegrees: Int = 0
    ): ByteArray {
        val palSize = image.paletteRgb.size.coerceAtMost(FloydSteinbergQuantizer.MAX_COLORS)
        val payloadSize = palSize * 3 + image.indices.size
        val payload = ByteArray(payloadSize)
        var off = 0
        for (i in 0 until palSize) {
            val rgb = image.paletteRgb[i]
            payload[off++] = ((rgb ushr 16) and 0xFF).toByte()
            payload[off++] = ((rgb ushr 8) and 0xFF).toByte()
            payload[off++] = (rgb and 0xFF).toByte()
        }
        System.arraycopy(image.indices, 0, payload, off, image.indices.size)

        val crc = CRC32().apply { update(payload) }.value

        val buf = ByteBuffer.allocate(HEADER_BYTES + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(MAGIC_HEADER.toByteArray(Charsets.US_ASCII))
        buf.putInt(DEVICE_TYPE_REDMI_WATCH_5_LITE)
        buf.putShort(FORMAT_VERSION.toShort())
        buf.putShort(image.width.toShort())
        buf.putShort(image.height.toShort())
        buf.putShort((((rotationDegrees % 360) + 360) % 360).toShort())
        buf.putShort(palSize.toShort())
        buf.putInt(crc.toInt())
        buf.put(payload)
        return buf.array()
    }

    fun parseAndVerifyHeader(binBytes: ByteArray): Gen2BinHeader? {
        if (binBytes.size < HEADER_BYTES) return null
        val buf = ByteBuffer.wrap(binBytes).order(ByteOrder.LITTLE_ENDIAN)
        val magicBytes = ByteArray(4)
        buf.get(magicBytes)
        val magic = String(magicBytes, Charsets.US_ASCII)
        if (magic != MAGIC_HEADER) return null

        val deviceType = buf.getInt()
        val version = buf.getShort().toInt() and 0xFFFF
        val width = buf.getShort().toInt() and 0xFFFF
        val height = buf.getShort().toInt() and 0xFFFF
        val rotation = buf.getShort().toInt() and 0xFFFF
        val paletteSize = buf.getShort().toInt() and 0xFFFF
        val expectedCrc = buf.getInt().toLong() and 0xFFFFFFFFL

        if (deviceType != DEVICE_TYPE_REDMI_WATCH_5_LITE) return null
        val expectedPayloadLen = paletteSize * 3 + width * height
        if (binBytes.size != HEADER_BYTES + expectedPayloadLen) return null

        val actualCrc = CRC32().apply {
            update(binBytes, HEADER_BYTES, expectedPayloadLen)
        }.value
        if (actualCrc != expectedCrc) return null

        return Gen2BinHeader(
            magic = magic,
            deviceType = deviceType,
            version = version,
            width = width,
            height = height,
            rotationDegrees = rotation,
            paletteSize = paletteSize,
            payloadCrc32 = actualCrc
        )
    }

    const val FORMAT_VERSION_COMPACT_KB = 3
    const val HEADER_BYTES_V3 = 28
    const val FLAG_DEFLATE = 0x01
    const val FLAG_PACKED_4BIT = 0x02

    /**
     * Compresses a watch frame according to the selected WatchCompressionPreset.
     * - ULTRA_KB_16: 16 flat colors, 4-bit pixel packing (2px/byte) + Deflate BEST_COMPRESSION (~10-22 KB).
     * - BALANCED_KB_32: 32 flat colors, 8-bit indices + Deflate BEST_COMPRESSION (~15-35 KB).
     * - LEGACY_240_FS: Legacy 240-color Floyd-Steinberg v2 (~206 KB).
     */
    fun packCompactKbBin(
        rgba: RawRgbaBitmap,
        preset: WatchCompressionPreset = WatchCompressionPreset.BALANCED_KB_32,
        rotationDegrees: Int = 0
    ): CompactWatchBinResult {
        val rawRgbaBytes = rgba.width * rgba.height * 4
        val legacyV2Bytes = HEADER_BYTES + FloydSteinbergQuantizer.MAX_COLORS * 3 + rgba.width * rgba.height

        if (preset == WatchCompressionPreset.LEGACY_240_FS) {
            val q240 = FloydSteinbergQuantizer.quantize240(rgba)
            val bytes = packExperimentalBin(q240, rotationDegrees)
            return CompactWatchBinResult(
                bytes = bytes,
                rawRgbaBytes = rawRgbaBytes,
                legacyV2Bytes = bytes.size,
                compressedBytes = bytes.size,
                preset = preset,
                crc32Ok = parseAndVerifyHeader(bytes) != null
            )
        }

        val indexed = FloydSteinbergQuantizer.quantizeFlat(rgba, preset.paletteColors)
        val palSize = indexed.paletteRgb.size
        val pack4Bit = preset == WatchCompressionPreset.ULTRA_KB_16 && palSize <= 16
        val pixelBytes = if (pack4Bit) {
            val halfLen = (indexed.indices.size + 1) / 2
            ByteArray(halfLen).also { out ->
                var p = 0
                for (i in 0 until halfLen) {
                    val hi = indexed.indices[p].toInt() and 0x0F
                    val lo = if (p + 1 < indexed.indices.size) indexed.indices[p + 1].toInt() and 0x0F else 0
                    out[i] = ((hi shl 4) or lo).toByte()
                    p += 2
                }
            }
        } else {
            indexed.indices
        }

        val uncompressed = ByteArray(palSize * 3 + pixelBytes.size)
        var off = 0
        for (i in 0 until palSize) {
            val rgb = indexed.paletteRgb[i]
            uncompressed[off++] = ((rgb ushr 16) and 0xFF).toByte()
            uncompressed[off++] = ((rgb ushr 8) and 0xFF).toByte()
            uncompressed[off++] = (rgb and 0xFF).toByte()
        }
        System.arraycopy(pixelBytes, 0, uncompressed, off, pixelBytes.size)

        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        val deflatedStream = ByteArrayOutputStream()
        try {
            deflater.setInput(uncompressed)
            deflater.finish()
            val tmp = ByteArray(4096)
            while (!deflater.finished()) {
                val n = deflater.deflate(tmp)
                if (n > 0) deflatedStream.write(tmp, 0, n)
            }
        } finally {
            deflater.end()
        }
        val payload = deflatedStream.toByteArray()
        val crc = CRC32().apply { update(payload) }.value
        val flags = FLAG_DEFLATE or (if (pack4Bit) FLAG_PACKED_4BIT else 0)

        val buf = ByteBuffer.allocate(HEADER_BYTES_V3 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(MAGIC_HEADER.toByteArray(Charsets.US_ASCII))
        buf.putInt(DEVICE_TYPE_REDMI_WATCH_5_LITE)
        buf.putShort(FORMAT_VERSION_COMPACT_KB.toShort())
        buf.putShort(indexed.width.toShort())
        buf.putShort(indexed.height.toShort())
        buf.putShort((((rotationDegrees % 360) + 360) % 360).toShort())
        buf.putShort(palSize.toShort())
        buf.putShort(flags.toShort())
        buf.putInt(uncompressed.size)
        buf.putInt(crc.toInt())
        buf.put(payload)
        val finalBytes = buf.array()
        return CompactWatchBinResult(
            bytes = finalBytes,
            rawRgbaBytes = rawRgbaBytes,
            legacyV2Bytes = legacyV2Bytes,
            compressedBytes = finalBytes.size,
            preset = preset,
            crc32Ok = parseAndVerifyCompactHeader(finalBytes) != null
        )
    }

    fun parseAndVerifyCompactHeader(binBytes: ByteArray): CompactWatchBinHeader? {
        if (binBytes.size < HEADER_BYTES_V3) return null
        val buf = ByteBuffer.wrap(binBytes).order(ByteOrder.LITTLE_ENDIAN)
        val magicBytes = ByteArray(4)
        buf.get(magicBytes)
        val magic = String(magicBytes, Charsets.US_ASCII)
        if (magic != MAGIC_HEADER) return null
        val deviceType = buf.getInt()
        val version = buf.getShort().toInt() and 0xFFFF
        val width = buf.getShort().toInt() and 0xFFFF
        val height = buf.getShort().toInt() and 0xFFFF
        val rotation = buf.getShort().toInt() and 0xFFFF
        val paletteSize = buf.getShort().toInt() and 0xFFFF
        val flags = buf.getShort().toInt() and 0xFFFF
        val uncompressedLen = buf.getInt()
        val expectedCrc = buf.getInt().toLong() and 0xFFFFFFFFL

        if (deviceType != DEVICE_TYPE_REDMI_WATCH_5_LITE || version != FORMAT_VERSION_COMPACT_KB) return null
        val payloadLen = binBytes.size - HEADER_BYTES_V3
        if (payloadLen <= 0 || uncompressedLen <= 0) return null

        val actualCrc = CRC32().apply {
            update(binBytes, HEADER_BYTES_V3, payloadLen)
        }.value
        if (actualCrc != expectedCrc) return null

        return CompactWatchBinHeader(
            magic = magic,
            deviceType = deviceType,
            version = version,
            width = width,
            height = height,
            rotationDegrees = rotation,
            paletteSize = paletteSize,
            flags = flags,
            uncompressedBytes = uncompressedLen,
            payloadCrc32 = actualCrc
        )
    }

    fun decompressToIndexed(binBytes: ByteArray): QuantizedIndexedImage? {
        val header = parseAndVerifyCompactHeader(binBytes) ?: return null
        val inflater = Inflater()
        val out = ByteArrayOutputStream(header.uncompressedBytes)
        val uncompressed = try {
            inflater.setInput(binBytes, HEADER_BYTES_V3, binBytes.size - HEADER_BYTES_V3)
            val tmp = ByteArray(4096)
            while (!inflater.finished()) {
                val n = inflater.inflate(tmp)
                if (n > 0) out.write(tmp, 0, n)
                else if (inflater.needsInput() || inflater.needsDictionary()) break
            }
            out.toByteArray()
        } catch (_: Exception) {
            return null
        } finally {
            inflater.end()
        }

        val palByteLen = header.paletteSize * 3
        if (uncompressed.size < palByteLen) return null
        val palette = IntArray(header.paletteSize)
        var off = 0
        for (i in 0 until header.paletteSize) {
            val r = uncompressed[off++].toInt() and 0xFF
            val g = uncompressed[off++].toInt() and 0xFF
            val b = uncompressed[off++].toInt() and 0xFF
            palette[i] = (r shl 16) or (g shl 8) or b
        }

        val pixelCount = header.width * header.height
        val indices = ByteArray(pixelCount)
        if ((header.flags and FLAG_PACKED_4BIT) != 0) {
            var p = 0
            var idxPos = off
            while (p < pixelCount && idxPos < uncompressed.size) {
                val byteVal = uncompressed[idxPos++].toInt() and 0xFF
                indices[p++] = ((byteVal ushr 4) and 0x0F).toByte()
                if (p < pixelCount) indices[p++] = (byteVal and 0x0F).toByte()
            }
        } else {
            val copyLen = minOf(pixelCount, uncompressed.size - off)
            if (copyLen <= 0) return null
            System.arraycopy(uncompressed, off, indices, 0, copyLen)
        }
        return QuantizedIndexedImage(header.width, header.height, palette, indices)
    }
}
