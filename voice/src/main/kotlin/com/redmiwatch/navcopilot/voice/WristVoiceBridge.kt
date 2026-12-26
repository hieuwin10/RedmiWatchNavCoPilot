package com.redmiwatch.navcopilot.voice

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.redmiwatch.navcopilot.core.contract.ScoLoopbackResult
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.contract.WristTriggerSource
import com.redmiwatch.navcopilot.core.contract.WristVoiceSessionState
import com.redmiwatch.navcopilot.core.contract.WristVoiceTriggerSink
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.GeminiWatchCardPayload
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.voice.sco.BluetoothScoAudioController
import com.redmiwatch.navcopilot.voice.trigger.GeminiMagicNumberMatcher
import com.redmiwatch.navcopilot.voice.tts.SmartTtsMixer
import com.redmiwatch.navcopilot.voice.tts.TtsPriority
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Client contract for asking Gemini with captured 16kHz PCM audio + active ride context. */
interface RideAwareGeminiClient {
    suspend fun askWithAudioPcm16k(
        pcm16kMonoBytes: ByteArray,
        latestNavSnapshot: TacticalNavSnapshot?
    ): GeminiWatchCardPayload

    fun launchZeroApiNavigationToPoi(poiQuery: String)
}

/** Zero-API offline ride-aware fallback client returning concise Vietnamese answers without a cloud key. */
class LocalRideAwareGeminiClient(
    private val onStartNavigation: (String) -> Unit
) : RideAwareGeminiClient {
    override suspend fun askWithAudioPcm16k(
        pcm16kMonoBytes: ByteArray,
        latestNavSnapshot: TacticalNavSnapshot?
    ): GeminiWatchCardPayload {
        val reply = if (latestNavSnapshot != null && latestNavSnapshot.primaryStreetName.isNotBlank()) {
            val hazardNote = latestNavSnapshot.wazeHazard?.let {
                " Lưu ý ${it.titleVi} cách ${it.distanceMeters}m."
            }.orEmpty()
            "Đang đi ${latestNavSnapshot.primaryStreetName}, tốc độ ${latestNavSnapshot.currentSpeedKmh} km/h, dự kiến đến lúc ${latestNavSnapshot.etaText}.$hazardNote"
        } else {
            "Đã nhận câu hỏi giọng nói (${pcm16kMonoBytes.size / 1024} KB). Chưa gắn API Gemini cloud."
        }
        return GeminiWatchCardPayload(
            sessionId = UUID.randomUUID().toString().take(8),
            pageIndex = 1,
            totalPages = 1,
            promptSummary = "Trợ lý cổ tay (Offline)",
            cleanAnswerText = reply,
            spokenReplyVi = reply
        )
    }

    override fun launchZeroApiNavigationToPoi(poiQuery: String) {
        onStartNavigation(poiQuery)
    }
}

/** Controls short-lived WristVoiceSessionService (connectedDevice|microphone) lifecycle. */
interface WristVoiceFgsController {
    fun startVoiceFgs()
    fun stopVoiceFgs()
}

class AndroidWristVoiceFgsController(
    private val context: Context
) : WristVoiceFgsController {
    companion object {
        const val WRIST_VOICE_FGS_CLASS = "com.redmiwatch.navcopilot.service.WristVoiceSessionService"
        const val ACTION_START_WRIST_VOICE_FGS = "com.redmiwatch.navcopilot.action.START_WRIST_VOICE_SCO"
    }

    override fun startVoiceFgs() {
        runCatching {
            val intent = Intent().apply {
                setClassName(context.packageName, WRIST_VOICE_FGS_CLASS)
                action = ACTION_START_WRIST_VOICE_FGS
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    override fun stopVoiceFgs() {
        runCatching {
            val intent = Intent().apply {
                setClassName(context.packageName, WRIST_VOICE_FGS_CLASS)
            }
            context.stopService(intent)
        }
    }
}

/**
 * Central Wrist Gemini SCO orchestrator enforcing Android 14/15 FGS Microphone compliance:
 * starts WristVoiceSessionService before SCO/AudioRecord and tears down SCO + FGS + Gatekeeper
 * inside finally {} with NonCancellable safety.
 */
class WristVoiceBridge(
    private val scope: CoroutineScope,
    private val gatekeeper: WatchConnectionGatekeeper,
    private val scoController: BluetoothScoAudioController,
    private val ttsMixer: SmartTtsMixer,
    private val fgsController: WristVoiceFgsController,
    private val geminiClient: RideAwareGeminiClient,
    private val onDispatchGeminiCard: suspend (TacticalNavSnapshot) -> Unit = {},
    private val onUpdateMusicHudStatus: (String, String) -> Unit = { _, _ -> },
    private val onRepeatNavCard: suspend () -> Unit = {},
    private val earconSettleDelayMs: Long = 160L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : WristVoiceTriggerSink {

    private var activeSessionJob: Job? = null

    private val _sessionState = MutableStateFlow<WristVoiceSessionState>(WristVoiceSessionState.Idle)
    val sessionState: StateFlow<WristVoiceSessionState> = _sessionState.asStateFlow()

    private val _lastLoopbackResult = MutableStateFlow<ScoLoopbackResult?>(null)
    val lastLoopbackResult: StateFlow<ScoLoopbackResult?> = _lastLoopbackResult.asStateFlow()

    @Volatile
    var latestNavSnapshot: TacticalNavSnapshot? = null

    @Volatile
    private var lastSuggestedPoiQuery: String? = null

    override fun onWristTriggerActivated(
        source: WristTriggerSource,
        initialSettleDelayMs: Long
    ) {
        val allowed = gatekeeper.isWatchConnectedFast || gatekeeper.isLabBypassEnabled.value
        if (!allowed && source != WristTriggerSource.USB_LAB_LOOPBACK_TEST) return

        activeSessionJob?.cancel()
        activeSessionJob = scope.launch {
            if (initialSettleDelayMs > 0L) delay(initialSettleDelayMs)
            executeGeminiVoiceCycle(source)
        }
    }

    fun dryRunCallRedirection(rawNumber: String): Boolean {
        if (!GeminiMagicNumberMatcher.isMagicGeminiNumber(rawNumber)) return false
        onWristTriggerActivated(
            source = WristTriggerSource.WATCH_FAVORITE_CONTACT,
            initialSettleDelayMs = 250L
        )
        return true
    }

    fun triggerRepeatNavCard() {
        scope.launch { onRepeatNavCard() }
    }

    fun cancelActiveSession() {
        activeSessionJob?.cancel()
        activeSessionJob = null
    }

    suspend fun runWatchMicSpeakerScoLoopbackTest(): ScoLoopbackResult {
        val allowed = gatekeeper.requestStartWristVoice() || gatekeeper.isLabBypassEnabled.value
        if (!allowed) {
            return ScoLoopbackResult(
                success = false,
                scoConnectMs = 0L,
                capturedBytes = 0,
                peakDbfs = -60f,
                releasedCleanly = true,
                detailVi = "Hãy kết nối đồng hồ hoặc bật Lab Bypass trước khi test SCO"
            ).also { _lastLoopbackResult.value = it }
        }

        fgsController.startVoiceFgs()
        _sessionState.value = WristVoiceSessionState.RunningScoLoopback("Đang mở HFP SCO...")
        var connectMs = 0L
        var capturedBytes = 0
        var peakDbfs = -60f
        var success = false
        var detail = ""

        try {
            val watchMac = gatekeeper.connectedWatch.value?.macAddress
            val opened = scoController.acquireWatchSco(watchMac)
            connectMs = scoController.lastScoConnectLatencyMs.value
            if (!opened) {
                detail = "Không tìm thấy hoặc không mở được thiết bị TYPE_BLUETOOTH_SCO"
                _sessionState.value = WristVoiceSessionState.Error(detail)
                return ScoLoopbackResult(false, connectMs, 0, -60f, true, detail)
                    .also { _lastLoopbackResult.value = it }
            }

            scoController.playReadyEarconOnWatchSpeaker()
            if (earconSettleDelayMs > 0L) delay(earconSettleDelayMs)

            _sessionState.value = WristVoiceSessionState.RunningScoLoopback("Đang thu Mic 3s...", -60f)
            val pcm = scoController.recordFromWatchDualMicWithVad(maxDurationMs = 3_000L) { dbfs ->
                if (dbfs > peakDbfs) peakDbfs = dbfs
                _sessionState.value = WristVoiceSessionState.RunningScoLoopback("Đang thu Mic 3s...", dbfs)
            }
            capturedBytes = pcm.size

            _sessionState.value = WristVoiceSessionState.RunningScoLoopback("Đang phát lại ra loa đồng hồ...", peakDbfs)
            scoController.playPcm16kOnWatchSpeaker(pcm)
            ttsMixer.speakGeminiReplyViAndAwait(
                textVi = "Kiểm tra loa đồng hồ Redmi Watch 5 Lite hoàn tất.",
                priority = TtsPriority.LAB_LOOPBACK_SAMPLE,
                routeToWatchScoSpeaker = true,
                maxWaitMs = 6_000L
            )
            success = true
            detail = "SCO ${connectMs}ms • Thu ${capturedBytes / 1024}KB • Peak ${"%.1f".format(peakDbfs)} dBFS"
        } catch (ce: CancellationException) {
            detail = "Đã hủy phiên test SCO"
            throw ce
        } catch (e: Exception) {
            detail = "Lỗi test SCO: ${e.message}"
        } finally {
            withContext(NonCancellable) {
                scoController.releaseWatchScoImmediately()
                fgsController.stopVoiceFgs()
                gatekeeper.onWristVoiceFinished()
                _sessionState.value = WristVoiceSessionState.Idle
            }
        }

        val releasedCleanly = !scoController.isScoActive.value
        return ScoLoopbackResult(success, connectMs, capturedBytes, peakDbfs, releasedCleanly, detail)
            .also { _lastLoopbackResult.value = it }
    }

    private suspend fun executeGeminiVoiceCycle(source: WristTriggerSource) {
        val canStart = gatekeeper.requestStartWristVoice() ||
            gatekeeper.isLabBypassEnabled.value ||
            source == WristTriggerSource.USB_LAB_LOOPBACK_TEST
        if (!canStart) return

        fgsController.startVoiceFgs()
        _sessionState.value = WristVoiceSessionState.ConnectingSco(source)
        onUpdateMusicHudStatus("🎙️ Đang mở Mic đồng hồ...", "Kết nối Bluetooth HFP SCO")

        try {
            val watchMac = gatekeeper.connectedWatch.value?.macAddress
            if (!scoController.acquireWatchSco(watchMac)) {
                _sessionState.value = WristVoiceSessionState.Error("Không mở được Mic Bluetooth trên đồng hồ")
                onUpdateMusicHudStatus("⚠️ Lỗi Mic BT", "Không mở được SCO")
                return
            }

            _sessionState.value = WristVoiceSessionState.ListeningOnWatchMic(-60f)
            onUpdateMusicHudStatus("🎙️ Đang nghe...", "Nói câu hỏi cho Gemini")
            scoController.playReadyEarconOnWatchSpeaker()
            if (earconSettleDelayMs > 0L) delay(earconSettleDelayMs)

            val pcm = scoController.recordFromWatchDualMicWithVad { dbfs ->
                _sessionState.value = WristVoiceSessionState.ListeningOnWatchMic(dbfs)
            }
            if (pcm.size < 3200) {
                ttsMixer.speakGeminiReplyViAndAwait(
                    textVi = "Tôi chưa nghe rõ, bạn hãy bấm lại khi cần nhé.",
                    priority = TtsPriority.WRIST_GEMINI_SCO,
                    routeToWatchScoSpeaker = true
                )
                return
            }

            _sessionState.value = WristVoiceSessionState.QueryingGemini
            onUpdateMusicHudStatus("🤖 Gemini đang trả lời...", "Đang xử lý giọng nói")
            val reply = geminiClient.askWithAudioPcm16k(pcm, latestNavSnapshot)

            if (reply.promptSummary.contains("chỉ đường", ignoreCase = true) &&
                (reply.extractedPoiName != null || lastSuggestedPoiQuery != null)
            ) {
                val poi = reply.extractedPoiName ?: lastSuggestedPoiQuery!!
                geminiClient.launchZeroApiNavigationToPoi(poi)
            }
            reply.extractedPoiName?.let { lastSuggestedPoiQuery = it }

            val nav = latestNavSnapshot
            val geminiSnapshot = TacticalNavSnapshot(
                timestampMs = clockMs(),
                scenario = WatchCardScenario.GEMINI_ANSWER,
                priority = DispatchPriority.PREEMPT_IMMEDIATE,
                maneuver = nav?.maneuver ?: ManeuverType.STRAIGHT,
                distanceToTurnMeters = nav?.distanceToTurnMeters ?: 0,
                primaryStreetName = nav?.primaryStreetName.orEmpty(),
                currentSpeedKmh = nav?.currentSpeedKmh ?: 0,
                etaText = nav?.etaText ?: "--:--",
                geminiCard = reply
            )
            onDispatchGeminiCard(geminiSnapshot)

            _sessionState.value = WristVoiceSessionState.SpeakingOnWatchSpeaker(reply.spokenReplyVi)
            onUpdateMusicHudStatus("🔊 Gemini đang đọc...", reply.cleanAnswerText.take(28))
            ttsMixer.speakGeminiReplyViAndAwait(
                textVi = reply.spokenReplyVi,
                priority = TtsPriority.WRIST_GEMINI_SCO,
                routeToWatchScoSpeaker = true
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _sessionState.value = WristVoiceSessionState.Error("Lỗi kết nối Gemini: ${e.message}")
            ttsMixer.speakGeminiReplyViAndAwait(
                textVi = "Xin lỗi, kết nối mạng đang chập chờn.",
                priority = TtsPriority.WRIST_GEMINI_SCO,
                routeToWatchScoSpeaker = true
            )
        } finally {
            withContext(NonCancellable) {
                scoController.releaseWatchScoImmediately()
                fgsController.stopVoiceFgs()
                gatekeeper.onWristVoiceFinished()
                _sessionState.value = WristVoiceSessionState.Idle
            }
        }
    }
}
