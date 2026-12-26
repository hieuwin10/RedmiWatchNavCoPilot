package com.redmiwatch.navcopilot.watchrender.transport

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.redmiwatch.navcopilot.core.model.RenderedWatchTextCard
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.watchrender.layer1.MiFitnessNotificationDispatcher
import com.redmiwatch.navcopilot.watchrender.layer2.FloydSteinbergQuantizer
import com.redmiwatch.navcopilot.watchrender.layer2.Gen2WatchfaceBinPackager
import com.redmiwatch.navcopilot.watchrender.layer2.RasterMapFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

enum class TransportKind(val labelVi: String) {
    STOCK_MI_FITNESS_TEXT("Stock Mi Fitness"),
    WATCHFACE_PHOTO_SYNC("Photo Sync (.png/.bin)"),
    MI_FITNESS_MOD_RPK("Mi Fitness Mod .rpk"),
    GADGETBRIDGE_BLE("Gadgetbridge BLE"),
    FUTURE_VELA_OR_WEAROS("Vela / WearOS")
}

data class TransportCapabilities(
    val supportsRealtimeTextCards: Boolean,
    val supportsRasterPngFrames: Boolean,
    val maxFrameRateHz: Float,
    val requiresCustomWatchApp: Boolean
)

sealed interface TransportHealth {
    data object Disconnected : TransportHealth
    data class Ready(val latencyEstimateMs: Int) : TransportHealth
    data class Degraded(val reason: String) : TransportHealth
}

interface WatchTransportAdapter {
    val kind: TransportKind
    val capabilities: TransportCapabilities
    val health: StateFlow<TransportHealth>

    suspend fun connect(): Boolean
    suspend fun pushTextCard(card: RenderedWatchTextCard): Boolean
    suspend fun pushRasterFrame(frame: RasterMapFrame, metadata: TacticalNavSnapshot): Boolean
    suspend fun clearSession()
    suspend fun disconnect()
}

/** Driver 1 (Default Production): Stock Mi Fitness notification channel (<0.2s). */
class StockMiFitnessTextAdapter(
    private val dispatcher: MiFitnessNotificationDispatcher
) : WatchTransportAdapter {
    override val kind = TransportKind.STOCK_MI_FITNESS_TEXT
    override val capabilities = TransportCapabilities(
        supportsRealtimeTextCards = true,
        supportsRasterPngFrames = false,
        maxFrameRateHz = 1.0f,
        requiresCustomWatchApp = false
    )
    private val _health = MutableStateFlow<TransportHealth>(TransportHealth.Ready(150))
    override val health: StateFlow<TransportHealth> = _health.asStateFlow()

    override suspend fun connect(): Boolean {
        _health.value = TransportHealth.Ready(150)
        return true
    }

    override suspend fun pushTextCard(card: RenderedWatchTextCard): Boolean =
        dispatcher.dispatchToWatch(card)

    override suspend fun pushRasterFrame(frame: RasterMapFrame, metadata: TacticalNavSnapshot): Boolean = false

    override suspend fun clearSession() {
        dispatcher.clearAllWatchCards()
    }

    override suspend fun disconnect() {
        dispatcher.clearAllWatchCards()
        _health.value = TransportHealth.Disconnected
    }
}

/**
 * Driver 2: Exports 410x502 PNG + experimental Floyd-Steinberg 240-color Gen2 `.bin` (DeviceType=3652)
 * to `Pictures/RedmiWatchNav` (MediaStore on API 29+) or app cache for Mi Fitness Photo Watchface Sync.
 */
class WatchfacePhotoSyncAdapter(
    private val context: Context? = null,
    private val customExporter: ((pngBytes: ByteArray, bin3652Bytes: ByteArray, filePrefix: String) -> Boolean)? = null
) : WatchTransportAdapter {
    override val kind = TransportKind.WATCHFACE_PHOTO_SYNC
    override val capabilities = TransportCapabilities(
        supportsRealtimeTextCards = false,
        supportsRasterPngFrames = true,
        maxFrameRateHz = 0.2f,
        requiresCustomWatchApp = false
    )
    private val _health = MutableStateFlow<TransportHealth>(TransportHealth.Ready(800))
    override val health: StateFlow<TransportHealth> = _health.asStateFlow()

    @Volatile
    var lastExportedPngSizeBytes: Int = 0
        private set

    @Volatile
    var lastExportedBinSizeBytes: Int = 0
        private set

    @Volatile
    var lastExportedFilePrefix: String = ""
        private set

    override suspend fun connect(): Boolean {
        _health.value = TransportHealth.Ready(800)
        return true
    }

    override suspend fun pushTextCard(card: RenderedWatchTextCard): Boolean = false

    override suspend fun pushRasterFrame(frame: RasterMapFrame, metadata: TacticalNavSnapshot): Boolean {
        val quantized = FloydSteinbergQuantizer.quantize240(frame.rawRgba)
        val bin3652 = Gen2WatchfaceBinPackager.packExperimentalBin(quantized, frame.rotation.degrees)
        val prefix = "rw5l_nav_${metadata.timestampMs}"

        val ok = customExporter?.invoke(frame.compressedPngBytes, bin3652, prefix)
            ?: exportToDeviceStorage(frame.compressedPngBytes, bin3652, prefix)

        if (ok) {
            lastExportedPngSizeBytes = frame.compressedPngBytes.size
            lastExportedBinSizeBytes = bin3652.size
            lastExportedFilePrefix = prefix
            _health.value = TransportHealth.Ready(600)
        } else {
            _health.value = TransportHealth.Degraded("Không ghi được PNG/.bin 3652")
        }
        return ok
    }

    private fun exportToDeviceStorage(pngBytes: ByteArray, binBytes: ByteArray, prefix: String): Boolean {
        val ctx = context ?: return false
        return runCatching {
            // Save experimental Gen2 .bin (DeviceType = 3652) into app external/cache directory
            val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: ctx.cacheDir, "RedmiWatchNav")
            dir.mkdirs()
            File(dir, "$prefix.bin").writeBytes(binBytes)

            if (pngBytes.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$prefix.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RedmiWatchNav")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(pngBytes) }
                } else {
                    File(dir, "$prefix.png").writeBytes(pngBytes)
                }
            } else if (pngBytes.isNotEmpty()) {
                File(dir, "$prefix.png").writeBytes(pngBytes)
            }
            true
        }.getOrDefault(false)
    }

    override suspend fun clearSession() = Unit

    override suspend fun disconnect() {
        _health.value = TransportHealth.Disconnected
    }
}

/** Driver 3: Mi Fitness Mod `.rpk` bridge (local WS metadata + chunked PNG payload). */
class MiFitnessModRpkAdapter(
    val host: String = "127.0.0.1",
    val port: Int = 19527,
    private val frameDispatched: ((payloadJson: String, pngSizeBytes: Int) -> Boolean)? = null
) : WatchTransportAdapter {
    override val kind = TransportKind.MI_FITNESS_MOD_RPK
    override val capabilities = TransportCapabilities(
        supportsRealtimeTextCards = true,
        supportsRasterPngFrames = true,
        maxFrameRateHz = 0.5f,
        requiresCustomWatchApp = true
    )
    private val _health = MutableStateFlow<TransportHealth>(
        TransportHealth.Degraded("Sẵn sàng cầu nối Mod .rpk ($host:$port)")
    )
    override val health: StateFlow<TransportHealth> = _health.asStateFlow()

    override suspend fun connect(): Boolean {
        _health.value = TransportHealth.Ready(420)
        return true
    }

    override suspend fun pushTextCard(card: RenderedWatchTextCard): Boolean {
        val json = """{"type":"card","title":"${escape(card.title)}","lines":${card.bodyLines.size}}"""
        return frameDispatched?.invoke(json, 0) ?: false
    }

    override suspend fun pushRasterFrame(frame: RasterMapFrame, metadata: TacticalNavSnapshot): Boolean {
        val json = """{"type":"raster","w":${frame.width},"h":${frame.height},"rot":${frame.rotation.degrees},"spd":${metadata.currentSpeedKmh},"pngBytes":${frame.compressedPngBytes.size}}"""
        return frameDispatched?.invoke(json, frame.compressedPngBytes.size) ?: false
    }

    override suspend fun clearSession() = Unit

    override suspend fun disconnect() {
        _health.value = TransportHealth.Disconnected
    }

    private fun escape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
}

/** Driver 4: Gadgetbridge open navigation broadcast adapter. */
class GadgetbridgeBleAdapter(
    private val context: Context? = null,
    private val intentSender: ((action: String, extras: Map<String, Any>) -> Boolean)? = null
) : WatchTransportAdapter {
    companion object {
        const val ACTION_GADGETBRIDGE_NAV = "nodomain.freeyourgadget.gadgetbridge.BLUETOOTH_NAVIGATION"
    }

    override val kind = TransportKind.GADGETBRIDGE_BLE
    override val capabilities = TransportCapabilities(
        supportsRealtimeTextCards = true,
        supportsRasterPngFrames = false,
        maxFrameRateHz = 1.0f,
        requiresCustomWatchApp = true
    )
    private val _health = MutableStateFlow<TransportHealth>(TransportHealth.Disconnected)
    override val health: StateFlow<TransportHealth> = _health.asStateFlow()

    override suspend fun connect(): Boolean {
        _health.value = TransportHealth.Ready(250)
        return true
    }

    override suspend fun pushTextCard(card: RenderedWatchTextCard): Boolean {
        val extras = mapOf<String, Any>(
            "title" to card.title,
            "body" to card.fullBigText,
            "scenario" to card.scenario.name
        )
        intentSender?.let { return it(ACTION_GADGETBRIDGE_NAV, extras) }
        val ctx = context ?: return false
        return runCatching {
            val intent = Intent(ACTION_GADGETBRIDGE_NAV).apply {
                extras.forEach { (k, v) -> putExtra(k, v.toString()) }
            }
            ctx.sendBroadcast(intent)
            true
        }.getOrDefault(false)
    }

    override suspend fun pushRasterFrame(frame: RasterMapFrame, metadata: TacticalNavSnapshot): Boolean = false

    override suspend fun clearSession() = Unit

    override suspend fun disconnect() {
        _health.value = TransportHealth.Disconnected
    }
}

/** Driver 5: Stub reserved for future Xiaomi Vela `@system.interconnect` or WearOS watches. */
class FutureVelaWearOsAdapter : WatchTransportAdapter {
    override val kind = TransportKind.FUTURE_VELA_OR_WEAROS
    override val capabilities = TransportCapabilities(
        supportsRealtimeTextCards = true,
        supportsRasterPngFrames = true,
        maxFrameRateHz = 3.0f,
        requiresCustomWatchApp = true
    )
    private val _health = MutableStateFlow<TransportHealth>(
        TransportHealth.Degraded("Chưa có thiết bị Vela/WearOS")
    )
    override val health: StateFlow<TransportHealth> = _health.asStateFlow()

    override suspend fun connect(): Boolean = false
    override suspend fun pushTextCard(card: RenderedWatchTextCard): Boolean = false
    override suspend fun pushRasterFrame(frame: RasterMapFrame, metadata: TacticalNavSnapshot): Boolean = false
    override suspend fun clearSession() = Unit
    override suspend fun disconnect() = Unit
}

class WatchTransportRegistry(
    private val adapters: List<WatchTransportAdapter>
) {
    private val byKind = adapters.associateBy { it.kind }
    private val _activeKind = MutableStateFlow(
        adapters.firstOrNull()?.kind ?: TransportKind.STOCK_MI_FITNESS_TEXT
    )
    val activeKind: StateFlow<TransportKind> = _activeKind.asStateFlow()

    fun allAdapters(): List<WatchTransportAdapter> = adapters
    fun adapterFor(kind: TransportKind): WatchTransportAdapter? = byKind[kind]
    fun activeAdapter(): WatchTransportAdapter = byKind[_activeKind.value] ?: adapters.first()

    fun selectTransport(kind: TransportKind): Boolean {
        if (!byKind.containsKey(kind)) return false
        _activeKind.value = kind
        return true
    }
}
