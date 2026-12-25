package com.mangalens.app.data.api

import android.util.Base64
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.mangalens.app.data.router.ModelCallOutcome
import com.mangalens.app.data.router.ModelConfig
import com.mangalens.app.data.router.ModelInvoker
import com.mangalens.app.data.router.StudyCallOutcome
import com.mangalens.app.data.router.StudyInvoker
import com.mangalens.app.data.router.StudyRequest
import com.mangalens.app.data.router.TranslationRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class DiscoveredModel(
    val id: String,
    val displayName: String,
    val description: String,
)

internal enum class ThinkingMode {
    MINIMAL,
    LOW,
    NONE,
}

internal data class ModelPayloadProfile(
    val useSystemInstruction: Boolean,
    val useJsonMimeType: Boolean,
    val thinkingMode: ThinkingMode,
)

class GeminiApiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .readTimeout(28, TimeUnit.SECONDS)
        .build(),
) : ModelInvoker, StudyInvoker {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val profileCache = ConcurrentHashMap<String, ModelPayloadProfile>()

    override suspend fun invoke(
        model: ModelConfig,
        request: TranslationRequest,
    ): ModelCallOutcome = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val promptPair = MangaPromptBuilder.build(
            book = request.book,
            isDoublePage = request.isDoublePage,
            includeSfx = request.includeSfx,
        )
        val base64Image = Base64.encodeToString(request.jpegBytes, Base64.NO_WRAP)

        val cacheKey = "img:${model.id}"
        var profile = profileCache[cacheKey] ?: defaultProfileFor(model, preferredThinking = ThinkingMode.LOW)
        var attemptResult = executeWithProfile(model.id, request.apiKey, promptPair, base64Image, profile, request.isDoublePage)

        var downgrades = 0
        while (attemptResult is RawHttpResult.HttpError && attemptResult.code == 400 && downgrades < 2) {
            val nextProfile = downgradeProfileOn400(profile, attemptResult.body) ?: break
            if (nextProfile == profile) break
            profile = nextProfile
            profileCache[cacheKey] = profile
            downgrades++
            attemptResult = executeWithProfile(model.id, request.apiKey, promptPair, base64Image, profile, request.isDoublePage)
        }

        if (attemptResult is RawHttpResult.HttpSuccess) {
            profileCache[cacheKey] = profile
        }

        val latencyMs = System.currentTimeMillis() - startMs

        when (attemptResult) {
            is RawHttpResult.NetworkError -> {
                ModelCallOutcome.TransientError(
                    httpCode = 0,
                    rawMessage = "網路連線失敗：${attemptResult.message}",
                )
            }

            is RawHttpResult.HttpSuccess -> {
                when (val parsed = MangaResponseParser.parseGenerateContentResponse(attemptResult.body)) {
                    is ParsedApiResponse.Success -> {
                        ModelCallOutcome.Success(page = parsed.page, latencyMs = latencyMs)
                    }
                    is ParsedApiResponse.Blocked -> {
                        ModelCallOutcome.TransientError(httpCode = 200, rawMessage = parsed.message)
                    }
                    is ParsedApiResponse.ParseError -> {
                        ModelCallOutcome.TransientError(httpCode = 200, rawMessage = parsed.message)
                    }
                }
            }

            is RawHttpResult.HttpError -> classifyHttpError(attemptResult)
        }
    }

    override suspend fun invokeStudy(
        model: ModelConfig,
        request: StudyRequest,
    ): StudyCallOutcome = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val promptPair = StudyPromptBuilder.build(
            japaneseText = request.japaneseText,
            translatedText = request.translatedText,
            speaker = request.speaker,
            bookTitle = request.bookTitle,
        )

        val cacheKey = "study:${model.id}"
        var profile = profileCache[cacheKey] ?: defaultProfileFor(model, preferredThinking = ThinkingMode.MINIMAL)
        var attemptResult = executeWithProfile(
            modelId = model.id,
            apiKey = request.apiKey,
            promptPair = promptPair,
            base64Image = null,
            profile = profile,
            isDoublePage = false,
            maxOutputTokensOverride = 2048,
            temperatureOverride = 0.2,
        )

        var downgrades = 0
        while (attemptResult is RawHttpResult.HttpError && attemptResult.code == 400 && downgrades < 2) {
            val nextProfile = downgradeProfileOn400(profile, attemptResult.body) ?: break
            if (nextProfile == profile) break
            profile = nextProfile
            profileCache[cacheKey] = profile
            downgrades++
            attemptResult = executeWithProfile(
                modelId = model.id,
                apiKey = request.apiKey,
                promptPair = promptPair,
                base64Image = null,
                profile = profile,
                isDoublePage = false,
                maxOutputTokensOverride = 2048,
                temperatureOverride = 0.2,
            )
        }

        if (attemptResult is RawHttpResult.HttpSuccess) {
            profileCache[cacheKey] = profile
        }

        val latencyMs = System.currentTimeMillis() - startMs

        when (attemptResult) {
            is RawHttpResult.NetworkError -> {
                StudyCallOutcome.TransientError(0, "網路連線失敗：${attemptResult.message}")
            }
            is RawHttpResult.HttpSuccess -> {
                when (val parsed = StudyResponseParser.parseGenerateContentResponse(attemptResult.body)) {
                    is ParsedStudyResponse.Success -> StudyCallOutcome.Success(parsed.breakdown, latencyMs)
                    is ParsedStudyResponse.Error -> StudyCallOutcome.TransientError(200, parsed.message)
                }
            }
            is RawHttpResult.HttpError -> when (val classified = classifyHttpError(attemptResult)) {
                is ModelCallOutcome.InvalidApiKey -> StudyCallOutcome.InvalidApiKey(classified.rawMessage)
                is ModelCallOutcome.ModelUnavailable -> StudyCallOutcome.ModelUnavailable(classified.httpCode, classified.reason)
                is ModelCallOutcome.RateLimited -> StudyCallOutcome.RateLimited(
                    isDailyQuota = classified.isDailyQuota,
                    retryAfterSeconds = classified.retryAfterSeconds,
                    rawMessage = classified.rawMessage,
                )
                is ModelCallOutcome.TransientError -> StudyCallOutcome.TransientError(classified.httpCode, classified.rawMessage)
                is ModelCallOutcome.Success -> StudyCallOutcome.TransientError(500, "非預期狀態")
            }
        }
    }

    private fun executeWithProfile(
        modelId: String,
        apiKey: String,
        promptPair: MangaPromptPair,
        base64Image: String?,
        profile: ModelPayloadProfile,
        isDoublePage: Boolean,
        maxOutputTokensOverride: Int? = null,
        temperatureOverride: Double? = null,
    ): RawHttpResult {
        val payload = buildPayloadJson(
            promptPair = promptPair,
            base64Image = base64Image,
            profile = profile,
            isDoublePage = isDoublePage,
            maxOutputTokensOverride = maxOutputTokensOverride,
            temperatureOverride = temperatureOverride,
        )
        return executePost(modelId, apiKey, payload)
    }

    private fun defaultProfileFor(
        model: ModelConfig,
        preferredThinking: ThinkingMode,
    ): ModelPayloadProfile = ModelPayloadProfile(
        useSystemInstruction = model.supportsSystemInstruction,
        useJsonMimeType = model.supportsJsonMimeType,
        thinkingMode = if (model.supportsThinkingLevel) preferredThinking else ThinkingMode.NONE,
    )

    suspend fun listAvailableModels(apiKey: String): Result<List<DiscoveredModel>> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("請先填入 API Key"))
        }
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200")
            .header("x-goog-api-key", trimmedKey)
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = extractErrorMessage(body).ifBlank { "HTTP ${resp.code}" }
                    throw IOException(errMsg)
                }
                val root = JsonParser.parseString(body).asJsonObject
                val modelsArr = root.getAsJsonArray("models") ?: JsonArray()
                val discovered = mutableListOf<DiscoveredModel>()
                for (el in modelsArr) {
                    if (!el.isJsonObject) continue
                    val obj = el.asJsonObject
                    val rawName = obj.get("name")?.asString.orEmpty()
                    val modelId = rawName.removePrefix("models/").trim()
                    if (modelId.isEmpty()) continue

                    val methods = obj.getAsJsonArray("supportedGenerationMethods")
                        ?.mapNotNull { runCatching { it.asString }.getOrNull() }
                        .orEmpty()
                    if ("generateContent" !in methods) continue

                    val lower = modelId.lowercase()
                    val isCandidateFamily = lower.startsWith("gemini-") || lower.startsWith("gemma-")
                    val isExcluded = listOf("embedding", "tts", "imagen", "veo", "aqa", "robotics", "audio", "live", "computer-use")
                        .any { lower.contains(it) }
                    if (!isCandidateFamily || isExcluded) continue

                    discovered += DiscoveredModel(
                        id = modelId,
                        displayName = obj.get("displayName")?.asString?.trim().orEmpty().ifBlank { modelId },
                        description = obj.get("description")?.asString?.trim().orEmpty(),
                    )
                }
                discovered.sortedByDescending { it.id }
            }
        }
    }

    private fun buildPayloadJson(
        promptPair: MangaPromptPair,
        base64Image: String?,
        profile: ModelPayloadProfile,
        isDoublePage: Boolean,
        maxOutputTokensOverride: Int? = null,
        temperatureOverride: Double? = null,
    ): String {
        val root = JsonObject()

        if (profile.useSystemInstruction) {
            val sysObj = JsonObject()
            val sysParts = JsonArray().apply {
                add(JsonObject().apply { addProperty("text", promptPair.systemPrompt) })
            }
            sysObj.add("parts", sysParts)
            root.add("systemInstruction", sysObj)
        }

        val userText = if (profile.useSystemInstruction) {
            promptPair.userPrompt
        } else {
            "${promptPair.systemPrompt}\n\n${promptPair.userPrompt}"
        }

        val contents = JsonArray().apply {
            add(
                JsonObject().apply {
                    addProperty("role", "user")
                    add(
                        "parts",
                        JsonArray().apply {
                            add(JsonObject().apply { addProperty("text", userText) })
                            if (!base64Image.isNullOrEmpty()) {
                                add(
                                    JsonObject().apply {
                                        add(
                                            "inline_data",
                                            JsonObject().apply {
                                                addProperty("mime_type", "image/jpeg")
                                                addProperty("data", base64Image)
                                            },
                                        )
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }
        root.add("contents", contents)

        val generationConfig = JsonObject().apply {
            addProperty("temperature", temperatureOverride ?: 0.25)
            addProperty("maxOutputTokens", maxOutputTokensOverride ?: if (isDoublePage) 6144 else 4096)
            if (profile.useJsonMimeType) {
                addProperty("responseMimeType", "application/json")
            }
            when (profile.thinkingMode) {
                ThinkingMode.MINIMAL -> {
                    add(
                        "thinkingConfig",
                        JsonObject().apply {
                            addProperty("thinkingLevel", "minimal")
                            addProperty("includeThoughts", false)
                        },
                    )
                }
                ThinkingMode.LOW -> {
                    add(
                        "thinkingConfig",
                        JsonObject().apply {
                            addProperty("thinkingLevel", "low")
                            addProperty("includeThoughts", false)
                        },
                    )
                }
                ThinkingMode.NONE -> Unit
            }
        }
        root.add("generationConfig", generationConfig)

        val safetySettings = JsonArray().apply {
            listOf(
                "HARM_CATEGORY_HARASSMENT",
                "HARM_CATEGORY_HATE_SPEECH",
                "HARM_CATEGORY_SEXUALLY_EXPLICIT",
                "HARM_CATEGORY_DANGEROUS_CONTENT",
            ).forEach { category ->
                add(
                    JsonObject().apply {
                        addProperty("category", category)
                        addProperty("threshold", "BLOCK_ONLY_HIGH")
                    },
                )
            }
        }
        root.add("safetySettings", safetySettings)

        return root.toString()
    }

    private fun executePost(modelId: String, apiKey: String, payloadJson: String): RawHttpResult {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey.trim())
            .post(payloadJson.toRequestBody(jsonMediaType))
            .build()
        return try {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    RawHttpResult.HttpSuccess(body)
                } else {
                    val retryAfter = resp.header("Retry-After")?.toLongOrNull()
                    RawHttpResult.HttpError(resp.code, body, retryAfter)
                }
            }
        } catch (e: IOException) {
            RawHttpResult.NetworkError(e.message ?: "IO 異常")
        }
    }

    private fun classifyHttpError(error: RawHttpResult.HttpError): ModelCallOutcome {
        val body = error.body
        val lower = body.lowercase()
        val cleanMsg = extractErrorMessage(body).ifBlank { "HTTP ${error.code}" }

        if (error.code == 401 || lower.contains("api_key_invalid") || lower.contains("api key not valid")) {
            return ModelCallOutcome.InvalidApiKey(cleanMsg)
        }
        if (error.code == 404) {
            return ModelCallOutcome.ModelUnavailable(404, "模型 ID 不存在或已下架")
        }
        if (error.code == 403) {
            return ModelCallOutcome.ModelUnavailable(403, "此模型未開放給目前金鑰（可能需付費層）")
        }
        if (error.code == 429) {
            val zeroLimit = lower.contains("limit: 0") ||
                lower.contains("\"quotavalue\": \"0\"") ||
                lower.contains("\"quotavalue\":\"0\"")
            if (zeroLimit) {
                return ModelCallOutcome.ModelUnavailable(429, "此帳號免費額度為 0（可能僅限付費層）")
            }
            val isDaily = listOf("perday", "requestsperday", "rpd", "daily", "per_day")
                .any { lower.contains(it) }
            val retrySec = error.retryAfterSeconds ?: extractRetryDelaySeconds(body)
            return ModelCallOutcome.RateLimited(
                isDailyQuota = isDaily,
                retryAfterSeconds = retrySec,
                rawMessage = cleanMsg,
            )
        }
        return ModelCallOutcome.TransientError(error.code, cleanMsg)
    }

    private fun extractErrorMessage(body: String): String {
        return runCatching {
            JsonParser.parseString(body).asJsonObject
                .getAsJsonObject("error")
                ?.get("message")?.asString.orEmpty()
        }.getOrDefault("")
    }

    private fun extractRetryDelaySeconds(body: String): Long? {
        val match = Regex(""""retryDelay"\s*:\s*"(\d+(?:\.\d+)?)s"""").find(body)
        return match?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toLong()?.coerceAtLeast(5L)
    }

    private sealed interface RawHttpResult {
        data class HttpSuccess(val body: String) : RawHttpResult
        data class HttpError(val code: Int, val body: String, val retryAfterSeconds: Long?) : RawHttpResult
        data class NetworkError(val message: String) : RawHttpResult
    }

    companion object {
        internal fun shouldRetryMinimalPayload(errorBody: String): Boolean {
            val lower = errorBody.lowercase()
            return listOf(
                "thinkingconfig",
                "thinkinglevel",
                "includethoughts",
                "responsemimetype",
                "json mode",
                "systeminstruction",
                "developer instruction",
                "unknown name",
            ).any { lower.contains(it) }
        }

        internal fun downgradeProfileOn400(
            current: ModelPayloadProfile,
            errorBody: String,
        ): ModelPayloadProfile? {
            val lower = errorBody.lowercase()
            val thinkingRejected = listOf(
                "thinkingconfig",
                "thinkinglevel",
                "includethoughts",
                "minimal",
                "thinking",
            ).any { lower.contains(it) }

            if (thinkingRejected && current.thinkingMode == ThinkingMode.MINIMAL) {
                return current.copy(thinkingMode = ThinkingMode.LOW)
            }
            if (thinkingRejected && current.thinkingMode == ThinkingMode.LOW) {
                return current.copy(thinkingMode = ThinkingMode.NONE)
            }
            if (shouldRetryMinimalPayload(errorBody) &&
                (current.useSystemInstruction || current.useJsonMimeType || current.thinkingMode != ThinkingMode.NONE)
            ) {
                return ModelPayloadProfile(
                    useSystemInstruction = false,
                    useJsonMimeType = false,
                    thinkingMode = ThinkingMode.NONE,
                )
            }
            return null
        }
    }
}
