package com.mangalens.app

import com.mangalens.app.data.model.MangaBook
import com.mangalens.app.data.model.ParsedMangaPage
import com.mangalens.app.data.router.DefaultModelCatalog
import com.mangalens.app.data.router.ModelCallOutcome
import com.mangalens.app.data.router.ModelConfig
import com.mangalens.app.data.router.ModelFallbackRouter
import com.mangalens.app.data.router.ModelInvoker
import com.mangalens.app.data.router.ModelRuntimeState
import com.mangalens.app.data.router.RouterResult
import com.mangalens.app.data.router.TranslationRequest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneId

class ModelFallbackRouterTest {

    private val dummyBook = MangaBook(id = "b1", title = "Test Manga")
    private val dummyRequest = TranslationRequest(
        apiKey = "test-key",
        jpegBytes = byteArrayOf(1, 2, 3),
        book = dummyBook,
        isDoublePage = false,
    )
    private val dummyPage = ParsedMangaPage(
        pageSummary = "主角出場",
        bubbles = emptyList(),
        newGlossarySuggestions = emptyList(),
    )

    private fun model(id: String, rpm: Int = 2) = ModelConfig(
        id = id,
        displayName = id,
        tierBadge = "test",
        rpmLimit = rpm,
        rpdHint = 100,
    )

    @Test
    fun fallsBackStrongestToWeakestOnRpm429AndCoolsDownFirstModel() = runTest {
        var now = 1_700_000_000_000L
        val calls = mutableListOf<String>()
        val invoker = object : ModelInvoker {
            override suspend fun invoke(model: ModelConfig, request: TranslationRequest): ModelCallOutcome {
                calls += model.id
                return if (model.id == "m1") {
                    ModelCallOutcome.RateLimited(isDailyQuota = false, retryAfterSeconds = 60, rawMessage = "rpm limit")
                } else {
                    ModelCallOutcome.Success(dummyPage, latencyMs = 120)
                }
            }
        }
        val router = ModelFallbackRouter(invoker, clock = { now })
        val models = listOf(model("m1"), model("m2"))

        val first = router.translate(models, emptyMap(), dummyRequest)
        assertTrue(first is RouterResult.Success)
        val firstSuccess = first as RouterResult.Success
        assertEquals("m2", firstSuccess.result.modelUsed)
        assertEquals(listOf("m1", "m2"), calls)
        assertEquals(now + 60_000L, firstSuccess.updatedStates["m1"]?.cooldownUntilMillis)

        // Second call 10 seconds later should skip m1 without calling invoker
        now += 10_000L
        calls.clear()
        val second = router.translate(models, firstSuccess.updatedStates, dummyRequest)
        assertTrue(second is RouterResult.Success)
        assertEquals("m2", (second as RouterResult.Success).result.modelUsed)
        assertEquals(listOf("m2"), calls)
    }

    @Test
    fun proactivelySkipsModelWhenRpmWindowIsFull() = runTest {
        var now = 1_700_000_000_000L
        val calls = mutableListOf<String>()
        val invoker = object : ModelInvoker {
            override suspend fun invoke(model: ModelConfig, request: TranslationRequest): ModelCallOutcome {
                calls += model.id
                return ModelCallOutcome.Success(dummyPage, latencyMs = 50)
            }
        }
        val router = ModelFallbackRouter(invoker, clock = { now })
        val models = listOf(model("m1", rpm = 2), model("m2", rpm = 5))

        val r1 = router.translate(models, emptyMap(), dummyRequest) as RouterResult.Success
        now += 5_000L
        val r2 = router.translate(models, r1.updatedStates, dummyRequest) as RouterResult.Success
        now += 5_000L
        calls.clear()

        // m1 already has 2 calls in the last 60s -> should proactively route to m2 with 0 call to m1
        val r3 = router.translate(models, r2.updatedStates, dummyRequest) as RouterResult.Success
        assertEquals("m2", r3.result.modelUsed)
        assertEquals(listOf("m2"), calls)
        assertTrue((r3.updatedStates["m1"]?.cooldownUntilMillis ?: 0L) > now)
    }

    @Test
    fun sleepsUntilNextPacificMidnightOnDailyQuotaOrSecondConsecutive429() = runTest {
        val pacific = ZoneId.of("America/Los_Angeles")
        var now = ZonedDateTime.of(2026, 12, 25, 10, 0, 0, 0, pacific).toInstant().toEpochMilli()
        val expectedMidnight = ZonedDateTime.of(2026, 12, 26, 0, 0, 0, 0, pacific).toInstant().toEpochMilli()

        var m1Outcome: ModelCallOutcome = ModelCallOutcome.RateLimited(isDailyQuota = true, rawMessage = "PerDay quota")
        var m2Outcome: ModelCallOutcome = ModelCallOutcome.RateLimited(isDailyQuota = false, rawMessage = "429 #1")
        val invoker = object : ModelInvoker {
            override suspend fun invoke(model: ModelConfig, request: TranslationRequest): ModelCallOutcome {
                return when (model.id) {
                    "m1" -> m1Outcome
                    "m2" -> m2Outcome
                    else -> ModelCallOutcome.Success(dummyPage, 80)
                }
            }
        }
        val router = ModelFallbackRouter(invoker, clock = { now })
        val models = listOf(model("m1"), model("m2"), model("m3"))

        // First pass: m1 explicit daily -> sleep; m2 first 429 -> 60s cooldown; m3 succeeds
        val r1 = router.translate(models, emptyMap(), dummyRequest) as RouterResult.Success
        assertEquals("m3", r1.result.modelUsed)
        assertEquals(expectedMidnight, r1.updatedStates["m1"]?.sleepingUntilMillis)
        assertEquals(0L, r1.updatedStates["m2"]?.sleepingUntilMillis)
        assertEquals(now + 60_000L, r1.updatedStates["m2"]?.cooldownUntilMillis)

        // Advance past 60s cooldown; m2 returns 429 a second consecutive time -> daily sleep!
        now += 61_000L
        val r2 = router.translate(models, r1.updatedStates, dummyRequest) as RouterResult.Success
        assertEquals("m3", r2.result.modelUsed)
        assertEquals(expectedMidnight, r2.updatedStates["m2"]?.sleepingUntilMillis)

        // Advance past Pacific midnight -> both m1 and m2 reset automatically!
        now = expectedMidnight + 5_000L
        m1Outcome = ModelCallOutcome.Success(dummyPage, 40)
        val r3 = router.translate(models, r2.updatedStates, dummyRequest) as RouterResult.Success
        assertEquals("m1", r3.result.modelUsed)
        assertEquals(1, r3.updatedStates["m1"]?.callsToday)
        assertEquals(0L, r3.updatedStates["m2"]?.sleepingUntilMillis)
        assertEquals(0, r3.updatedStates["m2"]?.callsToday)
    }

    @Test
    fun marksUnavailableOn404AndSkipsOnSubsequentCalls() = runTest {
        val calls = mutableListOf<String>()
        val invoker = object : ModelInvoker {
            override suspend fun invoke(model: ModelConfig, request: TranslationRequest): ModelCallOutcome {
                calls += model.id
                return if (model.id == "missing-model") {
                    ModelCallOutcome.ModelUnavailable(404, "not found")
                } else {
                    ModelCallOutcome.Success(dummyPage, 90)
                }
            }
        }
        val router = ModelFallbackRouter(invoker, clock = { 1_700_000_000_000L })
        val models = listOf(model("missing-model"), model("good-model"))

        val r1 = router.translate(models, emptyMap(), dummyRequest) as RouterResult.Success
        assertEquals("good-model", r1.result.modelUsed)
        assertNotNull(r1.updatedStates["missing-model"]?.unavailableReason)

        calls.clear()
        val r2 = router.translate(models, r1.updatedStates, dummyRequest) as RouterResult.Success
        assertEquals("good-model", r2.result.modelUsed)
        assertEquals(listOf("good-model"), calls)
    }

    @Test
    fun invalidApiKeyAbortsImmediatelyWithoutFallingBack() = runTest {
        val calls = mutableListOf<String>()
        val invoker = object : ModelInvoker {
            override suspend fun invoke(model: ModelConfig, request: TranslationRequest): ModelCallOutcome {
                calls += model.id
                return ModelCallOutcome.InvalidApiKey("API_KEY_INVALID")
            }
        }
        val router = ModelFallbackRouter(invoker, clock = { 1_700_000_000_000L })
        val models = listOf(model("m1"), model("m2"))

        val res = router.translate(models, emptyMap(), dummyRequest)
        assertTrue(res is RouterResult.Failure)
        assertEquals(listOf("m1"), calls)
    }

    @Test
    fun forcedModelIdBypassesCooldownAndSleep() = runTest {
        val now = 1_700_000_000_000L
        val invoker = object : ModelInvoker {
            override suspend fun invoke(model: ModelConfig, request: TranslationRequest): ModelCallOutcome {
                return ModelCallOutcome.Success(dummyPage, 70)
            }
        }
        val router = ModelFallbackRouter(invoker, clock = { now })
        val today = router.pacificDateString(now)
        val states = mapOf(
            "m1" to ModelRuntimeState(
                cooldownUntilMillis = now + 50_000L,
                sleepingUntilMillis = now + 10_000_000L,
                pacificDate = today,
            ),
        )
        val models = listOf(model("m1"), model("m2"))

        val res = router.translate(models, states, dummyRequest, forcedModelId = "m1") as RouterResult.Success
        assertEquals("m1", res.result.modelUsed)
        assertNull(res.updatedStates["m1"]?.unavailableReason)
        assertEquals(0L, res.updatedStates["m1"]?.cooldownUntilMillis)
    }

    @Test
    fun defaultCatalogUsesBalancedFastestOrderAndGemma4ThinkingSupport() {
        val defaults = DefaultModelCatalog.defaultModels
        assertEquals("gemini-helium", defaults[0].id)
        assertEquals("gemini-3.8-flash", defaults[1].id)
        assertEquals("gemini-4-hydrogen", defaults[2].id)
        assertEquals("gemini-3.6-flash", defaults[3].id)
        assertEquals("gemini-3.5-flash-lite", defaults[4].id)
        assertTrue(defaults.first { it.id == "gemma-4-31b-it" }.supportsThinkingLevel)
        assertTrue(defaults.first { it.id == "gemma-4-26b-a4b-it" }.supportsThinkingLevel)
    }
}
