package com.redmiwatch.navcopilot.voice

import com.redmiwatch.navcopilot.voice.tts.SmartTtsMixer
import com.redmiwatch.navcopilot.voice.tts.TtsPlatformEngine
import com.redmiwatch.navcopilot.voice.tts.TtsPriority
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeTtsEngine(
    override var isReady: Boolean = true,
    var shouldThrow: Boolean = false
) : TtsPlatformEngine {
    var focusRequested = 0
    var focusAbandoned = 0
    var lastFlushQueue: Boolean? = null
    var lastScoRoute: Boolean? = null

    override fun requestDuckingFocus(routeToWatchScoSpeaker: Boolean): Any {
        focusRequested++
        lastScoRoute = routeToWatchScoSpeaker
        return "focus_token"
    }

    override fun abandonDuckingFocus(token: Any?) {
        if (token == "focus_token") focusAbandoned++
    }

    override suspend fun speakAndAwait(
        textVi: String,
        routeToWatchScoSpeaker: Boolean,
        flushQueue: Boolean,
        maxWaitMs: Long
    ): Boolean {
        lastFlushQueue = flushQueue
        if (shouldThrow) throw IllegalStateException("boom")
        return true
    }

    override fun stop() = Unit
    override fun shutdown() = Unit
}

class SmartTtsMixerTest {

    @Test
    fun geminiPriorityOnlyUsesFlushAndAlwaysAbandonsAudioFocus() = runTest {
        val engine = FakeTtsEngine()
        val mixer = SmartTtsMixer(engine)

        // Strict policy check: only Gemini/Lab priorities exist (no nav/traffic TTS).
        assertEquals(2, TtsPriority.entries.size)

        assertTrue(mixer.speakGeminiReplyViAndAwait("Xin chào bạn!", TtsPriority.WRIST_GEMINI_SCO))
        assertEquals(true, engine.lastScoRoute)
        assertEquals(true, engine.lastFlushQueue)
        assertEquals(1, engine.focusRequested)
        assertEquals(1, engine.focusAbandoned)
    }

    @Test
    fun abandonsAudioFocusEvenWhenEngineThrowsAndSkipsWhenNotReady() = runTest {
        val throwingEngine = FakeTtsEngine(isReady = true, shouldThrow = true)
        val throwingMixer = SmartTtsMixer(throwingEngine)
        runCatching { throwingMixer.speakGeminiReplyViAndAwait("Test") }
        assertEquals(1, throwingEngine.focusRequested)
        assertEquals(1, throwingEngine.focusAbandoned)

        val notReadyEngine = FakeTtsEngine(isReady = false)
        assertFalse(SmartTtsMixer(notReadyEngine).speakGeminiReplyViAndAwait("Test"))
        assertEquals(0, notReadyEngine.focusRequested)
    }
}
