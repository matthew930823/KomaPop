package com.mangalens.app.data.router

import com.mangalens.app.data.model.MangaBook
import com.mangalens.app.data.model.ModelAttempt
import com.mangalens.app.data.model.ParsedMangaPage
import com.mangalens.app.data.model.SentenceStudyBreakdown
import com.mangalens.app.data.model.TranslationResult
import java.time.Instant
import java.time.ZoneId

data class TranslationRequest(
    val apiKey: String,
    val jpegBytes: ByteArray,
    val book: MangaBook,
    val isDoublePage: Boolean,
    val includeSfx: Boolean = true,
)

data class StudyRequest(
    val apiKey: String,
    val japaneseText: String,
    val translatedText: String,
    val speaker: String = "",
    val bookTitle: String = "",
)

sealed interface StudyCallOutcome {
    data class Success(
        val breakdown: SentenceStudyBreakdown,
        val latencyMs: Long,
    ) : StudyCallOutcome

    data class RateLimited(
        val isDailyQuota: Boolean,
        val retryAfterSeconds: Long? = null,
        val rawMessage: String = "",
    ) : StudyCallOutcome

    data class ModelUnavailable(
        val httpCode: Int,
        val reason: String,
    ) : StudyCallOutcome

    data class InvalidApiKey(
        val rawMessage: String,
    ) : StudyCallOutcome

    data class TransientError(
        val httpCode: Int,
        val rawMessage: String,
    ) : StudyCallOutcome
}

interface StudyInvoker {
    suspend fun invokeStudy(model: ModelConfig, request: StudyRequest): StudyCallOutcome
}

sealed interface StudyRouterResult {
    data class Success(
        val breakdown: SentenceStudyBreakdown,
        val modelUsed: String,
        val latencyMs: Long,
        val updatedStates: Map<String, ModelRuntimeState>,
    ) : StudyRouterResult

    data class Failure(
        val message: String,
        val updatedStates: Map<String, ModelRuntimeState>,
    ) : StudyRouterResult
}

sealed interface ModelCallOutcome {
    data class Success(
        val page: ParsedMangaPage,
        val latencyMs: Long,
    ) : ModelCallOutcome

    data class RateLimited(
        val isDailyQuota: Boolean,
        val retryAfterSeconds: Long? = null,
        val rawMessage: String = "",
    ) : ModelCallOutcome

    data class ModelUnavailable(
        val httpCode: Int,
        val reason: String,
    ) : ModelCallOutcome

    data class InvalidApiKey(
        val rawMessage: String,
    ) : ModelCallOutcome

    data class TransientError(
        val httpCode: Int,
        val rawMessage: String,
    ) : ModelCallOutcome
}

interface ModelInvoker {
    suspend fun invoke(model: ModelConfig, request: TranslationRequest): ModelCallOutcome
}

sealed interface RouterResult {
    data class Success(
        val result: TranslationResult,
        val updatedStates: Map<String, ModelRuntimeState>,
    ) : RouterResult

    data class Failure(
        val message: String,
        val attemptsLog: List<ModelAttempt>,
        val updatedStates: Map<String, ModelRuntimeState>,
    ) : RouterResult
}

class ModelFallbackRouter(
    private val invoker: ModelInvoker,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val studyInvoker: StudyInvoker? = null,
) {
    private val pacificZone: ZoneId = ZoneId.of("America/Los_Angeles")

    fun pacificDateString(nowMillis: Long = clock()): String {
        return Instant.ofEpochMilli(nowMillis)
            .atZone(pacificZone)
            .toLocalDate()
            .toString()
    }

    fun nextPacificMidnightMillis(nowMillis: Long = clock()): Long {
        val nextDayStart = Instant.ofEpochMilli(nowMillis)
            .atZone(pacificZone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(pacificZone)
        return nextDayStart.toInstant().toEpochMilli()
    }

    fun refreshStatesForToday(
        stateMap: Map<String, ModelRuntimeState>,
        nowMillis: Long = clock(),
    ): MutableMap<String, ModelRuntimeState> {
        val today = pacificDateString(nowMillis)
        val refreshed = LinkedHashMap<String, ModelRuntimeState>(stateMap.size)
        for ((id, st) in stateMap) {
            val prunedTimestamps = st.recentCallTimestamps.filter { it > nowMillis - 60_000L }
            val next = if (st.pacificDate != today) {
                st.copy(
                    recentCallTimestamps = prunedTimestamps,
                    callsToday = 0,
                    sleepingUntilMillis = 0L,
                    consecutive429Count = 0,
                    pacificDate = today,
                )
            } else {
                st.copy(recentCallTimestamps = prunedTimestamps)
            }
            refreshed[id] = next
        }
        return refreshed
    }

    suspend fun translate(
        models: List<ModelConfig>,
        stateMap: Map<String, ModelRuntimeState>,
        request: TranslationRequest,
        forcedModelId: String? = null,
        onModelTrying: (ModelConfig) -> Unit = {},
        onStateChanged: (Map<String, ModelRuntimeState>) -> Unit = {},
    ): RouterResult {
        if (request.apiKey.isBlank()) {
            return RouterResult.Failure(
                message = "請先到設定頁填入 API Key",
                attemptsLog = emptyList(),
                updatedStates = stateMap,
            )
        }

        val now = clock()
        val today = pacificDateString(now)
        val workingStates = refreshStatesForToday(stateMap, now)
        val attempts = mutableListOf<ModelAttempt>()

        if (forcedModelId != null) {
            val target = models.firstOrNull { it.id == forcedModelId }
                ?: DefaultModelCatalog.guessConfigForDiscoveredModel(forcedModelId, forcedModelId)
            return trySingleModel(
                model = target,
                request = request,
                workingStates = workingStates,
                today = today,
                attempts = attempts,
                onModelTrying = onModelTrying,
                onStateChanged = onStateChanged,
            )
        }

        val enabledModels = models.filter { it.enabled }
        if (enabledModels.isEmpty()) {
            return RouterResult.Failure(
                message = "所有模型目前都已停用，請到設定頁開啟至少一個免費模型。",
                attemptsLog = emptyList(),
                updatedStates = workingStates,
            )
        }

        for (model in enabledModels) {
            val currentNow = clock()
            val prevState = workingStates[model.id] ?: ModelRuntimeState(pacificDate = today)
            val pruned = prevState.recentCallTimestamps.filter { it > currentNow - 60_000L }
            val state = prevState.copy(recentCallTimestamps = pruned)
            workingStates[model.id] = state

            if (!state.unavailableReason.isNullOrBlank()) {
                attempts += ModelAttempt(model.id, "跳過", "此帳號不可用（${state.unavailableReason}）")
                continue
            }
            if (state.sleepingUntilMillis > currentNow) {
                attempts += ModelAttempt(model.id, "休眠", "今日額度已滿，等待明日太平洋午夜重置")
                continue
            }
            if (state.cooldownUntilMillis > currentNow) {
                val sec = ((state.cooldownUntilMillis - currentNow) + 999L) / 1000L
                attempts += ModelAttempt(model.id, "冷卻", "尚餘 ${sec} 秒冷卻中")
                continue
            }
            if (pruned.size >= model.rpmLimit) {
                val earliest = pruned.minOrNull() ?: currentNow
                val until = earliest + 60_000L
                val sec = ((until - currentNow) + 999L) / 1000L
                workingStates[model.id] = state.copy(cooldownUntilMillis = until)
                onStateChanged(workingStates.toMap())
                attempts += ModelAttempt(model.id, "主動分流", "本分鐘已達 ${model.rpmLimit} RPM，直接切下一模型（${sec}s 後恢復）")
                continue
            }

            onModelTrying(model)
            val outcome = invoker.invoke(model, request)
            val afterNow = clock()

            when (outcome) {
                is ModelCallOutcome.Success -> {
                    val updatedTimestamps = (pruned + afterNow).filter { it > afterNow - 60_000L }
                    workingStates[model.id] = state.copy(
                        recentCallTimestamps = updatedTimestamps,
                        cooldownUntilMillis = 0L,
                        sleepingUntilMillis = 0L,
                        consecutive429Count = 0,
                        callsToday = state.callsToday + 1,
                        pacificDate = today,
                        unavailableReason = null,
                    )
                    attempts += ModelAttempt(model.id, "成功", "耗時 ${outcome.latencyMs}ms")
                    val snapshot = workingStates.toMap()
                    onStateChanged(snapshot)
                    return RouterResult.Success(
                        result = TranslationResult(
                            pageSummary = outcome.page.pageSummary,
                            bubbles = outcome.page.bubbles,
                            newGlossarySuggestions = outcome.page.newGlossarySuggestions,
                            modelUsed = model.id,
                            latencyMs = outcome.latencyMs,
                            attemptsLog = attempts.toList(),
                        ),
                        updatedStates = snapshot,
                    )
                }

                is ModelCallOutcome.InvalidApiKey -> {
                    attempts += ModelAttempt(model.id, "金鑰無效", outcome.rawMessage)
                    val snapshot = workingStates.toMap()
                    onStateChanged(snapshot)
                    return RouterResult.Failure(
                        message = "API Key 無效，請到設定頁確認後重試",
                        attemptsLog = attempts.toList(),
                        updatedStates = snapshot,
                    )
                }

                is ModelCallOutcome.ModelUnavailable -> {
                    workingStates[model.id] = state.copy(
                        unavailableReason = outcome.reason,
                        pacificDate = today,
                    )
                    attempts += ModelAttempt(model.id, "不支援(${outcome.httpCode})", outcome.reason)
                    onStateChanged(workingStates.toMap())
                }

                is ModelCallOutcome.RateLimited -> {
                    val nextCount = state.consecutive429Count + 1
                    val shouldSleepDaily = outcome.isDailyQuota || state.consecutive429Count >= 1
                    if (shouldSleepDaily) {
                        val sleepUntil = nextPacificMidnightMillis(afterNow)
                        workingStates[model.id] = state.copy(
                            sleepingUntilMillis = sleepUntil,
                            cooldownUntilMillis = 0L,
                            consecutive429Count = nextCount,
                            pacificDate = today,
                        )
                        attempts += ModelAttempt(model.id, "今日滿額", "轉入今日休眠並切下一模型")
                    } else {
                        val waitMs = maxOf(60_000L, (outcome.retryAfterSeconds ?: 60L) * 1000L)
                        workingStates[model.id] = state.copy(
                            cooldownUntilMillis = afterNow + waitMs,
                            consecutive429Count = nextCount,
                            pacificDate = today,
                        )
                        attempts += ModelAttempt(model.id, "429冷卻", "冷卻 ${waitMs / 1000L}s 並秒切下一模型")
                    }
                    onStateChanged(workingStates.toMap())
                }

                is ModelCallOutcome.TransientError -> {
                    workingStates[model.id] = state.copy(
                        cooldownUntilMillis = afterNow + 30_000L,
                        pacificDate = today,
                    )
                    val tag = if (outcome.httpCode > 0) "錯誤(${outcome.httpCode})" else "連線/解析異常"
                    attempts += ModelAttempt(model.id, tag, outcome.rawMessage.take(120))
                    onStateChanged(workingStates.toMap())
                }
            }
        }

        val finalNow = clock()
        val snapshot = workingStates.toMap()
        val earliestCooldownSec = enabledModels.mapNotNull { m ->
            val st = snapshot[m.id] ?: return@mapNotNull null
            if (!st.unavailableReason.isNullOrBlank()) return@mapNotNull null
            if (st.sleepingUntilMillis > finalNow) return@mapNotNull null
            if (st.cooldownUntilMillis > finalNow) {
                ((st.cooldownUntilMillis - finalNow) + 999L) / 1000L
            } else {
                null
            }
        }.minOrNull()

        val allSleepingOrUnavailable = enabledModels.all { m ->
            val st = snapshot[m.id]
            st != null && (!st.unavailableReason.isNullOrBlank() || st.sleepingUntilMillis > finalNow)
        }

        val summaryMessage = when {
            earliestCooldownSec != null ->
                "目前請求較頻繁，請約 $earliestCooldownSec 秒後再試"
            allSleepingOrUnavailable ->
                "今日免費翻譯次數已達上限，明日將自動重置"
            else ->
                "翻譯失敗，請檢查網路連線後重試"
        }

        return RouterResult.Failure(
            message = summaryMessage,
            attemptsLog = attempts.toList(),
            updatedStates = snapshot,
        )
    }

    suspend fun analyzeSentence(
        models: List<ModelConfig>,
        stateMap: Map<String, ModelRuntimeState>,
        request: StudyRequest,
        onStateChanged: (Map<String, ModelRuntimeState>) -> Unit = {},
    ): StudyRouterResult {
        val inv = studyInvoker
            ?: return StudyRouterResult.Failure("尚未設定解析服務", stateMap)
        if (request.apiKey.isBlank()) {
            return StudyRouterResult.Failure("請先到設定頁填入 API Key", stateMap)
        }
        val enabledModels = models.filter { it.enabled }
        if (enabledModels.isEmpty()) {
            return StudyRouterResult.Failure("目前沒有可用的模型，請到設定頁檢查", stateMap)
        }

        val now = clock()
        val today = pacificDateString(now)
        val workingStates = refreshStatesForToday(stateMap, now)

        for (model in enabledModels) {
            val currentNow = clock()
            val prevState = workingStates[model.id] ?: ModelRuntimeState(pacificDate = today)
            val pruned = prevState.recentCallTimestamps.filter { it > currentNow - 60_000L }
            val state = prevState.copy(recentCallTimestamps = pruned)
            workingStates[model.id] = state

            if (!state.unavailableReason.isNullOrBlank()) continue
            if (state.sleepingUntilMillis > currentNow) continue
            if (state.cooldownUntilMillis > currentNow) continue
            if (pruned.size >= model.rpmLimit) {
                val earliest = pruned.minOrNull() ?: currentNow
                workingStates[model.id] = state.copy(cooldownUntilMillis = earliest + 60_000L)
                onStateChanged(workingStates.toMap())
                continue
            }

            val outcome = inv.invokeStudy(model, request)
            val afterNow = clock()

            when (outcome) {
                is StudyCallOutcome.Success -> {
                    val updatedTimestamps = (pruned + afterNow).filter { it > afterNow - 60_000L }
                    workingStates[model.id] = state.copy(
                        recentCallTimestamps = updatedTimestamps,
                        cooldownUntilMillis = 0L,
                        sleepingUntilMillis = 0L,
                        consecutive429Count = 0,
                        callsToday = state.callsToday + 1,
                        pacificDate = today,
                        unavailableReason = null,
                    )
                    val snapshot = workingStates.toMap()
                    onStateChanged(snapshot)
                    return StudyRouterResult.Success(
                        breakdown = outcome.breakdown,
                        modelUsed = model.id,
                        latencyMs = outcome.latencyMs,
                        updatedStates = snapshot,
                    )
                }

                is StudyCallOutcome.InvalidApiKey -> {
                    val snapshot = workingStates.toMap()
                    onStateChanged(snapshot)
                    return StudyRouterResult.Failure("API Key 無效，請到設定頁確認後重試", snapshot)
                }

                is StudyCallOutcome.ModelUnavailable -> {
                    workingStates[model.id] = state.copy(
                        unavailableReason = outcome.reason,
                        pacificDate = today,
                    )
                    onStateChanged(workingStates.toMap())
                }

                is StudyCallOutcome.RateLimited -> {
                    val nextCount = state.consecutive429Count + 1
                    val shouldSleepDaily = outcome.isDailyQuota || state.consecutive429Count >= 1
                    if (shouldSleepDaily) {
                        workingStates[model.id] = state.copy(
                            sleepingUntilMillis = nextPacificMidnightMillis(afterNow),
                            cooldownUntilMillis = 0L,
                            consecutive429Count = nextCount,
                            pacificDate = today,
                        )
                    } else {
                        val waitMs = maxOf(60_000L, (outcome.retryAfterSeconds ?: 60L) * 1000L)
                        workingStates[model.id] = state.copy(
                            cooldownUntilMillis = afterNow + waitMs,
                            consecutive429Count = nextCount,
                            pacificDate = today,
                        )
                    }
                    onStateChanged(workingStates.toMap())
                }

                is StudyCallOutcome.TransientError -> {
                    workingStates[model.id] = state.copy(
                        cooldownUntilMillis = afterNow + 30_000L,
                        pacificDate = today,
                    )
                    onStateChanged(workingStates.toMap())
                }
            }
        }

        val finalNow = clock()
        val snapshot = workingStates.toMap()
        val earliestCooldownSec = enabledModels.mapNotNull { m ->
            val st = snapshot[m.id] ?: return@mapNotNull null
            if (!st.unavailableReason.isNullOrBlank() || st.sleepingUntilMillis > finalNow) return@mapNotNull null
            if (st.cooldownUntilMillis > finalNow) ((st.cooldownUntilMillis - finalNow) + 999L) / 1000L else null
        }.minOrNull()
        val allSleepingOrUnavailable = enabledModels.all { m ->
            val st = snapshot[m.id]
            st != null && (!st.unavailableReason.isNullOrBlank() || st.sleepingUntilMillis > finalNow)
        }
        val msg = when {
            earliestCooldownSec != null -> "目前請求較頻繁，請約 $earliestCooldownSec 秒後再試"
            allSleepingOrUnavailable -> "今日免費額度已達上限，明日將自動重置"
            else -> "解析失敗，請檢查網路連線後重試"
        }
        return StudyRouterResult.Failure(msg, snapshot)
    }

    private suspend fun trySingleModel(
        model: ModelConfig,
        request: TranslationRequest,
        workingStates: MutableMap<String, ModelRuntimeState>,
        today: String,
        attempts: MutableList<ModelAttempt>,
        onModelTrying: (ModelConfig) -> Unit,
        onStateChanged: (Map<String, ModelRuntimeState>) -> Unit,
    ): RouterResult {
        onModelTrying(model)
        val outcome = invoker.invoke(model, request)
        val afterNow = clock()
        val prevState = workingStates[model.id] ?: ModelRuntimeState(pacificDate = today)
        val pruned = prevState.recentCallTimestamps.filter { it > afterNow - 60_000L }

        return when (outcome) {
            is ModelCallOutcome.Success -> {
                workingStates[model.id] = prevState.copy(
                    recentCallTimestamps = pruned + afterNow,
                    cooldownUntilMillis = 0L,
                    sleepingUntilMillis = 0L,
                    consecutive429Count = 0,
                    callsToday = prevState.callsToday + 1,
                    pacificDate = today,
                    unavailableReason = null,
                )
                attempts += ModelAttempt(model.id, "指定成功", "耗時 ${outcome.latencyMs}ms")
                val snapshot = workingStates.toMap()
                onStateChanged(snapshot)
                RouterResult.Success(
                    result = TranslationResult(
                        pageSummary = outcome.page.pageSummary,
                        bubbles = outcome.page.bubbles,
                        newGlossarySuggestions = outcome.page.newGlossarySuggestions,
                        modelUsed = model.id,
                        latencyMs = outcome.latencyMs,
                        attemptsLog = attempts.toList(),
                    ),
                    updatedStates = snapshot,
                )
            }

            is ModelCallOutcome.InvalidApiKey -> {
                attempts += ModelAttempt(model.id, "金鑰無效", outcome.rawMessage)
                RouterResult.Failure(
                    message = "API Key 無效或未正確設定，請到設定頁確認。",
                    attemptsLog = attempts.toList(),
                    updatedStates = workingStates.toMap(),
                )
            }

            is ModelCallOutcome.ModelUnavailable -> {
                workingStates[model.id] = prevState.copy(unavailableReason = outcome.reason, pacificDate = today)
                attempts += ModelAttempt(model.id, "不支援(${outcome.httpCode})", outcome.reason)
                val snapshot = workingStates.toMap()
                onStateChanged(snapshot)
                RouterResult.Failure(
                    message = "指定的模型 ${model.displayName} 目前無法使用：${outcome.reason}",
                    attemptsLog = attempts.toList(),
                    updatedStates = snapshot,
                )
            }

            is ModelCallOutcome.RateLimited -> {
                val detail = if (outcome.isDailyQuota) "今日額度已滿" else "每分鐘頻率受限（429）"
                attempts += ModelAttempt(model.id, "429", detail)
                RouterResult.Failure(
                    message = "指定的模型 ${model.displayName} $detail，請稍後再試或使用自動接力。",
                    attemptsLog = attempts.toList(),
                    updatedStates = workingStates.toMap(),
                )
            }

            is ModelCallOutcome.TransientError -> {
                attempts += ModelAttempt(model.id, "錯誤", outcome.rawMessage.take(120))
                RouterResult.Failure(
                    message = "呼叫 ${model.displayName} 時發生錯誤：${outcome.rawMessage.take(160)}",
                    attemptsLog = attempts.toList(),
                    updatedStates = workingStates.toMap(),
                )
            }
        }
    }
}
