package com.mangalens.app

import com.mangalens.app.data.api.GeminiApiClient
import com.mangalens.app.data.api.ModelPayloadProfile
import com.mangalens.app.data.api.ThinkingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiApiClientProfileTest {

    @Test
    fun downgradesMinimalToLowWhenMinimalIsRejected() {
        val start = ModelPayloadProfile(
            useSystemInstruction = true,
            useJsonMimeType = true,
            thinkingMode = ThinkingMode.MINIMAL,
        )
        val next = GeminiApiClient.downgradeProfileOn400(
            start,
            """{"error":{"message":"Invalid value at 'generation_config.thinking_config.thinking_level': minimal is not supported"}}""",
        )
        assertNotNull(next)
        assertEquals(ThinkingMode.LOW, next!!.thinkingMode)
        assertTrue(next.useSystemInstruction)
        assertTrue(next.useJsonMimeType)
    }

    @Test
    fun downgradesLowToNoneWhenThinkingConfigIsRejected() {
        val start = ModelPayloadProfile(
            useSystemInstruction = true,
            useJsonMimeType = true,
            thinkingMode = ThinkingMode.LOW,
        )
        val next = GeminiApiClient.downgradeProfileOn400(
            start,
            """{"error":{"message":"Unknown name \"thinkingConfig\" at generation_config"}}""",
        )
        assertNotNull(next)
        assertEquals(ThinkingMode.NONE, next!!.thinkingMode)
        assertTrue(next.useSystemInstruction)
        assertTrue(next.useJsonMimeType)
    }

    @Test
    fun stripsSystemInstructionAndJsonMimeOnUnsupportedModel400() {
        val start = ModelPayloadProfile(
            useSystemInstruction = true,
            useJsonMimeType = true,
            thinkingMode = ThinkingMode.NONE,
        )
        val next = GeminiApiClient.downgradeProfileOn400(
            start,
            """{"error":{"message":"Developer instruction is not enabled for models/gemma"}}""",
        )
        assertNotNull(next)
        assertFalse(next!!.useSystemInstruction)
        assertFalse(next.useJsonMimeType)
        assertEquals(ThinkingMode.NONE, next.thinkingMode)
    }

    @Test
    fun returnsNullOnUnrelated400Error() {
        val start = ModelPayloadProfile(
            useSystemInstruction = true,
            useJsonMimeType = true,
            thinkingMode = ThinkingMode.MINIMAL,
        )
        val next = GeminiApiClient.downgradeProfileOn400(
            start,
            """{"error":{"message":"Unable to process input image"}}""",
        )
        assertNull(next)
    }
}
