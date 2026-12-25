package com.mangalens.app.data.router

data class ModelConfig(
    val id: String,
    val displayName: String,
    val tierBadge: String,
    val rpmLimit: Int,
    val rpdHint: Int,
    val enabled: Boolean = true,
    val supportsThinkingLevel: Boolean = false,
    val supportsSystemInstruction: Boolean = true,
    val supportsJsonMimeType: Boolean = true,
    val isCustom: Boolean = false,
)

data class ModelRuntimeState(
    val recentCallTimestamps: List<Long> = emptyList(),
    val cooldownUntilMillis: Long = 0L,
    val sleepingUntilMillis: Long = 0L,
    val consecutive429Count: Int = 0,
    val callsToday: Int = 0,
    val pacificDate: String = "",
    val unavailableReason: String? = null,
)

enum class ModelAvailability(val label: String) {
    READY("可用"),
    RPM_THROTTLED("分鐘上限"),
    COOLDOWN("冷卻中"),
    DAILY_SLEEP("今日休眠"),
    UNAVAILABLE("無法使用"),
    DISABLED("已停用"),
}

data class AvailabilityInfo(
    val availability: ModelAvailability,
    val remainingSeconds: Long = 0L,
    val reason: String = "",
)

object DefaultModelCatalog {
    val defaultModels: List<ModelConfig> = listOf(
        ModelConfig(
            id = "gemini-helium",
            displayName = "Gemini Helium",
            tierBadge = "平衡最速首選",
            rpmLimit = 10,
            rpdHint = 100,
            supportsThinkingLevel = true,
            supportsSystemInstruction = true,
            supportsJsonMimeType = true,
        ),
        ModelConfig(
            id = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash",
            tierBadge = "精準定位 20次/日",
            rpmLimit = 5,
            rpdHint = 20,
            supportsThinkingLevel = true,
            supportsSystemInstruction = true,
            supportsJsonMimeType = true,
        ),
        ModelConfig(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            tierBadge = "精準定位主力",
            rpmLimit = 10,
            rpdHint = 100,
            supportsThinkingLevel = true,
            supportsSystemInstruction = true,
            supportsJsonMimeType = true,
        ),
        ModelConfig(
            id = "gemini-3.6-flash",
            displayName = "Gemini 3.6 Flash",
            tierBadge = "精準定位 20次/日",
            rpmLimit = 5,
            rpdHint = 20,
            supportsThinkingLevel = true,
            supportsSystemInstruction = true,
            supportsJsonMimeType = true,
        ),
        ModelConfig(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            tierBadge = "大容量 500次/日",
            rpmLimit = 15,
            rpdHint = 500,
            supportsThinkingLevel = true,
            supportsSystemInstruction = true,
            supportsJsonMimeType = true,
        ),
        ModelConfig(
            id = "gemini-3.1-flash-lite",
            displayName = "Gemini 3.1 Flash-Lite",
            tierBadge = "大容量 500次/日",
            rpmLimit = 15,
            rpdHint = 500,
            supportsThinkingLevel = true,
            supportsSystemInstruction = true,
            supportsJsonMimeType = true,
        ),
        ModelConfig(
            id = "gemma-4-31b-it",
            displayName = "Gemma 4 31B",
            tierBadge = "千次級視覺",
            rpmLimit = 15,
            rpdHint = 1200,
            supportsThinkingLevel = true,
            supportsSystemInstruction = false,
            supportsJsonMimeType = true,
        ),
        ModelConfig(
            id = "gemma-4-26b-a4b-it",
            displayName = "Gemma 4 26B MoE",
            tierBadge = "千次級極速",
            rpmLimit = 15,
            rpdHint = 1200,
            supportsThinkingLevel = true,
            supportsSystemInstruction = false,
            supportsJsonMimeType = true,
        ),
        ModelConfig(
            id = "gemma-3-27b-it",
            displayName = "Gemma 3 27B",
            tierBadge = "長效備援",
            rpmLimit = 15,
            rpdHint = 1500,
            supportsThinkingLevel = false,
            supportsSystemInstruction = false,
            supportsJsonMimeType = false,
        ),
    )

    fun guessConfigForDiscoveredModel(
        id: String,
        displayName: String,
    ): ModelConfig {
        val lower = id.lowercase()
        val isGemma = lower.startsWith("gemma")
        val isGemini3Or4 = lower.startsWith("gemini-3") || lower.startsWith("gemini-4") || lower.startsWith("gemini-helium")
        val isLite = lower.contains("lite")
        return ModelConfig(
            id = id,
            displayName = displayName.ifBlank { id },
            tierBadge = when {
                isGemma -> "Gemma 備援"
                isLite -> "輕量高速"
                else -> "自訂模型"
            },
            rpmLimit = if (isGemma || isLite) 15 else 5,
            rpdHint = when {
                isGemma -> 1000
                isLite -> 500
                else -> 50
            },
            supportsThinkingLevel = isGemini3Or4,
            supportsSystemInstruction = !isGemma,
            supportsJsonMimeType = !lower.startsWith("gemma-3"),
            isCustom = true,
        )
    }
}

fun computeAvailability(
    config: ModelConfig,
    state: ModelRuntimeState?,
    nowMillis: Long,
    todayPacificDate: String,
): AvailabilityInfo {
    if (!config.enabled) {
        return AvailabilityInfo(ModelAvailability.DISABLED, reason = "已手動停用")
    }
    if (state == null) {
        return AvailabilityInfo(ModelAvailability.READY)
    }
    if (!state.unavailableReason.isNullOrBlank()) {
        return AvailabilityInfo(ModelAvailability.UNAVAILABLE, reason = state.unavailableReason)
    }
    val sameDay = state.pacificDate == todayPacificDate
    if (sameDay && state.sleepingUntilMillis > nowMillis) {
        val remaining = ((state.sleepingUntilMillis - nowMillis) + 999L) / 1000L
        return AvailabilityInfo(ModelAvailability.DAILY_SLEEP, remainingSeconds = remaining, reason = "今日額度已滿，等待重置")
    }
    if (state.cooldownUntilMillis > nowMillis) {
        val remaining = ((state.cooldownUntilMillis - nowMillis) + 999L) / 1000L
        return AvailabilityInfo(ModelAvailability.COOLDOWN, remainingSeconds = remaining, reason = "冷卻 ${remaining}s")
    }
    val recentCalls = state.recentCallTimestamps.filter { it > nowMillis - 60_000L }
    if (recentCalls.size >= config.rpmLimit) {
        val earliest = recentCalls.minOrNull() ?: nowMillis
        val remaining = (((earliest + 60_000L) - nowMillis) + 999L) / 1000L
        return AvailabilityInfo(ModelAvailability.RPM_THROTTLED, remainingSeconds = remaining.coerceAtLeast(1L), reason = "本分鐘已達 ${config.rpmLimit} 次")
    }
    return AvailabilityInfo(ModelAvailability.READY)
}
