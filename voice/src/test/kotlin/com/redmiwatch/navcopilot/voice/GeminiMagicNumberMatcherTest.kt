package com.redmiwatch.navcopilot.voice

import com.redmiwatch.navcopilot.voice.trigger.GeminiMagicNumberMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiMagicNumberMatcherTest {

    @Test
    fun matchesMagicGeminiNumbersEvenWithSpacesOrPunctuation() {
        assertTrue(GeminiMagicNumberMatcher.isMagicGeminiNumber("*999"))
        assertTrue(GeminiMagicNumberMatcher.isMagicGeminiNumber(" * 999 "))
        assertTrue(GeminiMagicNumberMatcher.isMagicGeminiNumber("0000"))
        assertTrue(GeminiMagicNumberMatcher.isMagicGeminiNumber("00-00-0999"))
        assertTrue(GeminiMagicNumberMatcher.isMagicGeminiNumber("#999"))
        assertEquals("00000999", GeminiMagicNumberMatcher.normalize("00 (00) 09-99"))
    }

    @Test
    fun allowsEmergencyAndRealPhoneNumbersUnmodified() {
        assertFalse(GeminiMagicNumberMatcher.isMagicGeminiNumber("113"))
        assertFalse(GeminiMagicNumberMatcher.isMagicGeminiNumber("114"))
        assertFalse(GeminiMagicNumberMatcher.isMagicGeminiNumber("115"))
        assertFalse(GeminiMagicNumberMatcher.isMagicGeminiNumber("0901234567"))
        assertFalse(GeminiMagicNumberMatcher.isMagicGeminiNumber("+84901234567"))
        assertFalse(GeminiMagicNumberMatcher.isMagicGeminiNumber(""))
        assertFalse(GeminiMagicNumberMatcher.isMagicGeminiNumber(null))
    }
}
