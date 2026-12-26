package com.redmiwatch.navcopilot.voice.sco

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.math.log10
import kotlin.math.sqrt

/** Pure-JVM RMS/dBFS and trailing-silence VAD calculator for 16kHz 16-bit PCM mono streams. */
object VadEnergyCalculator {
    const val VAD_SILENCE_THRESHOLD_RMS = 380.0
    const val VAD_MAX_RECORD_MS = 8_500L
    const val VAD_TRAILING_SILENCE_MS = 1_400L

    fun computeRms(samples: ShortArray, count: Int): Double {
        if (count <= 0) return 0.0
        var sumSq = 0.0
        val limit = count.coerceAtMost(samples.size)
        for (i in 0 until limit) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return sqrt(sumSq / limit)
    }

    fun rmsToDbfs(rms: Double): Float {
        if (rms <= 1.0) return -60f
        val dbfs = 20.0 * log10(rms / 32768.0)
        return dbfs.toFloat().coerceIn(-60f, 0f)
    }

    /**
     * Evaluates whether recording should stop due to max duration or trailing silence after speech.
     * Returns Triple(shouldStop, nextHasSpeech, nextLastSpeechMs).
     */
    fun shouldStopRecording(
        rms: Double,
        nowMs: Long,
        startMs: Long,
        hasSpeech: Boolean,
        lastSpeechMs: Long,
        silenceThresholdRms: Double = VAD_SILENCE_THRESHOLD_RMS,
        trailingSilenceMs: Long = VAD_TRAILING_SILENCE_MS,
        maxRecordMs: Long = VAD_MAX_RECORD_MS
    ): Triple<Boolean, Boolean, Long> {
        if (nowMs - startMs >= maxRecordMs) {
            return Triple(true, hasSpeech, lastSpeechMs)
        }
        if (rms > silenceThresholdRms) {
            return Triple(false, true, nowMs)
        }
        val shouldStop = hasSpeech && (nowMs - lastSpeechMs >= trailingSilenceMs)
        return Triple(shouldStop, hasSpeech, lastSpeechMs)
    }
}

/** Platform abstraction enabling deterministic JVM unit testing of BluetoothScoAudioController. */
interface ScoAudioPlatform {
    fun isWatchScoDeviceAvailable(expectedWatchAddressOrName: String?): Boolean
    fun describeScoDevice(expectedWatchAddressOrName: String?): String
    suspend fun openSco(expectedWatchAddressOrName: String?, timeoutMs: Long): Boolean
    fun closeSco()
    fun playReadyEarcon()
    suspend fun recordPcm16kWithVad(
        maxDurationMs: Long,
        onRmsDbfs: (Float) -> Unit
    ): ByteArray
    suspend fun playPcm16kOnVoiceCall(pcmBytes: ByteArray): Boolean
}

@SuppressLint("MissingPermission")
class AndroidScoAudioPlatform(
    private val context: Context,
    private val earconScope: CoroutineScope
) : ScoAudioPlatform {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var legacyScoReceiver: BroadcastReceiver? = null

    private fun findWatchScoDevice(expectedWatchAddressOrName: String?): AudioDeviceInfo? {
        val devices = runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS or AudioManager.GET_DEVICES_OUTPUTS)
                .filter { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        }.getOrDefault(emptyList())

        if (devices.isEmpty()) return null
        if (expectedWatchAddressOrName.isNullOrBlank()) return devices.first()

        return devices.firstOrNull { dev ->
            val name = dev.productName?.toString().orEmpty()
            name.contains("Redmi Watch 5 Lite", ignoreCase = true) ||
                name.contains(expectedWatchAddressOrName, ignoreCase = true) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    dev.address.equals(expectedWatchAddressOrName, ignoreCase = true))
        } ?: devices.first()
    }

    override fun isWatchScoDeviceAvailable(expectedWatchAddressOrName: String?): Boolean =
        findWatchScoDevice(expectedWatchAddressOrName) != null

    override fun describeScoDevice(expectedWatchAddressOrName: String?): String {
        val dev = findWatchScoDevice(expectedWatchAddressOrName) ?: return "Chưa phát hiện SCO"
        val name = dev.productName?.toString().orEmpty().ifBlank { "BT SCO" }
        return "$name (TYPE_BLUETOOTH_SCO)"
    }

    override suspend fun openSco(expectedWatchAddressOrName: String?, timeoutMs: Long): Boolean {
        val targetSco = findWatchScoDevice(expectedWatchAddressOrName) ?: return false
        previousAudioMode = audioManager.mode
        runCatching { audioManager.mode = AudioManager.MODE_IN_COMMUNICATION }

        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            acquireModernCommunicationDevice(targetSco, timeoutMs)
        } else {
            acquireLegacyBluetoothSco(timeoutMs)
        }
        if (!ok) {
            closeSco()
        }
        return ok
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private suspend fun acquireModernCommunicationDevice(
        target: AudioDeviceInfo,
        timeoutMs: Long
    ): Boolean {
        if (audioManager.communicationDevice?.id == target.id) return true
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val listener = AudioManager.OnCommunicationDeviceChangedListener { device ->
                    if (device?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                        if (cont.isActive) cont.resume(true)
                    }
                }
                audioManager.addOnCommunicationDeviceChangedListener(context.mainExecutor, listener)
                cont.invokeOnCancellation {
                    runCatching { audioManager.removeOnCommunicationDeviceChangedListener(listener) }
                }
                val accepted = runCatching { audioManager.setCommunicationDevice(target) }.getOrDefault(false)
                if (!accepted) {
                    runCatching { audioManager.removeOnCommunicationDeviceChangedListener(listener) }
                    if (cont.isActive) cont.resume(false)
                } else if (audioManager.communicationDevice?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                    runCatching { audioManager.removeOnCommunicationDeviceChangedListener(listener) }
                    if (cont.isActive) cont.resume(true)
                }
            }
        } ?: false
    }

    @Suppress("DEPRECATION")
    private suspend fun acquireLegacyBluetoothSco(timeoutMs: Long): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: Intent?) {
                        val state = intent?.getIntExtra(
                            AudioManager.EXTRA_SCO_AUDIO_STATE,
                            AudioManager.SCO_AUDIO_STATE_ERROR
                        )
                        if (state == AudioManager.SCO_AUDIO_STATE_CONNECTED) {
                            unregisterReceiverSafe(this)
                            if (cont.isActive) cont.resume(true)
                        } else if (state == AudioManager.SCO_AUDIO_STATE_ERROR) {
                            unregisterReceiverSafe(this)
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                }
                legacyScoReceiver = receiver
                runCatching {
                    context.registerReceiver(receiver, IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED))
                }
                cont.invokeOnCancellation { unregisterReceiverSafe(receiver) }
                runCatching {
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                }.onFailure {
                    unregisterReceiverSafe(receiver)
                    if (cont.isActive) cont.resume(false)
                }
            }
        } ?: false
    }

    @Suppress("DEPRECATION")
    override fun closeSco() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        } else {
            legacyScoReceiver?.let { unregisterReceiverSafe(it) }
            legacyScoReceiver = null
            runCatching {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
            }
        }
        runCatching { audioManager.mode = previousAudioMode }
    }

    override fun playReadyEarcon() {
        runCatching {
            val toneGen = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 85)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
            earconScope.launch {
                delay(220L)
                runCatching { toneGen.release() }
            }
        }
    }

    override suspend fun recordPcm16kWithVad(
        maxDurationMs: Long,
        onRmsDbfs: (Float) -> Unit
    ): ByteArray = withContext(Dispatchers.IO) {
        val sampleRate = BluetoothScoAudioController.SAMPLE_RATE_HZ
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrNull() ?: return@withContext ByteArray(0)

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return@withContext ByteArray(0)
        }

        val pcmOut = ByteArrayOutputStream()
        val shortBuf = ShortArray(minBuf / 2)
        val byteChunk = ByteArray(shortBuf.size * 2)

        try {
            recorder.startRecording()
            val startMs = System.currentTimeMillis()
            var hasSpeech = false
            var lastSpeechMs = startMs

            while (isActive) {
                val readShorts = recorder.read(shortBuf, 0, shortBuf.size)
                if (readShorts <= 0) {
                    if (System.currentTimeMillis() - startMs >= maxDurationMs) break
                    continue
                }
                for (i in 0 until readShorts) {
                    val sample = shortBuf[i].toInt()
                    byteChunk[i * 2] = (sample and 0xFF).toByte()
                    byteChunk[i * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
                }
                pcmOut.write(byteChunk, 0, readShorts * 2)

                val rms = VadEnergyCalculator.computeRms(shortBuf, readShorts)
                onRmsDbfs(VadEnergyCalculator.rmsToDbfs(rms))

                val (shouldStop, nextSpeech, nextLastSpeech) = VadEnergyCalculator.shouldStopRecording(
                    rms = rms,
                    nowMs = System.currentTimeMillis(),
                    startMs = startMs,
                    hasSpeech = hasSpeech,
                    lastSpeechMs = lastSpeechMs,
                    maxRecordMs = maxDurationMs
                )
                hasSpeech = nextSpeech
                lastSpeechMs = nextLastSpeech
                if (shouldStop) break
            }
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            onRmsDbfs(-60f)
        }
        pcmOut.toByteArray()
    }

    override suspend fun playPcm16kOnVoiceCall(pcmBytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        if (pcmBytes.size < 640) return@withContext false
        val sampleRate = BluetoothScoAudioController.SAMPLE_RATE_HZ
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcmBytes.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return@withContext false

        try {
            track.write(pcmBytes, 0, pcmBytes.size)
            track.play()
            val durationMs = ((pcmBytes.size / 2L) * 1000L / sampleRate).coerceIn(200L, 6_000L)
            delay(durationMs + 80L)
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun unregisterReceiverSafe(receiver: BroadcastReceiver) {
        runCatching { context.unregisterReceiver(receiver) }
    }
}

/**
 * Manages Bluetooth HFP SCO routing to Redmi Watch 5 Lite Dual-Mic ENC & Speaker
 * with a hard 25-second watchdog ensuring SCO is never left stuck draining battery.
 */
class BluetoothScoAudioController(
    private val platform: ScoAudioPlatform,
    private val watchdogScope: CoroutineScope,
    private val maxWatchdogMs: Long = MAX_SCO_WATCHDOG_MS,
    private val connectTimeoutMs: Long = SCO_CONNECT_TIMEOUT_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(
        context: Context,
        watchdogScope: CoroutineScope
    ) : this(
        platform = AndroidScoAudioPlatform(context.applicationContext, watchdogScope),
        watchdogScope = watchdogScope
    )

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val MAX_SCO_WATCHDOG_MS = 25_000L
        const val SCO_CONNECT_TIMEOUT_MS = 2_800L
    }

    private val scoMutex = Mutex()
    private var watchdogJob: Job? = null

    private val _isScoActive = MutableStateFlow(false)
    val isScoActive: StateFlow<Boolean> = _isScoActive.asStateFlow()

    private val _micRmsDbfs = MutableStateFlow(-60f)
    val micRmsDbfs: StateFlow<Float> = _micRmsDbfs.asStateFlow()

    private val _lastScoConnectLatencyMs = MutableStateFlow(0L)
    val lastScoConnectLatencyMs: StateFlow<Long> = _lastScoConnectLatencyMs.asStateFlow()

    fun describeDevice(expectedWatchAddressOrName: String? = null): String =
        platform.describeScoDevice(expectedWatchAddressOrName)

    fun isDeviceAvailable(expectedWatchAddressOrName: String? = null): Boolean =
        platform.isWatchScoDeviceAvailable(expectedWatchAddressOrName)

    suspend fun acquireWatchSco(watchMacOrName: String? = null): Boolean = scoMutex.withLock {
        val startedAt = clockMs()
        val connected = runCatching {
            platform.openSco(watchMacOrName, connectTimeoutMs)
        }.getOrDefault(false)

        if (connected) {
            _lastScoConnectLatencyMs.value = (clockMs() - startedAt).coerceAtLeast(0L)
            _isScoActive.value = true
            armHardWatchdog()
        } else {
            releaseInternal()
        }
        connected
    }

    fun playReadyEarconOnWatchSpeaker() {
        platform.playReadyEarcon()
    }

    suspend fun recordFromWatchDualMicWithVad(
        maxDurationMs: Long = VadEnergyCalculator.VAD_MAX_RECORD_MS,
        onRmsSample: (Float) -> Unit = {}
    ): ByteArray {
        return platform.recordPcm16kWithVad(maxDurationMs) { dbfs ->
            _micRmsDbfs.value = dbfs
            onRmsSample(dbfs)
        }
    }

    suspend fun playPcm16kOnWatchSpeaker(pcmBytes: ByteArray): Boolean =
        platform.playPcm16kOnVoiceCall(pcmBytes)

    suspend fun releaseWatchScoImmediately() = withContext(NonCancellable) {
        scoMutex.withLock {
            releaseInternal()
        }
    }

    private fun releaseInternal() {
        watchdogJob?.cancel()
        watchdogJob = null
        runCatching { platform.closeSco() }
        _isScoActive.value = false
        _micRmsDbfs.value = -60f
    }

    private fun armHardWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = watchdogScope.launch {
            delay(maxWatchdogMs)
            releaseWatchScoImmediately()
        }
    }
}
