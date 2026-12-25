package com.mangalens.app

import com.mangalens.app.util.JapaneseTtsSanitizer
import org.junit.Assert.assertEquals
import org.junit.Test

class JapaneseTtsSanitizerTest {

    @Test
    fun stripsMangaBracketsAndConvertsEllipsesToNaturalPauses() {
        val raw = "「おい……待てよ！」（まさか——）"
        assertEquals("おい、待てよ！まさか", JapaneseTtsSanitizer.cleanForSpeech(raw))
    }

    @Test
    fun handlesMultilineAndBlankInputs() {
        assertEquals("虎杖、動くな！", JapaneseTtsSanitizer.cleanForSpeech("虎杖\n動くな！"))
        assertEquals("", JapaneseTtsSanitizer.cleanForSpeech("……「」  "))
    }
}
