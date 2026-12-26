package com.redmiwatch.navcopilot.core.contract

/** Origin of a Wrist Gemini voice interaction. */
enum class WristTriggerSource {
    WATCH_MEDIA_NEXT,
    WATCH_FAVORITE_CONTACT,
    HUD_MANUAL_MIC_BUTTON,
    USB_LAB_LOOPBACK_TEST
}

/** Live lifecycle state of the short-lived Bluetooth HFP SCO voice session. */
sealed interface WristVoiceSessionState {
    data object Idle : WristVoiceSessionState
    data class ConnectingSco(val source: WristTriggerSource) : WristVoiceSessionState
    data class ListeningOnWatchMic(val rmsDbfs: Float = -60f) : WristVoiceSessionState
    data object QueryingGemini : WristVoiceSessionState
    data class SpeakingOnWatchSpeaker(val transcript: String) : WristVoiceSessionState
    data class RunningScoLoopback(val phaseLabelVi: String, val rmsDbfs: Float = -60f) : WristVoiceSessionState
    data class Error(val messageVi: String) : WristVoiceSessionState
}

/** Diagnostic outcome for the 3-second Watch Mic/Speaker SCO loopback test in :lab. */
data class ScoLoopbackResult(
    val success: Boolean,
    val scoConnectMs: Long,
    val capturedBytes: Int,
    val peakDbfs: Float,
    val releasedCleanly: Boolean,
    val detailVi: String
)

/** Decoupled trigger sink implemented by WristVoiceBridge so Android services avoid Hilt or :app deps. */
interface WristVoiceTriggerSink {
    fun onWristTriggerActivated(
        source: WristTriggerSource,
        initialSettleDelayMs: Long = 0L
    )
}

/** Provider implemented by NavCoPilotApplication for GeminiCallRedirectionService. */
interface WristVoiceTriggerProvider {
    val wristVoiceTriggerSink: WristVoiceTriggerSink
}
