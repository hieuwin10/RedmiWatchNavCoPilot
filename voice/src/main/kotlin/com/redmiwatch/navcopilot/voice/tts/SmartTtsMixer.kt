package com.redmiwatch.navcopilot.voice.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Strictly scoped to Wrist Gemini replies and USB Lab SCO loopback checks.
 * Navigation/traffic TTS is intentionally forbidden across the application.
 */
enum class TtsPriority {
    WRIST_GEMINI_SCO,
    LAB_LOOPBACK_SAMPLE
}

/** Platform abstraction allowing deterministic JVM unit tests of SmartTtsMixer. */
interface TtsPlatformEngine {
    val isReady: Boolean
    fun requestDuckingFocus(routeToWatchScoSpeaker: Boolean): Any?
    fun abandonDuckingFocus(token: Any?)
    suspend fun speakAndAwait(
        textVi: String,
        routeToWatchScoSpeaker: Boolean,
        flushQueue: Boolean,
        maxWaitMs: Long
    ): Boolean
    fun stop()
    fun shutdown()
}

class AndroidTtsPlatformEngine(
    context: Context
) : TtsPlatformEngine, TextToSpeech.OnInitListener {

    companion object {
        private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
        private const val DEFAULT_SPEECH_RATE_VI = 1.06f
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = runCatching {
        TextToSpeech(appContext, this, GOOGLE_TTS_PACKAGE)
    }.getOrElse {
        runCatching { TextToSpeech(appContext, this) }.getOrNull()
    }

    @Volatile
    override var isReady: Boolean = false
        private set

    private val pendingCompletions = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    private val watchScoAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val assistantAudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            isReady = false
            return
        }
        val engine = tts ?: return
        val langRes = engine.setLanguage(Locale("vi", "VN"))
        isReady = langRes != TextToSpeech.LANG_MISSING_DATA &&
            langRes != TextToSpeech.LANG_NOT_SUPPORTED
        engine.setSpeechRate(DEFAULT_SPEECH_RATE_VI)
        engine.setPitch(1.0f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                utteranceId?.let { pendingCompletions.remove(it)?.complete(true) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                utteranceId?.let { pendingCompletions.remove(it)?.complete(false) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                utteranceId?.let { pendingCompletions.remove(it)?.complete(false) }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                utteranceId?.let { pendingCompletions.remove(it)?.complete(!interrupted) }
            }
        })
    }

    override fun requestDuckingFocus(routeToWatchScoSpeaker: Boolean): Any? {
        val attrs = if (routeToWatchScoSpeaker) watchScoAudioAttributes else assistantAudioAttributes
        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { /* System smoothly ducks music streams */ }
            .build()
        return runCatching {
            audioManager.requestAudioFocus(focusReq)
            focusReq
        }.getOrNull()
    }

    override fun abandonDuckingFocus(token: Any?) {
        val req = token as? AudioFocusRequest ?: return
        runCatching { audioManager.abandonAudioFocusRequest(req) }
    }

    override suspend fun speakAndAwait(
        textVi: String,
        routeToWatchScoSpeaker: Boolean,
        flushQueue: Boolean,
        maxWaitMs: Long
    ): Boolean {
        val engine = tts ?: return false
        if (!isReady) return false

        val utteranceId = "gem_${UUID.randomUUID()}"
        val attrs = if (routeToWatchScoSpeaker) watchScoAudioAttributes else assistantAudioAttributes
        val deferred = CompletableDeferred<Boolean>()
        pendingCompletions[utteranceId] = deferred

        val params = Bundle().apply {
            if (routeToWatchScoSpeaker) {
                putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_VOICE_CALL)
            }
        }

        val queueMode = if (flushQueue) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val queued = runCatching {
            engine.setAudioAttributes(attrs)
            engine.speak(textVi, queueMode, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)

        if (queued != TextToSpeech.SUCCESS) {
            pendingCompletions.remove(utteranceId)
            return false
        }

        return try {
            withTimeoutOrNull(maxWaitMs) { deferred.await() } ?: false
        } finally {
            pendingCompletions.remove(utteranceId)
        }
    }

    override fun stop() {
        runCatching { tts?.stop() }
        pendingCompletions.values.forEach { it.complete(false) }
        pendingCompletions.clear()
    }

    override fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }
}

/**
 * Vietnamese TTS mixer with guaranteed AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK cleanup.
 * Reserved exclusively for Wrist Gemini answers and Lab SCO loopback checks.
 */
class SmartTtsMixer(
    private val engine: TtsPlatformEngine
) {
    constructor(context: Context) : this(AndroidTtsPlatformEngine(context.applicationContext))

    val isReady: Boolean get() = engine.isReady

    suspend fun speakGeminiReplyViAndAwait(
        textVi: String,
        priority: TtsPriority = TtsPriority.WRIST_GEMINI_SCO,
        routeToWatchScoSpeaker: Boolean = (priority == TtsPriority.WRIST_GEMINI_SCO),
        maxWaitMs: Long = 18_000L
    ): Boolean {
        val cleaned = textVi.trim()
        if (!engine.isReady || cleaned.isEmpty()) return false

        val focusToken = engine.requestDuckingFocus(routeToWatchScoSpeaker)
        return try {
            engine.speakAndAwait(
                textVi = cleaned,
                routeToWatchScoSpeaker = routeToWatchScoSpeaker,
                flushQueue = priority == TtsPriority.WRIST_GEMINI_SCO,
                maxWaitMs = maxWaitMs
            )
        } finally {
            engine.abandonDuckingFocus(focusToken)
        }
    }

    fun stop() {
        engine.stop()
    }

    fun shutdown() {
        engine.shutdown()
    }
}
